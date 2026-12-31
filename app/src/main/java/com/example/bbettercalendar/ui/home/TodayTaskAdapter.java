package com.example.bbettercalendar.ui.home;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.TextAppearanceSpan;
import android.util.SparseArray;
import android.util.SparseBooleanArray;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.PomodoroLock;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.ui.common.widget.ProjectAccents;

import java.util.ArrayList;
import java.util.List;

/**
 * Lista de tareas (type task) de Home — spec tasks-home-today. Bindea CalendarEntry
 * directamente (a diferencia de DayDetailAdapter/CalendarItem, que no lleva isDone)
 * para que el toggle del checkbox sea un solo salto hasta el DAO.
 *
 * <p>mejora-visual u6: marcar una tarea cambia la fila AL INSTANTE (casilla y letra apagada) y
 * avisa al fragment para la cuenta «Hoy, 3 hechas»; el guardado llega después (HomeViewModel) y, cuando Room
 * re-emite, DiffUtil mueve la fila a su sitio con animación. Hasta entonces un override local manda.
 *
 * <p>pomodoro-obligatorio: la tarea del pomodoro vivo ({@link #setRunning}) va la primera y con sus minutos en
 * directo; una que solo se completa con Pomodoro lleva un cronómetro ámbar en vez de casilla.
 *
 * <p>Rediseño (entrega 1): las filas no llevan botón de empezar. Tocar una la pone la siguiente
 * ({@link OnTaskChosenListener}) y la empieza el botón grande.
 */
public class TodayTaskAdapter extends RecyclerView.Adapter<TodayTaskAdapter.TaskViewHolder> {

    public interface OnTaskCheckedListener {
        void onTaskChecked(CalendarEntry entry, boolean isDone);
    }

    /** Botón "quitar" de la sección de atrasadas (spec tasks-recurrence). */
    public interface OnTaskRemoveListener {
        void onTaskRemove(CalendarEntry entry);
    }

    /** Toque en la fila de una tarea sin hacer. */
    public interface OnTaskChosenListener {
        void onTaskChosen(CalendarEntry entry);
    }

    /** Toque en el cronómetro de una tarea que solo se completa con Pomodoro. */
    public interface OnTaskLockedListener {
        void onTaskLocked(CalendarEntry entry);
    }

    /** Solo ha pasado el tiempo de la tarea en marcha: los minutos, sin tocar el resto de la fila. */
    private static final Object PAYLOAD_TIME = new Object();
    private static final String META_SEPARATOR = ", ";

    private final List<CalendarEntry> tasks = new ArrayList<>();
    // Como la mandó Room; tasks = lo mismo con la tarea en marcha la primera.
    private List<CalendarEntry> source = new ArrayList<>();
    @Nullable private RunningTask running;
    // Las atrasadas dicen desde cuándo y llevan «Quitar»; las de hoy, su hora.
    private final boolean overdue;
    private final OnTaskCheckedListener listener;
    // Sólo las atrasadas pasan un removeListener: habilita «Quitar».
    private final OnTaskRemoveListener removeListener;
    private OnTaskChosenListener chosenListener;
    private OnTaskLockedListener lockedListener;
    // u6: hecho/no hecho que el usuario acaba de marcar y que la BD aún no ha devuelto (id -> done).
    private final SparseBooleanArray pendingDone = new SparseBooleanArray();

    public void setOnTaskChosenListener(OnTaskChosenListener chosenListener) {
        this.chosenListener = chosenListener;
    }

    public void setOnTaskLockedListener(OnTaskLockedListener lockedListener) {
        this.lockedListener = lockedListener;
    }

    // u13: proyecto de cada fila = join en memoria projectId -> Project (nombre + colorIndex), sin
    // tocar el esquema. Lo alimenta HomeViewModel.getProjects() (LiveData de Room).
    private final SparseArray<Project> projectsById = new SparseArray<>();

    /** Proyectos para la línea secundaria de cada fila; null/vacío = sin proyecto. */
    public void setProjects(List<Project> projects) {
        projectsById.clear();
        if (projects != null) {
            for (Project project : projects) {
                projectsById.put(project.id, project);
            }
        }
        notifyDataSetChanged();
    }

    public TodayTaskAdapter(boolean overdue, OnTaskCheckedListener listener) {
        this(overdue, listener, null);
    }

    public TodayTaskAdapter(boolean overdue, OnTaskCheckedListener listener,
                            OnTaskRemoveListener removeListener) {
        this.overdue = overdue;
        this.listener = listener;
        this.removeListener = removeListener;
    }

    /** Nueva lista de Room: los cambios se animan (DiffUtil); un override ya guardado se olvida. */
    public void submitList(@Nullable List<CalendarEntry> newTasks) {
        List<CalendarEntry> next = newTasks == null ? new ArrayList<>() : new ArrayList<>(newTasks);
        for (CalendarEntry entry : next) {
            int i = pendingDone.indexOfKey(entry.getId());
            if (i >= 0 && pendingDone.valueAt(i) == entry.isDone()) {
                pendingDone.delete(entry.getId());
            }
        }
        source = next;
        showInOrder();
    }

    private void showInOrder() {
        List<CalendarEntry> next = running == null ? source : RunningTask.first(source, running.entryId);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new TaskDiff(tasks, next));
        tasks.clear();
        tasks.addAll(next);
        diff.dispatchUpdatesTo(this);
    }

    /**
     * La tarea del pomodoro vivo (null = ninguna); llega en cada tick. Al empezar, pausar o acabar cambia la
     * fila y su sitio; mientras corre solo se repintan los minutos.
     */
    public void setRunning(@Nullable RunningTask now) {
        RunningTask before = running;
        running = now;
        if (now == null ? before == null : now.sameRow(before)) {
            if (now != null && !now.looksLike(before)) notifyRow(now.entryId, PAYLOAD_TIME);
            return;
        }
        showInOrder();
        if (before != null) notifyRow(before.entryId, null);
        if (now != null) notifyRow(now.entryId, null);
    }

    private void notifyRow(int entryId, @Nullable Object payload) {
        for (int i = 0; i < tasks.size(); i++) {
            if (tasks.get(i).getId() == entryId) {
                notifyItemChanged(i, payload);
                return;
            }
        }
    }

    /** {@code entry} es la del pomodoro vivo y sigue sin hacer. */
    @Nullable
    private RunningTask runningOf(@NonNull CalendarEntry entry, boolean done) {
        return !done && running != null && running.entryId == entry.getId() ? running : null;
    }

    /** Hecho tal como se ve ahora (el override del usuario manda sobre la fila de Room). */
    public boolean isDoneNow(@NonNull CalendarEntry entry) {
        return pendingDone.get(entry.getId(), entry.isDone());
    }

    /** Tareas hechas tal como se ven ahora, para «Hoy, 3 hechas». */
    public int countDoneNow() {
        int done = 0;
        for (CalendarEntry entry : tasks) {
            if (isDoneNow(entry)) {
                done++;
            }
        }
        return done;
    }

    @NonNull
    @Override
    public TaskViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_today_task, parent, false);
        if (overdue) {
            view.setMinimumHeight(parent.getResources().getDimensionPixelSize(R.dimen.home_row_height_overdue));
            // La casilla sin marcar en rojo; marcada, sus colores. Un tinte no se puede quitar después.
            ((CheckBox) view.findViewById(R.id.taskDoneCheckbox))
                    .setButtonDrawable(R.drawable.bb_checkbox_button_overdue);
        }
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TaskViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty() || !onlyTime(payloads)) {
            onBindViewHolder(holder, position);
            return;
        }
        CalendarEntry entry = tasks.get(position);
        RunningTask live = runningOf(entry, isDoneNow(entry));
        if (live == null) return;
        CharSequence meta = metaLine(holder.itemView.getContext(), entry, live);
        if (!meta.toString().contentEquals(holder.meta.getText())) {
            holder.meta.setText(meta);
        }
    }

    private static boolean onlyTime(@NonNull List<Object> payloads) {
        for (Object payload : payloads) {
            if (payload != PAYLOAD_TIME) return false;
        }
        return true;
    }

    @Override
    public void onBindViewHolder(@NonNull TaskViewHolder holder, int position) {
        CalendarEntry entry = tasks.get(position);
        boolean done = isDoneNow(entry);

        // Quitar el listener antes de setChecked: el holder reciclado aún tiene el
        // callback de la fila anterior y dispararía un update fantasma.
        holder.checkbox.setOnCheckedChangeListener(null);
        holder.checkbox.setChecked(done);
        holder.checkbox.jumpDrawablesToCurrentState();

        holder.title.setText(entry.getTitle());
        bindDone(holder, entry, done);

        if (removeListener != null) {
            holder.remove.setVisibility(View.VISIBLE);
            holder.remove.setContentDescription(holder.itemView.getContext()
                    .getString(R.string.home_overdue_remove_desc, entry.getTitle()));
            holder.remove.setOnClickListener(v -> removeListener.onTaskRemove(entry));
        } else {
            holder.remove.setVisibility(View.GONE);
            holder.remove.setOnClickListener(null);
        }

        holder.checkbox.setOnCheckedChangeListener((button, isChecked) -> {
            if (button.isPressed()) {
                HapticFeedback.lightTap(button);
            }
            // Doherty: la fila cambia ya; el guardado lo hace el listener (HomeViewModel) después.
            pendingDone.put(entry.getId(), isChecked);
            bindDone(holder, entry, isChecked);
            if (listener != null) {
                listener.onTaskChecked(entry, isChecked);
            }
        });
    }

    /** Lo que cambia al marcarla: letra apagada, casilla o cronómetro, línea de abajo y qué hace la fila. */
    private void bindDone(@NonNull TaskViewHolder holder, @NonNull CalendarEntry entry, boolean done) {
        Context ctx = holder.itemView.getContext();
        holder.title.setTextColor(ContextCompat.getColor(ctx,
                done ? R.color.bb_on_surface_muted : R.color.bb_on_surface));
        RunningTask live = runningOf(entry, done);
        // Solo con Pomodoro: el cronómetro ocupa el sitio de la casilla y explica por qué no se marca.
        boolean locked = !done && PomodoroLock.isLocked(entry, entry.getAttributedMinutes());
        holder.checkbox.setVisibility(locked ? View.INVISIBLE : View.VISIBLE);
        holder.lock.setVisibility(locked ? View.VISIBLE : View.GONE);
        holder.lock.setContentDescription(
                ctx.getString(R.string.task_pomodoro_only_check_desc, entry.getTitle()));
        holder.lock.setOnClickListener(!locked || lockedListener == null ? null
                : v -> lockedListener.onTaskLocked(entry));

        holder.meta.setText(done ? projectName(ctx, entry) : metaLine(ctx, entry, live));
        Project project = projectOf(entry);
        holder.dot.setVisibility(overdue ? View.GONE : View.VISIBLE);
        holder.dot.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx,
                project == null ? R.color.bb_cat_3 : ProjectAccents.colorResFor(project.colorIndex))));

        boolean timed = !overdue && HomeTexts.hasTime(entry.getStartMillis());
        holder.time.setVisibility(timed ? View.VISIBLE : View.GONE);
        holder.time.setText(timed ? HomeTexts.clock(ctx, entry.getStartMillis()) : null);

        if (done || chosenListener == null) {
            holder.row.setOnClickListener(null);
            holder.row.setClickable(false);
            // Sin esto TalkBack seguiría ofreciendo «Ponerla la siguiente» en una fila que no responde.
            ViewCompat.removeAccessibilityAction(holder.row, AccessibilityActionCompat.ACTION_CLICK.getId());
        } else {
            holder.row.setOnClickListener(v -> chosenListener.onTaskChosen(entry));
            ViewCompat.replaceAccessibilityAction(holder.row, AccessibilityActionCompat.ACTION_CLICK,
                    ctx.getString(live != null ? R.string.home_open_focus : R.string.home_task_choose), null);
        }
    }

    @Nullable
    private Project projectOf(@NonNull CalendarEntry entry) {
        return entry.getProjectId() > 0 ? projectsById.get(entry.getProjectId()) : null;
    }

    @NonNull
    private String projectName(@NonNull Context ctx, @NonNull CalendarEntry entry) {
        Project project = projectOf(entry);
        return project == null ? ctx.getString(R.string.home_no_project) : project.name;
    }

    /**
     * De hoy: proyecto y minutos, «Tesis final, 25 de 60 min». Atrasada: «Atrasada, de ayer» en rojo. En ámbar y
     * delante, «En marcha» o «Solo con Pomodoro». {@code live} = la tarea del pomodoro vivo, con los minutos del
     * bloque actual.
     */
    @NonNull
    private CharSequence metaLine(@NonNull Context ctx, @NonNull CalendarEntry entry, @Nullable RunningTask live) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        boolean locked = PomodoroLock.isLocked(entry, entry.getAttributedMinutes());
        if (live != null) {
            appendTinted(sb, ctx, ctx.getString(phaseText(live.phase)), R.color.bb_primary_bright);
        } else if (overdue) {
            appendTinted(sb, ctx, HomeTexts.overdue(ctx, entry), R.color.bb_danger);
        } else if (locked) {
            appendTinted(sb, ctx, ctx.getString(R.string.task_pomodoro_only), R.color.bb_primary_bright);
        } else {
            sb.append(projectName(ctx, entry));
        }
        int goal = entry.getTargetMinutes();
        if (goal > 0 && (!overdue || live != null || locked)) {
            int minutes = live == null ? entry.getAttributedMinutes() : live.minutes(entry.getAttributedMinutes());
            sb.append(META_SEPARATOR).append(minutes > 0 ? ctx.getString(R.string.home_minutes_done, minutes, goal)
                    : ctx.getString(R.string.home_minutes_goal, goal));
        }
        if (!overdue && (live != null || locked) && projectOf(entry) != null) {
            sb.append(META_SEPARATOR).append(projectName(ctx, entry));
        }
        return sb;
    }

    private static void appendTinted(@NonNull SpannableStringBuilder sb, @NonNull Context ctx, @NonNull String text,
                                     int colorRes) {
        sb.append(text);
        sb.setSpan(new TextAppearanceSpan(ctx, R.style.TextAppearance_BBetter_Label_Semibold), 0, sb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(ContextCompat.getColor(ctx, colorRes)), 0, sb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    @StringRes
    private static int phaseText(@NonNull RunningTask.Phase phase) {
        switch (phase) {
            case PAUSED: return R.string.task_session_paused;
            case REST: return R.string.task_session_rest;
            default: return R.string.task_session_running;
        }
    }

    @Override
    public int getItemCount() {
        return tasks.size();
    }

    /** Misma fila = mismo id; mismo contenido = lo que pinta la fila. */
    private static final class TaskDiff extends DiffUtil.Callback {
        private final List<CalendarEntry> before;
        private final List<CalendarEntry> after;

        TaskDiff(List<CalendarEntry> before, List<CalendarEntry> after) {
            this.before = before;
            this.after = after;
        }

        @Override
        public int getOldListSize() {
            return before.size();
        }

        @Override
        public int getNewListSize() {
            return after.size();
        }

        @Override
        public boolean areItemsTheSame(int oldPos, int newPos) {
            return before.get(oldPos).getId() == after.get(newPos).getId();
        }

        @Override
        public boolean areContentsTheSame(int oldPos, int newPos) {
            CalendarEntry a = before.get(oldPos);
            CalendarEntry b = after.get(newPos);
            return a.isDone() == b.isDone()
                    && a.getStartMillis() == b.getStartMillis()
                    && a.getTargetMinutes() == b.getTargetMinutes()
                    && a.getAttributedMinutes() == b.getAttributedMinutes()
                    && a.isPomodoroOnly() == b.isPomodoroOnly()
                    && a.getProjectId() == b.getProjectId()
                    && a.getSeriesMissedCount() == b.getSeriesMissedCount()
                    && equal(a.getTitle(), b.getTitle());
        }

        private static boolean equal(@Nullable String x, @Nullable String y) {
            return x == null ? y == null : x.equals(y);
        }
    }

    static class TaskViewHolder extends RecyclerView.ViewHolder {
        final CheckBox checkbox;
        final TextView title;
        final TextView meta;
        final TextView time;
        final TextView remove;
        final ImageView dot;
        final View lock;
        final View row;

        TaskViewHolder(@NonNull View itemView) {
            super(itemView);
            row = itemView.findViewById(R.id.taskRow);
            checkbox = itemView.findViewById(R.id.taskDoneCheckbox);
            title = itemView.findViewById(R.id.taskTitleText);
            meta = itemView.findViewById(R.id.taskMetaText);
            time = itemView.findViewById(R.id.taskTimeText);
            remove = itemView.findViewById(R.id.taskRemoveButton);
            dot = itemView.findViewById(R.id.taskProjectDot);
            lock = itemView.findViewById(R.id.taskPomodoroLock);
        }
    }
}
