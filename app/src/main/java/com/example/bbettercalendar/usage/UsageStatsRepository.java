package com.example.bbettercalendar.usage;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.example.bbettercalendar.limits.LimitClocks;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

// Lee el uso de apps del sistema. NO usa getTotalTimeInForeground() (sobre-cuenta en varios OEM):
// suma el flujo de eventos MOVE_TO_FOREGROUND -> MOVE_TO_BACKGROUND por paquete, recortando cada
// intervalo a [begin, end] y cerrando al final los que sigan en primer plano. Las llamadas a
// queryEvents devuelven vacío con el dispositivo bloqueado -> el llamador las ejecuta en primer
// plano y siempre fuera del hilo principal (lo invoca el executor del ViewModel, regla #3).
public final class UsageStatsRepository {

    private final Context appContext;
    private final PackageManager pm;
    private final String ownPackage;

    public UsageStatsRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.pm = appContext.getPackageManager();
        this.ownPackage = appContext.getPackageName();
    }

    // Recibe cada intervalo de primer plano ya reconstruido (sin recortar) de un paquete.
    private interface IntervalSink {
        void onInterval(String pkg, long start, long stop);
    }

    // Milisegundos en primer plano por paquete dentro de [begin, end). Excluye nuestro propio
    // paquete. Mapa vacío si no hay acceso/eventos.
    public Map<String, Long> foregroundMillis(long begin, long end) {
        return foregroundMillis(begin, begin, end);
    }

    // Igual, pero el flujo de eventos se recorre desde walkFrom (<= begin) para no perder el
    // intervalo cuyo primer plano empezo antes de begin; el resultado se recorta a [begin, end).
    public Map<String, Long> foregroundMillis(long walkFrom, long begin, long end) {
        final Map<String, Long> totals = new HashMap<>();
        walkIntervals(Math.min(walkFrom, begin), end,
                (pkg, start, stop) -> addInterval(totals, pkg, start, stop, begin, end));
        totals.remove(ownPackage);
        return totals;
    }

    // u19: milisegundos de uso por hora LOCAL (0..23) de `day`, de todas las apps salvo la nuestra
    // y el launcher por defecto (la pantalla de inicio inflaria el total, como en totalScreenTime).
    // Un intervalo que cruza una hora se reparte entre ambas; el tiempo fuera del dia se ignora.
    public long[] foregroundMillisByHour(LocalDate day) {
        ZoneId zone = ZoneId.systemDefault();
        final long dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli();
        final long dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        final long[] buckets = new long[UsageHourBuckets.HOURS];
        final String launcher = defaultLauncherPackage();
        walkIntervals(dayStart, dayEnd, (pkg, start, stop) -> {
            if (pkg.equals(ownPackage) || pkg.equals(launcher)) return;
            UsageHourBuckets.addInterval(buckets, start, stop, dayStart, dayEnd, zone);
        });
        return buckets;
    }

    // u20: milisegundos en primer plano de UNA app por dia local: indice i = firstDay + i. Un solo
    // recorrido del flujo de eventos para todo el rango (el detalle por app pide 7-60 dias).
    // Android solo conserva los eventos de los ultimos dias: los anteriores salen a 0.
    public long[] foregroundMillisByDay(String packageName, LocalDate firstDay, int days) {
        ZoneId zone = ZoneId.systemDefault();
        final long[] buckets = new long[Math.max(days, 0)];
        if (buckets.length == 0) return buckets;
        long begin = firstDay.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = firstDay.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli();
        walkIntervals(begin, end, (pkg, start, stop) -> {
            if (!pkg.equals(packageName)) return;
            UsageDayBuckets.addInterval(buckets, start, Math.min(stop, System.currentTimeMillis()),
                    firstDay, zone);
        });
        return buckets;
    }

    // mejora-visual u1: milisegundos en primer plano por dia local de TODAS las apps (salvo la
    // nuestra y el launcher por defecto, como totalScreenTime): pkg -> long[days], indice i =
    // firstDay + i. Un solo recorrido del flujo de eventos; lo usa UsageSnapshotter.
    public Map<String, long[]> foregroundMillisByDayAllApps(LocalDate firstDay, int days) {
        final Map<String, long[]> perApp = new HashMap<>();
        if (days <= 0) return perApp;
        ZoneId zone = ZoneId.systemDefault();
        long begin = firstDay.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = firstDay.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli();
        final String launcher = defaultLauncherPackage();
        final long now = System.currentTimeMillis();
        walkIntervals(begin, end, (pkg, start, stop) -> {
            if (pkg.equals(ownPackage) || pkg.equals(launcher)) return;
            long[] buckets = perApp.get(pkg);
            if (buckets == null) {
                buckets = new long[days];
                perApp.put(pkg, buckets);
            }
            UsageDayBuckets.addInterval(buckets, start, Math.min(stop, now), firstDay, zone);
        });
        return perApp;
    }

    // Bloqueo por tramos (F1): cada intervalo de primer plano reconstruido (sin recortar) de
    // [begin, end), incluido nuestro propio paquete, con UNA sola consulta al sistema. El motor de
    // bloqueo saca de ahí el uso de todos sus tramos sin volver a consultar.
    public void forEachForegroundInterval(long begin, long end, ForegroundIntervals.Sink sink) {
        walkIntervals(begin, end, sink::onInterval);
    }

    // La última app que pasó a primer plano en los `windowMillis` últimos (reloj real), incluida la
    // nuestra, o null si ninguna o sin acceso al uso. Ventana corta: es una consulta barata.
    public String lastResumedPackage(long windowMillis) {
        UsageStatsManager usm =
                (UsageStatsManager) appContext.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return null;
        long now = System.currentTimeMillis();
        UsageEvents events = usm.queryEvents(now - windowMillis, now + 1_000L);
        if (events == null) return null;
        String last = null;
        UsageEvents.Event ev = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(ev);
            if (ev.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) last = ev.getPackageName();
        }
        return last;
    }

    // Recorre el flujo de eventos de [begin, end) y entrega cada intervalo MOVE_TO_FOREGROUND ->
    // cierre (sin recortar: el sink recorta). Nuestro propio paquete participa en la maquina de
    // estados; el sink decide si lo descarta.
    private void walkIntervals(long begin, long end, IntervalSink sink) {
        if (end <= begin) return;

        UsageStatsManager usm =
                (UsageStatsManager) appContext.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return;

        UsageEvents events = usm.queryEvents(begin, end);
        if (events == null) return;

        // Sólo UNA app está en primer plano a la vez: un MOVE_TO_FOREGROUND cierra la anterior en
        // ese instante. Así, si a un intervalo le falta su MOVE_TO_BACKGROUND (proceso muerto,
        // force-stop, o el evento de cierre cae fuera de la ventana), no se arrastra hasta `end`
        // inflando el total — se cierra en cuanto otra app pasa a primer plano. Nuestro propio
        // paquete participa en la máquina de estados (al abrir BBetter cierra la app anterior) pero
        // se descarta del resultado al final.
        // La maquina de estados vive en ForegroundIntervals (pura y probada con eventos falsos).
        ForegroundIntervals.Walker walker = new ForegroundIntervals.Walker(
                (pkg, start, stop) -> sink.onInterval(pkg, start, stop));
        UsageEvents.Event ev = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(ev);
            int type = ev.getEventType();
            if (type == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                walker.accept(ev.getPackageName(), ForegroundIntervals.TYPE_FOREGROUND, ev.getTimeStamp());
            } else if (type == UsageEvents.Event.MOVE_TO_BACKGROUND) {
                walker.accept(ev.getPackageName(), ForegroundIntervals.TYPE_BACKGROUND, ev.getTimeStamp());
            }
        }
        // El intervalo que quede abierto al final se cierra en min(end, ahora) con el reloj
        // inyectado (LimitClocks): nunca se cuenta tiempo futuro.
        walker.finish(end, LimitClocks.current().nowMillis());
    }

    // Tiempo total de pantalla del rango: suma del uso por app, excluyendo el launcher por defecto
    // (la pantalla de inicio inflaría el total) y nuestro propio paquete (ya excluido arriba).
    public long totalScreenTime(long begin, long end) {
        Map<String, Long> totals = foregroundMillis(begin, end);
        String launcher = defaultLauncherPackage();
        long sum = 0L;
        for (Map.Entry<String, Long> e : totals.entrySet()) {
            if (launcher != null && launcher.equals(e.getKey())) continue;
            sum += e.getValue();
        }
        return sum;
    }

    // Etiqueta legible de un paquete; si la app ya no está instalada, devuelve el packageName.
    public String labelFor(String packageName) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(packageName, 0);
            CharSequence label = pm.getApplicationLabel(ai);
            return label != null ? label.toString() : packageName;
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    private static void addInterval(Map<String, Long> totals, String pkg,
                                    long start, long stop, long begin, long end) {
        long clampedStart = Math.max(start, begin);
        long clampedStop = Math.min(stop, end);
        if (clampedStop > clampedStart) {
            Long prev = totals.get(pkg);
            totals.put(pkg, (prev == null ? 0L : prev) + (clampedStop - clampedStart));
        }
    }

    private String defaultLauncherPackage() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = pm.resolveActivity(home, 0);
        return (info != null && info.activityInfo != null) ? info.activityInfo.packageName : null;
    }
}
