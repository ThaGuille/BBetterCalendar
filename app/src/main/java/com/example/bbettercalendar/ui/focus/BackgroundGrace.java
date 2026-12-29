package com.example.bbettercalendar.ui.focus;

import androidx.annotation.NonNull;

/**
 * The background-fail grace period, as pure Java (u14; extracted from
 * {@link FocusSessionViewModel} so it can be unit-tested). When the APP goes to background with a
 * running, unarmed concentration, a {@code graceMillis} timeout is scheduled; coming back to the
 * foreground cancels it; if it fires, {@link Callback#onGraceExpired()} runs once.
 *
 * <p>Turning the screen off is never leaving: with the screen off or the lock screen up
 * ({@link DeviceState}) the timeout is held instead of running, and it only starts if the user
 * unlocks the phone and the app is still not the one in front.
 *
 * <p>A round of cycle mode that starts by itself while the user is away gets a longer timeout
 * ({@link #onRoundStartedAway}); once they are back, leaving again has the usual one.
 *
 * <p>Scheduling is injected ({@link Scheduler}): production posts on the main-looper Handler,
 * tests use a virtual clock. Main thread only, like the rest of the session.
 */
public final class BackgroundGrace {

    /** postDelayed / removeCallbacks on whatever executes the timeout. */
    public interface Scheduler {
        void postDelayed(@NonNull Runnable task, long delayMillis);

        void cancel(@NonNull Runnable task);
    }

    /** Whether the user can be in another app: screen on and past the lock screen. */
    public interface DeviceState {
        boolean isInUse();
    }

    public interface Callback {
        void onGraceExpired();
    }

    private final Scheduler scheduler;
    private final long graceMillis;
    private final DeviceState device;
    private final Callback callback;
    private final Runnable expire = this::expire;
    /** Timeout of the current absence: {@link #graceMillis} unless a round started during it. */
    private long currentMillis;
    // Old HomeFragment.isBackground: true between "app went to background with a running,
    // unarmed concentration" and either the return to foreground or the grace expiring.
    private boolean armed;
    // The app went to background but the screen is off or locked: no timeout until it is unlocked.
    private boolean held;

    public BackgroundGrace(@NonNull Scheduler scheduler, long graceMillis,
                           @NonNull DeviceState device, @NonNull Callback callback) {
        this.scheduler = scheduler;
        this.graceMillis = graceMillis;
        this.currentMillis = graceMillis;
        this.device = device;
        this.callback = callback;
    }

    /**
     * The app went to background. @param shouldArm the session decides (a running concentration
     * without block mode). Re-arming restarts the full grace period.
     * @return true if the grace period is now pending.
     */
    public boolean onBackgrounded(boolean shouldArm) {
        return start(shouldArm, graceMillis);
    }

    /**
     * A round started by itself with the app in background: the user has {@code millis} to come back.
     * Replaces any timeout left from the previous round, also when nothing is to be armed.
     * @return true if the grace period is now pending (false: held, or not wanted).
     */
    public boolean onRoundStartedAway(boolean shouldArm, long millis) {
        onForegrounded();
        return start(shouldArm, millis);
    }

    private boolean start(boolean shouldArm, long millis) {
        if (!shouldArm) {
            return false;
        }
        currentMillis = millis;
        scheduler.cancel(expire);
        if (!device.isInUse()) {
            hold();
            return false;
        }
        held = false;
        armed = true;
        scheduler.postDelayed(expire, currentMillis);
        return true;
    }

    /** The screen went off: a pending grace period is held (it restarts in full on unlock). */
    public void onScreenOff() {
        if (armed) {
            scheduler.cancel(expire);
            hold();
        }
    }

    /**
     * The phone is on and unlocked again. If the app was in front it comes back at once and cancels
     * this; if the user is somewhere else, the held grace period starts now.
     * @param shouldArm as in {@link #onBackgrounded}, for the session as it is now.
     */
    public void onUnlocked(boolean shouldArm) {
        if (!held) {
            return;
        }
        held = false;
        if (shouldArm) {
            armed = true;
            scheduler.postDelayed(expire, currentMillis);
        }
    }

    /** The app is visible again: a pending grace period is cancelled (no fail). */
    public void onForegrounded() {
        armed = false;
        held = false;
        currentMillis = graceMillis;
        scheduler.cancel(expire);
    }

    public boolean isArmed() {
        return armed;
    }

    /** This absence is the one of a round that started by itself (pending or held). */
    public boolean isRoundStartedAway() {
        return (armed || held) && currentMillis != graceMillis;
    }

    /** Stops a pending timeout without firing it (the session is going away for good). */
    public void cancel() {
        onForegrounded();
    }

    private void hold() {
        armed = false;
        held = true;
    }

    private void expire() {
        if (!armed) {
            return;
        }
        // The timeout can beat the screen-off broadcast.
        if (!device.isInUse()) {
            scheduler.cancel(expire);
            hold();
            return;
        }
        armed = false;
        callback.onGraceExpired();
    }
}
