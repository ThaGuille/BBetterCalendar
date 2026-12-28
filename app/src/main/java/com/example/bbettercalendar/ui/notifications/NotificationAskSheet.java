package com.example.bbettercalendar.ui.notifications;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.focus.FocusUiState;
import com.example.bbettercalendar.ui.permissions.NotificationPermissionRequest;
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

    private final NotificationPermissionRequest request =
            new NotificationPermissionRequest(this, (granted, androidWontAsk) -> {
                if (androidWontAsk) onAndroidWontAsk();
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
            request.launch();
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
            case NEXT_SESSION: return R.string.notif_ask_next_title;
            default: return R.string.notif_ask_reminder_title;
        }
    }

    private static int bodyOf(AskReason reason) {
        switch (reason) {
            case FOCUS_END: return R.string.notif_ask_focus_body;
            case LIMIT: return R.string.notif_ask_limit_body;
            case NEXT_SESSION: return R.string.notif_ask_next_body;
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
            NotificationPermissionRequest.openSettings(this);
        }
    }

    private AskReason reason() {
        return AskReason.valueOf(requireArguments().getString(ARG_REASON));
    }
}
