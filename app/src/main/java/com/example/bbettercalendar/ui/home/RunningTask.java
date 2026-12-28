package com.example.bbettercalendar.ui.home;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.PomodoroLock;
import com.example.bbettercalendar.ui.focus.FocusUiState;

import java.util.ArrayList;
import java.util.List;

/**
 * La tarea ligada al pomodoro vivo, tal como la enseña la lista de Inicio: en marcha, en pausa o en el
 * descanso, y lo que lleva del bloque actual (la base solo lo sabe cuando el bloque acaba). Puro.
 */
public final class RunningTask {

    public enum Phase { RUNNING, PAUSED, REST }

    private static final long MINUTE_MILLIS = 60_000L;
    private static final long REDRAW_MILLIS = 5_000L; // divide al minuto: el cambio de minuto siempre se ve

    public final int entryId;
    @NonNull public final Phase phase;
    /** Tiempo enfocado del bloque actual; 0 en el descanso (ese bloque ya está guardado). */
    private final long blockMillis;

    private RunningTask(int entryId, @NonNull Phase phase, long blockMillis) {
        this.entryId = entryId;
        this.phase = phase;
        this.blockMillis = blockMillis;
    }

    /** null si no hay sesión viva o no es de ninguna tarea ({@code boundEntryId} 0). */
    @Nullable
    public static RunningTask of(@Nullable FocusUiState ui, int boundEntryId) {
        if (ui == null || boundEntryId == 0 || !ui.isSessionActive()) return null;
        if (ui.isRest()) return new RunningTask(boundEntryId, Phase.REST, 0L);
        return new RunningTask(boundEntryId, ui.isPaused() ? Phase.PAUSED : Phase.RUNNING,
                Math.max(0L, ui.getCountdownMillis() - ui.getRemainingMillis()));
    }

    /** Minutos enteros que lleva la tarea: los guardados más los del bloque actual. */
    public int minutes(int attributedMinutes) {
        return attributedMinutes + (int) (blockMillis / MINUTE_MILLIS);
    }

    /** Minutos que faltan para la meta contando el bloque actual; al menos 1, porque aún está en marcha. */
    public int missingMinutes(int attributedMinutes, int targetMinutes) {
        return Math.max(1, PomodoroLock.missingMinutes(targetMinutes, minutes(attributedMinutes)));
    }

    /** Lo mismo sobre la meta, 0..1, sin redondear a minutos. */
    public float progress(int attributedMinutes, int targetMinutes) {
        if (targetMinutes <= 0) return 0f;
        float done = attributedMinutes + blockMillis / (float) MINUTE_MILLIS;
        return Math.max(0f, Math.min(1f, done / targetMinutes));
    }

    /** Misma tarea y misma fase: solo ha pasado el tiempo. */
    public boolean sameRow(@Nullable RunningTask other) {
        return other != null && other.entryId == entryId && other.phase == phase;
    }

    /** Además {@link #sameRow}: tampoco ha pasado tiempo como para que se note en el anillo (5 s). */
    public boolean looksLike(@Nullable RunningTask other) {
        return sameRow(other) && other.blockMillis / REDRAW_MILLIS == blockMillis / REDRAW_MILLIS;
    }

    /** La lista con la tarea {@code entryId} la primera; el resto conserva su orden. */
    @NonNull
    static List<CalendarEntry> first(@NonNull List<CalendarEntry> tasks, int entryId) {
        List<CalendarEntry> out = new ArrayList<>(tasks);
        for (int i = 1; i < out.size(); i++) {
            if (out.get(i).getId() == entryId) {
                out.add(0, out.remove(i));
                break;
            }
        }
        return out;
    }
}
