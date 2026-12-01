package com.example.bbettercalendar.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.time.ZoneId;

public class LimitClocksTest {

    @After
    public void restore() {
        LimitClocks.reset();
    }

    @Test
    public void pasos_reloj_por_defecto_es_el_del_sistema() {
        long antes = System.currentTimeMillis();
        long leido = LimitClocks.current().nowMillis();
        long despues = System.currentTimeMillis();
        assertTrue(leido >= antes && leido <= despues);
        assertEquals(ZoneId.systemDefault(), LimitClocks.current().zone());
        assertFalse(LimitClocks.isOverridden());
    }

    @Test
    public void pasos_override_y_reset_devuelven_el_falso_y_luego_el_real() {
        LimitTestSupport.FakeClock fake = new LimitTestSupport.FakeClock(
                LimitTestSupport.at(2026, 12, 2, 16, 42));
        LimitClocks.override(fake);
        assertSame(fake, LimitClocks.current());
        assertEquals(fake.now, LimitClocks.current().nowMillis());
        assertTrue(LimitClocks.isOverridden());

        LimitClocks.reset();
        assertSame(LimitClocks.system(), LimitClocks.current());
        assertNotSame(fake, LimitClocks.current());
        assertFalse(LimitClocks.isOverridden());
        assertTrue(Math.abs(LimitClocks.current().nowMillis() - System.currentTimeMillis()) < 5_000);
    }

    @Test
    public void pasos_override_nulo_equivale_a_reset() {
        LimitClocks.override(new LimitTestSupport.FakeClock(1L));
        LimitClocks.override(null);
        assertSame(LimitClocks.system(), LimitClocks.current());
    }

    @Test
    public void pasos_el_override_es_visible_desde_otro_hilo() throws Exception {
        final LimitTestSupport.FakeClock fake = new LimitTestSupport.FakeClock(42L);
        LimitClocks.override(fake);
        final LimitClock[] visto = new LimitClock[1];
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                visto[0] = LimitClocks.current();
            }
        });
        t.start();
        t.join();
        assertSame(fake, visto[0]);
    }
}
