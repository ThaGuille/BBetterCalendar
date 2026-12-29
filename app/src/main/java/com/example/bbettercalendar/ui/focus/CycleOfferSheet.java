package com.example.bbettercalendar.ui.focus;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.common.widget.StepperView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * «Llevas 2 pomodoros seguidos»: propone el modo ciclos durante el descanso ({@link CycleOffer} dice
 * cuándo). Se cierra sola si el descanso acaba o la sesión se para sin haber contestado.
 */
public class CycleOfferSheet extends BottomSheetDialogFragment {

    private static final String TAG = "cycle_offer";
    static final int MAX_ROUNDS = 15;
    private static final int DEFAULT_MORE = 2;

    private FocusSessionViewModel session;

    public static void show(@NonNull FragmentManager fm) {
        if (!fm.isStateSaved() && fm.findFragmentByTag(TAG) == null) {
            new CycleOfferSheet().show(fm, TAG);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_cycle_offer, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view, InsetsHelper.BOTTOM);
        session = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        StepperView more = view.findViewById(R.id.cycleOfferRounds);
        FocusUiState state = session.getUiState().getValue();
        // Los bloques de una tarea ya son sus rondas: no hay nada que elegir.
        boolean task = state != null && state.isTaskPlan();
        view.findViewById(R.id.cycleOfferRoundsRow).setVisibility(task ? View.GONE : View.VISIBLE);
        more.setButtonsDescription(getString(R.string.cycle_offer_more_rounds));
        session.getCycleOffer().observe(getViewLifecycleOwner(), inARow -> {
            if (inARow == null) {
                dismissAllowingStateLoss();
                return;
            }
            ((TextView) view.findViewById(R.id.cycleOfferTitle))
                    .setText(getString(R.string.cycle_offer_title, inARow));
            more.setRange(1, Math.max(1, MAX_ROUNDS - inARow), 1);
        });
        if (savedInstanceState == null) {
            more.setValue(DEFAULT_MORE);
        }
        view.findViewById(R.id.cycleOfferAccept).setOnClickListener(v -> {
            HapticFeedback.confirm(v);
            session.acceptCycleOffer(more.getValue()); // la propuesta pasa a null y esto se cierra
        });
        view.findViewById(R.id.cycleOfferRefuse).setOnClickListener(v -> session.declineCycleOffer(true));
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

    /** Atrás, tocar fuera o arrastrar hacia abajo: hoy no se repite, pero no cuenta como un «no». */
    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        session.declineCycleOffer(false);
    }
}
