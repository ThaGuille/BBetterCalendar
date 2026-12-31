package com.example.bbettercalendar.ui.welcome;

import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.calendar.device.DeviceCalendarsSheet;
import com.example.bbettercalendar.welcome.FirstSteps;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.List;

/** La lista «Primeros pasos», al final de Inicio: la pinta y lleva a cada paso. */
public final class FirstStepsCard {

    private final Fragment host;
    private final View card;
    private final FirstStepsViewModel viewModel;
    private final Runnable onShownChanged;

    /** @param onShownChanged la lista ha aparecido o se ha ido ({@link #isShown()}) */
    public FirstStepsCard(@NonNull Fragment host, @NonNull View card, @NonNull Runnable onShownChanged) {
        this.host = host;
        this.card = card;
        this.onShownChanged = onShownChanged;
        viewModel = new ViewModelProvider(host).get(FirstStepsViewModel.class);
        card.findViewById(R.id.firstStepsClose).setOnClickListener(v -> viewModel.close());
        viewModel.getSteps().observe(host.getViewLifecycleOwner(), this::render);
    }

    public void refresh() {
        viewModel.refresh();
    }

    public boolean isShown() {
        return card.getVisibility() == View.VISIBLE;
    }

    private void render(@Nullable List<FirstSteps.Item> items) {
        boolean shown = items != null;
        if (shown != isShown()) {
            card.setVisibility(shown ? View.VISIBLE : View.GONE);
            onShownChanged.run();
        }
        if (!shown) return;
        ((TextView) card.findViewById(R.id.firstStepsProgress)).setText(card.getContext().getString(
                R.string.first_steps_progress, FirstSteps.done(items), items.size()));
        ViewGroup list = card.findViewById(R.id.firstStepsList);
        list.removeAllViews();
        for (FirstSteps.Item item : items) list.addView(row(list, item));
    }

    private View row(ViewGroup parent, FirstSteps.Item item) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_first_step, parent, false);
        row.setTag(item.kind.name());
        String title = parent.getContext().getString(titleOf(item.kind));
        CheckBox check = row.findViewById(R.id.stepCheck);
        check.setChecked(item.done);
        check.jumpDrawablesToCurrentState();
        TextView text = row.findViewById(R.id.stepTitle);
        text.setText(title);
        boolean open = !item.done && !item.locked;
        if (!open) text.setTextColor(parent.getContext().getColorStateList(R.color.bb_on_surface_muted));
        if (item.done) text.setPaintFlags(text.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        row.findViewById(R.id.stepNote).setVisibility(item.locked ? View.VISIBLE : View.GONE);
        ((TextView) row.findViewById(R.id.stepNote)).setText(R.string.first_steps_plan_locked);
        row.findViewById(R.id.stepChevron).setVisibility(open ? View.VISIBLE : View.GONE);
        if (open) {
            row.setOnClickListener(v -> open(item.kind));
        } else {
            row.setBackground(null);
            if (item.done) {
                row.setContentDescription(parent.getContext().getString(R.string.first_steps_done_desc, title));
            }
        }
        return row;
    }

    @StringRes
    private static int titleOf(FirstSteps.Kind kind) {
        switch (kind) {
            case GOAL: return R.string.first_steps_goal;
            case SESSION: return R.string.first_steps_session;
            case PLAN: return R.string.first_steps_plan;
            case LIMIT: return R.string.first_steps_limit;
            case FRIENDS: return R.string.first_steps_friends;
            default: return R.string.first_steps_calendar;
        }
    }

    private void open(FirstSteps.Kind kind) {
        NavController nav = NavHostFragment.findNavController(host);
        // Un doble toque llega cuando ya se ha salido de Inicio.
        if (nav.getCurrentDestination() == null
                || nav.getCurrentDestination().getId() != R.id.navigation_home) return;
        switch (kind) {
            case GOAL:
                nav.navigate(R.id.navigation_welcome, WelcomeFragment.args(WelcomeViewModel.Mode.REPLAY));
                break;
            case SESSION:
                nav.navigate(R.id.navigation_welcome, WelcomeFragment.args(WelcomeViewModel.Mode.SESSION));
                break;
            case PLAN:
                PlanNextSheet.show(host.requireActivity().getSupportFragmentManager());
                break;
            case LIMIT:
                View bar = host.requireActivity().findViewById(R.id.nav_view);
                if (bar instanceof BottomNavigationView) {
                    ((BottomNavigationView) bar).setSelectedItemId(R.id.navigation_blocking);
                }
                break;
            case FRIENDS:
                nav.navigate(R.id.navigation_account_offer);
                break;
            default:
                DeviceCalendarsSheet.show(host.requireActivity().getSupportFragmentManager());
        }
    }
}
