package com.example.bbettercalendar.ui.blocking;

import android.content.Context;
import android.content.res.Resources;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.style.TextAppearanceSpan;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitSpec;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.TimeZone;

/** Los textos de la pestaña Bloqueo y de su hoja: duraciones, reglas y estados (D-B05). */
public final class BlockingTexts {

    private final Context context;
    private final Resources res;

    public BlockingTexts(@NonNull Context context) {
        this.context = context;
        this.res = context.getResources();
    }

    /** «12 min», «3 h», «2 h 14 m». */
    public String duration(int minutes) {
        int m = Math.max(0, minutes);
        if (m < 60) return res.getString(R.string.blocking_duration_min, m);
        if (m % 60 == 0) return res.getString(R.string.blocking_duration_h, m / 60);
        return res.getString(R.string.blocking_duration_h_m, m / 60, m % 60);
    }

    /** «20 min cada hora», «30 min cada 2 h», «3 h al día». */
    public String rule(LimitSpec l) {
        String time = duration(l.minutes());
        if (l.periodHours() == 1) return res.getString(R.string.blocking_rule_every_hour, time);
        if (l.periodHours() >= 24) return res.getString(R.string.blocking_rule_day, time);
        return res.getString(R.string.blocking_rule_every_hours, time, l.periodHours());
    }

    /** «llevas 12 min», «quedan 4 min», «hasta las 17:00», «llevarías 18 min». Lo importante, destacado. */
    public CharSequence state(BlockingState.Line l, boolean big) {
        int strong = big ? R.style.TextAppearance_BBetter_Value : R.style.TextAppearance_BBetter_BodyStrong;
        switch (l.kind) {
            case PAUSED: {
                String text = until(l.releaseAtMillis, R.string.blocking_state_until,
                        R.string.blocking_state_until_tomorrow);
                return span(text, text, R.style.TextAppearance_BBetter_Blocking_Paused);
            }
            case LEFT: {
                String time = duration(l.minutes);
                return span(res.getQuantityString(R.plurals.blocking_state_left, l.minutes, l.minutes, time),
                        time, strong);
            }
            case WOULD:
                return withTime(R.string.blocking_state_would, l.minutes, strong);
            case IDLE:
                return res.getString(R.string.blocking_state_idle);
            default:
                return withTime(R.string.blocking_state_used, l.minutes, strong);
        }
    }

    /** Subtítulo de una app: «Hoy 41 min · media 52 min al día». */
    public String usage(BlockingState.Row row, boolean usageAccess) {
        if (!usageAccess) return res.getString(R.string.blocking_usage_unknown);
        String today = duration(row.todayMinutes);
        String text = row.averageMinutes <= 0 ? res.getString(R.string.blocking_usage_today, today)
                : res.getString(R.string.blocking_usage_today_avg, today, duration(row.averageMinutes));
        // Si no cabe en una línea, que se parta entre «hoy» y «media», no dentro de «1 h 12 m».
        return text.replace(' ', '\u00A0').replace("\u00B7\u00A0", "\u00B7 ");
    }

    /** Texto con la hora de vuelta, o el de «mañana» si cae en otro día. */
    public String until(long releaseAtMillis, @StringRes int atHour, @StringRes int tomorrow) {
        LimitClock clock = LimitClocks.current();
        LocalDate today = Instant.ofEpochMilli(clock.nowMillis()).atZone(clock.zone()).toLocalDate();
        LocalDate day = Instant.ofEpochMilli(releaseAtMillis).atZone(clock.zone()).toLocalDate();
        return day.isAfter(today) ? res.getString(tomorrow) : res.getString(atHour, time(releaseAtMillis));
    }

    private String time(long millis) {
        java.text.DateFormat format = DateFormat.getTimeFormat(context);
        format.setTimeZone(TimeZone.getTimeZone(LimitClocks.current().zone()));
        return format.format(new Date(millis));
    }

    private CharSequence withTime(@StringRes int text, int minutes, int appearance) {
        String time = duration(minutes);
        return span(res.getString(text, time), time, appearance);
    }

    private CharSequence span(String text, String part, int appearance) {
        SpannableString out = new SpannableString(text);
        int at = text.indexOf(part);
        if (at >= 0) {
            out.setSpan(new TextAppearanceSpan(context, appearance), at, at + part.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out;
    }
}
