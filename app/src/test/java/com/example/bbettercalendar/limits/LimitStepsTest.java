package com.example.bbettercalendar.limits;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class LimitStepsTest {

    @Test
    public void pasos_de_5_en_5_hasta_una_hora_en_el_tramo_de_1h() {
        assertEquals(Arrays.asList(5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55),
                LimitSteps.minuteSteps(1));
    }

    @Test
    public void pasos_de_15_en_15_despues_de_60_minutos() {
        List<Integer> s = LimitSteps.minuteSteps(2);
        assertEquals(Arrays.asList(5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 75, 90, 105), s);
    }

    @Test
    public void pasos_acaban_en_el_ultimo_multiplo_por_debajo_del_tramo_menos_5() {
        List<Integer> s = LimitSteps.minuteSteps(24);
        assertEquals(Integer.valueOf(5), s.get(0));
        assertEquals(Integer.valueOf(1425), s.get(s.size() - 1));
        List<Integer> tres = LimitSteps.minuteSteps(3);
        assertEquals(Integer.valueOf(165), tres.get(tres.size() - 1));
    }

    @Test
    public void pasos_siguiente_de_minutos_cruza_de_5_a_15() {
        assertEquals(10, LimitSteps.nextMinutes(5, 2));
        assertEquals(60, LimitSteps.nextMinutes(55, 2));
        assertEquals(75, LimitSteps.nextMinutes(60, 2));
        assertEquals(90, LimitSteps.nextMinutes(75, 2));
    }

    @Test
    public void pasos_anterior_de_minutos_cruza_de_15_a_5() {
        assertEquals(60, LimitSteps.previousMinutes(75, 2));
        assertEquals(55, LimitSteps.previousMinutes(60, 2));
        assertEquals(5, LimitSteps.previousMinutes(10, 2));
    }

    @Test
    public void pasos_de_minutos_se_quedan_en_los_extremos() {
        assertEquals(55, LimitSteps.nextMinutes(55, 1));
        assertEquals(5, LimitSteps.previousMinutes(5, 1));
        assertEquals(105, LimitSteps.nextMinutes(105, 2));
    }

    @Test
    public void pasos_desde_un_valor_fuera_de_paso_van_al_vecino() {
        assertEquals(30, LimitSteps.nextMinutes(27, 1));
        assertEquals(25, LimitSteps.previousMinutes(27, 1));
        assertEquals(90, LimitSteps.nextMinutes(80, 3));
        assertEquals(75, LimitSteps.previousMinutes(80, 3));
    }

    @Test
    public void pasos_ajustar_minutos_al_cambiar_de_periodo() {
        assertEquals(55, LimitSteps.clampMinutes(90, 1));
        assertEquals(5, LimitSteps.clampMinutes(1, 24));
        assertEquals(90, LimitSteps.clampMinutes(90, 2));
    }

    @Test
    public void pasos_periodo_siguiente_recorre_la_lista() {
        assertEquals(2, LimitSteps.nextPeriod(1, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(4, LimitSteps.nextPeriod(3, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(6, LimitSteps.nextPeriod(4, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(12, LimitSteps.nextPeriod(8, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(24, LimitSteps.nextPeriod(12, LimitSteps.NO_OTHER_PERIOD));
    }

    @Test
    public void pasos_periodo_siguiente_salta_el_del_otro_limite() {
        assertEquals(3, LimitSteps.nextPeriod(1, 2));
        assertEquals(24, LimitSteps.nextPeriod(8, 12));
    }

    @Test
    public void pasos_periodo_anterior_recorre_la_lista_y_salta_el_del_otro_limite() {
        assertEquals(12, LimitSteps.previousPeriod(24, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(3, LimitSteps.previousPeriod(4, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(1, LimitSteps.previousPeriod(3, 2));
        assertEquals(8, LimitSteps.previousPeriod(24, 12));
    }

    @Test
    public void pasos_periodo_se_queda_en_los_extremos() {
        assertEquals(24, LimitSteps.nextPeriod(24, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(1, LimitSteps.previousPeriod(1, LimitSteps.NO_OTHER_PERIOD));
        assertEquals(12, LimitSteps.nextPeriod(12, 24));
        assertEquals(2, LimitSteps.previousPeriod(2, 1));
    }
}
