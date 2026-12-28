package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

// Minutos que enseña la portada de concentracion y cuando toca repintarla.
public class CoverTimeTest {

    private static final long MIN = CoverTime.MINUTE_MILLIS;
    private static final long NOW = 1_000_000L;

    @Test
    public void losMinutosSeRedondeanHaciaArriba() {
        assertEquals(12, CoverTime.minutesLeft(NOW, NOW + 12 * MIN));
        assertEquals(12, CoverTime.minutesLeft(NOW, NOW + 11 * MIN + 1));
        assertEquals(1, CoverTime.minutesLeft(NOW, NOW + 1));
        assertEquals(0, CoverTime.minutesLeft(NOW, NOW));
        assertEquals(0, CoverTime.minutesLeft(NOW, NOW - MIN));
    }

    @Test
    public void elRepintadoCaeJustoTrasElCambioDeMinuto() {
        long end = NOW + 11 * MIN + 20_000L;
        long wait = CoverTime.untilNextMinute(NOW, end);
        assertEquals(12, CoverTime.minutesLeft(NOW + 19_999L, end));
        assertEquals(11, CoverTime.minutesLeft(NOW + wait, end));
        assertEquals(20_050L, wait);
        // Minuto exacto: se ven 12 durante el minuto entero.
        assertEquals(MIN + 50L, CoverTime.untilNextMinute(NOW, NOW + 12 * MIN));
    }

    @Test
    public void pasadaLaHoraSeReintentaSinBucleApretado() {
        assertEquals(CoverTime.RETRY_MILLIS, CoverTime.untilNextMinute(NOW, NOW));
        assertEquals(CoverTime.RETRY_MILLIS, CoverTime.untilRelease(NOW, NOW - 1));
        assertEquals(MIN + 50L, CoverTime.untilRelease(NOW, NOW + MIN));
    }
}
