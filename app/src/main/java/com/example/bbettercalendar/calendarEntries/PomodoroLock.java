package com.example.bbettercalendar.calendarEntries;

import androidx.annotation.NonNull;

/**
 * La regla de las tareas «solo con Pomodoro» ({@link CalendarEntry#isPomodoroOnly()}): mientras no
 * lleguen a su meta de minutos no se marcan hechas a mano. La preguntan la casilla (Inicio, Proyectos,
 * hoja del Calendario), el editor, el aviso «Hecho» y las subtareas; quien escribe la vuelve a
 * comprobar sobre la fila releída.
 *
 * <p>Desmarcar siempre se puede, y con la meta ya cumplida la casilla vuelve a servir: así una tarea
 * desmarcada tras completarse no se queda sin salida. Puro: sin Android ni BD.
 */
public final class PomodoroLock {

    private PomodoroLock() { }

    /** True si la tarea no se puede marcar hecha a mano. */
    public static boolean isLocked(boolean pomodoroOnly, int targetMinutes, int attributedMinutes, boolean done) {
        return pomodoroOnly && !done && missingMinutes(targetMinutes, attributedMinutes) > 0;
    }

    /** Como arriba; {@code attributedMinutes} = los minutos de Focus ya registrados en la tarea. */
    public static boolean isLocked(@NonNull CalendarEntry entry, int attributedMinutes) {
        return isLocked(entry.isPomodoroOnly(), entry.getTargetMinutes(), attributedMinutes, entry.isDone());
    }

    /** Minutos que faltan para la meta; 0 si está cumplida o no hay meta. */
    public static int missingMinutes(int targetMinutes, int attributedMinutes) {
        return Math.max(0, targetMinutes - Math.max(0, attributedMinutes));
    }
}
