package com.example.bbettercalendar.ui.screentime;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.ui.blocking.BlockingFragment;
import com.example.bbettercalendar.ui.blocking.BlockingTexts;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.common.chart.ChartFormat;
import com.example.bbettercalendar.ui.common.chart.ChartFormatter;
import com.example.bbettercalendar.ui.common.chart.CompareBarsView;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.common.widget.SegmentedControlView;
import com.example.bbettercalendar.ui.common.widget.StatTileView;
import com.example.bbettercalendar.ui.common.widget.WidgetTone;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Per-app detail ({@code navigation_app_detail}): header (icon, name, category), Week / Month,
 * "today" + daily average (with the change), {@link CompareBarsView} of 7 / 30 days with the daily limit
 * line (mejora-visual u9) and the app's limits, read only: the card goes to the Blocking tab, the only
 * place where they are edited. No bottom nav (MainActivity hides it).
 */
@AndroidEntryPoint
public class AppDetailFragment extends Fragment implements InsetsHelper.OwnsBottomInset {

    /** Nav argument (mobile_navigation.xml): package of the app whose detail is shown. */
    public static final String ARG_PACKAGE_NAME = "packageName";

    private AppDetailViewModel viewModel;
    private String packageName;
    private String appLabel;

    private StatTileView tileToday;
    private StatTileView tileAvg;
    private TextView chartTitle;
    private CompareBarsView chart;
    private TextView limitsValue;
    private TextView limitsAction;
    private SegmentedControlView period;
    private BlockingTexts limitTexts;

    public AppDetailFragment() {
        super(R.layout.fragment_app_detail);
    }

    // u15: transiciones de pantalla (ScreenTransitions: fundido entre pestañas, eje Z/X, contenedor).
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view.findViewById(R.id.appDetailScroll), InsetsHelper.BOTTOM);
        packageName = getArguments() != null ? getArguments().getString(ARG_PACKAGE_NAME) : null;
        if (packageName == null) {
            NavHostFragment.findNavController(this).navigateUp();
            return;
        }
        viewModel = new ViewModelProvider(this).get(AppDetailViewModel.class);

        view.findViewById(R.id.appDetailBack).setOnClickListener(v -> navigateBack());
        bindHeader(view);

        tileToday = view.findViewById(R.id.appDetailTileToday);
        tileAvg = view.findViewById(R.id.appDetailTileAvg);
        chartTitle = view.findViewById(R.id.appDetailChartTitle);
        chart = view.findViewById(R.id.appDetailChart);
        limitsValue = view.findViewById(R.id.appDetailLimitsValue);
        limitsAction = view.findViewById(R.id.appDetailLimitsAction);
        limitTexts = new BlockingTexts(requireContext());
        period = view.findViewById(R.id.appDetailPeriod);
        view.findViewById(R.id.appDetailLimits).setOnClickListener(v -> editLimits());

        period.setOnSegmentSelectedListener((v, index) -> viewModel.setMonth(index == 1));
        period.setSelectedIndex(viewModel.isMonth() ? 1 : 0);

        viewModel.getState().observe(getViewLifecycleOwner(), this::render);
        viewModel.setPackage(packageName);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Al volver de Ajustes (acceso de uso) no hay callback: re-leer todo.
        if (viewModel != null) viewModel.refresh();
    }

    private void navigateBack() {
        if (!NavHostFragment.findNavController(this).navigateUp()) {
            requireActivity().getOnBackPressedDispatcher().onBackPressed();
        }
    }

    // ---------------------------------------------------------------- header

    private void bindHeader(View root) {
        PackageManager pm = requireContext().getPackageManager();
        ImageView icon = root.findViewById(R.id.appDetailIcon);
        TextView name = root.findViewById(R.id.appDetailName);
        TextView subtitle = root.findViewById(R.id.appDetailSubtitle);

        appLabel = packageName;
        CharSequence category = null;
        Drawable drawable = null;
        try {
            ApplicationInfo ai = pm.getApplicationInfo(packageName, 0);
            CharSequence label = pm.getApplicationLabel(ai);
            if (label != null) appLabel = label.toString();
            drawable = pm.getApplicationIcon(ai);
            // La categoria solo existe desde API 26; antes (o sin declarar) se oculta.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && ai.category != ApplicationInfo.CATEGORY_UNDEFINED) {
                category = ApplicationInfo.getCategoryTitle(requireContext(), ai.category);
            }
        } catch (PackageManager.NameNotFoundException e) {
            // App desinstalada: se muestra el paquete y un icono neutro.
        }
        name.setText(appLabel);
        if (drawable != null) {
            icon.setImageDrawable(drawable);
        } else {
            icon.setImageResource(R.drawable.ic_shield_24);
            icon.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.bb_on_surface_muted)));
        }
        // El estado (Limited / No limit) lo completa render(); aqui solo la categoria.
        subtitle.setText(category != null ? category : "");
        subtitle.setTag(category);
    }

    private void renderSubtitle(boolean hasLimit) {
        View root = getView();
        if (root == null) return;
        TextView subtitle = root.findViewById(R.id.appDetailSubtitle);
        CharSequence category = (CharSequence) subtitle.getTag();
        String status = getString(hasLimit ? R.string.app_detail_status_limited
                : R.string.app_detail_status_no_limit);
        subtitle.setText(category != null && category.length() > 0
                ? getString(R.string.app_detail_subtitle_join, category, status) : status);
    }

    // ---------------------------------------------------------------- render

    private void render(@Nullable AppDetailState s) {
        if (s == null || getView() == null) return;
        renderSubtitle(s.isLimited());
        renderTiles(s);
        renderChart(s);
        renderLimits(s);
    }

    private void renderTiles(AppDetailState s) {
        if (!s.usageAccess) {
            tileToday.setValue(getString(R.string.app_detail_value_none), null);
            tileToday.setSub(null);
            tileAvg.setValue(getString(R.string.app_detail_value_none), null);
            tileAvg.clearDelta();
            return;
        }
        setMinutesValue(tileToday, s.todayMillis);
        int dailyLimit = s.dailyLimitMinutes();
        if (dailyLimit > 0) {
            long remaining = dailyLimit * 60_000L - s.todayMillis;
            boolean over = remaining < 0;
            tileToday.setSub(getString(over ? R.string.app_detail_today_over
                    : R.string.app_detail_today_under, formatDuration(Math.abs(remaining))));
            tileToday.setSubTone(over ? WidgetTone.DANGER : WidgetTone.MUTED);
        } else {
            tileToday.setSub(s.isLimited() ? null : getString(R.string.app_detail_today_no_limit));
            tileToday.setSubTone(WidgetTone.MUTED);
        }

        setMinutesValue(tileAvg, s.avgMillis);
        if (s.hasPrevious && s.deltaPercent != 0) {
            boolean down = s.deltaPercent < 0;
            tileAvg.setDelta(getString(R.string.app_detail_delta, Math.abs(s.deltaPercent)),
                    down ? StatTileView.Trend.DOWN : StatTileView.Trend.UP,
                    down ? WidgetTone.PRIMARY : WidgetTone.DANGER);
        } else {
            tileAvg.clearDelta();
        }
    }

    // "42" + "m" bajo la hora; "1h 5" + "m" desde ahi.
    private void setMinutesValue(StatTileView tile, long millis) {
        int minutes = (int) TimeUnit.MILLISECONDS.toMinutes(millis);
        String unit = getString(R.string.app_detail_unit_minutes_short);
        if (minutes < 60) {
            tile.setValue(String.valueOf(minutes), unit);
        } else {
            tile.setValue(getString(R.string.app_detail_value_hours_minutes,
                    minutes / 60, minutes % 60), unit);
        }
    }

    // 7 / 30 dias con la raya del limite (mejora-visual u9); hoy resaltado.
    private void renderChart(AppDetailState s) {
        chartTitle.setText(s.month ? R.string.app_detail_chart_title_month
                : R.string.app_detail_chart_title_week);
        int days = s.dayMillis.length;
        float[] minutes = new float[days];
        for (int i = 0; i < days; i++) {
            minutes[i] = s.dayMillis[i] / 60_000f;
        }
        int dailyLimit = s.dailyLimitMinutes();
        String limitLabel = dailyLimit > 0 ? getString(R.string.app_detail_limit_line,
                ChartFormat.hoursMinutes(dailyLimit)) : null;
        chart.setData(new CompareBarsView.Data(minutes, null, dayLabels(s), days - 1,
                dailyLimit, ChartFormatter.MINUTES,
                getString(R.string.app_detail_chart_series), null, limitLabel));
    }

    // Semana: inicial del dia (M T W ...). Mes: dia del mes cada 5 dias hasta hoy.
    private String[] dayLabels(AppDetailState s) {
        int days = s.dayMillis.length;
        String[] labels = new String[days];
        for (int i = 0; i < days; i++) {
            LocalDate d = s.firstDay.plusDays(i);
            if (s.month) {
                labels[i] = (days - 1 - i) % 5 == 0 ? String.valueOf(d.getDayOfMonth()) : "";
            } else {
                labels[i] = WeekdayLabels.initial(d.getDayOfWeek());
            }
        }
        return labels;
    }

    // Los limites se ven aqui y se cambian en la pestaña Bloqueo, que es el unico editor.
    private void renderLimits(AppDetailState s) {
        boolean has = s.rule != null && !s.rule.limits().isEmpty();
        StringBuilder text = new StringBuilder();
        if (has) {
            for (LimitSpec l : s.rule.limits()) {
                if (text.length() > 0) text.append(" · ");
                text.append(limitTexts.rule(l));
            }
        }
        limitsValue.setText(has ? text : getString(R.string.app_detail_status_no_limit));
        limitsAction.setText(has ? R.string.app_detail_limits_edit : R.string.app_detail_limits_add);
    }

    // Vuelve a la pestaña Bloqueo con el editor de esta app abierto (o le pone el limite por defecto).
    private void editLimits() {
        NavController nav = NavHostFragment.findNavController(this);
        NavBackStackEntry previous = nav.getPreviousBackStackEntry();
        if (previous != null && previous.getDestination().getId() == R.id.navigation_blocking) {
            nav.navigateUp();
        } else {
            nav.navigate(R.id.navigation_blocking);
        }
        NavBackStackEntry blocking = nav.getCurrentBackStackEntry();
        if (blocking != null) {
            blocking.getSavedStateHandle().set(BlockingFragment.RESULT_OPEN_TARGET, packageName);
        }
    }

    // ---------------------------------------------------------------- formatting

    private String formatDuration(long millis) {
        int minutes = (int) TimeUnit.MILLISECONDS.toMinutes(millis);
        if (minutes < 60) return getString(R.string.app_detail_duration_m, minutes);
        if (minutes % 60 == 0) return getString(R.string.app_detail_duration_h, minutes / 60);
        return getString(R.string.app_detail_duration_hm, minutes / 60, minutes % 60);
    }
}
