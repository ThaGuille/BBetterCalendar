package com.example.bbettercalendar.popups;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.ToggleButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.example.bbettercalendar.R;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.ui.common.widget.StepperView;
import com.google.android.material.chip.Chip;
import com.google.android.material.slider.Slider;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class TimerPopup extends BottomSheetDialogFragment implements View.OnClickListener, CompoundButton.OnCheckedChangeListener {

    private static final int MIN_MINUTES = 1;
    private static final int MAX_MINUTES = 90;
    private static final int MAX_REST_MINUTES = 30;
    /** Un ciclo son al menos dos rondas: con una no hay nada que encadenar. */
    private static final int MIN_CYCLES = 2;
    private static final int MAX_CYCLES = 15;
    private static final int DEFAULT_TIMER_MS = 60000 * 20;
    private static final int DEFAULT_REST_MS = 60000 * 5;
    private static final int DEFAULT_CYCLES = Configuration.DEFAULT_ROUNDS;

    private final String TAG = "TimerPopupTag";
    private Configuration configuration;
    private int timerTime;
    private int restTime;
    private boolean isRestEnabled;
    private boolean isAutoCycleEnabled;
    private boolean isInfiniteCycles;
    private int cyclesNumber;

    private TextView timerTimeTextView;
    private TextView restTimeTextView;
    private Slider timerSlider;
    private Slider restSlider;
    private View restContent;
    private SwitchMaterial restEnabledSwitch;
    private SwitchMaterial autoCycleSwitch;
    private ToggleButton infiniteCyclesToggle;
    private StepperView cyclesStepper;
    private View cyclesContent;
    private TextView cyclesSummary;
    private final Chip[] presetChips = new Chip[3];
    // Concentracion / descanso (minutos) de cada chip rapido: 25/5, 50/10, 90/15.
    private static final int[][] PRESETS = {{25, 5}, {50, 10}, {90, 15}};

    private OnPopupListener listener;

    /** Recreada por Android (giro, tamaño de letra) no tiene ni la configuración ni quien la guarde: se cierra. */
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (configuration == null) {
            dismissAllowingStateLoss();
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        if (configuration == null) {
            return null;
        }
        View view = inflater.inflate(R.layout.popup_home_timer_configuration, container, false);

        timerTimeTextView = view.findViewById(R.id.text_time_timer);
        restTimeTextView = view.findViewById(R.id.text_time_resting);
        timerSlider = view.findViewById(R.id.slider_timer);
        restSlider = view.findViewById(R.id.slider_rest);
        restContent = view.findViewById(R.id.rest_content);
        restEnabledSwitch = view.findViewById(R.id.switch_rest_enabled);
        autoCycleSwitch = view.findViewById(R.id.switch_auto_cycle);
        infiniteCyclesToggle = view.findViewById(R.id.toggle_infinite_cycles);
        cyclesStepper = view.findViewById(R.id.stepper_cycles);
        cyclesStepper.setRange(MIN_CYCLES, MAX_CYCLES, 1);
        cyclesStepper.setOnValueChangeListener((stepper, value) -> {
            cyclesNumber = value;
            renderCyclesSummary();
        });
        cyclesStepper.setButtonsDescription(getString(R.string.timer_rounds_label));
        cyclesContent = view.findViewById(R.id.cycles_content);
        cyclesSummary = view.findViewById(R.id.text_cycles_summary);
        view.findViewById(R.id.row_auto_cycle).setOnClickListener(v -> autoCycleSwitch.toggle());
        presetChips[0] = view.findViewById(R.id.chip_preset_25);
        presetChips[1] = view.findViewById(R.id.chip_preset_50);
        presetChips[2] = view.findViewById(R.id.chip_preset_90);
        for (int i = 0; i < presetChips.length; i++) {
            final int idx = i;
            presetChips[i].setOnClickListener(v -> applyPreset(PRESETS[idx][0], PRESETS[idx][1]));
        }
        view.findViewById(R.id.btn_restore).setOnClickListener(this);
        view.findViewById(R.id.btn_save).setOnClickListener(this);

        getInitialValues();
        bindValues();

        restEnabledSwitch.setOnCheckedChangeListener(this);
        autoCycleSwitch.setOnCheckedChangeListener(this);
        infiniteCyclesToggle.setOnCheckedChangeListener(this);

        timerSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser) return;
            int newMinutes = (int) value;
            timerTime = FormatHelper.minutesToMillis(newMinutes);
            timerTimeTextView.setText(formatTime(timerTime));
            renderCyclesSummary();
            syncPresetChips();
        });

        restSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser) return;
            int newMinutes = (int) value;
            restTime = FormatHelper.minutesToMillis(newMinutes);
            restTimeTextView.setText(formatTime(restTime));
            renderCyclesSummary();
            syncPresetChips();
        });

        return view;
    }

    public void setOnPopupListener(OnPopupListener listener) {
        this.listener = listener;
    }

    public void setConfiguration(Configuration configuration) {
        this.configuration = configuration;
    }

    private void getInitialValues() {
        timerTime = configuration.getHomeTimerTime();
        restTime = configuration.getHomeRestTime();
        isRestEnabled = configuration.isHomeIsRestEnabled();
        // Sin descansos no se encadena nada: el modo solo está puesto de verdad con los dos.
        isAutoCycleEnabled = configuration.isHomeIsAutoCycle() && isRestEnabled;
        cyclesNumber = configuration.getHomeNumberOfCycles();
        isInfiniteCycles = configuration.isHomeIsInfiniteCycleEnabled() || cyclesNumber <= 0;
        cyclesNumber = cyclesNumber <= 0 ? DEFAULT_CYCLES : clamp(cyclesNumber, MIN_CYCLES, MAX_CYCLES);
    }

    private void getRestoredValues() {
        timerTime = DEFAULT_TIMER_MS;
        restTime = DEFAULT_REST_MS;
        isRestEnabled = true;
        isAutoCycleEnabled = false;
        isInfiniteCycles = false;
        cyclesNumber = DEFAULT_CYCLES;
    }

    private void bindValues() {
        int timerMinutes = clamp(timerTime / 60000, MIN_MINUTES, MAX_MINUTES);
        timerSlider.setValueFrom(MIN_MINUTES);
        timerSlider.setValueTo(MAX_MINUTES);
        timerSlider.setValue(timerMinutes);
        timerTimeTextView.setText(formatTime(timerTime));

        int restMinutes = clamp(restTime / 60000, MIN_MINUTES, MAX_REST_MINUTES);
        restTime = FormatHelper.minutesToMillis(restMinutes);
        restSlider.setValueFrom(MIN_MINUTES);
        restSlider.setValueTo(MAX_REST_MINUTES);
        restSlider.setValue(restMinutes);
        restTimeTextView.setText(formatTime(restTime));

        restEnabledSwitch.setChecked(isRestEnabled);
        autoCycleSwitch.setChecked(isAutoCycleEnabled);
        infiniteCyclesToggle.setChecked(isInfiniteCycles);

        applyRestEnabledState();
        applyInfiniteCyclesState();
        applyAutoCycleState();
        syncPresetChips();
    }

    /** Chip rapido: ajusta concentracion y descanso a la vez y activa el descanso. */
    private void applyPreset(int focusMinutes, int restMinutes) {
        timerTime = FormatHelper.minutesToMillis(focusMinutes);
        restTime = FormatHelper.minutesToMillis(restMinutes);
        timerSlider.setValue(focusMinutes);
        restSlider.setValue(restMinutes);
        timerTimeTextView.setText(formatTime(timerTime));
        restTimeTextView.setText(formatTime(restTime));
        if (!isRestEnabled) {
            isRestEnabled = true;
            restEnabledSwitch.setChecked(true);
        }
        renderCyclesSummary();
        syncPresetChips();
    }

    /** Un chip queda marcado solo mientras coincidan los dos valores actuales. */
    private void syncPresetChips() {
        for (int i = 0; i < presetChips.length; i++) {
            presetChips[i].setChecked(timerTime == FormatHelper.minutesToMillis(PRESETS[i][0])
                    && restTime == FormatHelper.minutesToMillis(PRESETS[i][1]));
        }
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.btn_restore) {
            getRestoredValues();
            bindValues();
        } else if (id == R.id.btn_save) {
            saveValues();
            dismiss();
        }
    }

    @Override
    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
        if (buttonView == restEnabledSwitch) {
            isRestEnabled = isChecked;
            applyRestEnabledState();
            if (!isChecked) {
                autoCycleSwitch.setChecked(false);
            }
        } else if (buttonView == autoCycleSwitch) {
            isAutoCycleEnabled = isChecked;
            if (isChecked) {
                restEnabledSwitch.setChecked(true);
            }
            applyAutoCycleState();
            if (isChecked) {
                // En pantallas bajas, las rondas y Guardar quedan por debajo.
                View scroll = requireView();
                scroll.post(() -> ((NestedScrollView) scroll).smoothScrollTo(0, cyclesContent.getRootView().getHeight()));
            }
        } else if (buttonView == infiniteCyclesToggle) {
            isInfiniteCycles = isChecked;
            applyInfiniteCyclesState();
        }
    }

    private void applyRestEnabledState() {
        float alpha = isRestEnabled ? 1f : 0.4f;
        restContent.setAlpha(alpha);
        restTimeTextView.setAlpha(alpha);
        restSlider.setEnabled(isRestEnabled);
    }

    private void applyInfiniteCyclesState() {
        cyclesStepper.setValueFormatter(isInfiniteCycles
                ? value -> getString(R.string.timer_infinite_symbol)
                : null);
        cyclesStepper.setValue(cyclesNumber);
        cyclesStepper.setEnabled(!isInfiniteCycles);
        cyclesStepper.setAlpha(isInfiniteCycles ? 0.4f : 1f);
        renderCyclesSummary();
    }

    /** Las rondas solo salen con el modo puesto. */
    private void applyAutoCycleState() {
        cyclesContent.setVisibility(isAutoCycleEnabled ? View.VISIBLE : View.GONE);
        SheetBehavior.expand(getDialog());
    }

    /** «4 rondas de 20 min con descansos de 5 min: 1 h 40 min en total». */
    private void renderCyclesSummary() {
        int focus = timerTime / 60000;
        int rest = restTime / 60000;
        cyclesSummary.setText(isInfiniteCycles
                ? getString(R.string.timer_cycles_summary_endless, focus, rest)
                : getString(R.string.timer_cycles_summary, cyclesNumber, focus, rest,
                        FormatHelper.formatDuration(cyclesNumber * (timerTime + restTime))));
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private String formatTime(int milliseconds) {
        int totalSeconds = milliseconds / 1000;
        int seconds = totalSeconds % 60;
        int totalMinutes = totalSeconds / 60;
        int minutes = totalMinutes % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private void saveValues() {
        if (configuration.getHomeTimerTime() != timerTime
                || configuration.getHomeRestTime() != restTime
                || configuration.isHomeIsRestEnabled() != isRestEnabled
                || configuration.isHomeIsAutoCycle() != isAutoCycleEnabled
                || configuration.getHomeNumberOfCycles() != cyclesNumber
                || configuration.isHomeIsInfiniteCycleEnabled() != isInfiniteCycles) {
            configuration.setHomeTimerTime(timerTime);
            configuration.setHomeRestTime(restTime);
            configuration.setHomeIsRestEnabled(isRestEnabled);
            configuration.setHomeIsAutoCycle(isAutoCycleEnabled);
            configuration.setHomeNumberOfCycles(cyclesNumber);
            configuration.setHomeIsInfiniteCycleEnabled(isInfiniteCycles);
            listener.OnClosePopup(PopupHelper.TIMER_POPUP, configuration);
        }
    }

    @Override
    public void onDismiss(DialogInterface dialog) {
        super.onDismiss(dialog);
    }

    @Override
    public void onStart() {
        super.onStart();
        SheetBehavior.expand(getDialog());
    }
}
