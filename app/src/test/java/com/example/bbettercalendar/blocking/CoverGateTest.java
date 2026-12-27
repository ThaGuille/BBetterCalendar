package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** La portada nunca se pone encima de la pantalla de bloqueo ni con la pantalla apagada. */
public class CoverGateTest {

    @Test
    public void unlockedAndInteractive_mayCover() {
        assertTrue(CoverGate.mayShowCover(false, true));
    }

    @Test
    public void lockScreen_isNeverCovered() {
        assertFalse(CoverGate.mayShowCover(true, true));
    }

    @Test
    public void screenOff_isNeverCovered_lockedOrNotYet() {
        assertFalse(CoverGate.mayShowCover(true, false));
        assertFalse(CoverGate.mayShowCover(false, false)); // lock delay after screen off
    }
}
