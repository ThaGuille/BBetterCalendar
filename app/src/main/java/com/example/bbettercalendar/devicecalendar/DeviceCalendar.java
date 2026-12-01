package com.example.bbettercalendar.devicecalendar;

/** Un calendario del telefono (CalendarContract.Calendars), solo lectura. */
public class DeviceCalendar {
    public final long id;
    public final String displayName;
    public final String accountName;
    public final String accountType;
    public final int color;
    public final boolean canWrite;

    public DeviceCalendar(long id, String displayName, String accountName, String accountType,
                          int color, boolean canWrite) {
        this.id = id;
        this.displayName = displayName;
        this.accountName = accountName;
        this.accountType = accountType;
        this.color = color;
        this.canWrite = canWrite;
    }
}
