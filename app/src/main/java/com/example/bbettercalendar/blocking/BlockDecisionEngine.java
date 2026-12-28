package com.example.bbettercalendar.blocking;

import android.content.Context;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.LimitState;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleState;
import com.example.bbettercalendar.limits.Tramo;
import com.example.bbettercalendar.limits.data.LimitPauseEntity;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.usage.ForegroundIntervals;
import com.example.bbettercalendar.usage.RealUsageSource;
import com.example.bbettercalendar.usage.UsageSource;
import com.example.bbettercalendar.usage.UsageSources;
import com.example.bbettercalendar.usage.UsageStatsRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

// Decide, para un paquete que pasa a primer plano, si hay que cubrirlo (bloqueo por tramos, F1).
// Orden: modo bloqueo total del pomodoro -> interruptor general -> pausa en curso (limit_pause con
// hora de vuelta futura) -> reglas aplicables (la de la app y
// la del movil, solo encendidas; la del movil, ademas, si la app no es exenta)
// -> evaluacion con la logica de tramos (limits/LimitEvaluator).
//
// La pausa se guarda (limit_pause) al detectar un limite agotado y sobrevive a que el proceso muera:
// manda hasta su hora de vuelta mientras la regla vigente la siga pidiendo (LimitEvaluator.holdsPause).
// Si la regla se quita, se apaga o se le sube el limite, deja de valer y decide el uso real.
//
// UsageStatsRepository es caro: como mucho UNA consulta de uso por decision (una instantanea del
// dia de la que salen todos los tramos) y una memoria corta de resultados negativos por paquete.
// La hora llega siempre por el reloj inyectado (Env.clock()).
//
// decide() se llama SIEMPRE fuera del hilo principal (lo invoca el executor del servicio, regla #3).
public class BlockDecisionEngine {

    // Ventana durante la que reutilizamos una decisión NEGATIVA ("todavía por debajo del límite")
    // sin re-consultar el uso. Corta para que el cruce del límite se note enseguida; nunca se usa
    // más allá del agotamiento previsto.
    static final long NEGATIVE_TTL_MILLIS = TimeUnit.SECONDS.toMillis(20);

    // Resultado de una decisión. Los cuatro primeros campos son los de siempre (la portada actual
    // los usa); el resto es lo que necesita la portada por tramos.
    public static final class Decision {
        public final boolean block;
        // Uso que pinta el anillo: el del tramo del límite que causa la pausa (con un límite de
        // 24 horas es el uso de hoy, como antes); en una decisión libre, 0.
        public final long usedMillis;
        // Motivo: el modo bloqueo total del pomodoro, no un límite.
        public final boolean focusMode;
        // Minutos del límite que causa la pausa; 0 en el modo bloqueo total o sin pausa.
        public final int limitMinutes;
        // Ámbito que causó la pausa: APP (la regla de la app), PHONE (la del móvil) o NONE.
        public final LimitEvaluator.Source scope;
        // Periodo del límite que causa la pausa (1..24 horas); 0 sin pausa.
        public final int periodHours;
        // Hora de vuelta (fin del tramo agotado; P-04: el que vuelve más tarde); 0 sin pausa. En el
        // modo bloqueo total, el fin de la concentración (0 si no se sabe).
        public final long releaseAtMillis;
        // Minutos usados en el tramo del límite que causa la pausa.
        public final int tramoMinutes;
        // Minutos de hoy (desde las 00:00 locales) del ámbito que causa la pausa.
        public final int todayMinutes;
        // Pausas de hoy del ámbito que causa la pausa (incluida la actual).
        public final int pausesToday;
        // Minutos del límite de un día entero de ese mismo ámbito; 0 si no tiene.
        public final int dayLimitMinutes;
        // Decisión libre: milisegundos hasta que se agote el primero de los límites aplicables
        // (para programar el cierre estando dentro); -1 si no hay ningún límite aplicable activo.
        public final long untilExhaustedMillis;
        // Modo bloqueo total: la concentración ya usó su única pausa.
        public final boolean focusPauseSpent;

        private Decision(boolean block, long usedMillis, boolean focusMode, int limitMinutes,
                         LimitEvaluator.Source scope, int periodHours, long releaseAtMillis,
                         int tramoMinutes, int todayMinutes, int pausesToday, int dayLimitMinutes,
                         long untilExhaustedMillis, boolean focusPauseSpent) {
            this.block = block;
            this.usedMillis = usedMillis;
            this.focusMode = focusMode;
            this.limitMinutes = limitMinutes;
            this.scope = scope;
            this.periodHours = periodHours;
            this.releaseAtMillis = releaseAtMillis;
            this.tramoMinutes = tramoMinutes;
            this.todayMinutes = todayMinutes;
            this.pausesToday = pausesToday;
            this.dayLimitMinutes = dayLimitMinutes;
            this.untilExhaustedMillis = untilExhaustedMillis;
            this.focusPauseSpent = focusPauseSpent;
        }

        // La portada de una decisión vale para la otra: mismo motivo, mismo límite y misma hora.
        boolean sameCover(Decision other) {
            return other != null && block == other.block && focusMode == other.focusMode
                    && focusPauseSpent == other.focusPauseSpent && scope == other.scope
                    && limitMinutes == other.limitMinutes && periodHours == other.periodHours
                    && releaseAtMillis == other.releaseAtMillis;
        }

        static Decision free(long untilExhaustedMillis) {
            return new Decision(false, 0L, false, 0, LimitEvaluator.Source.NONE, 0, 0L, 0, 0, 0, 0,
                    untilExhaustedMillis, false);
        }

        static Decision focus(long endsAtMillis, boolean pauseSpent) {
            return new Decision(true, 0L, true, 0, LimitEvaluator.Source.NONE, 0, endsAtMillis, 0, 0, 0,
                    0, -1L, pauseSpent);
        }

        static Decision paused(LimitEvaluator.Source scope, int limitMinutes, int periodHours,
                               long releaseAtMillis, long tramoMillis, long todayMillis,
                               int pausesToday, int dayLimitMinutes) {
            return new Decision(true, tramoMillis, false, limitMinutes, scope, periodHours,
                    releaseAtMillis, (int) (tramoMillis / 60_000L), (int) (todayMillis / 60_000L),
                    pausesToday, dayLimitMinutes, -1L, false);
        }
    }

    // Una fila de limit_pause, sin Room: ámbito (paquete o @phone), límite agotado y su tramo.
    public static final class Pause {
        public final String target;
        public final int minutes;
        public final int periodHours;
        public final long startedAtMillis;
        public final long releaseAtMillis;

        public Pause(String target, int minutes, int periodHours, long startedAtMillis,
                     long releaseAtMillis) {
            this.target = target;
            this.minutes = minutes;
            this.periodHours = periodHours;
            this.startedAtMillis = startedAtMillis;
            this.releaseAtMillis = releaseAtMillis;
        }
    }

    // Almacén de pausas (en la app, limit_pause a través de LimitRulesRepository).
    interface PauseStore {
        // Pausa del ámbito cuya hora de vuelta aún no ha llegado (la que vuelve más tarde), o null.
        Pause current(String target, long nowMillis);

        void record(Pause pause);

        // Pausas del ámbito que empezaron en o después de fromMillis.
        int countSince(String target, long fromMillis);
    }

    // Lo que decide() lee del sistema: el modo bloqueo total, el interruptor general, nuestro
    // paquete, el reloj, el uso y las pausas guardadas. Separado para que BlockDecisionEngineTest
    // pruebe la decisión en la JVM con reloj falso; en la app lo implementa ContextEnv.
    interface Env {
        boolean isFocusBlockActive();

        // Fin de la concentración que bloquea (reloj de pared); 0 si no se sabe.
        default long focusEndsAtMillis() {
            return 0L;
        }

        default boolean isFocusPauseSpent() {
            return false;
        }

        boolean isEnforcementEnabled();

        String ownPackageName();

        LimitClock clock();

        // UNA consulta de uso: una fuente que responde cualquier ventana dentro de
        // [fromMillis, toMillis). El ámbito @phone suma todos los paquetes salvo phoneExempt.
        UsageSource usageSnapshot(long fromMillis, long toMillis, Set<String> phoneExempt);

        PauseStore pauses();
    }

    private final Env env;

    // Reglas por ámbito (paquete o @phone), refrescadas desde el servicio (hilo principal) y leídas
    // en decide() (executor) -> referencias volátiles a mapas/conjuntos que no se mutan.
    // null = aún no han llegado (servicio recién conectado): hasta entonces vale la pausa guardada.
    private volatile Map<String, RuleSpec> rulesByTarget;

    // Paquetes exentos del modo bloqueo total: launcher/home + asistente ∪ apps siempre permitidas
    // del usuario (FocusAllowlist, u10; el servicio lo recalcula cuando la lista cambia).
    private volatile Set<String> focusExemptPackages = Collections.emptySet();
    // Exentos del móvil (P-02, ExemptPackages.phoneExempt): la regla del móvil ni los tapa ni los
    // cuenta. Su regla propia de app sí les aplica (como el límite diario de una app permitida).
    private volatile Set<String> phoneExemptPackages = Collections.emptySet();
    // Lo que no se tapa nunca, ni con una regla propia (ExemptPackages.resolveNeverBlocked): Ajustes,
    // la ventana de desinstalar y el diálogo de permisos.
    private volatile Set<String> neverBlockedPackages = Collections.emptySet();

    // Memoria de la última decisión negativa por paquete: cuándo se tomó y cuánto faltaba para
    // agotar el primer límite. Se olvida al cambiar las reglas.
    private final Map<String, long[]> lastNegative = new ConcurrentHashMap<>();

    // Serializa "¿ya está guardada?" + "guardar" para que dos decisiones a la vez en el pool del
    // executor no dupliquen la fila de la misma pausa.
    private final Object pauseLock = new Object();

    public BlockDecisionEngine(Context context, LimitRulesRepository repository) {
        this(new ContextEnv(context.getApplicationContext(), repository));
    }

    BlockDecisionEngine(Env env) {
        this.env = env;
    }

    // Sustituye las reglas vigentes (LimitRulesRepository.observeAll()).
    public void setRules(List<RuleSpec> rules) {
        Map<String, RuleSpec> map = new HashMap<>();
        if (rules != null) {
            for (RuleSpec rule : rules) map.put(rule.target(), rule);
        }
        this.rulesByTarget = Collections.unmodifiableMap(map);
        lastNegative.clear();
    }

    // Sustituye el conjunto de paquetes exentos del modo bloqueo total (launcher/home/asistente ∪
    // apps siempre permitidas; ver FocusAllowlist.focusExemptPackages). null = ninguno.
    public void setFocusExemptPackages(Set<String> packages) {
        this.focusExemptPackages = packages == null ? Collections.<String>emptySet() : packages;
    }

    // Sustituye los exentos del móvil (ExemptPackages.phoneExempt). null = ninguno.
    public void setPhoneExemptPackages(Set<String> packages) {
        this.phoneExemptPackages = packages == null ? Collections.<String>emptySet() : packages;
        lastNegative.clear();
    }

    // Sustituye lo que no se tapa nunca (ExemptPackages.resolveNeverBlocked). null = nada.
    public void setNeverBlockedPackages(Set<String> packages) {
        this.neverBlockedPackages = packages == null ? Collections.<String>emptySet() : packages;
    }

    public Decision decide(String packageName) {
        if (packageName == null) return Decision.free(-1L);
        // Antes que el modo bloqueo y que cualquier pausa: siempre se puede quitar el permiso o
        // desinstalar.
        if (neverBlockedPackages.contains(packageName)) return Decision.free(-1L);

        // Modo bloqueo total del pomodoro: independiente del interruptor general y de cualquier
        // regla — cubre TODO salvo nuestra propia app y el launcher/home (para que "cerrar -> ir a
        // inicio" siga siendo una salida real) y las apps siempre permitidas. Una app exenta NO
        // sale aquí: sigue a la comprobación de sus límites, así que si agotó uno queda en pausa
        // por el límite (D4, u10).
        if (env.isFocusBlockActive()
                && !env.ownPackageName().equals(packageName)
                && !focusExemptPackages.contains(packageName)) {
            return Decision.focus(env.focusEndsAtMillis(), env.isFocusPauseSpent());
        }

        if (!env.isEnforcementEnabled()) return Decision.free(-1L);
        // Nuestra propia app nunca se tapa por un límite.
        if (env.ownPackageName().equals(packageName)) return Decision.free(-1L);

        LimitClock clock = env.clock();
        long now = clock.nowMillis();
        boolean phoneApplies = !phoneExemptPackages.contains(packageName);

        Map<String, RuleSpec> loaded = rulesByTarget;
        Map<String, RuleSpec> rules = loaded == null ? Collections.<String, RuleSpec>emptyMap() : loaded;
        LimitEvaluator evaluator = new LimitEvaluator(clock);

        // Pausa en curso: manda mientras su regla la siga pidiendo.
        PauseStore pauses = env.pauses();
        Pause appPause = heldPause(evaluator, loaded, packageName, now);
        Pause phonePause = phoneApplies ? heldPause(evaluator, loaded, RuleSpec.PHONE, now) : null;
        boolean stored = appPause != null || phonePause != null;

        // Reglas aplicables: encendidas y con límites.
        RuleSpec appRule = usable(rules.get(packageName));
        RuleSpec phoneRule = phoneApplies ? usable(rules.get(RuleSpec.PHONE)) : null;
        if (!stored && appRule == null && phoneRule == null) return Decision.free(-1L);

        if (!stored) {
            long[] negative = lastNegative.get(packageName);
            if (negative != null) {
                long elapsed = now - negative[0];
                long until = negative[1];
                if (elapsed >= 0 && elapsed < NEGATIVE_TTL_MILLIS && (until < 0 || elapsed < until)) {
                    return Decision.free(until < 0 ? -1L : until - elapsed);
                }
            }
        }

        // La única consulta de uso de esta decisión: el día de hoy hasta ahora.
        ZoneId zone = clock.zone();
        long dayStart = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                .atStartOfDay(zone).toInstant().toEpochMilli();
        UsageSource usage = env.usageSnapshot(dayStart, now, phoneExemptPackages);

        RuleState appState = appRule == null ? null : evaluator.evaluate(appRule, usage.forScope(packageName));
        RuleState phoneState = phoneRule == null ? null : evaluator.evaluate(phoneRule, usage.forScope(RuleSpec.PHONE));

        // Guarda las pausas nuevas (una por ámbito agotado y tramo).
        if (appState != null && appState.isPaused()) recordIfNew(evaluator, loaded, appState, now);
        if (phoneState != null && phoneState.isPaused()) recordIfNew(evaluator, loaded, phoneState, now);

        // Causa: entre las pausas guardadas y las recién evaluadas, la que vuelve más tarde (P-04);
        // con empate, la de la app.
        Cause cause = null;
        cause = later(cause, Cause.of(LimitEvaluator.Source.APP, appState));
        cause = later(cause, Cause.of(LimitEvaluator.Source.APP, appPause, packageName));
        cause = later(cause, Cause.of(LimitEvaluator.Source.PHONE, phoneState));
        cause = later(cause, Cause.of(LimitEvaluator.Source.PHONE, phonePause, RuleSpec.PHONE));

        if (cause == null) {
            long until = untilExhausted(evaluator, now, zone, appState, phoneState);
            lastNegative.put(packageName, new long[]{now, until});
            return Decision.free(until);
        }
        lastNegative.remove(packageName);

        long tramoMillis = cause.state != null
                ? cause.state.usedMillis()
                : usedInTramo(usage, cause.target, cause.periodHours, now, zone);
        long todayMillis = usage.foregroundMillis(cause.target, dayStart, now);
        int pausesToday = pauses.countSince(cause.target, dayStart);
        return Decision.paused(cause.scope, cause.minutes, cause.periodHours, cause.releaseAtMillis,
                tramoMillis, todayMillis, pausesToday, dayLimitOf(rules.get(cause.target)));
    }

    // Minutos del límite de un día entero de la regla, o 0 si no tiene.
    private static int dayLimitOf(RuleSpec rule) {
        if (rule == null) return 0;
        for (LimitSpec l : rule.limits()) if (l.periodHours() >= 24) return l.minutes();
        return 0;
    }

    // Una regla apagada (la del móvil nace apagada) o sin límites no pausa.
    private static RuleSpec usable(RuleSpec rule) {
        return rule != null && rule.enabled() && !rule.limits().isEmpty() ? rule : null;
    }

    // Pausa guardada del ámbito que la regla vigente sostiene, o null.
    private Pause heldPause(LimitEvaluator evaluator, Map<String, RuleSpec> loaded, String target,
                            long now) {
        Pause pause = env.pauses().current(target, now);
        if (pause == null || loaded == null) return pause;
        return evaluator.holdsPause(loaded.get(target), pause.minutes, pause.periodHours) ? pause : null;
    }

    private void recordIfNew(LimitEvaluator evaluator, Map<String, RuleSpec> loaded, RuleState state,
                             long now) {
        LimitState limit = state.pausingLimit();
        String target = state.rule().target();
        long releaseAt = state.releaseAtMillis();
        synchronized (pauseLock) {
            Pause current = heldPause(evaluator, loaded, target, now);
            if (current != null && current.releaseAtMillis >= releaseAt) return;
            env.pauses().record(new Pause(target, limit.limit().minutes(),
                    limit.limit().periodHours(), now, releaseAt));
        }
    }

    // Milisegundos hasta que haya que volver a mirar: agotar el primer límite activo de las reglas
    // aplicables o, si una regla aún no cuenta (fuera de horario o de día), su próximo inicio, lo que
    // llegue antes; -1 si ninguno.
    private static long untilExhausted(LimitEvaluator evaluator, long now, ZoneId zone,
                                       RuleState... states) {
        long best = -1L;
        for (RuleState state : states) {
            if (state == null) continue;
            for (LimitState l : state.limits()) {
                if (l.status() == LimitState.Status.INACTIVO) continue;
                best = min(best, l.remainingMillis());
            }
            RuleSpec rule = state.rule();
            if (!evaluator.isActiveNow(rule)) {
                long start = nextStartMillis(rule, now, zone);
                if (start > now) best = min(best, start - now);
            }
        }
        return best;
    }

    private static long min(long best, long candidate) {
        return best < 0 || candidate < best ? candidate : best;
    }

    // Próximo instante (posterior a now) en que empieza el horario de la regla en un día que cubre;
    // -1 si no hay ninguno en la próxima semana (sin días, o horario vacío).
    private static long nextStartMillis(RuleSpec rule, long now, ZoneId zone) {
        if (rule.startMinute() >= rule.endMinute()) return -1L;
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        for (int i = 0; i <= 7; i++) {
            LocalDate day = today.plusDays(i);
            if (!rule.coversDay(day.getDayOfWeek())) continue;
            long start = day.atStartOfDay().plusMinutes(rule.startMinute()).atZone(zone)
                    .toInstant().toEpochMilli();
            if (start > now) return start;
        }
        return -1L;
    }

    private static long usedInTramo(UsageSource usage, String target, int periodHours, long now,
                                    ZoneId zone) {
        if (!Tramo.isValidPeriod(periodHours)) return 0L;
        Tramo tramo = Tramo.containing(now, zone, periodHours);
        return usage.foregroundMillis(target, tramo.startMillis(), now);
    }

    private static Cause later(Cause a, Cause b) {
        if (a == null) return b;
        if (b == null) return a;
        if (b.releaseAtMillis > a.releaseAtMillis) return b;
        if (b.releaseAtMillis == a.releaseAtMillis && a.scope != LimitEvaluator.Source.APP
                && b.scope == LimitEvaluator.Source.APP) {
            return b;
        }
        return a;
    }

    // Candidato a causa de la pausa: un límite agotado ahora (state) o una pausa guardada.
    private static final class Cause {
        final LimitEvaluator.Source scope;
        final String target;
        final int minutes;
        final int periodHours;
        final long releaseAtMillis;
        final LimitState state;

        private Cause(LimitEvaluator.Source scope, String target, int minutes, int periodHours,
                      long releaseAtMillis, LimitState state) {
            this.scope = scope;
            this.target = target;
            this.minutes = minutes;
            this.periodHours = periodHours;
            this.releaseAtMillis = releaseAtMillis;
            this.state = state;
        }

        static Cause of(LimitEvaluator.Source scope, RuleState ruleState) {
            if (ruleState == null || !ruleState.isPaused()) return null;
            LimitState l = ruleState.pausingLimit();
            LimitSpec spec = l.limit();
            return new Cause(scope, ruleState.rule().target(), spec.minutes(), spec.periodHours(),
                    l.releaseAtMillis(), l);
        }

        static Cause of(LimitEvaluator.Source scope, Pause pause, String target) {
            if (pause == null) return null;
            return new Cause(scope, target, pause.minutes, pause.periodHours,
                    pause.releaseAtMillis, null);
        }
    }

    // Recorrido de intervalos de primer plano de [begin, end) (UsageStatsRepository en la app real).
    interface IntervalWalker {
        void walk(long begin, long end, ForegroundIntervals.Sink sink);
    }

    // Instantanea de uso de [fromMillis, toMillis): una sola consulta. Se recorre desde antes de
    // fromMillis (como RealUsageSource) para no perder la sesion abierta antes de esa hora; los
    // intervalos van sin recortar y IntervalUsage los recorta a [fromMillis, toMillis).
    static UsageSource snapshotFrom(IntervalWalker walker, final String own, ZoneId zone,
                                    long fromMillis, long toMillis, Set<String> phoneExempt) {
        final Map<String, List<long[]>> intervals = new HashMap<>();
        walker.walk(RealUsageSource.walkStart(zone, fromMillis), toMillis, (pkg, start, stop) -> {
            if (own.equals(pkg)) return;
            List<long[]> list = intervals.get(pkg);
            if (list == null) {
                list = new ArrayList<>();
                intervals.put(pkg, list);
            }
            list.add(new long[]{start, stop});
        });
        return new IntervalUsage(intervals, fromMillis, toMillis, phoneExempt);
    }

    // Fuente de uso en memoria: intervalos de primer plano por paquete de UNA consulta, recortados
    // a [fromMillis, toMillis). Responde cualquier ventana sin volver a consultar. @phone suma
    // todos los paquetes salvo los exentos.
    static final class IntervalUsage implements UsageSource {
        private final Map<String, List<long[]>> intervals;
        private final long fromMillis;
        private final long toMillis;
        private final Set<String> phoneExempt;

        IntervalUsage(Map<String, List<long[]>> intervals, long fromMillis, long toMillis,
                      Set<String> phoneExempt) {
            this.intervals = intervals;
            this.fromMillis = fromMillis;
            this.toMillis = toMillis;
            this.phoneExempt = phoneExempt == null ? Collections.<String>emptySet() : phoneExempt;
        }

        @Override
        public long foregroundMillis(String scope, long from, long to) {
            long start = Math.max(from, fromMillis);
            long end = Math.min(to, toMillis);
            if (end <= start) return 0L;
            if (PHONE.equals(scope)) {
                long sum = 0L;
                for (Map.Entry<String, List<long[]>> e : intervals.entrySet()) {
                    if (!phoneExempt.contains(e.getKey())) sum += overlap(e.getValue(), start, end);
                }
                return sum;
            }
            List<long[]> own = intervals.get(scope);
            return own == null ? 0L : overlap(own, start, end);
        }

        private static long overlap(List<long[]> list, long start, long end) {
            long sum = 0L;
            for (long[] i : list) {
                long s = Math.max(i[0], start);
                long e = Math.min(i[1], end);
                if (e > s) sum += e - s;
            }
            return sum;
        }
    }

    // Env de la app: preferencias reales, reloj vigente (LimitClocks, sustituible en debug), uso de
    // UsageStatsRepository (una consulta por instantánea; la fuente sustituida de depuración, si la
    // hay, va antes) y limit_pause por LimitRulesRepository.
    private static final class ContextEnv implements Env {
        private final Context appContext;
        private final UsageStatsRepository usageRepo;
        private final PauseStore pauses;

        ContextEnv(Context appContext, LimitRulesRepository repository) {
            this.appContext = appContext;
            this.usageRepo = new UsageStatsRepository(appContext);
            this.pauses = new RepositoryPauses(repository);
        }

        @Override
        public boolean isFocusBlockActive() {
            return FocusBlockState.isActive(appContext);
        }

        @Override
        public long focusEndsAtMillis() {
            return FocusBlockState.endsAtMillis(appContext);
        }

        @Override
        public boolean isFocusPauseSpent() {
            return FocusBlockState.isPauseSpent(appContext);
        }

        @Override
        public boolean isEnforcementEnabled() {
            return BlockingSettings.isEnforcementEnabled(appContext);
        }

        @Override
        public String ownPackageName() {
            return appContext.getPackageName();
        }

        @Override
        public LimitClock clock() {
            return LimitClocks.current();
        }

        @Override
        public UsageSource usageSnapshot(long fromMillis, long toMillis, Set<String> phoneExempt) {
            UsageSource debug = UsageSources.current(null);
            if (debug != null) return debug;
            return snapshotFrom(usageRepo::forEachForegroundInterval,
                    appContext.getPackageName(), clock().zone(), fromMillis, toMillis, phoneExempt);
        }

        @Override
        public PauseStore pauses() {
            return pauses;
        }
    }

    // limit_pause a través de la única puerta (LimitRulesRepository). Hilo del executor.
    private static final class RepositoryPauses implements PauseStore {
        private final LimitRulesRepository repository;

        RepositoryPauses(LimitRulesRepository repository) {
            this.repository = repository;
        }

        @Override
        public Pause current(String target, long nowMillis) {
            LimitPauseEntity e = repository.currentPause(target, nowMillis);
            return e == null ? null
                    : new Pause(e.target, e.minutes, e.periodHours, e.startedAtMillis, e.releaseAtMillis);
        }

        @Override
        public void record(Pause pause) {
            repository.recordPause(pause.target, pause.minutes, pause.periodHours,
                    pause.startedAtMillis, pause.releaseAtMillis);
            // Las de más de 90 días sobran (solo sirven al recuento de la portada).
            repository.purgeOldPauses(pause.startedAtMillis);
        }

        @Override
        public int countSince(String target, long fromMillis) {
            return repository.pauseCountSince(target, fromMillis);
        }
    }
}
