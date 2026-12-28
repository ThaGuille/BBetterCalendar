package com.example.bbettercalendar.blocking;

import android.content.Context;
import android.os.Build;
import android.security.advancedprotection.AdvancedProtectionManager;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

/**
 * Protección avanzada de Android. Desde Android 17 (API 37), con ella encendida el sistema no deja activar la
 * accesibilidad de las apps que no son herramientas de accesibilidad, como esta.
 */
public final class AdvancedProtection {

    private static final int BLOCKS_ACCESSIBILITY_SDK = 37;

    private AdvancedProtection() { }

    /** True si ahora mismo no se puede activar nuestro servicio. */
    public static boolean blocksAccessibility(@NonNull Context context) {
        return Build.VERSION.SDK_INT >= BLOCKS_ACCESSIBILITY_SDK && !AccessibilityAccess.isEnabled(context)
                && Api.isOn(context);
    }

    // Clase aparte: los Android que no tienen AdvancedProtectionManager no la cargan.
    @RequiresApi(BLOCKS_ACCESSIBILITY_SDK)
    private static final class Api {
        static boolean isOn(Context context) {
            try {
                AdvancedProtectionManager manager = context.getSystemService(AdvancedProtectionManager.class);
                return manager != null && manager.isAdvancedProtectionEnabled();
            } catch (RuntimeException e) {
                return false; // sin el permiso o sin el servicio: se sigue como siempre
            }
        }
    }
}
