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

    @Inject
    public DeviceCalendarWriter(@ApplicationContext Context context, DeviceCalendarSource source,
                                DeviceCalendarPrefs prefs) {
        this.context = context;
        this.source = source;
        this.prefs = prefs;
    }

    public boolean hasPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** El usuario quiere que los eventos nuevos se guarden tambien en el movil. */
    public boolean isExportEnabled() {
        return prefs.isExportEnabled();
    }

    /** Crea el evento en el calendario elegido. @return su id en el movil, o 0 si no se ha podido. */
    public long insert(CalendarEntry entry) {
        if (!hasPermission() || !source.hasPermission()) return 0L;
        DeviceCalendar target = ExportTarget.chosen(source.calendars(), prefs.getExportCalendarId());
        if (target == null) return 0L;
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
     * Lleva al movil lo que ha cambiado de un evento exportado (solo eso: si alli es de dia completo o
     * se repite, cambiar el titulo no le toca las horas). @return false si no se ha podido.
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
        if (!hasPermission()) return false;
        try {
            return context.getContentResolver().update(uri(before.getExternalEventId()), values,
                    null, null) > 0;
        } catch (RuntimeException e) {
            Log.w(TAG, "update failed", e);
            return false;
        }
    }

    /** Borra del movil un evento que creo BBetter. @return false si no se ha podido. */
    public boolean delete(long eventId) {
        if (eventId <= 0L || !hasPermission()) return false;
        try {
            return context.getContentResolver().delete(uri(eventId), null, null) > 0;
        } catch (RuntimeException e) {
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
