package com.example.bbettercalendar.ui.calendar.domain;

/** Datos que lleva un CalendarItem cuando viene del calendario del movil. */
public final class DeviceRef {
    public final long eventId;
    public final long beginMillis;
    public final long calendarId;
    public final String calendarName;
    public final int calendarColor;
    public final boolean allDay;
    public final boolean canWrite;
    /** Identificador de sincronizacion del evento; null si no tiene. */
    public final String syncId;

    public DeviceRef(long eventId, long beginMillis, long calendarId, String calendarName,
                     int calendarColor, boolean allDay, boolean canWrite, String syncId) {
        this.eventId = eventId;
        this.beginMillis = beginMillis;
        this.calendarId = calendarId;
        this.calendarName = calendarName;
        this.calendarColor = calendarColor;
        this.allDay = allDay;
        this.canWrite = canWrite;
        this.syncId = syncId;
    }
}
