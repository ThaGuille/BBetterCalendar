package com.example.bbettercalendar.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;
import com.example.bbettercalendar.ui.focus.FocusUiState;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/** pomodoro-obligatorio: la fila en marcha de Inicio y el orden de la lista. */
public class RunningTaskTest {

    private static final long MIN = 60_000L;

    private static FocusUiState ui(State state, long elapsed, long total) {
        return new FocusUiState(state, total - elapsed, total, 0L, 1, 1, false, 0, false, true);
    }

    private static CalendarEntry task(int id, int hour, boolean pomodoroOnly, boolean done) {
        Calendar start = Calendar.getInstance();
        start.set(2026, Calendar.DECEMBER, 28, hour, 0, 0);
        return new CalendarEntry.EventBuilder().setEventId(id).setEventType(AddEventActivity.TYPE_TASK)
                .setEventStartDayAndHour(start).setEventTargetMinutes(25).setPomodoroOnly(pomodoroOnly)
                .setEventIsDone(done).build();
    }

    @Test
    public void losMinutosQueFaltanCuentanElBloqueActual() {
        RunningTask running = RunningTask.of(ui(State.RUNNING, 24 * MIN + 30_000L, 25 * MIN), 7);
        assertEquals(1, running.missingMinutes(0, 25));
        assertEquals(11, running.missingMinutes(0, 35));
        // El bloque acaba en este instante: aun no esta guardado, no puede decir «faltan 0».
        assertEquals(1, RunningTask.of(ui(State.RUNNING, 25 * MIN, 25 * MIN), 7).missingMinutes(0, 25));
    }

    private static List<Integer> ids(List<CalendarEntry> tasks) {
        List<Integer> out = new ArrayList<>();
        for (CalendarEntry t : tasks) out.add(t.getId());
        return out;
    }

    @Test
    public void nothingRunsWithoutASessionOrATask() {
        assertNull(RunningTask.of(null, 4));
        assertNull(RunningTask.of(ui(State.STOPPED, 0, 10 * MIN), 4));
        assertNull(RunningTask.of(ui(State.RUNNING, 0, 10 * MIN), 0));
    }

    @Test
    public void countsTheBlockInProgressOnTopOfTheSavedMinutes() {
        RunningTask r = RunningTask.of(ui(State.RUNNING, 3 * MIN + 30_000, 10 * MIN), 4);
        assertEquals(RunningTask.Phase.RUNNING, r.phase);
        assertEquals(3, r.minutes(0));
        assertEquals(8, r.minutes(5));
        assertEquals(0.35f, r.progress(0, 10), 0.001f);
        assertEquals(1f, r.progress(9, 10), 0f);
    }

    @Test
    public void aFreshSessionStartsAtZero() {
        assertEquals(0f, RunningTask.of(ui(State.RUNNING, 0, 10 * MIN), 4).progress(0, 10), 0f);
    }

    @Test
    public void pauseKeepsTheMinutesAndTheRestAddsNone() {
        RunningTask paused = RunningTask.of(ui(State.PAUSED, 2 * MIN, 10 * MIN), 4);
        assertEquals(RunningTask.Phase.PAUSED, paused.phase);
        assertEquals(2, paused.minutes(0));
        for (State rest : new State[]{State.STOPPED_REST, State.RUNNING_REST, State.PAUSED_REST}) {
            RunningTask r = RunningTask.of(ui(rest, 2 * MIN, 5 * MIN), 4);
            assertEquals(RunningTask.Phase.REST, r.phase);
            assertEquals(25, r.minutes(25));
        }
    }

    @Test
    public void onlyTimePassedIsTheSameRow() {
        RunningTask a = RunningTask.of(ui(State.RUNNING, MIN, 10 * MIN), 4);
        assertTrue(a.sameRow(RunningTask.of(ui(State.RUNNING, 2 * MIN, 10 * MIN), 4)));
        assertFalse(a.sameRow(RunningTask.of(ui(State.PAUSED, MIN, 10 * MIN), 4)));
        assertFalse(a.sameRow(RunningTask.of(ui(State.RUNNING, MIN, 10 * MIN), 5)));
        assertFalse(a.sameRow(null));
    }

    @Test
    public void theListPutsPomodoroOnlyTasksBeforeTheOthersAndDoneOnesLast() {
        List<CalendarEntry> sorted = HomeViewModel.filterAndSortTasks(Arrays.asList(
                task(1, 8, false, false), task(2, 7, true, true), task(3, 18, true, false),
                task(4, 9, true, false), task(5, 6, false, true), task(6, 7, false, false)));
        assertEquals(Arrays.asList(4, 3, 6, 1, 5, 2), ids(sorted));
        assertEquals("the running one goes first", Arrays.asList(1, 4, 3, 6, 5, 2),
                ids(RunningTask.first(sorted, 1)));
        assertEquals("a task that is not in the list changes nothing", ids(sorted),
                ids(RunningTask.first(sorted, 99)));
    }
}
