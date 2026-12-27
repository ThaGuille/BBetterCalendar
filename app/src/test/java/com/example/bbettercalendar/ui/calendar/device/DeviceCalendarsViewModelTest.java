package com.example.bbettercalendar.ui.calendar.device;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.Observer;

import com.example.bbettercalendar.devicecalendar.DeviceCalendar;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarPrefs;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarRepository;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarSource;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarWriter;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Permanencia de la denegacion del permiso y orden de los snapshots de la hoja de calendarios del
 * movil. Sin Hilt ni emulador; el hilo principal es un delegado de ArchTaskExecutor (como
 * InboxRepositoryTest) y el ejecutor es manual: el test decide en que orden corren las tareas.
 */
public class DeviceCalendarsViewModelTest {

    /** Ejecutor que solo encola; runNext() corre la primera, runAll() las que queden. */
    private static final class ManualExecutor extends AbstractExecutorService {
        final Queue<Runnable> queue = new ArrayDeque<>();

        @Override public void execute(Runnable r) { queue.add(r); }
        void runNext() { queue.poll().run(); }
        void runAll() { while (!queue.isEmpty()) runNext(); }
        @Override public void shutdown() { }
        @Override public List<Runnable> shutdownNow() { return Collections.emptyList(); }
        @Override public boolean isShutdown() { return false; }
        @Override public boolean isTerminated() { return false; }
        @Override public boolean awaitTermination(long t, TimeUnit u) { return true; }
    }

    private DeviceCalendarSource source;
    private DeviceCalendarPrefs prefs;
    private DeviceCalendarRepository repository;
    private final DeviceCalendarWriter writer = mock(DeviceCalendarWriter.class);
    private ManualExecutor executor;
    private DeviceCalendarsViewModel vm;
    private DeviceCalendarsViewModel.State last;
    private final Observer<DeviceCalendarsViewModel.State> observer = s -> last = s;

    @Before
    public void setUp() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable r) { r.run(); }
            @Override public void postToMainThread(Runnable r) { r.run(); }
            @Override public boolean isMainThread() { return true; }
        });
        source = mock(DeviceCalendarSource.class);
        prefs = mock(DeviceCalendarPrefs.class);
        repository = mock(DeviceCalendarRepository.class);
        executor = new ManualExecutor();
        when(source.hasPermission()).thenReturn(true);
        when(prefs.getVisibleCalendarIds()).thenReturn(new HashSet<Long>());
        vm = new DeviceCalendarsViewModel(source, prefs, repository, writer, executor);
        vm.getState().observeForever(observer);
    }

    @After
    public void tearDown() {
        vm.getState().removeObserver(observer);
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    private static DeviceCalendar cal(long id) {
        return new DeviceCalendar(id, "Cal " + id, "me@x", "com.google", 0, true);
    }

    // ---- (a) permanencia de la denegacion -------------------------------------------------

    @Test
    public void firstDialogDismissedIsNotPermanent() {
        // Android 11+: atras o tocar fuera = no concedido, rationale false antes y despues, tras un rato.
        assertFalse(DeviceCalendarsViewModel.isPermanentDenial(false, false, false, 4_000));
    }

    @Test
    public void rejectionAfterTheRationaleWasShownIsPermanent() {
        assertTrue(DeviceCalendarsViewModel.isPermanentDenial(false, true, false, 4_000));
    }

    @Test
    public void rejectionWithoutDialogIsPermanent() {
        // --deny (user-fixed): rationale ya era false y la peticion vuelve de golpe.
        assertTrue(DeviceCalendarsViewModel.isPermanentDenial(false, false, false, 20));
    }

    @Test
    public void rejectionWithoutDialogOnASlowDeviceIsStillPermanent() {
        // --deny en el emulador: el viaje al sistema tarda ~330 ms aunque no haya dialogo.
        assertTrue(DeviceCalendarsViewModel.isPermanentDenial(false, false, false, 400));
        assertTrue(DeviceCalendarsViewModel.isPermanentDenial(false, false, false, 900));
    }

    @Test
    public void dismissedDialogAfterTwoSecondsIsNotPermanent() {
        assertFalse(DeviceCalendarsViewModel.isPermanentDenial(false, false, false, 2_000));
    }

    @Test
    public void grantedIsNeverPermanentAndRationaleStillTrueIsNot() {
        assertFalse(DeviceCalendarsViewModel.isPermanentDenial(true, true, false, 10));
        assertFalse(DeviceCalendarsViewModel.isPermanentDenial(false, true, true, 4_000));
    }

    @Test
    public void dismissedFirstDialogKeepsTheConnectState() {
        when(source.hasPermission()).thenReturn(false);
        boolean permanent = DeviceCalendarsViewModel.isPermanentDenial(false, false, false, 4_000);
        vm.onPermissionResult(false, permanent);
        executor.runAll();
        assertNotNull(last);
        assertFalse(last.granted);
        assertFalse(last.deniedForGood);
    }

    @Test
    public void permanentRejectionSwitchesToDeniedState() {
        when(source.hasPermission()).thenReturn(false);
        vm.onPermissionResult(false, true);
        executor.runAll();
        assertTrue(last.deniedForGood);
    }

    // ---- (b) orden de los snapshots -------------------------------------------------------

    @Test
    public void olderPublishFinishingLastDoesNotReplaceANewerOne() {
        // El primer publish (reload) lee la lista vieja con un calendario; mientras lee, corre el
        // segundo (otro reload) que ve dos calendarios y publica. Al terminar el primero no debe pisarlo.
        final boolean[] first = {true};
        when(source.calendars()).thenAnswer(inv -> {
            if (first[0]) {
                first[0] = false;
                executor.runNext(); // el publish nuevo corre entero dentro de la lectura del viejo
                return Arrays.asList(cal(1));
            }
            return Arrays.asList(cal(1), cal(2));
        });
        vm.reload();
        vm.reload();
        executor.runNext(); // empieza el viejo; el nuevo se cuela y publica antes de que acabe
        executor.runAll();

        // 2 cabeceras? una por cuenta + 2 calendarios = 3 filas; con el snapshot viejo serian 2.
        assertEquals(3, last.rows.size());
    }

    @Test
    public void tickFollowedByAnotherTickEndsWithTheLastTick() {
        Set<Long> store = new HashSet<>();
        when(prefs.getVisibleCalendarIds()).thenAnswer(inv -> new HashSet<>(store));
        org.mockito.Mockito.doAnswer(inv -> {
            store.clear();
            store.addAll(inv.<Set<Long>>getArgument(0));
            return null;
        }).when(prefs).setVisibleCalendarIds(org.mockito.ArgumentMatchers.anySet());
        when(source.calendars()).thenReturn(Arrays.asList(cal(1), cal(2)));

        vm.setCalendarVisible(1, true);
        vm.setCalendarVisible(2, true);
        executor.runAll();

        int checked = 0;
        for (DeviceCalendarRow r : last.rows) {
            if (r.type == DeviceCalendarRow.TYPE_CALENDAR && r.checked) checked++;
        }
        assertEquals(2, checked);
    }

    // ---- (c) una lectura fallida no reconcilia (F2 de la revision) -------------------------

    @Test
    public void failedCalendarReadDoesNotSyncPrefsWithAnEmptySet() {
        // Cursor nulo o SecurityException: calendars() devuelve vacio aunque haya calendarios.
        when(source.calendars()).thenReturn(Collections.<DeviceCalendar>emptyList());

        vm.reload();
        executor.runAll();

        verify(prefs, never()).syncCalendars(org.mockito.ArgumentMatchers.anySet());
    }

    @Test
    public void failedReadAfterAGoodOneKeepsReconcilingOnlyTheGoodOne() {
        when(source.calendars()).thenReturn(Arrays.asList(cal(1)), Collections.<DeviceCalendar>emptyList());

        vm.reload();
        vm.reload();
        executor.runAll();

        verify(prefs, org.mockito.Mockito.times(1))
                .syncCalendars(new HashSet<>(Arrays.asList(1L)));
        verify(prefs, never()).syncCalendars(Collections.<Long>emptySet());
    }

    // ---- (c) guardar los eventos en el movil ----------------------------------------------

    @Test
    public void exportTargetIsShownOnlyWithSwitchPermissionAndAWritableCalendar() {
        DeviceCalendar readOnly = new DeviceCalendar(9L, "Festivos", "me@x", "com.google", 0, false);
        when(source.calendars()).thenReturn(java.util.Arrays.asList(readOnly, cal(1)));
        when(prefs.getExportCalendarId()).thenReturn(1L);
        vm.reload();
        executor.runAll();
        assertEquals(1, last.writable.size());
        assertNull(last.exportTarget); // apagado

        when(prefs.isExportEnabled()).thenReturn(true);
        vm.reload();
        executor.runAll();
        assertNull(last.exportTarget); // sin permiso para escribir

        when(writer.hasPermission()).thenReturn(true);
        vm.reload();
        executor.runAll();
        assertEquals(1L, last.exportTarget.id);

        when(prefs.getExportCalendarId()).thenReturn(9L); // de solo lectura
        vm.reload();
        executor.runAll();
        assertNull(last.exportTarget);
    }
}
