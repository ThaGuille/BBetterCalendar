package com.example.bbettercalendar.ui.projects.picker;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.common.widget.OptionGridLayout;
import com.google.android.material.chip.Chip;

/**
 * What hangs from a date: Reminder (No, At the time, 15 min before, 1 h before) and, only while
 * {@link RepeatAvailability#isEnabled()}, Repeat (No, Every day, Every week, Every month with "Repeats until
 * the project ends"). While Repeat is unavailable it is GONE and never read or written.
 */
public class ReminderRepeatPickerView extends PickerView {
    private static final TaskDraft.Repeat[] REPEATS = TaskDraft.Repeat.values();
    private static final TaskDraft.Reminder[] REMINDERS = TaskDraft.Reminder.values();
    private static final int[] REPEAT_IDS = {
            R.id.pickerRepNone, R.id.pickerRepDaily, R.id.pickerRepWeekly, R.id.pickerRepMonthly};
    private static final int[] REPEAT_NAMES = {
            R.string.projects_picker_no, R.string.projects_picker_rep_daily,
            R.string.projects_picker_rep_weekly, R.string.projects_picker_rep_monthly};
    private static final int[] REMINDER_IDS = {
            R.id.pickerRemNone, R.id.pickerRemAtTime, R.id.pickerRem15, R.id.pickerRem60};
    private static final int[] REMINDER_NAMES = {
            R.string.projects_picker_no, R.string.projects_picker_rem_at_time,
            R.string.projects_picker_rem_15, R.string.projects_picker_rem_60};

    private final LinearLayout repeatBlock;
    private final TextView repeatNote;
    private final Chip[] repeatChips = new Chip[REPEATS.length];
    private final Chip[] reminderChips = new Chip[REMINDERS.length];

    public ReminderRepeatPickerView(@NonNull Context context) {
        this(context, null);
    }

    public ReminderRepeatPickerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        LinearLayout c = content();
        // It goes right under the date, whose own padding already separates them.
        c.setPadding(c.getPaddingLeft(), 0, c.getPaddingRight(), c.getPaddingBottom());

        ((LayoutParams) addLabel(c, R.string.projects_picker_rem_label).getLayoutParams()).topMargin = 0;
        OptionGridLayout reminderGroup = addGroup(c, 1, 4);
        for (int i = 0; i < REMINDERS.length; i++) {
            final TaskDraft.Reminder reminder = REMINDERS[i];
            reminderChips[i] = addChip(reminderGroup, REMINDER_IDS[i], context.getString(REMINDER_NAMES[i]), v -> {
                if (draft != null) draft.setReminder(reminder);
                changed();
            });
        }

        repeatBlock = new LinearLayout(context);
        repeatBlock.setId(R.id.pickerRepeatGroup);
        repeatBlock.setOrientation(VERTICAL);
        c.addView(repeatBlock, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addLabel(repeatBlock, R.string.projects_picker_rep_label);
        OptionGridLayout repeatGroup = addGroup(repeatBlock, 1, 4);
        for (int i = 0; i < REPEATS.length; i++) {
            final TaskDraft.Repeat repeat = REPEATS[i];
            repeatChips[i] = addChip(repeatGroup, REPEAT_IDS[i], context.getString(REPEAT_NAMES[i]), v -> {
                if (draft != null) draft.setRepeat(repeat);
                changed();
            });
        }
        repeatNote = new TextView(context);
        repeatNote.setId(R.id.pickerRepeatNote);
        repeatNote.setText(R.string.projects_picker_rep_note);
        repeatNote.setTextAppearance(R.style.TextAppearance_BBetter_Caption);
        LayoutParams noteParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = getResources().getDimensionPixelSize(R.dimen.projects_picker_gap);
        repeatBlock.addView(repeatNote, noteParams);
    }

    @Override
    public void refresh() {
        if (draft == null) return;
        boolean repeatOn = RepeatAvailability.isEnabled();
        repeatBlock.setVisibility(repeatOn ? VISIBLE : GONE);
        if (repeatOn) {
            for (int i = 0; i < REPEATS.length; i++) repeatChips[i].setChecked(draft.getRepeat() == REPEATS[i]);
            repeatNote.setVisibility(draft.getRepeat() == TaskDraft.Repeat.NONE ? GONE : VISIBLE);
        }
        for (int i = 0; i < REMINDERS.length; i++) reminderChips[i].setChecked(draft.getReminder() == REMINDERS[i]);
    }
}
