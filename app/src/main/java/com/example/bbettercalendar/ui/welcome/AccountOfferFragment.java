package com.example.bbettercalendar.ui.welcome;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.social.JoinMethod;
import com.example.bbettercalendar.ui.social.SocialEntryNavigator;
import com.example.bbettercalendar.ui.social.SocialEntryViewModel;
import com.example.bbettercalendar.welcome.WelcomePrefs;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * La cuenta, ofrecida una vez al acabar la primera sesión (completa o cortada) y siempre desde «Primeros
 * pasos». Se retira de la pila al elegir cómo entrar: atrás vuelve a Inicio.
 */
@AndroidEntryPoint
public class AccountOfferFragment extends Fragment {

    private static final String STATE_METHOD = "method";

    @Inject WelcomePrefs prefs;
    private JoinMethod method = JoinMethod.ASK;

    public AccountOfferFragment() {
        super(R.layout.fragment_account_offer);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs.accountOffered();
        if (savedInstanceState != null) method = JoinMethod.valueOf(savedInstanceState.getString(STATE_METHOD));
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        SocialEntryViewModel entry = new ViewModelProvider(this).get(SocialEntryViewModel.class);
        view.findViewById(R.id.accountOfferGoogle).setOnClickListener(v -> join(entry, JoinMethod.GOOGLE));
        view.findViewById(R.id.accountOfferEmail).setOnClickListener(v -> join(entry, JoinMethod.EMAIL));
        view.findViewById(R.id.accountOfferNo).setOnClickListener(v -> leave());
        view.findViewById(R.id.accountOfferBack).setOnClickListener(v -> leave());
        SocialEntryNavigator.toastFailures(this, entry);
        entry.getEntryStep().observe(getViewLifecycleOwner(), step -> {
            if (step == null) return;
            entry.consumeEntryStep();
            SocialEntryNavigator.goReplacing(this, step, R.id.navigation_account_offer, method);
        });
    }

    private void join(SocialEntryViewModel entry, JoinMethod chosen) {
        method = chosen;
        entry.requestEntry();
    }

    private void leave() {
        NavHostFragment.findNavController(this).popBackStack(R.id.navigation_account_offer, true);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_METHOD, method.name());
    }
}
