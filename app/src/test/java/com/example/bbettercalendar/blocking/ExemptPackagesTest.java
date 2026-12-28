package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

// Conjunto exento compartido: movil (P-02) y modo enfoque (igual que antes).
public class ExemptPackagesTest {

    private static final String OWN = "io.github.thaguille.bbettercalendar";

    @Test
    public void exentosIncluyenMarcador() {
        Set<String> phone = ExemptPackages.phoneExempt(OWN,
                Arrays.asList("launcher", "assist"),
                Collections.singletonList("teclado"),
                Arrays.asList("com.google.android.dialer", "com.android.incallui"),
                Collections.singletonList("ajustes"),
                Collections.singletonList("maps"));
        assertTrue(phone.contains(OWN));
        assertTrue(phone.contains("launcher"));
        assertTrue(phone.contains("assist"));
        assertTrue(phone.contains("teclado"));
        assertTrue(phone.contains(ExemptPackages.SYSTEM_UI));
        assertTrue(phone.contains("com.google.android.dialer"));
        assertTrue(phone.contains("com.android.incallui"));
        assertTrue(phone.contains("ajustes"));
        assertTrue(phone.contains("maps"));
        assertFalse(phone.contains("juego"));
        assertEquals(9, phone.size());
    }

    @Test
    public void exentosToleranNulosYVacios() {
        Set<String> phone = ExemptPackages.phoneExempt(null, null, null,
                Arrays.asList("", null, " d "), null, null);
        assertEquals(new HashSet<>(Arrays.asList(ExemptPackages.SYSTEM_UI, "d")), phone);
    }

    @Test
    public void lasLlamadasQuedanExentasDelModoEnfoque() {
        Set<String> focus = ExemptPackages.focusExempt(Collections.singletonList("launcher"),
                Arrays.asList("dialer", null, "incallui"), Collections.singletonList("maps"));
        assertEquals(new HashSet<>(Arrays.asList("launcher", "dialer", "incallui", "maps")), focus);
    }

    @Test
    public void exentosDelModoEnfoqueSiguenIgual() {
        Set<String> focus = ExemptPackages.focusExempt(Arrays.asList("launcher", "assist"),
                Collections.singletonList("maps"));
        assertEquals(new HashSet<>(Arrays.asList("launcher", "assist", "maps")), focus);
        assertEquals(FocusAllowlist.focusExemptPackages(Arrays.asList("launcher"),
                Arrays.asList("maps")), ExemptPackages.focusExempt(Arrays.asList("launcher"),
                Arrays.asList("maps")));
    }
}
