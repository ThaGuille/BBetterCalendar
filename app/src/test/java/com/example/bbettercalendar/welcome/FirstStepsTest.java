package com.example.bbettercalendar.welcome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.example.bbettercalendar.welcome.FirstSteps.Item;
import com.example.bbettercalendar.welcome.FirstSteps.Kind;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FirstStepsTest {

    private static final long NOW = 1_800_000_000_000L;

    private static List<Kind> kinds(List<Item> items) {
        List<Kind> out = new ArrayList<>();
        for (Item item : items) out.add(item.kind);
        return out;
    }

    private static Item find(List<Item> items, Kind kind) {
        return items.get(kinds(items).indexOf(kind));
    }

    @Test
    public void elOrdenSigueAlObjetivo_yElUltimoALasCuentas() {
        FirstSteps.Progress p = new FirstSteps.Progress();
        assertEquals(Arrays.asList(Kind.GOAL, Kind.SESSION, Kind.PLAN, Kind.LIMIT, Kind.FRIENDS),
                kinds(FirstSteps.items(p, WelcomeGoal.STUDY, true)));
        assertEquals(Arrays.asList(Kind.GOAL, Kind.LIMIT, Kind.SESSION, Kind.PLAN, Kind.CALENDAR),
                kinds(FirstSteps.items(p, WelcomeGoal.PHONE, false)));
    }

    @Test
    public void planearLaSiguiente_cerradoHastaCompletarLaPrimera() {
        FirstSteps.Progress p = new FirstSteps.Progress();
        assertTrue(find(FirstSteps.items(p, WelcomeGoal.STUDY, true), Kind.PLAN).locked);
        p.session = true;
        assertFalse(find(FirstSteps.items(p, WelcomeGoal.STUDY, true), Kind.PLAN).locked);
    }

    @Test
    public void seVe_sieteDias_siQuedaAlgo_yNoLaHaCerrado() {
        FirstSteps.Progress p = new FirstSteps.Progress();
        p.goal = true;
        List<Item> items = FirstSteps.items(p, WelcomeGoal.STUDY, true);
        assertEquals(1, FirstSteps.done(items));
        assertTrue(FirstSteps.visible(items, NOW, false, NOW));
        assertFalse(FirstSteps.visible(items, NOW - FirstSteps.VISIBLE_MILLIS, false, NOW));
        assertFalse(FirstSteps.visible(items, NOW, true, NOW));
        assertFalse(FirstSteps.visible(items, 0L, false, NOW)); // ya usaba la app
        p.session = p.planned = p.limit = p.friends = true;
        assertFalse(FirstSteps.visible(FirstSteps.items(p, WelcomeGoal.STUDY, true), NOW, false, NOW));
    }
}
