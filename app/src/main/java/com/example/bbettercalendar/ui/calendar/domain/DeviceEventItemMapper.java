package com.example.bbettercalendar.ui.calendar.domain;

import android.content.Context;

import com.example.bbettercalendar.devicecalendar.DeviceEvent;

import java.util.ArrayList;
import java.util.List;

/** DeviceEvent -> CalendarItem. Id 0: ni fila de calendarEntry (positivos) ni entrega (negativos). */
public final class DeviceEventItemMapper {

    private DeviceEventItemMapper() {}

    public static CalendarItem toItem(DeviceEvent event, int colorArgb) {
        long end = Math.max(event.endMillis, event.beginMillis);
        DeviceRef ref = new DeviceRef(event.eventId, event.beginMillis, event.calendarId,
                event.calendarName, event.calendarColor, event.allDay, event.canWrite, event.syncId);
        return new CalendarItem(0, event.title != null ? event.title : "", event.description,
                event.beginMillis, end, colorArgb, CalendarItem.Type.EVENT, ref);
    }

    /** Con la marca neutra de los eventos (la misma barra que el resto). */
    public static List<CalendarItem> toItems(List<DeviceEvent> events, Context ctx) {
        List<CalendarItem> out = new ArrayList<>();
        if (events == null) return out;
        int color = ColorResolver.colorFor(CalendarItem.Type.EVENT, ctx);
        for (DeviceEvent e : events) out.add(toItem(e, color));
        return out;
    }
}
