package com.example.bbettercalendar.blocking;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitEvaluator.Source;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * La portada de pausa como pantalla, con cifras fijas, para capturarla sin agotar un limite de verdad.
 * Solo en debug: {@code adb shell am start -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.blocking.DebugCoverActivity
 * --es kind app} (app | hours | day | phone | focus | focus-spent | focus-last) {@code [--es pkg com.google.android.youtube]}.
 */
public class DebugCoverActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String kind = getIntent().getStringExtra("kind");
        String pkg = getIntent().getStringExtra("pkg");
        setContentView(new BlockCover(this).create(pkg == null ? "com.google.android.youtube" : pkg,
                decision(kind == null ? "app" : kind),
                Arrays.asList("com.google.android.dialer", "com.google.android.apps.maps",
                        "com.google.android.apps.messaging", "com.android.camera2"),
                new BlockCover.Actions() {
                    @Override
                    public void onClose() {
                        finish();
                    }

                    @Override
                    public void onOpen(@NonNull Intent intent) {
                        startActivity(intent);
                    }
                }));
    }

    private static BlockDecisionEngine.Decision decision(String kind) {
        switch (kind) {
            case "phone":
                return paused(Source.PHONE, 30, 1, inHours(1), 30, 146, 3, 180);
            case "hours":
                return paused(Source.APP, 30, 2, inHours(1), 30, 72, 2, 0);
            case "day":
                return paused(Source.APP, 60, 24, midnight(), 60, 60, 1, 60);
            case "focus":
                return BlockDecisionEngine.Decision.focus(System.currentTimeMillis() + 12 * 60_000L, false);
            case "focus-spent":
                return BlockDecisionEngine.Decision.focus(System.currentTimeMillis() + 12 * 60_000L, true);
            case "focus-last":
                return BlockDecisionEngine.Decision.focus(System.currentTimeMillis() + 40_000L, false);
            default:
                return paused(Source.APP, 20, 1, inHours(1), 20, 49, 2, 60);
        }
    }

    private static BlockDecisionEngine.Decision paused(Source scope, int limit, int period, long release,
                                                       int tramo, int today, int pauses, int dayLimit) {
        return BlockDecisionEngine.Decision.paused(scope, limit, period, release, tramo * 60_000L,
                today * 60_000L, pauses, dayLimit);
    }

    private static long inHours(int hours) {
        LimitClock clock = LimitClocks.current();
        return Instant.ofEpochMilli(clock.nowMillis()).atZone(clock.zone()).withMinute(0).withSecond(0)
                .withNano(0).plusHours(hours).toInstant().toEpochMilli();
    }

    private static long midnight() {
        LimitClock clock = LimitClocks.current();
        LocalDate today = Instant.ofEpochMilli(clock.nowMillis()).atZone(clock.zone()).toLocalDate();
        return today.plusDays(1).atStartOfDay(clock.zone()).toInstant().toEpochMilli();
    }
}
