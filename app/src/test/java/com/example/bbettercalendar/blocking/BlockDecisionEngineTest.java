package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.usage.UsageSource;

import org.junit.Before;
import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

// BlockDecisionEngine por tramos (bloqueo F1): orden modo enfoque -> interruptor general -> pausa
// guardada -> reglas aplicables (app y movil encendidas, movil no exento) ->
// evaluacion. Reloj falso en Europe/Madrid, miercoles 2 de diciembre de 2026.
// Los diez primeros casos son los de mejora-visual u10 (apps siempre permitidas) reescritos con el
// mismo significado: el "limite diario" es ahora un limite de 24 horas.
public class BlockDecisionEngineTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private static final String OWN = "io.github.thaguille.bbettercalendar";
    private static final String LAUNCHER = "com.android.launcher3";
    private static final String ASSIST = "com.google.android.googlequicksearchbox";
    private static final String DIALER = "com.android.dialer";
    private static final String MAPS = "com.google.android.apps.maps";
    private static final String SETTINGS = "com.android.settings";
    private static final String VIDEO = "com.google.android.youtube";
    private static final String CHAT = "com.whatsapp";
    private static final String PHONE = RuleSpec.PHONE;

    private static final Set<String> SYSTEM_EXEMPT =
            Collections.unmodifiableSet(new HashSet<>(Arrays.asList(LAUNCHER, ASSIST)));

    private FakeEnv env;
    private BlockDecisionEngine engine;
    private final Map<String, RuleSpec> rules = new HashMap<>();

    @Before
    public void setUp() {
        env = new FakeEnv(at(16, 0));
        engine = new BlockDecisionEngine(env);
        engine.setPhoneExemptPackages(new HashSet<>(Arrays.asList(OWN, LAUNCHER, ASSIST, DIALER)));
    }

    // ---- foco activo (los diez casos de u10, mismo significado)

    @Test
    public void focusAllowedApp_isNotBlockedDuringFocus() {
        env.focus = true;
        allow(DIALER);

        BlockDecisionEngine.Decision d = engine.decide(DIALER);

        assertFalse(d.block);
        assertFalse(d.focusMode);
    }

    // Quitar el permiso o desinstalar tiene que poder hacerse siempre (norma de Google Play).
    @Test
    public void neverBlockedApp_isFreeInFocusAndWithEveryLimitExhausted() {
        dailyLimit(SETTINGS, 30);
        dailyLimit(PHONE, 30);
        env.use(SETTINGS, at(10, 0), at(10, 31));
        env.use(VIDEO, at(11, 0), at(11, 31));
        assertTrue(engine.decide(SETTINGS).block); // sin la exencion, su limite la tapa y queda en pausa
        env.focus = true;

        engine.setNeverBlockedPackages(Collections.singleton(SETTINGS));

        assertFalse(engine.decide(SETTINGS).block);
        assertTrue(engine.decide(VIDEO).block);
        env.focus = false;
        assertFalse(engine.decide(SETTINGS).block);
        assertTrue(engine.decide(VIDEO).block);
    }

    // El diálogo de permisos de Android sale en plena sesión (hoja de avisos): no se puede tapar.
    @Test
    public void permissionDialog_isNotCoveredByTheFocusBlock() {
        env.focus = true;
        String permissions = "com.google.android.permissioncontroller";
        assertTrue(engine.decide(permissions).block);

        engine.setNeverBlockedPackages(Collections.singleton(permissions));

        assertFalse(engine.decide(permissions).block);
    }

    @Test
    public void notAllowedApp_isBlockedDuringFocus() {
        env.focus = true;
        env.focusEndsAt = at(10, 25);
        env.focusPauseSpent = true;
        allow(DIALER);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        assertTrue(d.block);
        assertTrue(d.focusMode);
        // La portada saca de aqui los minutos que quedan y la pista de la pausa.
        assertEquals(at(10, 25), d.releaseAtMillis);
        assertTrue(d.focusPauseSpent);
    }

    @Test
    public void focusAllowedAppOverItsDailyLimit_staysBlockedByTheLimitDuringFocus() {
        env.focus = true;
        allow(VIDEO);
        dailyLimit(VIDEO, 30);
        env.use(VIDEO, at(9, 0), at(9, 45));

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        assertTrue(d.block);
        // Lo bloquea su limite, no el escudo: la portada dice "limite" y muestra el uso de hoy.
        assertFalse(d.focusMode);
        assertEquals(TimeUnit.MINUTES.toMillis(45), d.usedMillis);
    }

    @Test
    public void focusAllowedAppUnderItsDailyLimit_isNotBlockedDuringFocus() {
        env.focus = true;
        allow(VIDEO);
        dailyLimit(VIDEO, 30);
        env.use(VIDEO, at(9, 0), at(9, 10));

        assertFalse(engine.decide(VIDEO).block);
    }

    @Test
    public void emptyAllowList_behavesAsBefore() {
        env.focus = true;
        engine.setFocusExemptPackages(FocusAllowlist.focusExemptPackages(SYSTEM_EXEMPT,
                Collections.<String>emptySet()));

        // Como antes de u10: solo se libran nuestra app, el launcher y el asistente.
        assertFalse(engine.decide(OWN).block);
        assertFalse(engine.decide(LAUNCHER).block);
        assertFalse(engine.decide(ASSIST).block);
        BlockDecisionEngine.Decision dialer = engine.decide(DIALER);
        assertTrue(dialer.block);
        assertTrue(dialer.focusMode);
        BlockDecisionEngine.Decision video = engine.decide(VIDEO);
        assertTrue(video.block);
        assertTrue(video.focusMode);
    }

    @Test
    public void emptyAllowList_outsideFocusOnlyLimitsBlock() {
        engine.setFocusExemptPackages(FocusAllowlist.focusExemptPackages(SYSTEM_EXEMPT, null));
        dailyLimit(VIDEO, 30);
        env.use(VIDEO, at(10, 0), at(10, 31));

        assertFalse(engine.decide(DIALER).block);
        BlockDecisionEngine.Decision video = engine.decide(VIDEO);
        assertTrue(video.block);
        assertFalse(video.focusMode);
    }

    @Test
    public void focusAllowList_keepsLauncherAndAssistantExempt() {
        env.focus = true;
        allow(DIALER);

        assertFalse(engine.decide(LAUNCHER).block);
        assertFalse(engine.decide(ASSIST).block);
        assertFalse(engine.decide(OWN).block);
    }

    @Test
    public void focusAllowList_removingAnAppBlocksItAgainWithoutReconnecting() {
        env.focus = true;
        allow(DIALER, MAPS);
        assertFalse(engine.decide(DIALER).block);

        // El servicio recalcula el conjunto al cambiar la lista (mismo motor, sin reconectar).
        allow(MAPS);

        BlockDecisionEngine.Decision d = engine.decide(DIALER);
        assertTrue(d.block);
        assertTrue(d.focusMode);
        assertFalse(engine.decide(MAPS).block);
    }

    @Test
    public void focusAllowList_doesNotMatterOutsideFocus() {
        allow(DIALER);

        assertFalse(engine.decide(DIALER).block);
        assertFalse(engine.decide(VIDEO).block);
    }

    @Test
    public void focusAllowList_nullExemptSetIsTreatedAsEmpty() {
        env.focus = true;
        engine.setFocusExemptPackages(null);

        assertTrue(engine.decide(DIALER).block);
        assertFalse(engine.decide(OWN).block);
    }

    // ---- tramos y pausa

    @Test
    public void cambioDeVentana_pausaALas1650_libreALas1700() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 25), at(16, 45));
        env.now = at(16, 50);

        BlockDecisionEngine.Decision paused = engine.decide(VIDEO);
        assertTrue(paused.block);
        assertEquals(at(17, 0), paused.releaseAtMillis);

        env.now = at(16, 59, 59);
        assertTrue(engine.decide(VIDEO).block);

        env.now = at(17, 0);
        BlockDecisionEngine.Decision free = engine.decide(VIDEO);
        assertFalse(free.block);
        assertEquals(LimitEvaluator.Source.NONE, free.scope);
    }

    @Test
    public void ganaElQueSeAgotaAntes_laAppSeAgotaAntesQueElMovil() {
        rule(VIDEO, new LimitSpec(20, 1));
        phoneRule(true, new LimitSpec(30, 1));
        env.use(CHAT, at(16, 0), at(16, 5));
        env.use(VIDEO, at(16, 5), at(16, 25));
        env.now = at(16, 25);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        // El movil lleva 25 de 30: aun no se ha agotado; manda la app, que si.
        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.APP, d.scope);
        assertEquals(20, d.limitMinutes);
        // Otra app no exenta sigue libre: solo la regla de VIDEO se ha agotado.
        assertFalse(engine.decide(MAPS).block);
    }

    @Test
    public void ganaElQueSeAgotaAntes_elMovilSeAgotaAntesQueLaApp() {
        rule(VIDEO, new LimitSpec(40, 1));
        phoneRule(true, new LimitSpec(30, 1));
        env.use(CHAT, at(16, 0), at(16, 20));
        env.use(VIDEO, at(16, 20), at(16, 30));
        env.now = at(16, 30);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.PHONE, d.scope);
        assertEquals(30, d.limitMinutes);
        assertEquals(30, d.tramoMinutes);
        // La pausa del movil tapa tambien otra app no exenta, pero no las exentas.
        assertTrue(engine.decide(MAPS).block);
        assertFalse(engine.decide(DIALER).block);
    }

    @Test
    public void ganaElQueSeAgotaAntes_conVariosAgotadosNombraElQueVuelveMasTarde() {
        rule(VIDEO, new LimitSpec(20, 1));
        phoneRule(true, new LimitSpec(60, 24));
        env.use(CHAT, at(9, 0), at(9, 50));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 30);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        // P-04: los dos agotados a la vez -> la portada nombra el que vuelve mas tarde.
        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.PHONE, d.scope);
        assertEquals(at(0, 0) + TimeUnit.DAYS.toMillis(1), d.releaseAtMillis);
    }

    @Test
    public void reglaEnPausaEditada_elCambioEntraEnLaVentanaSiguiente() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 20), at(16, 40));
        env.now = at(16, 40);
        assertTrue(engine.decide(VIDEO).block);

        // Se sube el limite a 30: con la regla nueva ya no estaria agotado, pero la pausa sigue.
        rule(VIDEO, new LimitSpec(30, 1));
        env.now = at(16, 50);
        BlockDecisionEngine.Decision still = engine.decide(VIDEO);
        assertTrue(still.block);
        assertEquals(at(17, 0), still.releaseAtMillis);

        // En la ventana siguiente manda la regla editada: 25 minutos ya no pausan (con 20 si).
        env.use(VIDEO, at(17, 0), at(17, 25));
        env.now = at(17, 25);
        assertFalse(engine.decide(VIDEO).block);
    }

    @Test
    public void reglaEnPausaQuitada_laPausaSigueHastaSuHora() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 20);
        assertTrue(engine.decide(VIDEO).block);

        removeRule(VIDEO);
        env.now = at(16, 45);
        BlockDecisionEngine.Decision still = engine.decide(VIDEO);
        assertTrue(still.block);
        assertEquals(LimitEvaluator.Source.APP, still.scope);
        assertEquals(20, still.limitMinutes);
        assertEquals(at(17, 0), still.releaseAtMillis);

        // Pasada la hora ya no hay regla: aunque se use mucho, no vuelve a pausar.
        env.use(VIDEO, at(17, 0), at(17, 40));
        env.now = at(17, 40);
        assertFalse(engine.decide(VIDEO).block);
    }

    @Test
    public void pausaSobreviveAReinicio() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 20);
        assertTrue(engine.decide(VIDEO).block);

        // El proceso muere: motor nuevo, mismo almacen de pausas. Aunque las reglas aun no hayan
        // llegado (LiveData sin emitir), la app sigue en pausa hasta su hora.
        BlockDecisionEngine restarted = new BlockDecisionEngine(env);
        env.now = at(16, 30);
        BlockDecisionEngine.Decision d = restarted.decide(VIDEO);
        assertTrue(d.block);
        assertEquals(at(17, 0), d.releaseAtMillis);

        env.now = at(17, 0);
        assertFalse(restarted.decide(VIDEO).block);
    }

    @Test
    public void limiteDelDiaHastaManana() {
        dailyLimit(VIDEO, 30);
        env.use(VIDEO, at(10, 0), at(10, 20));
        env.use(VIDEO, at(15, 0), at(15, 10));
        env.now = at(15, 10);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        assertTrue(d.block);
        assertEquals(24, d.periodHours);
        assertEquals(LocalDateTime.of(2026, 12, 3, 0, 0).atZone(MADRID).toInstant().toEpochMilli(),
                d.releaseAtMillis);

        env.now = at(23, 59);
        assertTrue(engine.decide(VIDEO).block);
        env.now = LocalDateTime.of(2026, 12, 3, 0, 0).atZone(MADRID).toInstant().toEpochMilli();
        assertFalse(engine.decide(VIDEO).block);
    }

    @Test
    public void laReglaDelMovilSoloPausaEncendida() {
        phoneRule(false, new LimitSpec(30, 1));
        env.use(CHAT, at(16, 0), at(16, 40));
        env.now = at(16, 40);

        assertFalse(engine.decide(CHAT).block);

        phoneRule(true, new LimitSpec(30, 1));
        BlockDecisionEngine.Decision d = engine.decide(CHAT);
        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.PHONE, d.scope);
    }

    @Test
    public void modoEnfoqueVaPrimero_antesQueElInterruptorYLaPausa() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 20);
        assertTrue(engine.decide(VIDEO).block);

        env.focus = true;
        env.enforcement = false;
        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        // Con el modo enfoque activo manda el escudo aunque los limites esten apagados.
        assertTrue(d.block);
        assertTrue(d.focusMode);
        assertEquals(LimitEvaluator.Source.NONE, d.scope);
    }

    @Test
    public void interruptorGeneralApagado_ignoraLaPausaGuardada() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 20);
        assertTrue(engine.decide(VIDEO).block);

        env.enforcement = false;
        assertFalse(engine.decide(VIDEO).block);

        // Al volver a encenderlo, la pausa guardada sigue hasta su hora.
        env.enforcement = true;
        env.now = at(16, 40);
        assertTrue(engine.decide(VIDEO).block);
    }

    @Test
    public void exentosNoLosTapaElMovil_peroSiSuPropiaRegla() {
        phoneRule(true, new LimitSpec(30, 1));
        env.use(CHAT, at(16, 0), at(16, 30));
        env.now = at(16, 30);

        assertTrue(engine.decide(CHAT).block);
        assertFalse(engine.decide(DIALER).block);
        assertFalse(engine.decide(LAUNCHER).block);
        assertFalse(engine.decide(OWN).block);

        // Una app exenta del movil con regla propia agotada si se tapa (como el limite diario de
        // una app siempre permitida).
        rule(DIALER, new LimitSpec(10, 1));
        env.use(DIALER, at(15, 30), at(15, 50));
        env.use(DIALER, at(16, 30), at(16, 40));
        env.now = at(16, 40);
        BlockDecisionEngine.Decision d = engine.decide(DIALER);
        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.APP, d.scope);
    }

    @Test
    public void unaConsultaDeUsoPorDecision_yMemoriaDe20sParaNegativos() {
        rule(VIDEO, new LimitSpec(20, 1), new LimitSpec(60, 24));
        phoneRule(true, new LimitSpec(30, 1), new LimitSpec(120, 4));
        env.use(VIDEO, at(16, 0), at(16, 10));
        env.now = at(16, 10);

        assertFalse(engine.decide(VIDEO).block);
        assertEquals(1, env.snapshots);

        // Dentro de los 20 s, el resultado negativo se reutiliza sin consultar.
        env.now = at(16, 10, 19);
        assertFalse(engine.decide(VIDEO).block);
        assertEquals(1, env.snapshots);

        // Pasados los 20 s se consulta otra vez (una sola consulta).
        env.now = at(16, 10, 20);
        assertFalse(engine.decide(VIDEO).block);
        assertEquals(2, env.snapshots);

        // Sin ninguna regla aplicable no se consulta el uso.
        assertFalse(engine.decide(DIALER).block);
        assertEquals(2, env.snapshots);
    }

    @Test
    public void memoriaDeNegativos_noTapaUnAgotamientoQueLlegaAntesDe20s() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 30));
        env.now = at(16, 19, 50);
        BlockDecisionEngine.Decision before = engine.decide(VIDEO);
        assertFalse(before.block);
        assertEquals(TimeUnit.SECONDS.toMillis(10), before.untilExhaustedMillis);

        // A los 10 s se agota: la memoria no puede esconderlo aunque no hayan pasado 20 s.
        env.now = at(16, 20, 0);
        assertTrue(engine.decide(VIDEO).block);
    }

    @Test
    public void cambiarLasReglasOlvidaLosNegativos() {
        rule(VIDEO, new LimitSpec(30, 1));
        env.use(VIDEO, at(16, 0), at(16, 25));
        env.now = at(16, 25);
        assertFalse(engine.decide(VIDEO).block);

        rule(VIDEO, new LimitSpec(20, 1));
        env.now = at(16, 25, 5);
        assertTrue(engine.decide(VIDEO).block);
    }

    @Test
    public void decisionLlevaLosDatosDeLaPortada() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(9, 0), at(9, 30));
        env.use(VIDEO, at(14, 0), at(14, 20));
        env.now = at(14, 20);
        assertTrue(engine.decide(VIDEO).block);

        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 21);
        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        assertTrue(d.block);
        assertFalse(d.focusMode);
        assertEquals(LimitEvaluator.Source.APP, d.scope);
        assertEquals(20, d.limitMinutes);
        assertEquals(1, d.periodHours);
        assertEquals(at(17, 0), d.releaseAtMillis);
        assertEquals(20, d.tramoMinutes);
        assertEquals(TimeUnit.MINUTES.toMillis(20), d.usedMillis);
        assertEquals(70, d.todayMinutes);
        assertEquals(2, d.pausesToday);
    }

    @Test
    public void laPausaSeGuardaUnaSolaVezPorTramo() {
        rule(VIDEO, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 20);

        engine.decide(VIDEO);
        env.now = at(16, 30);
        engine.decide(VIDEO);
        env.now = at(16, 45);
        engine.decide(VIDEO);

        assertEquals(1, env.pauses.rows.size());
        BlockDecisionEngine.Pause p = env.pauses.rows.get(0);
        assertEquals(VIDEO, p.target);
        assertEquals(20, p.minutes);
        assertEquals(1, p.periodHours);
        assertEquals(at(16, 20), p.startedAtMillis);
        assertEquals(at(17, 0), p.releaseAtMillis);
    }

    @Test
    public void decisionLibreDiceCuantoFaltaParaAgotarse() {
        rule(VIDEO, new LimitSpec(20, 1));
        phoneRule(true, new LimitSpec(30, 1));
        env.use(CHAT, at(16, 0), at(16, 15));
        env.use(VIDEO, at(16, 15), at(16, 27));
        env.now = at(16, 27);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        // App: 12 de 20 (faltan 8). Movil: 27 de 30 (faltan 3) -> el que antes se agota.
        assertFalse(d.block);
        assertEquals(TimeUnit.MINUTES.toMillis(3), d.untilExhaustedMillis);
        // Sin regla aplicable no hay agotamiento previsto.
        assertEquals(-1L, engine.decide(DIALER).untilExhaustedMillis);
    }

    @Test
    public void reglaPorEmpezarArmaTemporizador() {
        scheduledRule(VIDEO, RuleSpec.ALL_DAYS, 9 * 60, 17 * 60, new LimitSpec(20, 1));
        env.now = at(8, 50);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        // La regla aun no cuenta: nada se agota, pero hay que volver a mirar al empezar (09:00).
        assertFalse(d.block);
        assertEquals(TimeUnit.MINUTES.toMillis(10), d.untilExhaustedMillis);

        // La memoria de 20 s no salta ese reinicio: a las 08:50:15 faltan 9 min 45 s.
        env.now = at(8, 50, 15);
        assertEquals(TimeUnit.SECONDS.toMillis(585), engine.decide(VIDEO).untilExhaustedMillis);

        // Al empezar la ventana con la app ya agotada (uso previo dentro del horario no existe;
        // se usa dentro de la ventana) se tapa.
        env.use(VIDEO, at(9, 0), at(9, 25));
        env.now = at(9, 25);
        assertTrue(engine.decide(VIDEO).block);
    }

    @Test
    public void diaPorEmpezarArmaTemporizador() {
        // Hoy es miercoles; la regla solo cubre el jueves 09:00-17:00.
        scheduledRule(VIDEO, 1 << 3, 9 * 60, 17 * 60, new LimitSpec(20, 1));
        env.now = at(16, 0);

        BlockDecisionEngine.Decision d = engine.decide(VIDEO);

        long thursday9 = LocalDateTime.of(2026, 12, 3, 9, 0).atZone(MADRID).toInstant().toEpochMilli();
        assertFalse(d.block);
        assertEquals(thursday9 - at(16, 0), d.untilExhaustedMillis);
    }

    @Test
    public void reglaSinInicioProximoSigueSinTemporizador() {
        // Regla sin ningun dia: nunca va a empezar.
        scheduledRule(VIDEO, 0, 9 * 60, 17 * 60, new LimitSpec(20, 1));
        env.now = at(8, 50);

        assertEquals(-1L, engine.decide(VIDEO).untilExhaustedMillis);
    }

    @Test
    public void laPortadaLlevaElLimiteDelDiaDelMismoAmbito() {
        rule(VIDEO, new LimitSpec(20, 1), new LimitSpec(60, 24));
        env.use(VIDEO, at(16, 0), at(16, 20));
        env.now = at(16, 20);
        BlockDecisionEngine.Decision d = engine.decide(VIDEO);
        assertTrue(d.block);
        assertEquals(20, d.limitMinutes);
        assertEquals(60, d.dayLimitMinutes);

        rule(CHAT, new LimitSpec(20, 1));
        env.use(CHAT, at(16, 20), at(16, 40));
        env.now = at(16, 40);
        assertEquals(0, engine.decide(CHAT).dayLimitMinutes);
    }

    @Test
    public void laPausaDelMovilSigueAunqueSeQuiteSuRegla() {
        phoneRule(true, new LimitSpec(30, 1));
        env.use(CHAT, at(16, 0), at(16, 30));
        env.now = at(16, 30);
        assertTrue(engine.decide(VIDEO).block);

        removeRule(PHONE);
        env.now = at(16, 40);
        BlockDecisionEngine.Decision d = engine.decide(VIDEO);
        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.PHONE, d.scope);
    }

    @Test
    public void usoEnMemoria_respondeVentanasYSumaElMovilSinExentos() {
        Map<String, List<long[]>> intervals = new HashMap<>();
        intervals.put(VIDEO, Collections.singletonList(new long[]{at(16, 0), at(16, 30)}));
        intervals.put(DIALER, Collections.singletonList(new long[]{at(16, 10), at(16, 20)}));
        intervals.put(CHAT, Collections.singletonList(new long[]{at(15, 50), at(16, 5)}));
        UsageSource usage = new BlockDecisionEngine.IntervalUsage(intervals, at(0, 0), at(16, 30),
                Collections.singleton(DIALER));

        assertEquals(TimeUnit.MINUTES.toMillis(10),
                usage.foregroundMillis(VIDEO, at(16, 20), at(17, 0)));
        assertEquals(TimeUnit.MINUTES.toMillis(5),
                usage.foregroundMillis(CHAT, at(16, 0), at(17, 0)));
        assertEquals(TimeUnit.MINUTES.toMillis(35),
                usage.foregroundMillis(PHONE, at(16, 0), at(17, 0)));
        // Fuera de la ventana consultada no hay datos.
        assertEquals(0L, usage.foregroundMillis(VIDEO, at(16, 30), at(17, 0)));
    }

    // ---- helpers

    private static long at(int hour, int minute) {
        return at(hour, minute, 0);
    }

    private static long at(int hour, int minute, int second) {
        return LocalDateTime.of(2026, 12, 2, hour, minute, second)
                .atZone(MADRID).toInstant().toEpochMilli();
    }

    private void allow(String... packages) {
        engine.setFocusExemptPackages(FocusAllowlist.focusExemptPackages(SYSTEM_EXEMPT,
                Arrays.asList(packages)));
    }

    // Limite diario de antes: regla de 24 horas.
    private void dailyLimit(String pkg, int minutes) {
        rule(pkg, new LimitSpec(minutes, 24));
    }

    private void rule(String pkg, LimitSpec... limits) {
        rules.put(pkg, RuleSpec.of(pkg, limits));
        publish();
    }

    private void scheduledRule(String pkg, int days, int start, int end, LimitSpec... limits) {
        rules.put(pkg, RuleSpec.of(pkg, limits).withSchedule(days, start, end));
        publish();
    }

    // ---- snapshot de uso (F1 de la revision): la sesion abierta antes de medianoche cuenta desde 00:00

    // Sistema falso: devuelve solo lo que cae en la ventana recorrida, como queryEvents; la sesion
    // abierta antes de `begin` solo aparece si se recorre desde antes de su apertura.
    private static BlockDecisionEngine.IntervalWalker systemWith(
            final String pkg, final long openedAt, final long closedAt) {
        return (begin, end, sink) -> {
            if (begin <= openedAt) sink.onInterval(pkg, openedAt, Math.min(closedAt, end));
        };
    }

    @Test
    public void snapshot_sessionOpenedBeforeMidnight_countsItsPartSinceMidnight() {
        long midnight = at(0, 0);
        long now = at(0, 30);
        long opened = at(0, 0) - TimeUnit.MINUTES.toMillis(40);

        com.example.bbettercalendar.usage.UsageSource usage = BlockDecisionEngine.snapshotFrom(
                systemWith(VIDEO, opened, Long.MAX_VALUE), OWN, MADRID, midnight, now,
                Collections.<String>emptySet());

        // Solo cuenta lo de hoy (00:00..00:30), no los 40 min de ayer.
        assertEquals(TimeUnit.MINUTES.toMillis(30), usage.foregroundMillis(VIDEO, midnight, now));
    }

    @Test
    public void snapshot_phoneScopeAlsoCountsTheSessionOpenedBeforeMidnight() {
        long midnight = at(0, 0);
        long now = at(0, 30);
        long opened = midnight - TimeUnit.MINUTES.toMillis(5);

        com.example.bbettercalendar.usage.UsageSource usage = BlockDecisionEngine.snapshotFrom(
                systemWith(CHAT, opened, Long.MAX_VALUE), OWN, MADRID, midnight, now,
                Collections.<String>emptySet());

        assertEquals(TimeUnit.MINUTES.toMillis(30), usage.foregroundMillis(PHONE, midnight, now));
    }

    @Test
    public void snapshot_sessionClosedBeforeMidnight_countsNothingToday() {
        long midnight = at(0, 0);
        long now = at(0, 30);

        com.example.bbettercalendar.usage.UsageSource usage = BlockDecisionEngine.snapshotFrom(
                systemWith(VIDEO, midnight - TimeUnit.MINUTES.toMillis(40),
                        midnight - TimeUnit.MINUTES.toMillis(10)),
                OWN, MADRID, midnight, now, Collections.<String>emptySet());

        assertEquals(0L, usage.foregroundMillis(VIDEO, midnight, now));
        assertEquals(0L, usage.foregroundMillis(PHONE, midnight, now));
    }

    private void phoneRule(boolean enabled, LimitSpec... limits) {
        rules.put(PHONE, RuleSpec.of(PHONE, limits).withEnabled(enabled));
        publish();
    }

    private void removeRule(String pkg) {
        rules.remove(pkg);
        publish();
    }

    private void publish() {
        engine.setRules(new ArrayList<>(rules.values()));
    }

    private static final class FakeClock implements LimitClock {
        private final FakeEnv env;

        FakeClock(FakeEnv env) {
            this.env = env;
        }

        @Override
        public long nowMillis() {
            return env.now;
        }

        @Override
        public ZoneId zone() {
            return MADRID;
        }
    }

    private static final class FakePauses implements BlockDecisionEngine.PauseStore {
        final List<BlockDecisionEngine.Pause> rows = new ArrayList<>();

        @Override
        public BlockDecisionEngine.Pause current(String target, long nowMillis) {
            BlockDecisionEngine.Pause best = null;
            for (BlockDecisionEngine.Pause p : rows) {
                if (p.target.equals(target) && p.releaseAtMillis > nowMillis
                        && (best == null || p.releaseAtMillis > best.releaseAtMillis)) {
                    best = p;
                }
            }
            return best;
        }

        @Override
        public void record(BlockDecisionEngine.Pause pause) {
            rows.add(pause);
        }

        @Override
        public int countSince(String target, long fromMillis) {
            int n = 0;
            for (BlockDecisionEngine.Pause p : rows) {
                if (p.target.equals(target) && p.startedAtMillis >= fromMillis) n++;
            }
            return n;
        }
    }

    private static final class FakeEnv implements BlockDecisionEngine.Env {
        boolean focus;
        long focusEndsAt;
        boolean focusPauseSpent;
        boolean enforcement = true;
        long now;
        int snapshots;
        final FakePauses pauses = new FakePauses();
        final Map<String, List<long[]>> intervals = new HashMap<>();
        private final FakeClock clock = new FakeClock(this);

        FakeEnv(long now) {
            this.now = now;
        }

        void use(String pkg, long from, long to) {
            List<long[]> list = intervals.get(pkg);
            if (list == null) {
                list = new ArrayList<>();
                intervals.put(pkg, list);
            }
            list.add(new long[]{from, to});
        }

        @Override
        public boolean isFocusBlockActive() {
            return focus;
        }

        @Override
        public long focusEndsAtMillis() {
            return focusEndsAt;
        }

        @Override
        public boolean isFocusPauseSpent() {
            return focusPauseSpent;
        }

        @Override
        public boolean isEnforcementEnabled() {
            return enforcement;
        }

        @Override
        public String ownPackageName() {
            return OWN;
        }

        @Override
        public LimitClock clock() {
            return clock;
        }

        @Override
        public UsageSource usageSnapshot(long fromMillis, long toMillis, Set<String> phoneExempt) {
            snapshots++;
            return new BlockDecisionEngine.IntervalUsage(intervals, fromMillis, toMillis,
                    phoneExempt);
        }

        @Override
        public BlockDecisionEngine.PauseStore pauses() {
            return pauses;
        }
    }
}
