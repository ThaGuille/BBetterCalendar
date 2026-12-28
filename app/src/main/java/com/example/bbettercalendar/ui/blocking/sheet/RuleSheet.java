package com.example.bbettercalendar.ui.blocking.sheet;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.databinding.SheetLimitRuleBinding;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleDraft;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.ui.blocking.BlockingFragment;
import com.example.bbettercalendar.ui.blocking.BlockingState;
import com.example.bbettercalendar.ui.blocking.BlockingTexts;
import com.example.bbettercalendar.ui.blocking.BlockingViewModel;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.progress.apppicker.AppPickerActivity;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import javax.inject.Inject;

/**
 * Hoja de regla (D-B07): crea una regla para varias apps a la vez o edita la de una app o la del móvil.
 * A diferencia de la fila, aquí nada se guarda hasta pulsar «Guardar». Comparte el ViewModel de la pestaña.
 */
@AndroidEntryPoint
public class RuleSheet extends BottomSheetDialogFragment {

    @Inject PermissionGate permissionGate;

    public static final String TAG = "limit_rule_sheet";
    private static final String ARG_TARGET = "target";
    private static final String STATE = "rule_sheet";

    /** Minutos cada hora de Suave, Equilibrada y Estricta (D-B13). */
    private static final int[] PRESET_MINUTES = {30, 20, 10};
    private static final int[] WARN_MINUTES = {5, 10, 15, 30};
    private static final int APPS_IN_ROW = 4;
    private static final int DAY_MINUTES = 24 * 60;

    private SheetLimitRuleBinding binding;
    private BlockingViewModel viewModel;
    private BlockingTexts texts;

    /** Null al crear; si no, el ámbito cuya regla se edita. */
    @Nullable private String target;
    private final LinkedHashSet<String> picked = new LinkedHashSet<>();
    /** Días, horario, aviso y límites; su target solo cuenta al editar. */
    private RuleSpec rule;
    private RuleDraft draft;
    private boolean expanded;
    private ActivityResultLauncher<android.content.Intent> pickApps;

    /** Regla nueva: se eligen las apps en la hoja. */
    public static RuleSheet create() {
        return new RuleSheet();
    }

    /** Edita la regla de una app o la del móvil ({@link RuleSpec#PHONE}), con las opciones a la vista. */
    public static RuleSheet edit(String target) {
        RuleSheet sheet = new RuleSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TARGET, target);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        target = getArguments() == null ? null : getArguments().getString(ARG_TARGET);
        pickApps = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
            List<String> chosen = result.getData().getStringArrayListExtra(AppPickerActivity.EXTRA_PACKAGES);
            if (chosen == null) return;
            picked.clear();
            picked.addAll(chosen);
            if (binding != null) renderApps();
        });
        Bundle state = savedInstanceState == null ? null : savedInstanceState.getBundle(STATE);
        if (state != null) restore(state);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SheetLimitRuleBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view, InsetsHelper.BOTTOM);
        viewModel = new ViewModelProvider(requireParentFragment()).get(BlockingViewModel.class);
        texts = new BlockingTexts(requireContext());

        binding.ruleSheetTitle.setText(target == null ? R.string.blocking_sheet_new
                : R.string.blocking_sheet_edit);
        binding.ruleSheetSave.setOnClickListener(v -> save());
        binding.ruleSheetPresets.setOnSegmentSelectedListener((v, index) -> {
            draft = RuleDraft.hourly(PRESET_MINUTES[index]);
            renderLimits();
        });
        binding.ruleSheetLimits.setListener(next -> {
            draft = next;
            renderPreset();
        });
        binding.ruleSheetMore.setOnClickListener(v -> {
            expanded = true;
            render();
        });
        binding.ruleSheetChange.setOnClickListener(v -> openPicker());
        binding.ruleSheetHours.setOnClickListener(v -> askHours());
        binding.ruleSheetWarn.setOnClickListener(v -> askWarn());
        buildDays();

        viewModel.getState().observe(getViewLifecycleOwner(), s -> {
            if (s == null) return;
            if (rule == null && !load(s)) return;
            render();
        });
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

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }

    // ---------------------------------------------------------------- estado

    // Primera carga. False (y se cierra) si la regla que se iba a editar ya no existe.
    private boolean load(BlockingState s) {
        if (target == null) {
            draft = RuleDraft.hourly(RuleDraft.APP_HOURLY_MINUTES);
            rule = RuleSpec.of("");
            return true;
        }
        BlockingState.Row row = s.rowOf(target);
        if (row == null || row.rule == null) {
            dismissAllowingStateLoss();
            return false;
        }
        rule = row.rule;
        draft = RuleDraft.of(rule);
        expanded = true;
        return true;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (rule == null) return;
        Bundle b = new Bundle();
        b.putStringArrayList("picked", new ArrayList<>(picked));
        b.putBoolean("expanded", expanded);
        b.putBoolean("enabled", rule.enabled());
        b.putIntArray("rule", new int[]{rule.daysMask(), rule.startMinute(), rule.endMinute(),
                rule.warnBeforeMinutes()});
        int[] limits = new int[draft.size() * 2];
        for (int i = 0; i < draft.size(); i++) {
            limits[i * 2] = draft.get(i).minutes();
            limits[i * 2 + 1] = draft.get(i).periodHours();
        }
        b.putIntArray("limits", limits);
        outState.putBundle(STATE, b);
    }

    private void restore(Bundle b) {
        picked.addAll(b.getStringArrayList("picked"));
        expanded = b.getBoolean("expanded");
        int[] r = b.getIntArray("rule");
        int[] l = b.getIntArray("limits");
        List<LimitSpec> limits = new ArrayList<>();
        for (int i = 0; i + 1 < l.length; i += 2) limits.add(new LimitSpec(l[i], l[i + 1]));
        String scope = target == null ? "" : target;
        rule = new RuleSpec(scope, b.getBoolean("enabled"), limits, r[0], r[1], r[2], r[3]);
        draft = new RuleDraft(RuleSpec.PHONE.equals(scope), limits);
    }

    private void save() {
        List<RuleSpec> rules = new ArrayList<>();
        if (target != null) {
            rules.add(rule.withLimits(draft.limits()));
        } else {
            for (String pkg : picked) {
                rules.add(new RuleSpec(pkg, true, draft.limits(), rule.daysMask(), rule.startMinute(),
                        rule.endMinute(), rule.warnBeforeMinutes()));
            }
        }
        if (rules.isEmpty()) return;
        HapticFeedback.confirm(binding.getRoot());
        viewModel.saveRules(rules);
        permissionGate.want(AskReason.LIMIT); // sale después de los permisos del límite, si faltan
        BlockingFragment host = requireParentFragment() instanceof BlockingFragment
                ? (BlockingFragment) requireParentFragment() : null;
        dismiss();
        if (host != null) host.onRulesSaved();
    }

    // ---------------------------------------------------------------- pintado

    private void render() {
        if (binding == null || rule == null) return;
        renderApps();
        renderLimits();
        binding.ruleSheetMore.setVisibility(expanded ? View.GONE : View.VISIBLE);
        binding.ruleSheetOptions.setVisibility(expanded ? View.VISIBLE : View.GONE);
        for (int i = 0; i < binding.ruleSheetDays.getChildCount(); i++) {
            ((ToggleButton) binding.ruleSheetDays.getChildAt(i)).setChecked(
                    (rule.daysMask() & (1 << i)) != 0);
        }
        binding.ruleSheetHoursValue.setText(isAllDay() ? getString(R.string.blocking_sheet_all_day)
                : getString(R.string.blocking_sheet_hours_range, clock(rule.startMinute()),
                clock(rule.endMinute())));
        binding.ruleSheetWarnValue.setText(texts.duration(rule.warnBeforeMinutes()));
    }

    private void renderLimits() {
        BlockingState s = viewModel.getState().getValue();
        BlockingState.Row row = target == null || s == null ? null : s.rowOf(target);
        binding.ruleSheetLimits.bind(draft, row != null && row.isPaused());
        renderPreset();
    }

    // La plantilla marcada es la que coincide con los límites; si se han tocado, ninguna.
    private void renderPreset() {
        boolean shown = target == null && !expanded;
        binding.ruleSheetPresets.setVisibility(shown ? View.VISIBLE : View.GONE);
        int match = -1;
        if (draft.size() == 1 && draft.get(0).periodHours() == 1) {
            for (int i = 0; i < PRESET_MINUTES.length; i++) {
                if (PRESET_MINUTES[i] == draft.get(0).minutes()) match = i;
            }
        }
        if (match < 0) {
            binding.ruleSheetPresets.clearSelection();
        } else if (binding.ruleSheetPresets.getSelectedIndex() != match) {
            binding.ruleSheetPresets.setSelectedIndex(match);
        }
    }

    private void renderApps() {
        boolean editing = target != null;
        boolean collapsed = editing || expanded || picked.size() > APPS_IN_ROW;
        binding.ruleSheetPicks.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        binding.ruleSheetSummary.setVisibility(collapsed ? View.VISIBLE : View.GONE);
        binding.ruleSheetChange.setVisibility(editing ? View.GONE : View.VISIBLE);
        binding.ruleSheetSave.setEnabled(editing || !picked.isEmpty());
        if (collapsed) {
            renderSummary();
        } else {
            renderPicks();
        }
    }

    private void renderSummary() {
        List<String> shown = new ArrayList<>();
        if (target != null) shown.add(target);
        else shown.addAll(picked);
        binding.ruleSheetSummaryIcons.removeAllViews();
        int size = getResources().getDimensionPixelSize(R.dimen.blocking_icon_small);
        for (int i = 0; i < Math.min(APPS_IN_ROW, shown.size()); i++) {
            ImageView icon = new ImageView(requireContext());
            if (RuleSpec.PHONE.equals(shown.get(i))) icon.setImageResource(R.drawable.ic_smartphone_24);
            else icon.setImageDrawable(viewModel.iconOf(shown.get(i)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginEnd(getResources().getDimensionPixelSize(R.dimen.spacing_sm));
            binding.ruleSheetSummaryIcons.addView(icon, lp);
        }
        binding.ruleSheetSummaryText.setText(shown.size() == 1 ? labelOf(shown.get(0))
                : getResources().getQuantityString(R.plurals.blocking_apps_count, shown.size(),
                shown.size()));
    }

    // Las elegidas desde «Todas» van delante; el resto, las más usadas sin regla.
    private void renderPicks() {
        LinkedHashSet<String> options = new LinkedHashSet<>();
        List<String> top = new ArrayList<>();
        BlockingState s = viewModel.getState().getValue();
        if (s != null) {
            for (BlockingState.Row row : s.others) if (top.size() < APPS_IN_ROW) top.add(row.target);
        }
        for (String pkg : picked) if (!top.contains(pkg)) options.add(pkg);
        // Hueco para las elegidas que no entrarían entre las primeras.
        int room = APPS_IN_ROW - options.size();
        List<String> rest = new ArrayList<>();
        for (String pkg : top) if (picked.contains(pkg)) rest.add(pkg);
        for (String pkg : top) if (!picked.contains(pkg) && rest.size() < room) rest.add(pkg);
        for (String pkg : top) if (rest.contains(pkg)) options.add(pkg);

        binding.ruleSheetPicks.removeAllViews();
        for (String pkg : options) {
            View cell = pickCell(viewModel.iconOf(pkg), labelOf(pkg), picked.contains(pkg));
            cell.setOnClickListener(v -> {
                HapticFeedback.lightTap(v);
                if (!picked.remove(pkg)) picked.add(pkg);
                renderApps();
            });
            binding.ruleSheetPicks.addView(cell);
        }
        View all = pickCell(null, getString(R.string.blocking_sheet_all_apps), false);
        all.setId(R.id.ruleSheetAllApps);
        ImageView icon = all.findViewById(R.id.blockingPickIcon);
        icon.setImageResource(R.drawable.ic_grid_24);
        icon.setBackgroundResource(R.drawable.bg_blocking_icon_tile);
        int inset = getResources().getDimensionPixelSize(R.dimen.spacing_card_gap);
        icon.setPadding(inset, inset, inset, inset);
        all.setOnClickListener(v -> openPicker());
        binding.ruleSheetPicks.addView(all);
    }

    private View pickCell(@Nullable Drawable icon, String name, boolean selected) {
        View cell = getLayoutInflater().inflate(R.layout.view_blocking_pick_app, binding.ruleSheetPicks, false);
        ((ImageView) cell.findViewById(R.id.blockingPickIcon)).setImageDrawable(icon);
        ((TextView) cell.findViewById(R.id.blockingPickName)).setText(name);
        cell.findViewById(R.id.blockingPickRing).setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        cell.findViewById(R.id.blockingPickCheck).setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        cell.setSelected(selected);
        cell.setContentDescription(name);
        return cell;
    }

    private String labelOf(String pkg) {
        if (RuleSpec.PHONE.equals(pkg)) return getString(R.string.blocking_section_phone);
        String label = viewModel.labelOf(pkg);
        return label == null ? pkg : label;
    }

    private void openPicker() {
        ArrayList<String> excluded = new ArrayList<>();
        BlockingState s = viewModel.getState().getValue();
        if (s != null) for (BlockingState.Row row : s.limited) excluded.add(row.target);
        pickApps.launch(AppPickerActivity.pickIntent(requireContext(), new ArrayList<>(picked), excluded));
    }

    // ---------------------------------------------------------------- más opciones

    private void buildDays() {
        String[] initials = getResources().getStringArray(R.array.weekday_initials);
        String[] names = getResources().getStringArray(R.array.weekday_names);
        for (int i = 0; i < 7; i++) {
            ToggleButton day = (ToggleButton) getLayoutInflater().inflate(R.layout.view_blocking_day,
                    binding.ruleSheetDays, false);
            day.setSaveEnabled(false);
            day.setTextOn(initials[i]);
            day.setTextOff(initials[i]);
            day.setText(initials[i]);
            day.setContentDescription(names[i]);
            final int bit = 1 << i;
            day.setOnClickListener(v -> {
                int next = rule.daysMask() ^ bit;
                // Sin ningún día la regla no haría nada: el último no se quita.
                if (next != 0) rule = rule.withSchedule(next, rule.startMinute(), rule.endMinute());
                render();
            });
            binding.ruleSheetDays.addView(day);
        }
    }

    private boolean isAllDay() {
        return rule.startMinute() == 0 && rule.endMinute() == DAY_MINUTES;
    }

    private void askHours() {
        CharSequence[] options = {getString(R.string.blocking_sheet_all_day),
                getString(R.string.blocking_sheet_pick_hours)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.blocking_sheet_hours)
                .setSingleChoiceItems(options, isAllDay() ? 0 : 1, (d, which) -> {
                    d.dismiss();
                    if (which == 0) {
                        rule = rule.withSchedule(rule.daysMask(), 0, DAY_MINUTES);
                        render();
                    } else {
                        askStart();
                    }
                })
                .show();
    }

    private void askStart() {
        askTime(R.string.blocking_sheet_hours_start, isAllDay() ? 9 * 60 : rule.startMinute(), start ->
                askTime(R.string.blocking_sheet_hours_end, isAllDay() ? 17 * 60 : rule.endMinute() % DAY_MINUTES,
                        end -> {
                            // Las 00:00 como final son el final del día.
                            int endMinute = end == 0 ? DAY_MINUTES : end;
                            if (endMinute <= start) {
                                Toast.makeText(requireContext(), R.string.blocking_sheet_hours_error,
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                            rule = rule.withSchedule(rule.daysMask(), start, endMinute);
                            render();
                        }));
    }

    private interface OnMinute {
        void picked(int minuteOfDay);
    }

    private void askTime(int title, int minuteOfDay, OnMinute then) {
        TimePickerDialog dialog = new TimePickerDialog(requireContext(), R.style.Theme_BBetter_PickerDialog,
                (view, hour, minute) -> then.picked(hour * 60 + minute), minuteOfDay / 60, minuteOfDay % 60,
                DateFormat.is24HourFormat(requireContext()));
        dialog.setTitle(title);
        dialog.show();
    }

    private void askWarn() {
        CharSequence[] options = new CharSequence[WARN_MINUTES.length];
        int current = -1;
        for (int i = 0; i < WARN_MINUTES.length; i++) {
            options[i] = texts.duration(WARN_MINUTES[i]);
            if (WARN_MINUTES[i] == rule.warnBeforeMinutes()) current = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.blocking_sheet_warn)
                .setSingleChoiceItems(options, current, (d, which) -> {
                    d.dismiss();
                    rule = rule.withWarnBefore(WARN_MINUTES[which]);
                    render();
                })
                .show();
    }

    private String clock(int minuteOfDay) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, (minuteOfDay / 60) % 24);
        c.set(Calendar.MINUTE, minuteOfDay % 60);
        return DateFormat.getTimeFormat(requireContext()).format(c.getTime());
    }
}
