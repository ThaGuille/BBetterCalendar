package com.example.bbettercalendar.ui.calendar.detail;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.EntryFormRules;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.notifications.NotificationOffsets;
import com.example.bbettercalendar.popups.RepetitionSpec;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.calendar.domain.CalendarItem;
import com.example.bbettercalendar.ui.calendar.domain.DeviceRef;
import com.example.bbettercalendar.ui.calendar.domain.TaskDeadlineItemMapper;
import com.example.bbettercalendar.ui.projects.picker.PickerLabels;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Hoja de detalle de un elemento del calendario: se abre al tocar una fila de la agenda de Mes o de
 * Semana. Una entrada propia (evento o tarea, también desde su marca de fecha límite) enseña sus
 * datos y deja marcarla hecha (tareas), editarla ({@link AddEventActivity} en modo edición) y
 * borrarla. Un evento del móvil es de solo lectura: enseña sus datos y lo abre en la app de
 * calendario del móvil. La entrega de un proyecto no pasa por aquí: lleva a su proyecto.
 */
@AndroidEntryPoint
public class CalendarItemSheet extends BottomSheetDialogFragment {

    public static final String TAG = "calendarItemSheet";

    private static final String ARG_ENTRY_ID = "entry_id";
    private static final String ARG_TITLE = "title";
    private static final String ARG_DESCRIPTION = "description";
    private static final String ARG_START = "start";
    private static final String ARG_END = "end";
    private static final String ARG_ALL_DAY = "all_day";
    private static final String ARG_CALENDAR_NAME = "calendar_name";
    private static final String ARG_CALENDAR_COLOR = "calendar_color";
    private static final String ARG_EVENT_ID = "event_id";

    private static final int DATE_FLAGS = DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY
            | DateUtils.FORMAT_ABBREV_ALL;

    private CalendarItemViewModel viewModel;
    private TextView typeView;
    private View typeDot;
    private TextView titleView;
    private View doneTouch;
    private CheckBox doneCheck;
    private LinearLayout rows;
    private View actions;
    private View openExternal;
    private boolean bindingDone;

    /** Abre el detalle de {@code item}; no hace nada con la entrega de un proyecto ni si ya hay una hoja. */
    public static void show(@NonNull FragmentManager manager, @NonNull CalendarItem item) {
        if (manager.findFragmentByTag(TAG) != null || manager.isStateSaved()) return;
        Bundle args = new Bundle();
        DeviceRef device = item.getDevice();
        if (device != null) {
            args.putString(ARG_TITLE, item.getTitle());
            args.putString(ARG_DESCRIPTION, item.getDescription());
            args.putLong(ARG_START, item.getStartMillis());
            args.putLong(ARG_END, item.getEndMillis());
            args.putBoolean(ARG_ALL_DAY, device.allDay);
            args.putString(ARG_CALENDAR_NAME, device.calendarName);
            args.putInt(ARG_CALENDAR_COLOR, device.calendarColor);
            args.putLong(ARG_EVENT_ID, device.eventId);
        } else {
            int entryId = TaskDeadlineItemMapper.entryIdOf(item);
            if (entryId <= 0) return;
            args.putInt(ARG_ENTRY_ID, entryId);
        }
        CalendarItemSheet sheet = new CalendarItemSheet();
        sheet.setArguments(args);
        sheet.show(manager, TAG);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_calendar_item, container, false);
        typeView = view.findViewById(R.id.calendarItemType);
        typeDot = view.findViewById(R.id.calendarItemTypeDot);
        titleView = view.findViewById(R.id.calendarItemTitle);
        doneTouch = view.findViewById(R.id.calendarItemDoneTouch);
        doneCheck = view.findViewById(R.id.calendarItemDone);
        rows = view.findViewById(R.id.calendarItemRows);
        actions = view.findViewById(R.id.calendarItemActions);
        openExternal = view.findViewById(R.id.calendarItemOpenExternal);

        Bundle args = requireArguments();
        int entryId = args.getInt(ARG_ENTRY_ID, 0);
        if (entryId == 0) {
            renderPhoneEvent(args);
            return view;
        }
        viewModel = new ViewModelProvider(this).get(CalendarItemViewModel.class);
        doneTouch.setOnClickListener(v -> doneCheck.toggle());
        doneCheck.setOnCheckedChangeListener((button, checked) -> {
            if (bindingDone) return;
            HapticFeedback.confirm(button);
            viewModel.setDone(checked);
        });
        viewModel.observe(entryId).observe(getViewLifecycleOwner(), this::render);
        return view;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        if (dialog instanceof BottomSheetDialog) {
            BottomSheetBehavior<?> behavior = ((BottomSheetDialog) dialog).getBehavior();
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
        return dialog;
    }

    // ---- entrada propia ----

    private void render(@Nullable CalendarItemViewModel.Detail detail) {
        if (detail == null) return;
        CalendarEntry entry = detail.entry;
        if (entry == null) {
            // Borrada (aquí o en otra pantalla): no queda nada que enseñar.
            dismissAllowingStateLoss();
            return;
        }
        Context ctx = requireContext();
        boolean task = entry.getType() == AddEventActivity.TYPE_TASK;
        typeDot.setVisibility(View.GONE);
        typeView.setText(task ? R.string.calendar_legend_task
                : entry.getType() == AddEventActivity.TYPE_NOTIFICATION
                ? R.string.calendar_type_reminder : R.string.calendar_legend_event);
        setTitle(entry.getTitle(), task && entry.isDone());

        doneTouch.setVisibility(task ? View.VISIBLE : View.GONE);
        doneTouch.setContentDescription(getString(R.string.calendar_item_done_desc));
        bindingDone = true;
        doneCheck.setChecked(entry.isDone());
        doneCheck.jumpDrawablesToCurrentState();
        bindingDone = false;

        rows.removeAllViews();
        // Una tarea sin día (de un proyecto) puede llegar aquí por su fecha límite: no tiene «cuándo».
        if (entry.getStartMillis() > 0L) {
            addRow(R.drawable.ic_calendar_empty_24, R.color.bb_on_surface_muted, whenText(ctx, entry, task));
        }
        if (task) {
            int minutes = EntryFormRules.durationMinutes(entry.getDuration());
            if (entry.getTargetMinutes() > 0) {
                addRow(R.drawable.ic_timer_24, R.color.bb_sanct_primary, getString(
                        R.string.calendar_item_focus_goal,
                        PickerLabels.durationLabel(entry.getTargetMinutes())));
            } else if (minutes > 0) {
                addRow(R.drawable.ic_timer_24, R.color.bb_on_surface_muted, getString(
                        R.string.calendar_item_duration, PickerLabels.durationLabel(minutes)));
            }
            if (entry.getDeadlineMillis() > 0L) {
                addRow(R.drawable.ic_flag_24, R.color.calendar_item_deadline,
                        dueText(ctx, entry.isDone(), entry.getDeadlineMillis()));
            }
        }
        if (detail.series != null) {
            CalendarEntry s = detail.series;
            addRow(R.drawable.ic_repeat_24, R.color.bb_on_surface_muted, new RepetitionSpec(
                    s.getRepetition(), Math.max(1, s.getRepetitionInterval()), s.getRepetitionDays())
                    .describe(ctx));
        }
        String reminders = remindersText(ctx, entry.getNotifications());
        if (!reminders.isEmpty()) {
            addRow(R.drawable.ic_notifications_empty_24, R.color.bb_on_surface_muted, reminders);
        }
        if (detail.projectName != null && !detail.projectName.trim().isEmpty()) {
            addRow(R.drawable.ic_folder_24, R.color.bb_on_surface_muted, detail.projectName);
        }
        if (entry.getDescription() != null && !entry.getDescription().trim().isEmpty()) {
            addRow(R.drawable.ic_text_snippet_24, R.color.bb_on_surface_muted, entry.getDescription());
        }

        actions.setVisibility(View.VISIBLE);
        openExternal.setVisibility(View.GONE);
        boolean inSeries = detail.series != null;
        requireView().findViewById(R.id.calendarItemEdit).setOnClickListener(v -> openEditor(entry));
        requireView().findViewById(R.id.calendarItemDelete)
                .setOnClickListener(v -> confirmDelete(task, inSeries));
    }

    private void openEditor(CalendarEntry entry) {
        Intent intent = new Intent(requireContext(), AddEventActivity.class);
        intent.putExtra("entry", entry.getType() == AddEventActivity.TYPE_TASK
                ? AddEventActivity.TYPE_TASK : AddEventActivity.TYPE_EVENT);
        intent.putExtra(AddEventActivity.EXTRA_ENTRY_ID, entry.getId());
        startActivity(intent);
        dismissAllowingStateLoss();
    }

    private void confirmDelete(boolean task, boolean inSeries) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        if (inSeries) {
            // Una ocurrencia de una serie: borrar solo esta, o esta y las que vienen (termina la serie).
            CharSequence[] options = {
                    getString(R.string.calendar_item_delete_series_one),
                    getString(R.string.calendar_item_delete_series_following)
            };
            builder.setTitle(R.string.calendar_item_delete_series_title)
                    .setItems(options, (dialog, which) -> {
                        if (which == 0) viewModel.delete();
                        else viewModel.deleteThisAndFollowing();
                    })
                    .setNegativeButton(R.string.calendar_item_delete_cancel, null);
        } else {
            builder.setTitle(task ? R.string.calendar_item_delete_task_title
                            : R.string.calendar_item_delete_event_title)
                    .setMessage(R.string.calendar_item_delete_message)
                    .setPositiveButton(R.string.calendar_item_delete_confirm,
                            (dialog, which) -> viewModel.delete())
                    .setNegativeButton(R.string.calendar_item_delete_cancel, null);
        }
        builder.show();
    }

    /** «jue, 3 dic, 10:00 – 11:00» (evento) / «jue, 3 dic, 10:00» (tarea; sin hora si es a las 00:00). */
    private static String whenText(Context ctx, CalendarEntry entry, boolean task) {
        long start = entry.getStartMillis();
        if (task) {
            int flags = DATE_FLAGS;
            if (CalendarItemTexts.hasTimeOfDay(start, TimeZone.getDefault())) {
                flags |= DateUtils.FORMAT_SHOW_TIME;
            }
            return DateUtils.formatDateTime(ctx, start, flags);
        }
        long end = Math.max(start, entry.getEndMillis());
        return DateUtils.formatDateRange(ctx, start, end, DATE_FLAGS | DateUtils.FORMAT_SHOW_TIME);
    }

    private String dueText(Context ctx, boolean done, long deadlineMillis) {
        long now = System.currentTimeMillis();
        TimeZone zone = TimeZone.getDefault();
        String day = DateUtils.formatDateTime(ctx, deadlineMillis, DATE_FLAGS);
        switch (CalendarItemTexts.dueState(done, deadlineMillis, now, zone)) {
            case DONE:
                return getString(R.string.calendar_item_due_done, day);
            case OVERDUE:
                return getString(R.string.calendar_item_due_overdue, day);
            case TODAY:
                return getString(R.string.calendar_item_due_today);
            case TOMORROW:
                return getString(R.string.calendar_item_due_tomorrow);
            case LATER:
            default:
                int days = CalendarItemTexts.daysUntil(deadlineMillis, now, zone);
                return getResources().getQuantityString(R.plurals.calendar_item_due_later, days, days, day);
        }
    }

    /** Los avisos marcados, separados por comas («10 min antes, 1 h antes»); vacío si no hay ninguno. */
    private static String remindersText(Context ctx, @Nullable boolean[] flags) {
        if (flags == null) return "";
        List<String> labels = new ArrayList<>();
        if (TaskDraft.hasAtTimeFlag(flags)) {
            labels.add(ctx.getString(R.string.calendar_item_reminder_at_time));
        }
        int count = Math.min(flags.length, NotificationOffsets.count());
        for (int i = 0; i < count; i++) {
            if (flags[i]) labels.add(NotificationOffsets.labelFor(ctx, i));
        }
        StringBuilder out = new StringBuilder();
        for (String label : labels) {
            if (out.length() > 0) out.append(", ");
            out.append(label);
        }
        return out.toString();
    }

    // ---- evento del móvil (solo lectura) ----

    private void renderPhoneEvent(Bundle args) {
        Context ctx = requireContext();
        String calendarName = args.getString(ARG_CALENDAR_NAME);
        typeView.setText(calendarName != null && !calendarName.isEmpty()
                ? calendarName : getString(R.string.calendar_legend_event));
        typeDot.setVisibility(View.VISIBLE);
        ViewCompat.setBackgroundTintList(typeDot, ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(args.getInt(ARG_CALENDAR_COLOR), 255)));
        setTitle(args.getString(ARG_TITLE), false);
        doneTouch.setVisibility(View.GONE);

        long start = args.getLong(ARG_START);
        long end = Math.max(start, args.getLong(ARG_END));
        boolean allDay = args.getBoolean(ARG_ALL_DAY);
        rows.removeAllViews();
        String when = allDay
                // El fin de un día completo es exclusivo: su último día es el del fin menos 1 ms.
                ? getString(R.string.calendar_agenda_meta,
                        DateUtils.formatDateRange(ctx, start, Math.max(start, end - 1L), DATE_FLAGS),
                        getString(R.string.calendar_agenda_all_day))
                : DateUtils.formatDateRange(ctx, start, end, DATE_FLAGS | DateUtils.FORMAT_SHOW_TIME);
        addRow(R.drawable.ic_calendar_empty_24, R.color.bb_on_surface_muted, when);
        String description = args.getString(ARG_DESCRIPTION);
        if (description != null && !description.trim().isEmpty()) {
            addRow(R.drawable.ic_text_snippet_24, R.color.bb_on_surface_muted, description);
        }
        addRow(R.drawable.ic_calendar_24, R.color.bb_on_surface_muted,
                getString(R.string.calendar_item_phone_note));

        actions.setVisibility(View.GONE);
        openExternal.setVisibility(View.VISIBLE);
        long eventId = args.getLong(ARG_EVENT_ID);
        openExternal.setOnClickListener(v -> openInCalendarApp(eventId, start, end, allDay));
    }

    private void openInCalendarApp(long eventId, long start, long end, boolean allDay) {
        Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        if (!allDay) {
            // Una repetición se abre en su instancia, no en la primera de la serie.
            intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start);
            intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end);
        }
        try {
            startActivity(intent);
            dismissAllowingStateLoss();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.calendar_item_no_app, Toast.LENGTH_SHORT).show();
        }
    }

    // ---- piezas comunes ----

    private void setTitle(@Nullable String title, boolean struck) {
        titleView.setText(title != null && !title.trim().isEmpty()
                ? title : getString(R.string.calendar_untitled));
        int flags = titleView.getPaintFlags();
        titleView.setPaintFlags(struck ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
        titleView.setAlpha(struck ? 0.6f : 1f);
    }

    private void addRow(@DrawableRes int icon, @ColorRes int tint, CharSequence text) {
        View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_calendar_item_row, rows, false);
        ImageView image = row.findViewById(R.id.calendarItemRowIcon);
        image.setImageResource(icon);
        ImageViewCompat.setImageTintList(image,
                ColorStateList.valueOf(ContextCompat.getColor(requireContext(), tint)));
        ((TextView) row.findViewById(R.id.calendarItemRowText)).setText(text);
        rows.addView(row);
    }
}
