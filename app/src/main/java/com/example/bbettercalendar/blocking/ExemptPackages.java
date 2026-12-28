package com.example.bbettercalendar.blocking;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Paquetes exentos, en un solo sitio: el modo enfoque (launcher + asistente + FocusAllowlist, como
 * siempre) y el movil entero de los limites por tramo (P-02: ademas BBetter, teclados, interfaz del
 * sistema, marcador por defecto y su pantalla de llamada). Aparte, lo que no se tapa nunca, ni con un
 * limite propio: Ajustes, la ventana de desinstalar y el dialogo de permisos. Las funciones de conjunto son puras; las
 * que reciben Context solo resuelven paquetes.
 */
public final class ExemptPackages {

    public static final String SYSTEM_UI = "com.android.systemui";
    private static final String AOSP_SETTINGS = "com.android.settings";

    private ExemptPackages() { }

    // ---------------------------------------------------------------- cálculo puro

    /** Conjunto exento del modo enfoque: base del sistema (launcher + asistente) U lista del usuario. */
    @NonNull
    public static Set<String> focusExempt(@Nullable Collection<String> homeAndAssist,
                                          @Nullable Collection<String> allowlist) {
        return FocusAllowlist.focusExemptPackages(homeAndAssist, allowlist);
    }

    /**
     * Lo mismo mas el marcador y las pantallas de llamada: una llamada entra siempre, tambien con el
     * modo bloqueo del pomodoro.
     */
    @NonNull
    public static Set<String> focusExempt(@Nullable Collection<String> homeAndAssist,
                                          @Nullable Collection<String> dialerAndCallScreens,
                                          @Nullable Collection<String> allowlist) {
        Set<String> out = new HashSet<>(focusExempt(homeAndAssist, allowlist));
        addClean(out, dialerAndCallScreens);
        return Collections.unmodifiableSet(out);
    }

    /**
     * Exentos del movil: BBetter, launcher + asistente, teclados, com.android.systemui, marcador por
     * defecto y pantalla(s) de llamada, lo que nunca se tapa y la lista FocusAllowlist. Nunca null;
     * ignora nulos y vacios.
     */
    @NonNull
    public static Set<String> phoneExempt(@Nullable String ownPackage,
                                          @Nullable Collection<String> homeAndAssist,
                                          @Nullable Collection<String> keyboards,
                                          @Nullable Collection<String> dialerAndCallScreens,
                                          @Nullable Collection<String> neverBlocked,
                                          @Nullable Collection<String> allowlist) {
        Set<String> out = new HashSet<>(focusExempt(homeAndAssist, allowlist));
        addClean(out, Collections.singleton(ownPackage));
        addClean(out, Collections.singleton(SYSTEM_UI));
        addClean(out, keyboards);
        addClean(out, dialerAndCallScreens);
        addClean(out, neverBlocked);
        return Collections.unmodifiableSet(out);
    }

    private static void addClean(Set<String> out, @Nullable Collection<String> packages) {
        if (packages == null) return;
        for (String pkg : packages) {
            if (pkg != null && !pkg.trim().isEmpty()) out.add(pkg.trim());
        }
    }

    // ---------------------------------------------------------------- resolución en el sistema

    /**
     * Launcher por defecto + asistente por defecto. OJO: resolveActivity(MATCH_DEFAULT_ONLY), NO
     * queryIntentActivities (esa devuelve toda app que maneje HOME, p. ej. FallbackHome de Ajustes).
     * El buscador de Google va incrustado en inicio con su propio evento de ventana: se exime igual.
     */
    @NonNull
    public static Set<String> resolveHomeAndAssist(@NonNull Context context) {
        PackageManager pm = context.getPackageManager();
        Set<String> out = new HashSet<>();
        addResolved(out, pm.resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY));
        addResolved(out, pm.resolveActivity(new Intent(Intent.ACTION_ASSIST),
                PackageManager.MATCH_DEFAULT_ONLY));
        return out;
    }

    /** Exentos del movil (P-02) resueltos ahora mismo en este telefono. Hilo de fondo. */
    @NonNull
    public static Set<String> resolvePhoneExempt(@NonNull Context context) {
        Set<String> keyboards = new HashSet<>();
        try {
            InputMethodManager imm = (InputMethodManager) context.getSystemService(
                    Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                for (InputMethodInfo info : imm.getInputMethodList()) keyboards.add(info.getPackageName());
            }
        } catch (RuntimeException ignored) {
            // Sin acceso a los teclados: solo se eximen los demas.
        }
        return phoneExempt(context.getPackageName(), resolveHomeAndAssist(context), keyboards,
                resolveDialerAndCallScreens(context), resolveNeverBlocked(context),
                FocusAllowlist.get(context));
    }

    /**
     * Ajustes, los ajustes de accesibilidad (en algunas marcas van en otro paquete) y la ventana que
     * desinstala: Google Play prohibe impedir que el usuario quite el permiso o desinstale una app.
     * Y el paquete del dialogo de permisos de Android: la portada de la sesion lo taparia.
     */
    @NonNull
    public static Set<String> resolveNeverBlocked(@NonNull Context context) {
        PackageManager pm = context.getPackageManager();
        Set<String> out = new HashSet<>();
        out.add(AOSP_SETTINGS);
        addResolved(out, pm.resolveActivity(new Intent(Settings.ACTION_SETTINGS),
                PackageManager.MATCH_DEFAULT_ONLY));
        addResolved(out, pm.resolveActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                PackageManager.MATCH_DEFAULT_ONLY));
        addResolved(out, pm.resolveActivity(new Intent(Intent.ACTION_DELETE,
                Uri.fromParts("package", context.getPackageName(), null)),
                PackageManager.MATCH_DEFAULT_ONLY));
        addResolved(out, pm.resolveActivity(
                new Intent("android.content.pm.action.REQUEST_PERMISSIONS"),
                PackageManager.MATCH_DEFAULT_ONLY));
        return out;
    }

    /** Marcador por defecto y los servicios de llamada en curso (BIND_INCALL_SERVICE). */
    @NonNull
    public static Set<String> resolveDialerAndCallScreens(@NonNull Context context) {
        Set<String> out = new HashSet<>();
        try {
            TelecomManager telecom = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
            if (telecom != null) {
                String dialer = telecom.getDefaultDialerPackage();
                if (dialer != null) out.add(dialer);
            }
            for (ResolveInfo info : context.getPackageManager().queryIntentServices(
                    new Intent("android.telecom.InCallService"), 0)) {
                ServiceInfo service = info.serviceInfo;
                if (service != null
                        && "android.permission.BIND_INCALL_SERVICE".equals(service.permission)) {
                    out.add(service.packageName);
                }
            }
        } catch (RuntimeException ignored) {
            // Sin visibilidad de paquetes o sin telecom: se queda lo resuelto hasta aqui.
        }
        return out;
    }

    private static void addResolved(Set<String> out, @Nullable ResolveInfo info) {
        if (info != null && info.activityInfo != null) out.add(info.activityInfo.packageName);
    }
}
