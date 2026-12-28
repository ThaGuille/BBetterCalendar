package com.example.bbettercalendar.ui.projects;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.ChangeBounds;
import androidx.transition.Fade;
import androidx.transition.TransitionManager;
import androidx.transition.TransitionSet;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.databinding.FragmentProjectsBinding;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.feedback.SoundFeedback;
import com.example.bbettercalendar.projects.Tag;
import com.example.bbettercalendar.projects.TaskSubtask;
import com.example.bbettercalendar.projects.domain.TaskOrdering;
import com.example.bbettercalendar.projects.domain.TaskSnapshot;
import com.example.bbettercalendar.stats.AutoCompletedTask;
import com.example.bbettercalendar.ui.common.KeyboardHelper;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.common.widget.ProjectAccents;
import com.example.bbettercalendar.ui.focus.CelebrationPrefs;
import com.example.bbettercalendar.ui.focus.CelebrationSheet;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.focus.FocusUiState;
import com.example.bbettercalendar.ui.home.FocusTarget;
import com.example.bbettercalendar.ui.home.RunningTask;
import com.example.bbettercalendar.ui.projects.list.ProjectsListAdapter;
import com.example.bbettercalendar.ui.projects.list.ProjectsSelectorAdapter;
import com.google.android.material.snackbar.BaseTransientBottomBar;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * The single Projects screen (rediseno-proyectos, D-P02 / D-P16): toolbar, selector of active projects,
 * summary R2 and the sections as cards. It also handles every fragment result of the sub-screens (see
 * {@link ProjectsResults}) and the undoable actions (archive, complete, deletions).
 */
@AndroidEntryPoint
public class ProjectsFragment extends Fragment {

    /** Navigation argument: project to select (0 = keep the remembered one). Consumed once. */
    public static final String ARG_PROJECT_ID = "projectId";

    private static final int MENU_EDIT = 1;
    private static final int MENU_ADD_SECTION = 2;
    private static final int MENU_FILTER_AREA = 3;
    private static final int MENU_COMPLETE = 4;
    private static final int MENU_ARCHIVE = 5;

    private static final long COMPLETED_SNACK_MS = 7000L;

    private FragmentProjectsBinding binding;
    private ProjectsViewModel viewModel;
    private ProjectsNavigator navigator;
    private ProjectsListAdapter listAdapter;
    private ProjectsSelectorAdapter selectorAdapter;
    private ProjectsScreenModel current;
    private int lastSelectedProject = -1;
    /** The next model comes from folding something or from a task that changes place: draw it as a movement. */
    private boolean animateNextRender;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Snackbar completedSnack;
    /** The message on screen, of any kind; null when there is none. */
    @Nullable private Snackbar messageUp;
    private boolean scrolledDown;
    private int completedEntryId;
    /** Subtask whose check completed the task, while that message is up; 0 = none. */
    private int completingSubtaskId;
    private final Runnable dismissCompleted = () -> {
        if (completedSnack != null) completedSnack.dismiss();
    };
    private ViewTreeObserver.OnGlobalLayoutListener keyboardListener;

    // u15: transiciones de pantalla (ScreenTransitions: fundido entre pestañas, eje Z/X, contenedor).
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
        viewModel = new ViewModelProvider(this).get(ProjectsViewModel.class);
        navigator = new ProjectsNavigator(this);

        Bundle args = getArguments();
        if (args != null) {
            int linked = args.getInt(ARG_PROJECT_ID, 0);
            if (linked > 0) {
                viewModel.selectFromLink(linked);
                args.putInt(ARG_PROJECT_ID, 0); // consumed: a recreation must not select it again
            }
        }
        registerResults();
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentProjectsBinding.inflate(inflater, container, false);

        selectorAdapter = new ProjectsSelectorAdapter(new ProjectsSelectorAdapter.Host() {
            @Override
            public void onProjectSelected(int projectId) {
                viewModel.selectProject(projectId);
            }

            @Override
            public void onNewProject() {
                navigator.openProjectForm(0);
            }
        });
        binding.projectsSelector.setAdapter(selectorAdapter);

        listAdapter = new ProjectsListAdapter(new ListHost());
        binding.projectsList.setAdapter(listAdapter);
        binding.projectsList.setItemAnimator(null); // the movements are the ones of animateList()

        setupToolbar();
        binding.projectsFab.setOnClickListener(v -> {
            if (current == null || current.noProjects()) return;
            navigator.openQuickAdd(current.selectedProjectId, firstSectionId());
        });
        binding.projectsList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
                if (binding == null || dy == 0) return;
                scrolledDown = dy > 0;
                sizeFab();
            }
        });
        binding.projectsCreateFirst.setOnClickListener(v -> navigator.openProjectForm(0));
        binding.projectsClearFilter.setOnClickListener(v -> viewModel.setAreaFilter(0));
        setupNoteBar();

        viewModel.getModel().observe(getViewLifecycleOwner(), this::render);
        ScreenTransitions.postponeUntilReady(this);

        FocusSessionViewModel session = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        session.getUiState().observe(getViewLifecycleOwner(), ui -> {
            int entryId = ui != null && ui.isRunning() && FocusTarget.isSet() ? FocusTarget.getEntryId() : 0;
            listAdapter.setRunning(entryId, ui == null ? 0f : ui.getProgress());
        });
        // Meta cumplida de una tarea de un proyecto: el sitio unico que la avisa (el presentador de
        // Home/Focus la deja pendiente), ahora o la proxima vez que se abre Projects.
        session.getAutoCompletedTask().observe(getViewLifecycleOwner(), this::onTimeReached);
        return binding.getRoot();
    }

    /** The goal of a project task was reached and the engine marked it done: "Time reached" + note + Undo. */
    private void onTimeReached(@Nullable AutoCompletedTask task) {
        if (task == null || binding == null || !isAdded() || isStateSaved()) return;
        if (!FocusTarget.isProjectTask(task.entryId)) return;
        int entryId = task.entryId;
        FocusSessionViewModel session = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        HapticFeedback.confirm(binding.getRoot());
        SoundFeedback.get(requireContext()).playSuccess();
        session.onAutoCompletedTaskShown(task);
        viewModel.keepInPlace(entryId);
        showCompleted(entryId, R.string.projects_focus_time_reached);
    }

    // ---------------------------------------------------------------- toolbar and menu

    private void setupToolbar() {
        tooltip(binding.projectsAgendaButton);
        tooltip(binding.projectsMenuButton);
        binding.projectsAgendaButton.setOnClickListener(v -> {
            if (current != null && !current.noProjects()) navigator.openAgenda(current.selectedProjectId);
        });
        binding.projectsMenuButton.setOnClickListener(this::showMenu);
    }

    private static void tooltip(ImageButton button) {
        TooltipCompat.setTooltipText(button, button.getContentDescription());
    }

    private void showMenu(View anchor) {
        if (current == null) return;
        if (current.noProjects()) {
            // F4: the filter hides every project; the menu keeps the way to change the filter.
            if (!current.filterHidesAll()) return;
            PopupMenu filterOnly = new PopupMenu(requireContext(), anchor, Gravity.END);
            filterOnly.getMenu().add(Menu.NONE, MENU_FILTER_AREA, 1, R.string.projects_main_menu_filter_area);
            filterOnly.setOnMenuItemClickListener(this::onMenuItem);
            filterOnly.show();
            return;
        }
        PopupMenu menu = new PopupMenu(requireContext(), anchor, Gravity.END);
        menu.getMenu().add(Menu.NONE, MENU_EDIT, 1, R.string.projects_main_menu_edit);
        menu.getMenu().add(Menu.NONE, MENU_ADD_SECTION, 2, R.string.projects_main_add_section);
        menu.getMenu().add(Menu.NONE, MENU_FILTER_AREA, 3, R.string.projects_main_menu_filter_area);
        menu.getMenu().add(Menu.NONE, MENU_COMPLETE, 4, R.string.projects_main_menu_complete);
        menu.getMenu().add(Menu.NONE, MENU_ARCHIVE, 5, R.string.projects_main_menu_archive);
        menu.setOnMenuItemClickListener(this::onMenuItem);
        menu.show();
    }

    private boolean onMenuItem(MenuItem item) {
        if (current != null && current.filterHidesAll() && item.getItemId() == MENU_FILTER_AREA) {
            showAreaFilter();
            return true;
        }
        if (current == null || current.noProjects()) return true;
        int projectId = current.selectedProjectId;
        switch (item.getItemId()) {
            case MENU_EDIT:
                navigator.openProjectForm(projectId);
                break;
            case MENU_ADD_SECTION:
                askAddSection();
                break;
            case MENU_FILTER_AREA:
                showAreaFilter();
                break;
            case MENU_ARCHIVE:
                viewModel.archiveProject(projectId);
                showUndo(R.string.projects_main_project_archived,
                        () -> viewModel.unarchiveProject(projectId), null);
                break;
            case MENU_COMPLETE:
                completeProject(projectId);
                break;
            default:
                break;
        }
        return true;
    }

    /** The three orders with the current one marked; the button used to change it blindly on every tap. */
    private void showSortMenu(View anchor) {
        if (current == null) return;
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        TaskOrdering.Mode[] modes = TaskOrdering.Mode.values();
        for (int i = 0; i < modes.length; i++) {
            menu.getMenu().add(1, i, i, ProjectsListAdapter.sortLabel(requireContext(), modes[i]))
                    .setChecked(modes[i] == current.sort);
        }
        menu.getMenu().setGroupCheckable(1, true, true);
        menu.setOnMenuItemClickListener(item -> {
            animateNextRender = true;
            viewModel.setSort(modes[item.getItemId()]);
            return true;
        });
        menu.show();
    }

    private void completeProject(int projectId) {
        viewModel.completeProject(projectId);
        showUndo(R.string.projects_main_project_completed, () -> viewModel.reopenProject(projectId), null);
        // u13 (d3): short celebration, once per project id.
        if (CelebrationPrefs.claimProject(requireContext(), projectId)) {
            CelebrationSheet.show(getChildFragmentManager(),
                    getString(R.string.celebration_project_title),
                    getString(R.string.celebration_project_message));
        }
    }

    /** D-P14: the single-choice dialog of the area filter (one menu entry plus one ViewModel filter). */
    private void showAreaFilter() {
        List<Tag> areas = viewModel.getAreas().getValue();
        final List<Tag> list = areas == null ? new ArrayList<Tag>() : areas;
        final List<String> names = new ArrayList<>();
        names.add(getString(R.string.projects_main_area_all));
        int checked = 0;
        for (int i = 0; i < list.size(); i++) {
            names.add(list.get(i).name);
            if (list.get(i).id == viewModel.getAreaFilter()) checked = i + 1;
        }
        final Context context = requireContext();
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(context,
                android.R.layout.simple_list_item_single_choice, names) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                CheckedTextView row = (CheckedTextView) super.getView(position, convertView, parent);
                if (position == 0) {
                    row.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
                } else {
                    row.setCompoundDrawablesRelativeWithIntrinsicBounds(
                            ProjectAccents.projectIconRes(list.get(position - 1).iconKey), 0, 0, 0);
                    row.setCompoundDrawableTintList(ColorStateList.valueOf(
                            ContextCompat.getColor(context, R.color.bb_on_surface_muted)));
                    row.setCompoundDrawablePadding(
                            context.getResources().getDimensionPixelSize(R.dimen.spacing_md));
                }
                return row;
            }
        };
        new AlertDialog.Builder(context, R.style.RoundedDialog)
                .setTitle(R.string.projects_main_area_title)
                .setSingleChoiceItems(adapter, checked, (dialog, which) -> {
                    viewModel.setAreaFilter(which == 0 ? 0 : list.get(which - 1).id);
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.projects_main_action_cancel, null)
                .show();
    }

    // ---------------------------------------------------------------- render

    private int firstSectionId() {
        return current == null || current.sections.isEmpty() ? 0 : current.sections.get(0).id;
    }

    private void render(ProjectsScreenModel model) {
        if (binding == null || model == null) return;
        current = model;
        boolean none = model.noProjects();
        boolean filtered = model.filterHidesAll();
        binding.projectsFirstState.setVisibility(none && !filtered ? View.VISIBLE : View.GONE);
        binding.projectsFilterState.setVisibility(filtered ? View.VISIBLE : View.GONE);
        binding.projectsList.setVisibility(none ? View.GONE : View.VISIBLE);
        binding.projectsSelector.setVisibility(none ? View.GONE : View.VISIBLE);
        // Without tasks the empty state has its own button in the middle: two of them would compete.
        binding.projectsFab.setVisibility(none || model.noTasks() ? View.GONE : View.VISIBLE);
        int tools = none ? View.GONE : View.VISIBLE;
        binding.projectsAgendaButton.setVisibility(tools);
        // The menu is the way to the area filter: it stays when the filter hides everything.
        binding.projectsMenuButton.setVisibility(none && !filtered ? View.GONE : View.VISIBLE);

        selectorAdapter.submit(model.bubbles);
        boolean sameProject = model.selectedProjectId == lastSelectedProject;
        if (!sameProject) {
            lastSelectedProject = model.selectedProjectId;
            for (int i = 0; i < model.bubbles.size(); i++) {
                if (model.bubbles.get(i).selected) binding.projectsSelector.scrollToPosition(i);
            }
        }
        if (sameProject && animateNextRender) animateList();
        animateNextRender = false;
        listAdapter.submit(model);
        // Folding can leave nothing to scroll: size the button again once the new list is laid out.
        OneShotPreDrawListener.add(binding.projectsList, this::sizeFab);
        if (!sameProject) {
            binding.projectsList.scrollToPosition(0);
            scrolledDown = false;
            sizeFab();
        }
        ScreenTransitions.startWhenDrawn(this, binding.projectsList);
    }

    /**
     * The "New task" button keeps its text except where it would cover the tasks: going down the list, and over
     * a message, which lifts it on top of the task just checked or saved.
     */
    private void sizeFab() {
        if (binding == null) return;
        // With nothing above there is no way to scroll up and get the text back.
        if (!binding.projectsList.canScrollVertically(-1)) scrolledDown = false;
        if (scrolledDown || messageUp != null) {
            binding.projectsFab.shrink();
        } else {
            binding.projectsFab.extend();
        }
    }

    /** The next layout of the list moves what changes place and fades what comes or goes. */
    private void animateList() {
        if (binding == null || !Motion.enabled(requireContext())) return;
        TransitionSet set = new TransitionSet()
                .setOrdering(TransitionSet.ORDERING_TOGETHER)
                .addTransition(new Fade(Fade.OUT))
                .addTransition(new ChangeBounds())
                .addTransition(new Fade(Fade.IN));
        set.setDuration(Motion.duration(requireContext(), R.integer.bb_motion_expand));
        set.setInterpolator(Motion.interpolator(requireContext(), R.interpolator.bb_standard));
        TransitionManager.beginDelayedTransition(binding.projectsList, set);
    }

    // ---------------------------------------------------------------- list taps

    private final class ListHost implements ProjectsListAdapter.Host {
        @Override
        public void onSortClick(@NonNull View anchor) {
            showSortMenu(anchor);
        }

        @Override
        public void onSectionToggle(int sectionId) {
            animateNextRender = true;
            viewModel.toggleCollapsed(sectionId);
        }

        @Override
        public void onSectionDoneToggle(int sectionId) {
            animateNextRender = true;
            viewModel.toggleDoneOpen(sectionId);
        }

        @Override
        public void onBeforeUnfold() {
            animateList();
        }

        @Override
        public void onSectionAdd(int sectionId) {
            if (current != null) navigator.openQuickAdd(current.selectedProjectId, sectionId);
        }

        @Override
        public void onSectionMenu(@NonNull ProjectsScreenModel.Section section, @NonNull View anchor) {
            PopupMenu menu = new PopupMenu(requireContext(), anchor, Gravity.END);
            menu.getMenu().add(Menu.NONE, 1, 1, R.string.projects_main_section_rename);
            // A project always keeps one section: the entry would only answer "it cannot be deleted".
            if (current != null && current.sections.size() > 1) {
                menu.getMenu().add(Menu.NONE, 2, 2, R.string.projects_main_section_delete);
            }
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) {
                    askRenameSection(section);
                } else {
                    askDeleteSection(section);
                }
                return true;
            });
            menu.show();
        }

        @Override
        public void onAddSection() {
            askAddSection();
        }

        @Override
        public void onAddFirstTask() {
            if (current != null) navigator.openQuickAdd(current.selectedProjectId, firstSectionId());
        }

        @Override
        public void onTaskChecked(@NonNull TaskSnapshot task, boolean checked) {
            viewModel.setTaskDone((int) task.id, checked);
            if (checked) {
                showCompleted((int) task.id);
            } else {
                animateNextRender = true;
                dismissCompletedNow();
            }
        }

        @Override
        public void onTaskLocked(@NonNull TaskSnapshot task) {
            if (binding == null) return;
            FocusUiState ui = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class)
                    .getUiState().getValue();
            RunningTask running = RunningTask.of(ui, FocusTarget.getEntryId());
            boolean live = running != null && running.entryId == (int) task.id;
            int missing = live ? running.missingMinutes(task.attributedMinutes, task.targetMinutes)
                    : task.missingMinutes();
            Snackbar snack = Snackbar.make(binding.projectsRoot, getResources().getQuantityString(
                    R.plurals.task_pomodoro_only_missing, missing, missing), Snackbar.LENGTH_LONG);
            snack.setAction(live ? R.string.widget_focus_timer_open : R.string.task_pomodoro_only_start,
                    v -> navigator.startFocus(task));
            show(snack);
        }

        @Override
        public void onTaskOpen(@NonNull TaskSnapshot task) {
            if (current != null) navigator.openTaskEditor(current.selectedProjectId, (int) task.id);
        }

        @Override
        public void onTaskFocus(@NonNull TaskSnapshot task) {
            navigator.startFocus(task);
        }

        @Override
        public void onSubtaskToggle(@NonNull ProjectsScreenModel.Row row, @NonNull TaskSubtask subtask) {
            int entryId = (int) row.task.id;
            // The id covers a second tap before the list is redrawn: the row still says "not done".
            if ((row.task.done && subtask.done) || subtask.id == completingSubtaskId) { // this reopens the task
                animateNextRender = true;
                dismissCompletedNow();
                viewModel.toggleSubtask(subtask.id);
            } else if (row.isLastPending(subtask)) {
                viewModel.completeWithSubtask(entryId, subtask.id);
                showCompleted(entryId, R.string.projects_main_completed, () -> {
                    completingSubtaskId = 0;
                    viewModel.toggleSubtask(subtask.id);
                });
                completingSubtaskId = subtask.id;
            } else {
                viewModel.toggleSubtask(subtask.id);
            }
        }
    }

    // ---------------------------------------------------------------- section dialogs

    private void askAddSection() {
        askName(R.string.projects_main_section_new_title, R.string.projects_main_section_new_message, "", name -> {
            if (current != null && !current.noProjects()) {
                viewModel.addSection(current.selectedProjectId, name);
            }
        });
    }

    private void askRenameSection(ProjectsScreenModel.Section section) {
        askName(R.string.projects_main_section_rename_title, 0, section.name,
                name -> viewModel.renameSection(section.id, name));
    }

    private void askDeleteSection(ProjectsScreenModel.Section section) {
        if (current != null && current.sections.size() <= 1) {
            showMessage(getString(R.string.projects_main_section_last));
            return;
        }
        new AlertDialog.Builder(requireContext(), R.style.RoundedDialog)
                .setTitle(R.string.projects_main_section_delete_title)
                .setMessage(section.total == 0 ? null : getString(R.string.projects_main_section_delete_message))
                .setPositiveButton(R.string.projects_main_action_delete, (d, w) ->
                        viewModel.deleteSection(section.id, deleted -> {
                            if (!deleted && binding != null) {
                                showMessage(getString(R.string.projects_main_section_last));
                            }
                        }))
                .setNegativeButton(R.string.projects_main_action_cancel, null)
                .show();
    }

    private interface NameListener {
        void onName(String name);
    }

    /** {@code message} = a line that says what the name is for; 0 = none. */
    private void askName(int title, int message, String initial, NameListener listener) {
        Context context = requireContext();
        EditText input = new EditText(context);
        input.setHint(R.string.projects_main_section_name_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setText(initial);
        input.selectAll(); // renaming usually means writing another name
        FrameLayout holder = new FrameLayout(context);
        int pad = context.getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        holder.setPadding(pad, 0, pad, 0);
        holder.addView(input);
        AlertDialog dialog = new AlertDialog.Builder(context, R.style.RoundedDialog)
                .setTitle(title)
                .setMessage(message == 0 ? null : getString(message))
                .setView(holder)
                .setPositiveButton(R.string.projects_main_action_save, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) listener.onName(name);
                })
                .setNegativeButton(R.string.projects_main_action_cancel, null)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) KeyboardHelper.showWhenFocused(dialog.getWindow(), input);
        Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setEnabled(!initial.trim().isEmpty());
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                save.setEnabled(!text.toString().trim().isEmpty());
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) return false;
            if (save.isEnabled()) save.performClick();
            return true;
        });
    }

    // ---------------------------------------------------------------- snackbars

    /** A snackbar with Undo; {@code onExpire} runs when it goes away without Undo (timeout, swipe, replaced). */
    private void showUndo(int text, Runnable onUndo, @Nullable Runnable onExpire) {
        if (binding == null) return;
        Snackbar snack = Snackbar.make(binding.projectsRoot, text, Snackbar.LENGTH_LONG);
        snack.setAction(R.string.projects_main_undo, v -> onUndo.run());
        if (onExpire != null) {
            snack.addCallback(new BaseTransientBottomBar.BaseCallback<Snackbar>() {
                @Override
                public void onDismissed(Snackbar transientBottomBar, int event) {
                    if (event != DISMISS_EVENT_ACTION) onExpire.run();
                }
            });
        }
        show(snack);
    }

    private void showMessage(String text) {
        if (binding == null) return;
        show(Snackbar.make(binding.projectsRoot, text, Snackbar.LENGTH_SHORT));
    }

    /** Every message of the screen goes through here, so that the button knows when there is one. */
    private void show(Snackbar snack) {
        messageUp = snack;
        snack.addCallback(new BaseTransientBottomBar.BaseCallback<Snackbar>() {
            @Override
            public void onDismissed(Snackbar transientBottomBar, int event) {
                if (messageUp == transientBottomBar) {
                    messageUp = null;
                    sizeFab();
                }
            }
        });
        sizeFab();
        snack.show();
    }

    /** "Completed" with the Note and Undo buttons; stays 7 s (longer while the note is being written). */
    private void showCompleted(int entryId) {
        showCompleted(entryId, R.string.projects_main_completed);
    }

    private void showCompleted(int entryId, int text) {
        showCompleted(entryId, text, () -> viewModel.setTaskDone(entryId, false));
    }

    /**
     * While the message is up the task stays struck through in its place; when it goes away the task moves to
     * the Done group. Completing another one meanwhile keeps both where they are until the last message.
     */
    private void showCompleted(int entryId, int text, Runnable onUndo) {
        if (binding == null) return;
        dismissCompletedNow();
        completedEntryId = entryId;
        Snackbar snack = Snackbar.make(binding.projectsRoot, text,
                Snackbar.LENGTH_INDEFINITE);
        snack.setAction(R.string.projects_main_undo, v -> onUndo.run());
        ViewGroup content = (ViewGroup) ((ViewGroup) snack.getView()).getChildAt(0);
        View note = getLayoutInflater().inflate(R.layout.view_projects_snack_note, content, false);
        note.setOnClickListener(v -> openNoteBar());
        content.addView(note, Math.max(0, content.getChildCount() - 1));
        snack.addCallback(new BaseTransientBottomBar.BaseCallback<Snackbar>() {
            @Override
            public void onDismissed(Snackbar transientBottomBar, int event) {
                if (completedSnack == transientBottomBar) {
                    completedSnack = null;
                    completingSubtaskId = 0;
                    handler.removeCallbacks(dismissCompleted);
                    closeNoteBar();
                    animateNextRender = true;
                    viewModel.settleCompleted();
                }
            }
        });
        completedSnack = snack;
        show(snack);
        handler.postDelayed(dismissCompleted, COMPLETED_SNACK_MS);
    }

    private void dismissCompletedNow() {
        completingSubtaskId = 0;
        handler.removeCallbacks(dismissCompleted);
        if (completedSnack != null) completedSnack.dismiss();
    }

    // ---------------------------------------------------------------- completion note

    private void setupNoteBar() {
        binding.projectsNoteDone.setOnClickListener(v -> saveNote());
        binding.projectsNoteInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveNote();
                return true;
            }
            return false;
        });
    }

    private void openNoteBar() {
        if (binding == null) return;
        handler.removeCallbacks(dismissCompleted); // the snackbar waits while the note is written
        binding.projectsNoteInput.setText("");
        binding.projectsNoteBar.setVisibility(View.VISIBLE);
        binding.projectsNoteInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(binding.projectsNoteInput, InputMethodManager.SHOW_IMPLICIT);
        watchKeyboard();
    }

    private void saveNote() {
        if (binding == null) return;
        String text = binding.projectsNoteInput.getText().toString();
        if (!text.trim().isEmpty()) viewModel.setCompletionNote(completedEntryId, text);
        dismissCompletedNow();
        closeNoteBar();
    }

    private void closeNoteBar() {
        if (binding == null) return;
        if (binding.projectsNoteBar.getVisibility() == View.VISIBLE) {
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(binding.projectsNoteInput.getWindowToken(), 0);
        }
        binding.projectsNoteBar.setVisibility(View.GONE);
        binding.projectsNoteBar.setTranslationY(0f);
        stopWatchingKeyboard();
    }

    /** Lifts the note field above the keyboard (the window does not resize under edge-to-edge). */
    private void watchKeyboard() {
        stopWatchingKeyboard();
        final View root = binding.getRoot();
        keyboardListener = () -> {
            if (binding == null) return;
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
            int ime = insets == null ? 0 : insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            Rect rect = new Rect();
            root.getGlobalVisibleRect(rect);
            int belowRoot = Math.max(0, root.getRootView().getHeight() - rect.bottom);
            binding.projectsNoteBar.setTranslationY(-Math.max(0, ime - belowRoot));
        };
        root.getViewTreeObserver().addOnGlobalLayoutListener(keyboardListener);
    }

    private void stopWatchingKeyboard() {
        if (keyboardListener != null && binding != null) {
            binding.getRoot().getViewTreeObserver().removeOnGlobalLayoutListener(keyboardListener);
        }
        keyboardListener = null;
    }

    // ---------------------------------------------------------------- results from the sub-screens

    private void registerResults() {
        getParentFragmentManager().setFragmentResultListener(ProjectsResults.TASK_SAVED, this,
                (key, bundle) -> {
                    int projectId = ProjectsResults.projectId(bundle);
                    if (projectId > 0 && current != null && projectId != current.selectedProjectId) {
                        viewModel.selectProject(projectId);
                    }
                    String section = ProjectsResults.sectionName(bundle);
                    if (ProjectsResults.isNew(bundle) && section != null) {
                        // The section only matters when there is more than one.
                        boolean several = current != null && current.sections.size() > 1;
                        showMessage(several ? getString(R.string.projects_main_added_to, section)
                                : getString(R.string.projects_main_task_added));
                    } else {
                        showMessage(getString(R.string.projects_main_changes_saved));
                    }
                });
        getParentFragmentManager().setFragmentResultListener(ProjectsResults.TASK_DELETE_REQUESTED, this,
                (key, bundle) -> {
                    int entryId = ProjectsResults.entryId(bundle);
                    viewModel.hideTask(entryId);
                    showUndo(R.string.projects_main_task_deleted, () -> viewModel.restoreTask(entryId),
                            () -> viewModel.commitTaskDelete(entryId));
                });
        getParentFragmentManager().setFragmentResultListener(ProjectsResults.PROJECT_SAVED, this,
                (key, bundle) -> {
                    int projectId = ProjectsResults.projectId(bundle);
                    if (ProjectsResults.isNew(bundle)) {
                        // No message: "Project ready" already says it, and a message would cover its button.
                        if (projectId > 0) viewModel.selectProject(projectId);
                    } else {
                        showMessage(getString(R.string.projects_main_changes_saved));
                    }
                });
        getParentFragmentManager().setFragmentResultListener(ProjectsResults.PROJECT_ARCHIVE_REQUESTED, this,
                (key, bundle) -> {
                    int projectId = ProjectsResults.projectId(bundle);
                    viewModel.archiveProject(projectId);
                    showUndo(R.string.projects_main_project_archived,
                            () -> viewModel.unarchiveProject(projectId), null);
                });
        getParentFragmentManager().setFragmentResultListener(ProjectsResults.PROJECT_DELETE_REQUESTED, this,
                (key, bundle) -> {
                    int projectId = ProjectsResults.projectId(bundle);
                    viewModel.hideProject(projectId);
                    showUndo(R.string.projects_main_project_deleted, () -> viewModel.restoreProject(projectId),
                            () -> viewModel.commitProjectDelete(projectId));
                });
        // Tags and areas reach the screen through their own LiveData; nothing else to do here.
        getParentFragmentManager().setFragmentResultListener(ProjectsResults.TAG_SAVED, this,
                (key, bundle) -> { });
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void onResume() {
        super.onResume();
        viewModel.onDayMayHaveChanged();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacks(dismissCompleted);
        stopWatchingKeyboard();
        // The screen is left: whatever still waits for its Undo window is deleted for real (D-P17), and the
        // tasks just checked are in their Done group when it comes back.
        viewModel.flushPendingDeletes();
        viewModel.settleCompleted();
        completedSnack = null;
        completingSubtaskId = 0;
        messageUp = null;
        binding = null;
    }
}
