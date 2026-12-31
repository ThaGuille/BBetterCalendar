package com.example.bbettercalendar.ui.common.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Checkable;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.common.motion.Motion;

/**
 * Square check of a task (rediseno-proyectos u3, D-P03): a 22dp box ({@code app:checkSmall} = 18dp, for
 * subtasks) inside a touch target of at least 48dp. Unchecked it shows only a border whose colour is the
 * task priority (3 = bb_danger, 2 = bb_secondary, 0 and 1 = bb_checkbox_border); checked it is filled
 * with bb_primary_bright and a tick. Checking pops the box (scale with overshoot, through
 * {@link Motion}); with the system animations off it just changes.
 *
 * <p>{@link #toggle()} (a tap) notifies the {@link OnCheckedChangeListener}; {@link #setChecked(boolean)}
 * does not, so a RecyclerView can bind a row without firing it. The content description is
 * "Complete: title" / "Uncheck: title" (see {@link #setTaskTitle}).
 *
 * <p>A task that only a pomodoro completes ({@link #setPomodoroLocked}) has no box to check: it shows the
 * amber stopwatch, and a tap changes nothing but calls the {@link OnLockedClickListener}, which says why.
 */
public class TaskCheckView extends View implements Checkable {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(@NonNull TaskCheckView view, boolean isChecked);
    }

    /** A tap on the stopwatch of a task that only a pomodoro completes. */
    public interface OnLockedClickListener {
        void onLockedClick();
    }

    /** Priority colours (spec D-P03). */
    public static final int PRIORITY_HIGH = 3;
    public static final int PRIORITY_MEDIUM = 2;

    private static final float POP_FROM = 0.78f;

    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tick = new Path();
    private final RectF boxRect = new RectF();
    private final boolean small;
    private final float boxSize;
    private final float radius;
    private final int touch;
    @ColorInt private final int fill;
    @ColorInt private final int borderDefault;
    @ColorInt private final int borderMedium;
    @ColorInt private final int borderHigh;
    private final int stopwatchSize;
    @Nullable private Drawable stopwatch; // loaded by the first locked task

    private boolean checked;
    private boolean pomodoroLocked;
    @Nullable private OnLockedClickListener lockedListener;
    private int priority;
    @Nullable private String taskTitle;
    @Nullable private OnCheckedChangeListener listener;
    @Nullable private ValueAnimator pop;
    private float scale = 1f;

    public TaskCheckView(@NonNull Context context) {
        this(context, null);
    }

    public TaskCheckView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public TaskCheckView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        boolean isSmall = false;
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.TaskCheckView, defStyleAttr, 0);
        try {
            isSmall = a.getBoolean(R.styleable.TaskCheckView_checkSmall, false);
        } finally {
            a.recycle();
        }
        small = isSmall;
        boxSize = getResources().getDimension(small
                ? R.dimen.widget_task_check_box_small : R.dimen.widget_task_check_box);
        radius = getResources().getDimension(small
                ? R.dimen.widget_task_check_radius_small : R.dimen.widget_task_check_radius);
        touch = getResources().getDimensionPixelSize(R.dimen.widget_task_check_touch);
        stopwatchSize = getResources().getDimensionPixelSize(R.dimen.widget_task_check_stopwatch);
        fill = ContextCompat.getColor(context, R.color.bb_primary_bright);
        borderDefault = ContextCompat.getColor(context, R.color.bb_checkbox_border);
        borderMedium = ContextCompat.getColor(context, R.color.bb_secondary);
        borderHigh = ContextCompat.getColor(context, R.color.bb_danger);
        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        tickPaint.setStrokeJoin(Paint.Join.ROUND);
        tickPaint.setStrokeWidth(getResources().getDimension(R.dimen.widget_task_check_tick));
        tickPaint.setColor(ContextCompat.getColor(context, R.color.bb_surface));
        boxPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(getResources().getDimension(R.dimen.widget_task_check_stroke));
        setClickable(true);
        setFocusable(true);
        setMinimumWidth(touch);
        setMinimumHeight(touch);
        updateDescription();
    }

    // ------------------------------------------------------------------ API

    /** Priority of the task: 3 = danger border, 2 = secondary border, anything else = the neutral border. */
    public void setPriority(int priority) {
        if (this.priority != priority) {
            this.priority = priority;
            invalidate();
        }
    }

    public int getPriority() {
        return priority;
    }

    /** Border colour for a priority (also used by the JVM-free callers that want the same mapping). */
    @ColorInt
    public int borderColorFor(int priority) {
        if (priority >= PRIORITY_HIGH) {
            return borderHigh;
        }
        return priority == PRIORITY_MEDIUM ? borderMedium : borderDefault;
    }

    /** Title used by the content description ("Complete: title"). Null = a generic description. */
    public void setTaskTitle(@Nullable String title) {
        taskTitle = title;
        updateDescription();
    }

    public void setOnCheckedChangeListener(@Nullable OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    /** Only a pomodoro completes the task: stopwatch instead of the box, {@code listener} on a tap. */
    public void setPomodoroLocked(boolean locked, @Nullable OnLockedClickListener listener) {
        lockedListener = listener;
        if (pomodoroLocked == locked) {
            return;
        }
        pomodoroLocked = locked;
        if (locked && stopwatch == null) {
            Drawable d = ContextCompat.getDrawable(getContext(), R.drawable.ic_timer_24);
            if (d != null) {
                stopwatch = DrawableCompat.wrap(d.mutate());
                DrawableCompat.setTint(stopwatch, ContextCompat.getColor(getContext(), R.color.bb_primary_bright));
            }
        }
        updateDescription();
        invalidate();
    }

    /** The stopwatch shows: a locked task that is not checked. */
    private boolean showsStopwatch() {
        return pomodoroLocked && !checked;
    }

    public boolean isSmall() {
        return small;
    }

    @Override
    public boolean isChecked() {
        return checked;
    }

    /** Sets the state without animation and without calling the listener (use it when binding a row). */
    @Override
    public void setChecked(boolean checked) {
        if (this.checked == checked) {
            return;
        }
        cancelPop();
        this.checked = checked;
        updateDescription();
        invalidate();
    }

    /** What a tap does: flips the state, plays the pop when it becomes checked and notifies the listener. */
    @Override
    public void toggle() {
        checked = !checked;
        updateDescription();
        if (checked) {
            playPop();
        } else {
            cancelPop();
        }
        invalidate();
        if (listener != null) {
            listener.onCheckedChanged(this, checked);
        }
    }

    @Override
    public boolean performClick() {
        if (showsStopwatch()) {
            if (lockedListener != null) {
                lockedListener.onLockedClick();
            }
            return super.performClick();
        }
        toggle();
        return super.performClick();
    }

    // ------------------------------------------------------------------ look

    private void updateDescription() {
        Context c = getContext();
        String text;
        if (showsStopwatch()) {
            text = c.getString(R.string.task_pomodoro_only_check_desc, taskTitle == null ? "" : taskTitle);
        } else if (taskTitle == null || taskTitle.isEmpty()) {
            text = c.getString(checked ? R.string.widget_task_check_uncheck_generic
                    : R.string.widget_task_check_complete_generic);
        } else {
            text = c.getString(checked ? R.string.widget_task_check_uncheck
                    : R.string.widget_task_check_complete, taskTitle);
        }
        setContentDescription(text);
    }

    private void playPop() {
        cancelPop();
        Context ctx = getContext();
        int duration = Motion.duration(ctx, R.integer.bb_motion_icon_morph);
        if (duration <= 0) {
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(POP_FROM, 1f);
        animator.setDuration(duration);
        animator.setInterpolator(Motion.interpolator(ctx, R.interpolator.bb_overshoot));
        animator.addUpdateListener(a -> {
            scale = (float) a.getAnimatedValue();
            invalidate();
        });
        scale = POP_FROM;
        pop = animator;
        animator.start();
    }

    private void cancelPop() {
        ValueAnimator running = pop;
        pop = null;
        if (running != null) {
            running.cancel();
        }
        scale = 1f;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = Math.max(touch, getSuggestedMinimumWidth());
        int h = Math.max(touch, getSuggestedMinimumHeight());
        setMeasuredDimension(resolveSize(w + getPaddingLeft() + getPaddingRight(), widthMeasureSpec),
                resolveSize(h + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float cx = getPaddingLeft() + (getWidth() - getPaddingLeft() - getPaddingRight()) / 2f;
        float cy = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) / 2f;
        float half = boxSize / 2f * scale;
        boxRect.set(cx - half, cy - half, cx + half, cy + half);
        if (checked) {
            boxPaint.setColor(fill);
            canvas.drawRoundRect(boxRect, radius, radius, boxPaint);
            // El visto, en fracciones de la casilla de 22dp.
            float u = boxSize * scale / 22f;
            tick.rewind();
            tick.moveTo(cx - 4.5f * u, cy + 0.5f * u);
            tick.lineTo(cx - 1.2f * u, cy + 3.5f * u);
            tick.lineTo(cx + 4.5f * u, cy - 3f * u);
            canvas.drawPath(tick, tickPaint);
        } else if (showsStopwatch() && stopwatch != null) {
            int s = stopwatchSize / 2;
            stopwatch.setBounds(Math.round(cx) - s, Math.round(cy) - s, Math.round(cx) + s, Math.round(cy) + s);
            stopwatch.draw(canvas);
        } else {
            // Stroke inside the box, so the drawn size is the one of the box.
            float inset = borderPaint.getStrokeWidth() / 2f;
            boxRect.inset(inset, inset);
            borderPaint.setColor(borderColorFor(priority));
            canvas.drawRoundRect(boxRect, radius, radius, borderPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPop();
        super.onDetachedFromWindow();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return showsStopwatch() ? Button.class.getName() : CheckBox.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(@NonNull AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(!showsStopwatch());
        info.setChecked(checked);
    }
}
