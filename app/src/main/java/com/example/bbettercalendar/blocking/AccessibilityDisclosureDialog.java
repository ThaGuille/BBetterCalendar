package com.example.bbettercalendar.blocking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.stats.ConsentRecord;
import com.example.bbettercalendar.ui.permissions.PermissionDisclosureDialog;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Divulgación del bloqueo por accesibilidad. Google Play exige que vaya sola, justo antes del permiso y con
 * aceptación expresa. Sale siempre que el servicio no esté activado, no solo la primera vez: también guía por
 * Ajustes. Aceptar avisa al host ({@link OnConsentGrantedListener}) para que arme lo que la abrió, así el
 * bloqueo funciona en cuanto se activa el servicio; «Ahora no» no arma nada.
 *
 * <p>Con la Protección avanzada de Android encendida ({@link AdvancedProtection}) no manda a Ajustes: dice que
 * no se puede y qué sigue funcionando.
 */
@AndroidEntryPoint
public class AccessibilityDisclosureDialog extends PermissionDisclosureDialog {

    private static final String ARG_RENEWAL = "renewal";
    private static final String ARG_NOTIFY_HOST = "notify_host";

    /** Lo implementa el host (Focus, pestaña Bloqueo): arma lo que abrió la explicación. */
    public interface OnConsentGrantedListener {
        void onAccessibilityConsentGranted();
    }

    public static AccessibilityDisclosureDialog newInstance() {
        return new AccessibilityDisclosureDialog();
    }

    // El permiso ya está dado pero el texto ha cambiado: solo se pide aceptar el nuevo, sin los pasos
    // de Ajustes. notifyHost: el usuario acaba de pedir el bloqueo y, si acepta, el host lo arma.
    public static AccessibilityDisclosureDialog renewal(boolean notifyHost) {
        AccessibilityDisclosureDialog dialog = new AccessibilityDisclosureDialog();
        Bundle args = new Bundle();
        args.putBoolean(ARG_RENEWAL, true);
        args.putBoolean(ARG_NOTIFY_HOST, notifyHost);
        dialog.setArguments(args);
        return dialog;
    }

    @NonNull
    @Override
    protected Content content() {
        return new Content(R.drawable.ic_shield_24, R.string.accessibility_disclosure_title,
                R.string.accessibility_disclosure_body, R.string.accessibility_disclosure_sees,
                R.string.accessibility_disclosure_sees_not, R.string.accessibility_disclosure_steps,
                R.string.accessibility_disclosure_foot, R.string.accessibility_disclosure_continue,
                R.string.accessibility_disclosure_done);
    }

    @Override
    protected void renderExplanation(@NonNull View view) {
        super.renderExplanation(view);
        if (getArguments() != null && getArguments().getBoolean(ARG_RENEWAL)) {
            view.findViewById(R.id.disclosureStepsCard).setVisibility(View.GONE);
            primary(view, R.string.accessibility_disclosure_accept, () -> {
                saveConsent();
                if (getArguments().getBoolean(ARG_NOTIFY_HOST)) onAccepted();
                dismiss();
            });
        } else if (AdvancedProtection.blocksAccessibility(requireContext())) {
            text(view, R.id.disclosureTitle, R.string.accessibility_blocked_title);
            text(view, R.id.disclosureBody, R.string.accessibility_blocked_body);
            view.findViewById(R.id.disclosureSeesRow).setVisibility(View.GONE);
            view.findViewById(R.id.disclosurePrivacy).setVisibility(View.GONE);
            view.findViewById(R.id.disclosureSecondary).setVisibility(View.INVISIBLE);
            text(view, R.id.disclosureStepsTitle, R.string.accessibility_blocked_card_title);
            text(view, R.id.disclosureSteps, R.string.accessibility_blocked_card_body);
            text(view, R.id.disclosureFoot, R.string.accessibility_blocked_foot);
            primary(view, R.string.accessibility_blocked_ok, this::dismiss);
        }
    }

    @Override
    protected void onAccepted() {
        Fragment parent = getParentFragment();
        if (parent instanceof OnConsentGrantedListener) {
            ((OnConsentGrantedListener) parent).onAccessibilityConsentGranted();
        }
    }

    @Override
    protected boolean isGranted() {
        return AccessibilityAccess.isEnabled(requireContext());
    }

    @NonNull
    @Override
    protected Intent settingsIntent() {
        return AccessibilityAccess.accessibilitySettingsIntent();
    }

    @NonNull
    @Override
    protected String consentKey() {
        return ConsentRecord.KEY_ACCESSIBILITY_BLOCKING;
    }

    @Override
    protected int consentVersion() {
        return ConsentRecord.ACCESSIBILITY_DISCLOSURE_VERSION;
    }
}
