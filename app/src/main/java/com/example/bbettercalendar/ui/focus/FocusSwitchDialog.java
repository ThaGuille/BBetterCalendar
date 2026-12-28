package com.example.bbettercalendar.ui.focus;

import android.content.Context;
import android.content.res.Resources;

import androidx.annotation.NonNull;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.home.FocusTarget;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Asked when a task is started while the pomodoro of another one (or of none) is running. There is a single
 * timer, so without asking, Focus showed the old countdown under the new title and its minutes changed task.
 * Every start of a task goes through it: Home, Projects, the start notification and the Calendar sheet.
 */
public final class FocusSwitchDialog {

    private static final long MINUTE_MILLIS = 60_000L;

    private FocusSwitchDialog() { }

    /** True when starting {@code entryId} would replace a session that belongs to something else. */
    public static boolean isNeeded(FocusUiState ui, int entryId) {
        return ui != null && ui.isSessionActive() && FocusTarget.getEntryId() != entryId;
    }

    /** {@code onSwitch} runs with the timer already stopped; the minutes of the old task are kept. */
    public static void show(@NonNull Context context, @NonNull FocusSessionViewModel session,
                            @NonNull Runnable onSwitch) {
        FocusUiState ui = session.getUiState().getValue();
        if (ui == null) return;
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.focus_switch_title)
                .setMessage(message(context.getResources(), ui))
                .setPositiveButton(R.string.focus_switch_confirm, (dialog, which) -> {
                    session.cancelSession();
                    onSwitch.run();
                })
                .setNegativeButton(R.string.focus_switch_keep, null)
                .show();
    }

    private static String message(Resources res, FocusUiState ui) {
        if (ui.isRest()) return res.getString(R.string.focus_switch_message_rest);
        int left = (int) ((ui.getRemainingMillis() + MINUTE_MILLIS - 1) / MINUTE_MILLIS);
        return FocusTarget.isSet()
                ? res.getQuantityString(R.plurals.focus_switch_message_task, left, left, FocusTarget.getTitle())
                : res.getQuantityString(R.plurals.focus_switch_message_loose, left, left);
    }
}
