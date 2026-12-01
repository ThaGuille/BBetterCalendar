package com.example.bbettercalendar.limits;

import static com.example.bbettercalendar.limits.LimitTestSupport.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitEvaluator.Source;
import com.example.bbettercalendar.limits.LimitState.Status;
import com.example.bbettercalendar.limits.LimitTestSupport.FakeClock;
import com.example.bbettercalendar.limits.LimitTestSupport.FakeUsage;

import org.junit.Test;

/** Miercoles 2 dic 2026 a las 16:42 salvo que el test diga otra cosa. */
public class LimitEvaluatorTest {

    private static final String APP = "com.example.app";

    private final long now = at(2026, 12, 2, 16, 42);
    private final FakeClock clock = new FakeClock(now);
    private final LimitEvaluator evaluator = new LimitEvaluator(clock);

    private static LimitSpec lim(int minutes, int hours) {
        return new LimitSpec(minutes, hours);
    }

    private LimitState single(RuleSpec rule, FakeUsage usage) {
        return evaluator.evaluate(rule, usage).limits().get(0);
    }

    // ---------- conMargen / ultimos5 / agotado ----------

    @Test
    public void conMargen_sin_uso_en_el_tramo() {
        LimitState s = single(RuleSpec.of(APP, lim(20, 1)), new FakeUsage());
        assertEquals(Status.CON_MARGEN, s.status());
        assertEquals(0, s.usedMinutes());
        assertEquals(20 * 60_000L, s.remainingMillis());
    }

    @Test
    public void conMargen_con_mas_de_5_minutos_por_gastar() {
        FakeUsage u = new FakeUsage().endingAt(now, 14);
        LimitState s = single(RuleSpec.of(APP, lim(20, 1)), u);
        assertEquals(Status.CON_MARGEN, s.status());
        assertEquals(14, s.usedMinutes());
    }

    @Test
    public void conMargen_el_uso_de_tramos_anteriores_no_cuenta() {
        // 30 min gastados entre las 15:30 y las 16:00: otro tramo de 1 h
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 15, 30), at(2026, 12, 2, 16, 0));
        LimitState s = single(RuleSpec.of(APP, lim(20, 1)), u);
        assertEquals(Status.CON_MARGEN, s.status());
        assertEquals(0, s.usedMinutes());
    }

    @Test
    public void ultimos5_justo_cuando_faltan_5_minutos() {
        FakeUsage u = new FakeUsage().endingAt(now, 15);
        LimitState s = single(RuleSpec.of(APP, lim(20, 1)), u);
        assertEquals(Status.ULTIMOS, s.status());
        assertEquals(5 * 60_000L, s.remainingMillis());
    }

    @Test
    public void ultimos5_faltando_5_minutos_y_un_segundo_aun_es_con_margen() {
        FakeUsage u = new FakeUsage().endingAt(now, 15).add(now - 20 * 60_000L, now - 20 * 60_000L);
        // 14 min 59 s de uso
        FakeUsage casi = new FakeUsage().add(now - (15 * 60_000L - 1_000L), now);
        assertEquals(Status.CON_MARGEN, single(RuleSpec.of(APP, lim(20, 1)), casi).status());
        assertEquals(Status.ULTIMOS, single(RuleSpec.of(APP, lim(20, 1)), u).status());
    }

    @Test
    public void ultimos5_con_un_segundo_menos_de_margen_sigue_en_ultimos() {
        FakeUsage u = new FakeUsage().add(now - (20 * 60_000L - 1_000L), now);
        LimitState s = single(RuleSpec.of(APP, lim(30, 1)).withSchedule(127, 0, 1440), u);
        // 19 min 59 s usados de 30: CON_MARGEN; con limite 20 faltan 1 s: ULTIMOS
        assertEquals(Status.CON_MARGEN, s.status());
        assertEquals(Status.ULTIMOS, single(RuleSpec.of(APP, lim(20, 1)), u).status());
    }

    @Test
    public void agotado_cuando_el_uso_iguala_el_limite() {
        FakeUsage u = new FakeUsage().endingAt(now, 20);
        LimitState s = single(RuleSpec.of(APP, lim(20, 1)), u);
        assertEquals(Status.AGOTADO, s.status());
        assertEquals(0L, s.remainingMillis());
    }

    @Test
    public void agotado_vuelve_al_final_del_tramo() {
        FakeUsage u = new FakeUsage().endingAt(now, 25);
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(20, 1)), u);
        assertTrue(r.isPaused());
        assertEquals(at(2026, 12, 2, 17, 0), r.releaseAtMillis());
    }

    @Test
    public void agotado_se_libera_al_empezar_el_tramo_siguiente() {
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 16, 20), at(2026, 12, 2, 16, 50));
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1));
        clock.now = at(2026, 12, 2, 16, 59, 59);
        assertTrue(evaluator.evaluate(rule, u).isPaused());
        clock.now = at(2026, 12, 2, 17, 0, 0);
        assertFalse(evaluator.evaluate(rule, u).isPaused());
    }

    @Test
    public void agotado_limite_del_dia_vuelve_a_medianoche() {
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 9, 0), at(2026, 12, 2, 10, 5));
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(60, 24)), u);
        assertTrue(r.isPaused());
        assertEquals(at(2026, 12, 3, 0, 0), r.releaseAtMillis());
    }

    @Test
    public void agotado_sin_limites_agotados_no_hay_pausa_ni_hora_de_vuelta() {
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(20, 1)), new FakeUsage());
        assertFalse(r.isPaused());
        assertEquals(0L, r.releaseAtMillis());
        assertNull(r.pausingLimit());
    }

    // ---------- inactivo y P-05 ----------

    @Test
    public void inactivo_fuera_de_los_dias_de_la_regla() {
        // 2 dic es miercoles (bit 2); solo lunes y martes
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withSchedule(0b0000011, 0, 1440);
        FakeUsage u = new FakeUsage().endingAt(now, 40);
        LimitState s = single(rule, u);
        assertEquals(Status.INACTIVO, s.status());
        assertFalse(evaluator.evaluate(rule, u).isPaused());
    }

    @Test
    public void inactivo_el_dia_incluido_si_cuenta() {
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withSchedule(0b0000100, 0, 1440);
        FakeUsage u = new FakeUsage().endingAt(now, 40);
        assertEquals(Status.AGOTADO, single(rule, u).status());
    }

    @Test
    public void inactivo_fuera_del_horario() {
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withSchedule(127, 9 * 60, 12 * 60);
        FakeUsage u = new FakeUsage().endingAt(now, 40);
        assertEquals(Status.INACTIVO, single(rule, u).status());
    }

    @Test
    public void inactivo_el_horario_incluye_el_inicio_y_excluye_el_fin() {
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withSchedule(127, 16 * 60 + 42, 17 * 60);
        assertTrue(evaluator.isActiveNow(rule));
        clock.now = at(2026, 12, 2, 16, 41, 59);
        assertFalse(evaluator.isActiveNow(rule));
        clock.now = at(2026, 12, 2, 17, 0, 0);
        assertFalse(evaluator.isActiveNow(rule));
    }

    @Test
    public void inactivo_una_regla_apagada_nunca_pausa() {
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withEnabled(false);
        FakeUsage u = new FakeUsage().endingAt(now, 40);
        RuleState r = evaluator.evaluate(rule, u);
        assertEquals(Status.INACTIVO, r.limits().get(0).status());
        assertFalse(r.isPaused());
    }

    @Test
    public void inactivo_el_uso_de_fuera_del_horario_no_cuenta_al_entrar() {
        // Tramo de 8 h 08:00-16:00 a las 15:30; horario 09:00-17:00. Uso: 08:00-09:00 (fuera) y 15:00-15:20.
        clock.now = at(2026, 12, 2, 15, 30);
        FakeUsage u = new FakeUsage()
                .add(at(2026, 12, 2, 8, 0), at(2026, 12, 2, 9, 0))
                .add(at(2026, 12, 2, 15, 0), at(2026, 12, 2, 15, 20));
        RuleSpec rule = RuleSpec.of(APP, lim(70, 8)).withSchedule(127, 9 * 60, 17 * 60);
        LimitState s = single(rule, u);
        assertEquals(20, s.usedMinutes());
        assertEquals(Status.CON_MARGEN, s.status());
    }

    @Test
    public void inactivo_con_horario_que_empieza_a_mitad_de_tramo_solo_cuenta_desde_el_inicio() {
        // Tramo 16:00-17:00, horario desde 16:30; uso 16:00-16:30 no cuenta
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 16, 0), at(2026, 12, 2, 16, 30));
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withSchedule(127, 16 * 60 + 30, 1440);
        LimitState s = single(rule, u);
        assertEquals(0, s.usedMinutes());
        assertEquals(Status.CON_MARGEN, s.status());
    }

    @Test
    public void inactivo_el_uso_del_tramo_se_corta_a_ahora() {
        // el uso falso se extiende al futuro; solo cuenta hasta las 16:42
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 16, 40), at(2026, 12, 2, 18, 0));
        LimitState s = single(RuleSpec.of(APP, lim(20, 1)), u);
        assertEquals(2, s.usedMinutes());
    }

    // ---------- dosLimites ----------

    @Test
    public void dosLimites_el_corto_agotado_vuelve_a_la_hora_siguiente() {
        FakeUsage u = new FakeUsage().endingAt(now, 21);
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(20, 1), lim(120, 24)), u);
        assertEquals(Status.AGOTADO, r.limits().get(0).status());
        assertEquals(Status.CON_MARGEN, r.limits().get(1).status());
        assertEquals(at(2026, 12, 2, 17, 0), r.releaseAtMillis());
    }

    @Test
    public void dosLimites_ambos_agotados_vuelve_manana() {
        // 20 cada hora agotado + 60 al dia agotado -> manana
        FakeUsage u = new FakeUsage()
                .add(at(2026, 12, 2, 9, 0), at(2026, 12, 2, 9, 45))
                .add(at(2026, 12, 2, 16, 20), at(2026, 12, 2, 16, 40));
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(20, 1), lim(60, 24)), u);
        assertEquals(Status.AGOTADO, r.limits().get(0).status());
        assertEquals(Status.AGOTADO, r.limits().get(1).status());
        assertEquals(at(2026, 12, 3, 0, 0), r.releaseAtMillis());
        assertEquals(24, r.pausingLimit().limit().periodHours());
    }

    @Test
    public void dosLimites_solo_el_largo_agotado_vuelve_a_medianoche() {
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 8, 0), at(2026, 12, 2, 9, 5));
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(20, 1), lim(60, 24)), u);
        assertEquals(Status.CON_MARGEN, r.limits().get(0).status());
        assertEquals(Status.AGOTADO, r.limits().get(1).status());
        assertEquals(at(2026, 12, 3, 0, 0), r.releaseAtMillis());
    }

    @Test
    public void dosLimites_el_orden_de_declaracion_no_cambia_la_hora_de_vuelta() {
        FakeUsage u = new FakeUsage()
                .add(at(2026, 12, 2, 9, 0), at(2026, 12, 2, 9, 45))
                .add(at(2026, 12, 2, 16, 20), at(2026, 12, 2, 16, 40));
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(60, 24), lim(20, 1)), u);
        assertEquals(at(2026, 12, 3, 0, 0), r.releaseAtMillis());
    }

    @Test
    public void dosLimites_dos_cortos_vuelve_el_final_del_tramo_mas_tardio() {
        // 2 h: 14:00-16:00 -> tramo 16:00-18:00 ; 1 h: 16:00-17:00
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 16, 0), at(2026, 12, 2, 16, 40));
        RuleState r = evaluator.evaluate(RuleSpec.of(APP, lim(20, 1), lim(40, 2)), u);
        assertEquals(Status.AGOTADO, r.limits().get(0).status());
        assertEquals(Status.AGOTADO, r.limits().get(1).status());
        assertEquals(at(2026, 12, 2, 18, 0), r.releaseAtMillis());
    }

    // ---------- movilYApp ----------

    private LimitEvaluator.Decision decide(RuleSpec app, FakeUsage au, RuleSpec phone, FakeUsage pu) {
        return evaluator.decide(app, au, phone, pu);
    }

    @Test
    public void movilYApp_ninguna_pide_pausa() {
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage(),
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)), new FakeUsage());
        assertFalse(d.isPaused());
        assertEquals(Source.NONE, d.source());
        assertNull(d.cause());
        assertEquals(0L, d.releaseAtMillis());
    }

    @Test
    public void movilYApp_solo_la_app_pide_pausa() {
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage().endingAt(now, 25),
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)), new FakeUsage().endingAt(now, 25));
        assertEquals(Source.APP, d.source());
        assertEquals(at(2026, 12, 2, 17, 0), d.releaseAtMillis());
    }

    @Test
    public void movilYApp_solo_el_movil_pide_pausa() {
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage().endingAt(now, 5),
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)), new FakeUsage().endingAt(now, 31));
        assertEquals(Source.PHONE, d.source());
        assertEquals(RuleSpec.PHONE, d.cause().rule().target());
    }

    @Test
    public void movilYApp_las_dos_en_pausa_nombra_la_que_vuelve_mas_tarde_el_movil() {
        // app: 20 min/h -> 17:00 ; movil: 100 min / 24 h -> manana
        FakeUsage phoneUse = new FakeUsage().add(at(2026, 12, 2, 9, 0), at(2026, 12, 2, 10, 45));
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage().endingAt(now, 25),
                RuleSpec.of(RuleSpec.PHONE, lim(100, 24)), phoneUse);
        assertEquals(Source.PHONE, d.source());
        assertEquals(at(2026, 12, 3, 0, 0), d.releaseAtMillis());
    }

    @Test
    public void movilYApp_las_dos_en_pausa_nombra_la_que_vuelve_mas_tarde_la_app() {
        FakeUsage appUse = new FakeUsage().add(at(2026, 12, 2, 9, 0), at(2026, 12, 2, 10, 5));
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(60, 24)), appUse,
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)), new FakeUsage().endingAt(now, 31));
        assertEquals(Source.APP, d.source());
        assertEquals(at(2026, 12, 3, 0, 0), d.releaseAtMillis());
    }

    @Test
    public void movilYApp_empate_de_hora_de_vuelta_nombra_la_app() {
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage().endingAt(now, 25),
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)), new FakeUsage().endingAt(now, 31));
        assertEquals(Source.APP, d.source());
    }

    @Test
    public void movilYApp_la_regla_del_movil_apagada_no_pausa_aunque_haya_uso() {
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage(),
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)).withEnabled(false),
                new FakeUsage().endingAt(now, 59));
        assertFalse(d.isPaused());
    }

    @Test
    public void movilYApp_sin_regla_de_app_decide_solo_el_movil_y_sin_ninguna_no_pausa() {
        LimitEvaluator.Decision soloMovil = decide(
                null, null,
                RuleSpec.of(RuleSpec.PHONE, lim(30, 1)), new FakeUsage().endingAt(now, 31));
        assertEquals(Source.PHONE, soloMovil.source());
        assertFalse(decide(null, null, null, null).isPaused());
    }

    @Test
    public void movilYApp_la_decision_expone_el_limite_que_causa_la_pausa() {
        LimitEvaluator.Decision d = decide(
                RuleSpec.of(APP, lim(20, 1)), new FakeUsage().endingAt(now, 25),
                null, null);
        assertEquals(20, d.limit().limit().minutes());
        assertEquals(1, d.limit().limit().periodHours());
    }

    // ---------- hora de vuelta recortada al horario (P-05) ----------

    @Test
    public void vueltaRecortadaAlFinDelHorario() {
        RuleSpec rule = RuleSpec.of(APP, lim(60, 24)).withSchedule(RuleSpec.ALL_DAYS, 9 * 60, 17 * 60);
        FakeUsage u = new FakeUsage().add(at(2026, 12, 2, 15, 0), at(2026, 12, 2, 16, 0));
        LimitEvaluator ev = new LimitEvaluator(new FakeClock(at(2026, 12, 2, 16, 0)));
        LimitState s = ev.evaluate(rule, u).limits().get(0);
        assertTrue(s.isExhausted());
        assertEquals(at(2026, 12, 2, 17, 0), s.releaseAtMillis());
    }

    @Test
    public void vueltaConHorarioCompletoNoCambia() {
        FakeUsage u = new FakeUsage().endingAt(now, 60);
        LimitState s = single(RuleSpec.of(APP, lim(60, 24)), u);
        assertTrue(s.isExhausted());
        assertEquals(at(2026, 12, 3, 0, 0), s.releaseAtMillis());
    }

    @Test
    public void vueltaCortaNoSeAlarga() {
        RuleSpec rule = RuleSpec.of(APP, lim(20, 1)).withSchedule(RuleSpec.ALL_DAYS, 9 * 60, 20 * 60);
        FakeUsage u = new FakeUsage().endingAt(now, 20);
        LimitState s = single(rule, u);
        assertTrue(s.isExhausted());
        assertEquals(at(2026, 12, 2, 17, 0), s.releaseAtMillis());
    }
}
