package com.example.bbettercalendar.usage.limits;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.LimitState;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleState;
import com.example.bbettercalendar.limits.Tramo;
import com.example.bbettercalendar.usage.UsageSource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Decide que avisar y cuando, en Java puro (la hora llega por {@link LimitClock}, el uso por
 * {@link UsageSource}, las marcas por {@link Marks}). Dos avisos por limite y tramo, cada uno una
 * sola vez: "antes" (faltan los minutos de aviso previo de la regla) y "agotado". Se repiten en el
 * tramo siguiente porque la marca se identifica por ambito, periodo e inicio del tramo. "Agotado"
 * sale del mismo {@link LimitEvaluator} que usa el motor: no se calcula aqui por segunda vez.
 */
public final class LimitWarnPlanner {

    /** Sondeo cuando no se conoce el uso (sin acceso de uso, o justo tras cambiar una regla). */
    public static final long CHECK_INTERVAL_MILLIS = 5 * 60_000L;
    /**
     * Espera maxima de un tick que si conoce el uso: red de seguridad por si el uso contado cambia sin
     * que nadie llame a UsageLimitScheduler.arm(). Los cambios de reglas y de las apps siempre
     * permitidas si lo llaman.
     */
    public static final long MAX_WAIT_MILLIS = 30 * 60_000L;
    /** Espera minima: el retraso maximo de un aviso, y evita ticks seguidos cerca del umbral. */
    public static final long MIN_WAIT_MILLIS = 60_000L;

    public enum Kind { BEFORE, REACHED }

    /** Marcas de "ya avisado": por tipo, ambito, periodo e inicio de tramo. */
    public interface Marks {
        boolean has(Kind kind, String target, int periodHours, long tramoStartMillis);

        void mark(Kind kind, String target, int periodHours, long tramoStartMillis);
    }

    /** Un aviso pendiente de enviar. */
    public static final class Warning {
        private final Kind kind;
        private final String target;
        private final LimitSpec limit;
        private final Tramo tramo;
        private final int minutesLeft;
        private final long releaseAtMillis;
        private final boolean returnsTomorrow;

        Warning(Kind kind, String target, LimitSpec limit, Tramo tramo, int minutesLeft,
                long releaseAtMillis, boolean returnsTomorrow) {
            this.kind = kind;
            this.target = target;
            this.limit = limit;
            this.tramo = tramo;
            this.minutesLeft = minutesLeft;
            this.releaseAtMillis = releaseAtMillis;
            this.returnsTomorrow = returnsTomorrow;
        }

        public Kind kind() {
            return kind;
        }

        public String target() {
            return target;
        }

        public LimitSpec limit() {
            return limit;
        }

        public Tramo tramo() {
            return tramo;
        }

        /** Minutos que faltan (al menos 1) en un aviso "antes"; 0 en "agotado". */
        public int minutesLeft() {
            return minutesLeft;
        }

        /**
         * Hora de vuelta si esta agotado: la del limite (LimitState.releaseAtMillis), el final del
         * tramo recortado al final del horario de la regla; la misma que la portada.
         */
        public long releaseAtMillis() {
            return releaseAtMillis;
        }

        /** True si la vuelta cae otro dia local que ahora (como CoverNote en la portada). */
        public boolean returnsTomorrow() {
            return returnsTomorrow;
        }
    }

    /** Un aviso ya enviado, sin su tramo: identifica su marca y su notificacion. */
    public static final class Sent {
        public final Kind kind;
        public final String target;
        public final int periodHours;

        public Sent(Kind kind, String target, int periodHours) {
            this.kind = kind;
            this.target = target;
            this.periodHours = periodHours;
        }

        /** La regla que lo causo sigue ahi: vigilada y con un limite de ese periodo. */
        public boolean isWatched(List<RuleSpec> watched) {
            for (RuleSpec r : watched) {
                if (!r.target().equals(target)) continue;
                for (LimitSpec l : r.limits()) if (l.periodHours() == periodHours) return true;
            }
            return false;
        }
    }

    /**
     * Resultado de un tick: avisos a enviar, avisos enviados que ya no son verdad y proxima alarma (0 si
     * no queda nada que vigilar).
     */
    public static final class Plan {
        private final List<Warning> warnings;
        private final List<Sent> outdated;
        private final long nextAlarmMillis;

        Plan(List<Warning> warnings, List<Sent> outdated, long nextAlarmMillis) {
            this.warnings = Collections.unmodifiableList(warnings);
            this.outdated = Collections.unmodifiableList(outdated);
            this.nextAlarmMillis = nextAlarmMillis;
        }

        public List<Warning> warnings() {
            return warnings;
        }

        /** Avisos de este tramo que un limite subido ha dejado sin sentido: se retiran y vuelven a tocar. */
        public List<Sent> outdated() {
            return outdated;
        }

        public long nextAlarmMillis() {
            return nextAlarmMillis;
        }
    }

    private final LimitClock clock;

    public LimitWarnPlanner(LimitClock clock) {
        this.clock = clock;
    }

    /** Reglas que hay que vigilar: encendidas y con algun limite. */
    public static List<RuleSpec> watched(List<RuleSpec> rules) {
        List<RuleSpec> out = new ArrayList<>();
        for (RuleSpec r : rules) {
            if (r.enabled() && !r.limits().isEmpty()) out.add(r);
        }
        return out;
    }

    /**
     * Las de {@link #watched(List)} sin las de apps que nunca se tapan (una regla sobre Ajustes guardada
     * antes): no se puede avisar de un bloqueo que no llega. La del movil se queda siempre.
     */
    public static List<RuleSpec> watched(List<RuleSpec> rules, Set<String> neverBlocked) {
        List<RuleSpec> out = watched(rules);
        out.removeIf(r -> !RuleSpec.PHONE.equals(r.target()) && neverBlocked.contains(r.target()));
        return out;
    }

    /**
     * Proxima alarma: lo que llegue antes entre ahora + 5 min y el final del tramo mas cercano de
     * cualquier limite vigilado. 0 si no hay nada que vigilar.
     */
    public long nextAlarmMillis(List<RuleSpec> rules) {
        long now = clock.nowMillis();
        ZoneId zone = clock.zone();
        long next = Long.MAX_VALUE;
        for (RuleSpec rule : watched(rules)) {
            for (LimitSpec limit : rule.limits()) {
                next = Math.min(next, Tramo.containing(now, zone, limit.periodHours()).endMillis());
            }
        }
        if (next == Long.MAX_VALUE) return 0L;
        return Math.min(now + CHECK_INTERVAL_MILLIS, next);
    }

    /**
     * Decide los avisos de este tick y la alarma siguiente. Hace como mucho una consulta de uso
     * por intervalo distinto (las reglas con el mismo periodo y horario comparten consulta) y
     * congela la hora al empezar para que las dos pasadas vean el mismo instante.
     */
    public Plan plan(List<RuleSpec> allRules, UsageSource source, Marks marks) {
        final long now = clock.nowMillis();
        final ZoneId zone = clock.zone();
        LimitClock frozen = new LimitClock() {
            @Override
            public long nowMillis() {
                return now;
            }

            @Override
            public ZoneId zone() {
                return zone;
            }
        };
        List<RuleSpec> rules = watched(allRules);
        LimitEvaluator evaluator = new LimitEvaluator(frozen);

        // Pasada 1: que intervalos hacen falta (sin gastar consultas de uso).
        Map<String, Set<String>> scopesByWindow = new LinkedHashMap<>();
        for (final RuleSpec rule : rules) {
            evaluator.evaluate(rule, (from, to) -> {
                Set<String> scopes = scopesByWindow.get(from + ":" + to);
                if (scopes == null) {
                    scopes = new LinkedHashSet<>();
                    scopesByWindow.put(from + ":" + to, scopes);
                }
                scopes.add(rule.target());
                return 0L;
            });
        }
        // Una consulta por intervalo distinto.
        final Map<String, Long> used = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> window : scopesByWindow.entrySet()) {
            String[] ft = window.getKey().split(":");
            long from = Long.parseLong(ft[0]);
            long to = Long.parseLong(ft[1]);
            Map<String, Long> byScope = source.foregroundMillis(window.getValue(), from, to);
            for (String scope : window.getValue()) {
                Long v = byScope.get(scope);
                used.put(scope + "@" + window.getKey(), v == null ? 0L : v);
            }
        }

        // Pasada 2: el estado real de cada limite y los avisos que tocan.
        List<Warning> warnings = new ArrayList<>();
        List<Sent> outdated = new ArrayList<>();
        long next = Long.MAX_VALUE;
        for (final RuleSpec rule : rules) {
            RuleState state = evaluator.evaluate(rule,
                    (from, to) -> {
                        Long v = used.get(rule.target() + "@" + from + ":" + to);
                        return v == null ? 0L : v;
                    });
            for (LimitState ls : state.limits()) {
                addOutdated(rule, ls, marks, outdated);
                Warning w = warningFor(rule, ls, now, zone, marks);
                if (w != null) warnings.add(w);
                next = Math.min(next, earliestNewsMillis(rule, ls, now, zone));
            }
        }
        if (next == Long.MAX_VALUE) return new Plan(warnings, outdated, 0L);
        return new Plan(warnings, outdated,
                Math.min(now + MAX_WAIT_MILLIS, Math.max(now + MIN_WAIT_MILLIS, next)));
    }

    /**
     * Lo antes que este limite puede tener algo nuevo que avisar. El uso no crece mas deprisa que el
     * reloj (solo hay una app delante), asi que si faltan N ms de uso para el siguiente umbral no hace
     * falta mirar antes de N ms. Pasado el ultimo umbral, o si no cabe en el tramo, cuenta el primer
     * umbral del tramo siguiente, que empieza de cero. Fuera de dias u horario el uso no cuenta: se
     * mira al abrirse el horario de hoy o al acabar el tramo, lo que llegue antes.
     */
    private static long earliestNewsMillis(RuleSpec rule, LimitState ls, long now, ZoneId zone) {
        if (ls.status() == LimitState.Status.INACTIVO) {
            LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
            long opens = today.atStartOfDay().plusMinutes(rule.startMinute()).atZone(zone)
                    .toInstant().toEpochMilli();
            long tramoEnd = ls.tramo().endMillis();
            return rule.coversDay(today.getDayOfWeek()) && now < opens
                    ? Math.min(opens, tramoEnd) : tramoEnd;
        }
        long limit = ls.limit().minutes() * 60_000L;
        long warn = rule.warnBeforeMinutes() * 60_000L;
        long before = warn > 0 && limit > warn ? limit - warn : limit;
        long used = ls.usedMillis();
        long tramoEnd = ls.tramo().endMillis();
        long threshold = used < before ? before : limit;
        if (used < threshold && now + (threshold - used) < tramoEnd) return now + (threshold - used);
        return tramoEnd + before;
    }

    // El uso de un tramo solo crece: si un aviso ya enviado no se cumple, es que el limite ha subido.
    private static void addOutdated(RuleSpec rule, LimitState ls, Marks marks, List<Sent> out) {
        if (ls.status() == LimitState.Status.INACTIVO) return;
        int period = ls.limit().periodHours();
        long start = ls.tramo().startMillis();
        if (ls.status() != LimitState.Status.AGOTADO
                && marks.has(Kind.REACHED, rule.target(), period, start)) {
            out.add(new Sent(Kind.REACHED, rule.target(), period));
        }
        if (ls.remainingMillis() > rule.warnBeforeMinutes() * 60_000L
                && marks.has(Kind.BEFORE, rule.target(), period, start)) {
            out.add(new Sent(Kind.BEFORE, rule.target(), period));
        }
    }

    private static Warning warningFor(RuleSpec rule, LimitState ls, long now, ZoneId zone,
                                      Marks marks) {
        LimitSpec limit = ls.limit();
        Tramo tramo = ls.tramo();
        switch (ls.status()) {
            case AGOTADO:
                if (marks.has(Kind.REACHED, rule.target(), limit.periodHours(), tramo.startMillis())) {
                    return null;
                }
                long release = ls.releaseAtMillis();
                boolean tomorrow = Instant.ofEpochMilli(release).atZone(zone).toLocalDate()
                        .isAfter(Instant.ofEpochMilli(now).atZone(zone).toLocalDate());
                return new Warning(Kind.REACHED, rule.target(), limit, tramo, 0, release, tomorrow);
            case INACTIVO:
                return null;
            default:
                break;
        }
        // Una ventana de aviso previo solo tiene sentido si el limite es mas largo que el aviso;
        // si no, el aviso saldria de inmediato con 0 minutos de uso.
        int warn = rule.warnBeforeMinutes();
        if (warn <= 0 || limit.minutes() <= warn) return null;
        if (ls.usedMillis() < (limit.minutes() - warn) * 60_000L) return null;
        if (marks.has(Kind.BEFORE, rule.target(), limit.periodHours(), tramo.startMillis())) {
            return null;
        }
        int left = (int) Math.max(1L, (ls.remainingMillis() + 59_999L) / 60_000L);
        return new Warning(Kind.BEFORE, rule.target(), limit, tramo, left, tramo.endMillis(),
                tramo.isLastOfDay(zone));
    }
}
