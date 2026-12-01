package com.example.bbettercalendar.ui.calendar.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.devicecalendar.DeviceEvent;

import org.junit.Test;

public class DeviceEventItemMapperTest {

    private static final int NEUTRAL = 0xFF112233;

    @Test
    public void phoneEventBecomesEventItemWithDeviceRef() {
        DeviceEvent e = new DeviceEvent(42L, 7L, "Personal", 0xFFAA0000, "Dentist",
                1_000_000L, 4_600_000L, false, "Clinic", "notes", "sync", true);
        CalendarItem item = DeviceEventItemMapper.toItem(e, NEUTRAL);
        assertEquals(0, item.getId());
        assertEquals("Dentist", item.getTitle());
        assertEquals(1_000_000L, item.getStartMillis());
        assertEquals(4_600_000L, item.getEndMillis());
        assertEquals(NEUTRAL, item.getColorArgb());
        assertEquals(CalendarItem.Type.EVENT, item.getType());
        DeviceRef ref = item.getDevice();
        assertNotNull(ref);
        assertEquals(42L, ref.eventId);
        assertEquals(1_000_000L, ref.beginMillis);
        assertEquals(7L, ref.calendarId);
        assertEquals("Personal", ref.calendarName);
        assertEquals(0xFFAA0000, ref.calendarColor);
        assertFalse(ref.allDay);
        assertTrue(ref.canWrite);
        assertFalse(item.isAllDay());
    }

    @Test
    public void allDayPhoneEventIsAllDay() {
        DeviceEvent e = new DeviceEvent(1L, 2L, "Holidays", 0, "Birthday",
                0L, 86_400_000L, true, null, null, null, false);
        CalendarItem item = DeviceEventItemMapper.toItem(e, NEUTRAL);
        assertTrue(item.isAllDay());
        assertTrue(item.getDevice().allDay);
        assertFalse(item.getDevice().canWrite);
    }

    @Test
    public void itemsBuiltWithTheOldConstructorHaveNoDeviceRef() {
        CalendarItem item = new CalendarItem(3, "t", "", 0L, 10L, 0, CalendarItem.Type.TASK);
        assertNull(item.getDevice());
        assertFalse(item.isAllDay());
    }
}
