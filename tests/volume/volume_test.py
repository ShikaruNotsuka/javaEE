"""Prueba de volumen de carga.uy.

Hace crecer la base por niveles (bloques de datos sintéticos de seed-volume.sql) y, en cada
nivel, mide:

* tiempos de respuesta de lectura (p50, p95, p99) de los endpoints que recorren tablas grandes;
* throughput de escritura: ingesta de tracking en rampa de tasas (aceptadas por segundo y
  persistidas por segundo, al drenar la cola JMS) y lotes de eventos del chofer;
* estabilidad de la base: deadlocks, esperas por bloqueos, conexiones, archivos temporales,
  memoria y CPU de los contenedores, errores y timeouts en el log de WildFly, pérdida de datos;
* escalabilidad: cómo crecen los tiempos respecto de los datos y hasta qué tasa aguanta la ingesta.

Rate limits: todo el tráfico pasa por un limitador de tasa (token bucket) configurable, respeta
429/503 con Retry-After y backoff, y el entorno de prueba apunta IDE y OSRM a una dirección
local cerrada, así nunca se llama a las APIs públicas (OSRM de demostración admite ~1 pedido/s).
Por defecto solo corre contra localhost.

Solo usa la biblioteca estándar de Python 3.9+. Necesita Docker (para psql y docker stats).
Lo orquesta scripts/test-volume.ps1; también se puede correr solo contra un entorno levantado.
"""

from __future__ import annotations

import argparse
import datetime as dt
import http.client
import json
import math
import random
import re
import socket
import subprocess
import sys
import threading
import time
import urllib.parse
import uuid
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
SEED_FILE = HERE / "seed-volume.sql"
PASSWORD = "Demo1234"  # contraseña pública de los usuarios sintéticos (solo entornos descartables)
VEHICLES_PER_BLOCK = 500
COMPANIES_PER_BLOCK = 20
MAIN_TABLES = [
    "company", "app_user", "vehicle", "peripheral_node", "guide", "trip", "trip_route",
    "trip_event", "tracking_position", "weighing", "inspection_case", "audit_log",
]
ROUTE = ((-34.9011, -56.1645), (-32.3214, -58.0756))  # Montevideo -> Paysandú, igual que el seed


# ---------------------------------------------------------------------------
# Utilidades
# ---------------------------------------------------------------------------

def log(msg: str) -> None:
    print(f"[{time.strftime('%H:%M:%S')}] {msg}", flush=True)


def percentile(values: list[float], pct: float) -> float | None:
    if not values:
        return None
    ordered = sorted(values)
    index = max(0, math.ceil(pct / 100.0 * len(ordered)) - 1)
    return ordered[index]


def fmt_ms(value: float | None) -> str:
    return "—" if value is None else f"{value:,.0f}".replace(",", ".")


def fmt_num(value: float | int | None, decimals: int = 0) -> str:
    if value is None:
        return "—"
    text = f"{value:,.{decimals}f}"
    return text.replace(",", "X").replace(".", ",").replace("X", ".")


def fmt_bytes(value: float | int | None) -> str:
    if value is None:
        return "—"
    units = ["B", "KB", "MB", "GB", "TB"]
    size = float(value)
    for unit in units:
        if size < 1024 or unit == units[-1]:
            return f"{fmt_num(size, 1 if unit != 'B' else 0)} {unit}"
        size /= 1024
    return str(value)


# ---------------------------------------------------------------------------
# Docker y PostgreSQL
# ---------------------------------------------------------------------------

class Database:
    """Acceso a la base del entorno de prueba con psql dentro del contenedor."""

    def __init__(self, container: str, name: str, user: str):
        self.container = container
        self.name = name
        self.user = user

    def _cmd(self, extra: list[str]) -> list[str]:
        return ["docker", "exec", "-i", self.container, "psql", "-U", self.user, "-d", self.name,
                "-v", "ON_ERROR_STOP=1", *extra]

    def query(self, sql: str, timeout: float = 600) -> list[list[str]]:
        out = subprocess.run(self._cmd(["-At", "-F", "\t"]), input=sql, capture_output=True,
                             text=True, encoding="utf-8", timeout=timeout)
        if out.returncode != 0:
            raise RuntimeError(f"psql falló: {out.stderr.strip()}")
        return [line.split("\t") for line in out.stdout.splitlines() if line.strip()]

    def scalar(self, sql: str, timeout: float = 600) -> str | None:
        rows = self.query(sql, timeout)
        return rows[0][0] if rows and rows[0] else None

    def run_file(self, path: Path, variables: dict[str, int], timeout: float = 7200) -> None:
        args: list[str] = ["-q"]
        for key, value in variables.items():
            args += ["-v", f"{key}={value}"]
        out = subprocess.run(self._cmd(args), input=path.read_text(encoding="utf-8"),
                             capture_output=True, text=True, encoding="utf-8", timeout=timeout)
        if out.returncode != 0:
            raise RuntimeError(f"psql falló con {path.name}: {out.stderr.strip()}")


def docker_stats(containers: list[str]) -> dict[str, dict]:
    if not containers:
        return {}
    out = subprocess.run(["docker", "stats", "--no-stream", "--format", "{{json .}}", *containers],
                         capture_output=True, text=True, encoding="utf-8", timeout=60)
    stats: dict[str, dict] = {}
    for line in out.stdout.splitlines():
        try:
            item = json.loads(line)
        except json.JSONDecodeError:
            continue
        stats[item.get("Container") or item.get("ID") or item.get("Name")] = {
            "name": item.get("Name"),
            "cpu": item.get("CPUPerc"),
            "mem": item.get("MemUsage"),
            "memPerc": item.get("MemPerc"),
        }
    return stats


def parse_mem_perc(value: str | None) -> float | None:
    if not value:
        return None
    try:
        return float(value.strip().rstrip("%"))
    except ValueError:
        return None


def docker_logs_since(container: str, since: str) -> str:
    out = subprocess.run(["docker", "logs", "--since", since, container], capture_output=True,
                         text=True, encoding="utf-8", errors="replace", timeout=120)
    return (out.stdout or "") + (out.stderr or "")


# ---------------------------------------------------------------------------
# HTTP con limitador de tasa
# ---------------------------------------------------------------------------

class TokenBucket:
    """Limitador de tasa: como mucho `rate` pedidos por segundo, con ráfaga `burst`."""

    def __init__(self, rate: float, burst: float = 1.0):
        self.rate = rate
        self.capacity = max(1.0, burst)
        self.tokens = self.capacity
        self.updated = time.monotonic()
        self.lock = threading.Lock()

    def acquire(self) -> None:
        while True:
            with self.lock:
                now = time.monotonic()
                self.tokens = min(self.capacity, self.tokens + (now - self.updated) * self.rate)
                self.updated = now
                if self.tokens >= 1:
                    self.tokens -= 1
                    return
                wait = (1 - self.tokens) / self.rate
            time.sleep(wait)


class HttpClient:
    """Una conexión keep-alive por hilo, con reintentos ante 429/503 según Retry-After."""

    def __init__(self, base_url: str, timeout: float, max_retries: int):
        parsed = urllib.parse.urlparse(base_url)
        self.scheme = parsed.scheme
        self.host = parsed.hostname
        self.port = parsed.port or (443 if parsed.scheme == "https" else 80)
        self.prefix = parsed.path.rstrip("/")
        self.timeout = timeout
        self.max_retries = max_retries
        self.local = threading.local()

    def _conn(self) -> http.client.HTTPConnection:
        conn = getattr(self.local, "conn", None)
        if conn is None:
            cls = http.client.HTTPSConnection if self.scheme == "https" else http.client.HTTPConnection
            conn = cls(self.host, self.port, timeout=self.timeout)
            self.local.conn = conn
        return conn

    def _drop(self) -> None:
        conn = getattr(self.local, "conn", None)
        if conn is not None:
            conn.close()
        self.local.conn = None

    def request(self, method: str, path: str, headers: dict | None = None, body: object = None) -> dict:
        data = None
        hdrs = {"Accept": "application/json", **(headers or {})}
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            hdrs["Content-Type"] = "application/json"
        retries = rate_limited = 0
        start = time.perf_counter()
        while True:
            try:
                conn = self._conn()
                conn.request(method, self.prefix + path, body=data, headers=hdrs)
                resp = conn.getresponse()
                payload = resp.read()
                status = resp.status
                retry_after = resp.getheader("Retry-After")
                if resp.getheader("Connection", "").lower() == "close":
                    self._drop()
            except (socket.timeout, TimeoutError):
                self._drop()
                return {"status": 0, "error": "timeout", "ms": (time.perf_counter() - start) * 1000,
                        "bytes": 0, "retries": retries, "rateLimited": rate_limited}
            except (ConnectionError, http.client.HTTPException, OSError) as exc:
                self._drop()
                if retries < self.max_retries:
                    retries += 1
                    time.sleep(0.2 * retries)
                    continue
                return {"status": 0, "error": type(exc).__name__, "ms": (time.perf_counter() - start) * 1000,
                        "bytes": 0, "retries": retries, "rateLimited": rate_limited}
            if status in (429, 503) and retries < self.max_retries:
                # Respeta el límite del servidor: Retry-After o backoff exponencial con jitter
                rate_limited += 1 if status == 429 else 0
                retries += 1
                try:
                    wait = float(retry_after) if retry_after else 0.5 * 2 ** (retries - 1)
                except ValueError:
                    wait = 0.5 * 2 ** (retries - 1)
                time.sleep(min(wait, 10.0) + random.uniform(0, 0.1))
                continue
            if status == 429:
                rate_limited += 1
            return {"status": status, "ms": (time.perf_counter() - start) * 1000, "bytes": len(payload),
                    "body": payload, "retries": retries, "rateLimited": rate_limited}


def run_open_loop(job, total: int | None, duration: float | None, rate: float, concurrency: int) -> tuple[list[dict], float]:
    """Lanza pedidos a tasa fija (open loop) con el limitador; la latencia se mide desde el
    momento programado, así una espera por saturación cuenta (sin omisión coordinada)."""
    bucket = TokenBucket(rate, burst=1)
    results: list[dict] = []
    lock = threading.Lock()

    def wrapped(seq: int, scheduled: float) -> None:
        res = job(seq)
        res["latencyMs"] = (time.perf_counter() - scheduled) * 1000
        with lock:
            results.append(res)

    started = time.perf_counter()
    with ThreadPoolExecutor(max_workers=concurrency) as pool:
        seq = 0
        while True:
            if total is not None and seq >= total:
                break
            if duration is not None and time.perf_counter() - started >= duration:
                break
            bucket.acquire()
            pool.submit(wrapped, seq, time.perf_counter())
            seq += 1
    return results, time.perf_counter() - started


def summarize(results: list[dict], elapsed: float, ok_statuses: tuple[int, ...]) -> dict:
    lat = [r["latencyMs"] for r in results]
    ok = [r for r in results if r["status"] in ok_statuses]
    errors = [r for r in results if r["status"] not in ok_statuses]
    by_status: dict[str, int] = {}
    for r in results:
        key = str(r["status"]) if r["status"] else r.get("error", "error")
        by_status[key] = by_status.get(key, 0) + 1
    return {
        "requests": len(results),
        "ok": len(ok),
        "errors": len(errors),
        "errorRate": (len(errors) / len(results)) if results else 0.0,
        "timeouts": sum(1 for r in results if r.get("error") == "timeout"),
        "rateLimited": sum(r.get("rateLimited", 0) for r in results),
        "retries": sum(r.get("retries", 0) for r in results),
        "throughput": len(ok) / elapsed if elapsed > 0 else 0.0,
        "p50": percentile(lat, 50), "p95": percentile(lat, 95), "p99": percentile(lat, 99),
        "max": max(lat) if lat else None,
        "avgBytes": (sum(r["bytes"] for r in ok) / len(ok)) if ok else None,
        "byStatus": by_status,
        "seconds": elapsed,
    }


# ---------------------------------------------------------------------------
# Prueba
# ---------------------------------------------------------------------------

class VolumeTest:
    def __init__(self, args: argparse.Namespace):
        self.args = args
        self.db = Database(args.db_container, args.db_name, args.db_user)
        self.http = HttpClient(args.base_url, args.timeout, args.max_retries)
        self.tokens: dict[str, str] = {}
        self.blocks = 0
        self.ingest_seq = 0
        self.ingest_lock = threading.Lock()
        self.report: dict = {
            "startedAt": dt.datetime.now(dt.timezone.utc).isoformat(),
            "config": {k: v for k, v in vars(args).items()},
            "levels": [],
        }

    # -- preparación -------------------------------------------------------

    def current_blocks(self) -> int:
        value = self.db.scalar("select count(*) from company where id between 100000 and 199999;")
        return int(value or 0) // COMPANIES_PER_BLOCK

    def seed_to(self, blocks: int) -> float:
        existing = self.current_blocks()
        if existing >= blocks:
            log(f"La base ya tiene {existing} bloques; no se generan datos.")
            self.blocks = existing
            return 0.0
        start = time.perf_counter()
        for block in range(existing, blocks):
            log(f"Generando bloque {block + 1} de {blocks}...")
            self.db.run_file(SEED_FILE, {
                "from_block": block, "to_block": block + 1,
                "trips_per_vehicle": self.args.trips_per_vehicle,
                "positions_per_vehicle": self.args.positions_per_vehicle,
                "weighings_per_vehicle": self.args.weighings_per_vehicle,
            })
        log("VACUUM ANALYZE...")
        self.db.query("vacuum analyze;", timeout=3600)
        self.blocks = blocks
        return time.perf_counter() - start

    def table_stats(self) -> dict:
        sql = " union all ".join(
            f"select '{t}', (select count(*) from {t}), pg_total_relation_size('{t}')" for t in MAIN_TABLES)
        rows = self.db.query(sql + ";", timeout=1800)
        tables = {r[0]: {"rows": int(r[1]), "bytes": int(r[2])} for r in rows}
        db_bytes = int(self.db.scalar(f"select pg_database_size('{self.args.db_name}');") or 0)
        return {"tables": tables, "databaseBytes": db_bytes}

    def db_counters(self) -> dict:
        row = self.db.query(f"""
            select xact_commit, xact_rollback, deadlocks, temp_files, temp_bytes, conflicts,
                   blks_hit, blks_read
            from pg_stat_database where datname = '{self.args.db_name}';""")[0]
        keys = ["commits", "rollbacks", "deadlocks", "tempFiles", "tempBytes", "conflicts", "blksHit", "blksRead"]
        return {k: int(v) for k, v in zip(keys, row)}

    def login(self, email: str) -> tuple[str | None, float]:
        res = self.http.request("POST", "/auth/login", body={"email": email, "password": PASSWORD})
        token = None
        if res["status"] == 200:
            token = json.loads(res["body"]).get("token")
        return token, res["ms"]

    def prepare_tokens(self) -> dict:
        latencies = []
        for role, email in (("official", "vol-official@volumen.test"),
                            ("admin", "vol-admin@volumen.test"),
                            ("responsible", "vol-resp-1000000@volumen.test")):
            token, ms = self.login(email)
            latencies.append(ms)
            if not token:
                raise RuntimeError(f"No se pudo iniciar sesión con {email}")
            self.tokens[role] = token
        return {"loginP50": percentile(latencies, 50), "loginMax": max(latencies)}

    def auth(self, role: str) -> dict:
        return {"Authorization": f"Bearer {self.tokens[role]}"}

    # -- lecturas -----------------------------------------------------------

    def read_scenarios(self) -> list[tuple[str, str, callable]]:
        companies = self.blocks * COMPANIES_PER_BLOCK
        tpv = self.args.trips_per_vehicle
        vehicles = self.blocks * VEHICLES_PER_BLOCK
        total_trips = vehicles * tpv
        today = dt.date.today()

        def rand_company() -> int:
            return 100000 + random.randrange(companies)

        def rand_trip() -> int:
            return 10000000 + random.randrange(total_trips)

        pages = max(1, total_trips // 20)
        return [
            ("monitoreo_lista", "GET /monitoring/trips (página al azar, 20 por página)",
             lambda: ("official", f"/monitoring/trips?page={random.randrange(min(pages, 500))}&size=20")),
            ("monitoreo_filtros", "GET /monitoring/trips con empresa, estado y fechas",
             lambda: ("official", f"/monitoring/trips?status=FINISHED&companyId={rand_company()}"
                                  f"&from={today - dt.timedelta(days=30)}&to={today}&page=0&size=20")),
            ("monitoreo_detalle", "GET /monitoring/trips/{id} (guía, eventos, pesajes, última posición)",
             lambda: ("official", f"/monitoring/trips/{rand_trip()}")),
            ("casos_lista", "GET /inspection-cases?status=DETECTED (sin paginar)",
             lambda: ("official", "/inspection-cases?status=DETECTED")),
            ("vehiculos_fiscalizar", "GET /inspection/vehicles?companyId= (CU-21, orden por defecto)",
             lambda: ("official", f"/inspection/vehicles?companyId={rand_company()}")),
            ("vehiculos_fiscalizar_estado", "GET /inspection/vehicles?sort=status:asc (CU-21, todas las empresas)",
             lambda: ("official", "/inspection/vehicles?sort=status:asc")),
            ("viajes_empresa", "GET /empresa/viajes (responsable, sin paginar)",
             lambda: ("responsible", "/empresa/viajes")),
            ("auditoria", "GET /admin/auditoria (bitácora)",
             lambda: ("admin", "/admin/auditoria?entityType=VEHICLE")),
            ("publico_permisos", "GET /public/companies/{rut}/permits (anónimo)",
             lambda: (None, f"/public/companies/{rand_company():012d}/permits")),
            ("publico_estadisticas", "GET /public/statistics?year= (anónimo, agregados)",
             lambda: (None, f"/public/statistics?year={today.year}")),
        ]

    def run_reads(self) -> dict:
        out = {}
        for key, label, make in self.read_scenarios():
            def job(_seq: int, make=make) -> dict:
                role, path = make()
                return self.http.request("GET", path, headers=self.auth(role) if role else None)

            warm_role, warm_path = make()  # calentamiento (no se mide)
            self.http.request("GET", warm_path, headers=self.auth(warm_role) if warm_role else None)
            results, elapsed = run_open_loop(job, total=self.args.read_requests, duration=None,
                                             rate=self.args.read_rate, concurrency=self.args.read_concurrency)
            summary = summarize(results, elapsed, (200, 204))
            summary["label"] = label
            out[key] = summary
            log(f"  {key}: p95 {fmt_ms(summary['p95'])} ms, errores {summary['errors']}, "
                f"{fmt_bytes(summary['avgBytes'])} por respuesta")
        return out

    # -- monitoreo durante la escritura -------------------------------------

    def start_sampler(self) -> tuple[threading.Event, list[dict]]:
        stop = threading.Event()
        samples: list[dict] = []
        containers = [c for c in (self.args.app_container, self.args.db_container) if c]

        def loop() -> None:
            while not stop.is_set():
                sample = {"t": time.time()}
                try:
                    row = self.db.query(f"""
                        select (select count(*) from pg_locks where not granted),
                               (select count(*) from pg_stat_activity where datname = '{self.args.db_name}'),
                               (select count(*) from pg_stat_activity where datname = '{self.args.db_name}' and state = 'active'),
                               coalesce((select extract(epoch from max(now() - query_start)) * 1000
                                         from pg_stat_activity
                                         where datname = '{self.args.db_name}' and state = 'active'
                                           and pid <> pg_backend_pid()), 0);""", timeout=30)[0]
                    sample.update(lockWaits=int(row[0]), connections=int(row[1]), activeQueries=int(row[2]),
                                  longestQueryMs=float(row[3]))
                except Exception as exc:  # la muestra no debe cortar la prueba
                    sample["error"] = str(exc)
                try:
                    sample["containers"] = docker_stats(containers)
                except Exception as exc:
                    sample["statsError"] = str(exc)
                samples.append(sample)
                stop.wait(self.args.sample_seconds)

        threading.Thread(target=loop, daemon=True).start()
        return stop, samples

    # -- ingesta de tracking -------------------------------------------------

    def next_position(self) -> tuple[int, dict]:
        with self.ingest_lock:
            seq = self.ingest_seq
            self.ingest_seq += 1
        vehicles = self.blocks * VEHICLES_PER_BLOCK
        node_count = min(vehicles, self.args.ingest_nodes)
        node_id = 1000000 + (seq % node_count) * (vehicles // node_count)
        # Instante único por mensaje: no hay descartes por (vehicle_id, recorded_at)
        recorded = self.ingest_base + dt.timedelta(milliseconds=seq)
        frac = (seq % 600) / 600.0
        lat = ROUTE[0][0] + (ROUTE[1][0] - ROUTE[0][0]) * frac
        lon = ROUTE[0][1] + (ROUTE[1][1] - ROUTE[0][1]) * frac
        body = {"licensePlate": f"VOL{node_id}", "latitude": round(lat, 6), "longitude": round(lon, 6),
                "recordedAt": recorded.isoformat().replace("+00:00", "Z")}
        return node_id, body

    def persisted_positions(self) -> int:
        return int(self.db.scalar(
            f"select count(*) from tracking_position where recorded_at >= '{self.ingest_base.isoformat()}';") or 0)

    def run_ingest(self) -> dict:
        self.ingest_base = (dt.datetime.now(dt.timezone.utc) + dt.timedelta(days=1)).replace(microsecond=0)
        self.ingest_seq = 0
        steps = []
        accepted_total = 0
        started = time.perf_counter()
        knee = None
        for rate in self.args.ingest_rates:
            def job(_seq: int) -> dict:
                node_id, body = self.next_position()
                return self.http.request("POST", "/nodos/tracking/posiciones",
                                         headers={"Authorization": f"Node {node_id}.vol-secret-{node_id}"},
                                         body=body)

            before = self.persisted_positions()
            results, elapsed = run_open_loop(job, total=None, duration=self.args.step_seconds, rate=rate,
                                             concurrency=self.args.ingest_concurrency)
            summary = summarize(results, elapsed, (202,))
            after = self.persisted_positions()
            summary.update(targetRate=rate, persistedDuringStep=after - before,
                           persistedPerSecond=(after - before) / elapsed if elapsed else 0)
            accepted_total += summary["ok"]
            # Sostenible: pocos errores, respuesta rápida, se atiende la tasa pedida y la persistencia
            # acompaña (si no, la cola JMS crece sin límite)
            ok = (summary["errorRate"] <= self.args.max_error_rate
                  and (summary["p95"] or 0) <= self.args.slo_write_p95_ms
                  and summary["throughput"] >= 0.9 * rate
                  and summary["persistedPerSecond"] >= 0.9 * summary["throughput"])
            summary["withinSlo"] = ok
            steps.append(summary)
            log(f"  ingesta {rate}/s: aceptadas {fmt_num(summary['throughput'], 1)}/s, persistidas "
                f"{fmt_num(summary['persistedPerSecond'], 1)}/s, p95 {fmt_ms(summary['p95'])} ms, "
                f"errores {summary['errors']}")
            if not ok:
                knee = rate
                break
        send_end = time.perf_counter()

        # Drenaje de la cola JMS: esperar hasta que se persista todo lo aceptado
        log("  esperando que se persista lo encolado...")
        persisted = self.persisted_positions()
        last_change = time.perf_counter()
        drain_curve = [(0.0, persisted)]
        while persisted < accepted_total and time.perf_counter() - last_change < self.args.drain_idle_seconds:
            time.sleep(2)
            now_count = self.persisted_positions()
            if now_count != persisted:
                persisted = now_count
                last_change = time.perf_counter()
            drain_curve.append((time.perf_counter() - send_end, persisted))
        drained_at = last_change if persisted else send_end
        total_seconds = drained_at - started
        passing = [s for s in steps if s["withinSlo"]]
        return {
            "steps": steps,
            "acceptedTotal": accepted_total,
            "persistedTotal": persisted,
            "lost": max(0, accepted_total - persisted),
            "drainSeconds": max(0.0, drained_at - send_end),
            "endToEndPerSecond": persisted / total_seconds if total_seconds > 0 else 0,
            "maxSustainedRate": passing[-1]["throughput"] if passing else 0,
            "kneeTargetRate": knee,
            "drainCurve": drain_curve[-20:],
        }

    # -- eventos del chofer ---------------------------------------------------

    def run_driver_events(self) -> dict:
        tpv = self.args.trips_per_vehicle
        drivers = []
        login_ms = []
        for v in range(min(self.args.drivers, VEHICLES_PER_BLOCK)):
            token, ms = self.login(f"vol-driver-{2000000 + v}@volumen.test")
            login_ms.append(ms)
            if token:
                drivers.append((token, 10000000 + v * tpv + tpv - 1))
        if not drivers:
            return {"error": "No inició sesión ningún chofer."}
        sent_ids: list[str] = []
        sent_lock = threading.Lock()
        batches: list[tuple[str, list[dict]]] = []
        outcome: dict[str, int] = {}
        reasons: dict[str, int] = {}
        resend_not_duplicate: list[str] = []

        def job(seq: int) -> dict:
            token, trip_id = drivers[seq % len(drivers)]
            resend = bool(batches) and random.random() < self.args.resend_ratio
            if resend:
                token, events = random.choice(batches)  # reenvío del mismo chofer: tiene que ser idempotente
            else:
                now = dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z")
                events = [{"id": str(uuid.uuid4()), "tripId": trip_id, "type": "INCIDENT", "eventAt": now,
                           "description": f"Incidente de volumen {seq}-{i}"} for i in range(self.args.batch_size)]
            res = self.http.request("POST", "/chofer/eventos", headers={"Authorization": f"Bearer {token}"},
                                    body={"events": events})
            res["resend"] = bool(resend)
            if res["status"] != 200:
                return res
            try:
                items = json.loads(res["body"]).get("results") or []
            except (ValueError, AttributeError):
                items = []
            with sent_lock:
                for item in items:
                    kind = str(item.get("result", "")).upper()
                    outcome[kind] = outcome.get(kind, 0) + 1
                    if kind == "REJECTED":
                        reasons[item.get("error") or "?"] = reasons.get(item.get("error") or "?", 0) + 1
                    if resend and kind != "DUPLICATE":
                        resend_not_duplicate.append(item.get("id"))
                    if not resend and kind == "CREATED":
                        sent_ids.append(item.get("id"))
                if not resend:
                    batches.append((token, events))
            return res

        results, elapsed = run_open_loop(job, total=None, duration=self.args.events_seconds,
                                         rate=self.args.events_rate, concurrency=self.args.events_concurrency)
        summary = summarize(results, elapsed, (200,))
        time.sleep(2)
        stored = 0
        for i in range(0, len(sent_ids), 500):
            chunk = sent_ids[i:i + 500]
            ids = ",".join(f"'{x}'" for x in chunk)
            stored += int(self.db.scalar(f"select count(*) from trip_event where id in ({ids});") or 0)
        summary.update(
            drivers=len(drivers), loginP50=percentile(login_ms, 50), loginP95=percentile(login_ms, 95),
            eventsSent=len(sent_ids), eventsStored=stored, eventsLost=len(sent_ids) - stored,
            resends=sum(1 for r in results if r.get("resend")),
            resendsNotDuplicate=len(resend_not_duplicate),
            outcome=outcome, rejectedReasons=reasons,
            eventsPerSecond=len(sent_ids) / elapsed if elapsed else 0,
        )
        log(f"  eventos: {fmt_num(summary['eventsPerSecond'], 1)}/s, p95 {fmt_ms(summary['p95'])} ms, "
            f"guardados {stored}/{len(sent_ids)}")
        return summary

    # -- log del servidor ------------------------------------------------------

    def scan_app_log(self, since: str) -> dict:
        if not self.args.app_container:
            return {}
        text = docker_logs_since(self.args.app_container, since)
        patterns = {
            "severe": r"SEVERE|\"level\"\s*:\s*\"(SEVERE|ERROR)\"|\bERROR\b",
            "timeouts": r"[Tt]ime ?out|timed out|TransactionTimeout|ARJUNA012117",
            "deadlocks": r"deadlock",
            "poolExhausted": r"IJ000453|IJ000655|No managed connections available|pool.*exhausted",
            "outOfMemory": r"OutOfMemoryError|GC overhead",
            "externalGeoCalls": r"Modo degradado (IDE|OSRM)",
            "rateLimited429": r"\b429\b",
        }
        return {k: len(re.findall(p, text)) for k, p in patterns.items()}

    # -- orquestación -------------------------------------------------------

    def run(self) -> dict:
        for blocks in self.args.levels:
            level_start = dt.datetime.now(dt.timezone.utc)
            since = level_start.strftime("%Y-%m-%dT%H:%M:%SZ")
            log(f"=== Nivel {blocks} bloque(s) ===")
            seed_seconds = self.seed_to(blocks)
            tables_before = self.table_stats()
            log(f"  base: {fmt_bytes(tables_before['databaseBytes'])}, "
                f"{fmt_num(tables_before['tables']['tracking_position']['rows'])} posiciones")
            logins = self.prepare_tokens()
            counters_before = self.db_counters()
            log("  lecturas...")
            reads = self.run_reads()
            stop, samples = self.start_sampler()
            try:
                log("  ingesta de tracking (rampa)...")
                ingest = self.run_ingest()
                log("  eventos del chofer...")
                events = self.run_driver_events()
            finally:
                stop.set()
            counters_after = self.db_counters()
            tables_after = self.table_stats()
            delta = {k: counters_after[k] - counters_before[k] for k in counters_before}
            hits, reads_disk = delta["blksHit"], delta["blksRead"]
            delta["cacheHitRatio"] = hits / (hits + reads_disk) if hits + reads_disk else None
            mem_peaks: dict[str, float] = {}
            for s in samples:
                for info in (s.get("containers") or {}).values():
                    perc = parse_mem_perc(info.get("memPerc"))
                    if perc is not None:
                        mem_peaks[info["name"]] = max(mem_peaks.get(info["name"], 0), perc)
            level = {
                "blocks": blocks,
                "seedSeconds": seed_seconds,
                "tables": tables_before,
                "tablesAfter": tables_after,
                "logins": logins,
                "reads": reads,
                "ingest": ingest,
                "events": events,
                "db": {
                    "counters": delta,
                    "maxLockWaits": max((s.get("lockWaits", 0) for s in samples), default=0),
                    "maxConnections": max((s.get("connections", 0) for s in samples), default=0),
                    "maxActiveQueries": max((s.get("activeQueries", 0) for s in samples), default=0),
                    "longestQueryMs": max((s.get("longestQueryMs", 0) for s in samples), default=0),
                    "memPeakPercent": mem_peaks,
                    "lastContainers": samples[-1].get("containers") if samples else {},
                    "growthBytes": tables_after["databaseBytes"] - tables_before["databaseBytes"],
                },
                "appLog": self.scan_app_log(since),
            }
            self.report["levels"].append(level)
            self.save()
        self.report["finishedAt"] = dt.datetime.now(dt.timezone.utc).isoformat()
        self.save()
        return self.report

    def save(self) -> None:
        out = Path(self.args.out_dir)
        out.mkdir(parents=True, exist_ok=True)
        (out / "volumen.json").write_text(json.dumps(self.report, indent=2, default=str), encoding="utf-8")
        (out / "volumen.md").write_text(render_markdown(self.report), encoding="utf-8")


# ---------------------------------------------------------------------------
# Informe
# ---------------------------------------------------------------------------

def render_markdown(report: dict) -> str:
    cfg = report["config"]
    levels = report["levels"]
    slo_read, slo_write, max_err = cfg["slo_read_p95_ms"], cfg["slo_write_p95_ms"], cfg["max_error_rate"]
    lines = [
        "# Prueba de volumen: resultados",
        "",
        f"- Inicio: {report['startedAt']}" + (f" · fin: {report['finishedAt']}" if report.get("finishedAt") else ""),
        f"- Objetivos (SLO): lectura p95 ≤ {slo_read} ms · escritura p95 ≤ {slo_write} ms · "
        f"errores ≤ {max_err:.0%} · pérdida de datos = 0",
        f"- Limitador del cliente: lecturas {cfg['read_rate']}/s ({cfg['read_concurrency']} hilos) · "
        f"ingesta en rampa {', '.join(str(r) for r in cfg['ingest_rates'])}/s ({cfg['ingest_concurrency']} hilos, "
        f"{cfg['step_seconds']} s por escalón) · eventos {cfg['events_rate']}/s",
        "",
    ]
    if not levels:
        return "\n".join(lines + ["Sin niveles completados."])

    # Datos por nivel
    lines += ["## 1. Volumen de datos por nivel", "",
              "| Tabla | " + " | ".join(f"{lv['blocks']} bloque(s)" for lv in levels) + " |",
              "|---|" + "---:|" * len(levels)]
    for table in MAIN_TABLES:
        lines.append(f"| `{table}` | " + " | ".join(fmt_num(lv["tables"]["tables"][table]["rows"]) for lv in levels) + " |")
    lines.append("| **Tamaño de la base** | " + " | ".join(fmt_bytes(lv["tables"]["databaseBytes"]) for lv in levels) + " |")
    lines.append("| Tiempo de carga del nivel | " + " | ".join(f"{fmt_num(lv['seedSeconds'])} s" for lv in levels) + " |")
    lines.append("")

    # Lecturas
    first, last = levels[0], levels[-1]
    growth = (last["tables"]["tables"]["trip"]["rows"] / first["tables"]["tables"]["trip"]["rows"]
              if first["tables"]["tables"]["trip"]["rows"] else None)
    lines += ["## 2. Tiempos de respuesta de lectura (p95, ms)", "",
              "| Consulta | " + " | ".join(f"{lv['blocks']} bl." for lv in levels) + " | Crecimiento | Respuesta (último nivel) | Veredicto |",
              "|---|" + "---:|" * len(levels) + "---:|---:|---|"]
    for key, first_read in first["reads"].items():
        values = [lv["reads"].get(key, {}).get("p95") for lv in levels]
        last_read = last["reads"].get(key, {})
        ratio = (values[-1] / values[0]) if values[0] and values[-1] else None
        verdict = "✅"
        if last_read.get("errorRate", 0) > max_err:
            verdict = f"❌ errores {last_read['errorRate']:.0%}"
        elif values[-1] is not None and values[-1] > slo_read:
            verdict = "❌ supera el SLO"
        elif ratio and growth and growth > 1.5 and ratio > 0.5 * growth:
            verdict = "⚠️ crece con los datos"
        lines.append(f"| {first_read['label']} | " + " | ".join(fmt_ms(v) for v in values)
                     + f" | {('×' + fmt_num(ratio, 1)) if ratio else '—'} | {fmt_bytes(last_read.get('avgBytes'))} | {verdict} |")
    lines += ["", f"Los datos crecieron ×{fmt_num(growth, 1)} entre el primer y el último nivel. "
              "\"Crece con los datos\" marca consultas cuyo p95 aumenta más de la mitad de lo que crecieron "
              "los datos: van a necesitar índice, paginación o caché antes que el resto.", ""]

    # Ingesta
    lines += ["## 3. Throughput de escritura: ingesta de tracking", "",
              "| Nivel | Tasa pedida | Aceptadas/s | Persistidas/s | p95 (ms) | Errores | 429 | ¿Dentro del SLO? |",
              "|---|---:|---:|---:|---:|---:|---:|---|"]
    for lv in levels:
        for step in lv["ingest"]["steps"]:
            lines.append(f"| {lv['blocks']} bl. | {step['targetRate']} | {fmt_num(step['throughput'], 1)} | "
                         f"{fmt_num(step['persistedPerSecond'], 1)} | {fmt_ms(step['p95'])} | {step['errors']} | "
                         f"{step['rateLimited']} | {'✅' if step['withinSlo'] else '❌'} |")
    lines += ["", "| Nivel | Máx. sostenida (aceptadas/s) | Persistidas/s (promedio de toda la rampa) | Drenaje de la cola | Aceptadas | Persistidas | Perdidas | Equivale a camiones (1 posición cada 30 s) |",
              "|---|---:|---:|---:|---:|---:|---:|---:|"]
    for lv in levels:
        ing = lv["ingest"]
        trucks = ing["maxSustainedRate"] * 30
        lines.append(f"| {lv['blocks']} bl. | {fmt_num(ing['maxSustainedRate'], 1)} | {fmt_num(ing['endToEndPerSecond'], 1)} | "
                     f"{fmt_num(ing['drainSeconds'], 1)} s | {fmt_num(ing['acceptedTotal'])} | {fmt_num(ing['persistedTotal'])} | "
                     f"{'✅ 0' if ing['lost'] == 0 else '❌ ' + fmt_num(ing['lost'])} | {fmt_num(trucks)} |")
    lines += ["", "La API responde 202 al encolar en JMS; \"persistidas\" cuenta las filas que ya escribió el MDB. "
              "Si las aceptadas superan a las persistidas, la cola crece y el retraso de la fiscalización también.", ""]

    # Eventos
    lines += ["## 4. Escritura de eventos del chofer (lotes idempotentes)", "",
              "| Nivel | Lotes/s | Eventos/s | p95 (ms) | Errores | Creados | Guardados | Rechazados | Reenvíos (no duplicados) | Login p95 (ms) |",
              "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|"]
    for lv in levels:
        ev = lv["events"]
        if "error" in ev:
            lines.append(f"| {lv['blocks']} bl. | {ev['error']} |||||||| ")
            continue
        lost_mark = "" if ev["eventsLost"] == 0 else f" (❌ {ev['eventsLost']} perdidos)"
        lines.append(f"| {lv['blocks']} bl. | {fmt_num(ev['throughput'], 1)} | {fmt_num(ev['eventsPerSecond'], 1)} | "
                     f"{fmt_ms(ev['p95'])} | {ev['errors']} | {fmt_num(ev['eventsSent'])} | {fmt_num(ev['eventsStored'])}{lost_mark} | "
                     f"{ev['outcome'].get('REJECTED', 0)} | {ev['resends']} ({ev['resendsNotDuplicate']}) | {fmt_ms(ev['loginP95'])} |")
    lines.append("")

    # Base de datos
    lines += ["## 5. Capacidad y estabilidad de la base", "",
              "| Nivel | Deadlocks | Rollbacks | Esperas por bloqueo (máx.) | Conexiones (máx.) | Consulta más larga | Archivos temporales | Cache hit | Crecimiento del disco | Memoria (pico) |",
              "|---|---:|---:|---:|---:|---:|---:|---:|---:|---|"]
    for lv in levels:
        d = lv["db"]
        c = d["counters"]
        mem = ", ".join(f"{n}: {fmt_num(p, 1)} %" for n, p in d["memPeakPercent"].items()) or "—"
        lines.append(f"| {lv['blocks']} bl. | {c['deadlocks']} | {c['rollbacks']} | {d['maxLockWaits']} | {d['maxConnections']} | "
                     f"{fmt_ms(d['longestQueryMs'])} ms | {c['tempFiles']} ({fmt_bytes(c['tempBytes'])}) | "
                     f"{fmt_num((c['cacheHitRatio'] or 0) * 100, 1)} % | {fmt_bytes(d['growthBytes'])} | {mem} |")
    lines += ["", "| Nivel | Errores en el log | Timeouts | Pool de conexiones agotado | OutOfMemory | Llamadas a IDE/OSRM |",
              "|---|---:|---:|---:|---:|---:|"]
    for lv in levels:
        a = lv.get("appLog") or {}
        lines.append(f"| {lv['blocks']} bl. | {a.get('severe', '—')} | {a.get('timeouts', '—')} | {a.get('poolExhausted', '—')} | "
                     f"{a.get('outOfMemory', '—')} | {a.get('externalGeoCalls', '—')} |")
    lines.append("")

    # Rate limits
    total_429 = sum(r.get("rateLimited", 0) for lv in levels for r in lv["reads"].values())
    total_429 += sum(s.get("rateLimited", 0) for lv in levels for s in lv["ingest"]["steps"])
    total_429 += sum(lv["events"].get("rateLimited", 0) for lv in levels if "error" not in lv["events"])
    geo = sum((lv.get("appLog") or {}).get("externalGeoCalls", 0) for lv in levels)
    lines += ["## 6. Rate limits", "",
              f"- Respuestas 429 recibidas: **{total_429}**. carga.uy no tiene límite de tasa propio: "
              "ningún endpoint protege a la base de un cliente que mande más de lo que el MDB y PostgreSQL procesan.",
              f"- Intentos de llamar a IDE u OSRM durante la prueba: **{geo}** (el entorno las apunta a una dirección "
              "local cerrada; los viajes sintéticos ya tienen ruta guardada).",
              "- El cliente respetó su propio limitador (token bucket) y, ante 429/503, `Retry-After` o backoff exponencial.",
              ""]
    return "\n".join(lines)


# ---------------------------------------------------------------------------

def parse_args(argv: list[str]) -> argparse.Namespace:
    p = argparse.ArgumentParser(description="Prueba de volumen de carga.uy")
    p.add_argument("--base-url", default="http://127.0.0.1:18480/carga-uy/api")
    p.add_argument("--db-container", required=True)
    p.add_argument("--app-container", default="")
    p.add_argument("--db-name", default="carga_volume")
    p.add_argument("--db-user", default="postgres")
    p.add_argument("--levels", default="1,4,10",
                   help="Bloques acumulados por nivel (1 bloque ≈ 20 empresas, 500 vehículos, 20.000 viajes, 500.000 posiciones)")
    p.add_argument("--trips-per-vehicle", type=int, default=40)
    p.add_argument("--positions-per-vehicle", type=int, default=1000)
    p.add_argument("--weighings-per-vehicle", type=int, default=20)
    p.add_argument("--read-requests", type=int, default=40)
    p.add_argument("--read-rate", type=float, default=5.0)
    p.add_argument("--read-concurrency", type=int, default=4)
    p.add_argument("--ingest-rates", default="25,50,100,200,400")
    p.add_argument("--ingest-nodes", type=int, default=2000, help="Cantidad de camiones (nodos GPS) que reportan")
    p.add_argument("--ingest-concurrency", type=int, default=32)
    p.add_argument("--step-seconds", type=float, default=15)
    p.add_argument("--drain-idle-seconds", type=float, default=30)
    p.add_argument("--events-rate", type=float, default=10)
    p.add_argument("--events-seconds", type=float, default=20)
    p.add_argument("--events-concurrency", type=int, default=8)
    p.add_argument("--drivers", type=int, default=20)
    p.add_argument("--batch-size", type=int, default=5)
    p.add_argument("--resend-ratio", type=float, default=0.1)
    p.add_argument("--timeout", type=float, default=30)
    p.add_argument("--max-retries", type=int, default=3)
    p.add_argument("--sample-seconds", type=float, default=3)
    p.add_argument("--slo-read-p95-ms", type=float, default=1000)
    p.add_argument("--slo-write-p95-ms", type=float, default=500)
    p.add_argument("--max-error-rate", type=float, default=0.01)
    p.add_argument("--out-dir", default=str(Path.cwd() / "target" / "volume"))
    p.add_argument("--allow-remote", action="store_true",
                   help="Permite correr contra un host que no sea local (nunca contra Antel en uso)")
    args = p.parse_args(argv)
    args.levels = sorted({int(x) for x in str(args.levels).split(",") if x.strip()})
    args.ingest_rates = [float(x) if "." in x else int(x) for x in str(args.ingest_rates).split(",") if x.strip()]
    host = urllib.parse.urlparse(args.base_url).hostname or ""
    if host not in ("localhost", "127.0.0.1", "::1") and not args.allow_remote:
        p.error(f"{host} no es local. La prueba genera mucho tráfico y datos: usá --allow-remote solo "
                "en un entorno descartable propio.")
    return args


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    test = VolumeTest(args)
    try:
        test.run()
    except KeyboardInterrupt:
        log("Interrumpida: se guarda lo medido hasta ahora.")
        test.save()
        return 130
    log(f"Informe: {Path(args.out_dir) / 'volumen.md'}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
