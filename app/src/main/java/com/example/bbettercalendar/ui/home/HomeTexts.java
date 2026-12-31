package com.example.bbettercalendar.ui.home;

import android.content.Context;
import android.text.format.DateFormat;

import androidx.annotation.NonNull;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Saludo, fechas y horas de Inicio: «Mañana, a las 10:00», «hasta la 1:25», «Atrasada, de ayer». */
final class HomeTexts {

    private static final int MORNING = 6;
    private static final int AFTERNOON = 14;
    private static final int NIGHT = 21;

    private HomeTexts() { }

    /** «Buenos días» de 6 a 14, «Buenas tardes» hasta las 21 y «Buenas noches» el resto. */
    @StringRes
    @VisibleForTesting
    static int greetingOf(int hourOfDay) {
        if (hourOfDay < MORNING || hourOfDay >= NIGHT) return R.string.home_greeting_night;
        return hourOfDay < AFTERNOON ? R.string.home_greeting_morning : R.string.home_greeting_afternoon;
    }

    @NonNull
    static String greeting(@NonNull Context ctx, @NonNull String name) {
        String hello = ctx.getString(greetingOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)));
        return name.isEmpty() ? hello : ctx.getString(R.string.home_greeting_name, hello, name);
    }

    /** «Jueves, 15 de octubre». */
    @NonNull
    static String today() {
        return capital(format("EEEEdMMMM", System.currentTimeMillis()));
    }

    /** La hora como la enseña el móvil: «9:00» o «9:00 a. m.». */
    @NonNull
    static String clock(@NonNull Context ctx, long millis) {
        return DateFormat.getTimeFormat(ctx).format(new Date(millis));
    }

    /** «a las 9:00», «a la 1:30». */
    @NonNull
    static String at(@NonNull Context ctx, long millis) {
        return withHour(ctx, R.plurals.home_at, millis);
    }

    /** «hasta las 9:25». */
    @NonNull
    static String until(@NonNull Context ctx, long millis) {
        return withHour(ctx, R.plurals.home_until, millis);
    }

    @NonNull
    private static String withHour(@NonNull Context ctx, @PluralsRes int text, long millis) {
        int hour = calendar(millis).get(Calendar.HOUR_OF_DAY);
        if (!DateFormat.is24HourFormat(ctx)) hour = hour % 12 == 0 ? 12 : hour % 12;
        return ctx.getResources().getQuantityString(text, hour, clock(ctx, millis));
    }

    /** Una tarea sin hora se guarda a las 0:00. */
    static boolean hasTime(long millis) {
        Calendar cal = calendar(millis);
        return millis > 0L && (cal.get(Calendar.HOUR_OF_DAY) != 0 || cal.get(Calendar.MINUTE) != 0);
    }

    @NonNull
    @VisibleForTesting
    static String daySkeleton(long days) {
        // Desde una semana el día de la semana repite el de hoy: va con su fecha.
        return days >= 7 ? "EEEEdMMMM" : "EEEE";
    }

    /** «Mañana, a las 10:00»; antes de una semana, «Lunes, a las 10:00»; después, con la fecha. */
    @NonNull
    static String dayAndTime(@NonNull Context ctx, long millis) {
        long days = daysFromToday(millis, System.currentTimeMillis());
        String day = days == 0 ? ctx.getString(R.string.home_day_today)
                : days == 1 ? ctx.getString(R.string.home_day_tomorrow) : capital(format(daySkeleton(days), millis));
        return hasTime(millis) ? ctx.getString(R.string.home_day_and_time, day, at(ctx, millis)) : day;
    }

    /** «Atrasada, de ayer», «Atrasada, del 12 de octubre» o, en una serie, «Atrasada, 3 días». */
    @NonNull
    static String overdue(@NonNull Context ctx, @NonNull CalendarEntry entry) {
        int missed = entry.getSeriesMissedCount();
        if (missed > 1) return ctx.getResources().getQuantityString(R.plurals.home_overdue_days, missed, missed);
        if (daysFromToday(entry.getStartMillis(), System.currentTimeMillis()) == -1) {
            return ctx.getString(R.string.home_overdue_yesterday);
        }
        return ctx.getString(R.string.home_overdue_from, format("dMMMM", entry.getStartMillis()));
    }

    /** Días de calendario entre {@code now} y {@code millis}, con los cambios de hora contados. */
    @VisibleForTesting
    static long daysFromToday(long millis, long now) {
        return Math.round((startOfDay(millis) - startOfDay(now)) / (24d * 60 * 60 * 1000));
    }

    private static long startOfDay(long millis) {
        Calendar cal = calendar(millis);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    @NonNull
    private static Calendar calendar(long millis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(millis);
        return cal;
    }

    @NonNull
    private static String format(@NonNull String skeleton, long millis) {
        Locale locale = Locale.getDefault();
        return new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
                .format(new Date(millis));
    }

    @NonNull
    private static String capital(@NonNull String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(Locale.getDefault()) + text.substring(1);
    }
}
