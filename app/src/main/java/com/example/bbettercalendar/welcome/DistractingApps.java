package com.example.bbettercalendar.welcome;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import com.example.bbettercalendar.blocking.ExemptPackages;
import com.example.bbettercalendar.usage.UsageAccess;
import com.example.bbettercalendar.usage.UsageStatsRepository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Las apps instaladas que se proponen para el primer límite: las más usadas esta semana, si hay acceso al
 * uso, y si no las que más suelen distraer (conocidas, redes, vídeo y juegos).
 */
public final class DistractingApps {

    private static final long USAGE_WINDOW = TimeUnit.DAYS.toMillis(7);
    private static final long MIN_USAGE = TimeUnit.MINUTES.toMillis(1);

    static final List<String> KNOWN = Collections.unmodifiableList(Arrays.asList(
            "com.instagram.android", "com.zhiliaoapp.musically", "com.google.android.youtube",
            "com.twitter.android", "com.facebook.katana", "com.snapchat.android", "com.reddit.frontpage",
            "tv.twitch.android.app", "com.netflix.mediaclient", "com.pinterest", "com.discord"));

    public static final class App {
        public final String packageName;
        public final String label;
        public final Drawable icon;

        App(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    private DistractingApps() { }

    @NonNull
    @WorkerThread
    public static List<App> suggest(@NonNull Context context, int max) {
        PackageManager pm = context.getPackageManager();
        Set<String> excluded = ExemptPackages.resolveNeverBlocked(context);
        Map<String, Boolean> installed = new LinkedHashMap<>();
        for (ResolveInfo info : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            ApplicationInfo app = info.activityInfo.applicationInfo;
            if (context.getPackageName().equals(app.packageName) || excluded.contains(app.packageName)) continue;
            installed.put(app.packageName, isLeisure(app));
        }
        Map<String, Long> usage = Collections.emptyMap();
        if (UsageAccess.hasUsageAccess(context)) {
            long now = System.currentTimeMillis();
            usage = new UsageStatsRepository(context).foregroundMillis(now - USAGE_WINDOW, now);
        }
        List<App> out = new ArrayList<>();
        for (String pkg : rank(installed, usage, max)) {
            App app = load(context, pkg);
            if (app != null) out.add(app);
        }
        return out;
    }

    /** Nombre e icono de una app, o null si ya no está. */
    @androidx.annotation.Nullable
    @WorkerThread
    public static App load(@NonNull Context context, @NonNull String packageName) {
        PackageManager pm = context.getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            return new App(packageName, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** @param installed paquete → es de ocio. Primero las usadas, después las conocidas y las de ocio. */
    @NonNull
    static List<String> rank(@NonNull Map<String, Boolean> installed, @NonNull Map<String, Long> usageMillis,
                             int max) {
        List<String> used = new ArrayList<>();
        for (String pkg : installed.keySet()) {
            Long millis = usageMillis.get(pkg);
            if (millis != null && millis >= MIN_USAGE) used.add(pkg);
        }
        used.sort((a, b) -> Long.compare(usageMillis.get(b), usageMillis.get(a)));
        Set<String> ranked = new LinkedHashSet<>(used);
        for (String pkg : KNOWN) if (installed.containsKey(pkg)) ranked.add(pkg);
        for (Map.Entry<String, Boolean> e : installed.entrySet()) if (e.getValue()) ranked.add(e.getKey());
        List<String> out = new ArrayList<>(ranked);
        return out.size() > max ? out.subList(0, max) : out;
    }

    private static boolean isLeisure(ApplicationInfo app) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        return app.category == ApplicationInfo.CATEGORY_SOCIAL || app.category == ApplicationInfo.CATEGORY_VIDEO
                || app.category == ApplicationInfo.CATEGORY_GAME;
    }
}
