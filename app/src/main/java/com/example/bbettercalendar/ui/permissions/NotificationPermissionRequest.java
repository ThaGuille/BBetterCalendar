package com.example.bbettercalendar.ui.permissions;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.PermissionHelper;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.focus.FocusUiState;

/**
 * Pide el permiso de avisos desde una pantalla y dice si Android ha contestado sin preguntar (ya se negó dos
 * veces): entonces solo quedan los ajustes. Se crea como campo del fragment, porque registra el resultado.
 */
public final class NotificationPermissionRequest {

    public interface Listener {
        /** @param androidWontAsk Android no ha enseñado su diálogo; solo se puede dar en Ajustes */
        void onAnswer(boolean granted, boolean androidWontAsk);
    }

    private final Fragment host;
    private final Listener listener;
    private final ActivityResultLauncher<String> launcher;
    // Estado de la petición en curso, leído justo antes de lanzarla.
    private long launchedAt;
    private boolean rationaleBefore;
    private boolean pending;

    public NotificationPermissionRequest(@NonNull Fragment host, @NonNull Listener listener) {
        this.host = host;
        this.listener = listener;
        this.launcher = host.registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            pending = false;
            if (!host.isAdded()) return;
            listener.onAnswer(granted, launchedAt > 0L && PermissionHelper.refusedWithoutDialog(granted,
                    rationaleBefore, rationale(), SystemClock.elapsedRealtime() - launchedAt));
        });
    }

    /** Con la petición en vuelo no hace nada: Android contestaría a una segunda con un «no» al momento. */
    public void launch() {
        if (pending) return;
        if (PermissionHelper.notificationsGranted(host.requireContext())) {
            listener.onAnswer(true, false);
        } else if (PermissionHelper.requiresRuntimePostNotificationsPermission()) {
            rationaleBefore = rationale();
            launchedAt = SystemClock.elapsedRealtime();
            pending = true;
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            listener.onAnswer(false, true); // antes de Android 13 no hay permiso que pedir: están apagados
        }
    }

    private boolean rationale() {
        return host.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS);
    }

    /**
     * Android ya no pregunta: quedan los ajustes. En plena sesión no, porque salir de la app cuenta como fallo.
     *
     * @return si ha abierto los ajustes
     */
    public static boolean openSettingsUnlessFocusing(@NonNull Fragment host) {
        FocusUiState session = new ViewModelProvider(host.requireActivity())
                .get(FocusSessionViewModel.class).getUiState().getValue();
        if (session != null && session.isSessionActive()) {
            Toast.makeText(host.requireContext(), R.string.notif_ask_later_in_settings, Toast.LENGTH_LONG).show();
            return false;
        }
        openSettings(host);
        return true;
    }

    /** Los avisos de BBetter en los ajustes de Android; si el móvil no tiene esa pantalla, la ficha de la app. */
    public static void openSettings(@NonNull Fragment host) {
        String packageName = host.requireContext().getPackageName();
        try {
            host.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName));
        } catch (ActivityNotFoundException e) {
            openAppDetails(host);
        }
    }

    /** La ficha de la app en Ajustes: existe siempre. */
    public static void openAppDetails(@NonNull Fragment host) {
        host.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", host.requireContext().getPackageName(), null)));
    }
}
