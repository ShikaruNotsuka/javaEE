package uy.cargauy.ejb;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@ApplicationScoped
public class ObservabilityMetricsBean {

    private final AtomicLong posicionesIngeridas = new AtomicLong(0);
    private final AtomicLong pesajesGuardados = new AtomicLong(0);
    private final AtomicLong casosDetectados = new AtomicLong(0);
    private final AtomicLong erroresBalanzas = new AtomicLong(0);

    public long incrementPosicionesIngeridas() {
        return posicionesIngeridas.incrementAndGet();
    }

    public long incrementPesajesGuardados() {
        return pesajesGuardados.incrementAndGet();
    }

    public long incrementCasosDetectados() {
        return casosDetectados.incrementAndGet();
    }

    public long incrementErroresBalanzas() {
        return erroresBalanzas.incrementAndGet();
    }

    public long getPosicionesIngeridas() {
        return posicionesIngeridas.get();
    }

    public long getPesajesGuardados() {
        return pesajesGuardados.get();
    }

    public long getCasosDetectados() {
        return casosDetectados.get();
    }

    public long getErroresBalanzas() {
        return erroresBalanzas.get();
    }

    public Map<String, Long> snapshot() {
        Map<String, Long> counters = new LinkedHashMap<>();
        counters.put("posiciones_ingeridas", posicionesIngeridas.get());
        counters.put("pesajes_guardados", pesajesGuardados.get());
        counters.put("casos_detectados", casosDetectados.get());
        counters.put("errores_balanzas", erroresBalanzas.get());
        return Collections.unmodifiableMap(counters);
    }
}
