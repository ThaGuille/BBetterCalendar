package com.example.bbettercalendar.ui.calendar.device;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.devicecalendar.DeviceCalendar;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DeviceCalendarRowTest {

    private static DeviceCalendar cal(long id, String name, String account) {
        return new DeviceCalendar(id, name, account, "com.google", 0xFF336699, true);
    }

    @Test
    public void oneHeaderPerAccountThenItsCalendars() {
        List<DeviceCalendarRow> rows = DeviceCalendarRow.build(Arrays.asList(
                cal(1, "Personal", "a@x.com"),
                cal(2, "Holidays", "a@x.com"),
                cal(3, "Work", "b@x.com")), new HashSet<>(Arrays.asList(1L, 3L)));

        assertEquals(5, rows.size());
        assertEquals(DeviceCalendarRow.TYPE_HEADER, rows.get(0).type);
        assertEquals("a@x.com", rows.get(0).title);
        assertEquals("Personal", rows.get(1).title);
        assertEquals("Holidays", rows.get(2).title);
        assertEquals(DeviceCalendarRow.TYPE_HEADER, rows.get(3).type);
        assertEquals("b@x.com", rows.get(3).title);
        assertEquals(3L, rows.get(4).calendarId);
    }

    @Test
    public void checkedFollowsTheVisibleSet() {
        Set<Long> visible = new HashSet<>(Collections.singletonList(2L));
        List<DeviceCalendarRow> rows = DeviceCalendarRow.build(Arrays.asList(
                cal(1, "Personal", "a@x.com"), cal(2, "Holidays", "a@x.com")), visible);

        assertFalse(rows.get(1).checked);
        assertTrue(rows.get(2).checked);
    }

    @Test
    public void noCalendarsNoRows() {
        assertTrue(DeviceCalendarRow.build(Collections.<DeviceCalendar>emptyList(),
                Collections.<Long>emptySet()).isEmpty());
    }
}
