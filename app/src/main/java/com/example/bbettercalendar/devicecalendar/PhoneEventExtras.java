package com.example.bbettercalendar.devicecalendar;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.calendarEntries.CompletionStamp;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.projects.Callback;
import com.example.bbettercalendar.projects.MainThread;

import java.util.Calendar;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Lo que BBetter anade a un evento del calendario del telefono: proyecto, etiqueta, hecho, nota y los
 * minutos de Focus. Vive en una fila CalendarEntry vinculada a la instancia (evento + inicio), que nace
 * con el primer extra, no al abrir la hoja. El evento del telefono nunca se toca.
 */
@Singleton
public class PhoneEventExtras {

    /** La instancia del telefono a la que se le anaden cosas. */
    public static final class Ref {
        public final long eventId;
        public final long beginMillis;
        public final long endMillis;
        public final String syncId;
        public final String title;
        public final String description;

        public Ref(long eventId, long beginMillis, long endMillis, String syncId, String title,
                   String description) {
            this.eventId = eventId;
            this.beginMillis = beginMillis;
            this.endMillis = endMillis;
            this.syncId = syncId;
            this.title = title;
            this.description = description;
        }
    }

    private interface Change {
        void apply(CalendarEntry entry);
    }

    private final CalendarEntryDAO dao;
    private final PhoneLinks links;
    private final MainThread mainThread;
    private final ExecutorService executor;

    @Inject
    public PhoneEventExtras(CalendarEntryDAO dao, PhoneLinks links, MainThread mainThread,
                            @DbWriteExecutor ExecutorService executor) {
        this.dao = dao;
        this.links = links;
        this.mainThread = mainThread;
        this.executor = executor;
    }

    /** La fila de extras de la instancia (null mientras no tenga ninguno). */
    public LiveData<CalendarEntry> observe(long eventId, long beginMillis) {
        return dao.observePhoneExtras(eventId, beginMillis);
    }

    public void setDone(@NonNull Ref ref, boolean done) {
        change(ref, e -> CompletionStamp.apply(e, done, System.currentTimeMillis()));
    }

    public void setProject(@NonNull Ref ref, int projectId) {
        change(ref, e -> e.setProjectId(projectId));
    }

    public void setTag(@NonNull Ref ref, int tagId) {
        change(ref, e -> e.setTagId(tagId));
    }

    /** El texto vacio quita la nota. */
    public void setNote(@NonNull Ref ref, String text) {
        String trimmed = text == null ? "" : text.trim();
        change(ref, e -> e.setCompletionNote(trimmed.isEmpty() ? null : trimmed));
    }

    /** Para enfocar desde el evento: {@code callback} recibe la fila (creada si hacia falta) en el hilo principal. */
    public void ensure(@NonNull Ref ref, @NonNull Callback<CalendarEntry> callback) {
        executor.execute(() -> {
            CalendarEntry entry = findOrCreate(ref);
            mainThread.post(() -> callback.onResult(entry));
        });
    }

    private void change(Ref ref, Change change) {
        executor.execute(() -> {
            CalendarEntry entry = findOrCreate(ref);
            change.apply(entry);
            dao.update(entry);
        });
    }

    private CalendarEntry findOrCreate(Ref ref) {
        links.ensureLocal();
        CalendarEntry existing = dao.findPhoneExtras(ref.eventId, ref.beginMillis);
        if (existing != null) return existing;
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(ref.beginMillis);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(Math.max(ref.beginMillis, ref.endMillis));
        // Sin avisos: de este evento avisa la app de calendario del telefono.
        CalendarEntry entry = new CalendarEntry.EventBuilder()
                .setEventType(AddEventActivity.TYPE_EVENT)
                .setEventTitle(ref.title == null ? "" : ref.title)
                .setEventDescription(ref.description)
                .setEventStartDayAndHour(start)
                .setEventEndDayAndHour(end)
                .setExternalLink(ref.eventId, ref.beginMillis, ref.syncId, false)
                .build();
        entry.setId((int) dao.insert(entry));
        return entry;
    }

    /** La fila lleva algo que el usuario ha puesto (los minutos de Focus van aparte). */
    static boolean hasExtras(CalendarEntry entry) {
        return entry.getProjectId() != 0 || entry.getTagId() != 0 || entry.isDone()
                || entry.getCompletionNote() != null;
    }
}
