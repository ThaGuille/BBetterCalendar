package com.example.bbettercalendar.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;

import org.junit.After;
import org.junit.Test;

/** El aviso de una tarea completada no puede desligar la que ya esta en marcha. */
public class FocusTargetTest {

    @After
    public void tearDown() {
        FocusTarget.clear();
    }

    @Test
    public void completarLaTareaLigadaLaDesliga() {
        FocusTarget.set(7, "A", 25);
        FocusTarget.clearIf(7);
        assertFalse(FocusTarget.isSet());
    }

    @Test
    public void unaTareaHechaRetiradaOBorradaSeSuelta() {
        CalendarEntry entry = new CalendarEntry();
        assertFalse(HomeViewModel.isGone(entry));
        assertTrue(HomeViewModel.isGone(null));
        entry.setDismissed(true);
        assertTrue(HomeViewModel.isGone(entry));
        entry.setDismissed(false);
        entry.setDone(true);
        assertTrue(HomeViewModel.isGone(entry));
    }

    @Test
    public void completarOtraDejaLaQueEstaEnMarcha() {
        FocusTarget.set(8, "B", 25);
        FocusTarget.clearIf(7);
        assertEquals(8, FocusTarget.getEntryId());
    }

    @Test
    public void soloLaTareaLigadaDesdeUnProyectoLaAvisaProjects() {
        FocusTarget.set(new TaskFocusRequest(7, "A", 25, 0, false, 3, "Tesis", null, 0));
        assertTrue(FocusTarget.isProjectTask(7));
        assertFalse(FocusTarget.isProjectTask(8));
        FocusTarget.set(7, "A", 25); // desde Inicio: sin proyecto
        assertFalse(FocusTarget.isProjectTask(7));
        FocusTarget.clear();
        assertFalse(FocusTarget.isProjectTask(0));
    }
}
