package com.example.bbettercalendar.devicecalendar;

import androidx.annotation.Nullable;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.projects.TaskAlarms;
import com.example.bbettercalendar.stats.FocusEventDAO;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Mantiene las filas vinculadas a un evento del telefono al dia con el (calendario-del-movil): si alli
 * cambian el titulo o la hora, la fila los copia; si el evento cambia de id (cuenta quitada y vuelta a
 * anadir) se reencuentra por su syncId; si ya no existe, la fila queda como entrada propia, o se borra
 * si era solo de extras y no tiene ninguno. Una consulta fallida (sin permiso, proveedor caido) no
 * cambia nada. Lo lanza el Calendario cada vez que recibe datos del telefono.
 */
@Singleton
public class LinkReconciler {

    private final DeviceCalendarSource source;
    private final PhoneLinks links;
    private final CalendarEntryDAO dao;
    private final FocusEventDAO focusEventDao;
    private final TaskAlarms alarms;
    private final ExecutorService executor;
    // Una pasada en cola vale por todas las que se pidan hasta que empiece.
    private final AtomicBoolean queued = new AtomicBoolean();

    @Inject
    public LinkReconciler(DeviceCalendarSource source, PhoneLinks links, CalendarEntryDAO dao, FocusEventDAO focusEventDao,
                          TaskAlarms alarms, @DbWriteExecutor ExecutorService executor) {
        this.source = source;
        this.links = links;
        this.dao = dao;
        this.focusEventDao = focusEventDao;
        this.alarms = alarms;
        this.executor = executor;
    }

    public void reconcile() {
        if (!queued.compareAndSet(false, true)) return;
        executor.execute(() -> {
            queued.set(false);
            links.ensureLocal();
            if (!source.hasPermission()) return;
            List<CalendarEntry> linked = dao.getPhoneLinked();
            if (linked == null) return;
            for (CalendarEntry entry : linked) {
                try {
                    reconcile(entry);
                } catch (DeviceCalendarSource.LookupException e) {
                    return; // no se sabe nada del telefono ahora: la proxima pasada lo vuelve a intentar
                }
            }
        });
    }

    private void reconcile(CalendarEntry entry) throws DeviceCalendarSource.LookupException {
        PhoneEventRow found = entry.getExternalEventId() == 0L ? null
                : find(entry.getExternalEventId(), entry.getExternalBeginMillis(), entry.getExternalSyncId());
        if (found == null && entry.getExternalSyncId() != null) {
            PhoneEventRow bySync = source.eventBySyncId(entry.getExternalSyncId());
            if (bySync != null) found = find(bySync.eventId, entry.getExternalBeginMillis(), null);
        }
        if (found != null) {
            copy(entry, found);
        } else if (entry.getExternalEventId() != 0L) {
            forget(entry);
        }
    }

    /** La instancia que empezaba en {@code begin}, donde este ahora; null si ya no existe. */
    @Nullable
    private PhoneEventRow find(long eventId, long begin, @Nullable String syncId)
            throws DeviceCalendarSource.LookupException {
        PhoneEventRow event = source.eventById(eventId);
        if (event == null) return null;
        // Con ese id hay ahora otro evento (se borraron los datos del calendario del telefono).
        if (event.isAnotherThan(syncId)) return null;
        // Un evento suelto se ha podido mover a cualquier dia: vale lo que diga su fila.
        if (!event.recurring) return event;
        DeviceEvent allDayNear = null;
        DeviceEvent sameDay = null;
        for (DeviceEvent i : source.instancesOf(eventId, begin)) {
            if (i.beginMillis == begin) return fromInstance(event, i);
            // De dia completo y otra zona horaria: el mismo dia empieza a otra hora.
            if (i.allDay && (allDayNear == null || Math.abs(i.beginMillis - begin)
                    < Math.abs(allDayNear.beginMillis - begin))) {
                allDayNear = i;
            }
            if (!i.allDay && sameDay(i.beginMillis, begin) && (sameDay == null
                    || Math.abs(i.beginMillis - begin) < Math.abs(sameDay.beginMillis - begin))) {
                sameDay = i;
            }
        }
        PhoneEventRow exception = source.exceptionOf(eventId, begin);
        if (exception != null) return exception;
        if (allDayNear != null && Math.abs(allDayNear.beginMillis - begin) < 12 * 3_600_000L) {
            return fromInstance(event, allDayNear);
        }
        // Se ha cambiado la hora de toda la serie: la repeticion de ese mismo dia.
        // Si esa ya tiene sus propios extras son dos al dia, y la de esta fila se ha borrado.
        if (sameDay == null || dao.findPhoneExtras(eventId, sameDay.beginMillis) != null) return null;
        return fromInstance(event, sameDay);
    }

    private static boolean sameDay(long a, long b) {
        ZoneId zone = ZoneId.systemDefault();
        return Instant.ofEpochMilli(a).atZone(zone).toLocalDate()
                .equals(Instant.ofEpochMilli(b).atZone(zone).toLocalDate());
    }

    private static PhoneEventRow fromInstance(PhoneEventRow event, DeviceEvent i) {
        return new PhoneEventRow(event.eventId, event.syncId, i.title, i.description,
                i.beginMillis, i.endMillis, true);
    }

    private void copy(CalendarEntry entry, PhoneEventRow phone) {
        String title = phone.title == null ? "" : phone.title;
        String description = phone.description == null || phone.description.isEmpty()
                ? null : phone.description;
        String oldDescription = entry.getDescription() == null || entry.getDescription().isEmpty()
                ? null : entry.getDescription();
        long end = Math.max(phone.beginMillis, phone.endMillis);
        boolean moved = entry.getStartMillis() != phone.beginMillis || entry.getEndMillis() != end;
        if (!moved && entry.getExternalEventId() == phone.eventId
                && entry.getExternalBeginMillis() == phone.beginMillis
                && Objects.equals(entry.getExternalSyncId(), phone.syncId)
                && title.equals(entry.getTitle()) && Objects.equals(oldDescription, description)) {
            return;
        }
        // El aviso programado lleva el titulo y la hora de antes: fuera antes de cambiar la fila.
        if (entry.isExportedToPhone()) alarms.onTaskClosed(entry);
        dao.updateFromPhone(entry.getId(), entry.getExternalEventId(), entry.getExternalBeginMillis(),
                phone.eventId, phone.beginMillis, phone.syncId, title, description,
                calendar(phone.beginMillis), calendar(end), end);
        if (entry.isExportedToPhone()) alarms.onTaskSaved(dao.getEventById(entry.getId()));
    }

    private void forget(CalendarEntry entry) {
        if (!entry.isExportedToPhone() && !PhoneEventExtras.hasExtras(entry)
                && focusEventDao.sumAttributedMinutes(entry.getId()) == 0) {
            dao.delete(entry);
            return;
        }
        dao.unlinkFromPhone(entry.getId(), entry.getExternalEventId());
    }

    private static Calendar calendar(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c;
    }
}
