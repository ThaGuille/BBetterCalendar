package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.stats.ConsentRecord;

import org.junit.Test;

// Quien no ha aceptado un texto que cuente el bloqueo de Focus no lo tiene.
public class AccessibilityConsentTest {

    private static final int WITH_FOCUS = ConsentRecord.ACCESSIBILITY_DISCLOSURE_WITH_FOCUS;

    @Test
    public void sinRegistroOConUnTextoAnteriorNoVale() {
        assertFalse(AccessibilityConsent.accepts(null, WITH_FOCUS));
        assertFalse(AccessibilityConsent.accepts(accepted(1), WITH_FOCUS));
        assertFalse(AccessibilityConsent.accepts(accepted(2), WITH_FOCUS));
    }

    @Test
    public void elTextoConFocusYLosSiguientesValen() {
        assertTrue(AccessibilityConsent.accepts(accepted(3), WITH_FOCUS));
        assertTrue(AccessibilityConsent.accepts(accepted(4), WITH_FOCUS));
    }

    @Test
    public void elTextoVigenteCuentaElBloqueoDeFocus() {
        assertTrue(AccessibilityConsent.accepts(
                accepted(ConsentRecord.ACCESSIBILITY_DISCLOSURE_VERSION), WITH_FOCUS));
    }

    // null = aún sin leer de la base.
    @Test
    public void unaTareaSoloNoArmaSinServicioOSabiendoQueElTextoNoSeAcepto() {
        assertTrue(AccessibilityConsent.mayArm(true, null));
        assertTrue(AccessibilityConsent.mayArm(true, true));
        assertFalse(AccessibilityConsent.mayArm(true, false));
        assertFalse(AccessibilityConsent.mayArm(false, null));
        assertFalse(AccessibilityConsent.mayArm(false, true));
        assertFalse(AccessibilityConsent.mayArm(false, false));
    }

    @Test
    public void soloSeTapaConElServicioYElTextoAceptado() {
        assertTrue(AccessibilityConsent.mayCover(true, true));
        assertFalse(AccessibilityConsent.mayCover(true, null));
        assertFalse(AccessibilityConsent.mayCover(true, false));
        assertFalse(AccessibilityConsent.mayCover(false, true));
    }

    // Con el 🚫 armado, salir solo cuenta como fallo si falta aceptar el texto con el permiso dado.
    @Test
    public void conElServicioYElTextoSinAceptarSalirCuenta() {
        assertTrue(AccessibilityConsent.renewalPending(true, false));
        assertFalse(AccessibilityConsent.renewalPending(true, null));
        assertFalse(AccessibilityConsent.renewalPending(true, true));
        assertFalse(AccessibilityConsent.renewalPending(false, false));
    }

    private static ConsentRecord accepted(int version) {
        return new ConsentRecord(ConsentRecord.KEY_ACCESSIBILITY_BLOCKING, 1L, version);
    }
}
