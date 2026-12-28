package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.blocking.FakeSharedPreferences;

import org.junit.Test;

/** What survives the process so that a round left halfway is never counted as completed. */
public class FocusAwayLedgerTest {

    private static final long PHASE = 5_000_000L;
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
    public void aFailAlreadyRecordedIsNotAbandonedButItsPhaseIsClosed() {
        ledger.onGraceStarted(DEADLINE, 7, 12, 0);
        ledger.onPhaseClosed(PHASE, true);

        assertFalse(ledger.isAbandoned(DEADLINE + 1));
        assertTrue(ledger.isPhaseClosed(PHASE));
        assertTrue(ledger.wasClosedByFail());
        assertFalse(ledger.isPhaseClosed(PHASE + 1));
    }

    @Test
    public void aCompletedPhaseIsClosedWithoutFail() {
        ledger.onPhaseClosed(PHASE, true);
        ledger.onPhaseClosed(PHASE + 1, false);
        assertTrue(ledger.isPhaseClosed(PHASE + 1));
        assertFalse(ledger.wasClosedByFail());
    }

    @Test
    public void nothingRunningClosesNothing() {
        ledger.onPhaseClosed(0L, false);
        assertFalse(ledger.isPhaseClosed(0L));
    }
}
