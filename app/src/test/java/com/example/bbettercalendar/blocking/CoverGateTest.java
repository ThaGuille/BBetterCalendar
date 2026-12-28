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
    private static final String UNINSTALLER = "com.google.android.packageinstaller";
    private static final String WIDGET = "com.google.android.googlequicksearchbox";

    @Test
    public void unaActivitySiempreCuenta_sinPreguntarAlSistema() {
        assertTrue(CoverGate.isAppChange(true, CHROME, LAUNCHER, false, null));
    }

    @Test
    public void elDialogoDeLaAppRecienAbiertaCuenta() {
        assertTrue(CoverGate.isAppChange(false, CHROME, LAUNCHER, false, front(CHROME, true)));
    }

    @Test
    public void laVentanaDeUnaAppQueNoEstaDelanteNoCuenta() {
        // El buscador de Google al ir a inicio, o una app exenta con la bloqueada todavia delante.
        assertFalse(CoverGate.isAppChange(false, WIDGET, CHROME, false, front(LAUNCHER, true)));
        assertFalse(CoverGate.isAppChange(false, WIDGET, CHROME, false, front(CHROME, true)));
    }

    @Test
    public void unDialogoDeLaAppYaAplicadaNoSeVuelveADecidir() {
        assertFalse(CoverGate.isAppChange(false, CHROME, CHROME, false, null));
    }

    @Test
    public void sinAccesoAlUsoOSinIconoNoCuenta() {
        assertFalse(CoverGate.isAppChange(false, CHROME, LAUNCHER, false, noAccess()));
        assertFalse(CoverGate.isAppChange(false, "permisos", LAUNCHER, false, front("permisos", false)));
    }

    @Test
    public void laVentanaDeDesinstalarCuentaAunqueSoloAviseSuDialogo() {
        // No sale en el lanzador; sin acceso al uso (solo Focus) tampoco se puede quedar tapada.
        assertTrue(CoverGate.isAppChange(false, UNINSTALLER, CHROME, true, front(UNINSTALLER, false)));
        assertTrue(CoverGate.isAppChange(false, UNINSTALLER, CHROME, true, noAccess()));
    }

    @Test
    public void unaVentanaSueltaDeAjustesNoDestapaLaAppDeDelante() {
        assertFalse(CoverGate.isAppChange(false, UNINSTALLER, CHROME, true, front(CHROME, true)));
        assertFalse(CoverGate.isAppChange(false, UNINSTALLER, UNINSTALLER, true, null));
        // Con acceso al uso y nada abierto en el ultimo minuto: la app tapada sigue delante.
        assertFalse(CoverGate.isAppChange(false, UNINSTALLER, CHROME, true, front(null, false)));
    }

    private static CoverGate.FrontApp noAccess() {
        return front(null, true, false);
    }

    private static CoverGate.FrontApp front(String lastResumed, boolean launchable) {
        return front(lastResumed, launchable, true);
    }

    private static CoverGate.FrontApp front(String lastResumed, boolean launchable, boolean usageAccess) {
        return new CoverGate.FrontApp() {
            @Override
            public String lastResumedPackage() {
                return lastResumed;
            }

            @Override
            public boolean hasUsageAccess() {
                return usageAccess;
            }

            @Override
            public boolean isLaunchable(String packageName) {
                return launchable;
            }
        };
    }
}
