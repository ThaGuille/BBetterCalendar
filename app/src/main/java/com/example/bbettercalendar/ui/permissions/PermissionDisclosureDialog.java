package com.example.bbettercalendar.ui.permissions;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.DialogFragment;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.stats.ConsentRecord;
import com.example.bbettercalendar.stats.ConsentRecordDAO;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.google.android.material.button.MaterialButton;

import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

/**
 * Explicación a pantalla completa de un permiso que se da en Ajustes: qué ve, qué no y lo que va a encontrar.
 * Sigue abierta mientras la persona está en Ajustes y, al volver, dice si ha funcionado. Aceptar guarda el
 * {@link ConsentRecord} antes de salir (requisito de Play: explicación y aceptación justo antes del permiso).
 */
public abstract class PermissionDisclosureDialog extends DialogFragment {

    private static final String STATE_ASKED = "asked";

    /** Los textos de una explicación. */
    protected static final class Content {
        @DrawableRes int icon;
        @StringRes int title;
        @StringRes int body;
        @StringRes int sees;
        @StringRes int seesNot;
        @StringRes int steps;
        @StringRes int foot;
        @StringRes int accept;
        @StringRes int done;

        public Content(@DrawableRes int icon, @StringRes int title, @StringRes int body, @StringRes int sees,
                       @StringRes int seesNot, @StringRes int steps, @StringRes int foot, @StringRes int accept,
                       @StringRes int done) {
            this.icon = icon;
            this.title = title;
            this.body = body;
            this.sees = sees;
            this.seesNot = seesNot;
            this.steps = steps;
            this.foot = foot;
            this.accept = accept;
            this.done = done;
        }
    }

    @Inject ConsentRecordDAO consentRecordDao;
    @Inject @IoExecutor ExecutorService executor;

    /** Ya ha ido a Ajustes desde aquí: al volver se comprueba. */
    private boolean asked;

    @NonNull
    protected abstract Content content();

    protected abstract boolean isGranted();

    @NonNull
    protected abstract Intent settingsIntent();

    @NonNull
    protected abstract String consentKey();

    protected abstract int consentVersion();

    /** Ha aceptado, justo antes de abrir Ajustes. */
    protected void onAccepted() { }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.Theme_BBetter_FullScreenDialog);
        asked = savedInstanceState != null && savedInstanceState.getBoolean(STATE_ASKED);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_permission_disclosure, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsHelper.apply(view, InsetsHelper.ALL);
        view.findViewById(R.id.disclosureClose).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.disclosureSecondary).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.disclosurePrivacy).setOnClickListener(v -> openPrivacyPolicy());
        renderExplanation(view);
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        Window window = dialog == null ? null : dialog.getWindow();
        if (window == null) return;
        InsetsHelper.enableEdgeToEdge(window);
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!asked || getView() == null) return;
        if (isGranted()) {
            renderDone(getView());
        } else {
            text(getView(), R.id.disclosureStepsTitle, R.string.disclosure_not_yet);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ASKED, asked);
    }

    protected void renderExplanation(@NonNull View view) {
        Content content = content();
        ((ImageView) view.findViewById(R.id.disclosureIcon)).setImageResource(content.icon);
        text(view, R.id.disclosureTitle, content.title);
        text(view, R.id.disclosureBody, content.body);
        text(view, R.id.disclosureSees, content.sees);
        text(view, R.id.disclosureSeesNot, content.seesNot);
        text(view, R.id.disclosureStepsTitle, R.string.disclosure_steps_title);
        text(view, R.id.disclosureSteps, content.steps);
        text(view, R.id.disclosureFoot, content.foot);
        primary(view, content.accept, () -> {
            saveConsent();
            onAccepted();
            asked = true;
            open(settingsIntent());
        });
    }

    private void renderDone(View view) {
        view.findViewById(R.id.disclosureExplain).setVisibility(View.GONE);
        view.findViewById(R.id.disclosureDone).setVisibility(View.VISIBLE);
        view.findViewById(R.id.disclosureSecondary).setVisibility(View.INVISIBLE);
        text(view, R.id.disclosureDoneBody, content().done);
        primary(view, R.string.disclosure_done_button, this::dismiss);
    }

    protected final void primary(@NonNull View view, @StringRes int label, @NonNull Runnable action) {
        MaterialButton button = view.findViewById(R.id.disclosurePrimary);
        button.setText(label);
        button.setOnClickListener(v -> action.run());
    }

    protected static void text(@NonNull View view, int id, @StringRes int text) {
        ((TextView) view.findViewById(id)).setText(text);
    }

    protected final void saveConsent() {
        String key = consentKey();
        int version = consentVersion();
        executor.execute(() -> consentRecordDao.upsert(
                new ConsentRecord(key, System.currentTimeMillis(), version)));
    }

    /** No cierra: puede leerla y volver a decidir. */
    private void openPrivacyPolicy() {
        open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_policy_url))));
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            // Sin navegador, o un móvil sin esa pantalla de Ajustes: la explicación sigue con sus pasos.
        }
    }
}
