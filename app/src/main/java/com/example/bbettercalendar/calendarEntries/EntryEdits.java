package com.example.bbettercalendar.calendarEntries;

import androidx.annotation.Nullable;

import com.example.bbettercalendar.popups.RepetitionOptions;
import com.example.bbettercalendar.popups.RepetitionSpec;

import java.util.Arrays;
import java.util.Calendar;

/**
 * Cómo se reescribe una fila que se edita desde {@link AddEventActivity}. Puro (ni BD ni Android):
 * recibe la fila tal y como está en la BD y lo que dice el formulario, y devuelve la fila nueva. Lo
 * que el formulario no enseña (proyecto, serie, hecho, prioridad, etiqueta...) se conserva.
 */
final class EntryEdits {

    /** Lo que el formulario tiene al pulsar «Guardar». */
    static final class Form {
        String title;
        String description;
        Calendar start;
        Calendar end;
        /** La tarea no tenía día y no se le ha elegido uno. */
        boolean undated;
        int durationMinutes;
        /** El usuario ha cambiado la duración (si no, duración y meta de la fila no se tocan). */
        boolean durationTouched;
        long deadlineMillis;
        boolean[] notifications;
        RepetitionSpec repetition = RepetitionSpec.none();
    }

    private EntryEdits() { }

    /** La fila {@code existing} con los cambios del formulario. */
    static CalendarEntry rewrite(CalendarEntry existing, Form form) {
        boolean task = existing.getType() == AddEventActivity.TYPE_TASK;
        CalendarEntry.EventBuilder builder = new CalendarEntry.EventBuilder()
                .setEventId(existing.getId())
                .setEventType(existing.getType())
                .setEventTitle(form.title)
                .setEventDescription(form.description)
                .setEventNotifications(EntryFormRules.mergeNotifications(
                        form.notifications, existing.getNotifications()))
                .setEventProjectId(existing.getProjectId())
                .setEventRepetition(existing.getRepetition())
                .setEventRepetitionInterval(existing.getRepetitionInterval())
                .setEventRepetitionDays(existing.getRepetitionDays())
                .setEventIsTemplate(existing.isTemplate())
                .setEventTemplateId(existing.getTemplateId())
                .setEventIsDone(existing.isDone())
                .setEventHiddenInCalendar(existing.isHiddenInCalendar())
                .setExternalLink(existing.getExternalEventId(), existing.getExternalBeginMillis(),
                        existing.getExternalSyncId(), existing.isExportedToPhone())
                .copyTaskFieldsFrom(existing);
        // Sin día y sin haberle elegido uno: sigue sin día (startMillis 0, fuera del calendario).
        if (!(task && form.undated)) {
            builder.setEventStartDayAndHour(form.start);
            // Una tarea que no tenía día y ahora lo tiene pasa a pintarse en el calendario.
            if (existing.getStartMillis() <= 0L) builder.setEventHiddenInCalendar(false);
        }
        if (task) {
            // Duración sin tocar: la fila conserva la suya y su meta tal cual (una tarea de Inicio
            // tiene meta sin duración; una de proyecto, duración sin meta). Tocada: las dos a la vez.
            builder.setEventDuration(form.durationTouched
                            ? form.durationMinutes * 60_000 : existing.getDuration())
                    .setEventTargetMinutes(form.durationTouched
                            ? form.durationMinutes : existing.getTargetMinutes())
                    .setEventDeadlineMillis(form.deadlineMillis);
        } else {
            builder.setEventEndDayAndHour(form.end)
                    .setEventDuration(existing.getDuration())
                    .setEventTargetMinutes(existing.getTargetMinutes());
        }
        CalendarEntry entry = builder.build();
        entry.setMaterializedUntilMillis(existing.getMaterializedUntilMillis());
        entry.setDismissed(existing.isDismissed());
        entry.setCompletedAtMillis(existing.getCompletedAtMillis());
        return entry;
    }

    /** True si guardar hace nacer una serie: tarea con día, con «Repetir», y fuera de una serie viva. */
    static boolean startsSeries(CalendarEntry existing, @Nullable CalendarEntry oldTemplate, Form form) {
        boolean inLiveSeries = existing.isTemplate() || (oldTemplate != null
                && oldTemplate.isTemplate()
                && oldTemplate.getRepetition() != RepetitionOptions.NONE);
        return existing.getType() == AddEventActivity.TYPE_TASK && !form.undated
                && form.repetition.repeats() && !inLiveSeries;
    }

    /**
     * La plantilla de la serie que nace con {@code first} (la fila editada) como primera ocurrencia.
     * Arranca justo después de ella (marca de agua) y no lleva ni su nota ni su fecha límite.
     */
    static CalendarEntry newTemplate(CalendarEntry first, Form form) {
        RepetitionSpec spec = form.repetition;
        CalendarEntry template = new CalendarEntry.EventBuilder()
                .setEventType(AddEventActivity.TYPE_TASK)
                .setEventTitle(first.getTitle())
                .setEventDescription(first.getDescription())
                .setEventStartDayAndHour((Calendar) form.start.clone())
                .setEventDuration(first.getDuration())
                .setEventTargetMinutes(first.getTargetMinutes())
                .setEventNotifications(Arrays.copyOf(first.getNotifications(),
                        first.getNotifications().length))
                .setEventProjectId(first.getProjectId())
                .copyTaskFieldsFrom(first)
                .setCompletionNote(null)
                .setEventRepetition(spec.repetition)
                .setEventRepetitionInterval(spec.interval)
                .setEventRepetitionDays(spec.daysMask)
                .setEventHiddenInCalendar(spec.hidesFromCalendar())
                .setEventIsTemplate(true)
                .build();
        template.setMaterializedUntilMillis(first.getStartMillis());
        return template;
    }
}
