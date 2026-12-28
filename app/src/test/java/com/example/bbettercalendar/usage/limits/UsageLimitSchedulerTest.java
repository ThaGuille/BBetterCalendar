package com.example.bbettercalendar.usage.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.SharedPreferences;

import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;

import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** La alarma de limites: con que llamada se arma y que trigger guardado sobrevive. */
public class UsageLimitSchedulerTest {

    private static final String KEY = "next_trigger_at";
    private static final long MIN = 60_000L;

    private final Map<String, Long> stored = new HashMap<>();
    private final AlarmManager alarmManager = mock(AlarmManager.class);
    private final Set<String> never = new HashSet<>();
    private UsageLimitScheduler scheduler;

    @Before
    public void setUp() {
        SharedPreferences prefs = mock(SharedPreferences.class);
        SharedPreferences.Editor editor = mock(SharedPreferences.Editor.class);
        when(prefs.getLong(anyString(), anyLong()))
                .thenAnswer(i -> stored.getOrDefault(i.<String>getArgument(0), i.getArgument(1)));
        when(prefs.edit()).thenReturn(editor);
        when(editor.putLong(anyString(), anyLong())).thenAnswer(i -> {
            stored.put(i.getArgument(0), i.getArgument(1));
            return editor;
        });
        when(editor.remove(anyString())).thenAnswer(i -> {
            stored.remove(i.<String>getArgument(0));
            return editor;
        });
        Context context = mock(Context.class);
        when(context.getSharedPreferences(anyString(), anyInt())).thenReturn(prefs);
        LimitRulesRepository rules = mock(LimitRulesRepository.class);
        when(rules.getAll()).thenReturn(Collections.singletonList(
                RuleSpec.of("com.example.app", new LimitSpec(30, 24))));
        scheduler = new UsageLimitScheduler(context, alarmManager, rules) {
            @Override
            PendingIntent buildPendingIntent(int extraFlags) {
                return null;
            }

            @Override
            void logExactDenied(SecurityException e) {
            }

            @Override
            Set<String> neverBlocked() {
                return never;
            }
        };
    }

    @Test
    public void unaReglaSoloSobreLoQueNuncaSeTapaNoArma() {
        never.add("com.example.app");
        scheduler.arm();
        verify(alarmManager, org.mockito.Mockito.never())
                .setExactAndAllowWhileIdle(anyInt(), anyLong(), any());
    }

    /** setExact a secas pierde las exenciones de ahorro de bateria y de cuota por uso de la app. */
    @Test
    public void laAlarmaEsExactaTambienEnReposoYNoDespierta() {
        scheduler.arm();
        verify(alarmManager).setExactAndAllowWhileIdle(eq(AlarmManager.RTC), anyLong(),
                isNull(PendingIntent.class));
    }

    @Test
    public void sinPermisoDeExactasLaInexactaTambienCorreEnReposo() {
        doThrow(new SecurityException()).when(alarmManager)
                .setExactAndAllowWhileIdle(anyInt(), anyLong(), any());
        scheduler.arm();
        verify(alarmManager).setAndAllowWhileIdle(eq(AlarmManager.RTC), anyLong(),
                isNull(PendingIntent.class));
    }

    /** Una regla guardada durante un tick arma a 5 min; el tick, con las reglas viejas, calculo 30. */
    @Test
    public void elTickNoRetrasaUnaAlarmaArmadaMientrasCorria() {
        long armed = System.currentTimeMillis() + 5 * MIN;
        stored.put(KEY, armed);
        scheduler.armAfterTick(System.currentTimeMillis() + 30 * MIN);
        assertEquals(Long.valueOf(armed), stored.get(KEY));
    }

    @Test
    public void elTickAdelantaUnaAlarmaMasLejana() {
        stored.put(KEY, System.currentTimeMillis() + 30 * MIN);
        scheduler.armAfterTick(System.currentTimeMillis() + 5 * MIN);
        assertTrue(stored.get(KEY) <= System.currentTimeMillis() + 5 * MIN);
    }

    @Test
    public void laAlarmaQueAcabaDeSonarNoCuentaComoPendiente() {
        stored.put(KEY, System.currentTimeMillis() - 1L);
        scheduler.armAfterTick(System.currentTimeMillis() + 30 * MIN);
        assertTrue(stored.get(KEY) > System.currentTimeMillis() + 29 * MIN);
    }

    /** El reloj del sistema puede retroceder entre armar y sonar: la que sono no esta pendiente. */
    @Test
    public void alSonarSeOlvidaSuTriggerAunqueElRelojHayaRetrocedido() {
        stored.put(KEY, System.currentTimeMillis() + 5_000L);
        scheduler.onFired();
        scheduler.armAfterTick(System.currentTimeMillis() + 30 * MIN);
        assertTrue(stored.get(KEY) > System.currentTimeMillis() + 29 * MIN);
    }

    @Test
    public void alSonarNoSeOlvidaUnaArmadaDespues() {
        long armed = System.currentTimeMillis() + 5 * MIN;
        stored.put(KEY, armed);
        scheduler.onFired();
        assertEquals(Long.valueOf(armed), stored.get(KEY));
    }
}
