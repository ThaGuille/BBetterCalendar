package com.example.bbettercalendar.ui.projects;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.example.bbettercalendar.projects.domain.TaskOrdering;

import java.util.HashSet;
import java.util.Set;

/**
 * What the Projects screen remembers between openings (rediseno-proyectos): selected project, sort,
 * area filter, the collapsed sections and the unfolded Done groups. Tiny values written with
 * {@code apply()} (background write), so the UI thread may call it.
 */
public final class ProjectsPrefs {

    private static final String FILE = "projects_screen";
    private static final String KEY_SELECTED = "selected_project";
    private static final String KEY_SORT = "sort_mode";
    private static final String KEY_AREA = "area_filter";
    private static final String KEY_COLLAPSED = "collapsed_sections";
    private static final String KEY_DONE_OPEN = "open_done_sections";

    private final SharedPreferences prefs;

    public ProjectsPrefs(@NonNull Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** 0 = nothing remembered. */
    public int getSelectedProject() {
        return prefs.getInt(KEY_SELECTED, 0);
    }

    public void setSelectedProject(int projectId) {
        prefs.edit().putInt(KEY_SELECTED, projectId).apply();
    }

    public TaskOrdering.Mode getSort() {
        int ordinal = prefs.getInt(KEY_SORT, 0);
        TaskOrdering.Mode[] modes = TaskOrdering.Mode.values();
        return ordinal >= 0 && ordinal < modes.length ? modes[ordinal] : TaskOrdering.Mode.UPCOMING;
    }

    public void setSort(TaskOrdering.Mode mode) {
        prefs.edit().putInt(KEY_SORT, mode.ordinal()).apply();
    }

    /** 0 = all areas. */
    public int getAreaFilter() {
        return prefs.getInt(KEY_AREA, 0);
    }

    public void setAreaFilter(int areaId) {
        prefs.edit().putInt(KEY_AREA, areaId).apply();
    }

    public Set<Long> getCollapsedSections() {
        return getLongs(KEY_COLLAPSED);
    }

    public void setCollapsed(long sectionId, boolean collapsed) {
        putLong(KEY_COLLAPSED, sectionId, collapsed);
    }

    /** Sections whose "Done" group is unfolded (folded by default). */
    public Set<Long> getOpenDoneSections() {
        return getLongs(KEY_DONE_OPEN);
    }

    public void setDoneOpen(long sectionId, boolean open) {
        putLong(KEY_DONE_OPEN, sectionId, open);
    }

    private Set<Long> getLongs(String key) {
        Set<Long> out = new HashSet<>();
        Set<String> raw = prefs.getStringSet(key, null);
        if (raw != null) {
            for (String s : raw) {
                try {
                    out.add(Long.parseLong(s));
                } catch (NumberFormatException ignored) {
                    // a corrupt entry is dropped
                }
            }
        }
        return out;
    }

    private void putLong(String key, long id, boolean present) {
        Set<Long> now = getLongs(key);
        if (present) now.add(id); else now.remove(id);
        Set<String> out = new HashSet<>();
        for (Long l : now) out.add(String.valueOf(l));
        prefs.edit().putStringSet(key, out).apply();
    }
}
