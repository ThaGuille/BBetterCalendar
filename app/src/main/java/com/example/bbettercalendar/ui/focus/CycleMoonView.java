package com.example.bbettercalendar.ui.focus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.helpers.FontHelper;

/**
 * La «luna» del modo ciclos: un círculo pequeño sobre las 6 en punto del anillo grande, con un tramo por
 * ronda ({@link CycleProgress}) y «2/4» dentro. Late con la llama del anillo grande, más tenue y en azul: la
 * toma de {@link FocusRingView} en vez de calcular otra, así que no cuesta ni un fotograma más.
 */
public class CycleMoonView extends View {

    // En dp, sobre una caja de 84: disco que tapa el anillo grande, radio y trazo de los tramos.
    private static final float DISC_RADIUS = 42f;
    private static final float RADIUS = 33f;
    private static final float STROKE = 5f;
    private static final float GAP = 3.5f;
    private static final float LABEL_SP = 19f;
    /** Ancho máximo del «2/4» como parte del diámetro interior. */
    private static final float LABEL_WIDTH = 0.8f;

    private static final float FLAME_SHARE = 0.62f;
    private static final float FLAME_TURN_DEGREES = 28f;
    private static final float TRACK_ALPHA = 0.2f;
    private static final float PAUSED_ALPHA = 0.45f;
    /** Recién empezada, la ronda ya enseña un punto. */
    private static final float MIN_FILL = 0.02f;

    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flamePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final RectF arcBounds = new RectF();
    private final float density;
    private final float labelSize;
    private final int color;
    private final int trackColor;

    @Nullable private FocusRingView ring;
    @Nullable private CycleProgress progress;
    private boolean paused;

    public CycleMoonView(@NonNull Context context) {
        this(context, null);
    }

    public CycleMoonView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        labelSize = LABEL_SP * getResources().getDisplayMetrics().scaledDensity;
        color = ContextCompat.getColor(context, R.color.bb_sanct_cycle);
        trackColor = ColorUtils.setAlphaComponent(color, Math.round(255 * TRACK_ALPHA));
        discPaint.setColor(ContextCompat.getColor(context, R.color.bb_sanct_surface));
        flamePaint.setColor(color);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStrokeWidth(STROKE * density);
        labelPaint.setColor(ContextCompat.getColor(context, R.color.bb_sanct_on_surface));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(FontHelper.appTypeface(context, 700));
        labelPaint.setFontFeatureSettings("tnum");
    }

    /** El anillo grande, de donde sale la llama; null al destruir la vista. */
    void follow(@Nullable FocusRingView source) {
        if (ring != null) {
            ring.setFlameFollower(null);
        }
        ring = source;
        if (source != null) {
            source.setFlameFollower(this);
        }
    }

    void show(@NonNull CycleProgress value, boolean isPaused) {
        progress = value;
        paused = isPaused;
        setContentDescription(value.total > 0
                ? getResources().getString(R.string.focus_moon_desc, value.round, value.total)
                : getResources().getString(R.string.focus_moon_desc_endless, value.round));
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (progress == null) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float disc = Math.min(DISC_RADIUS * density, Math.min(cx, cy));
        canvas.drawCircle(cx, cy, disc, discPaint);
        if (ring != null) {
            box.set(cx - disc, cy - disc, cx + disc, cy + disc);
            canvas.save();
            canvas.rotate(FLAME_TURN_DEGREES, cx, cy); // que no se lea como una copia
            ring.drawFlame(canvas, box, flamePaint, FLAME_SHARE);
            canvas.restore();
        }
        drawSegments(canvas, cx, cy);
        drawLabel(canvas, cx, cy);
    }

    private void drawSegments(Canvas canvas, float cx, float cy) {
        float r = RADIUS * density;
        arcBounds.set(cx - r, cy - r, cx + r, cy + r);
        int n = progress.segments;
        // Los remates redondos sobresalen medio trazo por lado: el hueco los descuenta.
        float gap = n > 1 ? (float) Math.toDegrees((STROKE + GAP) * density / r) : 0f;
        float slot = 360f / n;
        float sweep = slot - gap;
        for (int i = 0; i < n; i++) {
            float start = -90f + i * slot + gap / 2f;
            arcPaint.setColor(trackColor);
            canvas.drawArc(arcBounds, start, sweep, false, arcPaint);
            float filled = i < progress.done ? 1f : i > progress.done ? 0f : progress.fraction;
            if (filled <= 0f) {
                continue;
            }
            boolean current = i == progress.done;
            arcPaint.setColor(paused && current
                    ? ColorUtils.setAlphaComponent(color, Math.round(255 * PAUSED_ALPHA)) : color);
            canvas.drawArc(arcBounds, start, sweep * Math.max(MIN_FILL, filled), false, arcPaint);
        }
    }

    private void drawLabel(Canvas canvas, float cx, float cy) {
        String label = progress.label();
        labelPaint.setTextSize(labelSize);
        float room = (2 * RADIUS - STROKE) * density * LABEL_WIDTH;
        float width = labelPaint.measureText(label);
        if (width > room) {
            labelPaint.setTextSize(labelSize * room / width);
        }
        canvas.drawText(label, cx, cy - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint);
    }
}
