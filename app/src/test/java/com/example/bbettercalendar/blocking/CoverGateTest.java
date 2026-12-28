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

    // ---- que ventanas cuentan como cambio de app

    private static final String LAUNCHER = "launcher";
    private static final String CHROME = "com.android.chrome";
    private static final String WIDGET = "com.google.android.googlequicksearchbox";

    @Test
    public void unaActivitySiempreCuenta_sinPreguntarAlSistema() {
        assertTrue(CoverGate.isAppChange(true, CHROME, LAUNCHER, null));
    }

    @Test
    public void elDialogoDeLaAppRecienAbiertaCuenta() {
        assertTrue(CoverGate.isAppChange(false, CHROME, LAUNCHER, front(CHROME, true)));
    }

    @Test
    public void laVentanaDeUnaAppQueNoEstaDelanteNoCuenta() {
        // El buscador de Google al ir a inicio, o una app exenta con la bloqueada todavia delante.
        assertFalse(CoverGate.isAppChange(false, WIDGET, CHROME, front(LAUNCHER, true)));
        assertFalse(CoverGate.isAppChange(false, WIDGET, CHROME, front(CHROME, true)));
    }

    @Test
    public void unDialogoDeLaAppYaAplicadaNoSeVuelveADecidir() {
        assertFalse(CoverGate.isAppChange(false, CHROME, CHROME, null));
    }

    @Test
    public void sinAccesoAlUsoOSinIconoNoCuenta() {
        assertFalse(CoverGate.isAppChange(false, CHROME, LAUNCHER, front(null, true)));
        assertFalse(CoverGate.isAppChange(false, "permisos", LAUNCHER, front("permisos", false)));
    }

    private static CoverGate.FrontApp front(String lastResumed, boolean launchable) {
        return new CoverGate.FrontApp() {
            @Override
            public String lastResumedPackage() {
                return lastResumed;
            }

            @Override
            public boolean isLaunchable(String packageName) {
                return launchable;
            }
        };
    }
}
