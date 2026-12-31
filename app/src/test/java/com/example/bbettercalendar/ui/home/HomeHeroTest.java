package com.example.bbettercalendar.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;
import com.example.bbettercalendar.ui.focus.FocusUiState;
import com.example.bbettercalendar.ui.home.HomeHero.Kind;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** Rediseño, entrega 1: lo que enseña el bloque principal de Inicio es lo que empieza su botón. */
public class HomeHeroTest {

    private static final long MIN = 60_000L;
    private static final List<CalendarEntry> NONE = Collections.emptyList();

    private static FocusUiState ui(State state, long remaining, int cyclesDone, boolean chained) {
        return new FocusUiState(state, remaining, 25 * MIN, 0L, 1, 4, false, cyclesDone, false, false, -1L, false,
                chained);
    }

    private static FocusUiState idle() {
        return ui(State.STOPPED, 25 * MIN, 0, false);
    }

    private static CalendarEntry task(int id, String title, boolean done) {
        return new CalendarEntry.EventBuilder().setEventId(id).setEventType(AddEventActivity.TYPE_TASK)
                .setEventTitle(title).setEventStartDayAndHour(Calendar.getInstance()).setEventIsDone(done).build();
    }

    private static void assertTask(int id, boolean overdue, HomeHero hero) {
        assertEquals(Kind.TASK, hero.kind);
        assertEquals(id, hero.task.getId());
        assertEquals(overdue, hero.overdue);
    }

    private final List<CalendarEntry> today = Arrays.asList(
            task(1, "Hecha", true), task(2, "", false), task(3, "Tema 4", false), task(4, "Leer", false));
    private final List<CalendarEntry> overdue = Collections.singletonList(task(9, "Test", false));

    @Test
    public void theNextOneIsTheFirstPendingTaskWithATitle() {
        assertTask(3, false, HomeHero.of(idle(), 0, 0, today, overdue));
    }

    @Test
    public void withNothingPendingItIsAFreeSession() {
        assertEquals(Kind.FREE, HomeHero.of(idle(), 0, 0, null, null).kind);
        HomeHero hero = HomeHero.of(idle(), 0, 0, Collections.singletonList(task(1, "Hecha", true)), NONE);
        assertEquals(Kind.FREE, hero.kind);
        assertNull(hero.task);
        // Las atrasadas no se proponen solas: las elige la persona.
        assertEquals(Kind.FREE, HomeHero.of(idle(), 0, 0, NONE, overdue).kind);
    }

    @Test
    public void theTappedRowWinsUntilItIsDone() {
        assertTask(4, false, HomeHero.of(idle(), 4, 3, today, overdue));
        assertTask(9, true, HomeHero.of(idle(), 9, 0, today, overdue));
        assertTask(3, false, HomeHero.of(idle(), 1, 0, today, overdue));
        assertTask(3, false, HomeHero.of(idle(), 77, 0, today, overdue));
    }

    @Test
    public void aLiveSessionAlwaysShowsItself() {
        for (State state : State.values()) {
            HomeHero hero = HomeHero.of(ui(state, 10 * MIN, 0, false), 4, 0, today, overdue);
            assertEquals(state.name(), state != State.STOPPED, hero.kind == Kind.LIVE);
        }
    }

    @Test
    public void theTimerKeepsTheTaskItIsTiedTo() {
        assertTask(4, false, HomeHero.of(idle(), 0, 4, today, overdue));
        assertTask(9, true, HomeHero.of(idle(), 0, 9, today, overdue));
        // Una tarea de Proyectos que no está en Inicio: el botón sigue con ella.
        assertEquals(Kind.RESUME, HomeHero.of(idle(), 0, 55, today, overdue).kind);
        // La atada ya está hecha: toca la siguiente.
        assertTask(3, false, HomeHero.of(idle(), 0, 1, today, overdue));
    }

    @Test
    public void aCycleHalfDoneGoesBeforeTheNextTask() {
        FocusUiState waiting = ui(State.STOPPED, 25 * MIN, 1, true);
        assertTrue(waiting.isCycleWaiting());
        assertEquals(Kind.RESUME, HomeHero.of(waiting, 0, 0, today, overdue).kind);
        assertTask(4, false, HomeHero.of(waiting, 4, 0, today, overdue));
    }

    @Test
    public void aWaitingCycleKeepsItsRoundWhenTheTappedRowIsItsOwnTask() {
        FocusUiState waiting = ui(State.STOPPED, 25 * MIN, 1, true);
        assertEquals(Kind.RESUME, HomeHero.of(waiting, 4, 4, today, overdue).kind);
        assertEquals(Kind.RESUME, HomeHero.of(waiting, 9, 9, today, overdue).kind);
        assertTask(3, false, HomeHero.of(waiting, 3, 4, today, overdue));
    }

    /** El plan de una tarea sin auto-ciclo, parado antes de su bloque {@code block}. */
    private static FocusUiState plan(int block, int cyclesDone) {
        return new FocusUiState(State.STOPPED, 25 * MIN, 25 * MIN, 0L, block, 3, false, cyclesDone, false, true,
                -1L, false, false);
    }

    @Test
    public void aTaskPlanStoppedBetweenBlocksGoesOn() {
        assertEquals(Kind.RESUME, HomeHero.of(plan(2, 1), 4, 4, today, overdue).kind);
        assertEquals(Kind.RESUME, HomeHero.of(plan(2, 1), 0, 4, today, overdue).kind);
        // Guardar los ajustes del temporizador pone a cero las rondas, pero el bloque hecho sigue hecho.
        assertEquals(Kind.RESUME, HomeHero.of(plan(2, 0), 4, 4, today, overdue).kind);
        assertTask(3, false, HomeHero.of(plan(2, 1), 3, 4, today, overdue));
        // Sin tarea atada o con ella ya hecha no hay nada que seguir; en el primer bloque, tampoco.
        assertTask(3, false, HomeHero.of(plan(2, 1), 0, 0, today, overdue));
        assertTask(3, false, HomeHero.of(plan(2, 1), 0, 1, today, overdue));
        assertTask(4, false, HomeHero.of(plan(1, 0), 4, 4, today, overdue));
    }

    @Test
    public void minutesRoundUpAndNeverReachZero() {
        assertEquals(25, HomeHero.minutesOf(idle()));
        assertEquals(25, HomeHero.minutesOf(ui(State.STOPPED, 24 * MIN + 1, 0, false)));
        assertEquals(1, HomeHero.minutesOf(ui(State.STOPPED, 0, 0, false)));
        assertFalse(HomeHero.of(idle(), 0, 0, today, null).overdue);
    }
}
