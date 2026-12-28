package com.example.bbettercalendar.ui.projects.editor;

import android.content.Context;
import android.util.AttributeSet;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.projects.picker.DatePickerView;
import com.example.bbettercalendar.ui.projects.picker.ReminderRepeatPickerView;
import com.example.bbettercalendar.ui.projects.picker.PickerHost;
import com.example.bbettercalendar.ui.projects.picker.PickerView;

/**
 * The picker of the When tile (spec 3.4): date and time ({@link DatePickerView}) and, once there is a date,
 * the reminder and the repeat ({@link ReminderRepeatPickerView}). Without a date it is one row of days.
 */
public class WhenPickerView extends PickerView {

    private final DatePickerView date;
    private final ReminderRepeatPickerView extras;

    public WhenPickerView(@NonNull Context context) {
        this(context, null);
    }

    public WhenPickerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        date = new DatePickerView(context);
        extras = new ReminderRepeatPickerView(context);
        LinearLayout c = content();
        c.setPadding(0, 0, 0, 0); // each part brings its own
        c.addView(date, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(extras, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @Override
    public void bind(@NonNull TaskDraft draft, @NonNull PickerHost host) {
        date.bind(draft, host);
        extras.bind(draft, host);
        super.bind(draft, host);
    }

    @Override
    public void refresh() {
        date.refresh();
        extras.refresh();
        extras.setVisibility(draft == null || draft.getDayStartMillis() == null ? GONE : VISIBLE);
    }
}
