package com.example.bbettercalendar.ui.blocking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** La pestaña solo dice «En pausa» mientras la regla vigente pide esa pausa. */
public class BlockingStateBuilderPauseTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String VIDEO = "com.google.android.youtube";
    private static final long NOW = LocalDateTime.of(2026, 12, 2, 16, 42).atZone(MADRID)
            .toInstant().toEpochMilli();
    private static final long MIDNIGHT = LocalDateTime.of(2026, 12, 3, 0, 0).atZone(MADRID)
            .toInstant().toEpochMilli();

    // 10 minutos usados y una pausa guardada de un limite de 10 al dia.
    private static BlockingState.Row video(RuleSpec... rules) {
        BlockingStateBuilder.Input in = new BlockingStateBuilder.Input();
        in.usage = (scope, from, to) -> 10 * 60_000L;
        in.labels = Collections.singletonMap(VIDEO, "YouTube");
        in.pauses = Collections.singletonMap(VIDEO, new BlockingStateBuilder.Pause(10, 24, MIDNIGHT));
        List<RuleSpec> list = Arrays.asList(rules);
        return new BlockingStateBuilder(new LimitClock() {
            @Override public long nowMillis() { return NOW; }
            @Override public ZoneId zone() { return MADRID; }
        }).build(list, in).rowOf(VIDEO);
    }

    @Test
    public void withItsRuleIsPaused() {
        BlockingState.Row row = video(RuleSpec.of(VIDEO, new LimitSpec(10, 24)));
        assertTrue(row.isPaused());
        assertEquals(MIDNIGHT, row.pausedUntilMillis);
    }

    @Test
    public void withoutRuleIsNotPaused() {
        assertFalse(video().isPaused());
    }

    @Test
    public void withARaisedLimitIsNotPaused() {
        BlockingState.Row row = video(RuleSpec.of(VIDEO, new LimitSpec(30, 24)));
        assertFalse(row.isPaused());
        assertEquals(BlockingState.Kind.USED, row.lines.get(0).kind);
    }
}
