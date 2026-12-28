package com.example.bbettercalendar.ui.welcome;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.stats.FocusInsightsRepository;
import com.example.bbettercalendar.stats.StreakCalculator;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.welcome.SessionTimes;
import com.example.bbettercalendar.welcome.WelcomePrefs;
import com.example.bbettercalendar.welcome.WelcomeSetup;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.TimeZone;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * «¿Cuándo es la siguiente?»: sale una vez, tras completar la primera sesión, y siempre desde «Primeros
 * pasos». Deja la misma tarea puesta para mañana, con su aviso.
 */
@AndroidEntryPoint
public class PlanNextSheet extends BottomSheetDialogFragment {

    private static final String TAG = "plan_next";
    private static final String PICKER_TAG = "plan_next_time";

    @Inject WelcomePrefs prefs;
    @Inject WelcomeSetup setup;
    @Inject FocusInsightsRepository insights;
    @Inject PermissionGate permissionGate;

    public static void show(@NonNull FragmentManager fm) {
        if (!fm.isStateSaved() && fm.findFragmentByTag(TAG) == null) new PlanNextSheet().show(fm, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs.planOffered();
        prefs.setWantsNotice(false); // la hora se decide aquí
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_plan_next, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view, InsetsHelper.BOTTOM);
        String title = prefs.sessionTitle();
        ((TextView) view.findViewById(R.id.planNextBody)).setText(getString(R.string.plan_next_body,
                title == null ? getString(R.string.welcome_session_default) : title, prefs.sessionMinutes()));
        int minutes = prefs.hourMinutes();
        TextView tomorrow = view.findViewById(R.id.planNextTomorrow);
        tomorrow.setText(getString(R.string.plan_next_tomorrow, TimeText.of(requireContext(), minutes)));
        tomorrow.setOnClickListener(v -> plan(minutes));
        view.findViewById(R.id.planNextOther).setOnClickListener(v -> pickTime(minutes));
        view.findViewById(R.id.planNextNo).setOnClickListener(v -> dismiss());
        insights.observeStreak().observe(getViewLifecycleOwner(), streak -> renderDays(view, streak));
        // Tras girar con el reloj abierto, Android lo recrea sin quien lo escuche.
        Fragment picker = getChildFragmentManager().findFragmentByTag(PICKER_TAG);
        if (picker instanceof MaterialTimePicker) listen((MaterialTimePicker) picker);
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

    private void renderDays(View view, @Nullable StreakCalculator.Result streak) {
        if (streak == null || streak.goal <= 0) return;
        int day = Math.max(1, Math.min(streak.daysThisWeek, streak.goal));
        ((TextView) view.findViewById(R.id.planNextDay)).setText(
                getString(R.string.plan_next_day, day, streak.goal));
        LinearLayout days = view.findViewById(R.id.planNextDays);
        days.removeAllViews();
        int width = getResources().getDimensionPixelSize(R.dimen.plan_next_day_width);
        int height = getResources().getDimensionPixelSize(R.dimen.plan_next_day_height);
        int gap = getResources().getDimensionPixelSize(R.dimen.welcome_segment_gap);
        for (int i = 0; i < streak.goal; i++) {
            View segment = new View(requireContext());
            segment.setBackgroundResource(R.drawable.bg_welcome_segment);
            segment.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    i < day ? R.color.bb_accent_reward : R.color.bb_surface_highest)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
            if (i > 0) lp.setMarginStart(gap);
            days.addView(segment, lp);
        }
    }

    private void pickTime(int minutes) {
        if (getChildFragmentManager().findFragmentByTag(PICKER_TAG) != null) return;
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(requireContext())
                        ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(minutes / 60)
                .setMinute(minutes % 60)
                .setTitleText(R.string.plan_next_pick)
                .build();
        listen(picker);
        picker.show(getChildFragmentManager(), PICKER_TAG);
    }

    private void listen(MaterialTimePicker picker) {
        picker.addOnPositiveButtonClickListener(v -> plan(picker.getHour() * 60 + picker.getMinute()));
    }

    private void plan(int minutes) {
        setup.planNext(SessionTimes.tomorrowAt(minutes, System.currentTimeMillis(), TimeZone.getDefault()));
        // Si ahora sale la hoja de los avisos, el mensaje le taparía los botones; y ya habla de esa hora.
        if (!permissionGate.shouldOffer(requireContext(), AskReason.NEXT_SESSION)) {
            Toast.makeText(requireContext().getApplicationContext(), getString(R.string.plan_next_done,
                    TimeText.of(requireContext(), minutes)), Toast.LENGTH_LONG).show();
        }
        dismiss();
    }
}
