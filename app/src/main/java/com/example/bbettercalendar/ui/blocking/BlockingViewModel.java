package com.example.bbettercalendar.ui.blocking;

import android.app.Application;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.SavedStateHandle;

import com.example.bbettercalendar.blocking.BlockingSettings;
import com.example.bbettercalendar.blocking.ExemptPackages;
import com.example.bbettercalendar.blocking.FocusAllowlist;
import com.example.bbettercalendar.blocking.UsageSnapshots;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.RuleDraft;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitPauseEntity;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.stats.AppUsageDailyDAO;
import com.example.bbettercalendar.stats.ConsentRecord;
import com.example.bbettercalendar.stats.ConsentRecordDAO;
import com.example.bbettercalendar.stats.UsageInsights;
import com.example.bbettercalendar.usage.UsageAccess;
import com.example.bbettercalendar.usage.UsageSources;
import com.example.bbettercalendar.usage.limits.UsageLimitChecker;
import com.example.bbettercalendar.usage.limits.UsageLimitScheduler;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/**
 * Pestaña Bloqueo. Las reglas llegan vivas del repositorio; el uso, los nombres y las pausas se leen de
 * fondo ({@link #refresh}) y se guardan en memoria, así cada toque en el editor se pinta al momento sin
 * volver a consultar nada. Lo editado vive en {@link #drafts} (manda sobre lo guardado) y se escribe solo,
 * agrupado, medio segundo después del último toque.
 */
@HiltViewModel
public class BlockingViewModel extends AndroidViewModel {

    static final long SAVE_DELAY_MILLIS = 500L;
    private static final long REFRESH_DELAY_MILLIS = 60L;
    private static final int AVERAGE_DAYS = 7;
    private static final String KEY_OPEN = "open_target";

    public interface DisclosureDecision {
        void decided(boolean needsDisclosure);
    }

    private final LimitRulesRepository repository;
    private final AppUsageDailyDAO appUsageDao;
    private final ConsentRecordDAO consentRecordDao;
    private final UsageLimitChecker checker;
    private final UsageLimitScheduler scheduler;
    private final ExecutorService ioExecutor;
    private final ExecutorService dbExecutor;
    private final SavedStateHandle saved;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<BlockingState> state = new MutableLiveData<>();
    private final MutableLiveData<Integer> allowedCount = new MutableLiveData<>();
    private final LiveData<List<RuleSpec>> rulesSource;
    private final Observer<List<RuleSpec>> rulesObserver = this::onRules;
    private final FocusAllowlist.Subscription allowlistSubscription;

    // Solo hilo principal.
    private List<RuleSpec> stored;
    private BlockingStateBuilder.Input input;
    private final Map<String, RuleSpec> drafts = new LinkedHashMap<>();
    private final Set<String> removed = new HashSet<>();
    private final Map<String, RuleSpec> pendingSaves = new LinkedHashMap<>();
    private final Runnable saveTask = this::flush;
    private final Runnable refreshTask = this::refresh;
    private int loadSequence;

    // Iconos y nombres: los rellena el executor y los lee el hilo principal.
    private volatile Map<String, Drawable> icons = new HashMap<>();
    private Map<String, String> labelCache = new HashMap<>();

    @Inject
    public BlockingViewModel(@NonNull Application application, SavedStateHandle saved,
                             LimitRulesRepository repository, AppUsageDailyDAO appUsageDao,
                             ConsentRecordDAO consentRecordDao, UsageLimitChecker checker,
                             UsageLimitScheduler scheduler, @IoExecutor ExecutorService ioExecutor,
                             @DbWriteExecutor ExecutorService dbExecutor) {
        super(application);
        this.saved = saved;
        this.repository = repository;
        this.appUsageDao = appUsageDao;
        this.consentRecordDao = consentRecordDao;
        this.checker = checker;
        this.scheduler = scheduler;
        this.ioExecutor = ioExecutor;
        this.dbExecutor = dbExecutor;
        rulesSource = repository.observeAll();
        rulesSource.observeForever(rulesObserver);
        allowlistSubscription = FocusAllowlist.observe(application, packages -> refresh());
    }

    public LiveData<BlockingState> getState() {
        return state;
    }

    /** Cuantas apps siempre permitidas hay. */
    public LiveData<Integer> getAllowedCount() {
        return allowedCount;
    }

    @Nullable
    public Drawable iconOf(String packageName) {
        return icons.get(packageName);
    }

    /** Nombre de una app de la pestaña, o null si aun no se ha cargado. */
    @Nullable
    public String labelOf(String packageName) {
        return input == null ? null : input.labels.get(packageName);
    }

    // ---------------------------------------------------------------- fila abierta

    /** Paquete o {@link RuleSpec#PHONE} cuyo editor esta abierto; null si ninguno. */
    @Nullable
    String openTarget() {
        return saved.get(KEY_OPEN);
    }

    /** Abre el editor de un ambito o lo cierra si ya lo estaba. Solo hay uno abierto. */
    void toggle(String target) {
        open(target.equals(openTarget()) ? null : target);
    }

    void open(@Nullable String target) {
        flush();
        String previous = openTarget();
        RuleSpec draft = previous == null ? null : drafts.get(previous);
        if (draft != null && stored != null && stored.contains(draft)) drafts.remove(previous);
        saved.set(KEY_OPEN, target);
        publish();
    }

    // ---------------------------------------------------------------- edicion

    void editLimits(String target, RuleDraft draft) {
        RuleSpec rule = currentRule(target);
        if (rule != null) edit(rule.withLimits(draft.limits()));
    }

    void setPhoneEnabled(boolean enabled) {
        RuleSpec rule = currentRule(RuleSpec.PHONE);
        if (rule == null) return;
        if (enabled) BlockingSettings.setEnforcementEnabled(getApplication(), true);
        edit(rule.withEnabled(enabled));
        flush();
    }

    /** «Limitar»: la regla por defecto, 20 minutos cada hora, con su editor abierto. */
    void limit(String target) {
        saveRules(java.util.Collections.singletonList(
                RuleSpec.of(target).withLimits(RuleDraft.hourly(RuleDraft.APP_HOURLY_MINUTES).limits())));
        open(target);
    }

    /** Guarda ya una o varias reglas (hoja de regla, «Limitar»). */
    public void saveRules(Collection<RuleSpec> rules) {
        BlockingSettings.setEnforcementEnabled(getApplication(), true);
        for (RuleSpec r : rules) edit(r);
        flush();
    }

    void removeRule(String target) {
        drafts.remove(target);
        pendingSaves.remove(target);
        removed.add(target);
        if (target.equals(openTarget())) saved.set(KEY_OPEN, null);
        dbExecutor.execute(() -> {
            repository.delete(target);
            checker.run(); // retira los avisos de la regla que ya no está
            scheduler.arm();
        });
        publish();
    }

    /** Regla tal y como se ve ahora: la editada, la guardada o, en el movil, la de por defecto. */
    @Nullable
    RuleSpec currentRule(String target) {
        BlockingState s = state.getValue();
        BlockingState.Row row = s == null ? null : s.rowOf(target);
        return row == null ? null : row.rule;
    }

    private void edit(RuleSpec rule) {
        removed.remove(rule.target());
        drafts.put(rule.target(), rule);
        pendingSaves.put(rule.target(), rule);
        mainHandler.removeCallbacks(saveTask);
        mainHandler.postDelayed(saveTask, SAVE_DELAY_MILLIS);
        publish();
    }

    /** Escribe lo que este pendiente (al cerrar la fila, salir de la pestaña o pasado el margen). */
    void flush() {
        mainHandler.removeCallbacks(saveTask);
        if (pendingSaves.isEmpty()) return;
        final List<RuleSpec> toSave = new ArrayList<>(pendingSaves.values());
        pendingSaves.clear();
        dbExecutor.execute(() -> {
            for (RuleSpec r : toSave) repository.save(r);
            // El aviso y la alarma miran las reglas nuevas ya, no en el proximo sondeo.
            checker.run();
            scheduler.arm();
        });
    }

    // ---------------------------------------------------------------- datos

    private void onRules(List<RuleSpec> rules) {
        stored = rules;
        Map<String, RuleSpec> byTarget = new HashMap<>();
        for (RuleSpec r : rules) byTarget.put(r.target(), r);
        // Un borrador sobra cuando la BD ya dice lo mismo; una regla quitada, cuando ya no esta.
        // El de la fila abierta se queda: conserva el orden en que se editan sus límites.
        String open = openTarget();
        drafts.values().removeIf(d -> !pendingSaves.containsKey(d.target()) && !d.target().equals(open)
                && d.equals(byTarget.get(d.target())));
        removed.retainAll(byTarget.keySet());
        publish();
        // Reglas y limites llegan en dos emisiones: con una lectura basta.
        mainHandler.removeCallbacks(refreshTask);
        mainHandler.postDelayed(refreshTask, REFRESH_DELAY_MILLIS);
    }

    private void publish() {
        if (stored == null || input == null) return;
        List<RuleSpec> rules = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RuleSpec r : stored) {
            seen.add(r.target());
            if (removed.contains(r.target())) continue;
            RuleSpec draft = drafts.get(r.target());
            rules.add(draft != null ? draft : r);
        }
        for (RuleSpec d : drafts.values()) if (!seen.contains(d.target())) rules.add(d);
        state.setValue(new BlockingStateBuilder(LimitClocks.current()).build(rules, input));
    }

    /** Vuelve a leer el uso, las pausas y los permisos (al volver a la pestaña y cada minuto). */
    void refresh() {
        final int sequence = ++loadSequence;
        final List<String> targets = new ArrayList<>();
        targets.add(RuleSpec.PHONE);
        if (stored != null) for (RuleSpec r : stored) targets.add(r.target());
        ioExecutor.execute(() -> {
            BlockingStateBuilder.Input in = load(targets);
            int allowed = FocusAllowlist.get(getApplication()).size();
            mainHandler.post(() -> {
                if (sequence != loadSequence) return;
                input = in;
                allowedCount.setValue(allowed);
                publish();
            });
        });
    }

    // Executor de IO.
    private BlockingStateBuilder.Input load(List<String> targets) {
        LimitClock clock = LimitClocks.current();
        BlockingStateBuilder.Input in = new BlockingStateBuilder.Input();
        in.usageAccess = UsageSources.isOverridden() || UsageAccess.hasUsageAccess(getApplication());
        in.usage = in.usageAccess ? UsageSnapshots.today(getApplication(), clock) : (scope, from, to) -> 0L;
        in.labels = loadApps(targets);

        long now = clock.nowMillis();
        LocalDate today = Instant.ofEpochMilli(now).atZone(clock.zone()).toLocalDate();
        long dayStart = today.atStartOfDay(clock.zone()).toInstant().toEpochMilli();
        Map<String, Integer> live = new HashMap<>();
        for (Map.Entry<String, Long> e : in.usage.foregroundMillis(in.labels.keySet(), dayStart, now)
                .entrySet()) {
            int minutes = (int) (e.getValue() / 60_000L);
            if (minutes > 0) live.put(e.getKey(), minutes);
        }
        Map<String, Integer> averages = new HashMap<>();
        for (UsageInsights.AppAverage a : UsageInsights.dailyAverages(appUsageDao.getBetween(
                today.minusDays(AVERAGE_DAYS - 1L).toString(), today.toString()),
                live.isEmpty() ? null : live, today, AVERAGE_DAYS)) {
            averages.put(a.packageName, (int) Math.round(a.averageMinutes));
        }
        in.averages = averages;

        Map<String, BlockingStateBuilder.Pause> pauses = new HashMap<>();
        for (LimitPauseEntity p : repository.currentPauses(now)) {
            pauses.put(p.target, new BlockingStateBuilder.Pause(p.minutes, p.periodHours,
                    p.releaseAtMillis));
        }
        in.pauses = pauses;
        return in;
    }

    // Apps con icono en el lanzador (menos BBetter y Ajustes, que nunca se tapa) y las que ya tienen regla
    // aunque no lo tengan. Nombres e iconos se cargan una vez por paquete: es lo mas lento de la pantalla.
    private synchronized Map<String, String> loadApps(List<String> targets) {
        PackageManager pm = getApplication().getPackageManager();
        String own = getApplication().getPackageName();
        Set<String> neverBlocked = ExemptPackages.resolveNeverBlocked(getApplication());
        Map<String, String> labels = new HashMap<>();
        Map<String, Drawable> nextIcons = new HashMap<>(icons);
        for (ResolveInfo info : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = info.activityInfo.packageName;
            if (own.equals(pkg) || neverBlocked.contains(pkg) || labels.containsKey(pkg)) continue;
            labels.put(pkg, loadLabel(pm, pkg, nextIcons));
        }
        for (String target : targets) {
            if (!RuleSpec.PHONE.equals(target) && !labels.containsKey(target)) {
                labels.put(target, loadLabel(pm, target, nextIcons));
            }
        }
        icons = nextIcons;
        return labels;
    }

    private String loadLabel(PackageManager pm, String pkg, Map<String, Drawable> nextIcons) {
        String label = labelCache.get(pkg);
        if (label != null) return label;
        try {
            label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            nextIcons.put(pkg, pm.getApplicationIcon(pkg));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg; // desinstalada: su regla se sigue pudiendo quitar
        }
        labelCache.put(pkg, label);
        return label;
    }

    /** La divulgacion del acceso al uso solo hace falta si aun no hay consentimiento vigente. */
    void resolveUsageAccessCta(DisclosureDecision decision) {
        ioExecutor.execute(() -> {
            ConsentRecord rec = consentRecordDao.get(ConsentRecord.KEY_USAGE_ACCESS);
            boolean needs = rec == null
                    || rec.disclosureVersion < ConsentRecord.USAGE_ACCESS_DISCLOSURE_VERSION;
            mainHandler.post(() -> decision.decided(needs));
        });
    }

    @Override
    protected void onCleared() {
        flush();
        mainHandler.removeCallbacks(refreshTask);
        rulesSource.removeObserver(rulesObserver);
        allowlistSubscription.cancel();
        super.onCleared();
    }
}
