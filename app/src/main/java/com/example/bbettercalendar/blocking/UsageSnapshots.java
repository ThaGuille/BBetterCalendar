package com.example.bbettercalendar.blocking;

import android.content.Context;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.usage.UsageSource;
import com.example.bbettercalendar.usage.UsageSources;
import com.example.bbettercalendar.usage.UsageStatsRepository;

import java.time.Instant;

/**
 * El uso de hoy en memoria, con una sola consulta al sistema y las mismas cuentas que el motor de bloqueo
 * ({@link BlockDecisionEngine#snapshotFrom}): lo que enseña la pestaña es lo que decide la pausa.
 */
public final class UsageSnapshots {

    private UsageSnapshots() { }

    /** Desde las 00:00 de hoy hasta ahora. Hilo de fondo: recorre los eventos de uso. */
    public static UsageSource today(Context context, LimitClock clock) {
        UsageSource debug = UsageSources.current(null);
        if (debug != null) return debug;
        Context app = context.getApplicationContext();
        long now = clock.nowMillis();
        long dayStart = Instant.ofEpochMilli(now).atZone(clock.zone()).toLocalDate()
                .atStartOfDay(clock.zone()).toInstant().toEpochMilli();
        return BlockDecisionEngine.snapshotFrom(new UsageStatsRepository(app)::forEachForegroundInterval,
                app.getPackageName(), clock.zone(), dayStart, now, ExemptPackages.resolvePhoneExempt(app));
    }
}
