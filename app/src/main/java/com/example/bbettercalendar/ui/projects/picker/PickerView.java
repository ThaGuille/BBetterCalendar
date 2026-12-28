package com.example.bbettercalendar.ui.projects.picker;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.common.widget.OptionGridLayout;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

/**
 * Base of the task pickers (rediseno-proyectos u6). A picker is bound to a {@link TaskDraft} and a
 * {@link PickerHost} with {@link #bind}; it re-renders itself from the draft after every change, and
 * every change goes through the TaskDraft setters (the rules between fields live in projects.domain). The
 * options are in grids of equal columns ({@link OptionGridLayout}), never in a row that scrolls sideways.
 */
public abstract class PickerView extends LinearLayout {

    @Nullable protected TaskDraft draft;
    @Nullable protected PickerHost host;
    private final LinearLayout content;

    protected PickerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.view_picker, this, true);
        content = findViewById(R.id.pickerContent);
    }

    /** Re-renders every control from the draft; must not call the host. */
    public abstract void refresh();

    /** Binds the draft and the host and renders. */
    public void bind(@NonNull TaskDraft draft, @NonNull PickerHost host) {
        this.draft = draft;
        this.host = host;
        refresh();
    }

    /** Text typed in a field of the picker and not confirmed with the keyboard's Done goes into the draft. */
    public void commitPending() {
    }

    protected final LinearLayout content() {
        return content;
    }

    /** A picker changed the draft: tell the host and render again. */
    protected final void changed() {
        if (host != null) host.onDraftChanged();
        refresh();
    }

    protected final TextView addLabel(LinearLayout parent, @StringRes int text) {
        TextView label = (TextView) LayoutInflater.from(getContext())
                .inflate(R.layout.picker_label, parent, false);
        label.setText(text);
        parent.addView(label);
        return label;
    }

    /** A label with a text button at its end ("Date ... Remove date"); returns the button. */
    protected final View addLabelWithAction(LinearLayout parent, @StringRes int text, @IdRes int actionId,
                                            @StringRes int action, OnClickListener click) {
        View row = LayoutInflater.from(getContext()).inflate(R.layout.picker_label_action, parent, false);
        ((TextView) row.findViewById(R.id.pickerLabelText)).setText(text);
        MaterialButton button = row.findViewById(R.id.pickerLabelAction);
        button.setId(actionId);
        button.setText(action);
        button.setOnClickListener(click);
        parent.addView(row);
        return button;
    }

    /** A grid of options with {@code min} to {@code max} equal columns. */
    protected final OptionGridLayout addGroup(LinearLayout parent, int min, int max) {
        OptionGridLayout group = new OptionGridLayout(getContext());
        group.setGrid(min, max, getResources().getDimensionPixelSize(R.dimen.projects_picker_gap));
        parent.addView(group, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return group;
    }

    /** A checkable option chip; the click listener sets the draft, {@link #refresh()} sets the checked state. */
    protected final Chip addChip(ViewGroup group, @IdRes int id, CharSequence label, @Nullable OnClickListener click) {
        Chip chip = (Chip) LayoutInflater.from(getContext()).inflate(R.layout.picker_chip, group, false);
        if (id != 0) chip.setId(id);
        chip.setText(label);
        chip.setCheckable(true);
        chip.setOnClickListener(click);
        fillTouchTarget(chip);
        group.addView(chip);
        return chip;
    }

    /**
     * A chip narrower than the touch target ("No", "2 h") insets its own background to reach it, and in a grid
     * it came out narrower than its neighbours. Padding takes the place of that inset.
     */
    private void fillTouchTarget(Chip chip) {
        float missing = getResources().getDimension(R.dimen.touch_target_min)
                - chip.getChipDrawable().getIntrinsicWidth();
        if (missing <= 0) return;
        chip.setChipStartPadding(chip.getChipStartPadding() + missing / 2 + 1);
        chip.setChipEndPadding(chip.getChipEndPadding() + missing / 2 + 1);
    }

    protected final Drawable tintedIcon(@DrawableRes int drawableRes, @ColorRes int colorRes) {
        Drawable d = ContextCompat.getDrawable(getContext(), drawableRes).mutate();
        d.setTint(ContextCompat.getColor(getContext(), colorRes));
        return d;
    }

    /** Round dot of a priority colour. */
    protected final Drawable dot(@ColorRes int colorRes) {
        int size = getResources().getDimensionPixelSize(R.dimen.projects_picker_dot);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(ContextCompat.getColor(getContext(), colorRes));
        d.setSize(size, size);
        return d;
    }

    protected final void setIcon(Chip chip, @Nullable Drawable icon) {
        chip.setChipIcon(icon);
        chip.setChipIconVisible(icon != null);
    }
}
