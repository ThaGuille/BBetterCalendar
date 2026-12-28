package com.example.bbettercalendar.ui.blocking;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.annotation.StringRes;
import android.content.ActivityNotFoundException;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.blocking.AccessibilityAccess;
import com.example.bbettercalendar.blocking.AccessibilityConsent;
import com.example.bbettercalendar.blocking.AccessibilityDisclosureDialog;
import com.example.bbettercalendar.blocking.BlockingSettings;
import com.example.bbettercalendar.databinding.FragmentBlockingBinding;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.limits.RuleDraft;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.ui.blocking.sheet.CoverPhraseSheet;
import com.example.bbettercalendar.ui.blocking.sheet.RuleSheet;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.progress.UsageDisclosureDialog;
import com.example.bbettercalendar.ui.progress.apppicker.AppPickerActivity;
import com.example.bbettercalendar.ui.screentime.AppDetailFragment;
import com.example.bbettercalendar.usage.UsageAccess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Pestaña «Bloqueo»: el límite de todo el móvil, las apps con su uso (con límite y sin él) y el escudo de
 * enfoque. Las reglas se editan en la propia fila y se guardan solas; crear una para varias apps o cambiar
 * días y horario va en {@link RuleSheet}. Tocar una app abre su detalle.
 */
@AndroidEntryPoint
public class BlockingFragment extends Fragment
        implements AccessibilityDisclosureDialog.OnConsentGrantedListener, BlockingAppRowView.Listener {

    /** SavedStateHandle de esta entrada: abre el editor de ese paquete al volver del detalle. */
    public static final String RESULT_OPEN_TARGET = "blocking_open_target";

    private static final String DISCLOSURE_TAG = "accessibility_disclosure";
    private static final String USAGE_DISCLOSURE_TAG = "usage_disclosure";
    private static final long TICK_MILLIS = 60_000L;
    /** Apps sin límite que se ven sin pulsar «Ver N apps más»: primer día y cuando ya hay reglas. */
    private static final int OTHERS_FIRST_DAY = 5;
    private static final int OTHERS_WITH_RULES = 3;
    private static final String STATE_ALL_APPS = "all_apps";

    @Inject AccessibilityConsent accessibilityConsent;
    @Inject PermissionGate permissionGate;

    private BlockingViewModel viewModel;
    private FocusSessionViewModel session;
    private FragmentBlockingBinding binding;
    private BlockingTexts texts;
    private final Map<String, BlockingAppRowView> rows = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            viewModel.refresh();
            handler.postDelayed(this, TICK_MILLIS);
        }
    };

    private boolean bindingSwitches;
    private boolean pendingShield;
    private boolean allApps;
    @Nullable private String lastOpen;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
        allApps = savedInstanceState != null && savedInstanceState.getBoolean(STATE_ALL_APPS);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull android.view.LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentBlockingBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(BlockingViewModel.class);
        session = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        texts = new BlockingTexts(requireContext());
        lastOpen = viewModel.openTarget();

        // Los interruptores van con saveEnabled=false: si la vista los restaurara, pasaría por un toque.
        binding.blockingPhoneSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            HapticFeedback.lightTap(b);
            BlockingState s = viewModel.getState().getValue();
            if (!checked && s != null && s.phone.isPaused()) {
                bindingSwitches = true;
                b.setChecked(true); // sigue encendida hasta que se confirme
                bindingSwitches = false;
                confirmEndPause(s.phone, R.string.blocking_end_pause_turn_off,
                        () -> viewModel.setPhoneEnabled(false));
                return;
            }
            viewModel.setPhoneEnabled(checked);
            if (checked) {
                permissionGate.want(AskReason.LIMIT); // sale después de los permisos del límite, si faltan
                askForPermissions();
            }
        });
        binding.blockingPhoneEdit.setOnClickListener(v -> viewModel.toggle(RuleSpec.PHONE));
        binding.blockingPhoneLimits.setListener(draft -> viewModel.editLimits(RuleSpec.PHONE, draft));
        binding.blockingPhoneMore.setOnClickListener(v -> onMoreOptions(RuleSpec.PHONE));
        binding.blockingAllowed.setOnClickListener(v ->
                startActivity(AppPickerActivity.allowlistIntent(requireContext())));
        binding.blockingAdd.setOnClickListener(v -> showSheet(RuleSheet.create()));
        binding.blockingOthersToggle.setOnClickListener(v -> {
            allApps = !allApps;
            render(viewModel.getState().getValue());
        });
        binding.blockingShieldSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            HapticFeedback.lightTap(b);
            onShieldToggled(checked);
        });
        binding.blockingPhrase.setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag(CoverPhraseSheet.TAG) != null
                    || getChildFragmentManager().isStateSaved()) return;
            new CoverPhraseSheet().show(getChildFragmentManager(), CoverPhraseSheet.TAG);
        });
        binding.blockingPermissionAction.setOnClickListener(v -> askForPermissions());

        viewModel.getState().observe(getViewLifecycleOwner(), this::render);
        accessibilityConsent.focusAccepted().observe(getViewLifecycleOwner(), accepted -> renderShield());
        viewModel.getAllowedCount().observe(getViewLifecycleOwner(), n ->
                binding.blockingAllowedCount.setText(getResources().getQuantityString(
                        R.plurals.blocking_apps_count, n, n)));

        NavBackStackEntry entry = NavHostFragment.findNavController(this).getCurrentBackStackEntry();
        if (entry != null) {
            SavedStateHandle handle = entry.getSavedStateHandle();
            handle.<String>getLiveData(RESULT_OPEN_TARGET).observe(getViewLifecycleOwner(), target -> {
                if (target == null) return;
                handle.set(RESULT_OPEN_TARGET, null);
                // «Poner límite» en el detalle de una app sin regla: igual que «Limitar» aquí.
                if (viewModel.getState().getValue() != null && viewModel.currentRule(target) == null) {
                    onLimit(target);
                } else {
                    viewModel.open(target);
                }
                binding.getRoot().post(() -> scrollTo(target));
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // Al volver de Ajustes, del selector o del detalle no hay aviso: se relee todo, y cada minuto.
        handler.removeCallbacks(tick);
        tick.run();
        renderShield();
        renderPhrase();
        renderPermission();
        accessibilityConsent.renewIfOutdated(this, DISCLOSURE_TAG);
    }

    @Override
    public void onPause() {
        handler.removeCallbacks(tick);
        viewModel.flush();
        super.onPause();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ALL_APPS, allApps);
    }

    @Override
    public void onDestroyView() {
        rows.clear();
        binding = null;
        super.onDestroyView();
    }

    // ---------------------------------------------------------------- pintado

    private void render(@Nullable BlockingState s) {
        if (s == null || binding == null) return;
        String open = viewModel.openTarget();
        if (!java.util.Objects.equals(open, lastOpen) && Motion.enabled(requireContext())
                && binding.getRoot().isLaidOut()) {
            TransitionManager.beginDelayedTransition(binding.blockingContent, new AutoTransition()
                    .setDuration(Motion.duration(requireContext(), R.integer.bb_motion_slide)));
        }
        lastOpen = open;
        renderPhone(s, RuleSpec.PHONE.equals(open));
        renderApps(s, open);
        renderPermission();
    }

    private void renderPhone(BlockingState s, boolean open) {
        BlockingState.Row phone = s.phone;
        boolean on = phone.isEnabled();
        binding.blockingPhoneCard.setBackgroundResource(on ? R.drawable.bg_blocking_scope_on
                : R.drawable.bg_card);
        ImageViewCompat.setImageTintList(binding.blockingPhoneIcon, ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), on ? R.color.bb_primary_bright
                        : R.color.bb_on_surface_muted)));
        binding.blockingPhoneSubtitle.setText(!on ? getString(R.string.blocking_phone_off)
                : !phone.isPaused() ? getString(R.string.blocking_phone_on)
                : texts.until(phone.pausedUntilMillis, R.string.blocking_phone_paused_until,
                R.string.blocking_phone_paused_tomorrow));
        binding.blockingPhoneSubtitle.setTextColor(ContextCompat.getColor(requireContext(),
                on && phone.isPaused() ? R.color.bb_danger : R.color.bb_on_surface_muted));
        bindingSwitches = true;
        binding.blockingPhoneSwitch.setChecked(on);
        bindingSwitches = false;
        BlockingAppRowView.bindLines(binding.blockingPhoneLines, phone.lines, texts, true);
        binding.blockingPhoneNote.setVisibility(on || !s.usageAccess ? View.GONE : View.VISIBLE);
        binding.blockingPhoneNote.setText(getString(R.string.blocking_phone_would_note,
                texts.duration(phone.todayMinutes)));
        binding.blockingPhoneEditor.setVisibility(open ? View.VISIBLE : View.GONE);
        binding.blockingPhoneEditLabel.setText(open ? R.string.blocking_close : R.string.blocking_edit);
        if (open) binding.blockingPhoneLimits.bind(RuleDraft.of(phone.rule));
    }

    private void renderApps(BlockingState s, @Nullable String open) {
        boolean firstDay = s.limited.isEmpty();
        binding.blockingFirstHint.setVisibility(firstDay && !s.phone.isEnabled() ? View.VISIBLE : View.GONE);
        place(binding.blockingLimited, s.limited, s.usageAccess, open);

        int visible = firstDay ? OTHERS_FIRST_DAY : OTHERS_WITH_RULES;
        int hidden = Math.max(0, s.others.size() - visible);
        List<BlockingState.Row> others = allApps || hidden == 0 ? s.others : s.others.subList(0, visible);
        place(binding.blockingOthers, others, s.usageAccess, null);

        binding.blockingOthersTitle.setVisibility(!s.others.isEmpty() || firstDay ? View.VISIBLE : View.GONE);
        binding.blockingOthersTitle.setText(s.others.isEmpty()
                ? s.usageAccess ? R.string.blocking_no_usage : R.string.blocking_perm_usage_desc
                : firstDay ? R.string.blocking_most_used_today : R.string.blocking_other_apps);
        binding.blockingOthersToggle.setVisibility(hidden > 0 ? View.VISIBLE : View.GONE);
        binding.blockingOthersToggle.setText(allApps ? getString(R.string.blocking_show_less)
                : getResources().getQuantityString(R.plurals.blocking_show_more, hidden, hidden));
    }

    // Deja en el contenedor justo las filas pedidas, en orden, reutilizando la vista de cada app: así un
    // toque repetido en el editor no pierde el botón que se está pulsando.
    private void place(LinearLayout parent, List<BlockingState.Row> wanted, boolean usageAccess,
                       @Nullable String open) {
        List<View> order = new ArrayList<>();
        for (BlockingState.Row row : wanted) {
            BlockingAppRowView view = rows.get(row.target);
            if (view == null) {
                view = new BlockingAppRowView(requireContext(), this);
                rows.put(row.target, view);
            }
            view.bind(row, viewModel.iconOf(row.target), usageAccess, row.target.equals(open));
            order.add(view);
        }
        boolean same = parent.getChildCount() == Math.max(0, order.size() * 2 - 1);
        for (int i = 0; same && i < order.size(); i++) same = parent.getChildAt(i * 2) == order.get(i);
        if (same) return;
        parent.removeAllViews();
        int gap = getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        for (int i = 0; i < order.size(); i++) {
            View view = order.get(i);
            if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
            if (i > 0) {
                View divider = new View(requireContext());
                divider.setBackgroundResource(R.color.bb_divider);
                parent.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        getResources().getDimensionPixelSize(R.dimen.blocking_dash_stroke)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = gap;
            lp.bottomMargin = gap;
            parent.addView(view, lp);
        }
    }

    private void scrollTo(String target) {
        View row = rows.get(target);
        if (binding == null || row == null || !row.isAttachedToWindow()) return;
        android.graphics.Rect r = new android.graphics.Rect();
        row.getDrawingRect(r);
        binding.blockingScroll.offsetDescendantRectToMyCoords(row, r);
        binding.blockingScroll.smoothScrollTo(0, Math.max(0, r.top));
    }

    // ---------------------------------------------------------------- filas

    @Override
    public void onOpenDetail(String target) {
        Bundle args = new Bundle();
        args.putString(AppDetailFragment.ARG_PACKAGE_NAME, target);
        NavHostFragment.findNavController(this).navigate(R.id.navigation_app_detail, args);
    }

    @Override
    public void onToggle(String target) {
        viewModel.toggle(target);
    }

    @Override
    public void onLimit(String target) {
        HapticFeedback.confirm(binding.getRoot());
        viewModel.limit(target);
        permissionGate.want(AskReason.LIMIT); // sale después de los permisos del límite, si faltan
        askForPermissions();
    }

    @Override
    public void onLimitsChanged(String target, RuleDraft draft) {
        viewModel.editLimits(target, draft);
    }

    @Override
    public void onMoreOptions(String target) {
        viewModel.flush();
        showSheet(RuleSheet.edit(target));
    }

    @Override
    public void onRemoveRule(String target) {
        BlockingState s = viewModel.getState().getValue();
        BlockingState.Row row = s == null ? null : s.rowOf(target);
        if (row != null && row.isPaused()) {
            confirmEndPause(row, R.string.blocking_remove_rule, () -> viewModel.removeRule(target));
        } else {
            viewModel.removeRule(target);
        }
    }

    // Quitar (o apagar) una regla en pausa la termina ya: se avisa antes. Que se cortó queda en limit_pause.
    private void confirmEndPause(BlockingState.Row row, @StringRes int confirm, Runnable end) {
        boolean phone = RuleSpec.PHONE.equals(row.target);
        String until = texts.until(row.pausedUntilMillis, R.string.blocking_state_until,
                R.string.blocking_state_until_tomorrow);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(phone ? getString(R.string.blocking_end_pause_title_phone, until)
                        : getString(R.string.blocking_end_pause_title, row.label, until))
                .setMessage(phone ? R.string.blocking_end_pause_body_phone : R.string.blocking_end_pause_body)
                .setPositiveButton(R.string.blocking_end_pause_keep, null)
                .setNegativeButton(confirm, (dialog, which) -> end.run())
                .show();
    }

    private void showSheet(RuleSheet sheet) {
        if (getChildFragmentManager().findFragmentByTag(RuleSheet.TAG) != null
                || getChildFragmentManager().isStateSaved()) return;
        sheet.show(getChildFragmentManager(), RuleSheet.TAG);
    }

    /** La hoja ha creado o cambiado reglas. */
    public void onRulesSaved() {
        askForPermissions();
    }

    // ---------------------------------------------------------------- permisos

    // Sin acceso al uso no se cuenta; sin accesibilidad no se pausa. La tarjeta solo sale cuando hay algo
    // que contar o pausar: el primer día, sin reglas, basta con el acceso al uso.
    private void renderPermission() {
        if (binding == null) return;
        BlockingState s = viewModel.getState().getValue();
        boolean usage = s != null ? s.usageAccess : UsageAccess.hasUsageAccess(requireContext());
        boolean a11y = AccessibilityAccess.isEnabled(requireContext());
        boolean missingA11y = !a11y && s != null && s.hasActiveRule();
        binding.blockingPermission.setVisibility(!usage || missingA11y ? View.VISIBLE : View.GONE);
        binding.blockingPermissionTitle.setText(!usage ? R.string.blocking_perm_usage_title
                : R.string.blocking_perm_a11y_title);
        binding.blockingPermissionDesc.setText(!usage ? R.string.blocking_perm_usage_desc
                : R.string.blocking_perm_a11y_desc);
    }

    /** Pide lo primero que falte, con su divulgación delante. Con todo concedido no hace nada. */
    private void askForPermissions() {
        pendingShield = false;
        if (!UsageAccess.hasUsageAccess(requireContext())) {
            viewModel.resolveUsageAccessCta(needsDisclosure -> {
                if (!isAdded() || getChildFragmentManager().isStateSaved()) return;
                if (needsDisclosure) {
                    new UsageDisclosureDialog().show(getChildFragmentManager(), USAGE_DISCLOSURE_TAG);
                } else {
                    try {
                        startActivity(UsageAccess.usageAccessSettingsIntent());
                    } catch (ActivityNotFoundException e) {
                        // Algunos dispositivos no exponen la pantalla: la tarjeta sigue avisando.
                    }
                }
            });
        } else if (!AccessibilityAccess.isEnabled(requireContext())) {
            showAccessibilityDisclosure();
        }
    }

    private void showAccessibilityDisclosure() {
        showDisclosure(AccessibilityDisclosureDialog.newInstance());
    }

    private void showDisclosure(AccessibilityDisclosureDialog dialog) {
        if (getChildFragmentManager().isStateSaved()
                || getChildFragmentManager().findFragmentByTag(DISCLOSURE_TAG) != null) return;
        dialog.show(getChildFragmentManager(), DISCLOSURE_TAG);
    }

    // ---------------------------------------------------------------- escudo de enfoque

    // El escudo es la preferencia «cada sesión de Focus arranca con el modo bloqueo total armado»
    // (BlockingSettings). Encenderlo arma también la sesión en curso y exige la accesibilidad.
    private void onShieldToggled(boolean checked) {
        if (!checked) {
            setShield(false);
        } else if (accessibilityConsent.canFocusBlock(requireContext())) {
            setShield(true);
        } else {
            renderShield();
            pendingShield = true;
            showDisclosure(accessibilityConsent.focusDialog(requireContext()));
        }
    }

    private void setShield(boolean on) {
        // Mientras bloquea una concentración no se puede quitar (tampoco desde Focus).
        if (session.setBlockModeArmed(on)) {
            BlockingSettings.setFocusShieldEnabled(requireContext(), on);
        } else {
            Toast.makeText(requireContext(), R.string.focus_block_mode_locked,
                    Toast.LENGTH_SHORT).show();
        }
        renderShield();
    }

    @Override
    public void onAccessibilityConsentGranted() {
        if (pendingShield) setShield(true);
        pendingShield = false;
    }

    /** La frase de la portada: la del usuario o, sin ella, que las pone BBetter. */
    public void renderPhrase() {
        if (binding == null) return;
        String own = BlockingSettings.getCoverPhrase(requireContext());
        binding.blockingPhraseValue.setText(own.isEmpty() ? getString(R.string.blocking_phrase_default) : own);
    }

    private void renderShield() {
        if (binding == null) return;
        bindingSwitches = true;
        // Sin aceptar el texto que cuenta el bloqueo de Focus, el escudo no tapa nada: se ve apagado.
        binding.blockingShieldSwitch.setChecked(BlockingSettings.isFocusShieldEnabled(requireContext())
                && !accessibilityConsent.isFocusRenewalPending(requireContext()));
        bindingSwitches = false;
    }
}
