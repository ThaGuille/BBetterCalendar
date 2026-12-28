package com.example.bbettercalendar.projects.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** Badge of a project in the selector (D-P05). Pure Java. */
public final class TodayBadge {
    /** Pending non-template tasks due today or earlier. */
    public final int count;
    /** Those due before today. */
    public final int lateCount;
    /** At least one of them is due before today. */
    public final boolean late;

    private TodayBadge(int count, int lateCount) {
        this.count = count;
        this.lateCount = lateCount;
        this.late = lateCount > 0;
    }

    /** Those due today. */
    public int todayCount() {
        return count - lateCount;
    }

    /**
     * The number on the badge: red and only the late tasks when there is any, else the ones for today. A red
     * number that also counted today's tasks did not match the red tasks of the list.
     */
    public static int shownCount(int dueTodayOrBefore, int late) {
        return late > 0 ? late : dueTodayOrBefore;
    }

    /** Count 0 means no badge. */
    public boolean isVisible() {
        return count > 0;
    }

    public static TodayBadge of(List<TaskSnapshot> tasks, long nowMillis, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        int count = 0;
        int late = 0;
        for (TaskSnapshot t : tasks) {
            if (t.done || t.isTemplate || !t.hasDate()) continue;
            LocalDate due = Instant.ofEpochMilli(t.dueMillis).atZone(zone).toLocalDate();
            if (due.isAfter(today)) continue;
            count++;
            if (due.isBefore(today)) late++;
        }
        return new TodayBadge(count, late);
    }
}
