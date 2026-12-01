package com.example.bbettercalendar.ui.calendar.device;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.devicecalendar.DeviceCalendar;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarPrefs;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarRepository;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarSource;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/**
 * Estado de la hoja de calendarios del movil y de la tarjeta de invitacion (compartido por Mes,
 * Semana y la hoja: se pide con el ViewModelStore de la actividad). Todo el trabajo de proveedor y
 * preferencias corre en el @IoExecutor y se publica con postValue (regla #3).
 */
@HiltViewModel
public class DeviceCalendarsViewModel extends ViewModel {

    public static final class State {
        public final boolean granted;
        public final boolean deniedForGood;
        public final List<DeviceCalendarRow> rows;
        public final boolean inviteVisible;

        State(boolean granted, boolean deniedForGood, List<DeviceCalendarRow> rows,
              boolean inviteVisible) {
            this.granted = granted;
            this.deniedForGood = deniedForGood;
            this.rows = rows;
            this.inviteVisible = inviteVisible;
        }
    }

    private final DeviceCalendarSource source;
    private final DeviceCalendarPrefs prefs;
    private final DeviceCalendarRepository repository;
    private final ExecutorService executor;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    // Solo se escribe desde el hilo principal (resultado de la peticion de permiso).
    private volatile boolean deniedForGood;
    // Ultimo permiso visto: pasar de no concedido a concedido (tambien desde los ajustes del sistema)
    // relanza la consulta de los rangos que el calendario tiene abiertos.
    private volatile boolean wasGranted;

    @Inject
    public DeviceCalendarsViewModel(DeviceCalendarSource source, DeviceCalendarPrefs prefs,
                                    DeviceCalendarRepository repository,
                                    @IoExecutor ExecutorService executor) {
        this.source = source;
        this.prefs = prefs;
        this.repository = repository;
        this.executor = executor;
    }

    public LiveData<State> getState() {
        return state;
    }

    /** Relee permiso, calendarios, casillas y descarte de la tarjeta. */
    public void reload() {
        executor.execute(this::publish);
    }

    private void publish() {
        boolean granted = source.hasPermission();
        if (granted && !wasGranted) repository.refresh();
        wasGranted = granted;
        List<DeviceCalendarRow> rows = Collections.emptyList();
        if (granted) {
            List<DeviceCalendar> calendars = source.calendars();
            Set<Long> ids = new HashSet<>();
            for (DeviceCalendar c : calendars) ids.add(c.id);
            synchronized (prefs) {
                prefs.syncCalendars(ids);
                rows = DeviceCalendarRow.build(calendars, prefs.getVisibleCalendarIds());
            }
        }
        boolean invite = !granted && !prefs.isInviteDismissed();
        state.postValue(new State(granted, !granted && deniedForGood, rows, invite));
    }

    /** Resultado de la peticion de READ_CALENDAR; `permanent` = el sistema ya no vuelve a preguntar. */
    public void onPermissionResult(boolean granted, boolean permanent) {
        deniedForGood = !granted && permanent;
        executor.execute(() -> {
            if (granted) repository.refresh();
            publish();
        });
    }

    /** Casilla tocada: se guarda al momento y el calendario de detras vuelve a consultar. */
    public void setCalendarVisible(long calendarId, boolean visible) {
        executor.execute(() -> {
            synchronized (prefs) {
                Set<Long> ids = prefs.getVisibleCalendarIds();
                if (visible) ids.add(calendarId); else ids.remove(calendarId);
                prefs.setVisibleCalendarIds(ids);
            }
            repository.refresh();
            publish();
        });
    }

    public void dismissInvite() {
        executor.execute(() -> {
            prefs.setInviteDismissed(true);
            publish();
        });
    }
}
