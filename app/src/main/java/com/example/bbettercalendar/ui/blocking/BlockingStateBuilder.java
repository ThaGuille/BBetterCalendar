package com.example.bbettercalendar.ui.blocking;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.LimitState;
import com.example.bbettercalendar.limits.RuleDraft;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleState;
import com.example.bbettercalendar.usage.UsageSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Convierte reglas, uso y pausas en lo que pinta la pestaña Bloqueo. Java puro (la hora llega por
 * {@link LimitClock} y el uso por {@link UsageSource}), para probarlo con los escenarios fijos.
 */
public final class BlockingStateBuilder {

    /** Pausa guardada en curso de un ambito (limit_pause): vale mientras su regla la siga pidiendo. */
    public static final class Pause {
        final int minutes;
        final int periodHours;
        final long releaseAtMillis;

        public Pause(int minutes, int periodHours, long releaseAtMillis) {
            this.minutes = minutes;
            this.periodHours = periodHours;
            this.releaseAtMillis = releaseAtMillis;
        }
    }

    /** Datos de entrada que no son reglas. */
    public static final class Input {
        public boolean usageAccess = true;
        public UsageSource usage;
        /** Nombre por paquete de las apps que se pueden listar (instaladas y con icono en el lanzador). */
        public Map<String, String> labels = Collections.emptyMap();
        /** Media diaria por paquete. */
        public Map<String, Integer> averages = Collections.emptyMap();
        public Map<String, Pause> pauses = Collections.emptyMap();
    }

    private final LimitClock clock;
    private final LimitEvaluator evaluator;

    public BlockingStateBuilder(LimitClock clock) {
        this.clock = clock;
        this.evaluator = new LimitEvaluator(clock);
    }

    public BlockingState build(List<RuleSpec> rules, Input in) {
        long now = clock.nowMillis();
        long dayStart = Instant.ofEpochMilli(now).atZone(clock.zone()).toLocalDate()
                .atStartOfDay(clock.zone()).toInstant().toEpochMilli();

        Set<String> scopes = new HashSet<>(in.labels.keySet());
        scopes.add(RuleSpec.PHONE);
        for (RuleSpec r : rules) scopes.add(r.target());
        Map<String, Long> today = in.usage.foregroundMillis(scopes, dayStart, now);

        RuleSpec phoneRule = null;
        List<BlockingState.Row> limited = new ArrayList<>();
        Set<String> ruled = new HashSet<>();
        for (RuleSpec r : rules) {
            if (r.isPhone()) {
                phoneRule = r;
                continue;
            }
            if (r.limits().isEmpty()) continue;
            ruled.add(r.target());
            limited.add(row(r.target(), r, in, today));
        }
        // Sin regla del movil guardada se enseña la de por defecto, apagada (D-B06, D-B13).
        if (phoneRule == null || phoneRule.limits().isEmpty()) {
            phoneRule = RuleSpec.of(RuleSpec.PHONE, new LimitSpec(RuleDraft.PHONE_HOURLY_MINUTES, 1))
                    .withEnabled(false);
        }

        List<BlockingState.Row> others = new ArrayList<>();
        for (String pkg : in.labels.keySet()) {
            if (ruled.contains(pkg)) continue;
            BlockingState.Row row = row(pkg, null, in, today);
            if (row.todayMinutes > 0 || row.averageMinutes > 0) others.add(row);
        }
        Collections.sort(others, (a, b) -> {
            int c = Integer.compare(b.todayMinutes, a.todayMinutes);
            if (c == 0) c = Integer.compare(b.averageMinutes, a.averageMinutes);
            return c != 0 ? c : a.label.compareToIgnoreCase(b.label);
        });
        return new BlockingState(in.usageAccess, row(RuleSpec.PHONE, phoneRule, in, today), limited, others);
    }

    private BlockingState.Row row(String target, RuleSpec rule, Input in, Map<String, Long> today) {
        Pause pause = in.pauses.get(target);
        if (pause != null && !evaluator.holdsPause(rule, pause.minutes, pause.periodHours)) pause = null;
        long pausedUntil = pause == null ? 0L : pause.releaseAtMillis;
        List<BlockingState.Line> lines = new ArrayList<>();
        if (rule != null) {
            // Apagada se evalua como si estuviera encendida: «llevarías».
            RuleState state = evaluator.evaluate(rule.withEnabled(true), in.usage.forScope(target));
            for (LimitState l : state.limits()) lines.add(line(l, rule.enabled()));
            Collections.sort(lines, (a, b) ->
                    Integer.compare(a.limit.periodHours(), b.limit.periodHours()));
            if (rule.enabled()) pausedUntil = Math.max(pausedUntil, state.releaseAtMillis());
            if (pausedUntil > 0L && !lines.isEmpty()) markPaused(lines, pause, pausedUntil);
        }
        Integer average = in.averages.get(target);
        String label = in.labels.get(target);
        Long used = today.get(target);
        return new BlockingState.Row(target, label == null ? target : label, rule,
                Collections.unmodifiableList(lines), used == null ? 0 : (int) (used / 60_000L),
                average == null ? -1 : average, pausedUntil);
    }

    private static BlockingState.Line line(LimitState l, boolean enabled) {
        float progress = Math.min(1f, l.usedMillis() / (l.limit().minutes() * 60_000f));
        BlockingState.Kind kind;
        int minutes = l.usedMinutes();
        if (!enabled) {
            kind = BlockingState.Kind.WOULD;
        } else if (l.status() == LimitState.Status.AGOTADO) {
            kind = BlockingState.Kind.PAUSED;
        } else if (l.status() == LimitState.Status.ULTIMOS) {
            kind = BlockingState.Kind.LEFT;
            minutes = (int) ((l.remainingMillis() + 59_999L) / 60_000L);
        } else if (l.status() == LimitState.Status.INACTIVO) {
            kind = BlockingState.Kind.IDLE;
        } else {
            kind = BlockingState.Kind.USED;
        }
        return new BlockingState.Line(l.limit(), kind, minutes, progress,
                kind == BlockingState.Kind.PAUSED ? l.releaseAtMillis() : 0L);
    }

    /**
     * Una pausa en curso siempre se ve en alguna linea: si ningun limite sale agotado (tras un reinicio el
     * sistema puede haber perdido algo de uso), la enseña el del mismo tramo.
     */
    private static void markPaused(List<BlockingState.Line> lines, Pause pause, long until) {
        for (BlockingState.Line l : lines) {
            if (l.kind == BlockingState.Kind.PAUSED && l.releaseAtMillis >= until) return;
        }
        int index = 0;
        for (int i = 0; pause != null && i < lines.size(); i++) {
            if (lines.get(i).limit.periodHours() == pause.periodHours) index = i;
        }
        BlockingState.Line l = lines.get(index);
        lines.set(index, new BlockingState.Line(l.limit, BlockingState.Kind.PAUSED, l.minutes, 1f, until));
    }
}
