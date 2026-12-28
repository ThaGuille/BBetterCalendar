package com.example.bbettercalendar.calendarEntries;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarWriter;
import com.example.bbettercalendar.helpers.OnToolBarListener;
import com.example.bbettercalendar.helpers.ToolbarHelper;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.EntryNotices;
import com.example.bbettercalendar.notifications.NotificationOffsets;
import com.example.bbettercalendar.notifications.NotificationPrefs;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.popups.DescriptionPopup;
import com.example.bbettercalendar.popups.NotificationsPopup;
import com.example.bbettercalendar.popups.OnNotificationsPopupListener;
import com.example.bbettercalendar.popups.OnPopupListener;
import com.example.bbettercalendar.popups.PopupHelper;
import com.example.bbettercalendar.popups.RepetitionOptions;
import com.example.bbettercalendar.popups.RepetitionPopup;
import com.example.bbettercalendar.popups.RepetitionSpec;
import com.example.bbettercalendar.projects.TaskAlarms;
import com.example.bbettercalendar.projects.TransactionRunner;
import com.example.bbettercalendar.ui.calendar.detail.CalendarItemTexts;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.widget.SegmentedControlView;
import com.example.bbettercalendar.ui.projects.picker.PickerLabels;
import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.text.SimpleDateFormat;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Formulario del Calendario para crear o EDITAR un evento o una tarea. Cambia de layout según el
 * tipo. Con {@link #EXTRA_ENTRY_ID} abre una entrada que ya existe: la carga fuera del hilo
 * principal, rellena el formulario y al guardar reescribe esa misma fila conservando lo que el
 * formulario no enseña (proyecto, serie, prioridad, etiqueta, sección, nota al completar...).
 *
 * <p>Tareas: día, hora de empezar y fecha límite tienen cada uno su fila; la duración es la meta de
 * Focus de la tarea y se elige con los valores del temporizador ({@link EntryFormRules}).
 */
@AndroidEntryPoint
public class AddEventActivity extends AppCompatActivity implements OnToolBarListener, OnNotificationsPopupListener,
        OnPopupListener<Object>, View.OnClickListener {

    @Inject TaskAlarms taskAlarms;
    @Inject PermissionGate permissionGate;
    @Inject TransactionRunner transaction;
    @Inject @IoExecutor ExecutorService ioExecutor;
    @Inject DeviceCalendarWriter phoneCalendar;

    public static final int CLOSE_AND_SAVE = 1;
    public static final int CLOSE = 2;
    private final int START = 10;
    private final int END = 11;

    public static final int TYPE_EVENT = 1;
    public static final int TYPE_TASK = 2;
    public static final int TYPE_NOTIFICATION = 3;

    public static final String EXTRA_PRESELECTED_DATE_MILLIS = "preselected_date_millis";
    // Título tecleado en el quick-add de Home antes de saltar a "More options" (spec tasks-home-today).
    public static final String EXTRA_PREFILL_TITLE = "prefill_title";
    // Proyecto dueño del item cuando se llega aquí desde el "More options" del quick-add de un
    // proyecto (spec projects-mvp): sin esto la tarea se guardaba suelta, fuera del proyecto.
    public static final String EXTRA_PROJECT_ID = "project_id";
    // Modo edición: id de la fila a editar (el tipo viaja en "entry", como en el alta).
    public static final String EXTRA_ENTRY_ID = "edit_entry_id";
    private static final String STATE_FORM = "form_state";
    private final String TAG = "AddEventActivityTag";

    private static final int[] DURATION_CHIP_IDS = {
            R.id.task_duration_none, R.id.task_duration_25, R.id.task_duration_50,
            R.id.task_duration_90, R.id.task_duration_120
    };

    private boolean[] createdNotificationLayouts = new boolean[7];
    private View[] createdNotificationViews = new View[7];
    private int indexLayout=0;

    private ToolbarHelper toolbarHelper;
    @Inject CalendarEntryDAO calendarEntryDAO;

    private CalendarEntry.EventBuilder eventBuilder;
    // Recurrencia elegida en el RepetitionPopup (spec tasks-recurrence). Sólo aplica a TYPE_TASK.
    private RepetitionSpec repetitionSpec = RepetitionSpec.none();
    private NotificationsPopup notificationsPopup = new NotificationsPopup();
    private RepetitionPopup repetitionPopup = new RepetitionPopup();
    private DescriptionPopup descriptionPopup = new DescriptionPopup();
    private int layoutType;
    // 0 = alta normal; si no, el proyecto al que pertenece la entrada creada.
    private int projectId = 0;
    // 0 = alta; si no, la fila que se está editando.
    private int editEntryId = 0;
    // Edición: la fila ya está cargada en el formulario (hasta entonces no se puede guardar).
    private boolean editLoaded;
    // Edición de una ocurrencia de una serie: «Repetir» se enseña pero no se cambia desde aquí.
    private boolean repetitionLocked;

    private EditText titleView;
    private TextView descriptionView;
    private TextView startDateView;
    private TextView startTimeView;
    private TextView endDateView;
    private TextView endTimeView;
    private TextView notificationsView = null;  //todo IMPORTANT cambiar View por Layout cuando haga falta
    private LinearLayout repetitionView = null;
    private TextView repetitionTextView = null;
    private LinearLayout descriptionLayout = null;
    private LinearLayout optionsCard;
    private SegmentedControlView formTypeSelector;
    private Button saveButton;
    private TextView formErrorView;
    // Tarea: duración (= meta de Focus) y fecha límite.
    private final Chip[] durationChips = new Chip[DURATION_CHIP_IDS.length];
    private Chip durationOtherChip;
    private TextView durationValueView;
    private TextView deadlineValueView;
    private View deadlineRowView;
    private View deadlineClearView;
    private View deadlineArrowView;
    // u14: fecha y hora del formulario (la fuente de verdad); el builder las recibe al guardar.
    // Un evento nuevo dura 1 h por defecto, asi la fila "Termina" nunca esta vacia.
    private Calendar formStart;
    private Calendar formEnd;
    // Minutos de duración de la tarea (0 = ninguna) y su fecha límite (0 = sin fecha).
    private int durationMinutes;
    private long deadlineMillis;
    // Edición: la duración que enseñaba el formulario al abrir, y si la tarea no tenía día.
    private int loadedDurationMinutes;
    private boolean undated;
    // El día lo puso «Repetir», no el usuario: si quita la repetición, la tarea vuelve a no tener día.
    private boolean datedByRepeat;
    // Lo escrito antes de que el sistema recreara la pantalla; se aplica cuando el formulario está listo.
    @Nullable private Bundle pendingForm;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        // Tema Theme.BBetter.NoActionBar desde el manifest (u5: sin setTheme en ejecución).
        super.onCreate(savedInstanceState);
        InsetsHelper.enableEdgeToEdge(this);

        Intent intent = getIntent();
        layoutType = intent.getIntExtra("entry", TYPE_EVENT); //todo algo esta mal con esto
        editEntryId = intent.getIntExtra(EXTRA_ENTRY_ID, 0);
        pendingForm = savedInstanceState != null ? savedInstanceState.getBundle(STATE_FORM) : null;
        if (pendingForm != null) layoutType = pendingForm.getInt("type", layoutType);

        // El día preseleccionado (p. ej. "+" de un día del mes) llega a medianoche: el formulario
        // nace con una hora útil (EntryFormRules.defaultStart), no con las 00:00.
        long preselectedMillis = intent.getLongExtra(EXTRA_PRESELECTED_DATE_MILLIS, -1L);
        formStart = Calendar.getInstance();
        formStart.setTimeInMillis(EntryFormRules.defaultStart(preselectedMillis,
                System.currentTimeMillis(), TimeZone.getDefault()));
        formEnd = (Calendar) formStart.clone();
        formEnd.add(Calendar.HOUR_OF_DAY, 1);
        // Cargar el layout adecuado
        setContentView(layoutType == TYPE_TASK ? R.layout.activity_create_task
                : R.layout.activity_create_event); //todo layout propio de recordatorios

        InsetsHelper.applyToContent(this);

        // Inicializar componentes comunes y específicos del layout
        eventBuilder = new CalendarEntry.EventBuilder();
        toolbarHelper = new ToolbarHelper(this, this, getMenuInflater(), R.id.toolbar_close_or_save, false);
        toolbarHelper.setOnToolbarListener(this);
        initializeComponents(layoutType);

        projectId = intent.getIntExtra(EXTRA_PROJECT_ID, 0);

        adoptRestoredPopups();
        notificationsPopup.setOnNotificationsPopupListener(this);
        repetitionPopup.setOnPopupListener(this);
        descriptionPopup.setOnPopupListener(this);

        if (editEntryId != 0) {
            loadForEdit();
            return;
        }

        applyDefaultReminder();
        String prefillTitle = intent.getStringExtra(EXTRA_PREFILL_TITLE);
        if (prefillTitle != null && !prefillTitle.isEmpty() && titleView != null) {
            titleView.setText(prefillTitle);
        }
        restoreForm();
    }

    // Tras una recreación el sistema vuelve a crear el diálogo que estuviera abierto, sin sus listeners:
    // las hojas propias se reutilizan (conservan lo elegido) y los selectores de Material, que no
    // devolverían su elección a nadie, se cierran.
    private void adoptRestoredPopups() {
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            if (f instanceof NotificationsPopup) {
                notificationsPopup = (NotificationsPopup) f;
            } else if (f instanceof RepetitionPopup) {
                repetitionPopup = (RepetitionPopup) f;
            } else if (f instanceof DescriptionPopup) {
                descriptionPopup = (DescriptionPopup) f;
            } else if (f instanceof MaterialTimePicker || f instanceof MaterialDatePicker) {
                ((DialogFragment) f).dismissAllowingStateLoss();
            }
        }
    }

    // Lo que el usuario ha escrito y aún no está en la BD. Sin la fila cargada no hay nada suyo que
    // guardar, salvo lo que ya venía de una recreación anterior.
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (editEntryId != 0 && !editLoaded) {
            if (pendingForm != null) outState.putBundle(STATE_FORM, pendingForm);
            return;
        }
        Bundle form = new Bundle();
        form.putInt("type", layoutType);
        form.putString("title", titleView.getText().toString());
        form.putString("description", eventBuilder.getEventDescription());
        form.putLong("start", formStart.getTimeInMillis());
        form.putLong("end", formEnd.getTimeInMillis());
        form.putBoolean("undated", undated);
        form.putBoolean("datedByRepeat", datedByRepeat);
        form.putInt("duration", durationMinutes);
        form.putLong("deadline", deadlineMillis);
        form.putBooleanArray("notifications", eventBuilder.getEventNotifications().clone());
        if (!repetitionLocked) form.putSerializable("repetition", repetitionSpec);
        outState.putBundle(STATE_FORM, form);
    }

    private void restoreForm() {
        Bundle form = pendingForm;
        if (form == null) return;
        pendingForm = null;
        formStart.setTimeInMillis(form.getLong("start"));
        formEnd.setTimeInMillis(form.getLong("end"));
        undated = form.getBoolean("undated");
        datedByRepeat = form.getBoolean("datedByRepeat");
        durationMinutes = form.getInt("duration");
        deadlineMillis = form.getLong("deadline");
        String description = form.getString("description");
        eventBuilder.setEventDescription(description);
        descriptionPopup.setInitialText(description);
        if (description != null) descriptionView.setText(description);
        showNotifications(form.getBooleanArray("notifications"));
        Object repetition = form.getSerializable("repetition");
        if (repetition != null && !repetitionLocked) {
            OnClosePopup(PopupHelper.REPETITION_POPUP, repetition);
        }
        titleView.setText(form.getString("title"));
        titleView.setSelection(titleView.getText().length());
        renderForm();
    }

    //se puede hacer con ifs para juntar codigo común entre varios
    private void initializeComponents(int layoutType) {
        this.layoutType = layoutType;
        eventBuilder.setEventType(layoutType);
        Button btnSaveEvent = findViewById(R.id.btnSaveEvent);
        saveButton = btnSaveEvent;
        ImageButton btnClose = findViewById(R.id.btnClose);
        TextView toolbarTitle = findViewById(R.id.toolbarText);
        Toolbar toolbar = findViewById(R.id.toolbar_close_or_save);
        setSupportActionBar(toolbar);
        List<View> toolbarElements = new ArrayList<>();
        toolbarElements.add(btnSaveEvent);
        toolbarElements.add(btnClose);

        toolbarHelper.setToolbarElements(toolbarElements);
        // Aquí puedes inicializar componentes comunes y específicos de cada layout
        switch (layoutType) {
            case TYPE_TASK:
                // Position inside options_card where new notification rows are inserted:
                // 0=task_repetition_layout, 1=divider, 2=task_notifications_layout,
                // 3=divider, 4=task_description_layout.
                // Insert at 3 so injected rows sit between the notifications row and the divider.
                indexLayout=3;
                titleView = findViewById(R.id.task_title);
                descriptionView = findViewById(R.id.task_description);
                startDateView = findViewById(R.id.task_start_date);
                startTimeView = findViewById(R.id.task_start_hour);

                endDateView = null;
                endTimeView = null;
                notificationsView = findViewById(R.id.task_notification_1);
                repetitionView = findViewById(R.id.task_repetition_layout);
                repetitionTextView = findViewById(R.id.task_repetition_text);
                repetitionTextView.setText(RepetitionOptions.labelResIdFor(eventBuilder.getEventRepetition()));
                descriptionLayout = findViewById(R.id.task_description_layout);
                optionsCard = findViewById(R.id.options_card);

                // La fila entera abre su selector, no solo el valor.
                findViewById(R.id.task_start_date_layout).setOnClickListener(v -> openDatePicker(START));
                findViewById(R.id.task_start_hour_layout).setOnClickListener(v -> openHourPicker(START));
                notificationsView.setOnClickListener(this);
                repetitionView.setOnClickListener(this);
                descriptionLayout.setOnClickListener(this);
                setUpTaskDuration();
                setUpTaskDeadline();
                toolbarTitle.setText(R.string.task);

                eventBuilder.setEventType(TYPE_TASK);
                break;
            case TYPE_EVENT:
            default:
                titleView = findViewById(R.id.event_title);
                descriptionView = findViewById(R.id.event_description);
                startDateView = findViewById(R.id.event_start_date);
                startTimeView = findViewById(R.id.event_start_hour);
                endDateView = findViewById(R.id.event_end_date);
                endTimeView = findViewById(R.id.event_end_hour);
                notificationsView = findViewById(R.id.event_notification_1);
                repetitionView = null;
                repetitionTextView = null;
                descriptionLayout = findViewById(R.id.event_description_layout);
                optionsCard = findViewById(R.id.options_card);
                durationValueView = null;
                deadlineValueView = null;

                startTimeView.setOnClickListener(this);
                endTimeView.setOnClickListener(this);
                endDateView.setOnClickListener(this);
                startDateView.setOnClickListener(this);
                notificationsView.setOnClickListener(this);
                descriptionLayout.setOnClickListener(this);
                // Position inside options_card where new notification rows are inserted:
                // 0=event_notifications_layout, 1=divider, 2=event_description_layout.
                // Insert at 1 so injected rows sit between the notifications row and the divider.
                indexLayout=1;

                eventBuilder.setEventType(TYPE_EVENT);

                toolbarTitle.setText(R.string.event);

                break;
        }
        setUpFormChrome();
    }

    /** Chips de duración: los valores del temporizador de Focus y «Otra» (mismo selector que la hora). */
    private void setUpTaskDuration() {
        durationValueView = findViewById(R.id.task_duration_value);
        for (int i = 0; i < DURATION_CHIP_IDS.length; i++) {
            final int minutes = EntryFormRules.DURATION_PRESETS[i];
            durationChips[i] = findViewById(DURATION_CHIP_IDS[i]);
            if (minutes > 0) durationChips[i].setText(PickerLabels.durationLabel(minutes));
            durationChips[i].setOnClickListener(v -> {
                durationMinutes = minutes;
                renderForm();
            });
        }
        durationOtherChip = findViewById(R.id.task_duration_other);
        durationOtherChip.setOnClickListener(v -> {
            renderForm(); // el toque lo marcó: hasta que se elija un valor sigue como estaba
            openDurationPicker();
        });
    }

    private void setUpTaskDeadline() {
        deadlineValueView = findViewById(R.id.task_deadline_value);
        deadlineClearView = findViewById(R.id.task_deadline_clear);
        deadlineArrowView = findViewById(R.id.task_deadline_arrow);
        deadlineRowView = findViewById(R.id.task_deadline_layout);
        deadlineRowView.setOnClickListener(v -> openDeadlinePicker());
        deadlineClearView.setOnClickListener(v -> {
            deadlineMillis = 0L;
            renderForm();
        });
    }

    /** u14: selector con píldora, atajos de fecha, error en línea y "Guardar" según el validador. */
    private void setUpFormChrome() {
        formTypeSelector = findViewById(R.id.form_type_selector);
        formTypeSelector.setItemEnabled(2, false); // Recordatorio: aún no existe
        formTypeSelector.setSelectedIndex(layoutType == TYPE_TASK ? 1 : 0);
        formTypeSelector.setOnSegmentSelectedListener((view, index) -> {
            final int target = index == 1 ? TYPE_TASK : TYPE_EVENT;
            if (target == layoutType) return;
            // Se deja correr el deslizamiento de la píldora antes de re-inflar el formulario.
            long delay = Motion.enabled(this) ? 280L : 0L;
            view.postDelayed(() -> {
                if (!isFinishing() && target != layoutType) switchLayout(target);
            }, delay);
        });
        if (editEntryId != 0) {
            // Al editar no se cambia de tipo: una tarea no se convierte en evento ni al revés.
            formTypeSelector.setVisibility(View.GONE);
            ((TextView) findViewById(R.id.form_headline)).setText(layoutType == TYPE_TASK
                    ? R.string.form_headline_edit_task : R.string.form_headline_edit_event);
        }

        formErrorView = findViewById(R.id.form_error);
        findViewById(R.id.form_shortcut_today).setOnClickListener(v -> applyShortcut(0));
        findViewById(R.id.form_shortcut_tomorrow).setOnClickListener(v -> applyShortcut(1));
        findViewById(R.id.form_shortcut_plus_hour).setOnClickListener(v -> applyShortcut(-1));

        titleView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { renderForm(); }
        });
        renderForm();
    }

    /** 0 = hoy, 1 = mañana (fecha de inicio); -1 = inicio dentro de 1 h. Un evento conserva su duración. */
    private void applyShortcut(int daysFromToday) {
        long duration = Math.max(0L, formEnd.getTimeInMillis() - formStart.getTimeInMillis());
        Calendar now = Calendar.getInstance();
        if (daysFromToday < 0) {
            now.add(Calendar.HOUR_OF_DAY, 1);
            now.set(Calendar.SECOND, 0);
            now.set(Calendar.MILLISECOND, 0);
            formStart.setTimeInMillis(now.getTimeInMillis());
        } else {
            now.add(Calendar.DAY_OF_MONTH, daysFromToday);
            formStart.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        }
        onDayChosen();
        formEnd.setTimeInMillis(formStart.getTimeInMillis() + duration);
        renderForm();
    }

    private void onDayChosen() {
        undated = false;
        datedByRepeat = false;
        ensureReminderTime();
    }

    // Una tarea con día y sin hora se guarda a las 00:00: un aviso «10 min antes» saltaría la noche
    // anterior (o nunca, si es hoy). Con avisos pasa a las 17:00, como en Proyectos (TaskDraft), y el
    // formulario lo enseña para que se pueda cambiar.
    private void ensureReminderTime() {
        if (undated || !isTimeless(formStart)) return;
        formStart.setTimeInMillis(EntryFormRules.startWithReminder(formStart.getTimeInMillis(),
                eventBuilder.getEventNotifications(), TimeZone.getDefault()));
    }

    /** Pinta fechas, horas, duración y fecha límite, el error de fin anterior al inicio y "Guardar". */
    private void renderForm() {
        if (startDateView == null || formStart == null) return;
        startDateView.setText(undated ? getString(R.string.form_deadline_none)
                : formatDate(formStart.getTimeInMillis()));
        startTimeView.setText(undated ? "" : isTimeless(formStart)
                ? getString(R.string.form_time_none) : formatTime(formStart));
        boolean hasEnd = endDateView != null && endTimeView != null;
        if (hasEnd) {
            endDateView.setText(formatDate(formEnd.getTimeInMillis()));
            endTimeView.setText(formatTime(formEnd));
        }
        if (durationValueView != null) {
            boolean preset = EntryFormRules.isDurationPreset(durationMinutes);
            for (int i = 0; i < durationChips.length; i++) {
                durationChips[i].setChecked(durationMinutes == EntryFormRules.DURATION_PRESETS[i]);
            }
            durationOtherChip.setChecked(!preset);
            durationValueView.setText(durationMinutes > 0 ? PickerLabels.durationLabel(durationMinutes) : "");
        }
        if (deadlineValueView != null) {
            // Una tarea NUEVA que se repite se guarda como plantilla, y una serie no lleva fecha
            // límite (es un instante; cada ocurrencia la heredaría): la fila se apaga, pero el valor
            // elegido se conserva por si se quita «Repetir». Al editar, la fila es una ocurrencia y
            // sí puede tenerla.
            boolean allowed = editEntryId != 0 || repetitionSpec == null || !repetitionSpec.repeats();
            boolean has = allowed && deadlineMillis > 0L;
            deadlineValueView.setText(has ? formatDate(deadlineMillis) : getString(R.string.form_deadline_none));
            deadlineClearView.setVisibility(has ? View.VISIBLE : View.GONE);
            deadlineArrowView.setVisibility(has ? View.GONE : View.VISIBLE);
            deadlineRowView.setEnabled(allowed);
            deadlineRowView.setAlpha(allowed ? 1f : 0.4f);
        }
        EventFormValidator.Result result = EventFormValidator.validate(
                titleView != null ? titleView.getText().toString() : "",
                hasEnd, formStart.getTimeInMillis(), formEnd.getTimeInMillis());
        if (formErrorView != null) {
            formErrorView.setVisibility(result.endBeforeStart ? View.VISIBLE : View.GONE);
        }
        if (saveButton != null) {
            boolean canSave = result.canSave() && (editEntryId == 0 || editLoaded);
            saveButton.setEnabled(canSave);
            saveButton.setAlpha(canSave ? 1f : 0.4f);
        }
    }

    // Una tarea a las 00:00 es una tarea sin hora; en un evento las 00:00 son una hora como otra.
    private boolean isTimeless(Calendar c) {
        return layoutType == TYPE_TASK
                && !CalendarItemTexts.hasTimeOfDay(c.getTimeInMillis(), TimeZone.getDefault());
    }

    private String formatDate(long millis) {
        return DateUtils.formatDateTime(this, millis,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_ALL);
    }

    private String formatTime(Calendar c) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(c.getTime());
    }


    // Recordatorio por defecto (plan sistema-notificaciones A1): la entrada nueva sale con el offset
    // de NotificationPrefs ya marcado, visible en el formulario y desmarcable. El formulario siempre
    // tiene hora de inicio (formStart), así que no hay caso "sin hora" que excluir aquí.
    private void applyDefaultReminder() {
        int idx = NotificationPrefs.from(this)
                .getDefaultReminderOffsetIndex();
        if (idx < 0 || idx >= createdNotificationLayouts.length || optionsCard == null) return;
        boolean[] defaults = new boolean[createdNotificationLayouts.length];
        defaults[idx] = true;
        showNotifications(defaults);
    }

    // ---- Edición ----

    // Lee la fila (y la plantilla de su serie, si la tiene) fuera del hilo principal y rellena el
    // formulario. Si la fila ya no existe, avisa y cierra.
    private void loadForEdit() {
        ioExecutor.execute(() -> {
            CalendarEntry entry = calendarEntryDAO.getEventById(editEntryId);
            CalendarEntry template = entry != null && entry.getTemplateId() != 0
                    ? calendarEntryDAO.getEventById(entry.getTemplateId()) : null;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (entry == null) {
                    Toast.makeText(this, R.string.form_edit_missing, Toast.LENGTH_SHORT).show();
                    quit();
                    return;
                }
                applyExisting(entry, template);
            });
        });
    }

    private void applyExisting(CalendarEntry entry, @Nullable CalendarEntry template) {
        projectId = entry.getProjectId();
        // Una tarea sin día (de un proyecto; llega aquí por su fecha límite) sigue sin día mientras
        // no se le elija uno: el formulario enseña «Sin fecha» y al guardar no se lo inventa.
        undated = entry.getStartMillis() <= 0L;
        // Al elegirle un día nace sin hora (00:00, la convención de toda la app), no con la de ahora.
        long start = undated ? EntryFormRules.startOfDay(formStart.getTimeInMillis(), TimeZone.getDefault())
                : entry.getStartMillis();
        formStart.setTimeInMillis(start);
        formEnd.setTimeInMillis(Math.max(start, entry.getEndMillis()));
        durationMinutes = EntryFormRules.durationMinutes(entry.getDuration());
        if (durationMinutes == 0) durationMinutes = Math.max(0, entry.getTargetMinutes());
        // Lo que el formulario enseña al abrir: si al guardar sigue igual, duración y meta no se tocan.
        loadedDurationMinutes = durationMinutes;
        deadlineMillis = entry.getDeadlineMillis();

        eventBuilder.setEventDescription(entry.getDescription());
        if (entry.getDescription() != null) descriptionView.setText(entry.getDescription());
        descriptionPopup.setInitialText(entry.getDescription());
        showNotifications(NotificationsPopup.copyToSeven(entry.getNotifications()));

        if (repetitionTextView != null) {
            boolean inSeries = entry.isTemplate() || (template != null && template.isTemplate()
                    && template.getRepetition() != RepetitionOptions.NONE);
            if (inSeries) {
                // Una ocurrencia se edita sola; su «Repetir» es de la serie y aquí solo se enseña.
                CalendarEntry series = entry.isTemplate() ? entry : template;
                RepetitionSpec spec = new RepetitionSpec(series.getRepetition(),
                        Math.max(1, series.getRepetitionInterval()), series.getRepetitionDays());
                repetitionTextView.setText(getString(R.string.form_repeat_series_note, spec.describe(this)));
                repetitionLocked = true;
                repetitionView.setEnabled(false);
                repetitionView.setAlpha(0.6f);
            }
        }
        editLoaded = true;
        titleView.setText(entry.getTitle());
        titleView.setSelection(titleView.getText().length());
        renderForm();
        restoreForm();
    }

    // Reescribe la fila editada. Lo que el formulario no enseña se conserva de la fila tal y como
    // está AHORA en la BD (se relee en el executor): proyecto, serie, hecho, prioridad, etiqueta...
    private void saveEdit() {
        final EntryEdits.Form form = new EntryEdits.Form();
        form.title = titleView.getText().toString();
        form.description = eventBuilder.getEventDescription();
        form.start = (Calendar) formStart.clone();
        form.end = (Calendar) formEnd.clone();
        form.undated = undated;
        form.durationMinutes = durationMinutes;
        form.durationTouched = durationMinutes != loadedDurationMinutes;
        form.deadlineMillis = deadlineMillis;
        form.notifications = eventBuilder.getEventNotifications().clone();
        if (!repetitionLocked && repetitionSpec != null) form.repetition = repetitionSpec;
        saveButton.setEnabled(false);
        ioExecutor.execute(() -> {
            boolean saved = false;
            try {
                saved = writeEdit(form);
            } catch (Exception e) {
                Log.e(TAG, "edit failed for entry " + editEntryId, e);
            }
            final boolean ok = saved;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!ok) {
                    // No se cierra como si se hubiera guardado: el formulario sigue con lo escrito.
                    Toast.makeText(this, R.string.form_edit_failed, Toast.LENGTH_SHORT).show();
                    renderForm();
                    return;
                }
                setResult(Activity.RESULT_OK, new Intent());
                finish();
            });
        });
    }

    // La escritura de saveEdit, fuera del hilo principal. false si la fila ya no existe.
    private boolean writeEdit(EntryEdits.Form form) {
        CalendarEntry existing = calendarEntryDAO.getEventById(editEntryId);
        if (existing == null) return false;
        final CalendarEntry entry = EntryEdits.rewrite(existing, form);
        if (existing.isInPhone()) {
            // Primero el móvil: si se escribiera antes la fila, LinkReconciler podría devolverle lo de allí.
            if (phoneCalendar.update(existing, entry)) {
                entry.setExternalBeginMillis(entry.getStartMillis());
            } else {
                // No se ha podido (permiso retirado, evento borrado allí): la fila se suelta, y así no
                // vuelve a coger los datos viejos del móvil.
                entry.setExternalEventId(0L);
                entry.setExternalSyncId(null);
                entry.setExportedToPhone(false);
                toastPhoneCalendarFailed();
            }
        } else if (existing.getExternalSyncId() != null) {
            // Se perdió el vínculo y ahora se cambia aquí: ya no vuelve a coger lo que hubiera en el móvil.
            entry.setExternalSyncId(null);
            entry.setExportedToPhone(false);
        }
        // Una tarea suelta a la que ahora se le pone «Repetir»: nace su serie. Esta fila es la
        // primera ocurrencia (conserva su visibilidad y su fecha límite).
        CalendarEntry oldTemplate = existing.getTemplateId() != 0
                ? calendarEntryDAO.getEventById(existing.getTemplateId()) : null;
        final boolean startsSeries = EntryEdits.startsSeries(existing, oldTemplate, form);
        final int[] newTemplateId = {0};
        // Plantilla y fila en una transacción: si la fila no se escribe, no queda una serie huérfana.
        transaction.run(() -> {
            if (startsSeries) {
                newTemplateId[0] = (int) calendarEntryDAO.insert(EntryEdits.newTemplate(entry, form));
                entry.setTemplateId(newTemplateId[0]);
            }
            calendarEntryDAO.update(entry);
        });
        taskAlarms.onTaskSaved(entry);
        askForNoticesIfNeeded(entry);
        if (newTemplateId[0] != 0) {
            new RecurrenceMaterializer(getApplicationContext(), calendarEntryDAO)
                    .materializeTemplate(newTemplateId[0]);
        }
        return true;
    }

    private void saveAndQuit(){
        if (editEntryId != 0) {
            if (editLoaded) saveEdit();
            return;
        }
        eventBuilder.setEventTitle(titleView.getText().toString());
        if (projectId != 0) {
            eventBuilder.setEventProjectId(projectId);
        }

        // La fecha y hora que muestra el formulario son las que se guardan: sin ellas startMillis
        // quedaría a 0 — invisible para todas las queries por rango (mes del calendario y Home).
        eventBuilder.setEventStartDayAndHour((Calendar) formStart.clone());
        if (layoutType == TYPE_EVENT) {
            eventBuilder.setEventEndDayAndHour((Calendar) formEnd.clone());
        }

        if(layoutType==AddEventActivity.TYPE_TASK){
            // La duración de una tarea es su meta de Focus (como en el quick-add de Home): al
            // cumplirla enfocando, la tarea se completa sola.
            eventBuilder.setEventDuration(durationMinutes * 60_000);
            eventBuilder.setEventTargetMinutes(durationMinutes);
            // Recurrencia (spec tasks-recurrence): una tarea que se repite se guarda como PLANTILLA;
            // sus ocurrencias (con sus propios recordatorios) las crea el materializador, no esta fila.
            if (repetitionSpec != null && repetitionSpec.repeats()) {
                eventBuilder.setEventRepetition(repetitionSpec.repetition);
                eventBuilder.setEventRepetitionInterval(repetitionSpec.interval);
                eventBuilder.setEventRepetitionDays(repetitionSpec.daysMask);
                eventBuilder.setEventIsTemplate(true);
                // La plantilla lleva el flag; las ocurrencias lo heredan en el materializador
                // (spec recurrence-calendar-visibility).
                eventBuilder.setEventHiddenInCalendar(repetitionSpec.hidesFromCalendar());
                // Una fecha límite es un instante: una serie no la lleva (cada ocurrencia la heredaría).
                eventBuilder.setEventDeadlineMillis(0L);
            } else {
                eventBuilder.setEventDeadlineMillis(deadlineMillis);
            }
        }

        CalendarEntry calendarEntry = eventBuilder.build();
        boolean isTemplate = calendarEntry.isTemplate();
        saveButton.setEnabled(false);
        ioExecutor.execute(() -> {
            long phoneEventId = 0L;
            try {
                if (calendarEntry.getType() == TYPE_EVENT && phoneCalendar.isExportEnabled()) {
                    // calendario-del-movil: el evento nuevo se guarda también en el calendario elegido.
                    phoneEventId = phoneCalendar.insert(calendarEntry);
                    if (phoneEventId != 0L) {
                        calendarEntry.setExternalEventId(phoneEventId);
                        calendarEntry.setExternalBeginMillis(calendarEntry.getStartMillis());
                        calendarEntry.setExportedToPhone(true);
                    } else {
                        toastPhoneCalendarFailed();
                    }
                }
                long rowId = calendarEntryDAO.insert(calendarEntry);
                phoneEventId = 0L; // la fila ya lo lleva: no hay nada que deshacer
                calendarEntry.setId((int) rowId);
                if (isTemplate) {
                    new RecurrenceMaterializer(getApplicationContext(), calendarEntryDAO)
                            .materializeTemplate((int) rowId);
                } else {
                    // Recordatorios y, si la tiene, avisos de la fecha límite.
                    taskAlarms.onTaskSaved(calendarEntry);
                }
                askForNoticesIfNeeded(calendarEntry);
            }catch (Exception e){
                Log.i(TAG, "evento fallido -> " + calendarEntry.getTitle());
                if (phoneEventId != 0L) phoneCalendar.delete(calendarEntry);
            }
            Log.i(TAG, "evento guardado -> " + calendarEntry.getTitle());
            Intent returnIntent = new Intent();
            returnIntent.putExtra("resultado", 67); // "resultado" es la clave y valor es el dato que deseas retornar
            setResult(Activity.RESULT_OK, returnIntent);
            finish();
        });
    }

    /** Si lo guardado va a avisar, al volver se ofrece el permiso de avisos (lo enseña MainActivity). */
    private void askForNoticesIfNeeded(CalendarEntry entry) {
        if (EntryNotices.expects(entry, System.currentTimeMillis(), TimeZone.getDefault())) {
            permissionGate.want(AskReason.REMINDER);
        }
    }

    /** Desde el executor: el evento queda en BBetter, pero no en el calendario del móvil. */
    private void toastPhoneCalendarFailed() {
        runOnUiThread(() -> Toast.makeText(getApplicationContext(), R.string.calendar_export_failed,
                Toast.LENGTH_LONG).show());
    }

    private void quit(){
        Intent returnIntent = new Intent();
        returnIntent.putExtra("resultado", 69); // "resultado" es la clave y valor es el dato que deseas retornar
        setResult(Activity.RESULT_CANCELED, returnIntent);
        finish();
    }


    private void openNotificationsPicker(){
        // todo expandir la layout de notificaciones, se puede hacer con un índice. Está al final de esta clase el código para hacerlo
        notificationsPopup.setInitialSelection(eventBuilder.getEventNotifications());
        notificationsPopup.show(getSupportFragmentManager(), "popup_tag");
    }

    private void openRepetitionPicker(){
        if (repetitionLocked) return;
        repetitionPopup.setInitialSpec(repetitionSpec);
        repetitionPopup.show(getSupportFragmentManager(), "popup_tag");
    }

    @Override
    public void OnClosePopup(int type, Object value) {
        try {
            switch (type){
                case PopupHelper.REPETITION_POPUP:
                    repetitionSpec = (RepetitionSpec) value;
                    eventBuilder.setEventRepetition(repetitionSpec.repetition);
                    eventBuilder.setEventRepetitionInterval(repetitionSpec.interval);
                    eventBuilder.setEventRepetitionDays(repetitionSpec.daysMask);
                    // Una serie necesita un día del que partir: el formulario pasa a enseñar hoy.
                    if (repetitionSpec.repeats() && undated) {
                        undated = false;
                        datedByRepeat = true;
                        ensureReminderTime();
                    } else if (!repetitionSpec.repeats() && datedByRepeat) {
                        undated = true;
                        datedByRepeat = false;
                    }
                    if (repetitionTextView != null) {
                        repetitionTextView.setText(repetitionSpec.describe(this));
                    }
                    renderForm();
                    break;
                case PopupHelper.DESCRIPTION_POPUP:
                    String description = (String) value;
                    eventBuilder.setEventDescription(description);
                    descriptionView.setText(description);
                    break;
            }
        }catch (ClassCastException e){
            e.printStackTrace();
            Log.e(TAG, "error -> " + e.getMessage());
        }
    }
    @Override
    public void OnClosePopup(int type) {
    }

    // ---- Selectores (los de Material, como en Proyectos): hora, duración «Otra», día y fecha límite ----

    private void openHourPicker(int type){
        final Calendar target = type == START ? formStart : formEnd;
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(this) ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(isTimeless(target) ? EntryFormRules.DEFAULT_HOUR : target.get(Calendar.HOUR_OF_DAY))
                .setMinute(target.get(Calendar.MINUTE))
                .setTitleText(type == START ? R.string.form_time_dialog_title : R.string.form_ends)
                .build();
        picker.addOnPositiveButtonClickListener(v -> {
            long duration = Math.max(0L, formEnd.getTimeInMillis() - formStart.getTimeInMillis());
            target.set(Calendar.HOUR_OF_DAY, picker.getHour());
            target.set(Calendar.MINUTE, picker.getMinute());
            if (type == START) {
                // La hora la ha elegido el usuario, aunque sea la medianoche: no se le cambia.
                undated = false;
                datedByRepeat = false;
                formEnd.setTimeInMillis(formStart.getTimeInMillis() + duration);
            }
            renderForm();
        });
        picker.show(getSupportFragmentManager(), "form_time");
    }

    // «Otra» duración: el mismo selector que la hora, en horas : minutos y con teclado.
    private void openDurationPicker() {
        int current = durationMinutes > 0 ? durationMinutes : 60;
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setInputMode(MaterialTimePicker.INPUT_MODE_KEYBOARD)
                .setHour(Math.min(23, current / 60))
                .setMinute(current % 60)
                .setTitleText(R.string.form_duration_dialog_title)
                .build();
        picker.addOnPositiveButtonClickListener(v -> {
            durationMinutes = Math.min(EntryFormRules.MAX_DURATION_MINUTES,
                    picker.getHour() * 60 + picker.getMinute());
            renderForm();
        });
        picker.show(getSupportFragmentManager(), "form_duration");
    }

    private void openDatePicker(int type){
        final Calendar target = type == START ? formStart : formEnd;
        final ZoneId zone = ZoneId.systemDefault();
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(type == START ? R.string.form_date_dialog_title : R.string.form_ends)
                .setSelection(PickerLabels.dayToPickerSelection(target.getTimeInMillis(), zone))
                .build();
        picker.addOnPositiveButtonClickListener(selection -> {
            long duration = Math.max(0L, formEnd.getTimeInMillis() - formStart.getTimeInMillis());
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(PickerLabels.pickerSelectionToDay(selection, zone));
            target.set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
            if (type == START) {
                onDayChosen();
                // El fin acompaña al inicio conservando la duración.
                formEnd.setTimeInMillis(formStart.getTimeInMillis() + duration);
            }
            renderForm();
        });
        picker.show(getSupportFragmentManager(), "form_date");
    }

    // Fecha límite: un día (se guarda a las 23:59 de ese día). Parte del día de la tarea.
    private void openDeadlinePicker() {
        final ZoneId zone = ZoneId.systemDefault();
        long base = deadlineMillis > 0L ? deadlineMillis : formStart.getTimeInMillis();
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.form_deadline_dialog_title)
                .setSelection(PickerLabels.dayToPickerSelection(base, zone))
                .build();
        picker.addOnPositiveButtonClickListener(selection -> {
            deadlineMillis = EntryFormRules.deadlineOfDay(
                    PickerLabels.pickerSelectionToDay(selection, zone), TimeZone.getDefault());
            renderForm();
        });
        picker.show(getSupportFragmentManager(), "form_deadline");
    }

    //Retorno del popup NotificationsPopup, guarda las notificaciones y coloca sus nuevas vistas
    @Override
    public void OnSetNotifications(boolean[] notificationsArray) {
        showNotifications(notificationsArray);
        ensureReminderTime();
        renderForm();
    }

    private void showNotifications(boolean[] notificationsArray) {
        int countNotifications=0;
        // El formulario solo maneja sus 7 offsets (una tarea de proyecto puede traer un slot más).
        int count = Math.min(notificationsArray.length, createdNotificationLayouts.length);

        // Quita los chips de lo que ya no esta marcado, para que la pantalla refleje lo que se guarda.
        for(int i=0;i<createdNotificationLayouts.length;i++){
            boolean wanted = i < count && notificationsArray[i];
            if(!wanted && createdNotificationLayouts[i]){
                createdNotificationLayouts[i]=false;
                if(createdNotificationViews[i]!=null) optionsCard.removeView(createdNotificationViews[i]);
                createdNotificationViews[i]=null;
            }
        }

        for(int i=0;i<count;i++){
            if(notificationsArray[i]){
                if(createdNotificationLayouts[i]==false) {
                    createdNotificationLayouts[i] = true;
                    addNotificationLayout(i, indexLayout + countNotifications);
                }
                countNotifications++;
            }
        }
        eventBuilder.setEventNotifications(NotificationsPopup.copyToSeven(notificationsArray));
    }

    private void addNotificationLayout(int indexNotification, int indexLayout){
        View newView = LayoutInflater.from(this).inflate(R.layout.add_notification, null);
        TextView notificationText = newView.findViewById(R.id.event_notification_text);
        notificationText.setText(NotificationOffsets.labelResIdFor(indexNotification));

        newView.findViewById(R.id.event_notification_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                createdNotificationLayouts[indexNotification]=false;
                createdNotificationViews[indexNotification]=null;
                optionsCard.removeView(newView);
                eventBuilder.getEventNotifications()[indexNotification]=false;
            }
        });

        // Insert into the Options card just under the existing notifications row.
        createdNotificationViews[indexNotification] = newView;
        optionsCard.addView(newView, indexLayout);
    }

    @Override
    public void onToolbarLoaded(int result) {
        switch (result) {
            case CLOSE_AND_SAVE:
                saveAndQuit();
                break;
            case CLOSE:
                quit();
                break;
        }
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.event_start_date) {
            openDatePicker(START);
        } else if (id == R.id.event_start_hour) {
            openHourPicker(START);
        } else if (id == R.id.event_end_date) {
            openDatePicker(END);
        } else if (id == R.id.event_end_hour) {
            openHourPicker(END);
        }

        if(view.getId()==notificationsView.getId()){
            openNotificationsPicker();
        }
        else if (repetitionView!=null && view.getId()==repetitionView.getId()){
            openRepetitionPicker();
        }
        else if (view.getId()==descriptionLayout.getId()){
            descriptionPopup.show(getSupportFragmentManager(), "popup_tag");
        }
    }

    private void switchEventAndTask(int previousLayout) {
        // En la layout de evento, deben mostrarse con los datos de la tarea las siguientes variables:
         //title, description, startDate, startTime, notifications;

        if (eventBuilder.getEventTitle()!=null)
            titleView.setText(eventBuilder.getEventTitle());
        if (eventBuilder.getEventDescription()!=null)
            descriptionView.setText(eventBuilder.getEventDescription());
        renderForm();


        //todo guillem: probablemente haya un fallo si la pantalla ya tenía layouts de notificaciones. Habrá que eliminarlas y recrearlas al cambiar.
        if(eventBuilder.getEventNotifications()!=null) {
            for(int i=0;i<createdNotificationLayouts.length;i++){
                createdNotificationLayouts[i]=false;
            }
            showNotifications(eventBuilder.getEventNotifications());
        }
    }


    private void switchLayout(int layoutType) {
        eventBuilder.setEventTitle(titleView.getText().toString());

        switch (layoutType) {
            case TYPE_EVENT:
                setContentView(R.layout.activity_create_event);
                initializeComponents(TYPE_EVENT);
                switchEventAndTask(this.layoutType);
                break;
            case TYPE_TASK:
                setContentView(R.layout.activity_create_task);
                initializeComponents(TYPE_TASK);
                switchEventAndTask(this.layoutType);
                break;
            /*case TYPE_NOTIFICATION:
                setContentView(R.layout.activity_add_event_type3);
                break;*/
        }
        Log.i(TAG, "Switched layouts");
    }



}
