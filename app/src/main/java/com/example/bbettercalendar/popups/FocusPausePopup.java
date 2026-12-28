package com.example.bbettercalendar.popups;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.feedback.SoundFeedback;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;

/**
 * Pausa del modo bloqueo, en grande: lo que queda, reanudar ya o cerrar y seguir en pausa (también
 * con atrás o tocando fuera). Se cierra solo en cuanto deja de haber pausa limitada, sea porque se
 * acabó, se reanudó o se terminó la sesión. Sólo mira la sesión de la Activity: no lleva cuenta propia.
 */
public class FocusPausePopup extends DialogFragment {

    private static final String POPUP_TAG = "focus_pause_popup";

    /** Lo enseña si no está ya puesto y el estado aún no se ha guardado. */
    public static void show(@NonNull FragmentManager manager) {
        if (!manager.isStateSaved() && manager.findFragmentByTag(POPUP_TAG) == null) {
            new FocusPausePopup().showNow(manager, POPUP_TAG);
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_TITLE, R.style.RewardDialog);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.popup_focus_pause, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FocusSessionViewModel session =
                new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        TextView time = view.findViewById(R.id.focusPausePopupTime);

        view.findViewById(R.id.focusPausePopupClose).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.focusPausePopupResume).setOnClickListener(v -> {
            HapticFeedback.lightTap(v);
            if (session.resume()) {
                SoundFeedback.get(requireContext()).playStart();
            }
        });
        session.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (state.isPauseLimited()) {
                time.setText(FormatHelper.formatTime((int) state.getLimitedPauseMillis(), "mm:ss"));
            } else {
                dismissAllowingStateLoss();
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        // Ventana transparente: sin esto se encogería al ancho del texto.
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
