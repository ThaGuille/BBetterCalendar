package com.example.bbettercalendar.ui.projects.quickadd;

import android.app.Dialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.projects.domain.DateChoices;
import com.example.bbettercalendar.projects.domain.SectionRef;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.common.KeyboardHelper;
import com.example.bbettercalendar.ui.projects.ProjectsNavigator;
import com.example.bbettercalendar.ui.projects.ProjectsResults;
import com.example.bbettercalendar.ui.projects.picker.DatePickerView;
import com.example.bbettercalendar.ui.projects.picker.PickerLabels;
import com.google.android.material.chip.Chip;

import java.time.ZoneId;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Quick add: a short box glued on top of the keyboard with the title, the day and, when the project has
 * several, the section. It used to hold every field behind a row of icons, which nobody could read; the rest
 * is now one tap away in the full editor ("More options" opens it with what is already written). A scrim dims
 * the list; tapping outside closes without saving. Adding saves through ProjectTasksRepository.saveDraft and
 * posts {@link ProjectsResults#TASK_SAVED}.
 */
@AndroidEntryPoint
public class QuickAddDialog extends DialogFragment {

    public static final String TAG = "quick_add_dialog";
    private static final String ARG_PROJECT_ID = "projectId";
    private static final String ARG_SECTION_ID = "sectionId";

    public static QuickAddDialog newInstance(int projectId, int sectionId) {
        QuickAddDialog dialog = new QuickAddDialog();
        Bundle args = new Bundle();
        args.putInt(ARG_PROJECT_ID, projectId);
        args.putInt(ARG_SECTION_ID, sectionId);
        dialog.setArguments(args);
        return dialog;
    }

    private QuickAddViewModel viewModel;
    private ProjectsNavigator navigator;
    private EditText title;
    private View send;
    private Chip today;
    private Chip tomorrow;
    private Chip otherDay;
    private Chip pomodoroOnly;
    private View pomodoroOnlyHelp;
    private View section;
    private TextView sectionName;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.Theme_BBetter_QuickAdd);
        Bundle args = requireArguments();
        viewModel = new ViewModelProvider(this).get(QuickAddViewModel.class);
        viewModel.init(args.getInt(ARG_PROJECT_ID), args.getInt(ARG_SECTION_ID));
        navigator = new ProjectsNavigator(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_quick_add, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(root, savedInstanceState);
        title = root.findViewById(R.id.quickAddTitle);
        send = root.findViewById(R.id.quickAddSend);
        today = root.findViewById(R.id.quickAddToday);
        tomorrow = root.findViewById(R.id.quickAddTomorrow);
        otherDay = root.findViewById(R.id.quickAddOtherDay);
        pomodoroOnly = root.findViewById(R.id.quickAddPomodoroOnly);
        pomodoroOnlyHelp = root.findViewById(R.id.quickAddPomodoroOnlyHelp);
        section = root.findViewById(R.id.quickAddSection);
        sectionName = root.findViewById(R.id.quickAddSectionName);
        TaskDraft draft = viewModel.getDraft();

        root.setOnClickListener(v -> {
            // Like Back: with something written, a tap outside first closes only the keyboard.
            if (draft.canSave() && KeyboardHelper.isUp(root)) {
                hideKeyboard();
            } else {
                dismissAllowingStateLoss();
            }
        });
        today.setOnClickListener(v -> toggleDay(DateChoices.startOfToday(now(), zone())));
        tomorrow.setOnClickListener(v -> toggleDay(DateChoices.tomorrow(now(), zone())));
        otherDay.setOnClickListener(v -> {
            renderDay(); // the chip toggled itself: it is only checked once there is a day
            DatePickerView.pickDay(getChildFragmentManager(), draft.getDayStartMillis(), day -> {
                draft.setDay(day);
                if (getView() != null) renderDay();
            });
        });
        pomodoroOnly.setOnClickListener(v -> {
            draft.setDurationMinutes(draft.isPomodoroOnly() ? 0 : viewModel.getPomodoroMinutes());
            draft.setPomodoroOnly(draft.getDurationMinutes() > 0);
            renderPomodoroOnly();
        });
        section.setOnClickListener(this::showSections);
        root.findViewById(R.id.quickAddExpand).setOnClickListener(v -> expand());
        send.setOnClickListener(v -> send());

        title.setText(draft.title);
        title.setSelection(title.getText().length());
        title.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                draft.title = s.toString();
                send.setEnabled(draft.canSave());
            }
        });
        title.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                send();
                return true;
            }
            return false;
        });
        send.setEnabled(draft.canSave());
        renderDay();
        renderPomodoroOnly();

        // The window is edge to edge, so the keyboard comes as an IME inset: the bigger of the navigation bar and
        // the keyboard is the bottom padding, and the box sits on it.
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime));
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
        Window window = getDialog() == null ? null : getDialog().getWindow();
        if (window != null) KeyboardHelper.showWhenFocused(window, title);

        viewModel.getSections().observe(getViewLifecycleOwner(), sections -> renderSection());
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog == null || dialog.getWindow() == null) return;
        Window window = dialog.getWindow();
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        // ADJUST_RESIZE makes API 24-29 deliver the IME inset too.
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    }

    // ---------------------------------------------------------------- day

    private static long now() {
        return System.currentTimeMillis();
    }

    private static ZoneId zone() {
        return ZoneId.systemDefault();
    }

    /** The day is optional: a second tap on the chosen one takes it away. */
    private void toggleDay(long dayStart) {
        TaskDraft draft = viewModel.getDraft();
        Long current = draft.getDayStartMillis();
        draft.setDay(current != null && current == dayStart ? null : dayStart);
        renderDay();
    }

    private void renderDay() {
        Long day = viewModel.getDraft().getDayStartMillis();
        boolean isToday = day != null && day == DateChoices.startOfToday(now(), zone());
        boolean isTomorrow = day != null && day == DateChoices.tomorrow(now(), zone());
        boolean other = day != null && !isToday && !isTomorrow;
        today.setChecked(isToday);
        tomorrow.setChecked(isTomorrow);
        otherDay.setChecked(other);
        otherDay.setText(other
                ? PickerLabels.dayLabel(day, zone(), getResources().getConfiguration().getLocales().get(0))
                : getString(R.string.projects_picker_date_other));
    }

    // ---------------------------------------------------------------- pomodoro only

    private void renderPomodoroOnly() {
        boolean on = viewModel.getDraft().isPomodoroOnly();
        pomodoroOnly.setText(getString(R.string.task_pomodoro_only_amount,
                PickerLabels.durationLabel(viewModel.getPomodoroMinutes())));
        pomodoroOnly.setChecked(on);
        pomodoroOnlyHelp.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    // ---------------------------------------------------------------- section

    /** With a single section there is nothing to choose, so the row is not there. */
    private void renderSection() {
        List<SectionRef> sections = viewModel.getSectionList();
        SectionRef current = viewModel.currentSection();
        section.setVisibility(sections.size() > 1 ? View.VISIBLE : View.GONE);
        if (current == null) return;
        sectionName.setText(getString(R.string.projects_editor_section_value, current.name));
        section.setContentDescription(getString(R.string.projects_quick_section_desc, current.name));
    }

    private void showSections(View anchor) {
        List<SectionRef> sections = viewModel.getSectionList();
        SectionRef current = viewModel.currentSection();
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        for (int i = 0; i < sections.size(); i++) {
            menu.getMenu().add(1, i, i, sections.get(i).name).setChecked(sections.get(i) == current);
        }
        menu.getMenu().setGroupCheckable(1, true, true);
        menu.setOnMenuItemClickListener(item -> {
            viewModel.getDraft().sectionId = sections.get(item.getItemId()).id;
            renderSection();
            return true;
        });
        menu.show();
    }

    // ---------------------------------------------------------------- actions

    private void send() {
        TaskDraft draft = viewModel.getDraft();
        if (!draft.canSave() || !viewModel.beginSend()) return;
        FragmentManager fm = getParentFragmentManager();
        int projectId = viewModel.getProjectId();
        SectionRef current = viewModel.currentSection();
        String sectionLabel = current != null ? current.name : null;
        viewModel.save(id -> ProjectsResults.post(fm, ProjectsResults.TASK_SAVED,
                ProjectsResults.taskSaved(projectId, sectionLabel, true)));
        hideKeyboard();
        dismissAllowingStateLoss();
    }

    private void expand() {
        hideKeyboard();
        navigator.openTaskEditorWithDraft(viewModel.getProjectId(), viewModel.getDraft());
        dismissAllowingStateLoss();
    }

    private void hideKeyboard() {
        Window window = getDialog() == null ? null : getDialog().getWindow();
        if (window != null) {
            WindowCompat.getInsetsController(window, title).hide(WindowInsetsCompat.Type.ime());
        }
    }
}
