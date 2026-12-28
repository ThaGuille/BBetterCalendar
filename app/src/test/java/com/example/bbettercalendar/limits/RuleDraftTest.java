package com.example.bbettercalendar.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class RuleDraftTest {

    @Test
    public void cadaPasoSigueLosPasosDelTramo() {
        RuleDraft d = RuleDraft.hourly(20);
        assertEquals(LimitSteps.nextMinutes(20, 1), d.stepMinutes(0, true).get(0).minutes());
        assertEquals(LimitSteps.previousMinutes(20, 1), d.stepMinutes(0, false).get(0).minutes());
        assertEquals("el borrador anterior no cambia", 20, d.get(0).minutes());
    }

    @Test
    public void unaCifraEscritaSeAjustaAlTramo() {
        RuleDraft d = RuleDraft.hourly(20);
        assertEquals(LimitSteps.clampMinutes(500, 1), d.setMinutes(0, 500).get(0).minutes());
        assertEquals(LimitSteps.clampMinutes(0, 1), d.setMinutes(0, 0).get(0).minutes());
        assertEquals(17, d.setMinutes(0, 17).get(0).minutes());
    }

    @Test
    public void elPeriodoSaltaElDelOtroLimite() {
        RuleDraft d = new RuleDraft(false, Arrays.asList(new LimitSpec(20, 1), new LimitSpec(60, 24)));
        RuleDraft up = d;
        while (up.canStepPeriod(0, true)) {
            up = up.stepPeriod(0, true);
            assertTrue(up.get(0).periodHours() != 24);
        }
        assertFalse(d.canStepPeriod(0, false));
    }

    @Test
    public void alAcortarElPeriodoLosMinutosCaben() {
        RuleDraft d = new RuleDraft(false, Arrays.asList(new LimitSpec(180, 24)));
        while (d.canStepPeriod(0, false)) d = d.stepPeriod(0, false);
        assertEquals(1, d.get(0).periodHours());
        assertTrue(d.get(0).minutes() < 60);
    }

    @Test
    public void elSegundoLimiteEsAlDiaOCadaHoraYNoHayTercero() {
        RuleDraft d = RuleDraft.hourly(20).add();
        assertEquals(new LimitSpec(RuleDraft.APP_DAILY_MINUTES, 24), d.get(1));
        assertFalse(d.canAdd());
        assertEquals(2, d.add().size());
        RuleDraft daily = new RuleDraft(true, Arrays.asList(new LimitSpec(180, 24))).add();
        assertEquals(new LimitSpec(RuleDraft.PHONE_HOURLY_MINUTES, 1), daily.get(1));
    }

    @Test
    public void elUltimoLimiteNoSeQuita() {
        RuleDraft d = RuleDraft.hourly(20).add();
        assertEquals(1, d.remove(0).size());
        assertEquals(24, d.remove(0).get(0).periodHours());
        assertEquals(1, d.remove(0).remove(0).size());
    }

    @Test
    public void avisaSiElLimiteLargoNoDejaMasQueElCorto() {
        assertTrue(new RuleDraft(false, Arrays.asList(new LimitSpec(20, 1), new LimitSpec(20, 24)))
                .longLimitIsUseless());
        assertFalse(RuleDraft.hourly(20).add().longLimitIsUseless());
    }
}
