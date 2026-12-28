package com.example.bbettercalendar.ui.focus;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * What happened to a session while the app was away, written outside the {@code SavedStateHandle}.
 *
 * <p>Android saves the handle when the app goes to background and not again, so a fail or a finished
 * phase that comes later is lost if the process then dies: the restored countdown had "already
 * expired" and a round the user had abandoned was counted as completed. This keeps two facts on disk:
 * the last phase that was closed, and the grace period that is running because the user left.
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

    private static final String FILE = "bb_focus_away";
    private static final String KEY_CLOSED_PHASE = "closed_phase_ends_at";
    private static final String KEY_CLOSED_FAILED = "closed_phase_failed";
    private static final String KEY_DEADLINE = "grace_deadline_wall";
    private static final String KEY_ENTRY = "grace_entry_id";
    private static final String KEY_ELAPSED = "grace_elapsed_min";
    private static final String KEY_PAUSES = "grace_pause_count";

    private final SharedPreferences prefs;

    public static FocusAwayLedger from(@NonNull Context context) {
        return new FocusAwayLedger(context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    FocusAwayLedger(@NonNull SharedPreferences prefs) {
        this.prefs = prefs;
    }

    /** The phase with this end instant (its identity) completed or failed. 0 = nothing was running. */
    public void onPhaseClosed(long phaseEndsAt, boolean failed) {
        if (phaseEndsAt == 0L) {
            return;
        }
        prefs.edit().putLong(KEY_CLOSED_PHASE, phaseEndsAt).putBoolean(KEY_CLOSED_FAILED, failed)
                .remove(KEY_DEADLINE).apply();
    }

    /** The user left a running round: unless they come back before the deadline, it is a fail. */
    public void onGraceStarted(long deadlineWallMillis, int entryId, int elapsedMinutes, int pauseCount) {
        prefs.edit().putLong(KEY_DEADLINE, deadlineWallMillis).putInt(KEY_ENTRY, entryId)
                .putInt(KEY_ELAPSED, elapsedMinutes).putInt(KEY_PAUSES, pauseCount).apply();
    }

    /** They came back in time, or the phone was locked: leaving no longer counts. */
    public void onGraceStopped() {
        prefs.edit().remove(KEY_DEADLINE).apply();
    }

    public boolean isPhaseClosed(long phaseEndsAt) {
        return phaseEndsAt != 0L && prefs.getLong(KEY_CLOSED_PHASE, 0L) == phaseEndsAt;
    }

    /** Whether that closed phase was a fail (already recorded). */
    public boolean wasClosedByFail() {
        return prefs.getBoolean(KEY_CLOSED_FAILED, false);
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
}
