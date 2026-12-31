package com.example.bbettercalendar.ui.common.widget;

import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;

import androidx.annotation.NonNull;

/** Cifras de ancho fijo dentro de un texto, para que una cuenta atrás no lo mueva cada segundo. */
public final class TabularDigitsSpan extends MetricAffectingSpan {

    /** Las cifras tabulares de la letra vienen sueltas: se juntan un poco. */
    private static final float TIGHTEN_EM = -0.04f;

    @Override
    public void updateMeasureState(@NonNull TextPaint paint) {
        paint.setFontFeatureSettings("tnum");
        paint.setLetterSpacing(TIGHTEN_EM);
    }

    @Override
    public void updateDrawState(@NonNull TextPaint paint) {
        updateMeasureState(paint);
    }
}
