package com.example.bbettercalendar.notifications;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.configuration.Configuration;

import org.junit.Test;

/** Cuándo se puede volver a ofrecer el permiso de avisos. */
public class PermissionGateTest {

    private static final long NOW = 1_800_000_000_000L;

    private static Configuration asked(int times, long agoMillis) {
        Configuration c = new Configuration();
        c.setNotificationPermissionAskCount(times);
        c.setNotificationPermissionLastAskedMillis(NOW - agoMillis);
        return c;
    }

    @Test
    public void primeraVez_seOfrece() {
        assertTrue(PermissionGate.isTime(new Configuration(), AskReason.REMINDER, NOW));
    }

    @Test
    public void sinConfiguracionCargada_noSeOfrece() {
        assertFalse(PermissionGate.isTime(null, AskReason.REMINDER, NOW));
    }

    @Test
    public void trasUnaNegativa_esperaSieteDias() {
        long wait = PermissionGate.RETRY_AFTER_FIRST_DENY_MILLIS;
        assertEquals(7L * 24 * 3_600_000, wait);
        assertFalse(PermissionGate.isTime(asked(1, wait - 1), AskReason.REMINDER, NOW));
        assertTrue(PermissionGate.isTime(asked(1, wait), AskReason.REMINDER, NOW));
    }

    @Test
    public void trasDosNegativas_esperaCatorceDias() {
        long wait = PermissionGate.RETRY_AFTER_SECOND_DENY_MILLIS;
        assertFalse(PermissionGate.isTime(asked(2, wait - 1), AskReason.REMINDER, NOW));
        assertTrue(PermissionGate.isTime(asked(2, wait), AskReason.REMINDER, NOW));
    }

    @Test
    public void trasTresVeces_nuncaMas() {
        assertFalse(PermissionGate.isTime(asked(3, 365L * 24 * 3_600_000), AskReason.REMINDER, NOW));
    }

    @Test
    public void planearLaSiguienteSesion_noEsperaPeroRespetaElMaximo() {
        assertTrue(PermissionGate.isTime(asked(1, 60_000L), AskReason.NEXT_SESSION, NOW));
        assertFalse(PermissionGate.isTime(asked(3, 60_000L), AskReason.NEXT_SESSION, NOW));
    }
}
