package com.example.bbettercalendar.devicecalendar;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;

import org.junit.Test;

// Una copia de seguridad trae las filas vinculadas pero no las preferencias del calendario del movil.
public class PhoneLinksTest {

    private final CalendarEntryDAO dao = mock(CalendarEntryDAO.class);
    private final DeviceCalendarPrefs prefs = mock(DeviceCalendarPrefs.class);
    private final PhoneLinks links = new PhoneLinks(dao, prefs);

    @Test
    public void restauradoEnOtroTelefonoOlvidaLosIdsYNoDejaUsarlos() {
        when(dao.forgetPhoneEventIds()).thenReturn(2);
        assertFalse(links.ensureLocal());
        verify(prefs).markLinksLocal();
    }

    @Test
    public void unEventoAjenoConElMismoIdNoEsLaCopia() {
        CalendarEntry mine = new CalendarEntry.EventBuilder().setEventId(1)
                .setEventType(AddEventActivity.TYPE_EVENT).setEventTitle("Dentista")
                .setExternalLink(40L, 1_000L, null, true).build();
        assertTrue(new PhoneEventRow(40L, "s", "Dentista", "", 9_000L, 9_500L, false).isCopyOf(mine));
        assertTrue(new PhoneEventRow(40L, null, "Medico", "", 1_000L, 1_500L, false).isCopyOf(mine));
        assertFalse(new PhoneEventRow(40L, null, "Ajeno", "", 9_000L, 9_500L, false).isCopyOf(mine));
        mine.setExternalSyncId("s");
        assertTrue(new PhoneEventRow(40L, "s", "Medico", "", 9_000L, 9_500L, false).isCopyOf(mine));
        assertFalse(new PhoneEventRow(40L, "otro", "Dentista", "", 1_000L, 1_500L, false).isCopyOf(mine));
    }

    @Test
    public void sinVinculosPreviosSePuedeSeguir() {
        when(dao.forgetPhoneEventIds()).thenReturn(0);
        assertTrue(links.ensureLocal());
        verify(prefs).markLinksLocal();
    }

    @Test
    public void enElMismoTelefonoNoTocaNada() {
        when(prefs.areLinksLocal()).thenReturn(true);
        assertTrue(links.ensureLocal());
        verify(dao, never()).forgetPhoneEventIds();
    }
}
