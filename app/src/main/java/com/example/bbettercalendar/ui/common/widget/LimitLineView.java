package com.example.bbettercalendar.ui.common.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;

import com.example.bbettercalendar.R;
import com.google.android.material.progressindicator.LinearProgressIndicator;

/**
 * Una línea de límite: la regla a la izquierda, el estado a la derecha y la barra debajo. Dos tamaños
 * (el grande es el de «Todo el móvil») y tres tonos. Con la letra del sistema muy grande el estado baja a
 * una segunda línea en vez de cortarse.
 */
public class LimitLineView extends LinearLayout {

    public enum Tone { NORMAL, PAUSED, OFF }

    private static final int MAX = 1000;
    private static final float STACK_FONT_SCALE = 1.3f;

    private final TextView rule;
    private final TextView state;
    private final View lock;
    private final LinearProgressIndicator bar;

    public LimitLineView(@NonNull Context context) {
        this(context, null);
    }

    public LimitLineView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        inflate(context, R.layout.view_limit_line, this);
        rule = findViewById(R.id.limitLineRule);
        state = findViewById(R.id.limitLineState);
        lock = findViewById(R.id.limitLineLock);
        bar = findViewById(R.id.limitLineBar);
        if (getResources().getConfiguration().fontScale > STACK_FONT_SCALE) {
            LinearLayout header = findViewById(R.id.limitLineHeader);
            header.setOrientation(VERTICAL);
            header.setGravity(android.view.Gravity.START);
            rule.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        setBig(false);
    }

    /** Tamaño de «Todo el móvil»: letra de título y barra de 10dp. */
    public void setBig(boolean big) {
        TextViewCompat.setTextAppearance(rule, big ? R.style.TextAppearance_BBetter_BodyStrong
                : R.style.TextAppearance_BBetter_Label);
        TextViewCompat.setTextAppearance(state, R.style.TextAppearance_BBetter_Label);
        bar.setTrackThickness(getResources().getDimensionPixelSize(
                big ? R.dimen.blocking_bar_big : R.dimen.blocking_bar));
    }

    /** @param progress parte gastada, 0..1 */
    public void bind(@NonNull CharSequence ruleText, @NonNull CharSequence stateText, float progress,
                     @NonNull Tone tone) {
        rule.setText(ruleText);
        state.setText(stateText);
        lock.setVisibility(tone == Tone.PAUSED ? VISIBLE : GONE);
        rule.setAlpha(tone == Tone.OFF ? 0.7f : 1f);
        state.setAlpha(tone == Tone.OFF ? 0.7f : 1f);
        int color = tone == Tone.PAUSED ? R.color.bb_danger
                : tone == Tone.OFF ? R.color.bb_on_surface_muted : R.color.bb_accent_reward;
        bar.setIndicatorColor(ContextCompat.getColor(getContext(), color));
        bar.setAlpha(tone == Tone.OFF ? 0.6f : 1f);
        bar.setProgressCompat(Math.round(MAX * Math.max(0f, Math.min(1f, progress))), false);
        setContentDescription(ruleText + ", " + stateText);
    }
}
