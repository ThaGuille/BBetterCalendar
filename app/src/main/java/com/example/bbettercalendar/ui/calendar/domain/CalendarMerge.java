package com.example.bbettercalendar.ui.calendar.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Mezcla de las tres fuentes del calendario, ordenada por inicio (estable: entradas, entregas, movil). */
public final class CalendarMerge {

    private CalendarMerge() {}

    public static List<CalendarItem> merge(List<CalendarItem> entries, List<CalendarItem> deadlines,
                                           List<CalendarItem> deviceItems) {
        List<CalendarItem> out = new ArrayList<>();
        if (entries != null) out.addAll(entries);
        if (deadlines != null) out.addAll(deadlines);
        if (deviceItems != null) out.addAll(deviceItems);
        Collections.sort(out, (a, b) -> Long.compare(a.getStartMillis(), b.getStartMillis()));
        return out;
    }
}
