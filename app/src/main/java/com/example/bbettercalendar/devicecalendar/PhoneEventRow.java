package com.example.bbettercalendar.devicecalendar;

import androidx.annotation.Nullable;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;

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

    /** Con el mismo id local pero otro identificador de sincronizacion: es otro evento. */
    boolean isAnotherThan(@Nullable String knownSyncId) {
        return knownSyncId != null && syncId != null && !knownSyncId.equals(syncId);
    }

    /**
     * Es la copia de {@code entry} y no otro evento que ahora tiene su id: antes de cambiarlo o borrarlo.
     * Sin identificador de sincronizacion por ambos lados, al menos el titulo o el inicio han de ser los suyos.
     */
    boolean isCopyOf(CalendarEntry entry) {
        if (entry.getExternalSyncId() != null && syncId != null) return !isAnotherThan(entry.getExternalSyncId());
        return beginMillis == entry.getExternalBeginMillis()
                || (title == null ? "" : title).equals(entry.getTitle() == null ? "" : entry.getTitle());
    }
}
