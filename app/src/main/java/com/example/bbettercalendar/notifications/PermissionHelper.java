package com.example.bbettercalendar.notifications;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

public final class PermissionHelper {

    /**
     * Sin diálogo, Android contesta solo: 0,3 a 1,2 s medidos en el emulador, según lo cargado que esté.
     * Mismo tope que DeviceCalendarsViewModel.IMMEDIATE_MS. Queda una ambigüedad aceptada: un primer
     * diálogo cerrado con atrás en menos de este tiempo cuenta como si no hubiera salido.
     */
    static final long NO_DIALOG_MILLIS = 1500L;

    public static boolean notificationsGranted(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return NotificationManagerCompat.from(context).areNotificationsEnabled();
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean requiresRuntimePostNotificationsPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    }

    /**
     * ¿Ha dicho que no Android por su cuenta, sin enseñar el diálogo? La explicación
     * (shouldShowRequestPermissionRationale) es true mientras queda otra pregunta, así que tiene que ser
     * false antes y después. Un primer diálogo cerrado con atrás también da false las dos veces: a ese lo
     * separa el tiempo.
     */
    public static boolean refusedWithoutDialog(boolean granted, boolean rationaleBefore,
                                               boolean rationaleAfter, long elapsedMillis) {
        return !granted && !rationaleBefore && !rationaleAfter && elapsedMillis < NO_DIALOG_MILLIS;
    }

    private PermissionHelper() {}
}
