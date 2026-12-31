package com.example.bbettercalendar.helpers;

import android.content.Context;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.example.bbettercalendar.R;

/**
 * Text or icon colour over a fill the app does not choose (a phone calendar, an item of the week view). In every
 * mode one of {@code bb_on_surface} and {@code bb_surface} is light and the other dark: the one that reads better wins.
 */
public final class ContrastText {

    private ContrastText() { }

    @ColorInt
    public static int over(@NonNull Context context, @ColorInt int fill) {
        int opaque = ColorUtils.setAlphaComponent(fill, 255);
        int text = ContextCompat.getColor(context, R.color.bb_on_surface);
        int surface = ContextCompat.getColor(context, R.color.bb_surface);
        return ColorUtils.calculateContrast(text, opaque) >= ColorUtils.calculateContrast(surface, opaque)
                ? text : surface;
    }
}
