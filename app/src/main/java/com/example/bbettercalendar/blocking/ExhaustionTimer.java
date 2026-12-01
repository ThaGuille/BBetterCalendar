package com.example.bbettercalendar.blocking;

import java.util.concurrent.Executor;

// Cierre estando dentro de la app (bloqueo F1, parte 5). Java puro: decide cuando programar,
// reprogramar y cancelar UN unico temporizador para la app que esta delante.
//
//  - onForeground(paquete, decision): el servicio lo llama con cada ventana real (ya pasada por
//    isNoise e isActivityWindow) y la decision que acaba de tomar el motor. Cancela lo que hubiera
//    y, si la decision es libre con un limite aplicable activo, programa el disparo para el
//    instante previsto de agotamiento (Decision.untilExhaustedMillis).
//  - Al dispararse NO se fia de la prevision: vuelve a consultar el uso real (decider, en el
//    executor de segundo plano) y, de vuelta en el hilo principal, si el paquete sigue delante:
//    agotado -> pide la portada (listener); aun no -> reprograma con lo que falte.
//  - stop(): cancela y deja de programar o pedir nada (teardown del servicio).
//
// Hilos: todos los metodos publicos y las tareas del planificador corren en el hilo principal (el
// Handler del servicio); solo la consulta del disparo va al executor de segundo plano y su
// resultado vuelve por el executor principal. El estado (paquete delante, generacion, parado) solo
// se toca en el hilo principal; la generacion descarta una consulta que vuelve cuando el usuario ya
// cambio de ventana o el servicio ya se paro.
public final class ExhaustionTimer {

    // Retraso minimo entre disparos: si el uso real va unos milisegundos por detras, no se entra en
    // un bucle apretado de consultas (UsageStatsRepository es caro).
    public static final long MIN_DELAY_MILLIS = 1_000L;

    // Planificador de un disparo diferido (en la app, Handler.postDelayed / removeCallbacks).
    public interface Scheduler {
        void schedule(Runnable task, long delayMillis);

        void cancel(Runnable task);
    }

    // Consulta del uso real al dispararse (en la app, BlockDecisionEngine.decide).
    public interface Decider {
        BlockDecisionEngine.Decision decide(String packageName);
    }

    // Peticion de portada para el paquete que sigue delante y ha agotado su limite.
    public interface Listener {
        void onExhausted(String packageName, BlockDecisionEngine.Decision decision);
    }

    private final Scheduler scheduler;
    private final Executor background;
    private final Executor main;
    private final Decider decider;
    private final Listener listener;

    // Una sola instancia: hay como mucho un disparo pendiente y cancel() lo quita por identidad.
    private final Runnable fireTask = this::fire;

    private String foreground;
    private long generation;
    private boolean pending;
    private boolean stopped;

    public ExhaustionTimer(Scheduler scheduler, Executor background, Executor main,
                           Decider decider, Listener listener) {
        this.scheduler = scheduler;
        this.background = background;
        this.main = main;
        this.decider = decider;
        this.listener = listener;
    }

    // Una ventana real de packageName pasa a estar delante con esta decision del motor.
    public void onForeground(String packageName, BlockDecisionEngine.Decision decision) {
        if (stopped) return;
        cancelPending();
        generation++;
        foreground = packageName;
        if (packageName == null || decision == null || decision.block) return;
        if (decision.untilExhaustedMillis >= 0) schedule(decision.untilExhaustedMillis);
    }

    // Teardown del servicio: nada pendiente y nada nuevo a partir de aqui.
    public void stop() {
        stopped = true;
        cancelPending();
        generation++;
        foreground = null;
    }

    private void schedule(long delayMillis) {
        pending = true;
        scheduler.schedule(fireTask, Math.max(MIN_DELAY_MILLIS, delayMillis));
    }

    private void cancelPending() {
        if (pending) {
            scheduler.cancel(fireTask);
            pending = false;
        }
    }

    private void fire() {
        pending = false;
        if (stopped || foreground == null) return;
        final long gen = generation;
        final String pkg = foreground;
        background.execute(() -> {
            final BlockDecisionEngine.Decision decision = decider.decide(pkg);
            main.execute(() -> onChecked(gen, pkg, decision));
        });
    }

    private void onChecked(long gen, String pkg, BlockDecisionEngine.Decision decision) {
        // El usuario cambio de ventana (o el servicio se paro) mientras se consultaba: nada.
        if (stopped || gen != generation || !pkg.equals(foreground) || decision == null) return;
        if (decision.block) {
            listener.onExhausted(pkg, decision);
        } else if (decision.untilExhaustedMillis >= 0) {
            cancelPending();
            schedule(decision.untilExhaustedMillis);
        }
    }
}
