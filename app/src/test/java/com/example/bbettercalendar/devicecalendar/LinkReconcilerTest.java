package com.example.bbettercalendar.devicecalendar;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.projects.TaskAlarms;
import com.example.bbettercalendar.stats.FocusEventDAO;

import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

/** Que hace cada fila vinculada cuando su evento del telefono cambia, se mueve o desaparece. */
public class LinkReconcilerTest {

    private static final long HOUR = 3_600_000L;
    private static final long BEGIN = 1_798_000_000_000L;

    private final DeviceCalendarSource source = mock(DeviceCalendarSource.class);
    private final CalendarEntryDAO dao = mock(CalendarEntryDAO.class);
    private final FocusEventDAO focus = mock(FocusEventDAO.class);
    private final TaskAlarms alarms = mock(TaskAlarms.class);
    private LinkReconciler reconciler;

    private static final class Direct extends AbstractExecutorService {
        @Override public void execute(Runnable r) { r.run(); }
        @Override public void shutdown() { }
        @Override public List<Runnable> shutdownNow() { return Collections.emptyList(); }
        @Override public boolean isShutdown() { return false; }
        @Override public boolean isTerminated() { return false; }
        @Override public boolean awaitTermination(long t, TimeUnit u) { return true; }
    }

    @Before
    public void setUp() {
        when(source.hasPermission()).thenReturn(true);
        reconciler = new LinkReconciler(source, mock(PhoneLinks.class), dao, focus, alarms, new Direct());
    }

    private CalendarEntry linked(boolean exported, String syncId) {
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(BEGIN);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(BEGIN + HOUR);
        CalendarEntry e = new CalendarEntry.EventBuilder().setEventId(7)
                .setEventType(AddEventActivity.TYPE_EVENT).setEventTitle("Dentista")
                .setEventStartDayAndHour(start).setEventEndDayAndHour(end)
                .setExternalLink(40L, BEGIN, syncId, exported).build();
        when(dao.getPhoneLinked()).thenReturn(Collections.singletonList(e));
        when(dao.getEventById(7)).thenReturn(e);
        return e;
    }

    private static PhoneEventRow row(long id, String sync, String title, long begin, boolean recurring) {
        return new PhoneEventRow(id, sync, title, "", begin, begin + HOUR, recurring);
    }

    private static DeviceEvent instance(long begin, boolean allDay) {
        return new DeviceEvent(40L, 1L, "Cal", 0, "Dentista", begin, begin + HOUR, allDay, null, null, "s", true);
    }

    private void verifyUntouched() {
        verify(dao, never()).updateFromPhone(anyInt(), anyLong(), anyLong(), anyLong(), anyLong(), any(),
                any(), any(), any(), any(), anyLong());
        verify(dao, never()).unlinkFromPhone(anyInt(), anyLong());
        verify(dao, never()).delete(any());
    }

    @Test
    public void nothingIsWrittenWhenThePhoneSaysTheSame() throws Exception {
        linked(false, "s");
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista", BEGIN, false));
        reconciler.reconcile();
        verifyUntouched();
    }

    @Test
    public void aMovedAndRenamedEventIsCopiedAndAnExportedOneReschedulesItsReminders() throws Exception {
        CalendarEntry entry = linked(true, "s");
        long moved = BEGIN + 48 * HOUR;
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista (nuevo)", moved, false));
        reconciler.reconcile();
        InOrder order = inOrder(alarms, dao);
        order.verify(alarms).onTaskClosed(entry);
        order.verify(dao).updateFromPhone(eq(7), eq(40L), eq(BEGIN), eq(40L), eq(moved), eq("s"),
                eq("Dentista (nuevo)"), isNull(), any(), any(), eq(moved + HOUR));
        order.verify(alarms).onTaskSaved(entry);
    }

    @Test
    public void extrasOfAPhoneEventNeverScheduleReminders() throws Exception {
        linked(false, "s");
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Otro", BEGIN, false));
        reconciler.reconcile();
        verify(dao).updateFromPhone(eq(7), eq(40L), eq(BEGIN), eq(40L), eq(BEGIN), eq("s"), eq("Otro"),
                isNull(), any(), any(), eq(BEGIN + HOUR));
        verify(alarms, never()).onTaskSaved(any());
    }

    @Test
    public void aFailedLookupChangesNothing() throws Exception {
        linked(false, "s").setProjectId(3);
        when(source.eventById(40L)).thenThrow(new DeviceCalendarSource.LookupException("x"));
        reconciler.reconcile();
        verifyUntouched();
    }

    @Test
    public void withoutPermissionNothingIsRead() {
        when(source.hasPermission()).thenReturn(false);
        reconciler.reconcile();
        verify(dao, never()).getPhoneLinked();
    }

    @Test
    public void aGoneEventLeavesAnOwnEntryIfItHadExtras() throws Exception {
        linked(false, null).setProjectId(3);
        reconciler.reconcile();
        verify(dao).unlinkFromPhone(7, 40L);
        verify(dao, never()).delete(any());
    }

    @Test
    public void aGoneEventWithOnlyFocusMinutesAlsoStays() throws Exception {
        linked(false, null);
        when(focus.sumAttributedMinutes(7)).thenReturn(25);
        reconciler.reconcile();
        verify(dao).unlinkFromPhone(7, 40L);
    }

    @Test
    public void aGoneEventWithNothingAddedIsDropped() throws Exception {
        CalendarEntry entry = linked(false, null);
        reconciler.reconcile();
        verify(dao).delete(entry);
    }

    @Test
    public void aGoneExportedEventStaysInBBetter() throws Exception {
        linked(true, null);
        reconciler.reconcile();
        verify(dao).unlinkFromPhone(7, 40L);
        verify(dao, never()).delete(any());
    }

    @Test
    public void aNewLocalIdIsFoundBySyncId() throws Exception {
        linked(false, "s");
        PhoneEventRow back = row(91L, "s", "Dentista", BEGIN, false);
        when(source.eventBySyncId("s")).thenReturn(back);
        when(source.eventById(91L)).thenReturn(back);
        reconciler.reconcile();
        verify(dao).updateFromPhone(eq(7), eq(40L), eq(BEGIN), eq(91L), eq(BEGIN), eq("s"),
                anyString(), any(), any(), any(), anyLong());
    }

    @Test
    public void oneMovedOccurrenceOfARepeatingEventFollowsItsException() throws Exception {
        linked(false, "s");
        long moved = BEGIN + 3 * HOUR;
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista", BEGIN - 700 * HOUR, true));
        when(source.instancesOf(40L, BEGIN)).thenReturn(Collections.emptyList());
        when(source.exceptionOf(40L, BEGIN)).thenReturn(row(55L, "s2", "Dentista", moved, false));
        reconciler.reconcile();
        verify(dao).updateFromPhone(eq(7), eq(40L), eq(BEGIN), eq(55L), eq(moved), eq("s2"),
                anyString(), any(), any(), any(), anyLong());
    }

    @Test
    public void aSeriesMovedToAnotherHourKeepsTheOccurrenceOfThatDay() throws Exception {
        linked(false, "s").setProjectId(3);
        long moved = BEGIN + HOUR;
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista", BEGIN - 700 * HOUR, true));
        when(source.instancesOf(40L, BEGIN)).thenReturn(Collections.singletonList(instance(moved, false)));
        reconciler.reconcile();
        verify(dao).updateFromPhone(eq(7), eq(40L), eq(BEGIN), eq(40L), eq(moved), eq("s"),
                anyString(), any(), any(), any(), anyLong());
        verify(dao, never()).unlinkFromPhone(anyInt(), anyLong());
    }

    @Test
    public void aDeletedOccurrenceDoesNotTakeTheOtherOneOfThatDay() throws Exception {
        linked(false, "s").setProjectId(3);
        long other = BEGIN + HOUR;
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista", BEGIN - 700 * HOUR, true));
        when(source.instancesOf(40L, BEGIN)).thenReturn(Collections.singletonList(instance(other, false)));
        when(dao.findPhoneExtras(40L, other)).thenReturn(mock(CalendarEntry.class));
        reconciler.reconcile();
        verify(dao).unlinkFromPhone(7, 40L);
        verify(dao, never()).updateFromPhone(anyInt(), anyLong(), anyLong(), anyLong(), anyLong(), any(),
                any(), any(), any(), any(), anyLong());
    }

    @Test
    public void anotherEventWithTheSameLocalIdIsNotTakenForIt() throws Exception {
        linked(true, "s");
        when(source.eventById(40L)).thenReturn(row(40L, "other", "Ajeno", BEGIN, false));
        reconciler.reconcile();
        verify(dao).unlinkFromPhone(7, 40L);
        verify(dao, never()).updateFromPhone(anyInt(), anyLong(), anyLong(), anyLong(), anyLong(), any(),
                any(), any(), any(), any(), anyLong());
    }

    @Test
    public void theOccurrenceThatIsStillThereIsLeftAlone() throws Exception {
        linked(false, "s");
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista", BEGIN - 700 * HOUR, true));
        when(source.instancesOf(40L, BEGIN)).thenReturn(Collections.singletonList(instance(BEGIN, false)));
        reconciler.reconcile();
        verifyUntouched();
    }

    @Test
    public void anAllDayOccurrenceFollowsTheTimeZone() throws Exception {
        linked(false, "s");
        when(source.eventById(40L)).thenReturn(row(40L, "s", "Dentista", BEGIN - 700 * HOUR, true));
        when(source.instancesOf(40L, BEGIN))
                .thenReturn(Collections.singletonList(instance(BEGIN + 2 * HOUR, true)));
        reconciler.reconcile();
        verify(dao).updateFromPhone(eq(7), eq(40L), eq(BEGIN), eq(40L), eq(BEGIN + 2 * HOUR), eq("s"),
                anyString(), any(), any(), any(), anyLong());
    }
}
