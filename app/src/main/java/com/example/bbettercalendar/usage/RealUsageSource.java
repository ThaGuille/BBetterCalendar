package com.example.bbettercalendar.usage;

import com.example.bbettercalendar.limits.LimitClocks;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Fuente real: una consulta de milisegundos por paquete ({@code UsageStatsRepository
 * .foregroundMillis}) por intervalo. App y movil del mismo intervalo se responden con esa unica
 * consulta; el movil suma todos los paquetes menos los exentos.
 */
public final class RealUsageSource implements UsageSource {

    /** Consulta cara al sistema: milisegundos en primer plano por paquete en [begin, end). */
    public interface Query {
        Map<String, Long> foregroundMillis(long begin, long end);

        /**
         * Igual, pero recorriendo los eventos desde walkFrom (<= begin) y recortando a
         * [begin, end): asi cuenta la sesion abierta antes de begin. Por defecto ignora walkFrom.
         */
        default Map<String, Long> foregroundMillis(long walkFrom, long begin, long end) {
            return foregroundMillis(begin, end);
        }
    }

    /** Inicio del dia local anterior al instante dado (si es medianoche, el del dia anterior). */
    private static long walkStart(long fromMillis) {
        return walkStart(LimitClocks.current().zone(), fromMillis);
    }

    /** Igual, con la zona dada (la del reloj del llamador). */
    public static long walkStart(ZoneId zone, long fromMillis) {
        return Instant.ofEpochMilli(fromMillis - 1).atZone(zone).toLocalDate()
                .atStartOfDay(zone).toInstant().toEpochMilli();
    }

    private final Query query;
    private final Supplier<Set<String>> exempt;

    public RealUsageSource(Query query, Supplier<Set<String>> exempt) {
        this.query = query;
        this.exempt = exempt;
    }

    @Override
    public long foregroundMillis(String scope, long fromMillis, long toMillis) {
        return foregroundMillis(Collections.singleton(scope), fromMillis, toMillis).get(scope);
    }

    @Override
    public Map<String, Long> foregroundMillis(Collection<String> scopes, long fromMillis,
                                              long toMillis) {
        Map<String, Long> out = new HashMap<>();
        if (scopes.isEmpty()) return out;
        Map<String, Long> perPackage = toMillis > fromMillis
                ? query.foregroundMillis(walkStart(fromMillis), fromMillis, toMillis) : null;
        Set<String> skip = null;
        for (String scope : scopes) {
            long sum = 0L;
            if (perPackage != null) {
                if (PHONE.equals(scope)) {
                    if (skip == null) skip = exempt.get();
                    for (Map.Entry<String, Long> e : perPackage.entrySet()) {
                        if (!skip.contains(e.getKey())) sum += e.getValue();
                    }
                } else {
                    Long v = perPackage.get(scope);
                    if (v != null) sum = v;
                }
            }
            out.put(scope, sum);
        }
        return out;
    }
}
