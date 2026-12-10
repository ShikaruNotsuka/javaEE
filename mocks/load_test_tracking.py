import concurrent.futures
import math
import os
import time
import uuid
import requests


def _calculate_p95(latencies):
    if not latencies:
        return 0.0
    ordered = sorted(latencies)
    index = max(0, math.ceil(0.95 * len(ordered)) - 1)
    return round(ordered[index], 2)


def _run_get_endpoint_load(
    endpoint_url,
    total_requests=60,
    max_concurrency=10,
    auth_header=None,
    timeout_sec=5.0,
):
    success_count = 0
    error_count = 0
    latencies = []

    global_start = time.time()

    def send_get(index):
        headers = {
            "Accept": "application/json",
            "X-Correlation-ID": str(uuid.uuid4()),
        }
        if auth_header:
            headers["Authorization"] = auth_header

        start_time = time.time()
        try:
            response = requests.get(endpoint_url, headers=headers, timeout=timeout_sec)
            duration = (time.time() - start_time) * 1000
            return response.status_code, duration
        except Exception:
            duration = (time.time() - start_time) * 1000
            return 0, duration

    with concurrent.futures.ThreadPoolExecutor(max_workers=max_concurrency) as executor:
        futures = [executor.submit(send_get, i) for i in range(total_requests)]
        for future in concurrent.futures.as_completed(futures):
            status_code, latency = future.result()
            latencies.append(latency)
            if 200 <= status_code < 300:
                success_count += 1
            else:
                error_count += 1

    total_time = time.time() - global_start
    avg_latency = sum(latencies) / len(latencies) if latencies else 0.0

    return {
        "endpoint": endpoint_url,
        "totalRequests": total_requests,
        "concurrency": max_concurrency,
        "totalTimeSec": round(total_time, 2),
        "successCount": success_count,
        "errorCount": error_count,
        "avgLatencyMs": round(avg_latency, 2),
        "p95LatencyMs": _calculate_p95(latencies),
        "throughput": round(total_requests / total_time, 2) if total_time > 0 else 0.0,
    }


def run_load_test(total_requests=100, max_concurrency=15, target_url=None, node_credential=None):
    if not target_url:
        target_url = "http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones"
    if not node_credential:
        node_credential = "101.secretgps123"

    success_count = 0
    error_count = 0
    latencies = []

    global_start = time.time()

    def send_pulse(index):
        correlation_id = str(uuid.uuid4())
        headers = {
            "Content-Type": "application/json",
            "Authorization": f"Node {node_credential}",
            "X-Correlation-ID": correlation_id,
        }
        payload = {
            "tripId": 1 + (index % 5),
            "vehicleId": 1 + (index % 3),
            "licensePlate": f"ATP {1234 + (index % 10)}",
            "peripheralNodeId": 101,
            "nodeType": "TRACKING",
            "latitude": -34.8833 + (index * 0.0001),
            "longitude": -56.1667 + (index * 0.0001),
            "recordedAt": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
            "events": [
                {
                    "type": "LOCATION_UPDATE",
                    "eventAt": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
                    "payloadValue": "-34.8833,-56.1667",
                    "description": f"Carga P1 #{index}",
                }
            ],
        }

        start_time = time.time()
        try:
            response = requests.post(target_url, json=payload, headers=headers, timeout=5.0)
            duration = (time.time() - start_time) * 1000
            return response.status_code, duration
        except Exception:
            duration = (time.time() - start_time) * 1000
            return 0, duration

    with concurrent.futures.ThreadPoolExecutor(max_workers=max_concurrency) as executor:
        futures = [executor.submit(send_pulse, i) for i in range(total_requests)]
        for future in concurrent.futures.as_completed(futures):
            status_code, latency = future.result()
            latencies.append(latency)
            if status_code in (200, 201, 204):
                success_count += 1
            else:
                error_count += 1

    total_time = time.time() - global_start
    avg_latency = sum(latencies) / len(latencies) if latencies else 0.0

    return {
        "totalRequests": total_requests,
        "concurrency": max_concurrency,
        "totalTimeSec": round(total_time, 2),
        "successCount": success_count,
        "errorCount": error_count,
        "avgLatencyMs": round(avg_latency, 2),
        "p95LatencyMs": _calculate_p95(latencies),
        "throughput": round(total_requests / total_time, 2) if total_time > 0 else 0.0,
    }


def run_p1_suite(
    base_api_url="http://localhost:8080/carga-uy/api",
    node_credential="101.secretgps123",
    auth_header=None,
    tracking_requests=100,
    read_requests=60,
    max_concurrency=15,
):
    base = base_api_url.rstrip("/")
    tracking_url = f"{base}/nodos/tracking/posiciones"
    cases_url = f"{base}/inspection-cases"
    monitoring_url = f"{base}/monitoring/trips"

    tracking_summary = run_load_test(
        total_requests=tracking_requests,
        max_concurrency=max_concurrency,
        target_url=tracking_url,
        node_credential=node_credential,
    )

    read_concurrency = min(max_concurrency, 10)
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        cases_future = pool.submit(
            _run_get_endpoint_load,
            cases_url,
            read_requests,
            read_concurrency,
            auth_header,
        )
        monitoring_future = pool.submit(
            _run_get_endpoint_load,
            monitoring_url,
            read_requests,
            read_concurrency,
            auth_header,
        )
        cases_summary = cases_future.result()
        monitoring_summary = monitoring_future.result()

    return {
        "trackingIngestion": tracking_summary,
        "inspectionCasesList": cases_summary,
        "monitoringTrips": monitoring_summary,
    }


if __name__ == "__main__":
    api_base = os.getenv("CARGA_API_BASE_URL", "http://localhost:8080/carga-uy/api")
    node_cred = os.getenv("NODE_CREDENTIAL", "101.secretgps123")
    bearer_or_auth = os.getenv("API_AUTH_HEADER")
    total_trk = int(os.getenv("TRACKING_REQUESTS", "100"))
    total_read = int(os.getenv("READ_REQUESTS", "60"))
    concurrency = int(os.getenv("MAX_CONCURRENCY", "15"))

    report = run_p1_suite(
        base_api_url=api_base,
        node_credential=node_cred,
        auth_header=bearer_or_auth,
        tracking_requests=total_trk,
        read_requests=total_read,
        max_concurrency=concurrency,
    )

    for section, metrics in report.items():
        print(f"=== {section} ===")
        for key, value in metrics.items():
            print(f"  {key}: {value}")
