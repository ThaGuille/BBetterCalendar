package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.blocking.FakeSharedPreferences;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.Snapshot;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;

import org.junit.Test;

/** What survives the process so that a round left halfway is never counted as completed. */
public class FocusAwayLedgerTest {

    private static final long DEADLINE = 1_800_000_004_000L;

    private final FakeSharedPreferences prefs = new FakeSharedPreferences();
    private final FocusAwayLedger ledger = new FocusAwayLedger(prefs);

    @Test
    public void leavingAndDyingBeforeTheFailIsRecordedOnce() {
        ledger.onGraceStarted(DEADLINE, 7, 12, 1);

        FocusAwayLedger afterDeath = new FocusAwayLedger(prefs);
        assertTrue(afterDeath.isAbandoned(DEADLINE));
        FocusAwayLedger.Abandoned round = afterDeath.takeAbandoned(DEADLINE + 1);
        assertNotNull(round);
        assertEquals(7, round.entryId);
        assertEquals(12, round.elapsedMinutes);
        assertEquals(1, round.pauseCount);
        assertNull(afterDeath.takeAbandoned(DEADLINE + 2));
    }

    @Test
    public void comingBackInTimeIsNotAbandoning() {
        ledger.onGraceStarted(DEADLINE, 7, 12, 0);
        assertNull(ledger.takeAbandoned(DEADLINE - 1));
        ledger.onGraceStopped();
        assertFalse(ledger.isAbandoned(DEADLINE + 60_000L));
    }

    @Test
    public void aRecordedFailIsNotAbandonedAndIsShownOnce() {
        ledger.onGraceStarted(DEADLINE, 7, 12, 0);
        ledger.onFailRecorded();

        FocusAwayLedger afterDeath = new FocusAwayLedger(prefs);
        assertFalse(afterDeath.isAbandoned(DEADLINE + 1));
        assertTrue(afterDeath.takeUnseenFail());
        assertFalse(afterDeath.takeUnseenFail());
    }

    @Test
    public void aFailSeenInTheAppIsNotShownAgain() {
        ledger.onFailRecorded();
        ledger.onFailSeen();
        assertFalse(new FocusAwayLedger(prefs).takeUnseenFail());
    }

    @Test
    public void theLatestTimerComesBackWholeAndOnlyToItsSession() {
        ledger.saveLatest("mine", new Snapshot(State.PAUSED, 1L, 2L, 3L, 4L, 5, 6,
                new long[]{1_500_000L, 600_000L}, 1, 7L, true), 8L, true, false);

        FocusAwayLedger afterDeath = new FocusAwayLedger(prefs);
        assertNull(afterDeath.latest("other"));
        assertNull(afterDeath.latest(null));
        FocusAwayLedger.Latest latest = afterDeath.latest("mine");
        assertNotNull(latest);
        assertEquals(8L, latest.focusedMillis);
        assertTrue(latest.blockArmed);
        assertEquals(Boolean.FALSE, latest.armedBeforeTask);
        Snapshot s = latest.timer;
        assertEquals(State.PAUSED, s.state);
        assertEquals(1L, s.remainingMillis);
        assertEquals(2L, s.endsAtMillis);
        assertEquals(3L, s.countdownMillis);
        assertEquals(4L, s.sessionMillis);
        assertEquals(5, s.cyclesCompleted);
        assertEquals(6, s.focusPauseCount);
        assertArrayEquals(new long[]{1_500_000L, 600_000L}, s.planBlocksMillis);
        assertEquals(1, s.planBlockIndex);
        assertEquals(7L, s.limitedPauseEndsAtMillis);
        assertTrue(s.limitedPauseActive);
    }

    @Test
    public void withoutATaskThereIsNoPlanNorPreviousBlock() {
        ledger.saveLatest("mine", new Snapshot(State.STOPPED, 0L, 0L, 0L, 0L, 0), 0L, false, true);
        ledger.saveLatest("mine", new Snapshot(State.STOPPED, 0L, 0L, 0L, 0L, 0), 0L, false, null);
        FocusAwayLedger.Latest latest = ledger.latest("mine");
        assertNotNull(latest);
        assertNull(latest.armedBeforeTask);
        assertNull(latest.timer.planBlocksMillis);
    }

    /** Review F1/F2: a focus and its rest both end with the app away, and then the process dies. */
    @Test
    public void phasesThatEndedInTheBackgroundAreCountedOnceAndKeepTheCycles() {
        long[] now = {0L};
        int[] completed = {0};
        FocusTimerStateMachine alive = machine(now, completed);
        alive.startFocus(1_500_000L);
        ledger.saveLatest("mine", alive.snapshot(), 0L, false, null);
        while (alive.isTicking()) { // con el ciclo automático apagado, para tras el descanso
            now[0] = alive.getEndsAtMillis();
            assertTrue(alive.advance());
            ledger.saveLatest("mine", alive.snapshot(), 0L, false, null);
        }
        assertEquals(1, completed[0]);
        int cycles = alive.getCyclesCompleted();

        FocusTimerStateMachine reborn = machine(now, completed);
        FocusAwayLedger.Latest latest = new FocusAwayLedger(prefs).latest("mine");
        assertNotNull(latest);
        reborn.restore(latest.timer);
        now[0] += 60_000L;
        assertFalse(reborn.advance());
        assertEquals(1, completed[0]);
        assertEquals(cycles, reborn.getCyclesCompleted());
    }

    @Test
    public void anAbandonedRoundIsRestoredStoppedAndNeverCompletes() {
        long[] now = {0L};
        int[] completed = {0};
        FocusTimerStateMachine alive = machine(now, completed);
        alive.startFocus(1_500_000L);
        Snapshot failed = alive.snapshot().asFailed();

        FocusTimerStateMachine reborn = machine(now, completed);
        reborn.restore(failed);
        now[0] = failed.endsAtMillis + 1;
        assertFalse(reborn.advance());
        assertEquals(State.STOPPED, reborn.getState());
        assertEquals(0, completed[0]);
    }

    private static FocusTimerStateMachine machine(long[] now, int[] completed) {
        FocusTimerStateMachine.Settings settings =
                new FocusTimerStateMachine.Settings(1_500_000, 300_000, true, 4, false, false);
        return new FocusTimerStateMachine(() -> now[0], () -> settings,
                new FocusTimerStateMachine.Listener() {
                    @Override
                    public void onFocusCompleted(long sessionMillis) {
                        completed[0]++;
                    }

                    @Override
                    public void onAllCyclesCompleted(int cycles) {
                    }

                    @Override
                    public void onFailed() {
                    }
                });
    }

    @Test
    public void endingTheCycleWithTheProcessDead_leavesTheTimerIdleAndNoFail() {
        ledger.saveLatest("mine", new Snapshot(State.RUNNING, 1L, 2L, 3L, 4L, 1, 0,
                new long[]{1_500_000L, 600_000L}, 1, 0L, false), 8L, false, null);
        ledger.onGraceStarted(DEADLINE, 7, 0, 0);

        new FocusAwayLedger(prefs).endCycle();

        FocusAwayLedger afterDeath = new FocusAwayLedger(prefs);
        assertNull(afterDeath.takeAbandoned(DEADLINE + 1));
        assertFalse(afterDeath.takeUnseenFail());
        FocusAwayLedger.Latest latest = afterDeath.latest("mine");
        assertNotNull(latest);
        assertEquals(State.STOPPED, latest.timer.state);
        assertEquals(0, latest.timer.cyclesCompleted);
        assertNull(latest.timer.planBlocksMillis);
        assertEquals("la cuenta entera, no lo que quedaba", 3L, latest.timer.remainingMillis);
        assertFalse(latest.timer.isLive());
    }
}
