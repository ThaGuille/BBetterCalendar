package com.example.bbettercalendar.ui.blocking.sheet;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.blocking.BlockingSettings;
import com.example.bbettercalendar.ui.blocking.BlockingFragment;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/** La frase propia que sale en la portada al bloquear una app. Vacía: vuelven las de BBetter. */
public class CoverPhraseSheet extends BottomSheetDialogFragment {

    public static final String TAG = "CoverPhraseSheet";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_cover_phrase, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view, InsetsHelper.BOTTOM);
        EditText input = view.findViewById(R.id.coverPhraseInput);
        if (savedInstanceState == null) {
            String current = BlockingSettings.getCoverPhrase(requireContext());
            input.setText(current);
            input.setSelection(input.length());
        }
        view.findViewById(R.id.coverPhraseSave).setOnClickListener(v -> save(input));
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) return false;
            save(input);
            return true;
        });
        // Sin esto el teclado tapa el botón (como LocalNameDialog).
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private void save(EditText input) {
        BlockingSettings.setCoverPhrase(requireContext(), input.getText().toString());
        if (getParentFragment() instanceof BlockingFragment) {
            ((BlockingFragment) getParentFragment()).renderPhrase();
        }
        dismiss();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof BottomSheetDialog) {
            BottomSheetBehavior<?> behavior = ((BottomSheetDialog) getDialog()).getBehavior();
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }
}
