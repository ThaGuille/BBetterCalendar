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

import androidx.annotation.Nullable;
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
 * Lee el calendario del telefono (CalendarContract). Solo lectura (escribe DeviceCalendarWriter). Llamar fuera del
 * hilo principal (ContentResolver). Sin permiso o sin ids devuelve vacio sin consultar; una
 * SecurityException (permiso retirado en caliente) nunca escapa. Publica y no final para mockearla.
 */
@Singleton
public class DeviceCalendarSource {

    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private static final String[] INSTANCE_PROJECTION = {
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
        List<DeviceEvent> out = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        try (Cursor c = context.getContentResolver().query(b.build(), INSTANCE_PROJECTION, sel.toString(), null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                DeviceEvent event = readInstance(c, zone);
                if (event.endMillis < start || event.beginMillis > end) continue;
                out.add(event);
            }
        } catch (SecurityException e) {
            return Collections.emptyList();
        }
        return out;
    }

    /** La consulta no se ha podido hacer: no dice nada sobre si el evento existe. */
    public static final class LookupException extends Exception {
        LookupException(String message) {
            super(message);
        }
    }

    private static final String[] EVENT_PROJECTION = {
            CalendarContract.Events._ID,
            CalendarContract.Events._SYNC_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.RRULE,
            CalendarContract.Events.RDATE,
            CalendarContract.Events.ORIGINAL_INSTANCE_TIME,
            CalendarContract.Events.ORIGINAL_ALL_DAY};

    // Un evento borrado en el movil sigue en la tabla hasta que se sincroniza; uno cancelado no se ve.
    private static final String ALIVE = " AND " + CalendarContract.Events.DELETED + " = 0 AND ("
            + CalendarContract.Events.STATUS + " IS NULL OR " + CalendarContract.Events.STATUS + " != "
            + CalendarContract.Events.STATUS_CANCELED + ")";

    /** El evento con ese id; null si ya no existe. */
    @Nullable
    public PhoneEventRow eventById(long eventId) throws LookupException {
        return firstEvent(CalendarContract.Events._ID + " = ?" + ALIVE, String.valueOf(eventId), 0L);
    }

    /** El evento con ese identificador de sincronizacion (el id local cambia al volver a anadir la cuenta). */
    @Nullable
    public PhoneEventRow eventBySyncId(String syncId) throws LookupException {
        return firstEvent(CalendarContract.Events._SYNC_ID + " = ?" + ALIVE, syncId, 0L);
    }

    /** La excepcion de un evento repetido que sustituye a la instancia que empezaba en {@code beginMillis}. */
    @Nullable
    public PhoneEventRow exceptionOf(long eventId, long beginMillis) throws LookupException {
        return firstEvent(CalendarContract.Events.ORIGINAL_ID + " = ?" + ALIVE,
                String.valueOf(eventId), beginMillis);
    }

    // originalBegin != 0: solo la fila que sustituye a esa instancia.
    @Nullable
    private PhoneEventRow firstEvent(String selection, String arg, long originalBegin)
            throws LookupException {
        if (!hasPermission()) throw new LookupException("no permission");
        ZoneId zone = ZoneId.systemDefault();
        try (Cursor c = context.getContentResolver().query(CalendarContract.Events.CONTENT_URI,
                EVENT_PROJECTION, selection, new String[]{arg}, null)) {
            if (c == null) throw new LookupException("null cursor");
            while (c.moveToNext()) {
                if (originalBegin != 0L) {
                    long original = c.getLong(9);
                    long[] o = DeviceEventTimes.toLocal(original, original, c.getInt(10) == 1, zone);
                    if (o[0] != originalBegin) continue;
                }
                long begin = c.getLong(4);
                // Un evento repetido no tiene DTEND (usa DURATION); su instancia si trae el fin.
                long end = c.isNull(5) ? begin : c.getLong(5);
                long[] t = DeviceEventTimes.toLocal(begin, end, c.getInt(6) == 1, zone);
                boolean recurring = (c.getString(7) != null && !c.getString(7).isEmpty())
                        || (c.getString(8) != null && !c.getString(8).isEmpty());
                return new PhoneEventRow(c.getLong(0), c.getString(1), c.getString(2),
                        c.getString(3), t[0], t[1], recurring);
            }
            return null;
        } catch (RuntimeException e) {
            throw new LookupException(String.valueOf(e.getMessage()));
        }
    }

    /** Las instancias de un evento alrededor de {@code beginMillis} (un dia por lado). */
    public List<DeviceEvent> instancesOf(long eventId, long beginMillis) throws LookupException {
        if (!hasPermission()) throw new LookupException("no permission");
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, beginMillis - DAY_MS);
        ContentUris.appendId(b, beginMillis + DAY_MS);
        try (Cursor c = context.getContentResolver().query(b.build(), INSTANCE_PROJECTION,
                CalendarContract.Instances.EVENT_ID + " = " + eventId, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            if (c == null) throw new LookupException("null cursor");
            List<DeviceEvent> out = new ArrayList<>();
            ZoneId zone = ZoneId.systemDefault();
            while (c.moveToNext()) out.add(readInstance(c, zone));
            return out;
        } catch (RuntimeException e) {
            throw new LookupException(String.valueOf(e.getMessage()));
        }
    }

    private static DeviceEvent readInstance(Cursor c, ZoneId zone) {
        boolean allDay = c.getInt(7) == 1;
        long[] t = DeviceEventTimes.toLocal(c.getLong(5), c.getLong(6), allDay, zone);
        return new DeviceEvent(c.getLong(0), c.getLong(1), c.getString(2), c.getInt(3),
                c.getString(4), t[0], t[1], allDay, c.getString(8), c.getString(9), c.getString(10),
                c.getInt(11) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR);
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
