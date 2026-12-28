package com.example.bbettercalendar.ui.progress.apppicker;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.blocking.ExemptPackages;
import com.example.bbettercalendar.blocking.FocusAllowlist;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.usage.limits.UsageLimitScheduler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

// Selector de apps: lista las apps lanzables instaladas (icono + nombre) con una casilla por fila y
// las marcadas arriba. La carga va en un executor (PackageManager fuera del hilo principal, regla #3).
// Dos usos:
// - pickIntent (por defecto): elige las apps de una regla de bloqueo. No guarda nada: devuelve los
//   paquetes elegidos en EXTRA_PACKAGES. Las apps que ya tienen regla no salen.
// - allowlistIntent: las "apps siempre permitidas" del escudo de enfoque y del límite del móvil.
//   Pre-marca la lista actual (o, la primera vez y con la lista vacía, sugiere el marcador y la app de
//   mapas por defecto sin guardar nada hasta pulsar Guardar) y guarda en FocusAllowlist.
@AndroidEntryPoint
public class AppPickerActivity extends AppCompatActivity {

    /** Modo del picker; sin extra = elegir apps para una regla ({@link #pickIntent}). */
    public static final String EXTRA_MODE = "mode";
    /** Apps siempre permitidas del escudo de enfoque (FocusAllowlist). */
    public static final String MODE_ALLOWLIST = "allowlist";

    /** Paquetes marcados: los de entrada en el Intent y los elegidos en el resultado (ArrayList de String). */
    public static final String EXTRA_PACKAGES = "packages";
    private static final String EXTRA_EXCLUDED = "excluded";

    /** Intent para elegir las apps de una regla: {@code selected} sale marcado y {@code excluded} no sale. */
    public static Intent pickIntent(Context context, ArrayList<String> selected, ArrayList<String> excluded) {
        return new Intent(context, AppPickerActivity.class)
                .putStringArrayListExtra(EXTRA_PACKAGES, selected)
                .putStringArrayListExtra(EXTRA_EXCLUDED, excluded);
    }

    /** Intent del picker en modo "siempre permitidas". */
    public static Intent allowlistIntent(Context context) {
        return new Intent(context, AppPickerActivity.class).putExtra(EXTRA_MODE, MODE_ALLOWLIST);
    }

    @Inject @IoExecutor ExecutorService executor;
    @Inject UsageLimitScheduler usageLimitScheduler;

    private AppPickerAdapter adapter;
    private ProgressBar loading;
    private TextView empty;
    private boolean allowlistMode;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        InsetsHelper.enableEdgeToEdge(this);
        setContentView(R.layout.activity_app_picker);
        // Sin campos de texto: no hace falta el IME de applyToContent. El inset inferior va en la
        // lista (clipToPadding="false") para que se desplace bajo la barra de navegación.
        InsetsHelper.apply(findViewById(android.R.id.content),
                InsetsHelper.TOP | InsetsHelper.HORIZONTAL);

        RecyclerView list = findViewById(R.id.app_picker_list);
        InsetsHelper.apply(list, InsetsHelper.BOTTOM);
        loading = findViewById(R.id.app_picker_loading);
        empty = findViewById(R.id.app_picker_empty);

        allowlistMode = MODE_ALLOWLIST.equals(getIntent().getStringExtra(EXTRA_MODE));
        TextView title = findViewById(R.id.app_picker_title);
        title.setText(allowlistMode ? R.string.app_picker_title_allowlist
                : R.string.blocking_sheet_pick_title);
        empty.setText(allowlistMode ? R.string.app_picker_empty : R.string.blocking_sheet_pick_empty);

        adapter = new AppPickerAdapter();
        adapter.setCheckDescription(getString(allowlistMode
                ? R.string.app_picker_check_allowlist : R.string.blocking_sheet_pick_check));
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        ImageButton close = findViewById(R.id.app_picker_close);
        TextView save = findViewById(R.id.app_picker_save);
        close.setOnClickListener(v -> finish());
        save.setOnClickListener(v -> saveAndFinish());

        loadApps();
    }

    private void loadApps() {
        loading.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        executor.execute(() -> {
            PackageManager pm = getPackageManager();
            // Lo que sale marcado al abrir: lo que trae el Intent o, en modo allowlist, la lista actual.
            Set<String> preset = new HashSet<>();
            Set<String> excluded = new HashSet<>();
            Set<String> suggestions = Collections.emptySet();
            if (allowlistMode) {
                preset.addAll(FocusAllowlist.get(this));
                if (preset.isEmpty() && !FocusAllowlist.isSuggestionDone(this)) {
                    suggestions = resolveSuggestions(pm);
                }
            } else {
                addExtra(EXTRA_PACKAGES, preset);
                addExtra(EXTRA_EXCLUDED, excluded);
            }
            // Ajustes no se tapa nunca: ni se limita ni hace falta permitirlo.
            excluded.addAll(ExemptPackages.resolveNeverBlocked(this));

            Intent launchable = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> infos = pm.queryIntentActivities(launchable, 0);

            List<AppPickItem> result = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            String self = getPackageName();
            for (ResolveInfo info : infos) {
                if (info.activityInfo == null) continue;
                String pkg = info.activityInfo.packageName;
                if (pkg == null || pkg.equals(self) || excluded.contains(pkg)
                        || !seen.add(pkg)) continue;
                String label = info.loadLabel(pm).toString();
                Drawable icon = info.loadIcon(pm);
                boolean was = preset.contains(pkg);
                boolean suggested = !was && suggestions.contains(pkg);
                AppPickItem item = new AppPickItem(pkg, label, icon, was || suggested, was);
                item.suggested = suggested;
                result.add(item);
            }
            Collections.sort(result, (a, b) -> a.label.compareToIgnoreCase(b.label));
            // Las elegidas (y sugeridas) arriba: la lista de apps instaladas es larga.
            Collections.sort(result, (a, b) -> Boolean.compare(b.checked, a.checked));

            runOnUiThread(() -> {
                loading.setVisibility(View.GONE);
                empty.setVisibility(result.isEmpty() ? View.VISIBLE : View.GONE);
                adapter.submit(result);
            });
        });
    }

    private void addExtra(String extra, Set<String> out) {
        List<String> packages = getIntent().getStringArrayListExtra(extra);
        if (packages != null) out.addAll(packages);
    }

    private void saveAndFinish() {
        List<AppPickItem> items = adapter.getItems();
        if (allowlistMode) {
            saveAllowlistAndFinish(items);
            return;
        }
        ArrayList<String> chosen = new ArrayList<>();
        for (AppPickItem item : items) {
            if (item.checked) chosen.add(item.packageName);
        }
        setResult(Activity.RESULT_OK, new Intent().putStringArrayListExtra(EXTRA_PACKAGES, chosen));
        finish();
    }

    // Modo allowlist: la lista nueva = la actual, + marcadas, - desmarcadas de las que se ven (un
    // paquete guardado que ya no es lanzable no sale en la lista y se conserva).
    private void saveAllowlistAndFinish(List<AppPickItem> items) {
        executor.execute(() -> {
            Set<String> next = new HashSet<>(FocusAllowlist.get(this));
            for (AppPickItem item : items) {
                if (item.checked) {
                    next.add(item.packageName);
                } else {
                    next.remove(item.packageName);
                }
            }
            FocusAllowlist.set(this, next);
            // Lo que cuenta para el límite del móvil acaba de cambiar: la alarma no puede esperar.
            usageLimitScheduler.arm();
            // Guardar confirma (o descarta) la sugerencia inicial: no se vuelve a proponer.
            FocusAllowlist.markSuggestionDone(this);
            runOnUiThread(() -> {
                setResult(Activity.RESULT_OK);
                finish();
            });
        });
    }

    // Sugerencia inicial de "siempre permitidas": el marcador y la app de mapas POR DEFECTO, si se
    // pueden resolver. resolveActivity(MATCH_DEFAULT_ONLY) sin predeterminado devuelve el selector
    // del sistema (paquete "android"), que no es lanzable y por tanto nunca casa con una fila.
    private static Set<String> resolveSuggestions(PackageManager pm) {
        Set<String> out = new HashSet<>();
        addDefaultHandler(pm, new Intent(Intent.ACTION_DIAL), out);
        addDefaultHandler(pm, new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")), out);
        return out;
    }

    private static void addDefaultHandler(PackageManager pm, Intent intent, Set<String> out) {
        ResolveInfo info = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (info != null && info.activityInfo != null && info.activityInfo.packageName != null) {
            out.add(info.activityInfo.packageName);
        }
    }

}
