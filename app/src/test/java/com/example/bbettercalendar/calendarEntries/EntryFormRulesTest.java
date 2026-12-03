package com.example.bbettercalendar.calendarEntries;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** Reglas puras del formulario del Calendario: hora inicial, fecha límite, duraciones y avisos al editar. */
public class EntryFormRulesTest {

    private static final TimeZone MADRID = TimeZone.getTimeZone("Europe/Madrid");

    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(MADRID);
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    // ---- defaultStart ----

    @Test
    public void sinDiaElegido_naceAhoraSinSegundos() {
        long now = at(2026, 12, 3, 10, 17) + 42_000L;
        assertEquals(at(2026, 12, 3, 10, 17), EntryFormRules.defaultStart(-1L, now, MADRID));
        assertEquals(at(2026, 12, 3, 10, 17), EntryFormRules.defaultStart(0L, now, MADRID));
    }

    @Test
    public void hoyElegido_naceEnLaProximaHoraEnPunto() {
        long now = at(2026, 12, 3, 10, 17);
        long today = at(2026, 12, 3, 0, 0);
        assertEquals(at(2026, 12, 3, 11, 0), EntryFormRules.defaultStart(today, now, MADRID));
    }

    @Test
    public void hoyElegidoDeNoche_noSaltaDeDia() {
        long now = at(2026, 12, 3, 23, 40);
        long today = at(2026, 12, 3, 0, 0);
        assertEquals(at(2026, 12, 3, 23, 0), EntryFormRules.defaultStart(today, now, MADRID));
    }

    @Test
    public void otroDiaElegido_naceALasNueve() {
        long now = at(2026, 12, 3, 22, 5);
        assertEquals(at(2026, 12, 9, 9, 0),
                EntryFormRules.defaultStart(at(2026, 12, 9, 0, 0), now, MADRID));
        assertEquals(at(2026, 11, 30, 9, 0),
                EntryFormRules.defaultStart(at(2026, 11, 30, 0, 0), now, MADRID));
    }

    @Test
    public void unInstanteConHora_seRespeta() {
        long now = at(2026, 12, 3, 10, 17);
        assertEquals(at(2026, 12, 3, 16, 30),
                EntryFormRules.defaultStart(at(2026, 12, 3, 16, 30), now, MADRID));
    }

    // ---- fecha límite ----

    @Test
    public void laFechaLimiteVaAlFinalDeSuDia() {
        long expected = at(2026, 12, 4, 23, 59);
        assertEquals(expected, EntryFormRules.deadlineOfDay(at(2026, 12, 4, 0, 0), MADRID));
        assertEquals(expected, EntryFormRules.deadlineOfDay(at(2026, 12, 4, 15, 20) + 999L, MADRID));
        // Idempotente: reaplicarla a una fecha límite ya guardada no la mueve.
        assertEquals(expected, EntryFormRules.deadlineOfDay(expected, MADRID));
    }

    // ---- duración ----

    @Test
    public void lasDuracionesRapidasSonLasDelTemporizador() {
        assertArrayEquals(new int[]{0, 25, 50, 90, 120}, EntryFormRules.DURATION_PRESETS);
        assertTrue(EntryFormRules.isDurationPreset(0));
        assertTrue(EntryFormRules.isDurationPreset(50));
        assertFalse(EntryFormRules.isDurationPreset(75));
    }

    @Test
    public void minutosDeUnaDuracionGuardada() {
        assertEquals(50, EntryFormRules.durationMinutes(3_000_000L));
        assertEquals(0, EntryFormRules.durationMinutes(0L));
        assertEquals(0, EntryFormRules.durationMinutes(-5L));
    }

    @Test
    public void alEditar_laMetaSoloCambiaSiCambiaLaDuracion() {
        // Tarea de proyecto con duración y sin pomodoro: tocar otra cosa no le pone meta.
        assertEquals(0, EntryFormRules.targetAfterEdit(50, 0, 50));
        // Misma duración: conserva la meta que tenía.
        assertEquals(50, EntryFormRules.targetAfterEdit(50, 50, 50));
        // Duración nueva: la meta es la duración nueva (0 = sin meta).
        assertEquals(25, EntryFormRules.targetAfterEdit(50, 50, 25));
        assertEquals(0, EntryFormRules.targetAfterEdit(50, 50, 0));
        assertEquals(90, EntryFormRules.targetAfterEdit(0, 0, 90));
    }

    // ---- avisos ----

    @Test
    public void alEditar_seConservaElAvisoALaHoraQueElFormularioNoEnsena() {
        boolean[] form = {false, true, false, false, false, false, false};
        boolean[] existing = {true, false, false, false, false, false, false, true};
        assertArrayEquals(new boolean[]{false, true, false, false, false, false, false, true},
                EntryFormRules.mergeNotifications(form, existing));
    }

    @Test
    public void avisosConFilaCortaONula() {
        boolean[] form = {true, false, false, false, false, false, false};
        assertArrayEquals(form, EntryFormRules.mergeNotifications(form, null));
        assertArrayEquals(form, EntryFormRules.mergeNotifications(form, new boolean[3]));
    }
}
