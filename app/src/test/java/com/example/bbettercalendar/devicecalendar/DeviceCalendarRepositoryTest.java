package com.example.bbettercalendar.devicecalendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * {@link DeviceCalendarRepository} con la fuente del telefono simulada (Mockito) y las preferencias
 * reales sobre SharedPreferences en memoria: sin permiso no consulta nada; con permiso reconcilia los
 * calendarios visibles y consulta solo esos; escucha cambios solo mientras se observa; refresh()
 * vuelve a consultar. Ejecutor directo y postValue entregado en el acto (como InboxRepositoryTest).
 */
public class DeviceCalendarRepositoryTest {

    private static final long START = 1_000L;
    private static final long END = 9_000L;

    private DeviceCalendarSource source;
    private MemoryPrefs memory;
    private DeviceCalendarPrefs prefs;
    private final List<List<DeviceEvent>> delivered = new ArrayList<>();
    private final Observer<List<DeviceEvent>> observer = delivered::add;

    @Before
    public void setUp() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override
            public void executeOnDiskIO(Runnable runnable) {
                runnable.run();
            }

            @Override
            public void postToMainThread(Runnable runnable) {
                runnable.run();
            }

            @Override
            public boolean isMainThread() {
                return true;
            }
        });
        source = mock(DeviceCalendarSource.class);
        memory = new MemoryPrefs();
        prefs = new DeviceCalendarPrefs(memory);
    }

    @After
    public void tearDown() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    private DeviceCalendarRepository direct() {
        return new DeviceCalendarRepository(source, prefs, Runnable::run);
    }

    private static DeviceCalendar cal(long id) {
        return new DeviceCalendar(id, "Cal " + id, "me@example.com", "com.google", 0xFF00FF00, true);
    }

    private static DeviceEvent event(long eventId, long calendarId) {
        return new DeviceEvent(eventId, calendarId, "Cal " + calendarId, 0xFF00FF00, "Meeting",
                2_000L, 3_000L, false, null, null, null, true);
    }

    private void phoneHas(long... ids) {
        List<DeviceCalendar> cals = new ArrayList<>();
        for (long id : ids) cals.add(cal(id));
        when(source.calendars()).thenReturn(cals);
    }

    private static Set<Long> ids(Long... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    private List<DeviceEvent> last() {
        return delivered.get(delivered.size() - 1);
    }

    @Test
    public void withoutThePermissionItDeliversAnEmptyListAndNeverReadsThePhone() {
        when(source.hasPermission()).thenReturn(false);
        direct().observeEvents(START, END).observeForever(observer);

        assertEquals(1, delivered.size());
        assertTrue(last().isEmpty());
        verify(source, never()).calendars();
        verify(source, never()).instancesBetween(anyLong(), anyLong(), anySet());
    }

    @Test
    public void onTheFirstGrantEveryPhoneCalendarIsQueriedAndTheEventsArrive() {
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1, 2);
        List<DeviceEvent> events = Arrays.asList(event(10, 1), event(20, 2));
        when(source.instancesBetween(START, END, ids(1L, 2L))).thenReturn(events);

        direct().observeEvents(START, END).observeForever(observer);

        verify(source).instancesBetween(START, END, ids(1L, 2L));
        assertSame(events, last());
        assertEquals(ids(1L, 2L), prefs.getVisibleCalendarIds());
    }

    @Test
    public void aCalendarTheUserUntickedIsNotQueried() {
        prefs.syncCalendars(ids(1L, 2L));
        prefs.setVisibleCalendarIds(ids(2L));
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1, 2);

        direct().observeEvents(START, END).observeForever(observer);

        verify(source).instancesBetween(START, END, ids(2L));
    }

    @Test
    public void aCalendarThatAppearsLaterIsQueriedAndAnUntickedOneStaysOut() {
        prefs.syncCalendars(ids(1L, 2L));
        prefs.setVisibleCalendarIds(ids(2L));
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1, 2, 3);

        direct().observeEvents(START, END).observeForever(observer);

        verify(source).instancesBetween(START, END, ids(2L, 3L));
    }

    @Test
    public void whenTheUserUntickedEveryCalendarItDeliversEmptyWithoutQueryingEvents() {
        prefs.syncCalendars(ids(1L, 2L));
        prefs.setVisibleCalendarIds(new HashSet<Long>());
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1, 2);

        direct().observeEvents(START, END).observeForever(observer);

        assertTrue(last().isEmpty());
        verify(source).calendars();
        verify(source, never()).instancesBetween(anyLong(), anyLong(), anySet());
    }

    @Test
    public void aFailedCalendarReadWithPermissionLeavesThePrefsUntouched() {
        prefs.syncCalendars(ids(1L, 2L));
        prefs.setVisibleCalendarIds(ids(2L));
        when(source.hasPermission()).thenReturn(true);
        when(source.calendars()).thenReturn(Collections.<DeviceCalendar>emptyList());

        direct().observeEvents(START, END).observeForever(observer);

        assertEquals(ids(1L, 2L), prefs.getKnownCalendarIds());
        assertEquals(ids(2L), prefs.getVisibleCalendarIds());

        // la siguiente lectura buena: el desmarcado sigue fuera
        phoneHas(1, 2);
        direct().observeEvents(START, END).observeForever(observer);
        assertEquals(ids(2L), prefs.getVisibleCalendarIds());
    }

    @Test
    public void theQueryRunsOnTheInjectedExecutorAndNotBefore() {
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1);
        List<DeviceEvent> events = Collections.singletonList(event(10, 1));
        when(source.instancesBetween(START, END, ids(1L))).thenReturn(events);
        List<Runnable> queued = new ArrayList<>();
        Executor manual = queued::add;

        new DeviceCalendarRepository(source, prefs, manual).observeEvents(START, END)
                .observeForever(observer);

        assertEquals("nothing is read on the calling thread", 0, delivered.size());
        verify(source, never()).hasPermission();
        verify(source, never()).calendars();
        assertEquals(1, queued.size());
        queued.get(0).run();
        assertSame(events, last());
    }

    @Test
    public void itListensToPhoneChangesOnlyWhileObserved() {
        when(source.hasPermission()).thenReturn(false);
        LiveData<List<DeviceEvent>> live = direct().observeEvents(START, END);
        verify(source, never()).addChangeListener(any(Runnable.class));

        live.observeForever(observer);
        ArgumentCaptor<Runnable> added = ArgumentCaptor.forClass(Runnable.class);
        verify(source).addChangeListener(added.capture());
        verify(source, never()).removeChangeListener(any(Runnable.class));

        Observer<List<DeviceEvent>> second = list -> { };
        live.observeForever(second);
        verify(source, times(1)).addChangeListener(any(Runnable.class));

        live.removeObserver(observer);
        verify(source, never()).removeChangeListener(any(Runnable.class));
        live.removeObserver(second);
        verify(source).removeChangeListener(added.getValue());
    }

    @Test
    public void aPhoneChangeWhileObservedQueriesAgainAndDeliversTheNewEvents() {
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1);
        List<DeviceEvent> before = Collections.singletonList(event(10, 1));
        List<DeviceEvent> after = Arrays.asList(event(10, 1), event(11, 1));
        when(source.instancesBetween(START, END, ids(1L))).thenReturn(before, after);

        direct().observeEvents(START, END).observeForever(observer);
        assertSame(before, last());
        ArgumentCaptor<Runnable> added = ArgumentCaptor.forClass(Runnable.class);
        verify(source).addChangeListener(added.capture());

        added.getValue().run();

        verify(source, times(2)).instancesBetween(START, END, ids(1L));
        assertSame(after, last());
    }

    @Test
    public void becomingActiveAgainQueriesAgain() {
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1);
        LiveData<List<DeviceEvent>> live = direct().observeEvents(START, END);

        live.observeForever(observer);
        live.removeObserver(observer);
        verify(source, times(1)).instancesBetween(START, END, ids(1L));

        live.observeForever(observer);
        verify(source, times(2)).instancesBetween(START, END, ids(1L));
    }

    @Test
    public void refreshQueriesTheObservedRangesAtOnceButNotTheUnobservedOnes() {
        when(source.hasPermission()).thenReturn(false);
        DeviceCalendarRepository repo = direct();
        repo.observeEvents(START, END).observeForever(observer);
        repo.observeEvents(50_000L, 60_000L);  // nadie la observa
        assertTrue(last().isEmpty());

        // el usuario concede el permiso en la hoja: refresh() trae los eventos sin cambiar de rango
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1);
        List<DeviceEvent> events = Collections.singletonList(event(10, 1));
        when(source.instancesBetween(START, END, ids(1L))).thenReturn(events);
        repo.refresh();

        assertSame(events, last());
        verify(source, never()).instancesBetween(eq(50_000L), eq(60_000L), anySet());
    }

    @Test
    public void refreshAfterTickingACalendarInTheSheetQueriesTheNewSelection() {
        prefs.syncCalendars(ids(1L, 2L));
        prefs.setVisibleCalendarIds(ids(1L));
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1, 2);
        DeviceCalendarRepository repo = direct();
        repo.observeEvents(START, END).observeForever(observer);
        verify(source).instancesBetween(START, END, ids(1L));

        prefs.setVisibleCalendarIds(ids(1L, 2L));
        repo.refresh();

        verify(source).instancesBetween(START, END, ids(1L, 2L));
    }

    @Test
    public void aQueryStartedBeforeANewerOneIsDroppedWhenItFinishesLast() {
        when(source.hasPermission()).thenReturn(true);
        phoneHas(1);
        List<DeviceEvent> fresh = Collections.singletonList(event(10, 1));
        List<DeviceEvent> stale = Arrays.asList(event(10, 1), event(11, 1));
        // el que corre primero lee 'fresh', el que corre despues lee 'stale'
        when(source.instancesBetween(START, END, ids(1L))).thenReturn(fresh, stale);
        List<Runnable> queued = new ArrayList<>();
        DeviceCalendarRepository repo = new DeviceCalendarRepository(source, prefs, queued::add);
        repo.observeEvents(START, END).observeForever(observer);  // consulta 1
        repo.refresh();                                           // consulta 2, mas nueva
        assertEquals(2, queued.size());

        queued.get(1).run();  // la nueva termina antes
        queued.get(0).run();  // la vieja llega tarde y se descarta

        assertEquals(1, delivered.size());
        assertSame(fresh, last());
    }
}
