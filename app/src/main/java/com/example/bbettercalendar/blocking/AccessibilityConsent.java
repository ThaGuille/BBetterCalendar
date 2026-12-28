package com.example.bbettercalendar.blocking;

import android.content.Context;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.example.bbettercalendar.stats.ConsentRecord;
import com.example.bbettercalendar.stats.ConsentRecordDAO;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Qué texto de la divulgación de accesibilidad ha aceptado el usuario. Dos usos:
 *
 * <ul>
 *   <li>Vuelve a enseñarla a quien ya dio el permiso con un texto anterior
 *       ({@link ConsentRecord#ACCESSIBILITY_DISCLOSURE_VERSION}), una vez por arranque hasta que se
 *       acepte.</li>
 *   <li>Mientras no se acepte un texto que cuente el bloqueo de Focus
 *       ({@link ConsentRecord#ACCESSIBILITY_DISCLOSURE_WITH_FOCUS}), Focus no tapa apps. Los límites,
 *       que ya contaba el texto anterior, siguen igual.</li>
 * </ul>
 *
 * Hilo principal. El registro se observa: aceptar en cualquier pantalla vale para todas.
 */
@Singleton
public class AccessibilityConsent {

    // null hasta la primera lectura de la base.
    private final MutableLiveData<Boolean> focusAccepted = new MutableLiveData<>();
    private boolean outdated;
    private boolean asked;

    @Inject
    @MainThread
    public AccessibilityConsent(ConsentRecordDAO dao) {
        // Vive lo que el proceso: no se deja de observar.
        dao.observe(ConsentRecord.KEY_ACCESSIBILITY_BLOCKING).observeForever(record -> {
            outdated = !accepts(record, ConsentRecord.ACCESSIBILITY_DISCLOSURE_VERSION);
            focusAccepted.setValue(accepts(record, ConsentRecord.ACCESSIBILITY_DISCLOSURE_WITH_FOCUS));
        });
    }

    static boolean accepts(@Nullable ConsentRecord record, int version) {
        return record != null && record.disclosureVersion >= version;
    }

    /**
     * Una tarea puede armar el 🚫: servicio activo y texto aceptado, o aún sin leer (si luego resulta
     * que no, no se tapa nada).
     */
    static boolean mayArm(boolean serviceEnabled, @Nullable Boolean focusAccepted) {
        return serviceEnabled && !Boolean.FALSE.equals(focusAccepted);
    }

    /** Focus puede tapar apps: servicio activo y texto aceptado. */
    static boolean mayCover(boolean serviceEnabled, @Nullable Boolean focusAccepted) {
        return serviceEnabled && Boolean.TRUE.equals(focusAccepted);
    }

    /** El permiso está dado y el texto, sin aceptar: el 🚫 armado no impide que salir cuente. */
    static boolean renewalPending(boolean serviceEnabled, @Nullable Boolean focusAccepted) {
        return serviceEnabled && Boolean.FALSE.equals(focusAccepted);
    }

    /** Si se ha aceptado el texto que cuenta el bloqueo de Focus; sin valor hasta leer la base. */
    @NonNull
    public LiveData<Boolean> focusAccepted() {
        return focusAccepted;
    }

    public boolean isFocusAccepted() {
        return mayCover(true, focusAccepted.getValue()); // el servicio no se mira aquí
    }

    /** Focus puede tapar apps: permiso dado y texto aceptado. */
    public boolean canFocusBlock(@NonNull Context context) {
        return mayCover(AccessibilityAccess.isEnabled(context), focusAccepted.getValue());
    }

    /** Ver {@link #mayArm}. */
    public boolean mayArmFocusBlock(@NonNull Context context) {
        return mayArm(AccessibilityAccess.isEnabled(context), focusAccepted.getValue());
    }

    /** El permiso está dado, pero falta aceptar el texto que cuenta el bloqueo de Focus. */
    public boolean isFocusRenewalPending(@NonNull Context context) {
        return renewalPending(AccessibilityAccess.isEnabled(context), focusAccepted.getValue());
    }

    /** Lo que hay que enseñar a quien quiere bloquear en Focus y aún no puede. Avisa al host si acepta. */
    @NonNull
    public AccessibilityDisclosureDialog focusDialog(@NonNull Context context) {
        return AccessibilityAccess.isEnabled(context)
                ? AccessibilityDisclosureDialog.renewal(true) : AccessibilityDisclosureDialog.newInstance();
    }

    /** Desde onResume. */
    public void renewIfOutdated(@NonNull Fragment host, @NonNull String tag) {
        if (asked) return;
        if (focusAccepted.getValue() != null) {
            renew(host, tag);
            return;
        }
        focusAccepted.observe(host.getViewLifecycleOwner(), new Observer<Boolean>() {
            @Override
            public void onChanged(Boolean loaded) {
                focusAccepted.removeObserver(this);
                renew(host, tag);
            }
        });
    }

    private void renew(Fragment host, String tag) {
        if (asked || !outdated || !host.isResumed() || !AccessibilityAccess.isEnabled(host.requireContext())
                || host.getChildFragmentManager().isStateSaved()
                || host.getChildFragmentManager().findFragmentByTag(tag) != null) return;
        asked = true;
        AccessibilityDisclosureDialog.renewal(false).show(host.getChildFragmentManager(), tag);
    }
}
