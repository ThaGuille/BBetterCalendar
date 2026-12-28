package com.example.bbettercalendar.projects;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.InMemoryEntries;
import com.example.bbettercalendar.calendarEntries.RecurrenceMaterializer;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarWriter;
import com.example.bbettercalendar.notifications.event.EventReminderScheduler;
import com.example.bbettercalendar.projects.domain.DateChoices;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.stats.FocusEventDAO;

import org.junit.Before;
import org.junit.Test;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/** pomodoro-obligatorio: ningún camino del repositorio completa a mano una tarea a la que le faltan minutos. */
public class PomodoroOnlyTaskTest {

    private InMemoryEntries table;
    private TaskSubtaskDAO subtaskDao;
    private FocusEventDAO focusDao;
    private ProjectTasksRepository repo;

    @Before
    public void setUp() {
        table = new InMemoryEntries();
        table.statusOf = id -> Project.STATUS_ACTIVE;
        subtaskDao = mock(TaskSubtaskDAO.class);
        focusDao = mock(FocusEventDAO.class);
        EventReminderScheduler reminders = mock(EventReminderScheduler.class);
        TaskStartAlarm startAlarm = mock(TaskStartAlarm.class);
        repo = new ProjectTasksRepository(table.dao, mock(ProjectSectionDAO.class), subtaskDao, focusDao,
                new TaskAlarms(reminders, startAlarm, table.dao),
                new RecurrenceMaterializer(table.dao, reminders, startAlarm), Runnable::run, Runnable::run,
                mock(DeviceCalendarWriter.class), new DirectExecutor());
    }

    private static TaskDraft draft() {
        TaskDraft d = new TaskDraft(DateChoices.startOfToday(System.currentTimeMillis(), ZoneId.systemDefault()));
        d.projectId = 3;
        d.sectionId = 12;
        d.title = "Estudiar";
        d.setDurationMinutes(25);
        d.setPomodoroOnly(true);
        return d;
    }

    private int saved() {
        int[] id = {0};
        repo.saveDraft(draft(), value -> id[0] = value);
        return id[0];
    }

    @Test
    public void theDraftIsStoredWithItsGoal() {
        CalendarEntry row = table.rows.get(saved());
        assertTrue(row.isPomodoroOnly());
        assertEquals(25, row.getTargetMinutes());
        assertEquals(AddEventActivity.TYPE_TASK, row.getType());
    }

    @Test
    public void theCheckDoesNothingUntilTheGoalIsReached() {
        int id = saved();
        when(focusDao.sumAttributedMinutes(id)).thenReturn(24);
        repo.setDone(id, true);
        assertFalse(table.rows.get(id).isDone());
        verify(subtaskDao, never()).setAllDone(anyInt(), anyBoolean());

        when(focusDao.sumAttributedMinutes(id)).thenReturn(25);
        repo.setDone(id, true);
        assertTrue(table.rows.get(id).isDone());

        repo.setDone(id, false);
        assertFalse("unchecking is always allowed", table.rows.get(id).isDone());
    }

    @Test
    public void theLastSubtaskDoesNotCompleteIt() {
        int id = saved();
        TaskSubtask first = new TaskSubtask(id, "a", true, 0);
        first.id = 1;
        TaskSubtask last = new TaskSubtask(id, "b", false, 1);
        last.id = 2;
        when(subtaskDao.getById(2)).thenReturn(last);
        when(subtaskDao.getByEntry(id)).thenReturn(Arrays.asList(first, last));

        repo.toggleSubtask(2);

        verify(subtaskDao).update(any(TaskSubtask.class));
        assertTrue(last.done);
        assertFalse(table.rows.get(id).isDone());
    }

    @Test
    public void savingTheEditorCannotCompleteItEither() {
        TaskDraft d = draft();
        d.editId = saved();
        d.done = true;
        d.completionNote = "trampa";
        repo.saveDraft(d, null);
        CalendarEntry row = table.rows.get((int) d.editId);
        assertFalse(row.isDone());
        assertEquals(0L, row.getCompletedAtMillis());
        assertEquals(null, row.getCompletionNote());
    }

    @Test
    public void everyOccurrenceOfASeriesIsPomodoroOnly() {
        TaskDraft d = draft();
        d.setRepeat(TaskDraft.Repeat.DAILY);
        repo.saveDraft(d, null);
        List<CalendarEntry> rows = table.where(e -> true);
        assertTrue(rows.size() > 2);
        for (CalendarEntry e : rows) assertTrue(e.isPomodoroOnly());
    }
}
