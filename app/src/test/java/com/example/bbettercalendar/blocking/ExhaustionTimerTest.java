package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertEquals;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

// Cierre estando dentro de la app (bloqueo F1): ExhaustionTimer con planificador falso y el motor
// de decision real sobre un reloj falso (Europe/Madrid, miercoles 2 de diciembre de 2026). El uso
// de la app que esta delante crece con el reloj, como en el movil, sin ningun cambio de ventana.
public class ExhaustionTimerTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private static final String OWN = "io.github.thaguille.bbettercalendar";
    private static final String LAUNCHER = "com.android.launcher3";
    private static final String VIDEO = "com.google.android.youtube";
    private static final String CHAT = "com.whatsapp";

    private FakeEnv env;
    private BlockDecisionEngine engine;
    private FakeScheduler scheduler;
    private QueueExecutor background;
    private final List<String> covers = new ArrayList<>();
    private final List<BlockDecisionEngine.Decision> coverDecisions = new ArrayList<>();
    private ExhaustionTimer timer;

    private final Map<String, RuleSpec> rules = new HashMap<>();
    private final Set<String> instantBlock = new HashSet<>();

    @Before
    public void setUp() {
        env = new FakeEnv(at(16, 20));
        engine = new BlockDecisionEngine(env);
        engine.setPhoneExemptPackages(new HashSet<>(Arrays.asList(OWN, LAUNCHER)));
        scheduler = new FakeScheduler(env);
        background = new QueueExecutor();
        timer = new ExhaustionTimer(scheduler, background, Runnable::run, engine::decide,
                (pkg, decision) -> {
                    covers.add(pkg);
                    coverDecisions.add(decision);
                });
    }

    @Test
    public void cierreAlAgotar_entraConTresMinutosDeMargenYLaPortadaSePideALosTresMinutos() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));

        enter(VIDEO);

        assertEquals(1, scheduler.pending());
        assertEquals(TimeUnit.MINUTES.toMillis(3), scheduler.nextDelay());

        scheduler.advanceTo(at(16, 22, 59));
        assertTrue(covers.isEmpty());

        scheduler.advanceTo(at(16, 23));
        assertEquals(Arrays.asList(VIDEO), covers);
        BlockDecisionEngine.Decision d = coverDecisions.get(0);
        assertTrue(d.block);
        assertEquals(LimitEvaluator.Source.APP, d.scope);
        assertEquals(at(17, 0), d.releaseAtMillis);
        // Sin cambio de ventana: una sola entrada, y tras pedir la portada no queda nada programado.
        assertEquals(1, enters);
        assertEquals(0, scheduler.pending());
    }

    @Test
    public void cierreAlAgotar_conLaReglaDelMovil() {
        phoneRule(true, new LimitSpec(20, 1));
        env.use(CHAT, at(16, 0), at(16, 15));

        enter(VIDEO);
        assertEquals(TimeUnit.MINUTES.toMillis(5), scheduler.nextDelay());

        scheduler.advanceTo(at(16, 25));

        assertEquals(Arrays.asList(VIDEO), covers);
        assertEquals(LimitEvaluator.Source.PHONE, coverDecisions.get(0).scope);
    }

    @Test
    public void reprogramaSiVaPorDetras_elUsoRealAunNoLlegaYSeVuelveAProgramar() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));
        // El sistema apunta la sesion en curso con un minuto de retraso.
        env.lagMillis = TimeUnit.MINUTES.toMillis(1);

        enter(VIDEO);
        assertEquals(TimeUnit.MINUTES.toMillis(3), scheduler.nextDelay());

        scheduler.advanceTo(at(16, 23));
        // Al dispararse consulta el uso real (19 min): aun no esta agotado -> se reprograma.
        assertTrue(covers.isEmpty());
        assertEquals(1, scheduler.pending());
        assertEquals(TimeUnit.MINUTES.toMillis(1), scheduler.nextDelay());

        scheduler.advanceTo(at(16, 24));
        assertEquals(Arrays.asList(VIDEO), covers);
        assertEquals(1, enters);
    }

    @Test
    public void reprogramaSiVaPorDetras_nuncaConUnRetrasoMenorQueElMinimo() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));
        env.lagMillis = 200L;

        enter(VIDEO);
        scheduler.advanceTo(at(16, 23));

        // Le faltaban 200 ms: el siguiente disparo no baja del minimo (sin bucle apretado).
        assertTrue(covers.isEmpty());
        assertEquals(ExhaustionTimer.MIN_DELAY_MILLIS, scheduler.nextDelay());
        scheduler.advanceTo(at(16, 23) + ExhaustionTimer.MIN_DELAY_MILLIS);
        assertEquals(Arrays.asList(VIDEO), covers);
    }

    @Test
    public void cancelaAlSalir_otraAppDelanteYNoSePidePortada() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));

        enter(VIDEO);
        scheduler.advanceTo(at(16, 21));
        leave();
        enter(LAUNCHER);

        assertEquals(0, scheduler.pending());
        scheduler.advanceTo(at(16, 40));
        assertTrue(covers.isEmpty());
    }

    @Test
    public void cancelaAlSalir_conLaConsultaEnCurso() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));
        background.direct = false;

        enter(VIDEO);
        scheduler.advanceTo(at(16, 23));
        // El disparo mando la consulta al executor; el usuario sale antes de que vuelva.
        assertEquals(1, background.queued());
        leave();
        enter(CHAT);
        background.runAll();

        assertTrue(covers.isEmpty());
        assertEquals(0, scheduler.pending());
    }

    @Test
    public void cancelaAlSalir_unSoloTemporizadorAlCambiarDeVentanaDentroDeLaApp() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));

        enter(VIDEO);
        scheduler.advanceTo(at(16, 21));
        // Otra actividad de la misma app: se cancela el anterior y se programa con lo que queda.
        enter(VIDEO);

        assertEquals(1, scheduler.pending());
        assertEquals(TimeUnit.MINUTES.toMillis(2), scheduler.nextDelay());
        scheduler.advanceTo(at(16, 23));
        assertEquals(Arrays.asList(VIDEO), covers);
    }

    @Test
    public void nadaSinRegla() {
        enter(CHAT);

        assertEquals(0, scheduler.pending());
        scheduler.advanceTo(at(18, 0));
        assertTrue(covers.isEmpty());
    }

    @Test
    public void nadaSinRegla_conElInterruptorAntiguoApagado() {
        // Puente P-01: la regla de la app existe pero no puede pausar.
        rule(VIDEO, false, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));

        enter(VIDEO);

        assertEquals(0, scheduler.pending());
    }

    @Test
    public void nadaSinRegla_siLaReglaSeQuitaMientrasEspera() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));
        enter(VIDEO);

        removeRule(VIDEO);
        scheduler.advanceTo(at(16, 23));

        assertTrue(covers.isEmpty());
        assertEquals(0, scheduler.pending());
    }

    @Test
    public void nadaParaExentas_laReglaDelMovilNoLasCierra() {
        phoneRule(true, new LimitSpec(20, 1));
        env.use(CHAT, at(16, 0), at(16, 15));

        enter(LAUNCHER);
        assertEquals(0, scheduler.pending());
        enter(OWN);
        assertEquals(0, scheduler.pending());

        // La misma regla si programa para una app no exenta.
        enter(VIDEO);
        assertEquals(1, scheduler.pending());
    }

    @Test
    public void nadaSiYaEstaEnPausa() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 20));

        BlockDecisionEngine.Decision d = enter(VIDEO);

        // La portada la pide el servicio con esta misma decision; el temporizador no programa.
        assertTrue(d.block);
        assertEquals(0, scheduler.pending());
        assertTrue(covers.isEmpty());
    }

    @Test
    public void trasPararNoSeProgramaNiSePideNada() {
        rule(VIDEO, true, new LimitSpec(20, 1));
        env.use(VIDEO, at(16, 0), at(16, 17));
        background.direct = false;

        enter(VIDEO);
        scheduler.advanceTo(at(16, 23));
        timer.stop();
        background.runAll();
        assertTrue(covers.isEmpty());

        enter(VIDEO);
        assertEquals(0, scheduler.pending());
        scheduler.advanceTo(at(16, 40));
        assertTrue(covers.isEmpty());
    }

    // ---- ayudas

    private int enters;

    // Lo que hace el servicio con una ventana real: decide y se lo pasa al temporizador.
    private BlockDecisionEngine.Decision enter(String pkg) {
        enters++;
        env.liveSession(pkg);
        BlockDecisionEngine.Decision d = engine.decide(pkg);
        timer.onForeground(pkg, d);
        return d;
    }

    private void leave() {
        env.closeLiveSession();
    }

    private static long at(int hour, int minute) {
        return at(hour, minute, 0);
    }

    private static long at(int hour, int minute, int second) {
        return LocalDateTime.of(2026, 12, 2, hour, minute, second)
                .atZone(MADRID).toInstant().toEpochMilli();
    }

    private void rule(String pkg, boolean instant, LimitSpec... limits) {
        rules.put(pkg, RuleSpec.of(pkg, limits));
        if (instant) instantBlock.add(pkg);
        else instantBlock.remove(pkg);
        publish();
    }

    private void phoneRule(boolean enabled, LimitSpec... limits) {
        rules.put(RuleSpec.PHONE, RuleSpec.of(RuleSpec.PHONE, limits).withEnabled(enabled));
        publish();
    }

    private void removeRule(String pkg) {
        rules.remove(pkg);
        publish();
    }

    private void publish() {
        engine.setRules(new ArrayList<>(rules.values()));
        engine.setInstantBlockPackages(new HashSet<>(instantBlock));
    }

    // Planificador falso: guarda (tarea, instante) y las ejecuta al avanzar el reloj del Env.
    private static final class FakeScheduler implements ExhaustionTimer.Scheduler {
        private final FakeEnv env;
        private final List<Object[]> tasks = new ArrayList<>();

        FakeScheduler(FakeEnv env) {
            this.env = env;
        }

        @Override
        public void schedule(Runnable task, long delayMillis) {
            tasks.add(new Object[]{task, env.now + delayMillis, delayMillis});
        }

        @Override
        public void cancel(Runnable task) {
            tasks.removeIf(t -> t[0] == task);
        }

        int pending() {
            return tasks.size();
        }

        long nextDelay() {
            return (Long) next()[2];
        }

        private Object[] next() {
            Object[] best = null;
            for (Object[] t : tasks) {
                if (best == null || (Long) t[1] < (Long) best[1]) best = t;
            }
            return best;
        }

        void advanceTo(long when) {
            while (true) {
                Object[] t = next();
                if (t == null || (Long) t[1] > when) break;
                tasks.remove(t);
                env.now = (Long) t[1];
                ((Runnable) t[0]).run();
            }
            env.now = when;
        }
    }

    // Executor de segundo plano: directo, o en cola para simular una consulta que tarda.
    private static final class QueueExecutor implements Executor {
        boolean direct = true;
        private final Deque<Runnable> queue = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            if (direct) command.run();
            else queue.add(command);
        }

        int queued() {
            return queue.size();
        }

        void runAll() {
            while (!queue.isEmpty()) queue.poll().run();
        }
    }

    private static final class FakeEnv implements BlockDecisionEngine.Env {
        long now;
        long lagMillis;
        private final Map<String, List<long[]>> intervals = new HashMap<>();
        private String livePackage;
        private long liveStart;
        private final FakePauses pauses = new FakePauses();
        private final LimitClock clock = new LimitClock() {
            @Override
            public long nowMillis() {
                return now;
            }

            @Override
            public ZoneId zone() {
                return MADRID;
            }
        };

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

        // La app que pasa a estar delante empieza a sumar uso desde ahora.
        void liveSession(String pkg) {
            closeLiveSession();
            livePackage = pkg;
            liveStart = now;
        }

        void closeLiveSession() {
            if (livePackage != null && now > liveStart) use(livePackage, liveStart, now);
            livePackage = null;
        }

        @Override
        public boolean isFocusBlockActive() {
            return false;
        }

        @Override
        public boolean isEnforcementEnabled() {
            return true;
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
            Map<String, List<long[]>> copy = new HashMap<>();
            for (Map.Entry<String, List<long[]>> e : intervals.entrySet()) {
                copy.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
            long liveEnd = now - lagMillis;
            if (livePackage != null && liveEnd > liveStart) {
                List<long[]> list = copy.get(livePackage);
                if (list == null) {
                    list = new ArrayList<>();
                    copy.put(livePackage, list);
                }
                list.add(new long[]{liveStart, liveEnd});
            }
            return new BlockDecisionEngine.IntervalUsage(copy, fromMillis, toMillis, phoneExempt);
        }

        @Override
        public BlockDecisionEngine.PauseStore pauses() {
            return pauses;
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
}
