package com.example.bbettercalendar.welcome;

import androidx.annotation.NonNull;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.account.AccountRepository;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.Lazy;

/** Qué toca enseñar tras la primera sesión ({@link FollowUp}), con lo que sabe esta instalación. */
@Singleton
public class WelcomeFollowUp {

    private final WelcomePrefs prefs;
    // Lazy: con las cuentas apagadas (release) no se crea ni toca Firebase.
    private final Lazy<AccountRepository> account;

    @Inject
    public WelcomeFollowUp(WelcomePrefs prefs, Lazy<AccountRepository> account) {
        this.prefs = prefs;
        this.account = account;
    }

    @NonNull
    public FollowUp.Next next() {
        return prefs.followUp(canOfferAccount());
    }

    private boolean canOfferAccount() {
        return SocialFeature.isAccountEnabled() && account.get().getUid() == null;
    }

    /** Abre la oferta de cuenta en lugar de {@code leaving}: atrás vuelve a Inicio. */
    public void openAccountOffer(@NonNull NavController nav, int leaving) {
        NavOptions.Builder options = new NavOptions.Builder();
        if (leaving != R.id.navigation_home) options.setPopUpTo(leaving, true);
        nav.navigate(R.id.navigation_account_offer, null, options.build());
    }
}
