package com.example.bbettercalendar.debug.limits;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.stats.AppRule;
import com.example.bbettercalendar.stats.AppRuleDAO;

import java.time.ZoneId;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Ganchos de depuracion del bloqueo por tramos (P-06). Exportado SOLO en el manifiesto de debug.
 * El resultado se escribe en logcat con la etiqueta BBDebugLimits.
 * <pre>
 * adb shell am broadcast -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.debug.limits.DebugLimitsReceiver \
 *     -a com.example.bbettercalendar.debug.LIMITS_SCENARIO --es name reglas
 *   (name: reglas | primer-dia | ultimos-5 | pausa-dia | pausa-movil | real)
 * adb shell am broadcast -n ... -a com.example.bbettercalendar.debug.LIMITS_RULE \
 *     --es target com.google.android.youtube --ei minutes 1 --ei period 1 [--ez remove true]
 *   (target: un paquete, o phone para todo el movil)
 * </pre>
 */
@AndroidEntryPoint
public class DebugLimitsReceiver extends BroadcastReceiver {

    static final String TAG = "BBDebugLimits";
    public static final String ACTION_SCENARIO = "com.example.bbettercalendar.debug.LIMITS_SCENARIO";
    public static final String ACTION_RULE = "com.example.bbettercalendar.debug.LIMITS_RULE";

    @Inject LimitRulesRepository rules;
    @Inject AppRuleDAO appRuleDao;
    @Inject @IoExecutor ExecutorService io;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        final String action = intent.getAction();
        final String name = intent.getStringExtra("name");
        final String target = intent.getStringExtra("target");
        final int minutes = intent.getIntExtra("minutes", 1);
        final int period = intent.getIntExtra("period", 1);
        final boolean remove = intent.getBooleanExtra("remove", false);
        final PendingResult pending = goAsync();
        io.execute(() -> {
            try {
                DebugLimits.AppBridge bridge = this::markTrackedAndEnforced;
                if (ACTION_SCENARIO.equals(action)) {
                    Log.i(TAG, DebugLimits.loadScenario(name, rules, bridge, ZoneId.systemDefault()));
                } else if (ACTION_RULE.equals(action)) {
                    Log.i(TAG, DebugLimits.ruleCommand(target, minutes, period, remove, rules, bridge));
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "debug limits failed", e);
            } finally {
                pending.finish();
            }
        });
    }

    private void markTrackedAndEnforced(String pkg) {
        if (appRuleDao.getByPackage(pkg) == null) appRuleDao.upsert(new AppRule(pkg, true));
        appRuleDao.setTracked(pkg, true);
        appRuleDao.setEnforceAtLimit(pkg, true);
    }
}
