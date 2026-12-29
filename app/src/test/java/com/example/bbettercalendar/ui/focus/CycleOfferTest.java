package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.blocking.FakeSharedPreferences;

import org.junit.Test;

/** Cuándo se propone el modo ciclos. */
public class CycleOfferTest {

    private static final long MIN = 60_000L;
    private static final long NOW = 1_700_000_000_000L;
    private static final String TODAY = "2026-12-29";
    private static final String TOMORROW = "2026-12-30";

    private final CycleOffer offer = new CycleOffer(new FakeSharedPreferences());
    private long now = NOW;

    /** Un pomodoro que empieza {@code gapMin} minutos después del anterior. */
    private void pomodoro(long gapMin, long focusMin, long restMin) {
        now += gapMin * MIN;
        offer.onFocusStarted(now, restMin * MIN);
        now += focusMin * MIN;
        offer.onFocusCompleted(now, focusMin * MIN);
    }

    @Test
    public void maxGap_isHalfThePomodoro_orTheRestAndFiveMinutes() {
        assertEquals(10 * MIN, CycleOffer.maxGap(20 * MIN, 5 * MIN));
        assertEquals(25 * MIN, CycleOffer.maxGap(50 * MIN, 10 * MIN));
        assertEquals("pomodoro corto: el descanso manda", 15 * MIN, CycleOffer.maxGap(15 * MIN, 10 * MIN));
    }

    @Test
    public void twoInARow_offers_oneDoesNot() {
        pomodoro(0, 20, 5);
        assertFalse(offer.shouldOffer(TODAY));
        pomodoro(10, 20, 5);
        assertTrue(offer.shouldOffer(TODAY));
        assertEquals(2, offer.inARow());
        assertEquals(40 * MIN, offer.focusedMillis());
    }

    @Test
    public void aLongGap_startsAgain() {
        pomodoro(0, 20, 5);
        pomodoro(11, 20, 5);
        assertEquals(1, offer.inARow());
        assertFalse(offer.shouldOffer(TODAY));
    }

    @Test
    public void clockSetBack_startsAgain() {
        pomodoro(0, 20, 5);
        pomodoro(-60, 20, 5);
        assertEquals(1, offer.inARow());
    }

    @Test
    public void aFailedPomodoro_breaksTheRun() {
        pomodoro(0, 20, 5);
        offer.reset();
        pomodoro(5, 20, 5);
        assertFalse(offer.shouldOffer(TODAY));
    }

    @Test
    public void notNow_waitsUntilTomorrow_andTheThirdNoIsFinal() {
        pomodoro(0, 20, 5);
        pomodoro(5, 20, 5);
        offer.mute(TODAY, true);
        assertFalse(offer.shouldOffer(TODAY));
        assertTrue(offer.shouldOffer(TOMORROW));
        offer.mute(TOMORROW, true);
        offer.mute("2026-12-31", true);
        assertFalse(offer.shouldOffer("2027-01-01"));
    }

    @Test
    public void closingTheSheet_isNotANo() {
        pomodoro(0, 20, 5);
        pomodoro(5, 20, 5);
        for (int i = 0; i < 5; i++) {
            offer.mute(TODAY, false);
        }
        assertFalse(offer.shouldOffer(TODAY));
        assertTrue(offer.shouldOffer(TOMORROW));
    }
}
