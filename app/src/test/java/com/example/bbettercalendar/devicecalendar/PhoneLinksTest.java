package com.example.bbettercalendar.devicecalendar;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
