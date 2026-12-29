package com.example.bbettercalendar.ui.focus;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.feedback.SoundFeedback;
import com.example.bbettercalendar.notifications.focus.FocusFailNotifier;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Modo ciclos: falló una ronda. Las anteriores cuentan, así que se puede repetir solo esta o terminar el
 * ciclo; cerrarlo sin elegir deja el ciclo esperando, con el play y el stop de Focus.
 */
public class RoundFailedDialog extends DialogFragment {

    private static final String TAG = "focus_round_failed";
    private static final String ARG_ROUND = "round";

    static void show(@NonNull FragmentManager fm, int round) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) {
            return;
        }
        RoundFailedDialog dialog = new RoundFailedDialog();
        Bundle args = new Bundle();
        args.putInt(ARG_ROUND, round);
        dialog.setArguments(args);
        dialog.show(fm, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        int round = requireArguments().getInt(ARG_ROUND, 1);
        return new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.focus_round_failed_title, round))
                .setMessage(FocusFailNotifier.roundFailedBody(requireContext(), round))
                .setPositiveButton(R.string.focus_round_failed_repeat, (d, which) -> repeat())
                .setNegativeButton(R.string.focus_round_failed_end, (d, which) -> session().endCycle())
                .create();
    }

    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        session().resetIdleDisplay();
    }

    private FocusSessionViewModel session() {
        return new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
    }

    private void repeat() {
        FocusSessionViewModel session = session();
        session.repeatRound();
        SoundFeedback.get(requireContext()).playStart();
        NavController nav = NavHostFragment.findNavController(this);
        NavDestination current = nav.getCurrentDestination();
        if (current != null && current.getId() != R.id.navigation_focus) {
            nav.navigate(R.id.navigation_focus);
        }
    }
}
