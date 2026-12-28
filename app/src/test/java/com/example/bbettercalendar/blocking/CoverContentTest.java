package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitEvaluator.Source;

import org.junit.Test;

// Que piezas enseña la portada segun la decision (refs 08-portada-app y 09-portada-movil).
public class CoverContentTest {

    private static CoverContent paused(Source scope, int limit, int period, int tramo, int today,
                                       int pauses, int dayLimit) {
        return CoverContent.of(BlockDecisionEngine.Decision.paused(scope, limit, period, 1L,
                tramo * 60_000L, today * 60_000L, pauses, dayLimit));
    }

    @Test
    public void unaAppConLimiteDeUnaHoraEnsenaLasTresCifras() {
        CoverContent c = paused(Source.APP, 20, 1, 20, 49, 2, 60);
        assertEquals(CoverContent.Kind.APP, c.kind);
        assertEquals(CoverContent.Span.HOUR, c.span);
        assertTrue(c.showsApp());
        assertTrue(c.showsPeriodFigure());
        assertTrue(c.offersFocus());
        assertTrue(c.offersClose());
        assertFalse(c.showsAllowedApps());
        assertEquals(20, c.periodMinutes);
        assertEquals(49, c.todayMinutes);
        assertEquals(60, c.todayLimitMinutes);
        assertEquals(2, c.pausesToday);
    }

    @Test
    public void elMovilEnPausaEnsenaLasAppsQueSiguenAbiertasYNoLaTapada() {
        CoverContent c = paused(Source.PHONE, 30, 1, 30, 146, 3, 180);
        assertEquals(CoverContent.Kind.PHONE, c.kind);
        assertFalse(c.showsApp());
        assertFalse(c.offersClose());
        assertTrue(c.showsAllowedApps());
    }

    @Test
    public void conElLimiteDelDiaHoyNoSeRepite() {
        CoverContent c = paused(Source.APP, 60, 24, 61, 61, 1, 0);
        assertEquals(CoverContent.Span.DAY, c.span);
        assertFalse(c.showsPeriodFigure());
        // La regla ya no esta, pero la pausa recuerda su limite.
        assertEquals(60, c.todayLimitMinutes);
    }

    @Test
    public void sinLimiteDelDiaHoyVaSinTope() {
        CoverContent c = paused(Source.APP, 30, 2, 30, 72, 2, 0);
        assertEquals(CoverContent.Span.HOURS, c.span);
        assertEquals(2, c.periodHours);
        assertEquals(0, c.todayLimitMinutes);
    }

    @Test
    public void laPausaQueSeVeCuentaSiempre() {
        assertEquals(1, paused(Source.APP, 20, 1, 20, 20, 0, 0).pausesToday);
    }

    @Test
    public void elEscudoDeEnfoqueNoTieneCifrasNiOfreceOtroPomodoro() {
        CoverContent c = CoverContent.of(BlockDecisionEngine.Decision.focus(9L, true));
        assertEquals(CoverContent.Kind.FOCUS, c.kind);
        assertFalse(c.showsFigures());
        assertFalse(c.showsPeriodFigure());
        assertFalse(c.offersFocus());
        assertTrue(c.showsApp());
        // Vuelve a la sesion, con su hora de fin y su pausa.
        assertTrue(c.offersBBetter());
        assertTrue(c.offersClose());
        assertFalse(c.isWholeDay());
        assertEquals(9L, c.releaseAtMillis);
        assertTrue(c.pauseSpent);
    }

    @Test
    public void soloElLimiteDeUnDiaEnteroCierraElDia() {
        assertTrue(paused(Source.APP, 60, 24, 61, 61, 1, 0).isWholeDay());
        assertTrue(paused(Source.PHONE, 60, 24, 61, 61, 1, 0).isWholeDay());
        assertFalse(paused(Source.APP, 20, 1, 20, 49, 2, 60).isWholeDay());
        assertFalse(paused(Source.APP, 20, 1, 20, 49, 2, 60).offersBBetter());
    }

    @Test
    public void laPortadaSeRepintaSiCambiaElMotivoOLaHora() {
        BlockDecisionEngine.Decision focus = BlockDecisionEngine.Decision.focus(9L, false);
        assertTrue(focus.sameCover(BlockDecisionEngine.Decision.focus(9L, false)));
        assertFalse(focus.sameCover(BlockDecisionEngine.Decision.focus(10L, false)));
        assertFalse(focus.sameCover(BlockDecisionEngine.Decision.focus(9L, true)));
        assertFalse(focus.sameCover(BlockDecisionEngine.Decision.paused(Source.APP, 20, 1, 9L, 0, 0, 1, 0)));
        assertFalse(focus.sameCover(null));
    }
}
