package com.example.bbettercalendar.calendarEntries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.bbettercalendar.R;
import com.google.android.material.chip.Chip;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * El formulario de verdad cuando el sistema recrea la pantalla (giro, idioma, memoria): lo escrito y
 * los diálogos abiertos. Las filas que crea en la BD las borra al acabar.
 */
@RunWith(AndroidJUnit4.class)
public class AddEventActivityFormTest {

    private final AtomicInteger createdId = new AtomicInteger();
    private CalendarEntryDAO dao;

    @After
    public void borrarLaFila() {
        if (dao != null && createdId.get() != 0) {
            CalendarEntry entry = dao.getEventById(createdId.get());
            if (entry != null) dao.delete(entry);
        }
    }

    @Test
    public void altaDeTarea_loEscritoSobreviveALaRecreacion() {
        try (ActivityScenario<AddEventActivity> s = ActivityScenario.launch(taskIntent(0))) {
            AtomicReference<String> day = new AtomicReference<>();
            s.onActivity(a -> {
                ((EditText) a.findViewById(R.id.task_title)).setText("Tarea de prueba");
                a.findViewById(R.id.task_duration_50).performClick();
                a.findViewById(R.id.form_shortcut_tomorrow).performClick();
                a.OnSetNotifications(new boolean[]{false, false, true, false, false, false, false});
                day.set(text(a, R.id.task_start_date));
            });
            s.recreate();
            s.onActivity(a -> {
                assertEquals("Tarea de prueba", text(a, R.id.task_title));
                assertTrue(((Chip) a.findViewById(R.id.task_duration_50)).isChecked());
                assertEquals(day.get(), text(a, R.id.task_start_date));
                assertNotNull(a.findViewById(R.id.event_notification_text));
            });
        }
    }

    @Test
    public void descripcionAbierta_trasRecrear_aceptarLaGuarda() {
        try (ActivityScenario<AddEventActivity> s = ActivityScenario.launch(taskIntent(0))) {
            s.onActivity(a -> a.findViewById(R.id.task_description_layout).performClick());
            s.onActivity(a -> ((EditText) popup(a, R.id.popup_description_edit_text)).setText("Con nota"));
            s.recreate();
            s.onActivity(a -> popup(a, R.id.okButton).performClick());
            s.onActivity(a -> assertEquals("Con nota", text(a, R.id.task_description)));
        }
    }

    @Test
    public void avisosAbiertos_trasRecrear_guardarLosPone() {
        try (ActivityScenario<AddEventActivity> s = ActivityScenario.launch(taskIntent(0))) {
            s.onActivity(a -> {
                a.OnSetNotifications(new boolean[7]);
                a.findViewById(R.id.task_notification_1).performClick();
            });
            s.onActivity(a -> popup(a, R.id.notifications_popup_row_1h).performClick());
            s.recreate();
            s.onActivity(a -> popup(a, R.id.btnSaveNotificationsPopup).performClick());
            s.onActivity(a -> assertNotNull(a.findViewById(R.id.event_notification_text)));
        }
    }

    @Test
    public void repetirAbierto_trasRecrear_conservaLoElegido() {
        try (ActivityScenario<AddEventActivity> s = ActivityScenario.launch(taskIntent(0))) {
            AtomicReference<String> none = new AtomicReference<>();
            s.onActivity(a -> {
                none.set(text(a, R.id.task_repetition_text));
                a.findViewById(R.id.task_repetition_layout).performClick();
            });
            s.onActivity(a -> popup(a, R.id.repetition_popup_row_daily).performClick());
            s.recreate();
            s.onActivity(a -> popup(a, R.id.repetition_popup_confirm).performClick());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            s.onActivity(a -> assertNotEquals(none.get(), text(a, R.id.task_repetition_text)));
        }
    }

    @Test
    public void editarSinFecha_repetirYQuitarlo_vuelveASinFecha() {
        editUndated(s -> {
            AtomicReference<String> noDate = new AtomicReference<>();
            s.onActivity(a -> {
                noDate.set(text(a, R.id.task_start_date));
                a.OnClosePopup(com.example.bbettercalendar.popups.PopupHelper.REPETITION_POPUP,
                        new com.example.bbettercalendar.popups.RepetitionSpec(
                                com.example.bbettercalendar.popups.RepetitionOptions.DAILY, 1, 0));
                assertNotEquals(noDate.get(), text(a, R.id.task_start_date));
            });
            s.recreate();
            waitForForm(s);
            s.onActivity(a -> {
                assertNotEquals(noDate.get(), text(a, R.id.task_start_date));
                a.OnClosePopup(com.example.bbettercalendar.popups.PopupHelper.REPETITION_POPUP,
                        com.example.bbettercalendar.popups.RepetitionSpec.none());
                assertEquals(noDate.get(), text(a, R.id.task_start_date));
            });
        });
    }

    @Test
    public void editarSinFecha_diaYAviso_poneLas17() {
        editUndated(s -> s.onActivity(a -> {
            a.findViewById(R.id.form_shortcut_tomorrow).performClick();
            assertEquals(a.getString(R.string.form_time_none), text(a, R.id.task_start_hour));
            a.OnSetNotifications(new boolean[]{false, true, false, false, false, false, false});
            assertEquals("17:00", text(a, R.id.task_start_hour));
        }));
    }

    @Test
    public void editarSinFecha_avisoYLuegoDia_poneLas17() {
        editUndated(s -> s.onActivity(a -> {
            a.OnSetNotifications(new boolean[]{false, true, false, false, false, false, false});
            a.findViewById(R.id.form_shortcut_tomorrow).performClick();
            assertEquals("17:00", text(a, R.id.task_start_hour));
        }));
    }

    private interface Flow {
        void run(ActivityScenario<AddEventActivity> s);
    }

    /** Crea una tarea sin día en la BD de la app y abre el formulario para editarla. */
    private void editUndated(Flow flow) {
        try (ActivityScenario<AddEventActivity> s = ActivityScenario.launch(taskIntent(0))) {
            s.onActivity(a -> dao = a.calendarEntryDAO);
        }
        createdId.set((int) dao.insert(new CalendarEntry.EventBuilder().setEventTitle("Sin fecha")
                .setEventType(AddEventActivity.TYPE_TASK).build()));
        try (ActivityScenario<AddEventActivity> s = ActivityScenario.launch(taskIntent(createdId.get()))) {
            waitForForm(s);
            flow.run(s);
        }
    }

    private static void waitForForm(ActivityScenario<AddEventActivity> s) {
        AtomicReference<String> title = new AtomicReference<>("");
        for (int i = 0; i < 50 && title.get().isEmpty(); i++) {
            SystemClock.sleep(100);
            s.onActivity(a -> title.set(text(a, R.id.task_title)));
        }
        assertEquals("Sin fecha", title.get());
    }

    private static Intent taskIntent(int editId) {
        return new Intent(ApplicationProvider.getApplicationContext(), AddEventActivity.class)
                .putExtra("entry", AddEventActivity.TYPE_TASK)
                .putExtra(AddEventActivity.EXTRA_ENTRY_ID, editId);
    }

    private static View popup(AddEventActivity a, int viewId) {
        a.getSupportFragmentManager().executePendingTransactions();
        Fragment popup = a.getSupportFragmentManager().findFragmentByTag("popup_tag");
        assertNotNull(popup);
        return popup.requireView().findViewById(viewId);
    }

    private static String text(AddEventActivity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }
}
