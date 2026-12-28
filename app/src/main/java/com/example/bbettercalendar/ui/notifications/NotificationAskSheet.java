package com.example.bbettercalendar.ui.notifications;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionHelper;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.focus.FocusUiState;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * Explica para qué son los avisos justo antes del diálogo de Android, con el texto de lo que la persona
 * acaba de hacer ({@link AskReason}). La abre {@code MainActivity} cuando lo permite {@code PermissionGate}.
 */
public class NotificationAskSheet extends BottomSheetDialogFragment {

    public static final String TAG = "notification_ask";
    private static final String ARG_REASON = "reason";

    // Estado de la petición en curso, leído justo antes de lanzarla.
    private long launchedAt;
    private boolean rationaleBefore;

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!isAdded()) return;
                if (launchedAt > 0L && PermissionHelper.refusedWithoutDialog(granted, rationaleBefore,
                        shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS),
                        SystemClock.elapsedRealtime() - launchedAt)) {
                    onAndroidWontAsk();
                }
                dismissAllowingStateLoss();
            });

    public static NotificationAskSheet newInstance(@NonNull AskReason reason) {
        NotificationAskSheet sheet = new NotificationAskSheet();
        Bundle args = new Bundle();
        args.putString(ARG_REASON, reason.name());
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_notification_ask, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view, InsetsHelper.BOTTOM);
        AskReason reason = reason();
        ((TextView) view.findViewById(R.id.notifAskTitle)).setText(titleOf(reason));
        ((TextView) view.findViewById(R.id.notifAskBody)).setText(bodyOf(reason));
        view.findViewById(R.id.notifAskYes).setOnClickListener(v -> {
            // Una segunda pulsación con la petición en vuelo recibe un «no» inmediato. No hace falta
            // reactivarlo: la respuesta siempre cierra la hoja.
            v.setEnabled(false);
            rationaleBefore = shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS);
            launchedAt = SystemClock.elapsedRealtime();
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        });
        view.findViewById(R.id.notifAskNo).setOnClickListener(v -> dismiss());
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof BottomSheetDialog) {
            BottomSheetBehavior<FrameLayout> behavior = ((BottomSheetDialog) getDialog()).getBehavior();
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    private static int titleOf(AskReason reason) {
        switch (reason) {
            case FOCUS_END: return R.string.notif_ask_focus_title;
            case LIMIT: return R.string.notif_ask_limit_title;
            default: return R.string.notif_ask_reminder_title;
        }
    }

    private static int bodyOf(AskReason reason) {
        switch (reason) {
            case FOCUS_END: return R.string.notif_ask_focus_body;
            case LIMIT: return R.string.notif_ask_limit_body;
            default: return R.string.notif_ask_reminder_body;
        }
    }

    /** Android ya no pregunta: quedan los ajustes. En plena sesión no, porque salir de la app cuenta como fallo. */
    private void onAndroidWontAsk() {
        FocusUiState session = new ViewModelProvider(requireActivity())
                .get(FocusSessionViewModel.class).getUiState().getValue();
        if (session != null && session.isSessionActive()) {
            Toast.makeText(requireContext(), R.string.notif_ask_later_in_settings, Toast.LENGTH_LONG).show();
        } else {
            openAppNotificationSettings();
        }
    }

    private AskReason reason() {
        return AskReason.valueOf(requireArguments().getString(ARG_REASON));
    }

    private void openAppNotificationSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName()));
        } catch (ActivityNotFoundException e) {
            // Sin esa pantalla no hay más que hacer: la de Notificaciones sigue avisando.
        }
    }
}
