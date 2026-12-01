package com.example.bbettercalendar.usage;

import com.example.bbettercalendar.limits.LimitEvaluator;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Fuente de uso: milisegundos en primer plano de un ambito (un paquete o {@link #PHONE}) entre dos
 * instantes. Java puro (sin android) para poder probarla con intervalos falsos.
 */
public interface UsageSource {

    /** Ambito de todo el movil: suma todos los paquetes menos los exentos. */
    String PHONE = "@phone";

    /** Milisegundos en primer plano del ambito dentro de [fromMillis, toMillis). */
    long foregroundMillis(String scope, long fromMillis, long toMillis);

    /**
     * Varios ambitos del mismo intervalo. La fuente real lo resuelve con una sola consulta al
     * sistema; la implementacion por defecto pregunta ambito a ambito.
     */
    default Map<String, Long> foregroundMillis(Collection<String> scopes, long fromMillis,
                                               long toMillis) {
        Map<String, Long> out = new HashMap<>();
        for (String scope : scopes) {
            out.put(scope, foregroundMillis(scope, fromMillis, toMillis));
        }
        return out;
    }

    /** Vista de un ambito como el {@link LimitEvaluator.Usage} que consume el evaluador. */
    default LimitEvaluator.Usage forScope(final String scope) {
        return (from, to) -> foregroundMillis(scope, from, to);
    }
}
