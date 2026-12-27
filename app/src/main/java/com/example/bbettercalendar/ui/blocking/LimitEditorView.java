package com.example.bbettercalendar.ui.blocking;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.LimitSteps;
import com.example.bbettercalendar.limits.RuleDraft;
import com.example.bbettercalendar.limits.RuleValidator;
import com.example.bbettercalendar.ui.common.widget.StepperView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Edita los límites de un {@link RuleDraft}: menos y más por pasos fijos, tocar la cifra para escribirla,
 * añadir y quitar el segundo límite. No guarda nada: cada cambio llega por {@link Listener}. Se repinta en
 * el sitio (los bloques no se recrean), así un toque repetido no pierde el botón.
 */
public class LimitEditorView extends LinearLayout {

    public interface Listener {
        void onDraftChanged(@NonNull RuleDraft draft);
    }

    private final Block[] blocks = new Block[RuleValidator.MAX_LIMITS];
    private final View add;
    private final TextView note;
    @Nullable private RuleDraft draft;
    @Nullable private Listener listener;
    private boolean paused;

    public LimitEditorView(@NonNull Context context) {
        this(context, null);
    }

    public LimitEditorView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        inflate(context, R.layout.view_limit_editor, this);
        LinearLayout holder = findViewById(R.id.limitEditorBlocks);
        for (int i = 0; i < blocks.length; i++) {
            blocks[i] = new Block(LayoutInflater.from(context).inflate(R.layout.view_limit_block, holder,
                    false), i);
            if (i > 0) {
                ((LayoutParams) blocks[i].root.getLayoutParams()).topMargin =
                        getResources().getDimensionPixelSize(R.dimen.spacing_sm);
            }
            holder.addView(blocks[i].root);
        }
        add = findViewById(R.id.limitEditorAdd);
        note = findViewById(R.id.limitEditorNote);
        add.setOnClickListener(v -> {
            if (draft != null) change(draft.add());
        });
    }

    public void setListener(@Nullable Listener l) {
        listener = l;
    }

    /** @param paused la regla está en pausa: lo que se cambie entra al terminar (D-B12) */
    public void bind(@NonNull RuleDraft value, boolean paused) {
        this.draft = value;
        this.paused = paused;
        for (int i = 0; i < blocks.length; i++) blocks[i].bind(value);
        add.setVisibility(value.canAdd() ? VISIBLE : GONE);
        boolean useless = value.longLimitIsUseless();
        note.setVisibility(paused || useless ? VISIBLE : GONE);
        note.setText(paused ? R.string.blocking_after_pause : R.string.blocking_long_useless);
    }

    private void change(RuleDraft next) {
        HapticFeedback.lightTap(this);
        bind(next, paused);
        if (listener != null) listener.onDraftChanged(next);
    }

    private void typeMinutes(int index) {
        if (draft == null || index >= draft.size()) return;
        LimitSpec l = draft.get(index);
        int min = LimitSteps.clampMinutes(0, l.periodHours());
        int max = LimitSteps.clampMinutes(Integer.MAX_VALUE, l.periodHours());
        EditText input = new EditText(getContext());
        input.setId(R.id.limitEditorInput);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        input.setText(String.valueOf(l.minutes()));
        input.selectAll();
        FrameLayout holder = new FrameLayout(getContext());
        int side = getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        holder.setPadding(side, 0, side, 0);
        holder.addView(input);
        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle(R.string.blocking_type_minutes)
                .setMessage(getResources().getString(R.string.blocking_type_minutes_range, min, max))
                .setView(holder)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        int minutes = Integer.parseInt(input.getText().toString().trim());
                        if (draft != null && index < draft.size()) change(draft.setMinutes(index, minutes));
                    } catch (NumberFormatException ignored) {
                        // Vacío: se queda como estaba.
                    }
                })
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dialog.show();
        input.requestFocus();
    }

    /** Un límite: sus dos selectores y «Quitar». */
    private final class Block {
        final View root;
        private final int index;
        private final View header;
        private final StepperView minutes;
        private final StepperView period;

        Block(View root, int index) {
            this.root = root;
            this.index = index;
            header = root.findViewById(R.id.limitBlockHeader);
            minutes = root.findViewById(R.id.limitBlockMinutes);
            period = root.findViewById(R.id.limitBlockPeriod);
            ((TextView) root.findViewById(R.id.limitBlockTitle)).setText(
                    getResources().getString(R.string.blocking_limit_n, index + 1));
            root.findViewById(R.id.limitBlockRemove).setOnClickListener(v -> {
                if (draft != null) change(draft.remove(index));
            });
            minutes.setStepDelegate(up -> {
                if (draft != null) change(draft.stepMinutes(index, up));
            });
            minutes.setButtonsDescription(getResources().getString(R.string.blocking_usage_time));
            minutes.setOnValueClickListener(v -> typeMinutes(index));
            period.setStepDelegate(up -> {
                if (draft != null) change(draft.stepPeriod(index, up));
            });
            period.setButtonsDescription(getResources().getString(R.string.blocking_every));
        }

        void bind(RuleDraft value) {
            boolean shown = index < value.size();
            root.setVisibility(shown ? VISIBLE : GONE);
            if (!shown) return;
            header.setVisibility(value.canRemove() ? VISIBLE : GONE);
            LimitSpec l = value.get(index);
            boolean hours = l.minutes() >= 60 && l.minutes() % 60 == 0;
            boolean mixed = l.minutes() > 60 && !hours;
            minutes.show(mixed ? new BlockingTexts(getContext()).duration(l.minutes())
                            : String.valueOf(hours ? l.minutes() / 60 : l.minutes()),
                    mixed ? null : getResources().getString(hours ? R.string.blocking_unit_h
                            : R.string.blocking_unit_min),
                    value.canStepMinutes(index, false), value.canStepMinutes(index, true));
            boolean day = l.periodHours() >= 24;
            period.show(String.valueOf(day ? 1 : l.periodHours()),
                    getResources().getString(day ? R.string.blocking_unit_day : R.string.blocking_unit_h),
                    value.canStepPeriod(index, false), value.canStepPeriod(index, true));
        }
    }
}
