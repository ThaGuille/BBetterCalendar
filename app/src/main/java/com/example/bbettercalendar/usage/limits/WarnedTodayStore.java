package com.example.bbettercalendar.usage.limits;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

// Marcas de "ya avisado" por limite y tramo, sin columna nueva en la base de datos (regla #6): una
// entrada por tipo de aviso, ambito y periodo cuyo valor es el INICIO del tramo en que se avisó. La
// marca sólo cuenta si el tramo coincide, así que al empezar el tramo siguiente el aviso vuelve a
// tocar solo, y la clave no crece (una entrada por limite). prune() barre las de tramos viejos y las
// del formato anterior (cadenas con la fecha de hoy).
@Singleton
public class WarnedTodayStore implements LimitWarnPlanner.Marks {

    private static final String PREFS_NAME = "usage_limit_warned";

    private final SharedPreferences prefs;

    @Inject
    public WarnedTodayStore(@ApplicationContext Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    public boolean has(LimitWarnPlanner.Kind kind, String target, int periodHours,
                       long tramoStartMillis) {
        Object stored = prefs.getAll().get(key(kind, target, periodHours));
        return stored instanceof Long && (Long) stored == tramoStartMillis;
    }

    @Override
    public void mark(LimitWarnPlanner.Kind kind, String target, int periodHours,
                     long tramoStartMillis) {
        prefs.edit().putLong(key(kind, target, periodHours), tramoStartMillis).apply();
    }

    // Elimina las marcas cuyo tramo empezó antes de cutoffMillis (y las del formato anterior).
    public void prune(long cutoffMillis) {
        Set<String> stale = new HashSet<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            Object value = entry.getValue();
            if (!(value instanceof Long) || (Long) value < cutoffMillis) {
                stale.add(entry.getKey());
            }
        }
        if (stale.isEmpty()) return;
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : stale) {
            editor.remove(key);
        }
        editor.apply();
    }

    private static String key(LimitWarnPlanner.Kind kind, String target, int periodHours) {
        return kind.name().toLowerCase(java.util.Locale.ROOT) + "|" + target + "|" + periodHours;
    }
}
