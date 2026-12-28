package com.example.bbettercalendar.stats;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** A task that a pomodoro has just completed. The timer may already belong to another task when it is shown. */
public final class AutoCompletedTask {

    public final int entryId;
    @NonNull public final String title;

    public AutoCompletedTask(int entryId, @Nullable String title) {
        this.entryId = entryId;
        this.title = title == null ? "" : title;
    }
}
