package com.example.bbettercalendar.devicecalendar;

import android.Manifest;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;

import dagger.hilt.android.qualifiers.ApplicationContext;

import java.util.List;
import java.util.Objects;
import java.util.TimeZone;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Guarda en el calendario del telefono los eventos que se crean en BBetter (solo si el usuario lo ha
 * encendido en «Calendarios del movil»). Solo toca los eventos que creo BBetter: los demas se cambian
 * en la app de calendario. Sin recordatorios en el movil: avisa BBetter. Llamar fuera del hilo
 * principal; ningun fallo del proveedor escapa.
 */
@Singleton
public class DeviceCalendarWriter {

    private static final String TAG = "DeviceCalendarWriter";

    private final Context context;
    private final DeviceCalendarSource source;
    private final DeviceCalendarPrefs prefs;
    private final PhoneLinks links;

    @Inject
    public DeviceCalendarWriter(@ApplicationContext Context context, DeviceCalendarSource source,
                                DeviceCalendarPrefs prefs, PhoneLinks links) {
        this.context = context;
        this.source = source;
        this.prefs = prefs;
        this.links = links;
    }

    public boolean hasPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** El usuario quiere que los eventos nuevos se guarden tambien en el movil. */
    public boolean isExportEnabled() {
        return prefs.isExportEnabled();
    }

    /**
     * Crea el evento en el calendario elegido. Sin permiso o sin ese calendario apaga la opcion (la hoja ya
     * la ensena apagada) para no fallar con cada evento. @return su id en el movil, o 0 si no se ha podido.
     */
    public long insert(CalendarEntry entry) {
        if (!hasPermission() || !source.hasPermission()) {
            prefs.setExportEnabled(false);
            return 0L;
        }
        List<DeviceCalendar> calendars = source.calendars();
        DeviceCalendar target = ExportTarget.chosen(calendars, prefs.getExportCalendarId());
        if (target == null) {
            // El calendario elegido ya no esta. Lista vacia = no se ha podido leer: no se decide nada.
            if (!calendars.isEmpty()) prefs.setExportEnabled(false);
            return 0L;
        }
        links.ensureLocal();
        ContentValues values = new ContentValues();
        values.put(CalendarContract.Events.CALENDAR_ID, target.id);
        values.put(CalendarContract.Events.TITLE, text(entry.getTitle()));
        values.put(CalendarContract.Events.DESCRIPTION, text(entry.getDescription()));
        putTimes(values, entry);
        try {
            Uri uri = context.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, values);
            return uri == null ? 0L : ContentUris.parseId(uri);
        } catch (RuntimeException e) {
            Log.w(TAG, "insert failed", e);
            return 0L;
        }
    }

    /**
     * Lleva al movil lo que ha cambiado de un evento exportado (solo eso: si alli es de dia completo,
     * cambiar el titulo no le toca las horas). Si alli lo han convertido en una serie no la cambia entera
     * por una de sus repeticiones. @return false si no se ha podido.
     */
    public boolean update(CalendarEntry before, CalendarEntry after) {
        ContentValues values = new ContentValues();
        if (!Objects.equals(text(before.getTitle()), text(after.getTitle()))) {
            values.put(CalendarContract.Events.TITLE, text(after.getTitle()));
        }
        if (!Objects.equals(text(before.getDescription()), text(after.getDescription()))) {
            values.put(CalendarContract.Events.DESCRIPTION, text(after.getDescription()));
        }
        if (before.getStartMillis() != after.getStartMillis()
                || before.getEndMillis() != after.getEndMillis()) {
            putTimes(values, after);
        }
        if (values.size() == 0) return true;
        if (!hasPermission() || !links.ensureLocal()) return false;
        try {
            PhoneEventRow event = source.eventById(before.getExternalEventId());
            if (event == null || event.recurring || !event.isCopyOf(before)) return false;
            return context.getContentResolver().update(uri(before.getExternalEventId()), values,
                    null, null) > 0;
        } catch (DeviceCalendarSource.LookupException | RuntimeException e) {
            Log.w(TAG, "update failed", e);
            return false;
        }
    }

    /**
     * Borra del movil la copia de una entrada que creo BBetter; si no la tiene, no hace nada. Si alli lo
     * han convertido en una serie, solo cancela la repeticion de esta entrada. @return false si no se ha podido.
     */
    public boolean delete(CalendarEntry entry) {
        long eventId = entry.getExternalEventId();
        if (!entry.isInPhone() || !hasPermission() || !links.ensureLocal()) return false;
        try {
            PhoneEventRow event = source.eventById(eventId);
            if (event == null || !event.isCopyOf(entry)) return false;
            if (event.recurring) {
                // Sin _SYNC_ID (calendario local, o aun sin sincronizar) el proveedor no sabe a que serie
                // pertenece la excepcion y esconde todas sus repeticiones: mejor dejar la serie como esta.
                if (event.syncId == null) return false;
                ContentValues cancel = new ContentValues();
                cancel.put(CalendarContract.Events.ORIGINAL_INSTANCE_TIME, entry.getExternalBeginMillis());
                cancel.put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED);
                return context.getContentResolver().insert(ContentUris.withAppendedId(
                        CalendarContract.Events.CONTENT_EXCEPTION_URI, eventId), cancel) != null;
            }
            return context.getContentResolver().delete(uri(eventId), null, null) > 0;
        } catch (DeviceCalendarSource.LookupException | RuntimeException e) {
            Log.w(TAG, "delete failed", e);
            return false;
        }
    }

    private static void putTimes(ContentValues values, CalendarEntry entry) {
        long start = entry.getStartMillis();
        values.put(CalendarContract.Events.DTSTART, start);
        values.put(CalendarContract.Events.DTEND, Math.max(start, entry.getEndMillis()));
        values.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
        values.put(CalendarContract.Events.ALL_DAY, 0);
    }

    private static Uri uri(long eventId) {
        return ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
