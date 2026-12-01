package com.example.bbettercalendar.devicecalendar;

/**
 * Una instancia de evento del telefono. Para un evento de dia completo beginMillis/endMillis ya
 * estan en el dia LOCAL (DeviceEventTimes); endMillis es exclusivo (inicio del dia siguiente).
 */
public class DeviceEvent {
    public final long eventId;
    public final long calendarId;
    public final String calendarName;
    public final int calendarColor;
    public final String title;
    public final long beginMillis;
    public final long endMillis;
    public final boolean allDay;
    public final String location;
    public final String description;
    public final String syncId;
    public final boolean canWrite;

    public DeviceEvent(long eventId, long calendarId, String calendarName, int calendarColor,
                       String title, long beginMillis, long endMillis, boolean allDay,
                       String location, String description, String syncId, boolean canWrite) {
        this.eventId = eventId;
        this.calendarId = calendarId;
        this.calendarName = calendarName;
        this.calendarColor = calendarColor;
        this.title = title;
        this.beginMillis = beginMillis;
        this.endMillis = endMillis;
        this.allDay = allDay;
        this.location = location;
        this.description = description;
        this.syncId = syncId;
        this.canWrite = canWrite;
    }
}
