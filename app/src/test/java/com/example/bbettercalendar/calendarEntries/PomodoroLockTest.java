package com.example.bbettercalendar.calendarEntries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** pomodoro-obligatorio: cuándo una tarea no se puede marcar a mano, y su campo en el builder. */
public class PomodoroLockTest {

    private static CalendarEntry task(int target, boolean pomodoroOnly, boolean done) {
        return new CalendarEntry.EventBuilder().setEventType(AddEventActivity.TYPE_TASK)
                .setEventTargetMinutes(target).setPomodoroOnly(pomodoroOnly).setEventIsDone(done).build();
    }

    @Test
    public void lockedOnlyWhileMinutesAreMissing() {
        assertTrue(PomodoroLock.isLocked(task(25, true, false), 0));
        assertTrue(PomodoroLock.isLocked(task(25, true, false), 24));
        assertFalse(PomodoroLock.isLocked(task(25, true, false), 25));
        assertFalse(PomodoroLock.isLocked(task(25, true, false), 40));
    }

    @Test
    public void otherTasksAndDoneOnesAreFree() {
        assertFalse(PomodoroLock.isLocked(task(25, false, false), 0));
        assertFalse("a done task can always be unchecked", PomodoroLock.isLocked(task(25, true, true), 0));
    }

    @Test
    public void missingMinutesNeverGoBelowZero() {
        assertEquals(15, PomodoroLock.missingMinutes(25, 10));
        assertEquals(0, PomodoroLock.missingMinutes(25, 30));
        assertEquals(0, PomodoroLock.missingMinutes(0, 0));
    }

    @Test
    public void withoutAGoalTheBuilderDropsTheFlag() {
        assertTrue(task(10, true, false).isPomodoroOnly());
        assertFalse(task(0, true, false).isPomodoroOnly());
    }

    @Test
    public void copyTaskFieldsKeepsIt() {
        CalendarEntry copy = new CalendarEntry.EventBuilder().setEventTargetMinutes(10)
                .copyTaskFieldsFrom(task(10, true, false)).build();
        assertTrue(copy.isPomodoroOnly());
    }
}
