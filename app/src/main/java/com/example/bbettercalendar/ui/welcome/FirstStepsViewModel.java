package com.example.bbettercalendar.ui.welcome;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.account.AccountRepository;
import com.example.bbettercalendar.social.account.AccountState;
import com.example.bbettercalendar.welcome.FirstSteps;
import com.example.bbettercalendar.welcome.WelcomePrefs;

import java.util.List;

import javax.inject.Inject;

import dagger.Lazy;
import dagger.hilt.android.lifecycle.HiltViewModel;
import dagger.hilt.android.qualifiers.ApplicationContext;

/** «Primeros pasos» de Inicio: junta lo que ya ha hecho la persona. Quien ya usaba la app no lo ve nunca. */
@HiltViewModel
public class FirstStepsViewModel extends ViewModel {

    private final Context context;
    private final WelcomePrefs prefs;
    private final MediatorLiveData<List<FirstSteps.Item>> steps = new MediatorLiveData<>();
    /** null hasta la primera lectura: sin ella la tarjeta saldría con un paso de menos. */
    @Nullable private Boolean limited;
    private boolean signedIn;

    @Inject
    public FirstStepsViewModel(@ApplicationContext Context context, WelcomePrefs prefs,
                               LimitRulesRepository limits, Lazy<AccountRepository> account) {
        this.context = context;
        this.prefs = prefs;
        steps.addSource(prefs.getChanges(), changed -> refresh());
        steps.addSource(limits.observeAll(), rules -> {
            limited = hasLimit(rules);
            refresh();
        });
        // Con las cuentas apagadas (release) no se toca Firebase.
        if (SocialFeature.isAccountEnabled()) {
            steps.addSource(account.get().getState(), state -> {
                signedIn = state == AccountState.SIGNED_IN;
                refresh();
            });
        }
    }

    /** Los puntos de la lista, o null si no se enseña. */
    public LiveData<List<FirstSteps.Item>> getSteps() {
        return steps;
    }

    /** También desde onResume: el permiso del calendario se da fuera y no avisa. */
    public void refresh() {
        if (limited == null) return;
        FirstSteps.Progress done = new FirstSteps.Progress();
        done.goal = prefs.goal() != null;
        done.session = prefs.isSessionCompleted();
        done.planned = prefs.isPlanned();
        done.limit = limited;
        done.friends = signedIn;
        done.calendar = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
        List<FirstSteps.Item> items = FirstSteps.items(done, prefs.goal(), SocialFeature.isAccountEnabled());
        steps.setValue(FirstSteps.visible(items, prefs.finishedAt(), prefs.isCardClosed(),
                System.currentTimeMillis()) ? items : null);
    }

    /** La regla de todo el móvil existe siempre, apagada: así no cuenta. */
    private static boolean hasLimit(@Nullable List<RuleSpec> rules) {
        if (rules == null) return false;
        for (RuleSpec rule : rules) if (rule.enabled() || !rule.isPhone()) return true;
        return false;
    }

    void close() {
        prefs.closeCard();
    }
}
