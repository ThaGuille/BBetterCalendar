package com.example.bbettercalendar.welcome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assume.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.notifications.task.TaskStartLauncher;
import com.example.bbettercalendar.projects.Callback;
import com.example.bbettercalendar.projects.DirectExecutor;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.projects.ProjectTasksRepository;
import com.example.bbettercalendar.projects.ProjectsRepository;
import com.example.bbettercalendar.projects.TaskSubtaskDAO;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.usage.limits.UsageLimitChecker;
import com.example.bbettercalendar.usage.limits.UsageLimitScheduler;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** La hora aceptada en la bienvenida se cumple pase lo que pase después, y nada de la persona se pisa. */
public class WelcomeSetupTest {

    private static final int NEW_ID = 50;
    private static final String DEFAULT_TITLE = "Tu sesión";

    private final WelcomePrefs prefs = mock(WelcomePrefs.class);
    private final CalendarEntryDAO entries = mock(CalendarEntryDAO.class);
    private final ProjectTasksRepository tasks = mock(ProjectTasksRepository.class);
    private final PermissionGate gate = mock(PermissionGate.class);
    private final List<TaskDraft> saved = new ArrayList<>();
    private WelcomeSetup setup;

    @Before
    public void setUp() {
        when(prefs.sessionTitle()).thenReturn("Matemáticas");
        when(prefs.sessionMinutes()).thenReturn(15);
        when(prefs.hourMinutes()).thenReturn(SessionTimes.AFTERNOON);
        doAnswer(call -> {
            TaskDraft draft = call.getArgument(0);
            Callback<Integer> done = call.getArgument(1);
            saved.add(draft);
            done.onResult(draft.editId == 0 ? NEW_ID : (int) draft.editId);
            return null;
        }).when(tasks).saveDraft(any(), any());
        Context context = mock(Context.class);
        when(context.getString(anyInt())).thenReturn(DEFAULT_TITLE);
        // Como las preferencias de verdad: lo que se elige es lo que se lee después.
        doAnswer(call -> {
            when(prefs.sessionTitle()).thenReturn(call.getArgument(1));
            when(prefs.sessionMinutes()).thenReturn(call.getArgument(2));
            return null;
        }).when(prefs).setSession(anyInt(), any(), anyInt(), anyInt());
        setup = new WelcomeSetup(context, prefs, entries, mock(TaskSubtaskDAO.class),
                mock(ProjectDAO.class), tasks, mock(ProjectsRepository.class), mock(TaskStartLauncher.class), gate,
                mock(LimitRulesRepository.class), mock(UsageLimitChecker.class), mock(UsageLimitScheduler.class),
                Runnable::run, new DirectExecutor(), new DirectExecutor());
    }

    @Test
    public void aceptarElAviso_dejaLaCitaPuestaYa() {
        setup.bookNotice();

        long when = SessionTimes.nextAt(SessionTimes.AFTERNOON, System.currentTimeMillis(), TimeZone.getDefault());
        assertEquals(1, saved.size());
        assertDraftAt(when, saved.get(0));
        assertEquals("Matemáticas", saved.get(0).title);
        assertEquals(15, saved.get(0).getDurationMinutes());
        verify(prefs).setAppointment(NEW_ID, when);
        verify(gate, never()).want(any());
    }

    @Test
    public void cambiarDeHora_mueveLaCita_noPoneOtra() {
        appointment(7, tomorrowAt(9));

        setup.bookNotice();

        assertEquals(1, saved.size());
        assertEquals(7, saved.get(0).editId);
    }

    @Test
    public void empezarAhora_conLaCitaParaHoy_respetaSuHora() {
        long later = laterToday();
        appointment(7, later);

        setup.startSession("Matemáticas", 15, null, request -> { });

        assertEquals(1, saved.size());
        assertEquals(7, saved.get(0).editId);
        assertDraftAt(later, saved.get(0));
        verify(prefs).setSession(7, "Matemáticas", 15, 0);
    }

    @Test
    public void empezarAhora_conLaCitaParaManana_esOtraTarea() {
        appointment(7, tomorrowAt(9));

        setup.startSession("Matemáticas", 15, null, request -> { });

        assertEquals(1, saved.size());
        assertEquals(0, saved.get(0).editId);
        assertNull(saved.get(0).getTimeOfDayMinutes());
    }

    @Test
    public void laCitaDeManana_tomaElNombreDeLaSesionElegida() {
        when(prefs.sessionTitle()).thenReturn(null); // aún no había elegido nada al aceptar el aviso
        appointment(7, tomorrowAt(9));
        entries.getEventById(7).setTitle(DEFAULT_TITLE);

        setup.startSession("Leer", 20, null, request -> { });

        assertEquals(2, saved.size());
        assertEquals(7, saved.get(1).editId);
        assertEquals("Leer", saved.get(1).title);
        assertEquals(20, saved.get(1).getDurationMinutes());
        assertDraftAt(tomorrowAt(9), saved.get(1));
    }

    @Test
    public void planearLaSiguiente_mueveLaCita_yPideElPermiso() {
        appointment(7, tomorrowAt(18));

        setup.planNext(tomorrowAt(9));

        assertEquals(1, saved.size());
        assertEquals(7, saved.get(0).editId);
        assertDraftAt(tomorrowAt(9), saved.get(0));
        verify(prefs).setAppointment(7, tomorrowAt(9));
        verify(gate).want(AskReason.NEXT_SESSION);
    }

    @Test
    public void volverAEmpezar_reutilizaLaQueQuedoSinHacer() {
        CalendarEntry last = entry(9, System.currentTimeMillis() - 60_000L);
        when(prefs.sessionTaskId()).thenReturn(9);
        when(entries.getEventById(9)).thenReturn(last);

        setup.startSession("Leer", 10, null, request -> { });

        assertEquals(9, saved.get(0).editId);
    }

    @Test
    public void unaTareaQueSeRepite_noSeToca() {
        CalendarEntry last = entry(9, System.currentTimeMillis() - 60_000L);
        last.setTemplateId(3);
        when(prefs.sessionTaskId()).thenReturn(9);
        when(entries.getEventById(9)).thenReturn(last);

        setup.startSession("Leer", 10, null, request -> { });

        assertEquals(0, saved.get(0).editId);
    }

    @Test
    public void sinAvisos_quitaLaCita() {
        appointment(7, tomorrowAt(18));

        setup.cancelNotice();

        verify(tasks).deleteTask(7);
        verify(prefs).setAppointment(0, 0L);
    }

    @Test
    public void sinAvisos_noBorraLaQueLaPersonaMovio() {
        appointment(7, tomorrowAt(18));
        CalendarEntry moved = entry(7, tomorrowAt(20));
        when(entries.getEventById(7)).thenReturn(moved);

        setup.cancelNotice();

        verify(tasks, never()).deleteTask(anyInt());
    }

    @Test
    public void elAvisoPendiente_soloSiSigueEnPie() {
        List<Long> answers = new ArrayList<>();
        setup.upcomingNotice(answers::add);
        appointment(7, tomorrowAt(18));
        setup.upcomingNotice(answers::add);
        entries.getEventById(7).setDone(true);
        setup.upcomingNotice(answers::add);

        assertNull(answers.get(0));
        assertEquals(tomorrowAt(18), (long) answers.get(1));
        assertNull(answers.get(2));
    }

    // ---- apoyo ----

    private void appointment(int id, long at) {
        CalendarEntry booked = entry(id, at);
        when(prefs.appointmentId()).thenReturn(id);
        when(prefs.appointmentAt()).thenReturn(at);
        when(entries.getEventById(id)).thenReturn(booked);
    }

    private static CalendarEntry entry(int id, long startMillis) {
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(startMillis);
        boolean[] flags = new boolean[8];
        flags[7] = true; // A la hora
        CalendarEntry entry = new CalendarEntry.EventBuilder()
                .setEventType(2)
                .setEventTitle("Matemáticas")
                .setEventDuration(15 * 60_000)
                .setEventTargetMinutes(15)
                .setEventNotifications(flags)
                .setEventStartDayAndHour(start)
                .build();
        entry.setId(id);
        return entry;
    }

    private static long tomorrowAt(int hour) {
        return SessionTimes.tomorrowAt(hour * 60, System.currentTimeMillis(), TimeZone.getDefault());
    }

    /** Un minuto en punto de hoy que aún no ha llegado. En los últimos minutos del día no hay. */
    private static long laterToday() {
        long now = System.currentTimeMillis();
        long later = (now / 60_000L + 3) * 60_000L;
        assumeTrue(SessionTimes.isToday(later, now, TimeZone.getDefault()));
        return later;
    }

    private static void assertDraftAt(long when, TaskDraft draft) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(when);
        assertEquals((Integer) (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)),
                draft.getTimeOfDayMinutes());
        assertEquals(TaskDraft.Reminder.AT_TIME, draft.getReminder());
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        assertEquals((Long) c.getTimeInMillis(), draft.getDayStartMillis());
    }
}
