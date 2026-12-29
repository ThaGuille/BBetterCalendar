package com.example.bbettercalendar.ui.social;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.social.account.SocialEntryRouter;

/**
 * F1-u4: lleva a la pantalla que le toca a cada {@link SocialEntryRouter.Step}. Compartido por
 * Focus, Home y las pantallas de {@code ui/social}. {@code popUpTo} saca de la pila la pantalla
 * desde la que se navega (puerta de edad, hoja), de modo que «atrás» vuelve al origen.
 */
public final class SocialEntryNavigator {

    private SocialEntryNavigator() { }

    /** U6.9: avisa cuando un toque en un bloque social no pudo seguir. Llamar en {@code onViewCreated}. */
    public static void toastFailures(@NonNull Fragment from, @NonNull SocialEntryViewModel entry) {
        entry.getEntryFailed().observe(from.getViewLifecycleOwner(), failed -> {
            if (Boolean.TRUE.equals(failed)) {
                entry.consumeEntryFailed();
                Toast.makeText(from.requireContext().getApplicationContext(), R.string.friends_error_network,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Navega desde un bloque social (Focus / Home): el origen se queda en la pila. */
    public static void go(@NonNull Fragment from, @NonNull SocialEntryRouter.Step step) {
        navigate(NavHostFragment.findNavController(from), step, 0, EntryTarget.MY_PROFILE, JoinMethod.ASK);
    }

    /** F2-u7: igual, pero {@code DESTINATION} lleva a donde pidió {@code target} (Mi perfil o Amigos). */
    public static void go(@NonNull Fragment from, @NonNull SocialEntryRouter.Step step,
                          @NonNull EntryTarget target) {
        navigate(NavHostFragment.findNavController(from), step, 0, target, JoinMethod.ASK);
    }

    /** Navega desde una pantalla de entrada, que se retira de la pila. */
    public static void goReplacing(@NonNull Fragment from, @NonNull SocialEntryRouter.Step step,
                                   int currentDestinationId) {
        goReplacing(from, step, currentDestinationId, JoinMethod.ASK);
    }

    /** Igual, con la forma de entrar ya elegida (oferta de cuenta). */
    public static void goReplacing(@NonNull Fragment from, @NonNull SocialEntryRouter.Step step,
                                   int currentDestinationId, @NonNull JoinMethod method) {
        navigate(NavHostFragment.findNavController(from), step, currentDestinationId, EntryTarget.MY_PROFILE,
                method);
    }

    private static void navigate(@NonNull NavController nav, @NonNull SocialEntryRouter.Step step,
                                 int popUpToInclusive, @NonNull EntryTarget target,
                                 @NonNull JoinMethod method) {
        int destination;
        Bundle args = null;
        switch (step) {
            case AGE_GATE:
                destination = R.id.navigation_age_gate;
                args = methodArgs(method);
                break;
            case UNDERAGE:
                destination = R.id.navigation_underage;
                break;
            case JOIN:
                destination = method == JoinMethod.EMAIL
                        ? R.id.navigation_email_sign_in : R.id.navigation_join_friends;
                args = methodArgs(method);
                break;
            case CREATE_PROFILE:
                destination = R.id.navigation_create_profile;
                break;
            case ACCEPT_TERMS:
            case DESTINATION:
            default:
                // F1-u5: Mi perfil es el destino de la cuenta. ACCEPT_TERMS no puede darse mientras
                // TERMS_VERSION sea 1; su pantalla de re-aceptación queda para cuando suba.
                destination = R.id.navigation_my_profile;
                if (step == SocialEntryRouter.Step.DESTINATION
                        && (target == EntryTarget.FRIENDS || target == EntryTarget.FRIEND_REQUESTS)) {
                    // F2-u7: Amigos; FRIEND_REQUESTS sube hasta las solicitudes (argumento section).
                    destination = R.id.navigation_friends;
                    args = new Bundle();
                    args.putString("section", target == EntryTarget.FRIEND_REQUESTS ? "requests" : "");
                }
                break;
        }
        // Un doble toque no apila dos veces el mismo paso.
        NavOptions.Builder options = new NavOptions.Builder().setLaunchSingleTop(true);
        if (popUpToInclusive != 0) {
            options.setPopUpTo(popUpToInclusive, true);
        }
        nav.navigate(destination, args, options.build());
    }

    private static Bundle methodArgs(JoinMethod method) {
        Bundle args = new Bundle();
        args.putString(JoinMethod.ARG, method.name());
        return args;
    }
}
