package com.example.bbettercalendar.ui.calendar.domain;

import android.content.Context;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * Fechas límite de TAREA como {@link CalendarItem} de tipo DEADLINE, para pintarlas en el calendario
 * junto a las entregas de proyecto (misma bandera, misma fila ember). Igual que estas, no hay filas
 * espejo: el item sale de la propia tarea ({@code CalendarEntry.deadlineMillis}, DB v18) y es de
 * longitud cero en el instante de la fecha límite.
 *
 * <p><b>El id es el de la tarea, positivo.</b> Así se distinguen las dos entregas sin añadir un tipo:
 * DEADLINE con id negativo = proyecto ({@link ProjectDeadlineItemMapper}); DEADLINE con id positivo =
 * tarea. {@link #entryIdOf} lo descodifica.
 */
public final class TaskDeadlineItemMapper {

    private TaskDeadlineItemMapper() {}

    /** Variante sin Context (color ya resuelto), pura. Null si la tarea no tiene fecha límite. */
    static CalendarItem toItem(CalendarEntry task, int colorArgb) {
        if (task == null || task.getDeadlineMillis() <= 0L || task.getId() <= 0) return null;
        long at = task.getDeadlineMillis();
        return new CalendarItem(task.getId(), task.getTitle() != null ? task.getTitle() : "",
                task.getDescription(), at, at, colorArgb, CalendarItem.Type.DEADLINE);
    }

    public static List<CalendarItem> toItems(List<CalendarEntry> tasks, Context ctx) {
        List<CalendarItem> out = new ArrayList<>();
        if (tasks == null) return out;
        int color = ColorResolver.colorFor(CalendarItem.Type.DEADLINE, ctx);
        for (CalendarEntry task : tasks) {
            CalendarItem item = toItem(task, color);
            if (item != null) out.add(item);
        }
        return out;
    }

    /** True para la entrega de una tarea (no la de un proyecto). */
    public static boolean isTaskDeadline(CalendarItem item) {
        return item != null && item.getType() == CalendarItem.Type.DEADLINE && item.getId() > 0;
    }

    /**
     * El id de la fila de calendarEntry que hay detrás de un item: el suyo si es una entrada propia
     * o la entrega de una tarea; 0 si es la entrega de un proyecto (id negativo) o un evento del
     * móvil (no tiene fila).
     */
    public static int entryIdOf(CalendarItem item) {
        if (item == null || item.getDevice() != null) return 0;
        return Math.max(0, item.getId());
    }
}
