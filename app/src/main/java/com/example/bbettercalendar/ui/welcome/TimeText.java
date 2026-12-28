package com.example.bbettercalendar.ui.welcome;

import android.content.Context;
import android.text.format.DateFormat;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.welcome.SessionTimes;

import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

/** Las horas de la bienvenida, escritas como las tiene la persona en su móvil (12 o 24 h). */
public final class TimeText {

    private TimeText() { }

    @NonNull
    static String of(@NonNull Context context, int minutes) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, minutes / 60);
        c.set(Calendar.MINUTE, minutes % 60);
        return DateFormat.getTimeFormat(context).format(c.getTime());
    }

    /** «Te avisamos hoy a las 18:00». Sin nada programado no dice nada. */
    public static void toastKept(@NonNull Context context, @Nullable Long when) {
        if (when == null) return;
        boolean today = SessionTimes.isToday(when, System.currentTimeMillis(), TimeZone.getDefault());
        String time = DateFormat.getTimeFormat(context).format(new Date(when));
        Toast.makeText(context, context.getString(
                today ? R.string.welcome_kept_today : R.string.welcome_kept_tomorrow, time), Toast.LENGTH_LONG).show();
    }
}
