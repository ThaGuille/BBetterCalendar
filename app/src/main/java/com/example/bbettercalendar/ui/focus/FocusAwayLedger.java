package com.example.bbettercalendar.ui.focus;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.Snapshot;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;

/**
 * What happened to a session while the app was away, written outside the {@code SavedStateHandle}.
 *
 * <p>Android saves the handle when the app goes to background and not again, so whatever came later (a
 * fail, a finished phase, the rest that followed) was lost if the process then died: the restored
 * countdown had "already expired" and a round the user had abandoned, or one already recorded, was
 * counted as completed. This keeps on disk the latest state of the timer, the grace period that is
 * running because the user left, and a fail the user has not seen yet.
 */
public final class FocusAwayLedger {

    /** A round that was left and not recorded: the process died before the grace period fired. */
    public static final class Abandoned {
        public final int entryId;
        public final int elapsedMinutes;
        public final int pauseCount;

        Abandoned(int entryId, int elapsedMinutes, int pauseCount) {
            this.entryId = entryId;
            this.elapsedMinutes = elapsedMinutes;
            this.pauseCount = pauseCount;
        }
    }

    /** The timer as it was after its last transition. */
    public static final class Latest {
        public final Snapshot timer;
        /** See {@link FocusedTotal#millis()}. */
        public final long focusedMillis;
        public final boolean blockArmed;
        /** See {@link TaskFocusStarter#getArmedBeforeTask()}: null when no task armed the block. */
        @Nullable
        public final Boolean armedBeforeTask;

        Latest(Snapshot timer, long focusedMillis, boolean blockArmed, @Nullable Boolean armedBeforeTask) {
            this.timer = timer;
            this.focusedMillis = focusedMillis;
            this.blockArmed = blockArmed;
            this.armedBeforeTask = armedBeforeTask;
        }
    }

    private static final String FILE = "bb_focus_away";
    private static final String KEY_FAIL_UNSEEN = "fail_unseen";
    private static final String KEY_DEADLINE = "grace_deadline_wall";
    private static final String KEY_ENTRY = "grace_entry_id";
    private static final String KEY_ELAPSED = "grace_elapsed_min";
    private static final String KEY_PAUSES = "grace_pause_count";
    private static final String KEY_OWNER = "timer_owner";
    private static final String KEY_STATE = "timer_state";
    private static final String KEY_REMAINING = "timer_remaining";
    private static final String KEY_ENDS_AT = "timer_ends_at";
    private static final String KEY_COUNTDOWN = "timer_countdown";
    private static final String KEY_SESSION = "timer_session";
    private static final String KEY_CYCLES = "timer_cycles";
    private static final String KEY_FOCUSED = "timer_focused";
    private static final String KEY_FOCUS_PAUSES = "timer_focus_pauses";
    private static final String KEY_PLAN_BLOCKS = "timer_plan_blocks";
    private static final String KEY_PLAN_INDEX = "timer_plan_index";
    private static final String KEY_LIMITED_PAUSE_END = "timer_limited_pause_end";
    private static final String KEY_LIMITED_PAUSE_ACTIVE = "timer_limited_pause_active";
    private static final String KEY_BLOCK_ARMED = "timer_block_armed";
    private static final String KEY_ARMED_BEFORE_TASK = "timer_armed_before_task";

    private final SharedPreferences prefs;

    public static FocusAwayLedger from(@NonNull Context context) {
        return new FocusAwayLedger(context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    FocusAwayLedger(@NonNull SharedPreferences prefs) {
        this.prefs = prefs;
    }

    // ------------------------------------------------------------------------- latest state

    /** @param owner identifies the session in its {@code SavedStateHandle}, so no other one restores it. */
    public void saveLatest(@NonNull String owner, @NonNull Snapshot s, long focusedMillis,
                           boolean blockArmed, @Nullable Boolean armedBeforeTask) {
        SharedPreferences.Editor e = prefs.edit()
                .putString(KEY_OWNER, owner)
                .putString(KEY_STATE, s.state.name())
                .putLong(KEY_REMAINING, s.remainingMillis)
                .putLong(KEY_ENDS_AT, s.endsAtMillis)
                .putLong(KEY_COUNTDOWN, s.countdownMillis)
                .putLong(KEY_SESSION, s.sessionMillis)
                .putInt(KEY_CYCLES, s.cyclesCompleted)
                .putLong(KEY_FOCUSED, focusedMillis)
                .putInt(KEY_FOCUS_PAUSES, s.focusPauseCount)
                .putString(KEY_PLAN_BLOCKS, join(s.planBlocksMillis))
                .putInt(KEY_PLAN_INDEX, s.planBlockIndex)
                .putLong(KEY_LIMITED_PAUSE_END, s.limitedPauseEndsAtMillis)
                .putBoolean(KEY_LIMITED_PAUSE_ACTIVE, s.limitedPauseActive)
                .putBoolean(KEY_BLOCK_ARMED, blockArmed);
        if (armedBeforeTask == null) {
            e.remove(KEY_ARMED_BEFORE_TASK);
        } else {
            e.putBoolean(KEY_ARMED_BEFORE_TASK, armedBeforeTask);
        }
        e.apply();
    }

    /** The latest state of that session; null if the last one written belongs to another. */
    @Nullable
    public Latest latest(@Nullable String owner) {
        if (owner == null || !owner.equals(prefs.getString(KEY_OWNER, null))) {
            return null;
        }
        State state;
        try {
            state = State.valueOf(prefs.getString(KEY_STATE, ""));
        } catch (IllegalArgumentException e) {
            return null; // written by another version of the app
        }
        Snapshot s = new Snapshot(state,
                prefs.getLong(KEY_REMAINING, 0L),
                prefs.getLong(KEY_ENDS_AT, 0L),
                prefs.getLong(KEY_COUNTDOWN, 0L),
                prefs.getLong(KEY_SESSION, 0L),
                prefs.getInt(KEY_CYCLES, 0),
                prefs.getInt(KEY_FOCUS_PAUSES, 0),
                split(prefs.getString(KEY_PLAN_BLOCKS, "")),
                prefs.getInt(KEY_PLAN_INDEX, 0),
                prefs.getLong(KEY_LIMITED_PAUSE_END, 0L),
                prefs.getBoolean(KEY_LIMITED_PAUSE_ACTIVE, false));
        return new Latest(s, prefs.getLong(KEY_FOCUSED, 0L), prefs.getBoolean(KEY_BLOCK_ARMED, false),
                prefs.contains(KEY_ARMED_BEFORE_TASK)
                        ? (Boolean) prefs.getBoolean(KEY_ARMED_BEFORE_TASK, false) : null);
    }

    private static String join(@Nullable long[] values) {
        StringBuilder out = new StringBuilder();
        if (values != null) {
            for (long v : values) {
                if (out.length() > 0) out.append(',');
                out.append(v);
            }
        }
        return out.toString();
    }

    @Nullable
    private static long[] split(String joined) {
        if (joined == null || joined.isEmpty()) {
            return null;
        }
        String[] parts = joined.split(",");
        long[] out = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Long.parseLong(parts[i]);
        }
        return out;
    }

    /** «Terminar el ciclo» with the process dead: the next open finds the timer idle, and no fail. */
    public void endCycle() {
        prefs.edit().putString(KEY_STATE, State.STOPPED.name())
                .putLong(KEY_REMAINING, prefs.getLong(KEY_COUNTDOWN, 0L))
                .putInt(KEY_CYCLES, 0)
                .putLong(KEY_FOCUSED, 0L)
                .remove(KEY_PLAN_BLOCKS)
                .remove(KEY_PLAN_INDEX)
                .remove(KEY_DEADLINE).apply();
    }

    // ------------------------------------------------------------------------- leaving the app

    /** The user left a running round: unless they come back before the deadline, it is a fail. */
    public void onGraceStarted(long deadlineWallMillis, int entryId, int elapsedMinutes, int pauseCount) {
        prefs.edit().putLong(KEY_DEADLINE, deadlineWallMillis).putInt(KEY_ENTRY, entryId)
                .putInt(KEY_ELAPSED, elapsedMinutes).putInt(KEY_PAUSES, pauseCount).apply();
    }

    /** They came back in time, the phone was locked, or the round ended: leaving no longer counts. */
    public void onGraceStopped() {
        prefs.edit().remove(KEY_DEADLINE).apply();
    }

    /** The deadline passed and nobody recorded the fail. */
    public boolean isAbandoned(long nowWallMillis) {
        long deadline = prefs.getLong(KEY_DEADLINE, 0L);
        return deadline != 0L && nowWallMillis >= deadline;
    }

    /** The abandoned round, once; null if there is none. */
    @Nullable
    public Abandoned takeAbandoned(long nowWallMillis) {
        if (!isAbandoned(nowWallMillis)) {
            return null;
        }
        Abandoned out = new Abandoned(prefs.getInt(KEY_ENTRY, 0), prefs.getInt(KEY_ELAPSED, 0),
                prefs.getInt(KEY_PAUSES, 0));
        onGraceStopped();
        return out;
    }

    // ------------------------------------------------------------------------- unseen fail

    /** The grace period fired: the fail is recorded, and the user is not looking. */
    public void onFailRecorded() {
        prefs.edit().putBoolean(KEY_FAIL_UNSEEN, true).remove(KEY_DEADLINE).apply();
    }

    /** The app is in front with its timer alive: the session itself shows the fail. */
    public void onFailSeen() {
        prefs.edit().remove(KEY_FAIL_UNSEEN).apply();
    }

    /** Whether a recorded fail is still to be shown; true only once. */
    public boolean takeUnseenFail() {
        boolean unseen = prefs.getBoolean(KEY_FAIL_UNSEEN, false);
        onFailSeen();
        return unseen;
    }
}
