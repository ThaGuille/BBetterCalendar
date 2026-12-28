package com.example.bbettercalendar.devicecalendar;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;

import static org.mockito.Mockito.doAnswer;

/** Los extras de un evento del telefono: la fila nace con el primero y guarda solo lo de BBetter. */
public class PhoneEventExtrasTest {

    private static final long BEGIN = 1_798_000_000_000L;
    private final CalendarEntryDAO dao = mock(CalendarEntryDAO.class);
    private final PhoneEventExtras.Ref ref = new PhoneEventExtras.Ref(40L, BEGIN, BEGIN + 3_600_000L,
            "sync", "Dentista", "Llevar informe");
    private PhoneEventExtras extras;

    @Before
    public void setUp() {
        ExecutorService direct = mock(ExecutorService.class);
        doAnswer(i -> {
            ((Runnable) i.getArgument(0)).run();
            return null;
        }).when(direct).execute(any());
        extras = new PhoneEventExtras(dao, mock(PhoneLinks.class), Runnable::run, direct);
        when(dao.insert(any())).thenReturn(12L);
    }

    @Test
    public void theFirstExtraCreatesTheRowWithThePhoneDataAndNoReminders() {
        extras.setProject(ref, 3);
        ArgumentCaptor<CalendarEntry> saved = ArgumentCaptor.forClass(CalendarEntry.class);
        verify(dao).insert(any());
        verify(dao).update(saved.capture());
        CalendarEntry e = saved.getValue();
        assertEquals(12, e.getId());
        assertEquals(AddEventActivity.TYPE_EVENT, e.getType());
        assertEquals("Dentista", e.getTitle());
        assertEquals("Llevar informe", e.getDescription());
        assertEquals(BEGIN, e.getStartMillis());
        assertEquals(BEGIN + 3_600_000L, e.getEndMillis());
        assertEquals(40L, e.getExternalEventId());
        assertEquals(BEGIN, e.getExternalBeginMillis());
        assertEquals("sync", e.getExternalSyncId());
        assertFalse(e.isExportedToPhone());
        assertEquals(3, e.getProjectId());
        assertArrayEquals(new boolean[7], e.getNotifications());
    }

    @Test
    public void laterExtrasReuseTheRow() {
        CalendarEntry existing = new CalendarEntry();
        existing.setId(5);
        existing.setProjectId(3);
        when(dao.findPhoneExtras(40L, BEGIN)).thenReturn(existing);
        extras.setDone(ref, true);
        extras.setNote(ref, "  fue bien  ");
        verify(dao, never()).insert(any());
        assertTrue(existing.isDone());
        assertTrue(existing.getCompletedAtMillis() > 0L);
        assertEquals("fue bien", existing.getCompletionNote());
        assertEquals(3, existing.getProjectId());
        extras.setNote(ref, "   ");
        assertNull(existing.getCompletionNote());
    }

    @Test
    public void suggestedTargetIsTheMainGoogleCalendarAndNeverAReadOnlyOne() {
        DeviceCalendar holidays = new DeviceCalendar(1, "Festivos", "a@x", "com.google", 0, false);
        DeviceCalendar work = new DeviceCalendar(2, "Trabajo", "a@x", "com.google", 0, true);
        DeviceCalendar main = new DeviceCalendar(3, "a@x", "a@x", "com.google", 0, true);
        List<DeviceCalendar> all = Arrays.asList(holidays, work, main);
        assertEquals(3L, ExportTarget.suggested(all).id);
        assertEquals(2L, ExportTarget.suggested(Arrays.asList(holidays, work)).id);
        assertNull(ExportTarget.suggested(Arrays.asList(holidays)));
        assertEquals(Arrays.asList(work, main), ExportTarget.writable(all));
        assertNull(ExportTarget.chosen(all, 1L));
        assertEquals(2L, ExportTarget.chosen(all, 2L).id);
        assertNull(ExportTarget.chosen(all, 99L));
    }
}
