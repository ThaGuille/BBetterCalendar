package com.example.bbettercalendar.ui.calendar.domain;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.devicecalendar.DeviceEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Un evento se pinta una sola vez: de los que BBetter tambien ha guardado en el calendario del telefono
 * se pinta la fila propia y se quita la copia que llega del telefono. Puro.
 */
public final class PhoneCopies {

    private PhoneCopies() {}

    public static List<DeviceEvent> withoutOwn(List<DeviceEvent> phone, List<CalendarEntry> entries) {
        List<DeviceEvent> out = new ArrayList<>();
        if (phone == null) return out;
        Set<String> own = new HashSet<>();
        if (entries != null) {
            for (CalendarEntry e : entries) {
                if (e.isExportedToPhone() && e.getExternalEventId() != 0L) {
                    own.add(e.getExternalEventId() + "@" + e.getExternalBeginMillis());
                }
            }
        }
        for (DeviceEvent event : phone) {
            if (!own.contains(event.eventId + "@" + event.beginMillis)) out.add(event);
        }
        return out;
    }
}
