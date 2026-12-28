package com.example.bbettercalendar.sound;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.sound.FocusSoundPolicy.Focus;

import org.junit.Test;

public class FocusSoundPolicyTest {

    private static FocusSoundPolicy policy(boolean enabled, boolean live, boolean concentrating, Focus focus) {
        FocusSoundPolicy policy = new FocusSoundPolicy();
        policy.enabled = enabled;
        policy.sessionLive = live;
        policy.concentrating = concentrating;
        policy.focus = focus;
        return policy;
    }

    @Test
    public void playsOnlyWhileEnabledConcentratingAndHoldingFocus() {
        for (boolean enabled : new boolean[]{false, true}) {
            for (boolean live : new boolean[]{false, true}) {
                for (boolean concentrating : new boolean[]{false, true}) {
                    for (Focus focus : Focus.values()) {
                        boolean expected = enabled && live && concentrating && focus == Focus.HELD;
                        assertEquals(expected, policy(enabled, live, concentrating, focus).plays());
                    }
                }
            }
        }
    }

    @Test
    public void restKeepsTheFocusInSilence() {
        // Si se soltara, no se oiría desenchufar los auriculares ni empezar otra música en el descanso.
        FocusSoundPolicy rest = policy(true, true, false, Focus.HELD);
        assertFalse(rest.plays());
        assertFalse(rest.releasesFocus());
        assertFalse(rest.needsFocus());
    }

    @Test
    public void focusIsNotTakenDuringARest() {
        assertFalse(policy(true, true, false, Focus.NONE).needsFocus());
        assertTrue(policy(true, true, true, Focus.NONE).needsFocus());
        assertFalse(policy(false, true, true, Focus.NONE).needsFocus());
    }

    @Test
    public void interruptionWaitsForTheFocusToComeBack() {
        FocusSoundPolicy call = policy(true, true, true, Focus.INTERRUPTED);
        assertFalse(call.plays());
        assertFalse(call.needsFocus());
        assertFalse(call.releasesFocus());
        call.focus = Focus.HELD;
        assertTrue(call.plays());
    }

    @Test
    public void turningOffOrEndingTheSessionReleasesTheFocus() {
        assertTrue(policy(false, true, true, Focus.HELD).releasesFocus());
        assertTrue(policy(true, false, false, Focus.HELD).releasesFocus());
        assertTrue(policy(true, false, false, Focus.INTERRUPTED).releasesFocus());
        assertFalse(policy(false, false, false, Focus.NONE).releasesFocus());
    }
}
