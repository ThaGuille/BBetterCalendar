package com.example.bbettercalendar.usage;

import java.util.HashMap;
import java.util.Map;

/**
 * Reconstruccion pura (sin android) de intervalos de primer plano a partir del flujo de eventos.
 * Solo UNA app esta en primer plano a la vez: un MOVE_TO_FOREGROUND cierra la anterior en ese
 * instante, y el intervalo que sigue abierto al final se cierra en min(end, ahora) con el "ahora"
 * recibido (el del reloj inyectado), nunca con System.currentTimeMillis.
 */
public final class ForegroundIntervals {

    public static final int TYPE_FOREGROUND = 1;
    public static final int TYPE_BACKGROUND = 2;

    /** Evento reducido: paquete, tipo (TYPE_*) e instante. */
    public static final class Event {
        public final String pkg;
        public final int type;
        public final long time;

        public Event(String pkg, int type, long time) {
            this.pkg = pkg;
            this.type = type;
            this.time = time;
        }
    }

    /** Recibe cada intervalo reconstruido (sin recortar). */
    public interface Sink {
        void onInterval(String pkg, long start, long stop);
    }

    private ForegroundIntervals() {
    }

    /** Un evento tras otro; llamar a {@link #finish} al terminar. Mantiene la maquina de estados. */
    public static final class Walker {
        private final Sink sink;
        private String currentPkg;
        private long currentSince;

        public Walker(Sink sink) {
            this.sink = sink;
        }

        public void accept(String pkg, int type, long time) {
            if (pkg == null) return;
            if (type == TYPE_FOREGROUND) {
                if (currentPkg != null) sink.onInterval(currentPkg, currentSince, time);
                currentPkg = pkg;
                currentSince = time;
            } else if (type == TYPE_BACKGROUND) {
                if (pkg.equals(currentPkg)) {
                    sink.onInterval(currentPkg, currentSince, time);
                    currentPkg = null;
                }
            }
        }

        /** Cierra el intervalo abierto en min(end, now): no se cuenta tiempo futuro. */
        public void finish(long end, long now) {
            if (currentPkg != null) {
                sink.onInterval(currentPkg, currentSince, Math.min(end, now));
                currentPkg = null;
            }
        }
    }

    /** Recorre los eventos y entrega los intervalos; el abierto se cierra en min(end, now). */
    public static void reconstruct(Iterable<Event> events, long end, long now, Sink sink) {
        Walker walker = new Walker(sink);
        for (Event e : events) walker.accept(e.pkg, e.type, e.time);
        walker.finish(end, now);
    }

    /** Milisegundos por paquete dentro de [begin, end), con cada intervalo recortado a ese rango. */
    public static Map<String, Long> totals(Iterable<Event> events, long begin, long end, long now) {
        final Map<String, Long> totals = new HashMap<>();
        if (end <= begin) return totals;
        reconstruct(events, end, now, (pkg, start, stop) -> {
            long s = Math.max(start, begin);
            long e = Math.min(stop, end);
            if (e > s) {
                Long prev = totals.get(pkg);
                totals.put(pkg, (prev == null ? 0L : prev) + (e - s));
            }
        });
        return totals;
    }
}
