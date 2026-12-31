package com.example.bbettercalendar.ui.calendar;

import android.app.Application;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.configuration.AppearancePrefs;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarRepository;
import com.example.bbettercalendar.devicecalendar.DeviceEvent;
import com.example.bbettercalendar.devicecalendar.LinkReconciler;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.stats.DailyStat;
import com.example.bbettercalendar.stats.DailyStatDAO;
import com.example.bbettercalendar.stats.Stats;
import com.example.bbettercalendar.stats.StatsDAO;
import com.example.bbettercalendar.ui.calendar.domain.CalendarItem;
import com.example.bbettercalendar.ui.calendar.domain.CalendarItemMapper;
import com.example.bbettercalendar.ui.calendar.domain.CalendarMerge;
import com.example.bbettercalendar.ui.calendar.domain.DeviceEventItemMapper;
import com.example.bbettercalendar.ui.calendar.domain.PhoneCopies;
import com.example.bbettercalendar.ui.calendar.domain.ProjectDeadlineItemMapper;
import com.example.bbettercalendar.ui.calendar.domain.TaskDeadlineItemMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

@HiltViewModel
public class CalendarViewModel extends AndroidViewModel {

    public static class DateRange {
        public final long startMillis;
        public final long endMillis;
        /** El modo en que se resuelven los colores de los items: cambiarlo también es cambiar de rango. */
        public final boolean night;
        public DateRange(long startMillis, long endMillis, boolean night) {
            this.startMillis = startMillis;
            this.endMillis = endMillis;
            this.night = night;
        }
    }

    private final CalendarEntryDAO dao;
    private final ProjectDAO projectDao;
    private final MutableLiveData<DateRange> range = new MutableLiveData<>();
    private final LiveData<List<CalendarItem>> items;
    private final DailyStatDAO dailyStatDao;
    private final StatsDAO statsDao;
    private final ExecutorService executor;
    private final DeviceCalendarRepository deviceCalendar;
    private final LinkReconciler linkReconciler;
    private final MutableLiveData<Map<LocalDate, Integer>> focusMinutes = new MutableLiveData<>(new HashMap<>());

    @Inject
    public CalendarViewModel(@NonNull Application application, CalendarEntryDAO dao,
                              ProjectDAO projectDao, DailyStatDAO dailyStatDao, StatsDAO statsDao,
                              @IoExecutor ExecutorService executor,
                              DeviceCalendarRepository deviceCalendar,
                              LinkReconciler linkReconciler) {
        super(application);
        this.dao = dao;
        this.projectDao = projectDao;
        this.dailyStatDao = dailyStatDao;
        this.statsDao = statsDao;
        this.executor = executor;
        this.deviceCalendar = deviceCalendar;
        this.linkReconciler = linkReconciler;
        this.items = Transformations.switchMap(range, r -> {
            if (r == null) {
                MutableLiveData<List<CalendarItem>> empty = new MutableLiveData<>();
                empty.setValue(Collections.emptyList());
                return empty;
            }
            return mergedItems(r);
        });
    }

    /**
     * El calendario pinta CUATRO fuentes (spec project-deadlines-progress + calendario-del-movil +
     * fechas límite de tarea): las entradas del rango, los deadlines de los proyectos activos que caen
     * dentro, las fechas límite de las tareas sin hacer y los eventos del calendario del movil. Las de
     * la BD son LiveData de Room, así que cada una se invalida sola
     * -- editar un deadline en la pestaña Projects repinta el calendario sin ningún refresh() (ver el
     * invariante de invalidación en data-model.md). La del movil la consulta DeviceCalendarRepository
     * en su executor (sin permiso, vacía: el calendario queda como antes) y se repinta con los cambios
     * del proveedor o con su refresh(). Cada vez que llegan sus datos, LinkReconciler pone al dia (en su
     * ejecutor) las filas vinculadas; un evento que BBetter tambien guardo en el movil se pinta una sola
     * vez (PhoneCopies).
     *
     * Las lambdas del Mediator corren en el hilo principal y sólo componen listas ya cargadas: el
     * trabajo de BD / ContentResolver se hace fuera, así que setValue es correcto aquí (regla #3).
     */
    private LiveData<List<CalendarItem>> mergedItems(DateRange r) {
        LiveData<List<CalendarEntry>> entries =
                dao.getVisibleEventsBetween(r.startMillis, r.endMillis);
        LiveData<List<Project>> deadlines =
                projectDao.observeDeadlinesBetween(r.startMillis, r.endMillis);
        LiveData<List<DeviceEvent>> phoneEvents =
                deviceCalendar.observeEvents(r.startMillis, r.endMillis);
        // Fechas límite de tarea (DB v18): se pintan como entregas, igual que las de proyecto.
        LiveData<List<CalendarEntry>> taskDeadlines =
                dao.observeTaskDeadlinesBetween(r.startMillis, r.endMillis);

        MediatorLiveData<List<CalendarItem>> merged = new MediatorLiveData<>();
        final List<CalendarItem> entryItems = new ArrayList<>();
        final List<CalendarItem> projectDeadlineItems = new ArrayList<>();
        final List<CalendarItem> taskDeadlineItems = new ArrayList<>();
        // Las dos clases de entrega, juntas, para CalendarMerge.
        final List<CalendarItem> deadlineItems = new ArrayList<>();
        final List<CalendarItem> deviceItems = new ArrayList<>();
        // Lo ultimo que dio cada fuente, para quitar la copia del movil de los eventos exportados.
        final List<CalendarEntry> ownEntries = new ArrayList<>();
        final List<DeviceEvent> phoneRows = new ArrayList<>();
        final Runnable remapPhone = () -> {
            deviceItems.clear();
            deviceItems.addAll(DeviceEventItemMapper.toItems(
                    PhoneCopies.withoutOwn(phoneRows, ownEntries), themed()));
        };

        merged.addSource(entries, list -> {
            entryItems.clear();
            ownEntries.clear();
            if (list != null) {
                entryItems.addAll(CalendarItemMapper.toItems(list, themed()));
                ownEntries.addAll(list);
            }
            remapPhone.run();
            merged.setValue(CalendarMerge.merge(entryItems, deadlineItems, deviceItems));
        });
        merged.addSource(deadlines, list -> {
            projectDeadlineItems.clear();
            projectDeadlineItems.addAll(ProjectDeadlineItemMapper.toItems(list, themed()));
            deadlineItems.clear();
            deadlineItems.addAll(projectDeadlineItems);
            deadlineItems.addAll(taskDeadlineItems);
            merged.setValue(CalendarMerge.merge(entryItems, deadlineItems, deviceItems));
        });
        if (taskDeadlines != null) {
            merged.addSource(taskDeadlines, list -> {
                taskDeadlineItems.clear();
                taskDeadlineItems.addAll(TaskDeadlineItemMapper.toItems(list, themed()));
                deadlineItems.clear();
                deadlineItems.addAll(projectDeadlineItems);
                deadlineItems.addAll(taskDeadlineItems);
                merged.setValue(CalendarMerge.merge(entryItems, deadlineItems, deviceItems));
            });
        }
        merged.addSource(phoneEvents, list -> {
            phoneRows.clear();
            if (list != null) phoneRows.addAll(list);
            remapPhone.run();
            linkReconciler.reconcile();
            merged.setValue(CalendarMerge.merge(entryItems, deadlineItems, deviceItems));
        });
        return merged;
    }

    /** Por debajo de Android 12 el contexto de la aplicación no sigue el modo elegido en la app. */
    private Context themed() {
        return AppearancePrefs.themed(getApplication());
    }

    private boolean isNight() {
        android.content.res.Configuration config = themed().getResources().getConfiguration();
        return (config.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public void setRange(long startMillis, long endMillis) {
        boolean night = isNight();
        DateRange current = range.getValue();
        if (current != null && current.startMillis == startMillis && current.endMillis == endMillis
                && current.night == night) {
            return;
        }
        range.setValue(new DateRange(startMillis, endMillis, night));
        loadFocusMinutes(startMillis, endMillis);
    }

    /**
     * Minutos de enfoque por día del rango visible (mejora-visual u12): daily_stat para los días
     * ya volcados y, para hoy (que se vuelca en el reset del día siguiente), el valor vivo de Stats.
     * DB en el executor, publicado con postValue (regla #3).
     */
    private void loadFocusMinutes(long startMillis, long endMillis) {
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        LocalDate start = java.time.Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate();
        LocalDate end = java.time.Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDate();
        executor.execute(() -> {
            Map<LocalDate, Integer> out = new HashMap<>();
            List<DailyStat> rows = dailyStatDao.getRange(start.toString(), end.toString());
            if (rows != null) {
                for (DailyStat ds : rows) {
                    try {
                        out.put(LocalDate.parse(ds.day), ds.focusMinutes);
                    } catch (RuntimeException ignored) {
                        // fila con día mal formado: se ignora
                    }
                }
            }
            LocalDate today = LocalDate.now();
            if (!today.isBefore(start) && !today.isAfter(end)) {
                Stats live = statsDao.getStats();
                if (live != null) {
                    out.put(today, FormatHelper.millisToMinutes(live.todayTimeStudied));
                }
            }
            focusMinutes.postValue(out);
        });
    }

    public LiveData<Map<LocalDate, Integer>> getFocusMinutes() {
        return focusMinutes;
    }

    // Capa de enfoque (botón «Enfoque», rediseno-calendario-color): apagada al abrir. Vive aquí para
    // que Mes y Semana, que comparten este ViewModel, la muestren igual al cambiar de una a otra.
    private boolean focusLayerVisible;

    public boolean isFocusLayerVisible() {
        return focusLayerVisible;
    }

    public void setFocusLayerVisible(boolean visible) {
        this.focusLayerVisible = visible;
    }

    public LiveData<List<CalendarItem>> getItems() {
        return items;
    }
}
