package com.example.bbettercalendar.devicecalendar;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A que calendario del movil van los eventos que se crean en BBetter. Puro. */
public final class ExportTarget {

    private ExportTarget() {}

    /** Los calendarios en los que se puede escribir, en el orden del movil. */
    public static List<DeviceCalendar> writable(List<DeviceCalendar> calendars) {
        List<DeviceCalendar> out = new ArrayList<>();
        for (DeviceCalendar c : calendars) {
            if (c.canWrite) out.add(c);
        }
        return out;
    }

    /** El elegido, si sigue existiendo y se puede escribir en el; null si no. */
    @Nullable
    public static DeviceCalendar chosen(List<DeviceCalendar> calendars, long chosenId) {
        for (DeviceCalendar c : calendars) {
            if (c.id == chosenId && c.canWrite) return c;
        }
        return null;
    }

    /**
     * El que se propone al encender: el principal de una cuenta de Google (se llama como la cuenta) y,
     * si no hay, el primero en el que se pueda escribir. null si no hay ninguno.
     */
    @Nullable
    public static DeviceCalendar suggested(List<DeviceCalendar> calendars) {
        DeviceCalendar first = null;
        for (DeviceCalendar c : calendars) {
            if (!c.canWrite) continue;
            if (first == null) first = c;
            if ("com.google".equals(c.accountType) && c.accountName != null
                    && c.accountName.equals(c.displayName)) {
                return c;
            }
        }
        return first;
    }
}
