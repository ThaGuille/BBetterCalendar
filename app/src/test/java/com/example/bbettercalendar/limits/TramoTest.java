package com.example.bbettercalendar.limits;

import static com.example.bbettercalendar.limits.LimitTestSupport.MADRID;
import static com.example.bbettercalendar.limits.LimitTestSupport.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class TramoTest {

    private static Tramo tramo(int p, long instant) {
        return Tramo.containing(instant, MADRID, p);
    }

    @Test
    public void borde_1h_16_59_59_cae_en_16_a_17() {
        Tramo t = tramo(1, at(2026, 12, 2, 16, 59, 59));
        assertEquals(at(2026, 12, 2, 16, 0), t.startMillis());
        assertEquals(at(2026, 12, 2, 17, 0), t.endMillis());
    }

    @Test
    public void borde_1h_17_00_00_cae_en_17_a_18() {
        Tramo t = tramo(1, at(2026, 12, 2, 17, 0, 0));
        assertEquals(at(2026, 12, 2, 17, 0), t.startMillis());
        assertEquals(at(2026, 12, 2, 18, 0), t.endMillis());
    }

    @Test
    public void borde_medianoche_empieza_el_primer_tramo_de_cada_periodo() {
        for (int p : Tramo.PERIODS) {
            Tramo t = tramo(p, at(2026, 12, 2, 0, 0, 0));
            assertEquals("inicio p=" + p, at(2026, 12, 2, 0, 0), t.startMillis());
            assertEquals("fin p=" + p, at(2026, 12, 2, p % 24, 0)
                    + (p == 24 ? 24 * 3_600_000L : 0), t.endMillis());
        }
    }

    @Test
    public void borde_2h_y_3h_alinean_en_multiplos_desde_medianoche() {
        Tramo dos = tramo(2, at(2026, 12, 2, 15, 30));
        assertEquals(at(2026, 12, 2, 14, 0), dos.startMillis());
        assertEquals(at(2026, 12, 2, 16, 0), dos.endMillis());
        Tramo tres = tramo(3, at(2026, 12, 2, 17, 0));
        assertEquals(at(2026, 12, 2, 15, 0), tres.startMillis());
        assertEquals(at(2026, 12, 2, 18, 0), tres.endMillis());
    }

    @Test
    public void borde_el_instante_final_pertenece_al_tramo_siguiente() {
        Tramo t = tramo(4, at(2026, 12, 2, 8, 0, 0));
        assertEquals(at(2026, 12, 2, 8, 0), t.startMillis());
        assertFalse(t.contains(at(2026, 12, 2, 7, 59, 59)));
        assertTrue(t.contains(at(2026, 12, 2, 11, 59, 59)));
        assertFalse(t.contains(at(2026, 12, 2, 12, 0, 0)));
    }

    @Test
    public void ultimoTramo_8h_va_de_16_a_medianoche() {
        Tramo t = tramo(8, at(2026, 12, 2, 20, 15));
        assertEquals(at(2026, 12, 2, 16, 0), t.startMillis());
        assertEquals(at(2026, 12, 3, 0, 0), t.endMillis());
        assertTrue(t.isLastOfDay(MADRID));
    }

    @Test
    public void ultimoTramo_cada_periodo_acaba_a_medianoche_a_las_23_59_59() {
        for (int p : Tramo.PERIODS) {
            Tramo t = tramo(p, at(2026, 12, 2, 23, 59, 59));
            assertEquals("fin p=" + p, at(2026, 12, 3, 0, 0), t.endMillis());
            assertTrue("ultimo p=" + p, t.isLastOfDay(MADRID));
        }
    }

    @Test
    public void ultimoTramo_el_de_24h_es_el_dia_entero() {
        Tramo t = tramo(24, at(2026, 12, 2, 16, 42));
        assertEquals(at(2026, 12, 2, 0, 0), t.startMillis());
        assertEquals(at(2026, 12, 3, 0, 0), t.endMillis());
    }

    @Test
    public void ultimoTramo_uno_intermedio_no_es_el_ultimo_del_dia() {
        assertFalse(tramo(8, at(2026, 12, 2, 10, 0)).isLastOfDay(MADRID));
    }

    @Test
    public void borde_periodo_no_valido_se_rechaza() {
        try {
            tramo(5, at(2026, 12, 2, 10, 0));
            org.junit.Assert.fail("debia lanzar");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    public void borde_con_reloj_usa_instante_y_zona_del_reloj() {
        LimitTestSupport.FakeClock clock = new LimitTestSupport.FakeClock(
                at(2026, 12, 2, 16, 42));
        Tramo t = Tramo.containing(clock, 1);
        assertEquals(at(2026, 12, 2, 16, 0), t.startMillis());
        assertEquals(60 * 60_000L, t.durationMillis());
    }

    private void assertDayWalk(LocalDate day, int p, int expectedCount) {
        long dayStart = day.atStartOfDay(MADRID).toInstant().toEpochMilli();
        long dayEnd = day.plusDays(1).atStartOfDay(MADRID).toInstant().toEpochMilli();
        long t = dayStart;
        int count = 0;
        while (t < dayEnd) {
            Tramo tr = Tramo.containing(t, MADRID, p);
            assertTrue("negativo/vacio p=" + p, tr.endMillis() > tr.startMillis());
            assertTrue("no contiene t p=" + p, tr.contains(t));
            assertEquals("hueco o solape p=" + p, t, tr.startMillis());
            t = tr.endMillis();
            count++;
            assertTrue("se pasa de la medianoche p=" + p, t <= dayEnd);
        }
        assertEquals("acaba a medianoche p=" + p, dayEnd, t);
        assertEquals("numero de tramos p=" + p, expectedCount, count);
    }

    @Test
    public void cambioDeHora_primavera_29_mar_2026_tramos_contiguos_y_sin_duplicados() {
        LocalDate d = LocalDate.of(2026, 3, 29);
        assertDayWalk(d, 1, 23);
        assertDayWalk(d, 2, 12);
        assertDayWalk(d, 3, 8);
        assertDayWalk(d, 4, 6);
        assertDayWalk(d, 6, 4);
        assertDayWalk(d, 8, 3);
        assertDayWalk(d, 12, 2);
        assertDayWalk(d, 24, 1);
    }

    @Test
    public void cambioDeHora_otono_25_oct_2026_tramos_contiguos_y_sin_duplicados() {
        LocalDate d = LocalDate.of(2026, 10, 25);
        for (int p : Tramo.PERIODS) {
            assertDayWalk(d, p, 24 / p);
        }
    }

    @Test
    public void cambioDeHora_primavera_las_03_00_empiezan_el_tramo_de_03_a_04() {
        Tramo antes = tramo(1, at(2026, 3, 29, 1, 59, 59));
        Tramo despues = tramo(1, at(2026, 3, 29, 3, 0, 0));
        assertEquals(at(2026, 3, 29, 3, 0), antes.endMillis());
        assertEquals(at(2026, 3, 29, 3, 0), despues.startMillis());
        assertEquals(at(2026, 3, 29, 4, 0), despues.endMillis());
    }

    @Test
    public void cambioDeHora_primavera_el_ultimo_tramo_de_8h_sigue_siendo_16_a_24() {
        Tramo t = tramo(8, at(2026, 3, 29, 22, 0));
        assertEquals(at(2026, 3, 29, 16, 0), t.startMillis());
        assertEquals(at(2026, 3, 30, 0, 0), t.endMillis());
    }

    @Test
    public void cambioDeHora_otono_la_hora_repetida_es_un_solo_tramo_de_hora_de_pared() {
        long primera = java.time.LocalDateTime.of(2026, 10, 25, 2, 30)
                .atZone(MADRID).withEarlierOffsetAtOverlap().toInstant().toEpochMilli();
        long segunda = java.time.LocalDateTime.of(2026, 10, 25, 2, 30)
                .atZone(MADRID).withLaterOffsetAtOverlap().toInstant().toEpochMilli();
        Tramo a = tramo(1, primera);
        Tramo b = tramo(1, segunda);
        assertEquals(a, b);
        assertTrue(a.contains(primera));
        assertTrue(a.contains(segunda));
        assertEquals(2 * 3_600_000L, a.durationMillis());
    }

    @Test
    public void cambioDeHora_el_tramo_de_24h_dura_23_y_25_horas() {
        assertEquals(23 * 3_600_000L, tramo(24, at(2026, 3, 29, 12, 0)).durationMillis());
        assertEquals(25 * 3_600_000L, tramo(24, at(2026, 10, 25, 12, 0)).durationMillis());
    }
}
