package com.example.bbettercalendar.ui.projects.picker;

import android.content.Context;
import android.text.InputType;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.common.widget.OptionGridLayout;
import com.google.android.material.chip.Chip;
import com.google.android.material.switchmaterial.SwitchMaterial;

/**
 * Duration picker: None, 25 min, 50 min, 1 h 30, 2 h and Other (a minutes input), plus the switches
 * "Pomodoro" (amber timer icon; its second line says that the task completes itself) and "Block apps while
 * focusing".
 */
public class DurationPickerView extends PickerView {
    private static final int[] PRESETS = {0, 25, 50, 90, 120};
    private static final int MAX_MINUTES = 24 * 60;

    private final Chip[] presetChips = new Chip[PRESETS.length];
    private final Chip other;
    private final EditText input;
    private final SwitchMaterial pomodoro;
    private final SwitchMaterial pomodoroOnly;
    private final SwitchMaterial block;
    private boolean otherOpen;
    private boolean refreshing;

    public DurationPickerView(@NonNull Context context) {
        this(context, null);
    }

    public DurationPickerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        LinearLayout c = content();
        OptionGridLayout group = addGroup(c, 1, 3);
        int[] ids = {R.id.pickerDurFree, R.id.pickerDur25, R.id.pickerDur50, R.id.pickerDur90, R.id.pickerDur120};
        for (int i = 0; i < PRESETS.length; i++) {
            final int minutes = PRESETS[i];
            String label = minutes == 0 ? context.getString(R.string.projects_picker_dur_none)
                    : PickerLabels.durationLabel(minutes);
            presetChips[i] = addChip(group, ids[i], label, v -> {
                otherOpen = false;
                if (draft != null) draft.setDurationMinutes(minutes);
                changed();
            });
        }
        other = addChip(group, R.id.pickerDurOther, context.getString(R.string.projects_picker_other), v -> {
            otherOpen = true;
            refresh();
            View field = findViewById(R.id.pickerDurInput);
            if (field != null) {
                field.requestFocus();
                InputMethodManager imm = ContextCompat.getSystemService(context, InputMethodManager.class);
                if (imm != null) imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
            }
        });

        input = (EditText) LayoutInflater.from(context).inflate(R.layout.picker_input, c, false);
        input.setId(R.id.pickerDurInput);
        input.setHint(R.string.projects_picker_dur_minutes_hint);
        input.setContentDescription(context.getString(R.string.projects_picker_dur_minutes_desc));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setSingleLine(true);
        input.setVisibility(GONE);
        input.setOnEditorActionListener((v, actionId, event) -> {
            commitMinutes();
            return true;
        });
        c.addView(input);

        pomodoro = addSwitch(c, R.id.pickerPomodoroSwitch, R.drawable.ic_timer_24, R.color.bb_primary_bright,
                R.string.projects_picker_dur_pomodoro, R.string.projects_picker_dur_pomodoro_help, on -> {
                    if (draft != null) draft.setPomodoro(on);
                    changed();
                });
        pomodoroOnly = addSwitch(c, R.id.pickerPomodoroOnlySwitch, R.drawable.ic_check_24, R.color.bb_primary_bright,
                R.string.task_pomodoro_only_switch, R.string.task_pomodoro_only_help, on -> {
                    if (draft != null) draft.setPomodoroOnly(on);
                    changed();
                });
        block = addSwitch(c, R.id.pickerBlockSwitch, R.drawable.ic_lock_24, R.color.bb_on_surface_muted,
                R.string.projects_picker_dur_block, 0, on -> {
                    if (draft != null) draft.setBlockOnFocus(on);
                    changed();
                });
    }

    private interface OnSwitch {
        void onChanged(boolean on);
    }

    private SwitchMaterial addSwitch(LinearLayout parent, @IdRes int switchId, @DrawableRes int icon, int colorRes,
                                     int label, int help, OnSwitch listener) {
        View row = LayoutInflater.from(getContext()).inflate(R.layout.picker_switch_row, parent, false);
        ((ImageView) row.findViewById(R.id.pickerSwitchIcon)).setImageDrawable(tintedIcon(icon, colorRes));
        ((TextView) row.findViewById(R.id.pickerSwitchLabel)).setText(label);
        TextView helpLine = row.findViewById(R.id.pickerSwitchHelp);
        helpLine.setVisibility(help == 0 ? GONE : VISIBLE);
        if (help != 0) helpLine.setText(help);
        SwitchMaterial sw = row.findViewById(R.id.pickerSwitch);
        sw.setId(switchId);
        sw.setContentDescription(getContext().getString(label));
        sw.setOnCheckedChangeListener((b, on) -> {
            if (!refreshing) listener.onChanged(on);
        });
        row.setOnClickListener(v -> sw.toggle()); // the text is part of the target, not only the switch
        parent.addView(row);
        return sw;
    }

    /** Leaving with minutes typed but not confirmed must not lose them. */
    @Override
    public void commitPending() {
        // The field also shows without otherOpen: a saved value that is not a preset.
        if (input.getVisibility() == VISIBLE && input.getText().length() > 0) commitMinutes();
    }

    private void commitMinutes() {
        if (draft == null) return;
        String text = input.getText().toString().trim();
        if (!text.isEmpty()) {
            try {
                int minutes = Math.min(MAX_MINUTES, Integer.parseInt(text));
                draft.setDurationMinutes(minutes);
                otherOpen = false;
            } catch (NumberFormatException ignored) {
                // digits only (inputType number) but longer than an int: keep the previous value
            }
        }
        InputMethodManager imm = ContextCompat.getSystemService(getContext(), InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
        changed();
    }

    @Override
    public void refresh() {
        if (draft == null) return;
        int minutes = draft.getDurationMinutes();
        boolean preset = false;
        for (int i = 0; i < PRESETS.length; i++) {
            boolean on = !otherOpen && minutes == PRESETS[i];
            presetChips[i].setChecked(on);
            preset |= minutes == PRESETS[i];
        }
        boolean custom = otherOpen || !preset;
        other.setChecked(custom);
        input.setVisibility(custom ? VISIBLE : GONE);
        if (custom && !input.hasFocus() && minutes > 0) {
            String text = String.valueOf(minutes);
            if (!text.contentEquals(input.getText())) input.setText(text);
        }
        refreshing = true;
        pomodoro.setChecked(draft.isPomodoro());
        pomodoroOnly.setChecked(draft.isPomodoroOnly());
        block.setChecked(draft.isBlockOnFocus());
        refreshing = false;
    }
}
