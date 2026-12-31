package com.example.bbettercalendar.blocking;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.style.TextAppearanceSpan;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.ContextCompat;

import com.example.bbettercalendar.MainActivity;
import com.example.bbettercalendar.R;
import com.example.bbettercalendar.configuration.AppearancePrefs;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * La portada de pausa: infla {@code view_block_cover} y la rellena con una decisión. La usan el servicio de
 * accesibilidad (como capa sobre la app) y la galería de depuración (como pantalla). Hilo principal.
 */
public final class BlockCover {

    /** Más iconos no caben en una fila; el resto se abre desde el lanzador. */
    private static final int MAX_ALLOWED_APPS = 5;

    /** Botones de la portada. */
    public interface Actions {
        void onClose();

        /** Abrir una app permitida o BBetter en Focus. */
        void onOpen(@NonNull Intent intent);
    }

    private final Context context;

    public BlockCover(@NonNull Context base) {
        // u23: el contexto del servicio no tiene el tema de la app; se envuelve para que los ?attr resuelvan.
        // Tampoco sabe si se ha elegido día o noche.
        this.context = new ContextThemeWrapper(AppearancePrefs.themed(base), R.style.Theme_BBetter);
    }

    /**
     * @param allowed paquetes que siguen abiertos con el móvil en pausa (solo se pintan los que se pueden abrir)
     */
    @NonNull
    public View create(@NonNull String packageName, @NonNull BlockDecisionEngine.Decision decision,
                       @NonNull Collection<String> allowed, @NonNull Actions actions) {
        CoverContent content = CoverContent.of(decision);
        View view = LayoutInflater.from(context).inflate(R.layout.view_block_cover, null);
        ((ImageView) view.findViewById(R.id.block_cover_lock)).setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.bb_primary_bright)));
        show(view, R.id.block_cover_app, content.showsApp());
        if (content.showsApp()) bindApp(view, packageName);
        text(view, R.id.block_cover_title, title(content));
        text(view, R.id.block_cover_subtitle, subtitle(content));
        show(view, R.id.block_cover_note, content.kind != CoverContent.Kind.FOCUS);
        if (content.kind != CoverContent.Kind.FOCUS) text(view, R.id.block_cover_note, note(content));
        text(view, R.id.block_cover_hint, context.getString(content.pauseSpent
                ? R.string.blocking_cover_pause_spent : R.string.blocking_cover_pause_left));
        refreshTime(view, decision);
        bindFigures(view, content);
        show(view, R.id.block_cover_allowed, content.showsAllowedApps() && bindAllowed(view, allowed, actions));
        View focus = view.findViewById(R.id.block_cover_focus);
        focus.setVisibility(content.offersFocus() ? View.VISIBLE : View.GONE);
        focus.setOnClickListener(v -> actions.onOpen(openFocus()));
        show(view, R.id.block_cover_open, content.offersBBetter());
        view.findViewById(R.id.block_cover_open).setOnClickListener(v -> actions.onOpen(openFocus()));
        show(view, R.id.block_cover_close, content.offersClose());
        view.findViewById(R.id.block_cover_close).setOnClickListener(v -> actions.onClose());
        return view;
    }

    /** Concentración: pone al día lo que queda y la frase. En una pausa por límite no cambia nada. */
    public void refreshTime(@NonNull View view, @NonNull BlockDecisionEngine.Decision decision) {
        CoverContent content = CoverContent.of(decision);
        boolean timed = content.kind == CoverContent.Kind.FOCUS && content.releaseAtMillis > 0L;
        int minutes = timed ? CoverTime.minutesLeft(System.currentTimeMillis(), content.releaseAtMillis) : 0;
        show(view, R.id.block_cover_time, timed);
        if (timed) text(view, R.id.block_cover_time, timeLeft(minutes));
        boolean lastMinute = timed && minutes <= 1;
        text(view, R.id.block_cover_phrase, phrase(content, lastMinute));
        // A falta de un minuto la pausa ya no viene a cuento.
        show(view, R.id.block_cover_hint, content.kind == CoverContent.Kind.FOCUS && !lastMinute);
    }

    private Intent openFocus() {
        return new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_FOCUS, true);
    }

    // ---------------------------------------------------------------- textos

    private String timeLeft(int minutes) {
        if (minutes <= 1) return context.getString(R.string.blocking_cover_last_minute);
        int first = minutes >= 60 ? minutes / 60 : minutes;
        return context.getResources().getQuantityString(R.plurals.blocking_cover_time_left, first, first,
                duration(minutes));
    }

    // La frase del usuario vale para todas; sin ella, una por situación.
    private String phrase(CoverContent c, boolean lastMinute) {
        String own = BlockingSettings.getCoverPhrase(context);
        if (!own.isEmpty()) return own;
        if (c.kind == CoverContent.Kind.FOCUS) {
            return context.getString(lastMinute ? R.string.blocking_cover_phrase_last
                    : R.string.blocking_cover_phrase_focus);
        }
        if (c.isWholeDay()) return context.getString(R.string.blocking_cover_phrase_day);
        return context.getString(c.kind == CoverContent.Kind.PHONE ? R.string.blocking_cover_phrase_phone
                : R.string.blocking_cover_phrase_app);
    }

    private String title(CoverContent c) {
        switch (c.kind) {
            case FOCUS:
                return context.getString(R.string.block_cover_focus_title);
            case PHONE:
                return context.getString(R.string.blocking_cover_title_phone);
            default:
                return context.getString(c.isWholeDay() ? R.string.blocking_cover_title_day
                        : R.string.blocking_cover_title_app);
        }
    }

    private String subtitle(CoverContent c) {
        if (c.kind == CoverContent.Kind.FOCUS) {
            return c.releaseAtMillis <= 0L ? context.getString(R.string.block_cover_finish_pomodoro)
                    : context.getString(R.string.blocking_cover_ends_at,
                            DateFormat.getTimeFormat(context).format(new Date(c.releaseAtMillis)));
        }
        String limit = duration(c.limitMinutes);
        switch (c.span) {
            case HOUR:
                return context.getString(R.string.blocking_cover_used_hour, limit);
            case DAY:
                return context.getString(R.string.blocking_cover_used_day, limit);
            default:
                return context.getString(R.string.blocking_cover_used_hours, limit, c.periodHours);
        }
    }

    // D-B05, sin cuenta atrás: "Vuelve a las 17:00" o "Vuelve mañana". La hora sale del reloj vigente
    // (sustituible en debug) y se formatea en su zona con el formato de hora del usuario (12 / 24 h).
    private String note(CoverContent c) {
        LimitClock clock = LimitClocks.current();
        if (CoverNote.returnsTomorrow(clock.nowMillis(), c.releaseAtMillis, clock.zone())) {
            return context.getString(R.string.blocking_cover_back_tomorrow);
        }
        java.text.DateFormat format = DateFormat.getTimeFormat(context);
        format.setTimeZone(TimeZone.getTimeZone(clock.zone()));
        return context.getString(R.string.blocking_cover_back_at, format.format(new Date(c.releaseAtMillis)));
    }

    private String duration(int minutes) {
        if (minutes < 60) return context.getString(R.string.blocking_duration_min, minutes);
        if (minutes % 60 == 0) return context.getString(R.string.blocking_duration_h, minutes / 60);
        return context.getString(R.string.blocking_duration_h_m, minutes / 60, minutes % 60);
    }

    // ---------------------------------------------------------------- piezas

    private void bindApp(View view, String packageName) {
        PackageManager pm = context.getPackageManager();
        ImageView icon = view.findViewById(R.id.block_cover_app_icon);
        String label = packageName;
        try {
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            label = pm.getApplicationLabel(info).toString();
            icon.setImageDrawable(pm.getApplicationIcon(info));
        } catch (PackageManager.NameNotFoundException e) {
            icon.setVisibility(View.GONE);
        }
        text(view, R.id.block_cover_app_label, label);
    }

    private void bindFigures(View view, CoverContent c) {
        show(view, R.id.block_cover_figures, c.showsFigures());
        if (!c.showsFigures()) return;
        show(view, R.id.block_cover_period, c.showsPeriodFigure());
        show(view, R.id.block_cover_period_divider, c.showsPeriodFigure());
        text(view, R.id.block_cover_period_label, c.span == CoverContent.Span.HOURS
                ? context.getString(R.string.blocking_cover_these_hours, c.periodHours)
                : context.getString(R.string.blocking_cover_this_hour));
        text(view, R.id.block_cover_period_value, figure(c.periodMinutes, c.limitMinutes));
        text(view, R.id.block_cover_today_value, figure(c.todayMinutes, c.todayLimitMinutes));
        text(view, R.id.block_cover_pauses_value, String.valueOf(c.pausesToday));
    }

    /** «20 / 20 m», «49 m», «2 h 26 / 3 h»: en una línea, los números usados en grande y el resto en pequeño. */
    private CharSequence figure(int used, int limit) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (used >= 60) {
            out.append(String.valueOf(used / 60));
            small(out, context.getString(R.string.blocking_cover_hours_unit));
            if (used % 60 != 0) out.append(" ").append(String.valueOf(used % 60));
        } else {
            out.append(String.valueOf(used));
        }
        boolean minutesOnly = used < 60 && limit <= 60;
        if (limit <= 0) {
            if (used < 60) small(out, context.getString(R.string.blocking_cover_minutes_unit));
        } else if (minutesOnly) {
            small(out, context.getString(R.string.blocking_cover_of_limit, limit
                    + context.getString(R.string.blocking_cover_minutes_unit)));
        } else {
            if (used < 60) small(out, context.getString(R.string.blocking_cover_minutes_unit));
            small(out, context.getString(R.string.blocking_cover_of_limit, limit % 60 == 0
                    ? limit / 60 + context.getString(R.string.blocking_cover_hours_unit)
                    : limit + context.getString(R.string.blocking_cover_minutes_unit)));
        }
        return out;
    }

    private void small(SpannableStringBuilder out, String text) {
        int from = out.length();
        out.append(text);
        out.setSpan(new TextAppearanceSpan(context, R.style.TextAppearance_BBetter_Blocking_CoverLimit),
                from, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private boolean bindAllowed(View view, Collection<String> allowed, Actions actions) {
        LinearLayout row = view.findViewById(R.id.block_cover_allowed_apps);
        PackageManager pm = context.getPackageManager();
        int size = context.getResources().getDimensionPixelSize(R.dimen.blocking_touch);
        int padding = (size - context.getResources().getDimensionPixelSize(R.dimen.blocking_icon)) / 2;
        for (String pkg : sorted(allowed)) {
            if (row.getChildCount() >= MAX_ALLOWED_APPS) break;
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) continue;
            try {
                Drawable drawable = pm.getApplicationIcon(pkg);
                CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                ImageView icon = new ImageView(context);
                icon.setImageDrawable(drawable);
                icon.setPadding(padding, padding, padding, padding);
                icon.setContentDescription(context.getString(R.string.blocking_cover_open_cd, label));
                icon.setOnClickListener(v -> actions.onOpen(launch));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                if (row.getChildCount() == 0) lp.setMarginStart(-padding);
                row.addView(icon, lp);
            } catch (PackageManager.NameNotFoundException ignored) {
                // Desinstalada: no se enseña.
            }
        }
        return row.getChildCount() > 0;
    }

    /** Orden fijo: los conjuntos de preferencias no lo tienen y los iconos no deben cambiar de sitio. */
    @VisibleForTesting
    static List<String> sorted(Collection<String> packages) {
        List<String> out = new ArrayList<>(packages);
        Collections.sort(out);
        return out;
    }

    private static void text(View root, int id, CharSequence text) {
        ((TextView) root.findViewById(id)).setText(text);
    }

    private static void show(View root, int id, boolean visible) {
        root.findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
