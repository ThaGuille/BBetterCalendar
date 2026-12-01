package com.example.bbettercalendar.debug.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.usage.UsageSource;
import com.example.bbettercalendar.usage.UsageSources;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

/** Las ranuras de sustitucion del reloj y de la fuente de uso: por defecto reales y publicadas entre hilos. */
public class OverrideSlotsTest {

    private final UsageSource real = new UsageSource() {
        @Override
        public long foregroundMillis(String scope, long fromMillis, long toMillis) {
            return 1L;
        }
    };

    private static final LimitClock FAKE = new LimitClock() {
        @Override public long nowMillis() { return 42L; }
        @Override public ZoneId zone() { return ZoneId.of("UTC"); }
    };

    private final UsageSource fakeUsage = new UsageSource() {
        @Override
        public long foregroundMillis(String scope, long fromMillis, long toMillis) {
            return 99L;
        }
    };

    @Before
    @After
    public void clean() {
        LimitClocks.reset();
        UsageSources.reset();
    }

    @Test
    public void relojPorDefecto() {
        assertFalse(LimitClocks.isOverridden());
        assertSame(LimitClocks.system(), LimitClocks.current());
        long before = System.currentTimeMillis();
        long now = LimitClocks.current().nowMillis();
        long after = System.currentTimeMillis();
        assertTrue(now >= before && now <= after);
        assertEquals(ZoneId.systemDefault(), LimitClocks.current().zone());
        assertFalse(UsageSources.isOverridden());
        assertSame(real, UsageSources.current(real));
    }

    @Test
    public void ponerYQuitarOverrideDevuelveReales() {
        LimitClocks.override(FAKE);
        UsageSources.override(fakeUsage);
        assertSame(FAKE, LimitClocks.current());
        assertEquals(42L, LimitClocks.current().nowMillis());
        assertSame(fakeUsage, UsageSources.current(real));
        assertEquals(99L, UsageSources.current(real).foregroundMillis("x", 0, 1));

        LimitClocks.reset();
        UsageSources.reset();
        assertSame(LimitClocks.system(), LimitClocks.current());
        assertNotSame(FAKE, LimitClocks.current());
        assertSame(real, UsageSources.current(real));
        assertEquals(1L, UsageSources.current(real).foregroundMillis("x", 0, 1));

        // override(null) equivale a quitar
        LimitClocks.override(FAKE);
        LimitClocks.override(null);
        assertSame(LimitClocks.system(), LimitClocks.current());
        UsageSources.override(fakeUsage);
        UsageSources.override(null);
        assertSame(real, UsageSources.current(real));
    }

    @Test
    public void unHiloLectorVeElCambioDeOtroHilo() throws Exception {
        final AtomicLong seen = new AtomicLong();
        LimitClocks.override(FAKE);
        Thread reader = new Thread(() -> seen.set(LimitClocks.current().nowMillis()));
        reader.start();
        reader.join();
        assertEquals(42L, seen.get());
        LimitClocks.reset();
        Thread reader2 = new Thread(() -> seen.set(LimitClocks.current() == LimitClocks.system() ? -1L : 0L));
        reader2.start();
        reader2.join();
        assertEquals(-1L, seen.get());
    }
}
