package com.example.bbettercalendar.devicecalendar;

import androidx.lifecycle.LiveData;

import com.example.bbettercalendar.database.IoExecutor;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Eventos del calendario del telefono para un rango visible. Cada consulta corre en el @IoExecutor
 * y se publica con postValue (regla #3):
 * <ul>
 *   <li>sin READ_CALENDAR entrega una lista vacia sin tocar el proveedor;</li>
 *   <li>con permiso reconcilia antes los calendarios visibles (DeviceCalendarPrefs.syncCalendars:
 *       la primera vez todos visibles, uno desmarcado sigue fuera, uno nuevo entra) y consulta solo
 *       esos; si el usuario los desmarco todos entrega vacio sin consultar eventos.</li>
 * </ul>
 * Mientras el LiveData tiene observadores escucha los cambios del proveedor (ContentObserver de
 * DeviceCalendarSource) y vuelve a consultar; al volver a estar activo tambien. {@link #refresh()}
 * relanza la consulta de los rangos observados (permiso concedido o casilla tocada en la hoja).
 */
@Singleton
public class DeviceCalendarRepository {

    private final DeviceCalendarSource source;
    private final DeviceCalendarPrefs prefs;
    private final Executor executor;
    private final Set<RangeLiveData> active = new CopyOnWriteArraySet<>();

    @Inject
    public DeviceCalendarRepository(DeviceCalendarSource source, DeviceCalendarPrefs prefs,
                                    @IoExecutor ExecutorService executor) {
        this(source, prefs, (Executor) executor);
    }

    DeviceCalendarRepository(DeviceCalendarSource source, DeviceCalendarPrefs prefs,
                             Executor executor) {
        this.source = source;
        this.prefs = prefs;
        this.executor = executor;
    }

    /** Instancias del telefono que se solapan con [start, end] (ms), de los calendarios visibles. */
    public LiveData<List<DeviceEvent>> observeEvents(long start, long end) {
        return new RangeLiveData(start, end);
    }

    /** Vuelve a consultar en el acto todos los rangos que alguien observa ahora. */
    public void refresh() {
        for (RangeLiveData live : active) live.load();
    }

    private List<DeviceEvent> query(long start, long end) {
        if (!source.hasPermission()) return Collections.emptyList();
        Set<Long> current = new HashSet<>();
        for (DeviceCalendar c : source.calendars()) current.add(c.id);
        // Una lectura fallida (cursor nulo, SecurityException) llega como lista vacia: no se
        // reconcilia con ella o se borrarian los calendarios conocidos y los desmarcados.
        if (!current.isEmpty()) prefs.syncCalendars(current);
        Set<Long> visible = prefs.getVisibleCalendarIds();
        if (visible.isEmpty()) return Collections.emptyList();
        List<DeviceEvent> events = source.instancesBetween(start, end, visible);
        return events != null ? events : Collections.<DeviceEvent>emptyList();
    }

    private final class RangeLiveData extends LiveData<List<DeviceEvent>> {
        private final long start;
        private final long end;
        // Cada consulta lleva su numero; solo publica la ultima lanzada (una vieja que termina
        // tarde en el pool no pisa a una mas nueva).
        private final AtomicInteger generation = new AtomicInteger();
        private final Runnable onPhoneChange = this::load;

        RangeLiveData(long start, long end) {
            this.start = start;
            this.end = end;
        }

        void load() {
            final int gen = generation.incrementAndGet();
            executor.execute(() -> {
                List<DeviceEvent> events = query(start, end);
                if (gen == generation.get()) postValue(events);
            });
        }

        @Override
        protected void onActive() {
            active.add(this);
            source.addChangeListener(onPhoneChange);
            load();
        }

        @Override
        protected void onInactive() {
            active.remove(this);
            source.removeChangeListener(onPhoneChange);
        }
    }
}
