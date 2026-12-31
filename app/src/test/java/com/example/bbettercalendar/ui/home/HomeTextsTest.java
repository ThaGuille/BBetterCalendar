package com.example.bbettercalendar.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** Rediseño, entrega 1: el saludo según la hora y los días de «A continuación» y de las atrasadas. */
public class HomeTextsTest {

    private TimeZone zone;

    @Before
    public void useMadrid() {
        zone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"));
    }

    @After
    public void restoreZone() {
        TimeZone.setDefault(zone);
    }

    private static long at(int month, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(2026, month, day, hour, minute, 0);
        return cal.getTimeInMillis();
    }

    @Test
    public void theGreetingFollowsTheHour() {
        assertEquals(R.string.home_greeting_night, HomeTexts.greetingOf(0));
        assertEquals(R.string.home_greeting_night, HomeTexts.greetingOf(5));
        assertEquals(R.string.home_greeting_morning, HomeTexts.greetingOf(6));
        assertEquals(R.string.home_greeting_morning, HomeTexts.greetingOf(13));
        assertEquals(R.string.home_greeting_afternoon, HomeTexts.greetingOf(14));
        assertEquals(R.string.home_greeting_afternoon, HomeTexts.greetingOf(20));
        assertEquals(R.string.home_greeting_night, HomeTexts.greetingOf(21));
    }

    @Test
    public void daysAreCalendarDaysNotPeriodsOf24Hours() {
        long now = at(Calendar.OCTOBER, 15, 23, 50);
        assertEquals(0, HomeTexts.daysFromToday(at(Calendar.OCTOBER, 15, 0, 0), now));
        assertEquals(1, HomeTexts.daysFromToday(at(Calendar.OCTOBER, 16, 0, 5), now));
        assertEquals(-1, HomeTexts.daysFromToday(at(Calendar.OCTOBER, 14, 23, 59), now));
        assertEquals(6, HomeTexts.daysFromToday(at(Calendar.OCTOBER, 21, 9, 0), now));
    }

    @Test
    public void theClockChangeDoesNotMoveADay() {
        // 25 de octubre de 2026: 25 horas. 29 de marzo: 23.
        assertEquals(1, HomeTexts.daysFromToday(at(Calendar.OCTOBER, 26, 9, 0), at(Calendar.OCTOBER, 25, 9, 0)));
        assertEquals(1, HomeTexts.daysFromToday(at(Calendar.MARCH, 30, 9, 0), at(Calendar.MARCH, 29, 9, 0)));
        assertEquals(-1, HomeTexts.daysFromToday(at(Calendar.MARCH, 29, 9, 0), at(Calendar.MARCH, 30, 9, 0)));
    }

    @Test
    public void aWeekAwayTheWeekdayCarriesItsDate() {
        assertEquals("EEEE", HomeTexts.daySkeleton(2));
        assertEquals("EEEE", HomeTexts.daySkeleton(6));
        assertEquals("EEEEdMMMM", HomeTexts.daySkeleton(7));
        long now = at(Calendar.OCTOBER, 15, 10, 0);
        assertEquals("EEEEdMMMM", HomeTexts.daySkeleton(
                HomeTexts.daysFromToday(at(Calendar.OCTOBER, 22, 9, 0), now)));
    }

    @Test
    public void midnightMeansNoTime() {
        assertFalse(HomeTexts.hasTime(0L));
        assertFalse(HomeTexts.hasTime(at(Calendar.OCTOBER, 15, 0, 0)));
        assertTrue(HomeTexts.hasTime(at(Calendar.OCTOBER, 15, 0, 5)));
        assertTrue(HomeTexts.hasTime(at(Calendar.OCTOBER, 15, 17, 0)));
    }
}
