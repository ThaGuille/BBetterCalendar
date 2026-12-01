package com.example.bbettercalendar.devicecalendar;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

public class DeviceEventTimesTest {

    private static long utcMidnight(int y, int m, int d) {
        return LocalDate.of(y, m, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    private static long localStart(String zone, int y, int m, int d) {
        return LocalDate.of(y, m, d).atStartOfDay(ZoneId.of(zone)).toInstant().toEpochMilli();
    }

    private static void assertAllDay(String zone, int y, int m, int d, int days) {
        LocalDate first = LocalDate.of(y, m, d);
        LocalDate after = first.plusDays(days);
        long[] t = DeviceEventTimes.toLocal(
                utcMidnight(y, m, d),
                utcMidnight(after.getYear(), after.getMonthValue(), after.getDayOfMonth()),
                true, ZoneId.of(zone));
        assertEquals(localStart(zone, y, m, d), t[0]);
        assertEquals(localStart(zone, after.getYear(), after.getMonthValue(), after.getDayOfMonth()),
                t[1]);
    }

    @Test
    public void birthdayStaysOnItsDateInLosAngeles() {
        assertAllDay("America/Los_Angeles", 2026, 12, 1, 1);
    }

    @Test
    public void birthdayStaysOnItsDateInAuckland() {
        assertAllDay("Pacific/Auckland", 2026, 12, 1, 1);
    }

    @Test
    public void birthdayStaysOnItsDateInMadrid() {
        assertAllDay("Europe/Madrid", 2026, 12, 1, 1);
    }

    @Test
    public void madridDstChangeDaysKeepTheirDate() {
        // 2026: cambio de hora el 29 de marzo (dia de 23 h) y el 25 de octubre (dia de 25 h)
        assertAllDay("Europe/Madrid", 2026, 3, 29, 1);
        assertAllDay("Europe/Madrid", 2026, 10, 25, 1);
        long[] t = DeviceEventTimes.toLocal(utcMidnight(2026, 3, 29), utcMidnight(2026, 3, 30),
                true, ZoneId.of("Europe/Madrid"));
        assertEquals(23L * 3600_000L, t[1] - t[0]);
    }

    @Test
    public void threeDayAllDayEventEndsAtStartOfTheDayAfterItsLastDate() {
        assertAllDay("America/Los_Angeles", 2026, 12, 1, 3);
        assertAllDay("Pacific/Auckland", 2026, 12, 1, 3);
        assertAllDay("Europe/Madrid", 2026, 10, 24, 3);
    }

    @Test
    public void timedInstancePassesThroughUnchanged() {
        long b = 1_795_000_000_000L;
        long e = b + 3600_000L;
        long[] t = DeviceEventTimes.toLocal(b, e, false, ZoneId.of("Pacific/Auckland"));
        assertEquals(b, t[0]);
        assertEquals(e, t[1]);
    }
}
