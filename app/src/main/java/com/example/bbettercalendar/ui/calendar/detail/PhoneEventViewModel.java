package com.example.bbettercalendar.ui.calendar.detail;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.devicecalendar.PhoneEventExtras;
import com.example.bbettercalendar.projects.Callback;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.projects.Tag;
import com.example.bbettercalendar.projects.TagRepository;
import com.example.bbettercalendar.stats.AttributedMinutes;
import com.example.bbettercalendar.stats.FocusEventDAO;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/**
 * Lo que BBetter le anade a un evento del calendario del movil, para {@link CalendarItemSheet}: sus
 * extras (proyecto, etiqueta, hecho, nota), los minutos de Focus y las listas para elegir. Todo llega
 * por LiveData de Room (las lambdas solo componen valores ya leidos) y se escribe con
 * {@link PhoneEventExtras}.
 */
@HiltViewModel
public class PhoneEventViewModel extends ViewModel {

    /** Lo que pinta la hoja; los campos vacios son «sin nada». */
    public static final class Extras {
        public final boolean done;
        public final int focusMinutes;
        @Nullable public final Project project;
        @Nullable public final Tag tag;
        @NonNull public final String note;
        /** Proyectos activos (y el del evento, aunque ya este completado) y etiquetas, para elegir. */
        @NonNull public final List<Project> projects;
        @NonNull public final List<Tag> tags;

        Extras(boolean done, int focusMinutes, @Nullable Project project, @Nullable Tag tag,
               @NonNull String note, @NonNull List<Project> projects, @NonNull List<Tag> tags) {
            this.done = done;
            this.focusMinutes = focusMinutes;
            this.project = project;
            this.tag = tag;
            this.note = note;
            this.projects = projects;
            this.tags = tags;
        }
    }

    private final PhoneEventExtras extras;
    private final ProjectDAO projectDao;
    private final TagRepository tagRepository;
    private final FocusEventDAO focusEventDao;
    private MediatorLiveData<Extras> state;

    @Inject
    public PhoneEventViewModel(PhoneEventExtras extras, ProjectDAO projectDao,
                               TagRepository tagRepository, FocusEventDAO focusEventDao) {
        this.extras = extras;
        this.projectDao = projectDao;
        this.tagRepository = tagRepository;
        this.focusEventDao = focusEventDao;
    }

    /** Los extras vivos de la instancia (la primera llamada la fija). */
    public LiveData<Extras> observe(long eventId, long beginMillis) {
        if (state != null) return state;
        LiveData<CalendarEntry> entry = extras.observe(eventId, beginMillis);
        LiveData<List<Project>> projects = projectDao.observeAll();
        LiveData<List<Tag>> tags = tagRepository.observe(Tag.KIND_TAG);
        LiveData<List<AttributedMinutes>> minutes = focusEventDao.observeAttributedMinutesByEntry();
        MediatorLiveData<Extras> out = new MediatorLiveData<>();
        Runnable compose = () -> {
            if (projects.getValue() == null || tags.getValue() == null || minutes.getValue() == null) return;
            out.setValue(compose(entry.getValue(), projects.getValue(), tags.getValue(), minutes.getValue()));
        };
        out.addSource(entry, v -> compose.run());
        out.addSource(projects, v -> compose.run());
        out.addSource(tags, v -> compose.run());
        out.addSource(minutes, v -> compose.run());
        state = out;
        return out;
    }

    static Extras compose(@Nullable CalendarEntry entry, List<Project> projects, List<Tag> tags,
                          List<AttributedMinutes> minutes) {
        int projectId = entry == null ? 0 : entry.getProjectId();
        int tagId = entry == null ? 0 : entry.getTagId();
        Project project = null;
        List<Project> selectable = new ArrayList<>();
        for (Project p : projects) {
            if (p.id == projectId) project = p;
            if (p.status == Project.STATUS_ACTIVE || p.id == projectId) selectable.add(p);
        }
        Tag tag = null;
        for (Tag t : tags) {
            if (t.id == tagId) tag = t;
        }
        int focused = 0;
        if (entry != null) {
            for (AttributedMinutes m : minutes) {
                if (m.entryId == entry.getId()) focused = m.minutes;
            }
        }
        String note = entry == null || entry.getCompletionNote() == null ? "" : entry.getCompletionNote();
        return new Extras(entry != null && entry.isDone(), focused, project, tag, note, selectable, tags);
    }

    public void setDone(PhoneEventExtras.Ref ref, boolean done) {
        extras.setDone(ref, done);
    }

    public void setProject(PhoneEventExtras.Ref ref, int projectId) {
        extras.setProject(ref, projectId);
    }

    public void setTag(PhoneEventExtras.Ref ref, int tagId) {
        extras.setTag(ref, tagId);
    }

    public void setNote(PhoneEventExtras.Ref ref, String note) {
        extras.setNote(ref, note);
    }

    /**
     * Prepara una sesion de Focus ligada al evento. Sin meta: es una concentracion de la duracion
     * configurada y no marca el evento como hecho; los minutos se suman a el (y a su proyecto).
     */
    public void prepareFocus(PhoneEventExtras.Ref ref, @NonNull Callback<TaskFocusRequest> callback) {
        Extras now = state == null ? null : state.getValue();
        Project project = now == null ? null : now.project;
        int focused = now == null ? 0 : now.focusMinutes;
        extras.ensure(ref, entry -> callback.onResult(new TaskFocusRequest(entry.getId(), ref.title, 0,
                focused, false, project == null ? 0 : project.id, project == null ? null : project.name,
                project == null ? null : project.iconKey, project == null ? 0 : project.colorIndex)));
    }
}
