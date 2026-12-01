package com.example.bbettercalendar.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.RuleValidator.Error;
import com.example.bbettercalendar.limits.RuleValidator.Result;
import com.example.bbettercalendar.limits.RuleValidator.Warning;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public class RuleValidatorTest {

    private static Result v(LimitSpec... limits) {
        return RuleValidator.validate(Arrays.asList(limits));
    }

    private static LimitSpec lim(int m, int h) {
        return new LimitSpec(m, h);
    }

    @Test
    public void validacion_un_limite_correcto_es_valido_sin_avisos() {
        Result r = v(lim(20, 1));
        assertTrue(r.isValid());
        assertTrue(r.warnings().isEmpty());
    }

    @Test
    public void validacion_dos_limites_correctos_son_validos() {
        Result r = v(lim(20, 1), lim(120, 24));
        assertTrue(r.isValid());
        assertTrue(r.warnings().isEmpty());
    }

    @Test
    public void validacion_sin_limites_es_error() {
        assertTrue(v().errors().contains(Error.NO_LIMITS));
        assertTrue(RuleValidator.validate(Collections.<LimitSpec>emptyList()).errors().contains(Error.NO_LIMITS));
        assertTrue(RuleValidator.validate(null).errors().contains(Error.NO_LIMITS));
    }

    @Test
    public void validacion_tres_limites_es_error() {
        Result r = RuleValidator.validate(new ArrayList<>(Arrays.asList(lim(20, 1), lim(40, 2), lim(60, 3))));
        assertTrue(r.errors().contains(Error.TOO_MANY_LIMITS));
        assertFalse(r.isValid());
    }

    @Test
    public void validacion_periodos_repetidos_son_error() {
        assertTrue(v(lim(20, 2), lim(30, 2)).errors().contains(Error.DUPLICATE_PERIOD));
    }

    @Test
    public void validacion_periodo_fuera_de_la_lista_es_error() {
        assertTrue(v(lim(20, 5)).errors().contains(Error.INVALID_PERIOD));
        assertTrue(v(lim(20, 0)).errors().contains(Error.INVALID_PERIOD));
        assertTrue(v(lim(20, 36)).errors().contains(Error.INVALID_PERIOD));
    }

    @Test
    public void validacion_minimo_5_minutos() {
        assertTrue(v(lim(4, 1)).errors().contains(Error.MINUTES_TOO_LOW));
        assertTrue(v(lim(0, 24)).errors().contains(Error.MINUTES_TOO_LOW));
        assertTrue(v(lim(5, 1)).isValid());
    }

    @Test
    public void validacion_maximo_el_tramo_menos_5() {
        assertTrue(v(lim(55, 1)).isValid());
        assertTrue(v(lim(56, 1)).errors().contains(Error.MINUTES_TOO_HIGH));
        assertTrue(v(lim(1435, 24)).isValid());
        assertTrue(v(lim(1436, 24)).errors().contains(Error.MINUTES_TOO_HIGH));
        assertTrue(v(lim(235, 4)).isValid());
        assertTrue(v(lim(240, 4)).errors().contains(Error.MINUTES_TOO_HIGH));
    }

    @Test
    public void validacion_maxMinutes_es_el_tramo_menos_5() {
        for (int p : Tramo.PERIODS) {
            assertEquals(p * 60 - 5, RuleValidator.maxMinutes(p));
        }
    }

    @Test
    public void validacion_aviso_si_el_largo_no_permite_mas_que_el_corto() {
        Result igual = v(lim(30, 1), lim(30, 24));
        assertTrue(igual.isValid());
        assertTrue(igual.warnings().contains(Warning.LONG_LIMIT_NOT_MORE_THAN_SHORT));
        Result menos = v(lim(30, 2), lim(40, 1));
        assertTrue(menos.isValid());
        assertTrue(menos.warnings().contains(Warning.LONG_LIMIT_NOT_MORE_THAN_SHORT));
    }

    @Test
    public void validacion_sin_aviso_si_el_largo_permite_mas() {
        assertTrue(v(lim(20, 1), lim(21, 24)).warnings().isEmpty());
        assertTrue(v(lim(60, 24), lim(20, 1)).warnings().isEmpty());
    }
}
