package com.example.bbettercalendar.ui.screentime;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.stats.AppUsageDaily;
import com.example.bbettercalendar.stats.AppUsageDailyDAO;
import com.example.bbettercalendar.usage.UsageAccess;
import com.example.bbettercalendar.usage.UsageStatsRepository;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

// ViewModel de "Detalle por app" (u20, html 10). Solo lectura (los limites se editan en la
// pestaña Bloqueo): BD y queryEvents en el executor; se publica con postValue (regla #3). La app se fija con setPackage() desde el
// argumento de navegacion; no importa MPAndroidChart (entrega AppDetailState plano).
@HiltViewModel
public class AppDetailViewModel extends AndroidViewModel {

    private final MutableLiveData<AppDetailState> state = new MutableLiveData<>();
    private final ExecutorService executor;
    private final LimitRulesRepository limitRules;
    private final AppUsageDailyDAO appUsageDao;
    private final UsageStatsRepository usageRepo;

    private volatile String packageName;
    private volatile boolean month;

    @Inject
    public AppDetailViewModel(@NonNull Application application,
                              AppUsageDailyDAO appUsageDao, LimitRulesRepository limitRules,
                              @IoExecutor ExecutorService executor) {
        super(application);
        this.limitRules = limitRules;
        this.appUsageDao = appUsageDao;
        this.executor = executor;
        usageRepo = new UsageStatsRepository(application);
    }

    public LiveData<AppDetailState> getState() {
        return state;
    }

    /** Fija la app (una sola vez por pantalla) y la carga. */
    public void setPackage(@NonNull String pkg) {
        if (pkg.equals(packageName)) return;
        packageName = pkg;
        refresh();
    }

    public boolean isMonth() {
        return month;
    }

    public void setMonth(boolean month) {
        if (this.month == month) return;
        this.month = month;
        refresh();
    }

    /** Recalcula todo (onResume: al volver de Ajustes no hay callback). */
    public void refresh() {
        if (packageName == null) return;
        executor.execute(this::compute);
    }

    // Corre SIEMPRE en el executor.
    private void compute() {
        final String pkg = packageName;
        if (pkg == null) return;
        boolean access = UsageAccess.hasUsageAccess(getApplication());
        boolean isMonth = month;
        int days = isMonth ? AppDetailState.MONTH_DAYS : AppDetailState.WEEK_DAYS;
        LocalDate today = LocalDate.now();
        LocalDate firstDay = today.minusDays(days - 1L);

        long[] current = new long[days];
        boolean hasPrevious = false;
        int delta = 0;
        // mejora-visual u9: el historial sale de app_usage_daily (sobrevive a la ventana de Android) y
        // hoy del uso en vivo; el periodo anterior (mismo largo) se lee en la misma consulta.
        LocalDate prevFirst = firstDay.minusDays(days);
        long[] both = new long[days * 2];
        List<AppUsageDaily> rows = appUsageDao.getForPackage(pkg, prevFirst.toString(), today.toString());
        for (AppUsageDaily r : rows) {
            try {
                int idx = (int) ChronoUnit.DAYS.between(prevFirst, LocalDate.parse(r.day));
                if (idx >= 0 && idx < both.length) both[idx] = r.minutes * 60_000L;
            } catch (RuntimeException e) {
                // fila con 'day' corrupto: se ignora
            }
        }
        if (access) {
            long liveToday = usageRepo.foregroundMillisByDay(pkg, today, 1)[0];
            if (liveToday > 0L) both[both.length - 1] = liveToday;
        }
        long prevSum = 0L;
        long curSum = 0L;
        for (int i = 0; i < days; i++) {
            prevSum += both[i];
            current[i] = both[days + i];
            curSum += current[i];
        }
        if (prevSum > 0L) {
            hasPrevious = true;
            delta = (int) Math.round((curSum - prevSum) * 100.0 / prevSum);
        }
        long total = 0L;
        for (long v : current) total += v;

        state.postValue(new AppDetailState(access, isMonth, limitRules.get(pkg), current[days - 1], total / days, hasPrevious, delta, firstDay, current));
    }
}
