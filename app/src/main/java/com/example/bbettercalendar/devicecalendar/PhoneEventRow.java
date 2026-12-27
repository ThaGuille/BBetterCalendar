package com.example.bbettercalendar.devicecalendar;

/**
 * Un evento del telefono tal y como esta en {@code CalendarContract.Events} (no una instancia): lo
 * que {@link LinkReconciler} necesita para volver a encontrarlo. Horas en local (DeviceEventTimes).
 */
public final class PhoneEventRow {
    public final long eventId;
    public final String syncId;
    public final String title;
    public final String description;
    public final long beginMillis;
    public final long endMillis;
    public final boolean recurring;

    public PhoneEventRow(long eventId, String syncId, String title, String description,
                         long beginMillis, long endMillis, boolean recurring) {
        this.eventId = eventId;
        this.syncId = syncId;
        this.title = title;
        this.description = description;
        this.beginMillis = beginMillis;
        this.endMillis = endMillis;
        this.recurring = recurring;
    }
}
