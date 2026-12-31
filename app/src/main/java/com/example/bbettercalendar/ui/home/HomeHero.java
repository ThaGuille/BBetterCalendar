package com.example.bbettercalendar.ui.home;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.ui.focus.FocusUiState;

import java.util.List;

/**
 * Qué enseña el bloque principal de Inicio y, por tanto, qué empieza su botón: siempre lo que se lee encima. Puro.
 */
final class HomeHero {

    enum Kind {
        /** Hay una sesión: el botón vuelve a Focus. */
        LIVE,
        /** Una tarea sin hacer de Inicio: el botón la empieza. */
        TASK,
        /** El temporizador ya es de algo que no está en Inicio, o hay un ciclo a medias: el botón sigue con eso. */
        RESUME,
        /** Nada que empezar: una sesión suelta. */
        FREE
    }

    private static final long MINUTE_MILLIS = 60_000L;

    @NonNull final Kind kind;
    /** Solo con {@link Kind#TASK}. */
    @Nullable final CalendarEntry task;
    /** La tarea es de las atrasadas. */
    final boolean overdue;

    private HomeHero(@NonNull Kind kind, @Nullable CalendarEntry task, boolean overdue) {
        this.kind = kind;
        this.task = task;
        this.overdue = overdue;
    }

    /**
     * @param chosenId la tarea que la persona ha puesto la siguiente tocando su fila; 0 = ninguna
     * @param boundId  la tarea a la que está atado el temporizador ({@link FocusTarget}); 0 = ninguna
     */
    @NonNull
    static HomeHero of(@NonNull FocusUiState ui, int chosenId, int boundId, @Nullable List<CalendarEntry> today,
                       @Nullable List<CalendarEntry> overdue) {
        if (ui.isSessionActive()) return new HomeHero(Kind.LIVE, null, false);
        HomeHero chosen = pending(chosenId, today, overdue);
        boolean waiting = isRoundWaiting(ui, boundId) && (ui.isCycleWaiting() || !isDone(boundId, today));
        // La tarea elegida no tapa su propia ronda a medias: empezarla de nuevo perdería la cuenta.
        if (chosen != null && !(waiting && chosenId == boundId)) return chosen;
        if (waiting) return new HomeHero(Kind.RESUME, null, false);
        if (boundId != 0 && !isDone(boundId, today)) {
            HomeHero bound = pending(boundId, today, overdue);
            return bound != null ? bound : new HomeHero(Kind.RESUME, null, false);
        }
        if (today != null) {
            for (CalendarEntry entry : today) {
                if (!entry.isDone() && entry.getTitle() != null && !entry.getTitle().isEmpty()) {
                    return new HomeHero(Kind.TASK, entry, false);
                }
            }
        }
        return new HomeHero(Kind.FREE, null, false);
    }

    /**
     * Parado entre dos rondas: un ciclo, o el plan de la tarea atada con algún bloque ya hecho (sin auto-ciclo).
     * Del plan se mira el bloque que toca y no las rondas contadas, que guardar los ajustes pone a cero.
     */
    static boolean isRoundWaiting(@NonNull FocusUiState ui, int boundId) {
        return ui.isCycleWaiting()
                || (boundId != 0 && ui.isIdle() && ui.isTaskPlan() && ui.getCurrentCycle() > 1);
    }

    /** Minutos de lo que correría el botón con el temporizador parado, sin bajar de 1. */
    static int minutesOf(@NonNull FocusUiState ui) {
        return (int) Math.max(1L, (ui.getRemainingMillis() + MINUTE_MILLIS - 1) / MINUTE_MILLIS);
    }

    @Nullable
    private static HomeHero pending(int id, @Nullable List<CalendarEntry> today,
                                    @Nullable List<CalendarEntry> overdue) {
        CalendarEntry entry = find(id, today);
        if (entry != null) return entry.isDone() ? null : new HomeHero(Kind.TASK, entry, false);
        entry = find(id, overdue);
        return entry == null || entry.isDone() ? null : new HomeHero(Kind.TASK, entry, true);
    }

    private static boolean isDone(int id, @Nullable List<CalendarEntry> today) {
        CalendarEntry entry = find(id, today);
        return entry != null && entry.isDone();
    }

    @Nullable
    private static CalendarEntry find(int id, @Nullable List<CalendarEntry> tasks) {
        if (id == 0 || tasks == null) return null;
        for (CalendarEntry entry : tasks) {
            if (entry.getId() == id) return entry;
        }
        return null;
    }
}
