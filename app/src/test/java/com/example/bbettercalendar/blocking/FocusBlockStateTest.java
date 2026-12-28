package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

// Aviso al servicio cuando el bloqueo de concentracion empieza, cambia o acaba.
public class FocusBlockStateTest {

    private final FakeSharedPreferences prefs = new FakeSharedPreferences();
    private int calls;

    private int callsAfter(Runnable change) {
        calls = 0;
        change.run();
        return calls;
    }

    @Test
    public void avisaAlEmpezarYAlAcabar() {
        FocusBlockState.observe(prefs, () -> calls++);
        assertTrue(callsAfter(() -> FocusBlockState.set(prefs, true, 60_000L, false)) > 0);
        assertTrue(callsAfter(() -> FocusBlockState.set(prefs, false, 0L, false)) > 0);
    }

    @Test
    public void elBaileDeMilisegundosDelFinNoAvisa() {
        FocusBlockState.set(prefs, true, 60_000L, false);
        FocusBlockState.observe(prefs, () -> calls++);
        assertEquals(0, callsAfter(() -> FocusBlockState.set(prefs, true, 60_007L, false)));
        assertTrue(callsAfter(() -> FocusBlockState.set(prefs, true, 90_000L, false)) > 0);
        assertTrue(callsAfter(() -> FocusBlockState.set(prefs, true, 90_000L, true)) > 0);
    }
}
