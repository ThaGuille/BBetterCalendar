package com.example.bbettercalendar.ui.calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Application;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarRepository;
import com.example.bbettercalendar.devicecalendar.DeviceEvent;
import com.example.bbettercalendar.devicecalendar.LinkReconciler;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.stats.DailyStatDAO;
import com.example.bbettercalendar.stats.StatsDAO;
import com.example.bbettercalendar.ui.calendar.domain.CalendarItem;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * El ViewModel del calendario con sus tres fuentes (entradas, entregas, eventos del movil) como
 * LiveData controlados por el test: sin Hilo principal real (delegado de ArchTaskExecutor, como
 * {@code InboxRepositoryTest}; el repo no trae core-testing), sin Hilt, sin emulador. Los resultados
 * esperados estan escritos a mano, no calculados con CalendarMerge.
 */
public class CalendarViewModelDeviceTest {

    private static final long RANGE_START = 1_000L;
    private static final long RANGE_END = 100_000L;

    private MutableLiveData<List<CalendarEntry>> entriesSource;
    private MutableLiveData<List<Project>> deadlinesSource;
    private MutableLiveData<List<DeviceEvent>> phoneSource;
    private final LinkReconciler reconciler = mock(LinkReconciler.class);
    private final Configuration configuration = mock(Configuration.class);
    private CalendarEntryDAO dao;
    private CalendarViewModel vm;
    private final List<List<CalendarItem>> seen = new ArrayList<>();
    private final Observer<List<CalendarItem>> observer = seen::add;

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

        entriesSource = new MutableLiveData<>();
        deadlinesSource = new MutableLiveData<>();
        phoneSource = new MutableLiveData<>();

        dao = mock(CalendarEntryDAO.class);
        when(dao.getVisibleEventsBetween(anyLong(), anyLong())).thenReturn(entriesSource);
        ProjectDAO projectDao = mock(ProjectDAO.class);
        when(projectDao.observeDeadlinesBetween(anyLong(), anyLong())).thenReturn(deadlinesSource);
        DeviceCalendarRepository repo = mock(DeviceCalendarRepository.class);
        when(repo.observeEvents(anyLong(), anyLong())).thenReturn(phoneSource);

        // ColorResolver pasa por ContextCompat.getColor: un Application simulado con color fijo.
        Application app = mock(Application.class);
        Resources res = mock(Resources.class);
        when(app.getResources()).thenReturn(res);
        when(app.getColor(anyInt())).thenReturn(7);
        when(res.getColor(anyInt())).thenReturn(7);
        when(res.getColor(anyInt(), isNull())).thenReturn(7);
        // El aspecto elegido (AppearancePrefs): sin nada guardado es «Automático».
        when(res.getConfiguration()).thenReturn(configuration);
        when(app.getApplicationContext()).thenReturn(app);
        when(app.getSharedPreferences(anyString(), anyInt())).thenReturn(mock(SharedPreferences.class));

        // El ejecutor simulado no ejecuta nada: los minutos de enfoque no entran en esta prueba.
        ExecutorService idle = mock(ExecutorService.class);
        vm = new CalendarViewModel(app, dao, projectDao, mock(DailyStatDAO.class),
                mock(StatsDAO.class), idle, repo, reconciler);
        vm.setRange(RANGE_START, RANGE_END);
        vm.getItems().observeForever(observer);
    }

    @After
    public void tearDown() {
        vm.getItems().removeObserver(observer);
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    private static CalendarEntry entry(int id, String title, long start, long end) {
        CalendarEntry e = new CalendarEntry();
        e.setId(id);
        e.setTitle(title);
        e.setType(AddEventActivity.TYPE_EVENT);
        e.setStartMillis(start);
        e.setEndMillis(end);
        return e;
    }

    private static Project deadline(int id, String name, long at) {
        Project p = new Project();
        p.id = id;
        p.name = name;
        p.softDeadlineMillis = at;
        return p;
    }

    private static DeviceEvent phone(long eventId, String title, long begin, long end, boolean allDay) {
        return new DeviceEvent(eventId, 5L, "Personal", 0xFF112233, title, begin, end, allDay,
                null, null, null, true);
    }

    private List<CalendarItem> last() {
        assertFalse("no list published", seen.isEmpty());
        return seen.get(seen.size() - 1);
    }

    private static void assertTitles(List<CalendarItem> items, String... expected) {
        List<String> titles = new ArrayList<>();
        for (CalendarItem i : items) titles.add(i.getTitle());
        assertEquals(Arrays.asList(expected), titles);
    }

    @Test
    public void emptyPhoneList_itemsAreEntriesAndDeadlinesOrderedByStart() {
        entriesSource.setValue(Arrays.asList(
                entry(1, "Gym", 5_000L, 6_000L),
                entry(2, "Study", 2_000L, 3_000L)));
        deadlinesSource.setValue(Collections.singletonList(deadline(9, "Thesis", 4_000L)));
        phoneSource.setValue(Collections.emptyList());

        List<CalendarItem> items = last();
        assertTitles(items, "Study", "Thesis", "Gym");
        assertEquals(2, items.get(0).getId());
        assertEquals(-9, items.get(1).getId());
        assertEquals(CalendarItem.Type.DEADLINE, items.get(1).getType());
        assertEquals(1, items.get(2).getId());
        for (CalendarItem i : items) assertNull(i.getDevice());
    }

    @Test
    public void phoneEvents_areAddedAndWholeListStaysOrderedByStart() {
        entriesSource.setValue(Arrays.asList(
                entry(1, "Gym", 5_000L, 6_000L),
                entry(2, "Study", 2_000L, 3_000L)));
        deadlinesSource.setValue(Collections.singletonList(deadline(9, "Thesis", 4_000L)));
        phoneSource.setValue(Arrays.asList(
                phone(70, "Dentist", 4_500L, 4_900L, false),
                phone(71, "Birthday", 1_500L, 2_500L, true)));

        List<CalendarItem> items = last();
        assertTitles(items, "Birthday", "Study", "Thesis", "Dentist", "Gym");
        assertTrue(items.get(0).isAllDay());
        assertNotNull(items.get(0).getDevice());
        assertEquals(71L, items.get(0).getDevice().eventId);
        assertNotNull(items.get(3).getDevice());
        assertFalse(items.get(3).isAllDay());
        assertNull(items.get(4).getDevice());
    }

    @Test
    public void phoneListArrivingAfterEntries_recomposesTheList() {
        entriesSource.setValue(Collections.singletonList(entry(1, "Gym", 5_000L, 6_000L)));
        deadlinesSource.setValue(Collections.emptyList());
        assertTitles(last(), "Gym");

        phoneSource.setValue(Collections.singletonList(phone(70, "Dentist", 3_000L, 4_000L, false)));

        assertTitles(last(), "Dentist", "Gym");
    }

    @Test
    public void sameRangeInTheOtherMode_resolvesTheColoursAgain() {
        configuration.uiMode = Configuration.UI_MODE_NIGHT_YES;
        vm.setRange(RANGE_START, RANGE_END);

        verify(dao, times(2)).getVisibleEventsBetween(RANGE_START, RANGE_END);
    }

    @Test
    public void sameRangeInTheSameMode_isNotQueriedAgain() {
        vm.setRange(RANGE_START, RANGE_END);

        verify(dao, times(1)).getVisibleEventsBetween(RANGE_START, RANGE_END);
    }

    @Test
    public void phoneListBecomingEmpty_takesPhoneItemsOut() {
        entriesSource.setValue(Collections.singletonList(entry(1, "Gym", 5_000L, 6_000L)));
        deadlinesSource.setValue(Collections.singletonList(deadline(9, "Thesis", 4_000L)));
        phoneSource.setValue(Collections.singletonList(phone(70, "Dentist", 3_000L, 4_000L, false)));
        assertTitles(last(), "Dentist", "Thesis", "Gym");

        phoneSource.setValue(Collections.emptyList());

        assertTitles(last(), "Thesis", "Gym");
        for (CalendarItem i : last()) assertNull(i.getDevice());
    }
}
