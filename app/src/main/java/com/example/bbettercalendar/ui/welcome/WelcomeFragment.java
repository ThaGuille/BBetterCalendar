package com.example.bbettercalendar.ui.welcome;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.PermissionHelper;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.stats.StreakCalculator;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.focus.FocusSwitchDialog;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;
import com.example.bbettercalendar.ui.permissions.NotificationPermissionRequest;
import com.example.bbettercalendar.ui.permissions.PermissionRows;
import com.example.bbettercalendar.ui.progress.apppicker.AppPickerActivity;
import com.example.bbettercalendar.ui.social.EntryTarget;
import com.example.bbettercalendar.ui.social.PendingInviteViewModel;
import com.example.bbettercalendar.ui.social.SocialEntryNavigator;
import com.example.bbettercalendar.ui.social.SocialEntryViewModel;
import com.example.bbettercalendar.welcome.DistractingApps;
import com.example.bbettercalendar.welcome.SessionTimes;
import com.example.bbettercalendar.welcome.WelcomeGoal;
import com.example.bbettercalendar.welcome.WelcomeSetup;
import com.example.bbettercalendar.welcome.WelcomeSteps;
import com.example.bbettercalendar.welcome.WelcomeSteps.Step;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Bienvenida: portada, objetivo, días, hora, permisos y empezar. Termina haciendo algo de verdad: arranca la
 * primera sesión en la pantalla Focus de siempre, o pone el primer límite y abre Bloqueo. La abre
 * {@code MainActivity} en una instalación nueva; «Avisos y permisos» la repite y Inicio usa su último paso.
 */
@AndroidEntryPoint
public class WelcomeFragment extends Fragment implements InsetsHelper.LiftsWithIme {

    private static final long BAR_GUARD_MILLIS = 400L;

    private WelcomeViewModel viewModel;
    private FocusSessionViewModel session;
    /** Solo con las cuentas encendidas. */
    @Nullable private SocialEntryViewModel account;
    private boolean invited;
    private boolean waitingSettings;
    /** Hasta cuándo se ignoran los botones de abajo: cambian de función en el sitio donde acaba de tocar. */
    private long barReadyAt;

    private final PermissionRows permissions = new PermissionRows(this);
    private final NotificationPermissionRequest notices = new NotificationPermissionRequest(this,
            (granted, androidWontAsk) -> {
                if (!granted && androidWontAsk) {
                    // Aceptó, pero los avisos están apagados en Android: al volver con ellos encendidos, sigue.
                    waitingSettings = NotificationPermissionRequest.openSettingsUnlessFocusing(this);
                    return;
                }
                viewModel.answerNotice(granted);
                viewModel.next();
            });
    private final ActivityResultLauncher<android.content.Intent> pickApp = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
                ArrayList<String> picked = result.getData().getStringArrayListExtra(AppPickerActivity.EXTRA_PACKAGES);
                if (picked != null && !picked.isEmpty()) viewModel.selectPicked(picked);
            });

    private ViewGroup stepHost;
    private View stepView;
    private MaterialButton primary;
    private MaterialButton secondary;
    @Nullable private Step shown;

    public WelcomeFragment() {
        super(R.layout.fragment_welcome);
    }

    @NonNull
    public static Bundle args(@NonNull WelcomeViewModel.Mode mode) {
        Bundle args = new Bundle();
        args.putString(WelcomeViewModel.ARG_MODE, mode.name());
        return args;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(WelcomeViewModel.class);
        session = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        stepHost = view.findViewById(R.id.welcomeStep);
        primary = view.findViewById(R.id.welcomePrimary);
        secondary = view.findViewById(R.id.welcomeSecondary);
        shown = null;
        buildSegments(view.findViewById(R.id.welcomeSegments));
        view.findViewById(R.id.welcomeBack).setOnClickListener(v -> goBack());
        view.findViewById(R.id.welcomeSkip).setOnClickListener(v -> leaveForLater());
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        goBack();
                    }
                });

        setUpAccount();
        viewModel.getStep().observe(getViewLifecycleOwner(), this::show);
        viewModel.getSessionReady().observe(getViewLifecycleOwner(), event -> {
            if (event != null && !event.isHandled()) startFocus(event.consume());
        });
        viewModel.getLimitReady().observe(getViewLifecycleOwner(), event -> {
            if (event == null || event.isHandled()) return;
            event.consume();
            leave(R.id.navigation_blocking);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        permissions.refresh();
        if (waitingSettings && shown == Step.HOUR && PermissionHelper.notificationsGranted(requireContext())) {
            waitingSettings = false;
            viewModel.answerNotice(true);
            viewModel.next();
        }
        if (shown == Step.START && viewModel.limitsAnApp()) {
            renderMissingPermissions();
            viewModel.loadApps(); // con el acceso al uso recién dado, primero las que más usa
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        permissions.clear();
        stepHost = null;
        stepView = null;
        primary = null;
        secondary = null;
    }

    // ---------------------------------------------------------------- pasos

    private void show(Step step) {
        boolean animate = shown != null && shown != step && Motion.enabled(requireContext());
        boolean forward = shown == null || step.ordinal() > shown.ordinal();
        if (shown != null) barReadyAt = SystemClock.elapsedRealtime() + BAR_GUARD_MILLIS;
        shown = step;
        View root = requireView();
        boolean numbered = step != Step.COVER;
        root.findViewById(R.id.welcomeHeader).setVisibility(numbered ? View.VISIBLE : View.INVISIBLE);
        boolean alone = viewModel.mode() == WelcomeViewModel.Mode.SESSION;
        root.findViewById(R.id.welcomeSegments).setVisibility(alone ? View.INVISIBLE : View.VISIBLE);
        root.findViewById(R.id.welcomeSkip).setVisibility(alone ? View.INVISIBLE : View.VISIBLE);
        renderSegments(root.findViewById(R.id.welcomeSegments), WelcomeSteps.number(step));

        waitingSettings = false;
        permissions.clear();
        stepHost.removeAllViews();
        stepView = LayoutInflater.from(requireContext()).inflate(layoutOf(step), stepHost, false);
        stepHost.addView(stepView);
        primaryIsReward(false);
        primary.setEnabled(true);
        secondary.setVisibility(View.GONE);
        switch (step) {
            case COVER: bindCover(); break;
            case GOAL: bindGoal(); break;
            case DAYS: bindDays(); break;
            case HOUR: bindHour(); break;
            case PERMISSIONS: bindPermissions(); break;
            default:
                if (viewModel.limitsAnApp()) bindLimit();
                else bindStart();
        }
        ((ScrollView) root.findViewById(R.id.welcomeScroll)).scrollTo(0, 0);
        TextView title = stepView.findViewById(R.id.welcomeTitle);
        ViewCompat.setAccessibilityPaneTitle(stepHost, title.getText());
        if (animate) slideIn(stepView, forward);
    }

    private int layoutOf(Step step) {
        switch (step) {
            case COVER: return R.layout.view_welcome_cover;
            case GOAL: return R.layout.view_welcome_goal;
            case DAYS: return R.layout.view_welcome_days;
            case HOUR: return R.layout.view_welcome_hour;
            case PERMISSIONS: return R.layout.view_welcome_permissions;
            default: return viewModel.limitsAnApp() ? R.layout.view_welcome_limit : R.layout.view_welcome_start;
        }
    }

    private void slideIn(View view, boolean forward) {
        float offset = getResources().getDimension(R.dimen.spacing_lg);
        view.setAlpha(0f);
        view.setTranslationX(forward ? offset : -offset);
        view.animate().alpha(1f).translationX(0f)
                .setDuration(Motion.duration(requireContext(), R.integer.bb_motion_slide))
                .setInterpolator(Motion.interpolator(requireContext(), R.interpolator.bb_decelerate))
                .start();
    }

    private void primary(@StringRes int text, View.OnClickListener action) {
        primary(getString(text), action);
    }

    private void primary(CharSequence text, View.OnClickListener action) {
        primary.setText(text);
        primary.setOnClickListener(guarded(action));
    }

    private void secondary(@StringRes int text, View.OnClickListener action) {
        secondary.setVisibility(View.VISIBLE);
        secondary.setText(text);
        secondary.setOnClickListener(guarded(action));
    }

    /** El segundo toque de un doble toque no puede contestar al paso siguiente. */
    private View.OnClickListener guarded(View.OnClickListener action) {
        return v -> {
            if (SystemClock.elapsedRealtime() >= barReadyAt) action.onClick(v);
        };
    }

    /** «Empezar ahora» va en ámbar, el color de Focus. */
    private void primaryIsReward(boolean reward) {
        primary.setBackgroundTintList(colors(reward ? R.color.bb_button_reward_bg : R.color.bb_button_primary_bg));
        primary.setTextColor(colors(reward ? R.color.bb_button_reward_text : R.color.bb_button_primary_text));
    }

    private ColorStateList colors(@ColorRes int color) {
        return ContextCompat.getColorStateList(requireContext(), color);
    }

    private void buildSegments(ViewGroup parent) {
        int height = getResources().getDimensionPixelSize(R.dimen.welcome_segment_height);
        int gap = getResources().getDimensionPixelSize(R.dimen.welcome_segment_gap);
        for (int i = 0; i < WelcomeSteps.COUNT; i++) {
            View segment = new View(parent.getContext());
            segment.setBackgroundResource(R.drawable.bg_welcome_segment);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, height, 1f);
            if (i > 0) lp.setMarginStart(gap);
            parent.addView(segment, lp);
        }
    }

    private void renderSegments(ViewGroup parent, int number) {
        for (int i = 0; i < parent.getChildCount(); i++) parent.getChildAt(i).setSelected(i < number);
        parent.setContentDescription(getString(R.string.welcome_step_desc, number, WelcomeSteps.COUNT));
    }

    // ---------------------------------------------------------------- portada

    private void setUpAccount() {
        if (!SocialFeature.isAccountEnabled()) return;
        account = new ViewModelProvider(this).get(SocialEntryViewModel.class);
        SocialEntryNavigator.toastFailures(this, account);
        account.getEntryStep().observe(getViewLifecycleOwner(), step -> {
            if (step == null) return;
            account.consumeEntryStep();
            SocialEntryNavigator.go(this, step, account.getEntryTarget());
        });
        // Al volver con la sesión iniciada, la portada ya ha hecho su trabajo.
        account.getAccountState().observe(getViewLifecycleOwner(), state -> {
            if (state == com.example.bbettercalendar.social.account.AccountState.SIGNED_IN
                    && viewModel.mode() == WelcomeViewModel.Mode.SETUP && viewModel.current() == Step.COVER) {
                viewModel.next();
            }
        });
        new ViewModelProvider(requireActivity()).get(PendingInviteViewModel.class).getInviteWaiting()
                .observe(getViewLifecycleOwner(), waiting -> {
                    invited = Boolean.TRUE.equals(waiting);
                    if (shown == Step.COVER) bindCover();
                });
    }

    private void bindCover() {
        ((TextView) stepView.findViewById(R.id.welcomeTitle)).setText(
                invited ? R.string.welcome_invite_title : R.string.welcome_cover_title);
        ((TextView) stepView.findViewById(R.id.welcomeCoverBody)).setText(
                invited ? R.string.welcome_invite_body : R.string.welcome_cover_body);
        if (invited) {
            primary(R.string.welcome_invite_accept, v -> account.requestEntry(EntryTarget.FRIENDS));
            secondary(R.string.welcome_invite_first_app, v -> viewModel.next());
        } else {
            primary(R.string.welcome_cover_start, v -> viewModel.next());
            if (account != null) secondary(R.string.welcome_cover_have_account, v -> account.requestEntry());
        }
    }

    // ---------------------------------------------------------------- objetivo

    private void bindGoal() {
        ViewGroup options = stepView.findViewById(R.id.welcomeGoals);
        addGoal(options, WelcomeGoal.STUDY, R.drawable.ic_project_book,
                R.string.welcome_goal_study, R.string.welcome_goal_study_desc);
        addGoal(options, WelcomeGoal.PHONE, R.drawable.ic_smartphone_24,
                R.string.welcome_goal_phone, R.string.welcome_goal_phone_desc);
        addGoal(options, WelcomeGoal.TASKS, R.drawable.ic_subtasks_24,
                R.string.welcome_goal_tasks, R.string.welcome_goal_tasks_desc);
        addGoal(options, WelcomeGoal.PROJECT, R.drawable.ic_flag_24,
                R.string.welcome_goal_project, R.string.welcome_goal_project_desc);
        renderGoal(options);
        primary(R.string.welcome_continue, v -> viewModel.next());
    }

    private void addGoal(ViewGroup parent, WelcomeGoal goal, int icon, @StringRes int title, @StringRes int desc) {
        View option = getLayoutInflater().inflate(R.layout.view_welcome_option, parent, false);
        ((ImageView) option.findViewById(R.id.optionIcon)).setImageResource(icon);
        ((TextView) option.findViewById(R.id.optionTitle)).setText(title);
        ((TextView) option.findViewById(R.id.optionDescription)).setText(desc);
        option.setTag(goal);
        option.setOnClickListener(v -> {
            HapticFeedback.lightTap(v);
            viewModel.setGoal(goal);
            renderGoal(parent);
        });
        parent.addView(option);
    }

    private void renderGoal(ViewGroup options) {
        WelcomeGoal goal = viewModel.goal();
        for (int i = 0; i < options.getChildCount(); i++) {
            options.getChildAt(i).setSelected(options.getChildAt(i).getTag() == goal);
        }
        primary.setEnabled(goal != null);
    }

    // ---------------------------------------------------------------- días

    private void bindDays() {
        ViewGroup days = stepView.findViewById(R.id.welcomeDays);
        for (int i = 1; i <= 7; i++) {
            int day = i;
            View cell = getLayoutInflater().inflate(R.layout.view_welcome_day, days, false);
            ((TextView) cell.findViewById(R.id.dayNumber)).setText(String.valueOf(day));
            cell.setContentDescription(getResources().getQuantityString(R.plurals.welcome_days_desc, day, day));
            cell.setOnClickListener(v -> {
                HapticFeedback.lightTap(v);
                viewModel.setWeeklyGoal(day);
            });
            days.addView(cell);
        }
        primary(null, v -> viewModel.next());
        Integer goal = viewModel.getWeeklyGoal().getValue();
        renderDays(goal == null ? StreakCalculator.clampGoal(3) : goal);
        viewModel.getWeeklyGoal().removeObservers(getViewLifecycleOwner());
        viewModel.getWeeklyGoal().observe(getViewLifecycleOwner(), value -> {
            if (value != null && shown == Step.DAYS) renderDays(value);
        });
    }

    private void renderDays(int goal) {
        ((TextView) stepView.findViewById(R.id.welcomeDaysValue)).setText(String.valueOf(goal));
        ((TextView) stepView.findViewById(R.id.welcomeDaysUnit)).setText(
                getResources().getQuantityString(R.plurals.welcome_days_unit, goal));
        TextView hint = stepView.findViewById(R.id.welcomeDaysHint);
        hint.setText(getResources().getStringArray(R.array.welcome_days_hints)[goal - 1]);
        hint.setTextColor(ContextCompat.getColor(requireContext(),
                goal == 3 ? R.color.bb_primary_bright : R.color.bb_on_surface_muted));
        ViewGroup days = stepView.findViewById(R.id.welcomeDays);
        for (int i = 0; i < days.getChildCount(); i++) {
            boolean inside = i < goal;
            ImageView dot = days.getChildAt(i).findViewById(R.id.dayDot);
            dot.setSelected(inside);
            dot.setImageResource(inside ? R.drawable.ic_sprout_48 : 0);
            ((TextView) days.getChildAt(i).findViewById(R.id.dayNumber)).setTextColor(ContextCompat.getColor(
                    requireContext(), inside ? R.color.bb_on_surface : R.color.bb_on_surface_muted));
            ViewCompat.setStateDescription(days.getChildAt(i), i == goal - 1 ? getString(R.string.perm_on) : null);
        }
        primary.setText(getResources().getQuantityString(R.plurals.welcome_days_commit, goal, goal));
    }

    // ---------------------------------------------------------------- hora

    private void bindHour() {
        stepView.findViewById(R.id.welcomeHourEarlier).setOnClickListener(v -> stepHour(-SessionTimes.STEP));
        stepView.findViewById(R.id.welcomeHourLater).setOnClickListener(v -> stepHour(SessionTimes.STEP));
        hourChip(R.id.welcomeHourMorning, SessionTimes.MORNING);
        hourChip(R.id.welcomeHourAfternoon, SessionTimes.AFTERNOON);
        hourChip(R.id.welcomeHourNight, SessionTimes.NIGHT);
        TextView preview = stepView.findViewById(R.id.welcomeHourPreview);
        Drawable sprout = ContextCompat.getDrawable(requireContext(), R.drawable.ic_sprout_48);
        int size = getResources().getDimensionPixelSize(R.dimen.welcome_notification_icon);
        if (sprout != null) sprout.setBounds(0, 0, size, size);
        preview.setCompoundDrawablesRelative(sprout, null, null, null);
        ((TextView) stepView.findViewById(R.id.welcomeHourPreviewTitle)).setText(getString(
                R.string.notif_task_start_title, getString(R.string.welcome_session_default)));
        ((TextView) stepView.findViewById(R.id.welcomeHourPreviewBody)).setText(
                getString(R.string.notif_task_start_duration, viewModel.minutes()));
        primary(null, v -> notices.launch());
        renderHour(); // pone la hora en el botón
        secondary(R.string.welcome_hour_no, v -> {
            viewModel.answerNotice(false);
            viewModel.next();
        });
    }

    private void hourChip(int id, int minutes) {
        stepView.findViewById(id).setOnClickListener(v -> setHour(minutes));
    }

    private void stepHour(int minutes) {
        setHour(viewModel.hourMinutes() + minutes);
    }

    private void setHour(int minutes) {
        HapticFeedback.lightTap(stepView);
        viewModel.setHourMinutes(minutes);
        renderHour();
    }

    private void renderHour() {
        int minutes = viewModel.hourMinutes();
        String time = TimeText.of(requireContext(), minutes);
        ((TextView) stepView.findViewById(R.id.welcomeHourValue)).setText(time);
        ((TextView) stepView.findViewById(R.id.welcomeHourPreview)).setText(
                getString(R.string.welcome_hour_preview_app, time));
        int[] chips = {R.id.welcomeHourMorning, R.id.welcomeHourAfternoon, R.id.welcomeHourNight};
        for (int i = 0; i < chips.length; i++) {
            ((Chip) stepView.findViewById(chips[i])).setChecked(i == WelcomeViewModel.hourChip(minutes));
        }
        primary.setText(getString(R.string.welcome_hour_yes, time));
    }

    // ---------------------------------------------------------------- permisos

    private void bindPermissions() {
        PermissionRows.Kind[] kinds = viewModel.goal() == WelcomeGoal.PHONE
                ? new PermissionRows.Kind[] {PermissionRows.Kind.USAGE, PermissionRows.Kind.ACCESSIBILITY,
                        PermissionRows.Kind.NOTIFICATIONS}
                : new PermissionRows.Kind[] {PermissionRows.Kind.NOTIFICATIONS, PermissionRows.Kind.USAGE,
                        PermissionRows.Kind.ACCESSIBILITY};
        permissions.build(stepView.findViewById(R.id.welcomePermissions), kinds);
        primary(R.string.welcome_continue, v -> viewModel.next());
    }

    // ---------------------------------------------------------------- primera sesión

    private void bindStart() {
        WelcomeGoal goal = viewModel.goal();
        TextView title = stepView.findViewById(R.id.welcomeTitle);
        TextView body = stepView.findViewById(R.id.welcomeStartBody);
        EditText input = stepView.findViewById(R.id.welcomeInput);
        View what = stepView.findViewById(R.id.welcomeWhat);
        if (goal == WelcomeGoal.TASKS) {
            title.setText(R.string.welcome_start_tasks_title);
            body.setText(R.string.welcome_start_tasks_body);
            input.setHint(R.string.welcome_start_tasks_hint);
        } else if (goal == WelcomeGoal.PROJECT) {
            title.setText(R.string.welcome_start_project_title);
            body.setText(R.string.welcome_start_project_body);
            input.setHint(R.string.welcome_start_project_hint);
        } else {
            title.setText(R.string.welcome_start_study_title);
            body.setText(R.string.welcome_start_study_body);
            input.setHint(R.string.welcome_start_other_hint);
        }
        what.setVisibility(viewModel.typesTitle() ? View.GONE : View.VISIBLE);
        int[] whats = {R.id.welcomeWhatNotes, R.id.welcomeWhatHomework, R.id.welcomeWhatRead, R.id.welcomeWhatOther};
        for (int i = 0; i < whats.length; i++) {
            int index = i;
            Chip chip = stepView.findViewById(whats[i]);
            chip.setChecked(i == viewModel.what());
            chip.setOnClickListener(v -> {
                viewModel.setWhat(index);
                renderInput(true);
            });
        }
        int[] minutes = {R.id.welcomeMinutes10, R.id.welcomeMinutes15, R.id.welcomeMinutes20};
        for (int i = 0; i < minutes.length; i++) {
            int value = WelcomeViewModel.MINUTES[i];
            Chip chip = stepView.findViewById(minutes[i]);
            chip.setText(getString(R.string.welcome_start_minutes, value));
            chip.setChecked(i == WelcomeViewModel.minutesIndex(viewModel.minutes()));
            chip.setOnClickListener(v -> viewModel.setMinutes(value));
        }
        input.setText(viewModel.input());
        input.setSaveEnabled(false); // el texto vive en el ViewModel
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable s) {
                viewModel.setInput(s.toString());
                primary.setEnabled(viewModel.canStart());
            }
        });
        primary(R.string.welcome_start_now, v -> viewModel.startSession());
        primaryIsReward(true);
        if (viewModel.mode() != WelcomeViewModel.Mode.SESSION) {
            secondary(R.string.welcome_later, v -> leaveForLater());
        }
        renderInput(false);
    }

    private void renderInput(boolean focus) {
        EditText input = stepView.findViewById(R.id.welcomeInput);
        boolean typed = viewModel.typesTitle() || viewModel.what() == WelcomeViewModel.WHAT_OTHER;
        input.setVisibility(typed ? View.VISIBLE : View.GONE);
        if (typed && focus) input.requestFocus();
        primary.setEnabled(viewModel.canStart());
    }

    /** La sesión corre en la pantalla Focus de siempre. */
    private void startFocus(@Nullable TaskFocusRequest request) {
        if (request == null) return;
        if (FocusSwitchDialog.isNeeded(session.getUiState().getValue(), request.getEntryId())) {
            FocusSwitchDialog.show(requireContext(), session, () -> openFocus(request));
        } else {
            openFocus(request);
        }
    }

    private void openFocus(TaskFocusRequest request) {
        if (!isAdded()) return;
        viewModel.finish();
        session.startTaskFocus(request);
        NavHostFragment.findNavController(this).navigate(R.id.navigation_focus, null,
                new NavOptions.Builder().setPopUpTo(R.id.navigation_home, false).setLaunchSingleTop(true).build());
    }

    // ---------------------------------------------------------------- primer límite

    private void bindLimit() {
        ((TextView) stepView.findViewById(R.id.welcomeLimitMinutes)).setText(
                getString(R.string.welcome_limit_minutes, WelcomeSetup.LIMIT_MINUTES));
        stepView.findViewById(R.id.welcomeOtherApp).setOnClickListener(v -> pickApp.launch(
                AppPickerActivity.pickIntent(requireContext(), viewModel.selectedApps(), new ArrayList<>())));
        viewModel.getApps().removeObservers(getViewLifecycleOwner());
        viewModel.getApps().observe(getViewLifecycleOwner(), apps -> {
            if (shown == Step.START && viewModel.limitsAnApp()) renderApps(apps);
        });
        viewModel.loadApps();
        primary(null, v -> viewModel.limitSelected());
        secondary(R.string.welcome_later, v -> leaveForLater());
        renderApps(viewModel.getApps().getValue());
        renderMissingPermissions();
    }

    private void renderApps(@Nullable List<DistractingApps.App> apps) {
        ViewGroup grid = stepView.findViewById(R.id.welcomeApps);
        grid.removeAllViews();
        List<String> selected = viewModel.selectedApps();
        String name = null;
        int count = 0;
        if (apps != null) {
            for (DistractingApps.App app : apps) {
                View tile = getLayoutInflater().inflate(R.layout.view_welcome_app, grid, false);
                ((ImageView) tile.findViewById(R.id.appIcon)).setImageDrawable(app.icon);
                ((TextView) tile.findViewById(R.id.appLabel)).setText(app.label);
                boolean chosen = selected.contains(app.packageName);
                tile.setSelected(chosen);
                if (chosen) {
                    count++;
                    name = app.label;
                }
                tile.setOnClickListener(v -> {
                    HapticFeedback.lightTap(v);
                    viewModel.selectApp(app.packageName);
                    renderApps(apps);
                });
                grid.addView(tile);
            }
        }
        stepView.findViewById(R.id.welcomeLimitCard).setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        ((TextView) stepView.findViewById(R.id.welcomeLimitApp)).setText(count == 1 ? name
                : getResources().getQuantityString(R.plurals.welcome_limit_button_many, count, count));
        primary.setEnabled(count > 0);
        primary.setText(count == 0 ? getString(R.string.welcome_limit_button_empty)
                : count == 1 ? getString(R.string.welcome_limit_button, name)
                : getResources().getQuantityString(R.plurals.welcome_limit_button_many, count, count));
    }

    private void renderMissingPermissions() {
        Context context = requireContext();
        boolean ready = PermissionRows.isGranted(context, PermissionRows.Kind.USAGE)
                && PermissionRows.isGranted(context, PermissionRows.Kind.ACCESSIBILITY);
        stepView.findViewById(R.id.welcomeLimitMissing).setVisibility(ready ? View.GONE : View.VISIBLE);
    }

    // ---------------------------------------------------------------- salir

    private void goBack() {
        if (viewModel.back()) return;
        if (viewModel.mode() == WelcomeViewModel.Mode.SETUP) {
            requireActivity().finish(); // debajo está Inicio, y todavía no toca: al volver sigue aquí
        } else {
            NavHostFragment.findNavController(this).navigateUp();
        }
    }

    /** «Saltar» y «Más tarde»: a Inicio, donde esperan «Primeros pasos». */
    private void leaveForLater() {
        leave(R.id.navigation_home);
    }

    private void leave(int tab) {
        Context app = requireContext().getApplicationContext();
        viewModel.upcomingNotice(when -> TimeText.toastKept(app, when));
        viewModel.finish();
        NavController nav = NavHostFragment.findNavController(this);
        View bar = requireActivity().findViewById(R.id.nav_view);
        // Hasta Inicio, no solo la bienvenida: abierta desde los ajustes, la pestaña Inicio los guardaría debajo.
        nav.popBackStack(R.id.navigation_home, false);
        if (tab != R.id.navigation_home && bar instanceof BottomNavigationView) {
            ((BottomNavigationView) bar).setSelectedItemId(tab);
        }
    }
}
