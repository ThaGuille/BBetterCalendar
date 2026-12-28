package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FocusedTotalTest {

    private static final long MIN = 60_000L;

    @Test
    public void mediaDeLoConcentrado_noLoConfigurado() {
        FocusedTotal total = new FocusedTotal();
        total.add(20 * MIN);
        total.add(5 * MIN);
        total.finished(2);
        assertEquals(12 * MIN + 30_000L, total.finishedCycle(25 * MIN));
    }

    @Test
    public void sinSesionAcabada_loConfigurado() {
        FocusedTotal total = new FocusedTotal();
        assertEquals(25 * MIN, total.finishedCycle(25 * MIN));
        total.finished(0);
        assertEquals(25 * MIN, total.finishedCycle(25 * MIN));
    }

    @Test
    public void losMinutosDeAntes_noPasanALaTareaSiguiente() {
        FocusedTotal total = new FocusedTotal();
        total.add(25 * MIN);
        total.planStarted();
        total.add(10 * MIN);
        total.finished(1);
        assertEquals(10 * MIN, total.finishedCycle(25 * MIN));
    }

    @Test
    public void soloSeOlvidaCuandoNoQuedaSesion() {
        FocusedTotal total = new FocusedTotal();
        total.restore(10 * MIN);
        total.settle(true, 1, false);
        total.settle(false, 0, false);
        total.settle(true, 0, true);
        assertEquals(10 * MIN, total.millis());
        total.settle(true, 0, false);
        assertEquals(0L, total.millis());
    }
}
