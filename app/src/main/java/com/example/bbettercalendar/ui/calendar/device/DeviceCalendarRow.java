package com.example.bbettercalendar.ui.calendar.device;

import com.example.bbettercalendar.devicecalendar.DeviceCalendar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fila de la hoja de calendarios del movil: la cabecera de una cuenta o un calendario con su
 * casilla. {@link #build} es puro (agrupa por cuenta, una cabecera por cuenta) para poder probarlo
 * en JVM.
 */
public final class DeviceCalendarRow {

    public static final int TYPE_HEADER = 0;
    public static final int TYPE_CALENDAR = 1;

    public final int type;
    /** Cabecera: nombre de la cuenta. Calendario: su nombre. */
    public final String title;
    public final long calendarId;
    public final int color;
    public final boolean checked;

    private DeviceCalendarRow(int type, String title, long calendarId, int color, boolean checked) {
        this.type = type;
        this.title = title;
        this.calendarId = calendarId;
        this.color = color;
        this.checked = checked;
    }

    public static DeviceCalendarRow header(String account) {
        return new DeviceCalendarRow(TYPE_HEADER, account, 0, 0, false);
    }

    public static DeviceCalendarRow calendar(DeviceCalendar c, boolean checked) {
        String name = c.displayName != null && !c.displayName.isEmpty() ? c.displayName : "?";
        return new DeviceCalendarRow(TYPE_CALENDAR, name, c.id, c.color, checked);
    }

    /** Una cabecera por cuenta (en orden de aparicion) y debajo sus calendarios. */
    public static List<DeviceCalendarRow> build(List<DeviceCalendar> calendars, Set<Long> visible) {
        Map<String, List<DeviceCalendar>> byAccount = new LinkedHashMap<>();
        for (DeviceCalendar c : calendars) {
            String key = c.accountName != null ? c.accountName : "";
            List<DeviceCalendar> list = byAccount.get(key);
            if (list == null) {
                list = new ArrayList<>();
                byAccount.put(key, list);
            }
            list.add(c);
        }
        List<DeviceCalendarRow> rows = new ArrayList<>();
        for (Map.Entry<String, List<DeviceCalendar>> e : byAccount.entrySet()) {
            rows.add(header(e.getKey()));
            for (DeviceCalendar c : e.getValue()) {
                rows.add(calendar(c, visible.contains(c.id)));
            }
        }
        return rows;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof DeviceCalendarRow)) return false;
        DeviceCalendarRow r = (DeviceCalendarRow) o;
        return type == r.type && calendarId == r.calendarId && color == r.color
                && checked == r.checked && title.equals(r.title);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * type + (int) calendarId) + title.hashCode();
    }
}
