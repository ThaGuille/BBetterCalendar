package com.example.bbettercalendar.welcome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class DistractingAppsTest {

    private static final String INSTAGRAM = "com.instagram.android";
    private static final long HOUR = 3_600_000L;

    private final Map<String, Boolean> installed = new LinkedHashMap<>();

    public DistractingAppsTest() {
        installed.put("com.notes", false);
        installed.put("com.game", true);
        installed.put(INSTAGRAM, false);
        installed.put("com.reader", false);
    }

    @Test
    public void sinAccesoAlUso_lasConocidasYLuegoLasDeOcio() {
        assertEquals(Arrays.asList(INSTAGRAM, "com.game"),
                DistractingApps.rank(installed, Collections.emptyMap(), 4));
    }

    @Test
    public void conAccesoAlUso_primeroLasQueMasUsa() {
        Map<String, Long> usage = new HashMap<>();
        usage.put("com.reader", 5 * HOUR);
        usage.put("com.game", 9 * HOUR);
        usage.put("com.notes", 1_000L); // casi nada: no distrae
        usage.put("com.uninstalled", 20 * HOUR);
        assertEquals(Arrays.asList("com.game", "com.reader", INSTAGRAM),
                DistractingApps.rank(installed, usage, 4));
        assertEquals(Collections.singletonList("com.game"), DistractingApps.rank(installed, usage, 1));
    }
}
