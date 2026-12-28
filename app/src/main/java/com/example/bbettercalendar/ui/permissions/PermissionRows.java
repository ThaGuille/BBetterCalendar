package com.example.bbettercalendar.ui.permissions;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.blocking.AccessibilityAccess;
import com.example.bbettercalendar.blocking.AccessibilityDisclosureDialog;
import com.example.bbettercalendar.blocking.AdvancedProtection;
import com.example.bbettercalendar.notifications.PermissionHelper;
import com.example.bbettercalendar.ui.calendar.device.DeviceCalendarsSheet;
import com.example.bbettercalendar.ui.progress.UsageDisclosureDialog;
import com.example.bbettercalendar.usage.UsageAccess;

import java.util.EnumMap;
import java.util.Map;

/**
 * Los permisos de la app como filas con su botón (paso 4 de la bienvenida y «Avisos y permisos»). El estado se
 * lee de Android en cada {@link #refresh()}, nunca se guarda. Avisos los pide Android al momento; el uso y la
 * accesibilidad abren antes su explicación. Se crea como campo del fragment.
 */
public final class PermissionRows {

    public enum Kind {
        NOTIFICATIONS(R.drawable.ic_bell_24, R.string.perm_notifications, R.string.perm_notifications_desc),
        USAGE(R.drawable.ic_monitoring_24, R.string.perm_usage, R.string.perm_usage_desc),
        ACCESSIBILITY(R.drawable.ic_shield_24, R.string.perm_accessibility, R.string.perm_accessibility_desc),
        CALENDAR(R.drawable.ic_calendar_24, R.string.perm_calendar, R.string.perm_calendar_desc);

        @DrawableRes final int icon;
        @StringRes final int title;
        @StringRes final int description;

        Kind(@DrawableRes int icon, @StringRes int title, @StringRes int description) {
            this.icon = icon;
            this.title = title;
            this.description = description;
        }
    }

    private static final String DISCLOSURE_TAG = "permission_disclosure";

    private final Fragment host;
    private final NotificationPermissionRequest notifications;
    private final Map<Kind, View> rows = new EnumMap<>(Kind.class);

    public PermissionRows(@NonNull Fragment host) {
        this.host = host;
        this.notifications = new NotificationPermissionRequest(host, (granted, androidWontAsk) -> {
            if (androidWontAsk) NotificationPermissionRequest.openSettingsUnlessFocusing(host);
            refresh();
        });
    }

    /** Pone las filas en {@code parent}, en ese orden. */
    public void build(@NonNull ViewGroup parent, @NonNull Kind... kinds) {
        rows.clear();
        parent.removeAllViews();
        for (Kind kind : kinds) {
            View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.view_permission_row, parent, false);
            ((ImageView) row.findViewById(R.id.permIcon)).setImageResource(kind.icon);
            ((TextView) row.findViewById(R.id.permTitle)).setText(kind.title);
            View allow = row.findViewById(R.id.permAllow);
            allow.setContentDescription(parent.getContext().getString(R.string.perm_allow) + ": "
                    + parent.getContext().getString(kind.title));
            allow.setOnClickListener(v -> request(kind));
            row.setTag(kind.name());
            parent.addView(row);
            rows.put(kind, row);
        }
        refresh();
    }

    /** Desde onResume: a Ajustes se va y se vuelve sin respuesta. */
    public void refresh() {
        for (Map.Entry<Kind, View> e : rows.entrySet()) {
            Context context = e.getValue().getContext();
            boolean granted = isGranted(context, e.getKey());
            e.getValue().findViewById(R.id.permAllow).setVisibility(granted ? View.GONE : View.VISIBLE);
            e.getValue().findViewById(R.id.permOn).setVisibility(granted ? View.VISIBLE : View.GONE);
            boolean blocked = e.getKey() == Kind.ACCESSIBILITY && AdvancedProtection.blocksAccessibility(context);
            ((TextView) e.getValue().findViewById(R.id.permDescription))
                    .setText(blocked ? R.string.perm_accessibility_blocked : e.getKey().description);
        }
    }

    public void clear() {
        rows.clear();
    }

    public static boolean isGranted(@NonNull Context context, @NonNull Kind kind) {
        switch (kind) {
            case NOTIFICATIONS: return PermissionHelper.notificationsGranted(context);
            case USAGE: return UsageAccess.hasUsageAccess(context);
            case ACCESSIBILITY: return AccessibilityAccess.isEnabled(context);
            default: return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
                    == PackageManager.PERMISSION_GRANTED;
        }
    }

    private void request(Kind kind) {
        switch (kind) {
            case NOTIFICATIONS: notifications.launch(); break;
            case USAGE: show(new UsageDisclosureDialog()); break;
            case ACCESSIBILITY: show(AccessibilityDisclosureDialog.newInstance()); break;
            default: DeviceCalendarsSheet.show(host.requireActivity().getSupportFragmentManager());
        }
    }

    private void show(DialogFragment dialog) {
        FragmentManager fm = host.getChildFragmentManager();
        if (fm.isStateSaved() || fm.findFragmentByTag(DISCLOSURE_TAG) != null) return;
        dialog.show(fm, DISCLOSURE_TAG);
    }
}
