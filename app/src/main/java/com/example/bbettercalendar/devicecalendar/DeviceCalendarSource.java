package com.example.bbettercalendar.devicecalendar;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;

import androidx.core.content.ContextCompat;

import dagger.hilt.android.qualifiers.ApplicationContext;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Lee el calendario del telefono (CalendarContract). Solo lectura: nunca escribe. Llamar fuera del
 * hilo principal (ContentResolver). Sin permiso o sin ids devuelve vacio sin consultar; una
 * SecurityException (permiso retirado en caliente) nunca escapa. Publica y no final para mockearla.
 */
@Singleton
public class DeviceCalendarSource {

    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private final Context context;
    private final List<Runnable> listeners = new ArrayList<>();
    private ContentObserver observer;

    @Inject
    public DeviceCalendarSource(@ApplicationContext Context context) {
        this.context = context;
    }

    public boolean hasPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    public List<DeviceCalendar> calendars() {
        if (!hasPermission()) return Collections.emptyList();
        List<DeviceCalendar> out = new ArrayList<>();
        String[] proj = {
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.ACCOUNT_TYPE,
                CalendarContract.Calendars.CALENDAR_COLOR,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL};
        try (Cursor c = context.getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI, proj, null, null,
                CalendarContract.Calendars.ACCOUNT_NAME + ", "
                        + CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)) {
            if (c == null) return out;
            while (c.moveToNext()) {
                out.add(new DeviceCalendar(c.getLong(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getInt(4),
                        c.getInt(5) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR));
            }
        } catch (SecurityException e) {
            return Collections.emptyList();
        }
        return out;
    }

    /** Instancias que se solapan con [start, end] (ms) de los calendarios dados. */
    public List<DeviceEvent> instancesBetween(long start, long end, Set<Long> calendarIds) {
        if (calendarIds == null || calendarIds.isEmpty() || !hasPermission()) {
            return Collections.emptyList();
        }
        // Ventana ampliada un dia por lado: las instancias de dia completo van en medianoche UTC y
        // al pasarlas a local pueden caer dentro de [start, end] aunque su begin UTC quede fuera.
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, start - DAY_MS);
        ContentUris.appendId(b, end + DAY_MS);
        StringBuilder sel = new StringBuilder(CalendarContract.Instances.CALENDAR_ID + " IN (");
        boolean first = true;
        for (Long id : calendarIds) {
            if (!first) sel.append(',');
            sel.append(id.longValue());
            first = false;
        }
        sel.append(')');
        String[] proj = {
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
                CalendarContract.Instances.CALENDAR_COLOR,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Events._SYNC_ID,
                CalendarContract.Instances.CALENDAR_ACCESS_LEVEL};
        List<DeviceEvent> out = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        try (Cursor c = context.getContentResolver().query(b.build(), proj, sel.toString(), null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                boolean allDay = c.getInt(7) == 1;
                long[] t = DeviceEventTimes.toLocal(c.getLong(5), c.getLong(6), allDay, zone);
                if (t[1] < start || t[0] > end) continue;
                out.add(new DeviceEvent(c.getLong(0), c.getLong(1), c.getString(2), c.getInt(3),
                        c.getString(4), t[0], t[1], allDay, c.getString(8), c.getString(9),
                        c.getString(10),
                        c.getInt(11) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR));
            }
        } catch (SecurityException e) {
            return Collections.emptyList();
        }
        return out;
    }

    /** Costura para tests JVM: el ContentObserver real necesita Looper (no existe en la JVM). */
    ContentObserver createObserver() {
        return new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange) {
                List<Runnable> copy;
                synchronized (DeviceCalendarSource.this) {
                    copy = new ArrayList<>(listeners);
                }
                for (Runnable r : copy) r.run();
            }
        };
    }

    public synchronized void addChangeListener(Runnable listener) {
        listeners.add(listener);
        if (observer == null) {
            ContentObserver candidate = createObserver();
            try {
                context.getContentResolver().registerContentObserver(
                        CalendarContract.CONTENT_URI, true, candidate);
                // solo queda registrado si el registro funciono: si no, el siguiente
                // addChangeListener (p. ej. tras conceder el permiso) lo intenta otra vez
                observer = candidate;
            } catch (SecurityException ignored) {
                // sin permiso no hay cambios que observar
            }
        }
    }

    public synchronized void removeChangeListener(Runnable listener) {
        listeners.remove(listener);
        if (listeners.isEmpty() && observer != null) {
            ContentResolver cr = context.getContentResolver();
            cr.unregisterContentObserver(observer);
            observer = null;
        }
    }
}
