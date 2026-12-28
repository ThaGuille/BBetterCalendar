package com.example.bbettercalendar.devicecalendar;

import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Los vinculos con el calendario del movil guardan el id del evento, que solo vale en este telefono. Una
 * copia de seguridad restaurada en otro trae la base de datos pero no {@link DeviceCalendarPrefs}: sin su
 * marca, los ids son de otro telefono y aqui podrian ser los de un evento ajeno. Se olvidan; lo que se
 * sincronizaba con una cuenta lo reencuentra {@link LinkReconciler} por su syncId.
 */
@Singleton
public class PhoneLinks {

    private final CalendarEntryDAO dao;
    private final DeviceCalendarPrefs prefs;

    @Inject
    public PhoneLinks(CalendarEntryDAO dao, DeviceCalendarPrefs prefs) {
        this.dao = dao;
        this.prefs = prefs;
    }

    /**
     * Llamar fuera del hilo principal antes de usar o guardar un id de evento.
     * @return false si los que habia eran de otro telefono y se acaban de olvidar.
     */
    public synchronized boolean ensureLocal() {
        if (prefs.areLinksLocal()) return true;
        boolean forgotten = dao.forgetPhoneEventIds() > 0;
        prefs.markLinksLocal();
        return !forgotten;
    }
}
