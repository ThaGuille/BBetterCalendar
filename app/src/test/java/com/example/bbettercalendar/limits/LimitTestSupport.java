package com.example.bbettercalendar.limits;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Soporte de los tests: reloj falso, uso falso y constructor de instantes. */
final class LimitTestSupport {

    static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private LimitTestSupport() {
    }

    /** Instante de la hora de pared indicada en Europe/Madrid (en ambiguos, el primero). */
    static long at(int year, int month, int day, int hour, int minute, int second) {
        return LocalDateTime.of(year, month, day, hour, minute, second)
                .atZone(MADRID).toInstant().toEpochMilli();
    }

    static long at(int year, int month, int day, int hour, int minute) {
        return at(year, month, day, hour, minute, 0);
    }

    /** Texto HH:mm de un instante en Madrid, para aserciones legibles. */
    static String hm(long millis) {
        return java.time.Instant.ofEpochMilli(millis).atZone(MADRID)
                .toLocalDateTime().toString();
    }

    static final class FakeClock implements LimitClock {
        long now;
        final ZoneId zone;

        FakeClock(long now) {
            this(now, MADRID);
        }

        FakeClock(long now, ZoneId zone) {
            this.now = now;
            this.zone = zone;
        }

        @Override
        public long nowMillis() {
            return now;
        }

        @Override
        public ZoneId zone() {
            return zone;
        }
    }

    /** Uso falso: suma lo que se solapa de unos intervalos de primer plano con la consulta. */
    static final class FakeUsage implements LimitEvaluator.Usage {
        private final List<long[]> intervals = new ArrayList<>();

        FakeUsage add(long from, long to) {
            intervals.add(new long[]{from, to});
            return this;
        }

        /** Uso de {@code minutes} minutos que acaba justo en {@code endMillis}. */
        FakeUsage endingAt(long endMillis, int minutes) {
            return add(endMillis - minutes * 60_000L, endMillis);
        }

        @Override
        public long foregroundMillis(long fromMillis, long toMillis) {
            long sum = 0;
            for (long[] i : intervals) {
                long s = Math.max(i[0], fromMillis);
                long e = Math.min(i[1], toMillis);
                if (e > s) sum += e - s;
            }
            return sum;
        }
    }
}
