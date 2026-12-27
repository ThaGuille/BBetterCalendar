package com.example.bbettercalendar.devicecalendar;

import android.content.Context;
import android.content.SharedPreferences;

import dagger.hilt.android.qualifiers.ApplicationContext;

import java.util.HashSet;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Preferencias del calendario del movil (SharedPreferences, no Room). Todo son ids que solo valen en este
 * telefono: el fichero queda fuera de las copias de seguridad (backup_rules, data_extraction_rules).
 */
@Singleton
public class DeviceCalendarPrefs {

    public static final String FILE = "bb_device_calendar_prefs";
    static final String KEY_VISIBLE = "visible_calendar_ids";
    static final String KEY_KNOWN = "known_calendar_ids";
    static final String KEY_INVITE_DISMISSED = "invite_dismissed";
    static final String KEY_EXPORT = "export_enabled";
    static final String KEY_EXPORT_CALENDAR = "export_calendar_id";
    static final String KEY_LINKS_LOCAL = "links_local";

    private final SharedPreferences prefs;

    @Inject
    public DeviceCalendarPrefs(@ApplicationContext Context context) {
        this(context.getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    public DeviceCalendarPrefs(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public Set<Long> getVisibleCalendarIds() {
        return readIds(KEY_VISIBLE);
    }

    public void setVisibleCalendarIds(Set<Long> ids) {
        prefs.edit().putStringSet(KEY_VISIBLE, toStrings(ids)).apply();
    }

    public Set<Long> getKnownCalendarIds() {
        return readIds(KEY_KNOWN);
    }

    public boolean isInviteDismissed() {
        return prefs.getBoolean(KEY_INVITE_DISMISSED, false);
    }

    public void setInviteDismissed(boolean dismissed) {
        prefs.edit().putBoolean(KEY_INVITE_DISMISSED, dismissed).apply();
    }

    /** «Guardar mis eventos tambien en el movil»: apagado hasta que el usuario lo enciende. */
    public boolean isExportEnabled() {
        return prefs.getBoolean(KEY_EXPORT, false);
    }

    public void setExportEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_EXPORT, enabled).apply();
    }

    /** Calendario del movil donde se guardan los eventos nuevos; 0 = sin elegir. */
    public long getExportCalendarId() {
        return prefs.getLong(KEY_EXPORT_CALENDAR, 0L);
    }

    public void setExportCalendarId(long calendarId) {
        prefs.edit().putLong(KEY_EXPORT_CALENDAR, calendarId).apply();
    }

    /** Los ids de evento guardados en Room son de este telefono (ver {@link PhoneLinks}). */
    boolean areLinksLocal() {
        return prefs.getBoolean(KEY_LINKS_LOCAL, false);
    }

    void markLinksLocal() {
        prefs.edit().putBoolean(KEY_LINKS_LOCAL, true).apply();
    }

    /**
     * Reconcilia con los calendarios que hay ahora en el telefono: todo id no conocido pasa a
     * visible y a conocido (primera conexion = todos visibles; un calendario nuevo, igual); uno
     * desmarcado sigue desmarcado (es conocido); los que ya no existen se quitan de ambos conjuntos.
     */
    public synchronized void syncCalendars(Set<Long> currentIds) {
        Set<Long> known = getKnownCalendarIds();
        Set<Long> visible = getVisibleCalendarIds();
        for (Long id : currentIds) {
            if (!known.contains(id)) visible.add(id);
        }
        known.addAll(currentIds);
        known.retainAll(currentIds);
        visible.retainAll(currentIds);
        prefs.edit()
                .putStringSet(KEY_KNOWN, toStrings(known))
                .putStringSet(KEY_VISIBLE, toStrings(visible))
                .apply();
    }

    private Set<Long> readIds(String key) {
        Set<Long> out = new HashSet<>();
        Set<String> raw = prefs.getStringSet(key, null);
        if (raw == null) return out;
        for (String s : raw) {
            try {
                out.add(Long.parseLong(s));
            } catch (NumberFormatException ignored) {
                // valor corrupto: se descarta
            }
        }
        return out;
    }

    private static Set<String> toStrings(Set<Long> ids) {
        Set<String> out = new HashSet<>();
        for (Long id : ids) out.add(String.valueOf(id));
        return out;
    }
}
