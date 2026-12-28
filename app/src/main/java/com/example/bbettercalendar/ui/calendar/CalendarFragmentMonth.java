package com.example.bbettercalendar.ui.calendar;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.databinding.FragmentCalendarMonthBinding;
import com.example.bbettercalendar.ui.calendar.binders.DayDetailAdapter;
import com.example.bbettercalendar.ui.calendar.binders.MonthDayBinder;
import com.example.bbettercalendar.ui.calendar.detail.CalendarItemSheet;
import com.example.bbettercalendar.ui.calendar.device.DeviceCalendarsSheet;
import com.example.bbettercalendar.ui.calendar.device.DeviceCalendarsViewModel;
import com.example.bbettercalendar.ui.calendar.domain.CalendarItem;
import com.example.bbettercalendar.ui.calendar.domain.DayPlan;
import com.example.bbettercalendar.ui.calendar.domain.ProjectDeadlineItemMapper;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.google.android.material.chip.Chip;
import com.kizitonwose.calendar.core.CalendarMonth;
import com.kizitonwose.calendar.view.CalendarView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class CalendarFragmentMonth extends Fragment implements View.OnClickListener {

    private FragmentCalendarMonthBinding binding;
    private CalendarViewModel viewModel;
    private DeviceCalendarsViewModel deviceViewModel;
    private MonthDayBinder dayBinder;
    private DayDetailAdapter dayDetailAdapter;

    private LocalDate selectedDate = LocalDate.now();
    private Map<LocalDate, List<CalendarItem>> currentItemsByDate = Collections.emptyMap();
    private Map<LocalDate, Integer> currentFocusMinutes = Collections.emptyMap();
    private YearMonth shownMonth;

    private final ActivityResultLauncher<Intent> addEventLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            new ActivityResultCallback<ActivityResult>() {
                @Override
                public void onActivityResult(ActivityResult result) {
                    // No-op: viewModel.getItems() is a Room LiveData query -- it invalidates
                    // and re-queries on its own as soon as AddEventActivity's insert commits
                    // (repository-layer-consolidation, T2; see data-model.md).
                }
            });

    // u15: transiciones de pantalla (ScreenTransitions: fundido entre pestañas, eje Z/X, contenedor).
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentCalendarMonthBinding.inflate(inflater, container, false);

        viewModel = new ViewModelProvider(requireActivity()).get(CalendarViewModel.class);

        // Selector Mes/Semana en el contenido (antes: icono de la toolbar).
        View root = binding.getRoot();
        root.findViewById(R.id.calendarModeMonth).setSelected(true);
        root.findViewById(R.id.calendarModeWeek).setOnClickListener(v -> switchToWeek());
        root.findViewById(R.id.calendarDeviceButton).setOnClickListener(v -> openDeviceSheet());
        setupDeviceInvite(root);

        binding.calendarAddEventButton.setOnClickListener(this);

        binding.dayDetailEmptyText.setTitle(getString(R.string.calendar_agenda_empty_title));
        binding.dayDetailEmptyText.setAction(getString(R.string.calendar_agenda_add),
                v -> launchAddEvent(selectedDate));
        populateWeekdayLegend();
        setupCalendar();
        setupFocusLayer();
        setupDayDetail();
        observeItems();

        return binding.getRoot();
    }

    private void openDeviceSheet() {
        DeviceCalendarsSheet.show(requireActivity().getSupportFragmentManager());
    }

    // Tarjeta de invitacion: visible mientras no haya permiso y no se haya descartado.
    private void setupDeviceInvite(View root) {
        deviceViewModel = new ViewModelProvider(requireActivity()).get(DeviceCalendarsViewModel.class);
        View invite = root.findViewById(R.id.deviceCalendarInvite);
        root.findViewById(R.id.deviceCalendarInviteConnect).setOnClickListener(v -> openDeviceSheet());
        root.findViewById(R.id.deviceCalendarInviteDismiss)
                .setOnClickListener(v -> deviceViewModel.dismissInvite());
        deviceViewModel.getState().observe(getViewLifecycleOwner(), state ->
                invite.setVisibility(state != null && state.inviteVisible ? View.VISIBLE : View.GONE));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (deviceViewModel != null) deviceViewModel.reload();
    }

    // Lunes fijo, como la racha (StreakCalculator.weekStart) y Progress: con el locale en-US el
    // mes empezaba en domingo y no casaba con las semanas del resto de la app.
    private static final DayOfWeek FIRST_DAY_OF_WEEK = DayOfWeek.MONDAY;

    private void populateWeekdayLegend() {
        DayOfWeek firstDow = FIRST_DAY_OF_WEEK;
        View root = binding.getRoot();
        int[] ids = {
                R.id.legendDay0, R.id.legendDay1, R.id.legendDay2, R.id.legendDay3,
                R.id.legendDay4, R.id.legendDay5, R.id.legendDay6
        };
        for (int i = 0; i < 7; i++) {
            TextView tv = root.findViewById(ids[i]);
            tv.setText(firstDow.plus(i).getDisplayName(TextStyle.SHORT, Locale.getDefault()));
        }
    }

    private void setupCalendar() {
        CalendarView calendarView = binding.monthCalendarView;
        dayBinder = new MonthDayBinder();
        dayBinder.setSelectedDate(selectedDate);
        dayBinder.setOnDayClickListener(this::onDaySelected);
        calendarView.setDayBinder(dayBinder);

        YearMonth currentMonth = YearMonth.now();
        YearMonth startMonth = currentMonth.minusMonths(12);
        YearMonth endMonth = currentMonth.plusMonths(12);
        calendarView.setup(startMonth, endMonth, FIRST_DAY_OF_WEEK);
        calendarView.scrollToMonth(currentMonth);

        binding.monthTitleText.setText(CalendarTitleFormatter.monthYear(requireContext(), currentMonth));

        shownMonth = currentMonth;
        calendarView.setMonthScrollListener(month -> {
            updateRangeForMonth(month.getYearMonth());
            binding.monthTitleText.setText(
                    CalendarTitleFormatter.monthYear(requireContext(), month.getYearMonth()));
            animateMonthChange(month.getYearMonth());
            return null;
        });
        updateRangeForMonth(currentMonth);

        binding.monthPrevButton.setOnClickListener(v -> {
            CalendarMonth visible = calendarView.findFirstVisibleMonth();
            if (visible != null) {
                calendarView.smoothScrollToMonth(visible.getYearMonth().minusMonths(1));
            }
        });
        binding.monthNextButton.setOnClickListener(v -> {
            CalendarMonth visible = calendarView.findFirstVisibleMonth();
            if (visible != null) {
                calendarView.smoothScrollToMonth(visible.getYearMonth().plusMonths(1));
            }
        });
        binding.monthTodayButton.setOnClickListener(v -> goToToday());
    }

    // «Hoy»: vuelve al mes actual y selecciona hoy.
    private void goToToday() {
        LocalDate today = LocalDate.now();
        binding.monthCalendarView.smoothScrollToMonth(YearMonth.from(today));
        onDaySelected(today);
    }

    // Capa de enfoque (rediseno-calendario-color): el calendario abre sin ella; el botón «Enfoque» la
    // enciende (veladura de las celdas, escala bajo la rejilla y minutos en el resumen del día).
    private void setupFocusLayer() {
        Chip toggle = binding.getRoot().findViewById(R.id.calendarFocusToggle);
        toggle.setChecked(viewModel.isFocusLayerVisible());
        applyFocusLayer(viewModel.isFocusLayerVisible());
        toggle.setOnCheckedChangeListener((button, checked) -> {
            viewModel.setFocusLayerVisible(checked);
            applyFocusLayer(checked);
            if (binding == null) return;
            binding.monthCalendarView.notifyCalendarChanged();
            refreshDayDetail();
        });
    }

    private void applyFocusLayer(boolean visible) {
        dayBinder.setFocusLayerVisible(visible);
        binding.calendarLegend.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    // Cambio de mes (eje X compartido): la página del pager ya se desliza sola; el título entra
    // desde el lado del avance y la rejilla funde. Sin animaciones del sistema, ViewPropertyAnimator
    // salta al final.
    private void animateMonthChange(YearMonth month) {
        if (binding == null) return;
        YearMonth previous = shownMonth;
        shownMonth = month;
        if (previous == null || previous.equals(month)) return;
        // u15: mismo eje X que el cambio de periodo de Progreso (ScreenTransitions.periodShift).
        ScreenTransitions.periodShift(binding.monthTitleText, month.isAfter(previous));
        int fade = Motion.duration(requireContext(), R.integer.bb_motion_screen_enter);
        binding.monthCalendarView.animate().cancel();
        if (fade > 0) {
            binding.monthCalendarView.setAlpha(0.35f);
            binding.monthCalendarView.animate().alpha(1f).setDuration(fade).start();
        } else {
            binding.monthCalendarView.setAlpha(1f);
        }
    }

    private void setupDayDetail() {
        dayDetailAdapter = new DayDetailAdapter();
        dayDetailAdapter.setOnItemClickListener(this::onDayDetailItemClick);
        binding.dayDetailRecycler.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.dayDetailRecycler.setAdapter(dayDetailAdapter);
        refreshDayDetail();
    }

    // Tocar una fila de la agenda abre su detalle (CalendarItemSheet): un evento o una tarea se ven,
    // se editan y se borran ahí; un evento del móvil se ve y se abre en su app. La entrega de un
    // proyecto es la excepción: el calendario la pinta pero NO la edita (principio "un hecho, un
    // dueño" del roadmap), así que lleva al proyecto, que es donde se cambia.
    private void onDayDetailItemClick(CalendarItem item) {
        int projectId = ProjectDeadlineItemMapper.projectIdOf(item);
        if (projectId <= 0) {
            CalendarItemSheet.show(getChildFragmentManager(), item);
            return;
        }
        Bundle args = new Bundle();
        args.putInt("projectId", projectId);
        Navigation.findNavController(requireActivity(), R.id.nav_host_fragment_activity_main)
                .navigate(R.id.action_global_project_detail, args);
    }

    private void onDaySelected(LocalDate date) {
        if (date.equals(selectedDate)) return;
        LocalDate previous = selectedDate;
        selectedDate = date;
        dayBinder.setSelectedDate(date);
        binding.monthCalendarView.notifyDateChanged(previous);
        binding.monthCalendarView.notifyDateChanged(date);
        refreshDayDetail();
    }

    private void updateRangeForMonth(YearMonth month) {
        long start = month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long end = month.atEndOfMonth().atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        viewModel.setRange(start, end);
    }

    private void observeItems() {
        viewModel.getItems().observe(getViewLifecycleOwner(), items -> {
            if (binding == null) return;
            currentItemsByDate = DayPlan.groupByDate(items, ZoneId.systemDefault());
            dayBinder.setItemsByDate(currentItemsByDate);
            binding.monthCalendarView.notifyCalendarChanged();
            refreshDayDetail();
        });
        viewModel.getFocusMinutes().observe(getViewLifecycleOwner(), minutes -> {
            if (binding == null) return;
            currentFocusMinutes = minutes != null ? minutes : Collections.emptyMap();
            dayBinder.setFocusMinutesByDate(currentFocusMinutes);
            binding.monthCalendarView.notifyCalendarChanged();
            refreshDayDetail();
        });
    }

    private void refreshDayDetail() {
        if (binding == null) return;
        String weekday = CalendarTitleFormatter.capitalize(
                selectedDate.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.getDefault()));
        binding.dayDetailTitle.setText(getString(R.string.calendar_agenda_title,
                weekday, selectedDate.getDayOfMonth()));
        List<CalendarItem> dayItems = currentItemsByDate.get(selectedDate);
        boolean empty = dayItems == null || dayItems.isEmpty();
        // Los eventos de dia completo salen en la franja pero no cuentan en "N cosas" ni en minutos.
        List<CalendarItem> countable = empty ? Collections.emptyList() : DayPlan.countable(dayItems);
        String summary;
        if (countable.isEmpty()) {
            summary = getString(R.string.calendar_agenda_summary_none);
        } else {
            long planned = DayPlan.plannedMinutes(dayItems, selectedDate, ZoneId.systemDefault());
            String count = getResources().getQuantityString(R.plurals.calendar_agenda_count,
                    countable.size(), countable.size());
            summary = planned > 0
                    ? getString(R.string.calendar_agenda_summary, count,
                            DayDetailAdapter.formatDuration(requireContext(), planned))
                    : count;
        }
        // Con la capa de enfoque encendida, el resumen añade los minutos de enfoque del día.
        Integer focus = currentFocusMinutes.get(selectedDate);
        if (viewModel.isFocusLayerVisible() && focus != null && focus > 0) {
            summary = getString(R.string.calendar_agenda_focus, summary,
                    DayDetailAdapter.formatDuration(requireContext(), focus));
        }
        binding.dayDetailSubtitle.setText(summary);
        dayDetailAdapter.submitList(empty ? Collections.emptyList() : dayItems);
        binding.dayDetailEmptyText.setMessage(getString(currentItemsByDate.isEmpty()
                ? R.string.calendar_first_hint : R.string.no_events_today));
        binding.dayDetailEmptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void launchAddEvent(@Nullable LocalDate preselectedDate) {
        Intent intent = new Intent(getActivity(), AddEventActivity.class);
        intent.putExtra("entry", AddEventActivity.TYPE_TASK);
        if (preselectedDate != null) {
            long millis = preselectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            intent.putExtra(AddEventActivity.EXTRA_PRESELECTED_DATE_MILLIS, millis);
        }
        addEventLauncher.launch(intent);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onClick(View view) {
        if (view.getId() == R.id.calendarAddEventButton) {
            // El FAB crea en el día seleccionado (spec frontend-structure-cleanup): sustituye al
            // botón "Add for this day". Sin tocar nada, el seleccionado es hoy.
            launchAddEvent(selectedDate);
        }
    }

    private void switchToWeek() {
        NavController navController = Navigation.findNavController(getActivity(), R.id.nav_host_fragment_activity_main);
        navController.navigate(R.id.action_navigation_calendar_month_to_navigation_calendar_week);
    }
}
