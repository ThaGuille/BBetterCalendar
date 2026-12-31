package com.example.bbettercalendar.ui.progress;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.databinding.FragmentProgressBinding;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.popups.FocusStreakPopup;
import com.example.bbettercalendar.stats.ConsistencyCalculator;
import com.example.bbettercalendar.ui.common.chart.ChartFormatter;
import com.example.bbettercalendar.ui.common.chart.SparkBarsView;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.common.share.ShareCardRenderer;
import com.example.bbettercalendar.ui.common.widget.PeriodNavigatorView;
import com.example.bbettercalendar.ui.common.widget.ProgressRowView;
import com.example.bbettercalendar.ui.common.widget.StatTileView;
import com.example.bbettercalendar.ui.common.widget.WidgetTone;
import com.example.bbettercalendar.ui.common.widget.ProjectAccents;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class ProgressFragment extends Fragment {

    private FragmentProgressBinding binding;
    private ProgressViewModel viewModel;
    private final ShareCardRenderer shareRenderer = new ShareCardRenderer();

    // u7: valores que se muestran, para que Motion.countUp parta del anterior al cambiar de periodo.
    private long shownFocusMinutes;
    private long shownSessions;
    private long shownTasks;

    // u15: transiciones de pantalla (ScreenTransitions: fundido entre pestañas, eje Z/X, contenedor).
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
    }

    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(this).get(ProgressViewModel.class);
        binding = FragmentProgressBinding.inflate(inflater, container, false);

        setupHeader();
        setupNavigator();

        shownFocusMinutes = 0;
        shownSessions = 0;
        shownTasks = 0;
        // Esqueleto hasta que llega ProgressOverview.
        binding.progressSummarySkeleton.show();

        View root = binding.getRoot();

        viewModel.getSelectedRange().observe(getViewLifecycleOwner(), this::renderRange);
        viewModel.getProjectRows().observe(getViewLifecycleOwner(), this::renderProjectRows);
        viewModel.getOverview().observe(getViewLifecycleOwner(), this::renderOverview);

        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Al volver de Ajustes con el acceso de uso recién concedido no hay callback: rearma los avisos.
        if (viewModel != null) viewModel.armUsageLimitMonitor();
    }

    // --- cabecera y navegador (u17) ---

    private void setupHeader() {
        // La racha ya no está en Inicio: su ventana se abre desde Constancia.
        binding.progressConsistencyRow.setOnClickListener(v -> {
            if (getParentFragmentManager().findFragmentByTag(FocusStreakPopup.POPUP_TAG) == null) {
                new FocusStreakPopup().show(getParentFragmentManager(), FocusStreakPopup.POPUP_TAG);
            }
        });
        binding.progressSeeAll.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.navigation_all_progress));
        // F0-u5: tarjeta-imagen del periodo + ACTION_SEND solo con texto (Q-06, sin enlace).
        shareRenderer.attach(this, binding.progressShareButton);
        binding.progressShareButton.setOnClickListener(v -> {
            ShareCardRenderer.Card card = buildShareCard();
            if (card != null) {
                shareRenderer.share(requireActivity(), card);
            }
        });
    }

    /** Total de enfoque y constancia del periodo seleccionado; null mientras carga. */
    private ShareCardRenderer.Card buildShareCard() {
        ProgressOverview o = viewModel.getOverview().getValue();
        TimeRange range = viewModel.getSelectedRange().getValue();
        if (o == null || range == null) return null;
        String label = range.label(requireContext());
        String focus = FormatHelper.formatDuration(o.focusMinutes * 60_000L);
        ConsistencyCalculator.Result c = o.consistency;
        String constancy = c == null || c.countedDays == 0
                ? getString(R.string.progress_consistency_none)
                : getResources().getQuantityString(R.plurals.progress_consistency_value,
                        c.countedDays, c.activeDays, c.countedDays);
        return new ShareCardRenderer.Card(
                label,
                focus,
                getString(R.string.share_progress_hero_sub),
                constancy,
                getString(R.string.share_progress_stat_label),
                null, null,
                getString(R.string.share_progress_text, label, focus),
                "bbetter-progress-card.png");
    }

    private void setupNavigator() {
        // Week / Month / Year. DAY solo se elige en All progress (carrusel).
        binding.progressGranularity.setItems(
                getString(R.string.progress_granularity_week),
                getString(R.string.progress_granularity_month),
                getString(R.string.progress_granularity_year));
        binding.progressGranularity.setOnSegmentSelectedListener((view, index) ->
                viewModel.setGranularity(index == 1 ? Granularity.MONTH
                        : index == 2 ? Granularity.YEAR : Granularity.WEEK));
        binding.progressPeriodNavigator.setOnPeriodNavigateListener(
                new PeriodNavigatorView.OnPeriodNavigateListener() {
                    @Override
                    public void onPrevious(@NonNull PeriodNavigatorView view) {
                        viewModel.stepBack();
                    }

                    @Override
                    public void onNext(@NonNull PeriodNavigatorView view) {
                        viewModel.stepForward();
                    }
                });
    }

    private void renderRange(TimeRange range) {
        if (binding == null) return;
        binding.progressPeriodNavigator.setTitle(range.label(requireContext()));
        binding.progressPeriodNavigator.setSubtitle(range.subtitle(requireContext()));
        binding.progressPeriodNavigator.setNextEnabled(range.canStepForward(LocalDate.now()));

        binding.progressGranularity.setSelectedIndex(range.granularity == Granularity.MONTH ? 1
                : range.granularity == Granularity.YEAR ? 2 : 0);
        binding.progressProjectsTitle.setText(range.granularity == Granularity.MONTH
                ? R.string.progress_projects_month
                : range.granularity == Granularity.YEAR
                ? R.string.progress_projects_year : R.string.progress_projects_week);
    }

    // --- tarjeta resumen (u7) ---

    private void renderOverview(ProgressOverview o) {
        if (binding == null || o == null) return;
        TimeRange range = viewModel.getSelectedRange().getValue();
        Granularity g = range == null ? Granularity.WEEK : range.granularity;

        boolean firstData = binding.progressSummaryContent.getVisibility() != View.VISIBLE;
        if (firstData) {
            binding.progressSummarySkeleton.hide();
            binding.progressSummaryContent.setVisibility(View.VISIBLE);
        }

        StatTileView focusTile = binding.progressSummaryFocus;
        ChartFormatter minutes = ChartFormatter.MINUTES;
        Motion.countUp(focusTile.getValueView(), shownFocusMinutes, o.focusMinutes,
                v -> minutes.format(v));
        shownFocusMinutes = o.focusMinutes;
        if (o.hasFocusDelta) {
            long pct = Math.round(Math.abs(o.focusDeltaPercent));
            StatTileView.Trend trend = o.focusDeltaPercent > 0 ? StatTileView.Trend.UP
                    : o.focusDeltaPercent < 0 ? StatTileView.Trend.DOWN : StatTileView.Trend.NONE;
            focusTile.setDelta(getString(R.string.progress_summary_delta, (int) pct), trend,
                    o.focusDeltaPercent >= 0 ? WidgetTone.PRIMARY : WidgetTone.MUTED);
        } else {
            focusTile.clearDelta();
        }
        // Sin datos del periodo anterior no hay comparación: ni delta ni "vs. semana anterior".
        focusTile.setSub(!o.hasFocusDelta ? null
                : getString(g == Granularity.MONTH ? R.string.progress_summary_vs_month
                : g == Granularity.YEAR ? R.string.progress_summary_vs_year
                : g == Granularity.DAY ? R.string.progress_summary_vs_day
                : R.string.progress_summary_vs_week));

        binding.progressSparkBars.setData(new SparkBarsView.Data(o.sparkValues, o.sparkLabels,
                o.sparkHighlight, ChartFormatter.MINUTES));

        StatTileView sessionsTile = binding.progressSummarySessions;
        Motion.countUp(sessionsTile.getValueView(), shownSessions, o.sessions, String::valueOf);
        shownSessions = o.sessions;
        sessionsTile.setSub(o.sessions > 0
                ? getString(R.string.progress_summary_sessions_avg, o.avgSessionMinutes)
                : getString(R.string.progress_summary_sessions_none));

        StatTileView tasksTile = binding.progressSummaryTasks;
        Motion.countUp(tasksTile.getValueView(), shownTasks, o.tasksDone, String::valueOf);
        shownTasks = o.tasksDone;
        int d = o.tasksDoneDelta;
        tasksTile.setSub(!o.hasTasksDelta ? null
                : d > 0 ? getString(R.string.progress_summary_tasks_more, d)
                : d < 0 ? getString(R.string.progress_summary_tasks_less, -d)
                : getString(R.string.progress_summary_tasks_same));

        renderConsistency(o);
        // Sin una sola sesión en este periodo ni en las 24 semanas de la tendencia.
        boolean nothingYet = o.sessions == 0 && o.trendCurrentMinutes == 0 && o.trendDeltaMinutes == 0;
        binding.progressFirstHint.setVisibility(nothingYet ? View.VISIBLE : View.GONE);
    }

    // Pie de constancia (plan racha-semanal-y-constancia): "18/30 días" + delta + tira.
    private void renderConsistency(ProgressOverview o) {
        ConsistencyCalculator.Result c = o.consistency;
        if (c == null) return;
        // 0 días que cuenten (primer día del periodo, aún sin sesión): un guion, no "0/0".
        binding.progressConsistencyValue.setText(c.countedDays == 0
                ? getString(R.string.progress_consistency_none)
                : getResources().getQuantityString(R.plurals.progress_consistency_value,
                        c.countedDays, c.activeDays, c.countedDays));
        binding.progressConsistencyStrip.setCells(c.cells);

        TextView delta = binding.progressConsistencyDelta;
        if (o.hasConsistencyDelta) {
            delta.setVisibility(View.VISIBLE);
            delta.setText(getString(R.string.progress_consistency_delta, o.consistencyDelta));
            delta.setTextColor(ContextCompat.getColor(requireContext(), o.consistencyDelta > 0
                    ? R.color.bb_primary_bright : R.color.bb_on_surface_muted));
            binding.progressConsistencyRow.setContentDescription(getString(
                    R.string.progress_consistency_desc_delta, c.activeDays, c.countedDays,
                    o.consistencyDelta));
        } else {
            delta.setVisibility(View.GONE);
            binding.progressConsistencyRow.setContentDescription(getString(
                    R.string.progress_consistency_desc, c.activeDays, c.countedDays));
        }
    }

    // --- "Projects this week" (minutos por proyecto del rango; barra = parte del total) ---

    private void renderProjectRows(List<ProjectProgressRow> rows) {
        if (binding == null) return;
        binding.progressProjectsRows.removeAllViews();
        long total = 0;
        List<ProjectProgressRow> shown = new ArrayList<>();
        if (rows != null) {
            for (ProjectProgressRow r : rows) {
                if (r.minutesInRange > 0) {
                    shown.add(r);
                    total += r.minutesInRange;
                }
            }
        }
        binding.progressProjectsCard.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        if (shown.isEmpty()) return;
        java.util.Collections.sort(shown, (a, b) -> Integer.compare(b.minutesInRange, a.minutesInRange));

        binding.progressProjectsLogged.setText(getString(R.string.progress_projects_logged,
                FormatHelper.formatDuration(total * 60_000L)));
        int gap = getResources().getDimensionPixelSize(R.dimen.spacing_card_gap);
        for (int i = 0; i < shown.size(); i++) {
            ProjectProgressRow r = shown.get(i);
            ProgressRowView row = new ProgressRowView(requireContext());
            row.setTitle(r.name);
            row.setValue(FormatHelper.formatDuration(r.minutesInRange * 60_000L));
            row.setProgress((int) Math.round(100.0 * r.minutesInRange / total));
            row.setIndicatorColorRes(ProjectAccents.colorResFor(r.colorIndex));
            row.setOnClickListener(v -> openProjectDetail(r));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = gap;
            binding.progressProjectsRows.addView(row, lp);
        }
    }

    private void openProjectDetail(ProjectProgressRow row) {
        Bundle args = new Bundle();
        args.putInt("projectId", row.projectId);
        NavHostFragment.findNavController(this)
                .navigate(R.id.action_global_project_detail, args);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
