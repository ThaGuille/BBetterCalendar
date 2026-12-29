package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;

import org.junit.Test;

/** Lo que enseña la luna del modo ciclos, y cuándo la pantalla está en modo ciclos. */
public class CycleProgressTest {

    private static FocusUiState state(State state, float progress, int round, int total, boolean endless,
                                      int completed, boolean cycles) {
        return new FocusUiState(state, Math.round(1000 * (1 - progress)), 1000, 0, round, total, endless,
                completed, false, false, -1L, false, cycles);
    }

    private static void check(FocusUiState state, int segments, int done, float fraction, String label) {
        CycleProgress p = CycleProgress.of(state);
        assertEquals(segments, p.segments);
        assertEquals(done, p.done);
        assertEquals(fraction, p.fraction, 0.001f);
        assertEquals(label, p.label());
    }

    @Test
    public void focusing_fillsTheSegmentOfItsRound() {
        check(state(State.RUNNING, 0.5f, 2, 4, false, 1, true), 4, 1, 0.5f, "2/4");
        check(state(State.PAUSED, 0.5f, 2, 4, false, 1, true), 4, 1, 0.5f, "2/4");
    }

    @Test
    public void resting_theRoundIsFull() {
        check(state(State.RUNNING_REST, 0.3f, 2, 4, false, 1, true), 4, 2, 0f, "2/4");
        check(state(State.RUNNING_REST, 0.3f, 4, 4, false, 3, true), 4, 4, 0f, "4/4");
    }

    @Test
    public void failedRound_doesNotCount() {
        check(state(State.STOPPED, 0.7f, 3, 4, false, 2, true), 4, 2, 0f, "3/4");
    }

    @Test
    public void endless_goesInBlocksOfFour() {
        check(state(State.RUNNING, 0.5f, 4, 4, true, 3, true), 4, 3, 0.5f, "4");
        check(state(State.RUNNING_REST, 0.5f, 4, 4, true, 3, true), 4, 4, 0f, "4");
        check(state(State.RUNNING, 0.5f, 6, 4, true, 5, true), 4, 1, 0.5f, "6");
    }

    @Test
    public void cycleMode_needsMoreThanOneRound() {
        assertTrue(state(State.STOPPED, 0f, 1, 2, false, 0, true).isCycleMode());
        assertTrue(state(State.STOPPED, 0f, 1, 1, true, 0, true).isCycleMode());
        assertFalse(state(State.STOPPED, 0f, 1, 1, false, 0, true).isCycleMode());
        assertFalse(state(State.STOPPED, 0f, 1, 4, false, 0, false).isCycleMode());
        assertFalse(state(State.STOPPED, 0f, 1, 4, false, 0, false).countsRounds());
    }

    @Test
    public void nextRound_startsByItself_exceptAfterTheLastOne() {
        assertTrue(state(State.RUNNING_REST, 0f, 3, 4, false, 2, true).isNextRoundAutomatic());
        FocusUiState last = state(State.RUNNING_REST, 0f, 4, 4, false, 3, true);
        assertFalse(last.isNextRoundAutomatic());
        assertTrue(last.isLastRestOfCycle());
        assertFalse(state(State.RUNNING_REST, 0f, 1, 4, false, 0, false).isNextRoundAutomatic());
    }
}
