package com.example.bbettercalendar.welcome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import com.example.bbettercalendar.welcome.WelcomeSteps.Step;

public class WelcomeStepsTest {

    @Test
    public void cincoPasos_deLaPortadaAEmpezar() {
        assertEquals(5, WelcomeSteps.COUNT);
        assertEquals(0, WelcomeSteps.number(Step.COVER));
        assertEquals(5, WelcomeSteps.number(Step.START));
        assertEquals(Step.GOAL, WelcomeSteps.next(Step.COVER));
        assertEquals(Step.START, WelcomeSteps.next(Step.PERMISSIONS));
        assertEquals(Step.START, WelcomeSteps.next(Step.START));
    }

    @Test
    public void atras_unPaso_yEnLaPortadaSale() {
        assertEquals(Step.PERMISSIONS, WelcomeSteps.previous(Step.START));
        assertNull(WelcomeSteps.previous(Step.COVER));
    }

    @Test
    public void alVolver_sigueDondeEstaba_peroNuncaSinObjetivo() {
        assertEquals(Step.HOUR, WelcomeSteps.restore("HOUR", true));
        assertEquals(Step.GOAL, WelcomeSteps.restore("HOUR", false));
        assertEquals(Step.GOAL, WelcomeSteps.restore("GOAL", false));
        assertEquals(Step.COVER, WelcomeSteps.restore(null, true));
        assertEquals(Step.COVER, WelcomeSteps.restore("OTRO", true));
    }
}
