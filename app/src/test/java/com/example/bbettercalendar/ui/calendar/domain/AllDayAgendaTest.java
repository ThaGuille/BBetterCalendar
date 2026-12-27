package com.example.bbettercalendar.ui.calendar.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AllDayAgendaTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 16);

    private static long at(LocalDate d, int hour) {
        return d.atTime(hour, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static CalendarItem timed(int id, LocalDate d, int hour, int minutes) {
        long s = at(d, hour);
        DeviceRef ref = new DeviceRef(id, s, 1, "Cal", 0, false, false, null);
        return new CalendarItem(0, "t" + id, "", s, s + minutes * 60000L, 0, CalendarItem.Type.EVENT, ref);
    }

    /** All-day item from first (inclusive) to lastExclusive, local midnights. */
    private static CalendarItem allDay(LocalDate first, LocalDate lastExclusive) {
        long s = at(first, 0);
        long e = at(lastExclusive, 0);
        DeviceRef ref = new DeviceRef(9, s, 1, "Cal", 0, true, false, null);
        return new CalendarItem(0, "ad", "", s, e, 0, CalendarItem.Type.EVENT, ref);
    }

    private static CalendarItem deadline(LocalDate d) {
        long s = at(d, 12);
        return new CalendarItem(-1, "dl", "", s, s, 0, CalendarItem.Type.DEADLINE);
    }

    @Test
    public void oneDayAllDayAppearsOnlyOnItsOwnDate() {
        CalendarItem birthday = allDay(MONDAY, MONDAY.plusDays(1));
        Map<LocalDate, List<CalendarItem>> map =
                DayPlan.groupByDate(Collections.singletonList(birthday), ZONE);
        assertEquals(1, map.size());
        assertTrue(map.containsKey(MONDAY));
        assertFalse(map.containsKey(MONDAY.plusDays(1)));
    }

    @Test
    public void threeDayAllDayAppearsOnExactlyThreeDates() {
        CalendarItem trip = allDay(MONDAY, MONDAY.plusDays(3));
        Map<LocalDate, List<CalendarItem>> map =
                DayPlan.groupByDate(Collections.singletonList(trip), ZONE);
        assertEquals(3, map.size());
        assertTrue(map.containsKey(MONDAY));
        assertTrue(map.containsKey(MONDAY.plusDays(1)));
        assertTrue(map.containsKey(MONDAY.plusDays(2)));
        assertFalse(map.containsKey(MONDAY.plusDays(3)));
    }

    @Test
    public void timedItemEndingAtMidnightKeepsTheOldRule() {
        long s = at(MONDAY, 22);
        CalendarItem night = new CalendarItem(1, "n", "", s, at(MONDAY.plusDays(1), 0), 0,
                CalendarItem.Type.EVENT);
        Map<LocalDate, List<CalendarItem>> map =
                DayPlan.groupByDate(Collections.singletonList(night), ZONE);
        assertEquals(2, map.size());
    }

    @Test
    public void loadIgnoresAllDayItems() {
        CalendarItem meeting = timed(1, MONDAY, 10, 60);
        CalendarItem birthday = allDay(MONDAY, MONDAY.plusDays(1));
        CalendarItem dl = deadline(MONDAY);
        List<CalendarItem> day = Arrays.asList(birthday, meeting, dl);
        assertEquals(60L, DayPlan.plannedMinutes(day, MONDAY, ZONE));
        List<CalendarItem> countable = DayPlan.countable(day);
        assertEquals(2, countable.size());
        assertSame(meeting, countable.get(0));
        assertSame(dl, countable.get(1));
        assertEquals(1, DayPlan.loadMarkCount(day));
    }

    @Test
    public void rowsPutAllDayBandBeforeTimedItems() {
        CalendarItem meeting = timed(1, MONDAY, 10, 60);
        CalendarItem birthday = allDay(MONDAY, MONDAY.plusDays(1));
        Map<LocalDate, List<CalendarItem>> map = new HashMap<>();
        map.put(MONDAY, Arrays.asList(meeting, birthday));
        map.put(MONDAY.plusDays(1), Collections.singletonList(timed(2, MONDAY.plusDays(1), 9, 30)));
        List<WeekAgenda.Row> rows = WeekAgenda.rows(MONDAY, map);
        // Monday: HEADER, ALL_DAY, birthday, meeting; Tuesday: HEADER, item; 5 empty days x2
        assertEquals(4 + 2 + 5 * 2, rows.size());
        assertEquals(WeekAgenda.Kind.HEADER, rows.get(0).kind);
        assertEquals(WeekAgenda.Kind.ALL_DAY, rows.get(1).kind);
        assertEquals(MONDAY, rows.get(1).date);
        assertNull(rows.get(1).item);
        assertSame(birthday, rows.get(2).item);
        assertSame(meeting, rows.get(3).item);
        assertEquals(WeekAgenda.Kind.HEADER, rows.get(4).kind);
        assertEquals(WeekAgenda.Kind.ITEM, rows.get(5).kind);
        assertEquals(WeekAgenda.Kind.HEADER, rows.get(6).kind);
        assertEquals(WeekAgenda.Kind.EMPTY, rows.get(7).kind);
    }

    @Test
    public void dayRowsHaveNoHeaderNorEmpty() {
        CalendarItem meeting = timed(1, MONDAY, 10, 60);
        CalendarItem birthday = allDay(MONDAY, MONDAY.plusDays(1));
        List<WeekAgenda.Row> rows = WeekAgenda.dayRows(MONDAY, Arrays.asList(meeting, birthday));
        assertEquals(3, rows.size());
        assertEquals(WeekAgenda.Kind.ALL_DAY, rows.get(0).kind);
        assertSame(birthday, rows.get(1).item);
        assertSame(meeting, rows.get(2).item);
        List<WeekAgenda.Row> timedOnly = WeekAgenda.dayRows(MONDAY, Collections.singletonList(meeting));
        assertEquals(1, timedOnly.size());
        assertEquals(WeekAgenda.Kind.ITEM, timedOnly.get(0).kind);
        assertEquals(0, WeekAgenda.dayRows(MONDAY, Collections.<CalendarItem>emptyList()).size());
    }
}
