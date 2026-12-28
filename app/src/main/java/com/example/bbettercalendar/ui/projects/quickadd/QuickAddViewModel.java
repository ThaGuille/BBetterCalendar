package com.example.bbettercalendar.ui.projects.quickadd;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.projects.Callback;
import com.example.bbettercalendar.projects.ProjectSection;
import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.configuration.ConfigurationManager;
import com.example.bbettercalendar.projects.ProjectTasksRepository;
import com.example.bbettercalendar.projects.domain.SectionRef;
import com.example.bbettercalendar.projects.domain.TaskDraft;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/**
 * State of the quick-add box (rediseno-proyectos u8): the {@link TaskDraft} being written (it survives a
 * rotation) and the sections of the project. Saving goes through {@link ProjectTasksRepository#saveDraft}.
 */
@HiltViewModel
public class QuickAddViewModel extends ViewModel {

    private final ProjectTasksRepository tasksRepository;
    private final ConfigurationManager configuration;

    private TaskDraft draft;
    private boolean sending;
    private int projectId;
    private LiveData<List<SectionRef>> sections;

    @Inject
    public QuickAddViewModel(ProjectTasksRepository tasksRepository, ConfigurationManager configuration) {
        this.tasksRepository = tasksRepository;
        this.configuration = configuration;
    }

    /** First call creates the draft for the project and section; later calls (a rotation) change nothing. */
    public void init(int projectId, int sectionId) {
        if (draft != null) return;
        this.projectId = projectId;
        draft = new TaskDraft(startOfToday());
        draft.projectId = projectId;
        draft.sectionId = sectionId;

        sections = Transformations.map(tasksRepository.observeBoard(projectId), board -> {
            List<SectionRef> out = new ArrayList<>();
            if (board != null) {
                for (ProjectSection s : board.sections) out.add(new SectionRef(s.id, s.name, s.position));
            }
            return out;
        });
    }

    @NonNull
    public TaskDraft getDraft() {
        return draft;
    }

    /** Length of a pomodoro in the timer settings, in minutes. */
    public int getPomodoroMinutes() {
        Configuration current = configuration.getConfiguration();
        int minutes = current == null ? 0 : current.getHomeTimerTime() / 60_000;
        return minutes > 0 ? minutes : TaskDraft.POMODORO_DEFAULT_MINUTES;
    }

    public int getProjectId() {
        return projectId;
    }

    public LiveData<List<SectionRef>> getSections() {
        return sections;
    }

    /** The sections loaded so far; empty before the first load. */
    @NonNull
    public List<SectionRef> getSectionList() {
        List<SectionRef> list = sections == null ? null : sections.getValue();
        return list == null ? Collections.<SectionRef>emptyList() : list;
    }

    /** The section of the draft; the first one when it has none (saveDraft puts the task there). */
    @Nullable
    public SectionRef currentSection() {
        List<SectionRef> list = getSectionList();
        for (SectionRef s : list) {
            if (s.id == draft.sectionId) return s;
        }
        return list.isEmpty() ? null : list.get(0);
    }

    /** True the first time it is called after {@link #init}; false once a save is under way (no double send). */
    public boolean beginSend() {
        if (sending) return false;
        sending = true;
        return true;
    }

    /** Saves the draft; {@code callback} gets the new task id on the main thread. */
    public void save(@Nullable Callback<Integer> callback) {
        tasksRepository.saveDraft(draft, callback);
    }

    static long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
