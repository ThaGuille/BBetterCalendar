package com.example.bbettercalendar.notifications.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.notifications.focus.FocusPhaseAlarm.Notice;
import com.example.bbettercalendar.notifications.focus.FocusPhaseAlarm.Plan;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.Settings;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;

import org.junit.Test;

/**
 * Plan sistema-notificaciones B.1: qué alarma de fin de fase toca para cada estado del timer, y que
 * el aviso que anuncia coincide con lo que de verdad hace {@link FocusTimerStateMachine} al acabar.
 */
public class FocusPhaseAlarmTest {

    private static final long MIN = 60_000L;
    private static final long NOW = 1_700_000_000_000L;

    private static Settings settings(boolean restEnabled, int cycles, boolean infinite, boolean autoCycle) {
        return new Settings(25 * MIN, 5 * MIN, restEnabled, cycles, infinite, autoCycle);
    }

    // ------------------------------------------------------------- sin fase corriendo: sin alarma

    @Test
    public void nonRunningStates_scheduleNothing() {
        Settings s = settings(true, 4, false, true);
        for (State state : new State[]{State.STOPPED, State.PAUSED, State.PAUSED_REST, State.STOPPED_REST}) {
            assertSame(state.name(), Plan.NONE, FocusPhaseAlarm.plan(state, 10 * MIN, NOW, s, 0));
        }
        assertTrue(Plan.NONE.isNone());
    }

    // ------------------------------------------------------------------------- concentración

    @Test
    public void runningFocus_triggersAtWallClockEnd_withBreakLength() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING, 12 * MIN + 345, NOW, settings(true, 4, false, false), 0);
        assertFalse(plan.isNone());
        assertEquals(NOW + 12 * MIN + 345, plan.triggerAtWallMillis);
        assertEquals(Notice.FOCUS_DONE, plan.notice);
        assertEquals(5, plan.nextMinutes);
    }

    @Test
    public void runningFocus_restDisabled_isSessionComplete() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING, MIN, NOW, settings(false, 4, false, true), 0);
        assertEquals(Notice.SESSION_COMPLETE, plan.notice);
    }

    @Test
    public void runningFocus_lastCycle_isSessionComplete() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING, MIN, NOW, settings(true, 4, false, true), 4);
        assertEquals(Notice.SESSION_COMPLETE, plan.notice);
    }

    @Test
    public void runningFocus_infiniteCycles_alwaysBreak() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING, MIN, NOW, settings(true, 4, true, true), 40);
        assertEquals(Notice.FOCUS_DONE, plan.notice);
    }

    // ----------------------------------------------------------------------------- descanso

    @Test
    public void runningRest_withAutoCycle_isRoundStarted() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING_REST, 3 * MIN, NOW, settings(true, 4, false, true), 1);
        assertEquals(Notice.ROUND_STARTED, plan.notice);
        assertEquals(NOW + 3 * MIN, plan.triggerAtWallMillis);
        assertTrue(plan.nextMinutes >= 1);
    }

    @Test
    public void runningRest_infiniteCycles_isRoundStarted() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING_REST, MIN, NOW, settings(true, 4, true, true), 40);
        assertEquals(Notice.ROUND_STARTED, plan.notice);
    }

    @Test
    public void runningRest_lastRoundWithAutoCycle_isSessionComplete() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING_REST, MIN, NOW, settings(true, 4, false, true), 3);
        assertEquals(Notice.SESSION_COMPLETE, plan.notice);
    }

    @Test
    public void runningRest_withoutAutoCycle_isAlwaysBreakOver() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING_REST, MIN, NOW, settings(true, 4, false, false), 3);
        assertEquals(Notice.BREAK_OVER, plan.notice);
    }

    @Test
    public void negativeRemaining_triggersNow() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING, -500, NOW, settings(true, 4, false, false), 0);
        assertEquals(NOW, plan.triggerAtWallMillis);
    }

    @Test
    public void minutesOf_roundsAndNeverZero() {
        assertEquals(1, FocusPhaseAlarm.minutesOf(20_000L));
        assertEquals(5, FocusPhaseAlarm.minutesOf(5 * MIN));
        assertEquals(10, FocusPhaseAlarm.minutesOf(10 * MIN - 1_000L));
    }

    @Test
    public void noticeFrom_parsesNamesAndRejectsJunk() {
        assertEquals(Notice.BREAK_OVER, FocusPhaseAlarm.noticeFrom("BREAK_OVER"));
        assertNull(FocusPhaseAlarm.noticeFrom("nope"));
        assertNull(FocusPhaseAlarm.noticeFrom(null));
    }

    // ------------------------------------------------------------ pausa limitada (modo bloqueo)

    @Test
    public void pausePlan_triggersWhenThePauseEnds() {
        Plan plan = FocusPhaseAlarm.pausePlan(5 * MIN, NOW);
        assertEquals(NOW + 5 * MIN, plan.triggerAtWallMillis);
        assertEquals(Notice.PAUSE_OVER, plan.notice);
        assertFalse(plan.isNone());
        assertEquals("expired: now", NOW, FocusPhaseAlarm.pausePlan(-500L, NOW).triggerAtWallMillis);
    }

    // ------------------------------------------------------- alarma sin sesión viva (proceso muerto)

    @Test
    public void pauseOver_withoutLiveSession_doesNotClaimTheTimerRuns() {
        assertEquals(Notice.PAUSE_OVER_APP_CLOSED,
                FocusPhaseAlarm.noticeWithoutSession(Notice.PAUSE_OVER));
    }

    @Test
    public void otherNotices_withoutLiveSession_areUnchanged() {
        for (Notice notice : new Notice[]{Notice.FOCUS_DONE, Notice.BREAK_OVER, Notice.SESSION_COMPLETE}) {
            assertEquals(notice, FocusPhaseAlarm.noticeWithoutSession(notice));
        }
        // La alarma que se lee de los extras es la de siempre: la variante no se programa.
        assertEquals(Notice.PAUSE_OVER, FocusPhaseAlarm.pausePlan(MIN, NOW).notice);
    }

    @Test
    public void roundStarted_withoutLiveSession_saysItWaits() {
        assertEquals(Notice.ROUND_WAITING_APP_CLOSED,
                FocusPhaseAlarm.noticeWithoutSession(Notice.ROUND_STARTED));
    }

    // ------------------------------------------------------------------------- modo ciclos

    @Test
    public void roundStarted_saysWhichRoundOfHowMany() {
        Plan plan = FocusPhaseAlarm.plan(State.RUNNING_REST, MIN, NOW, settings(true, 4, false, true), 1);
        assertEquals(3, plan.round);
        assertEquals(4, plan.rounds);
        assertEquals("sin límite", 0,
                FocusPhaseAlarm.plan(State.RUNNING_REST, MIN, NOW, settings(true, 4, true, true), 1).rounds);
        Plan task = plan.withRound(2, 5);
        assertEquals(2, task.round);
        assertEquals(5, task.rounds);
    }

    @Test
    public void breakEnding_isOneMinuteBeforeTheRound() {
        Plan ending = FocusPhaseAlarm.plan(State.RUNNING_REST, 5 * MIN, NOW, settings(true, 4, false, true), 1);
        Plan warning = FocusPhaseAlarm.breakEndingPlan(ending, NOW);
        assertEquals(Notice.BREAK_ENDING, warning.notice);
        assertEquals(NOW + 4 * MIN, warning.triggerAtWallMillis);
        assertEquals(3, warning.round);
    }

    @Test
    public void breakEnding_onlyBeforeARoundThatStartsByItself_andWithTimeLeft() {
        Settings cycles = settings(true, 4, false, true);
        assertTrue("queda un minuto justo", FocusPhaseAlarm.breakEndingPlan(
                FocusPhaseAlarm.plan(State.RUNNING_REST, MIN, NOW, cycles, 1), NOW).isNone());
        assertTrue("último descanso", FocusPhaseAlarm.breakEndingPlan(
                FocusPhaseAlarm.plan(State.RUNNING_REST, 5 * MIN, NOW, cycles, 3), NOW).isNone());
        assertTrue("sin modo ciclos", FocusPhaseAlarm.breakEndingPlan(FocusPhaseAlarm.plan(
                State.RUNNING_REST, 5 * MIN, NOW, settings(true, 4, false, false), 1), NOW).isNone());
        assertTrue("concentrando", FocusPhaseAlarm.breakEndingPlan(
                FocusPhaseAlarm.plan(State.RUNNING, 25 * MIN, NOW, cycles, 1), NOW).isNone());
        assertTrue(FocusPhaseAlarm.breakEndingPlan(Plan.NONE, NOW).isNone());
    }

    // ------------------------------------------ el aviso anunciado == lo que hace la máquina al acabar

    /** Avanza la máquina hasta el fin de la fase y compara con el aviso que se habría programado. */
    @Test
    public void announcedNotice_matchesStateMachineOutcome() {
        boolean[] bools = {false, true};
        for (boolean restEnabled : bools) {
            for (boolean autoCycle : bools) {
                for (boolean infinite : bools) {
                    for (int cycles = 1; cycles <= 3; cycles++) {
                        checkWholeSession(settings(restEnabled, cycles, infinite, autoCycle));
                    }
                }
            }
        }
    }

    private static void checkWholeSession(Settings s) {
        long[] clock = {0L};
        Outcome outcome = new Outcome();
        FocusTimerStateMachine m = new FocusTimerStateMachine(() -> clock[0], () -> s, outcome);
        m.startFocus(s.focusMillis);
        // Unas cuantas fases bastan para recorrer concentración -> descanso -> ... -> fin.
        for (int phase = 0; phase < 10 && m.getState().isRunning(); phase++) {
            State before = m.getState();
            Plan plan = FocusPhaseAlarm.plan(before, m.getRemainingMillis(), NOW, s, m.getCyclesCompleted());
            outcome.allCycles = false;
            clock[0] += m.getRemainingMillis();
            assertTrue(m.advance());
            String where = describe(s) + " phase " + phase + " from " + before;
            if (plan.notice == Notice.FOCUS_DONE) {
                assertEquals(where, State.RUNNING_REST, m.getState());
            } else if (plan.notice == Notice.BREAK_OVER) {
                // Sin auto-ciclo: el descanso acaba y el temporizador espera.
                assertEquals(where, State.RUNNING_REST, before);
                assertEquals(where, State.STOPPED, m.getState());
                assertFalse(where, outcome.allCycles);
            } else if (plan.notice == Notice.ROUND_STARTED) {
                // Con auto-ciclo: la siguiente concentración ya corre.
                assertEquals(where, State.RUNNING_REST, before);
                assertEquals(where, State.RUNNING, m.getState());
                assertFalse(where, outcome.allCycles);
            } else {
                // SESSION_COMPLETE: acaba en STOPPED, o con «todos los ciclos» si había ciclos.
                assertEquals(where, State.STOPPED, m.getState());
                assertTrue(where, outcome.allCycles || !s.restEnabled);
            }
        }
    }

    private static String describe(Settings s) {
        return "rest=" + s.restEnabled + " auto=" + s.autoCycle + " inf=" + s.infiniteCycles + " n=" + s.cycles;
    }

    private static final class Outcome implements FocusTimerStateMachine.Listener {
        boolean allCycles;

        @Override
        public void onFocusCompleted(long sessionMillis) {
        }

        @Override
        public void onAllCyclesCompleted(int cycles) {
            allCycles = true;
        }

        @Override
        public void onFailed() {
        }
    }
}
