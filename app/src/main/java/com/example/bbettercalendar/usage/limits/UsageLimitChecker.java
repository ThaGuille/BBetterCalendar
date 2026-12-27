package com.example.bbettercalendar.usage.limits;

import android.content.Context;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import com.example.bbettercalendar.blocking.ExemptPackages;
import com.example.bbettercalendar.blocking.FocusAllowlist;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.notifications.usage.UsageLimitNotifier;
import com.example.bbettercalendar.stats.AppRule;
import com.example.bbettercalendar.stats.AppRuleDAO;
import com.example.bbettercalendar.usage.RealUsageSource;
import com.example.bbettercalendar.usage.UsageAccess;
import com.example.bbettercalendar.usage.UsageSource;
import com.example.bbettercalendar.usage.UsageSources;
import com.example.bbettercalendar.usage.UsageStatsRepository;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

// El núcleo del chequeo periódico (regla #3: llamado siempre desde el executor del receiver).
// Lee las reglas del repositorio, deja que LimitWarnPlanner decida qué avisar (una consulta de uso
// por tick y por intervalo) y envía como mucho un aviso "antes" y uno "agotado" por límite y tramo
// (de-dup vía WarnedTodayStore, marcas por ámbito, periodo e inicio de tramo).
@Singleton
public class UsageLimitChecker {

    private static final long PRUNE_AFTER_MILLIS = 2 * 24 * 3_600_000L;

    private final Context appContext;
    private final LimitRulesRepository rules;
    private final AppRuleDAO appRuleDao;
    private final UsageStatsRepository usageRepo;
    private final WarnedTodayStore warnedStore;
    private final UsageLimitNotifier notifier;

    @Inject
    public UsageLimitChecker(@ApplicationContext Context context, LimitRulesRepository rules,
                              AppRuleDAO appRuleDao, WarnedTodayStore warnedStore, UsageLimitNotifier notifier) {
        this.appContext = context;
        this.rules = rules;
        this.appRuleDao = appRuleDao;
        this.usageRepo = new UsageStatsRepository(context);
        this.warnedStore = warnedStore;
        this.notifier = notifier;
    }

    /**
     * Un tick: avisa de lo que toque.
     *
     * @return cuando mirar otra vez (reloj de limites), o 0 si no se sabe (nada que vigilar o sin
     * acceso de uso): el llamador rearma entonces con el sondeo de siempre.
     */
    public long run() {
        List<RuleSpec> watched = LimitWarnPlanner.watched(rules.getAll(), trackedPackages());
        if (watched.isEmpty()) return 0L;

        LimitClock clock = LimitClocks.current();
        warnedStore.prune(clock.nowMillis() - PRUNE_AFTER_MILLIS);

        UsageSource real = new RealUsageSource(new RealUsageSource.Query() {
            @Override
            public java.util.Map<String, Long> foregroundMillis(long begin, long end) {
                return usageRepo.foregroundMillis(begin, end);
            }

            @Override
            public java.util.Map<String, Long> foregroundMillis(long walkFrom, long begin, long end) {
                return usageRepo.foregroundMillis(walkFrom, begin, end);
            }
        }, this::phoneExempt);
        LimitWarnPlanner.Plan plan = new LimitWarnPlanner(clock)
                .plan(watched, UsageSources.current(real), warnedStore);

        for (LimitWarnPlanner.Warning w : plan.warnings()) {
            boolean phone = UsageSource.PHONE.equals(w.target());
            String label = phone ? "" : usageRepo.labelFor(w.target());
            if (w.kind() == LimitWarnPlanner.Kind.REACHED) {
                notifier.reached(w.target(), label, w.limit().periodHours(), w.releaseAtMillis(),
                        w.returnsTomorrow());
            } else {
                notifier.warn(w.target(), label, w.minutesLeft(), w.limit().periodHours());
            }
            warnedStore.mark(w.kind(), w.target(), w.limit().periodHours(), w.tramo().startMillis());
        }
        return UsageAccess.hasUsageAccess(appContext) ? plan.nextAlarmMillis() : 0L;
    }

    private Set<String> trackedPackages() {
        Set<String> out = new HashSet<>();
        for (AppRule r : appRuleDao.getTracked()) out.add(r.packageName);
        return out;
    }

    // Exentos del móvil (P-02): BBetter, lanzador, asistente, teclados, interfaz del sistema,
    // marcador y llamada, y la lista de siempre permitidas.
    private Set<String> phoneExempt() {
        List<String> keyboards = new ArrayList<>();
        try {
            InputMethodManager imm = (InputMethodManager) appContext.getSystemService(
                    Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                for (InputMethodInfo info : imm.getInputMethodList()) {
                    keyboards.add(info.getPackageName());
                }
            }
        } catch (RuntimeException ignored) {
            // Sin acceso a los teclados: sólo se eximen los demás.
        }
        return new HashSet<>(ExemptPackages.phoneExempt(
                appContext.getPackageName(),
                ExemptPackages.resolveHomeAndAssist(appContext),
                keyboards,
                ExemptPackages.resolveDialerAndCallScreens(appContext),
                FocusAllowlist.get(appContext)));
    }
}
