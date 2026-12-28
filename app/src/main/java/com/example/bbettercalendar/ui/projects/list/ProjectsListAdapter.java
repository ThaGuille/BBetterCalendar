package com.example.bbettercalendar.ui.projects.list;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Paint;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.projects.TaskSubtask;
import com.example.bbettercalendar.projects.domain.NextTaskRule;
import com.example.bbettercalendar.projects.domain.TaskOrdering;
import com.example.bbettercalendar.projects.domain.TaskSnapshot;
import com.example.bbettercalendar.ui.common.widget.FocusTimerButton;
import com.example.bbettercalendar.ui.common.widget.ProgressRingView;
import com.example.bbettercalendar.ui.common.widget.ProjectAccents;
import com.example.bbettercalendar.ui.common.widget.TaskCheckView;
import com.example.bbettercalendar.ui.projects.ProjectsScreenModel;
import com.example.bbettercalendar.ui.projects.picker.PickerLabels;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The scrolling content of the Projects screen: the R2 summary, the sort control, one card per section
 * (pending tasks, "Add task", folded done tasks) and the add-section button, or the empty state of a project
 * without tasks. The rows of a card keep the view of their task (views are moved, not rebuilt), so the check
 * pop is not cut short and the screen can animate a task that changes place.
 */
public class ProjectsListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    /** What the screen does with the taps. */
    public interface Host {
        void onSortClick(@NonNull View anchor);
        void onSectionToggle(int sectionId);
        void onSectionDoneToggle(int sectionId);
        void onSectionAdd(int sectionId);
        void onSectionMenu(@NonNull ProjectsScreenModel.Section section, @NonNull View anchor);
        void onAddSection();
        void onAddFirstTask();
        void onTaskChecked(@NonNull TaskSnapshot task, boolean checked);

        /** The check of a task that only a pomodoro completes. */
        void onTaskLocked(@NonNull TaskSnapshot task);
        void onTaskOpen(@NonNull TaskSnapshot task);
        void onTaskFocus(@NonNull TaskSnapshot task);
        void onSubtaskToggle(@NonNull ProjectsScreenModel.Row row, @NonNull TaskSubtask subtask);
        /** The adapter is about to open or close the subtasks of a row: the change can be animated. */
        void onBeforeUnfold();
    }

    private static final int T_SUMMARY = 0;
    private static final int T_SORT = 1;
    private static final int T_SECTION = 2;
    private static final int T_ADD_SECTION = 3;
    private static final int T_EMPTY = 4;

    private final Host host;
    private final Set<Long> subtasksOpen = new HashSet<>();
    private ProjectsScreenModel model;
    private int runningEntryId;
    private float runningProgress;

    public ProjectsListAdapter(@NonNull Host host) {
        this.host = host;
        setHasStableIds(true); // a refresh keeps the view of every card, and with it the ones of its rows
    }

    public void submit(ProjectsScreenModel model) {
        this.model = model;
        notifyDataSetChanged();
    }

    /** The Focus session is running for {@code entryId} (0 = none) with this progress. */
    public void setRunning(int entryId, float progress) {
        if (entryId == runningEntryId && Math.abs(progress - runningProgress) < 0.01f) return;
        runningEntryId = entryId;
        runningProgress = progress;
        notifyDataSetChanged();
    }

    // ---------------------------------------------------------------- adapter

    @Override
    public int getItemCount() {
        if (model == null || model.noProjects()) return 0;
        if (model.noTasks()) return 2;
        return firstSection() + model.sections.size() + 1;
    }

    /** Position of the first section card: the sort control is there only when there is something to sort. */
    private int firstSection() {
        return model.total > 1 ? 2 : 1;
    }

    @Override
    public int getItemViewType(int position) {
        if (position == 0) return T_SUMMARY;
        if (model.noTasks()) return T_EMPTY;
        if (position < firstSection()) return T_SORT;
        return position == getItemCount() - 1 ? T_ADD_SECTION : T_SECTION;
    }

    @Override
    public long getItemId(int position) {
        int type = getItemViewType(position);
        return type == T_SECTION ? model.sections.get(position - firstSection()).id : -1L - type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater in = LayoutInflater.from(parent.getContext());
        switch (viewType) {
            case T_SUMMARY:
                return new Holder(in.inflate(R.layout.item_projects_summary, parent, false));
            case T_SORT:
                return new Holder(in.inflate(R.layout.item_projects_sort_label, parent, false));
            case T_ADD_SECTION:
                return new Holder(in.inflate(R.layout.item_projects_add_section, parent, false));
            case T_EMPTY:
                return new Holder(in.inflate(R.layout.item_projects_empty_tasks, parent, false));
            default:
                return new Holder(in.inflate(R.layout.item_projects_section, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        View v = holder.itemView;
        switch (getItemViewType(position)) {
            case T_SUMMARY:
                bindSummary(v);
                break;
            case T_SORT:
                bindSort(v);
                break;
            case T_ADD_SECTION:
                v.findViewById(R.id.projectsAddSection).setOnClickListener(x -> host.onAddSection());
                break;
            case T_EMPTY:
                v.findViewById(R.id.projectsAddFirstTask).setOnClickListener(x -> host.onAddFirstTask());
                break;
            default:
                bindSection(v, model.sections.get(position - firstSection()));
                break;
        }
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        Holder(@NonNull View itemView) {
            super(itemView);
        }
    }

    private void bindSort(View v) {
        String name = sortLabel(v.getContext(), model.sort);
        ((TextView) v.findViewById(R.id.projectsSortLabel)).setText(name);
        View button = v.findViewById(R.id.projectsSortButton);
        button.setContentDescription(v.getContext().getString(R.string.projects_main_sort_desc, name));
        button.setOnClickListener(host::onSortClick);
    }

    /** Name of an order: the sort control and its menu. */
    public static String sortLabel(Context context, TaskOrdering.Mode mode) {
        switch (mode) {
            case PRIORITY:
                return context.getString(R.string.projects_main_sort_priority);
            case RECENT:
                return context.getString(R.string.projects_main_sort_recent);
            case UPCOMING:
            default:
                return context.getString(R.string.projects_main_sort_upcoming);
        }
    }

    // ---------------------------------------------------------------- summary

    private void bindSummary(View v) {
        Context c = v.getContext();
        Resources res = c.getResources();
        int accent = ContextCompat.getColor(c, ProjectAccents.colorResFor(
                model.selectedProject == null ? 0 : model.selectedProject.colorIndex));
        v.findViewById(R.id.projectsSummaryGlow).setBackgroundTintList(ColorStateList.valueOf(accent));
        ProgressRingView ring = v.findViewById(R.id.projectsSummaryRing);
        ring.setRingColor(accent);
        ring.setProgress(model.percent, false);
        // 0 % of nothing says nothing.
        ring.setVisibility(model.summaryState == NextTaskRule.SummaryState.EMPTY ? View.GONE : View.VISIBLE);
        ((TextView) v.findViewById(R.id.projectsSummaryName))
                .setText(model.selectedProject == null ? "" : model.selectedProject.name);

        String done;
        switch (model.summaryState) {
            case EMPTY:
                done = c.getString(R.string.projects_main_summary_no_tasks);
                break;
            case ALL_DONE:
                done = c.getString(R.string.projects_main_summary_all_done);
                break;
            default:
                done = c.getString(R.string.projects_main_summary_done, model.done, model.total);
                break;
        }
        setFact(v, R.id.projectsSummaryDone, done);
        setFact(v, R.id.projectsSummaryLate, model.late == 0 ? null
                : res.getQuantityString(R.plurals.projects_main_summary_late, model.late, model.late));
        setFact(v, R.id.projectsSummaryToday, model.dueToday == 0 ? null
                : res.getQuantityString(R.plurals.projects_main_summary_today, model.dueToday, model.dueToday));
        setFact(v, R.id.projectsSummaryDays, model.daysToDue == null ? null : deadline(res, model.daysToDue));
        v.findViewById(R.id.projectsSummaryFocused)
                .setVisibility(model.focusedWeekMinutes > 0 ? View.VISIBLE : View.GONE);
        ((TextView) v.findViewById(R.id.projectsSummaryFocusedText)).setText(c.getString(
                R.string.projects_main_summary_focused, PickerLabels.durationLabel(model.focusedWeekMinutes)));

        View nextGroup = v.findViewById(R.id.projectsSummaryNext);
        nextGroup.setVisibility(model.showsNext() ? View.VISIBLE : View.GONE);
        if (!model.showsNext()) return;
        TaskSnapshot next = model.next;
        ((TextView) v.findViewById(R.id.projectsSummaryTitle)).setText(next.title);
        v.findViewById(R.id.projectsSummaryNextOpen).setOnClickListener(x -> host.onTaskOpen(next));
        bindFocus(v.findViewById(R.id.projectsSummaryFocus), model.nextRow);
    }

    private static void setFact(View root, int id, String text) {
        TextView view = root.findViewById(id);
        view.setVisibility(text == null ? View.GONE : View.VISIBLE);
        view.setText(text);
    }

    private static String deadline(Resources res, int days) {
        if (days == 0) return res.getString(R.string.projects_main_deadline_today);
        int n = Math.abs(days);
        return res.getQuantityString(days > 0
                ? R.plurals.projects_main_deadline_in : R.plurals.projects_main_deadline_past, n, n);
    }

    /** The timer of a task, the same in its row and in the summary: only where there is a time to focus. */
    private void bindFocus(FocusTimerButton button, ProjectsScreenModel.Row r) {
        button.setVisibility(r.offersFocus() ? View.VISIBLE : View.GONE);
        if (!r.offersFocus()) return;
        TaskSnapshot t = r.task;
        button.setGoal(t.attributedMinutes, r.minutes);
        button.setPlayIcon(t.isPomodoroLocked()); // its check already is the stopwatch
        applyRunning(button, t.id);
        String desc = button.getContext().getString(button.isRunning()
                ? R.string.widget_focus_timer_open : R.string.project_focus_desc, t.title);
        button.setContentDescription(desc);
        TooltipCompat.setTooltipText(button, desc);
        button.setOnClickListener(x -> host.onTaskFocus(t));
    }

    private void applyRunning(FocusTimerButton button, long entryId) {
        boolean running = runningEntryId != 0 && runningEntryId == entryId;
        button.setRunning(running);
        if (running) button.setProgress(runningProgress);
    }

    // ---------------------------------------------------------------- sections

    private void bindSection(View card, ProjectsScreenModel.Section s) {
        Context c = card.getContext();
        ((TextView) card.findViewById(R.id.projectsSectionName)).setText(s.name);
        ((TextView) card.findViewById(R.id.projectsSectionCount))
                .setText(s.total == 0 ? "" : c.getString(R.string.projects_main_section_count, s.done, s.total));
        card.findViewById(R.id.projectsSectionChevron).setRotation(s.collapsed ? 0f : 180f);

        View header = card.findViewById(R.id.projectsSectionHeader);
        header.setContentDescription(c.getString(s.collapsed
                ? R.string.projects_main_section_expand_desc
                : R.string.projects_main_section_collapse_desc, s.name));
        header.setOnClickListener(x -> host.onSectionToggle(s.id));
        View menu = card.findViewById(R.id.projectsSectionMenu);
        menu.setContentDescription(c.getString(R.string.projects_main_section_menu_desc, s.name));
        TooltipCompat.setTooltipText(menu, menu.getContentDescription());
        menu.setOnClickListener(x -> host.onSectionMenu(s, menu));
        header.setOnLongClickListener(x -> {
            host.onSectionMenu(s, menu);
            return true;
        });

        card.findViewById(R.id.projectsSectionBody).setVisibility(s.collapsed ? View.GONE : View.VISIBLE);
        if (s.collapsed) return;
        bindRows(card.findViewById(R.id.projectsSectionRows), s.rows, false);
        View add = card.findViewById(R.id.projectsSectionAdd);
        add.setContentDescription(c.getString(R.string.projects_main_section_add_desc, s.name));
        add.setOnClickListener(x -> host.onSectionAdd(s.id));

        int n = s.doneRows.size();
        View doneHeader = card.findViewById(R.id.projectsSectionDoneHeader);
        doneHeader.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        doneHeader.setContentDescription(c.getString(s.doneOpen
                ? R.string.projects_main_done_hide_desc : R.string.projects_main_done_show_desc, n));
        doneHeader.setOnClickListener(x -> host.onSectionDoneToggle(s.id));
        ((TextView) card.findViewById(R.id.projectsSectionDoneTitle))
                .setText(c.getString(R.string.projects_main_done_group, n));
        card.findViewById(R.id.projectsSectionDoneChevron).setRotation(s.doneOpen ? 180f : 0f);
        LinearLayout doneRows = card.findViewById(R.id.projectsSectionDoneRows);
        doneRows.setVisibility(s.doneOpen && n > 0 ? View.VISIBLE : View.GONE);
        if (s.doneOpen) bindRows(doneRows, s.doneRows, true);
    }

    /** Every task keeps its view: the view moves to the new place and only the missing ones are created. */
    private void bindRows(LinearLayout list, List<ProjectsScreenModel.Row> rows, boolean doneGroup) {
        LayoutInflater in = LayoutInflater.from(list.getContext());
        for (int i = 0; i < rows.size(); i++) {
            ProjectsScreenModel.Row r = rows.get(i);
            int at = indexOf(list, r.task.id);
            if (at < 0 && i < list.getChildCount() && !contains(rows, idAt(list, i))) at = i; // free to reuse
            View row;
            if (at < 0) {
                row = in.inflate(R.layout.item_projects_task_row, list, false);
                row.setTag(new RowViews(row));
                list.addView(row, i);
            } else {
                row = list.getChildAt(at);
                if (at != i) {
                    list.removeViewAt(at);
                    list.addView(row, i);
                }
            }
            bindRow(row, r, doneGroup);
        }
        while (list.getChildCount() > rows.size()) list.removeViewAt(list.getChildCount() - 1);
    }

    private static long idAt(LinearLayout list, int index) {
        return ((RowViews) list.getChildAt(index).getTag()).taskId;
    }

    private static int indexOf(LinearLayout list, long taskId) {
        for (int i = 0; i < list.getChildCount(); i++) {
            if (idAt(list, i) == taskId) return i;
        }
        return -1;
    }

    private static boolean contains(List<ProjectsScreenModel.Row> rows, long taskId) {
        for (ProjectsScreenModel.Row r : rows) {
            if (r.task.id == taskId) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- task rows

    private static final class RowViews {
        long taskId;
        final TaskCheckView check;
        final View body;
        final TextView title;
        final View meta;
        final TextView when;
        final TextView duration;
        final TextView pomodoroOnly;
        final View priority;
        final ImageView priorityIcon;
        final TextView priorityName;
        final View repeat;
        final View reminder;
        final View lock;
        final View note;
        final View tag;
        final ImageView tagIcon;
        final TextView tagName;
        final FocusTimerButton focus;
        final View subtasks;
        final TextView subtasksCount;
        final View subtasksChevron;
        final LinearLayout subtaskList;

        RowViews(View row) {
            check = row.findViewById(R.id.projectsTaskCheck);
            body = row.findViewById(R.id.projectsTaskBody);
            title = row.findViewById(R.id.projectsTaskTitle);
            meta = row.findViewById(R.id.projectsTaskMeta);
            when = row.findViewById(R.id.projectsTaskWhen);
            duration = row.findViewById(R.id.projectsTaskDuration);
            pomodoroOnly = row.findViewById(R.id.projectsTaskPomodoroOnly);
            priority = row.findViewById(R.id.projectsTaskPriority);
            priorityIcon = row.findViewById(R.id.projectsTaskPriorityIcon);
            priorityName = row.findViewById(R.id.projectsTaskPriorityName);
            repeat = row.findViewById(R.id.projectsTaskIconRepeat);
            reminder = row.findViewById(R.id.projectsTaskIconReminder);
            lock = row.findViewById(R.id.projectsTaskIconLock);
            note = row.findViewById(R.id.projectsTaskIconNote);
            tag = row.findViewById(R.id.projectsTaskTag);
            tagIcon = row.findViewById(R.id.projectsTaskTagIcon);
            tagName = row.findViewById(R.id.projectsTaskTagName);
            focus = row.findViewById(R.id.projectsTaskFocus);
            subtasks = row.findViewById(R.id.projectsTaskSubtasks);
            subtasksCount = row.findViewById(R.id.projectsTaskSubtasksCount);
            subtasksChevron = row.findViewById(R.id.projectsTaskSubtasksChevron);
            subtaskList = row.findViewById(R.id.projectsTaskSubtaskList);
        }
    }

    /** {@code doneGroup} = the row is in the folded "Done" group, where only the title matters. */
    private void bindRow(View row, ProjectsScreenModel.Row r, boolean doneGroup) {
        Context c = row.getContext();
        RowViews v = (RowViews) row.getTag();
        TaskSnapshot t = r.task;
        v.taskId = t.id;

        v.check.setOnCheckedChangeListener(null);
        v.check.setPriority(t.priority);
        v.check.setTaskTitle(t.title);
        v.check.setChecked(t.done);
        v.check.setPomodoroLocked(t.isPomodoroLocked(), () -> host.onTaskLocked(t));
        v.check.setOnCheckedChangeListener((view, checked) -> host.onTaskChecked(t, checked));

        v.title.setText(t.title);
        int titleFlags = v.title.getPaintFlags();
        v.title.setPaintFlags(t.done ? titleFlags | Paint.STRIKE_THRU_TEXT_FLAG
                : titleFlags & ~Paint.STRIKE_THRU_TEXT_FLAG);
        v.title.setTextColor(ContextCompat.getColor(c,
                t.done ? R.color.bb_on_surface_muted : R.color.bb_on_surface));
        v.body.setOnClickListener(x -> host.onTaskOpen(t));

        bindMeta(v, r, doneGroup, c);
        bindFocus(v.focus, r);

        if (doneGroup || r.subtasks.isEmpty()) {
            v.subtasks.setVisibility(View.GONE);
            v.subtaskList.setVisibility(View.GONE);
            return;
        }
        boolean open = subtasksOpen.contains(t.id);
        v.subtasks.setVisibility(View.VISIBLE);
        v.subtasksCount.setText(c.getString(R.string.projects_main_section_count,
                r.subtasksDone, r.subtasks.size()));
        v.subtasksChevron.setRotation(open ? 180f : 0f);
        v.subtasks.setContentDescription(c.getString(open ? R.string.projects_main_subtasks_hide_desc
                : R.string.projects_main_subtasks_show_desc, r.subtasksDone, r.subtasks.size()));
        TooltipCompat.setTooltipText(v.subtasks, v.subtasks.getContentDescription());
        v.subtasks.setOnClickListener(x -> {
            host.onBeforeUnfold();
            if (!subtasksOpen.remove(t.id)) subtasksOpen.add(t.id);
            notifyDataSetChanged();
        });
        bindSubtasks(v, r, open);
    }

    /** The line under the title: day, duration, priority and tag in words, the extras as icons. */
    private static void bindMeta(RowViews v, ProjectsScreenModel.Row r, boolean doneGroup, Context c) {
        TaskSnapshot t = r.task;
        boolean priority = t.priority >= TaskCheckView.PRIORITY_MEDIUM;
        boolean any = t.hasDate() || r.minutes > 0 || priority || r.tag != null || r.repeats || r.hasReminder
                || t.blockOnFocus || r.hasNote;
        v.meta.setVisibility(any && !doneGroup ? View.VISIBLE : View.GONE);
        if (!any || doneGroup) return;

        bindWhen(v, t, c);
        v.duration.setVisibility(r.minutes > 0 ? View.VISIBLE : View.GONE);
        v.duration.setText(PickerLabels.durationLabel(r.minutes));
        v.pomodoroOnly.setVisibility(t.isPomodoroLocked() ? View.VISIBLE : View.GONE);
        v.priority.setVisibility(priority ? View.VISIBLE : View.GONE);
        if (priority) {
            String name = c.getString(t.priority >= TaskCheckView.PRIORITY_HIGH
                    ? R.string.projects_picker_pri_high : R.string.projects_picker_pri_medium);
            v.priorityIcon.setImageTintList(ColorStateList.valueOf(v.check.borderColorFor(t.priority)));
            v.priorityName.setText(name);
            v.priorityName.setContentDescription(c.getString(R.string.projects_main_priority_desc, name));
        }
        v.tag.setVisibility(r.tag == null ? View.GONE : View.VISIBLE);
        if (r.tag != null) {
            v.tagIcon.setImageResource(ProjectAccents.tagIconRes(r.tag.iconKey));
            v.tagIcon.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(c, ProjectAccents.tagColorRes(r.tag.colorKey))));
            v.tagName.setText(r.tag.name);
            v.tagName.setContentDescription(c.getString(R.string.projects_main_tag_desc, r.tag.name));
        }
        v.repeat.setVisibility(r.repeats ? View.VISIBLE : View.GONE);
        v.reminder.setVisibility(r.hasReminder ? View.VISIBLE : View.GONE);
        v.lock.setVisibility(t.blockOnFocus ? View.VISIBLE : View.GONE);
        v.note.setVisibility(r.hasNote ? View.VISIBLE : View.GONE);
    }

    private void bindSubtasks(RowViews v, ProjectsScreenModel.Row r, boolean open) {
        if (!open) {
            v.subtaskList.setVisibility(View.GONE);
            return;
        }
        v.subtaskList.setVisibility(View.VISIBLE);
        LayoutInflater in = LayoutInflater.from(v.subtaskList.getContext());
        while (v.subtaskList.getChildCount() < r.subtasks.size()) {
            v.subtaskList.addView(in.inflate(R.layout.item_projects_subtask, v.subtaskList, false));
        }
        while (v.subtaskList.getChildCount() > r.subtasks.size()) {
            v.subtaskList.removeViewAt(v.subtaskList.getChildCount() - 1);
        }
        for (int i = 0; i < r.subtasks.size(); i++) {
            TaskSubtask sub = r.subtasks.get(i);
            View item = v.subtaskList.getChildAt(i);
            TaskCheckView check = item.findViewById(R.id.projectsSubtaskCheck);
            check.setOnCheckedChangeListener(null);
            check.setTaskTitle(sub.title);
            check.setChecked(sub.done);
            check.setOnCheckedChangeListener((view, checked) -> host.onSubtaskToggle(r, sub));
            TextView title = item.findViewById(R.id.projectsSubtaskTitle);
            title.setText(sub.title);
            int flags = title.getPaintFlags();
            title.setPaintFlags(sub.done ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                    : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
            title.setTextColor(ContextCompat.getColor(item.getContext(),
                    sub.done ? R.color.bb_on_surface_muted : R.color.bb_on_surface));
        }
    }

    private static void bindWhen(RowViews v, TaskSnapshot t, Context c) {
        if (!t.hasDate()) {
            v.when.setVisibility(View.GONE);
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate due = Instant.ofEpochMilli(t.dueMillis).atZone(zone).toLocalDate();
        long offset = ChronoUnit.DAYS.between(today, due);
        String day;
        if (offset == 0) {
            day = c.getString(R.string.projects_main_when_today);
        } else if (offset == 1) {
            day = c.getString(R.string.projects_main_when_tomorrow);
        } else if (offset == -1) {
            day = c.getString(R.string.projects_main_when_yesterday);
        } else {
            day = PickerLabels.nearDayLabel(due, today, Locale.getDefault());
        }
        String text = t.hasTime
                ? c.getString(R.string.projects_main_when_with_time, day,
                        DateFormat.getTimeFormat(c).format(new Date(t.dueMillis)))
                : day;
        // Red alone did not say why: the word does.
        if (offset < 0 && !t.done) text = c.getString(R.string.projects_main_when_late, text);
        v.when.setVisibility(View.VISIBLE);
        v.when.setText(text);
        int color;
        if (t.done) {
            color = R.color.bb_on_surface_muted;
        } else if (offset < 0) {
            color = R.color.bb_danger;
        } else if (offset == 0) {
            color = R.color.bb_primary_bright;
        } else {
            color = R.color.bb_on_surface_muted;
        }
        v.when.setTextColor(ColorUtils.setAlphaComponent(ContextCompat.getColor(c, color), 255));
    }
}
