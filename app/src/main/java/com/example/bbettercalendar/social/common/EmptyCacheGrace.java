package com.example.bbettercalendar.social.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.Executor;

/**
 * Cuánto se espera al servidor cuando la caché de Firestore no sabe la respuesta (U6.1): sin red, el listener solo da una
 * lista vacía de la caché y el servidor no llega nunca, así que la pantalla se quedaría en «cargando». Pasados
 * {@link #GRACE_MS} corre lo que se pidió con {@link #start}; {@link #cancel} lo anula cuando llega la respuesta.
 *
 * <p>Se usa siempre desde el {@link SerialExecutor} de quien lo crea, y ahí corre también la tarea: una anulada no corre
 * aunque su temporizador ya hubiera saltado.
 */
public final class EmptyCacheGrace {

    public static final long GRACE_MS = 3_000L;

    private final Executor serial;
    private final Scheduler scheduler;
    private long generation;
    private boolean waiting;
    @Nullable
    private Scheduler.Cancellable timer;

    public EmptyCacheGrace(@NonNull Executor serial, @NonNull Scheduler scheduler) {
        this.serial = serial;
        this.scheduler = scheduler;
    }

    /** Empieza a contar; si ya contaba, sigue con la cuenta de antes. */
    public void start(@NonNull Runnable onExpired) {
        if (waiting) {
            return;
        }
        waiting = true;
        long mine = ++generation;
        timer = scheduler.schedule(GRACE_MS, () -> serial.execute(() -> {
            if (waiting && mine == generation) {
                waiting = false;
                timer = null;
                onExpired.run();
            }
        }));
    }

    public void cancel() {
        waiting = false;
        generation++;
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }
}
