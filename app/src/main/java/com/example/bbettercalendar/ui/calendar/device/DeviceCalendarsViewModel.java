package com.example.bbettercalendar.ui.calendar.device;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.devicecalendar.DeviceCalendar;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarPrefs;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarRepository;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarSource;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarWriter;
import com.example.bbettercalendar.devicecalendar.ExportTarget;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicLong;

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
        /** Calendarios en los que se puede escribir (los destinos posibles de «Guardar mis eventos»). */
        public final List<DeviceCalendar> writable;
        /** Donde se guardan los eventos nuevos; null = apagado (o sin permiso o destino). */
        @Nullable public final DeviceCalendar exportTarget;

        State(boolean granted, boolean deniedForGood, List<DeviceCalendarRow> rows,
              boolean inviteVisible, List<DeviceCalendar> writable,
              @Nullable DeviceCalendar exportTarget) {
            this.granted = granted;
            this.deniedForGood = deniedForGood;
            this.rows = rows;
            this.inviteVisible = inviteVisible;
            this.writable = writable;
            this.exportTarget = exportTarget;
        }
    }

    private final DeviceCalendarSource source;
    private final DeviceCalendarPrefs prefs;
    private final DeviceCalendarRepository repository;
    private final DeviceCalendarWriter writer;
    private final ExecutorService executor;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    // Numero de cada publish, tomado al empezar; solo se publica el ultimo tomado (como la
    // generacion de DeviceCalendarRepository): uno viejo que termina tarde no pisa a uno nuevo.
    private final AtomicLong publishSeq = new AtomicLong();
    private final Object postLock = new Object();
    private long lastPosted;
    // Solo se escribe desde el hilo principal (resultado de la peticion de permiso).
    private volatile boolean deniedForGood;
    // Ultimo permiso visto: pasar de no concedido a concedido (tambien desde los ajustes del sistema)
    // relanza la consulta de los rangos que el calendario tiene abiertos.
    private volatile boolean wasGranted;

    @Inject
    public DeviceCalendarsViewModel(DeviceCalendarSource source, DeviceCalendarPrefs prefs,
                                    DeviceCalendarRepository repository, DeviceCalendarWriter writer,
                                    @IoExecutor ExecutorService executor) {
        this.source = source;
        this.prefs = prefs;
        this.repository = repository;
        this.writer = writer;
        this.executor = executor;
    }

    public LiveData<State> getState() {
        return state;
    }

    /** Relee permiso, calendarios, casillas y descarte de la tarjeta. */
    public void reload() {
        executor.execute(this::publish);
    }

    /**
     * Una peticion que vuelve antes de esto no ha podido mostrar un dialogo (el sistema la rechaza
     * de golpe cuando ya no pregunta); una persona tarda mas en contestar. El viaje al sistema sin
     * dialogo tarda unos 330 ms en el emulador (medido), asi que el limite deja margen de sobra.
     */
    static final long IMMEDIATE_MS = 1500;

    /**
     * Denegado para siempre solo cuando el sistema ya no mostraria el dialogo: no concedido y la
     * explicacion (shouldShowRequestPermissionRationale) era true antes de pedir y false despues, o
     * la peticion volvio de golpe sin dialogo (marca user-fixed). Un primer dialogo cerrado con
     * atras o tocando fuera (rationale false antes y despues, tras un rato) no es permanente.
     */
    public static boolean isPermanentDenial(boolean granted, boolean rationaleBefore,
                                            boolean rationaleAfter, long elapsedMs) {
        if (granted) return false;
        if (rationaleBefore && !rationaleAfter) return true;
        return elapsedMs < IMMEDIATE_MS;
    }

    private void publish() {
        long seq = publishSeq.incrementAndGet();
        boolean granted = source.hasPermission();
        if (granted && !wasGranted) repository.refresh();
        wasGranted = granted;
        List<DeviceCalendarRow> rows = Collections.emptyList();
        List<DeviceCalendar> writable = Collections.emptyList();
        DeviceCalendar exportTarget = null;
        if (granted) {
            List<DeviceCalendar> calendars = source.calendars();
            Set<Long> ids = new HashSet<>();
            for (DeviceCalendar c : calendars) ids.add(c.id);
            synchronized (prefs) {
                // Lectura fallida (cursor nulo, SecurityException) = vacio: no se reconcilia con ella
                // o se borrarian los calendarios conocidos y los desmarcados (como el repositorio).
                if (!ids.isEmpty()) prefs.syncCalendars(ids);
                rows = DeviceCalendarRow.build(calendars, prefs.getVisibleCalendarIds());
                writable = ExportTarget.writable(calendars);
                if (prefs.isExportEnabled() && writer.hasPermission()) {
                    exportTarget = ExportTarget.chosen(calendars, prefs.getExportCalendarId());
                }
            }
        }
        boolean invite = !granted && !prefs.isInviteDismissed();
        State snapshot = new State(granted, !granted && deniedForGood, rows, invite, writable,
                exportTarget);
        synchronized (postLock) {
            if (seq <= lastPosted) return;
            lastPosted = seq;
            state.postValue(snapshot);
        }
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

    /** Hay permiso para escribir en el calendario (si no, la hoja lo pide antes de encender). */
    public boolean canWrite() {
        return writer.hasPermission();
    }

    /** Enciende «Guardar mis eventos» en el calendario {@code calendarId} (o cambia el destino). */
    public void enableExport(long calendarId) {
        executor.execute(() -> {
            prefs.setExportCalendarId(calendarId);
            prefs.setExportEnabled(true);
            publish();
        });
    }

    /** Los eventos nuevos se quedan en BBetter. Los que ya estan en el movil siguen alli. */
    public void disableExport() {
        executor.execute(() -> {
            prefs.setExportEnabled(false);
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
