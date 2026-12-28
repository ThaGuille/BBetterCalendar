package com.example.bbettercalendar.ui.calendar.domain;

import static org.junit.Assert.assertEquals;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.devicecalendar.DeviceEvent;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Un evento que BBetter tambien guardo en el telefono se pinta una sola vez. */
public class PhoneCopiesTest {

    private static DeviceEvent phone(long id, long begin) {
        return new DeviceEvent(id, 1L, "Cal", 0, "x", begin, begin + 1, false, null, null, null, true);
    }

    private static CalendarEntry own(long eventId, long begin, boolean exported) {
        return new CalendarEntry.EventBuilder().setExternalLink(eventId, begin, null, exported).build();
    }

    @Test
    public void onlyTheCopyOfAnExportedEventIsRemoved() {
        DeviceEvent copy = phone(1, 100);
        DeviceEvent otherOccurrence = phone(1, 200);
        DeviceEvent foreign = phone(2, 100);
        List<DeviceEvent> out = PhoneCopies.withoutOwn(Arrays.asList(copy, otherOccurrence, foreign),
                Arrays.asList(own(1, 100, true), own(2, 100, false), own(0, 0, false)));
        assertEquals(Arrays.asList(otherOccurrence, foreign), out);
    }

    @Test
    public void emptyInputs() {
        assertEquals(Collections.emptyList(), PhoneCopies.withoutOwn(null, null));
        DeviceEvent e = phone(1, 1);
        assertEquals(Collections.singletonList(e), PhoneCopies.withoutOwn(Collections.singletonList(e), null));
    }
}
