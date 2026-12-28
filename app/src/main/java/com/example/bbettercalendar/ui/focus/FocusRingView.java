package com.example.bbettercalendar.ui.focus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.widget.RingPainter;

import java.nio.ByteBuffer;

/**
 * Focus hero ring, «Calm Focus Sanctuary» (.stitch/html/01b-01d): a living light behind a thin
 * track and a round-capped arc that grows with the session, from 12 o'clock clockwise.
 *
 * <pre>
 *   FOCUS   amber arc, amber light that brightens as the session fills
 *   REST    sage → light sage arc, the same light in sage, slower
 *   PAUSED  the FOCUS arc at 45 %, light at a third, slowing down to a stop
 * </pre>
 *
 * Track and arc are painted by the shared {@link RingPainter} (mejora-visual u6), the same one the
 * play buttons use; this view adds the light. Its shape comes from {@link FocusFlame}: a small alpha
 * map, tinted and scaled up on each draw. {@link #setBreathing(boolean)} sets it in motion (about 30
 * frames a second, only while the view is on screen and the system animations are on; otherwise the
 * light is a still flame). {@link #sweepIn()} grows the arc when a session starts.
 */
public class FocusRingView extends View {

    public enum Mode { FOCUS, REST, PAUSED }

    // Proportions of the html: 270px ring box, r = 118, track 6, arc 7. The light fills the box and
    // fades out before the ring.
    private static final float RING_RADIUS_OF_SIZE = 118f / 270f;
    private static final float PAUSED_ARC_ALPHA = 0.45f;
    private static final float PAUSED_LIGHT_LEVEL = 1f / 3f;

    /** Alpha of the amber centre at the start of a session and on a full ring. */
    private static final float AMBER_ALPHA_START = 0.18f;
    private static final float AMBER_ALPHA_FULL = 0.45f;
    /** Alpha of the sage centre while resting (steady). */
    private static final float SAGE_ALPHA = 0.24f;
    /** The breathing takes the light from this share of its alpha to all of it. */
    private static final float BREATH_MIN = 0.72f;

    /** Seconds of flame per second of clock, while concentrating (chosen by the user) and resting. */
    private static final float PACE_FOCUS = 1.35f;
    private static final float PACE_REST = PACE_FOCUS * 0.7f;
    /** Moment of the flame shown first, and always with the animations off: a well-shaped star. */
    private static final double FLAME_START_S = 20;
    /** Time constant (s) of the changes of mode: pause, resume, rest. */
    private static final float SETTLE_S = 0.6f;
    private static final float SETTLED = 0.004f;
    /** Waited before asking for the next vsync: 30 frames a second at 60 Hz, up to 40 at 120 Hz. */
    private static final long FRAME_DELAY_MS = 25L;
    private static final long MAX_STEP_MS = 100L;

    private final RingPainter ring;
    private final Paint flamePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint sageGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final FocusFlame flame = new FocusFlame();
    private final byte[] flameAlpha = new byte[FocusFlame.SIZE * FocusFlame.SIZE];
    private final ByteBuffer flameBuffer = ByteBuffer.wrap(flameAlpha);
    private final Bitmap flameMap =
            Bitmap.createBitmap(FocusFlame.SIZE, FocusFlame.SIZE, Bitmap.Config.ALPHA_8);
    private final RectF flameBounds = new RectF();

    @ColorInt private final int amber;
    @ColorInt private final int sage;
    @ColorInt private final int sageGlow;

    private Mode mode = Mode.FOCUS;
    private float progress = 0f;

    private boolean breathingWanted;
    private boolean onScreen;
    private boolean framePosted;
    private long lastFrameMs;
    private double flameTime = FLAME_START_S;
    /** Eased towards the values of the mode: brightness, speed of the flame, amber (0) to sage (1). */
    private float level = 1f;
    private float pace = 0f;
    private float sageMix = 0f;

    private final Runnable frame = this::onFrame;

    public FocusRingView(@NonNull Context context) {
        this(context, null);
    }

    public FocusRingView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        amber = ContextCompat.getColor(context, R.color.bb_sanct_primary);
        sage = ContextCompat.getColor(context, R.color.bb_sanct_sage);
        sageGlow = ContextCompat.getColor(context, R.color.bb_sanct_glow_sage);

        float density = getResources().getDisplayMetrics().density;
        ring = new RingPainter(context);
        ring.setTrackColor(ContextCompat.getColor(context, R.color.bb_sanct_track));
        ring.setStrokeWidths(6f * density, 7f * density);
        ring.setVivid(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        renderFlame();
    }

    /** Fraction of the ring drawn, 0..1 (elapsed progress; 1 = full ring). */
    public void setProgress(float fraction) {
        float f = Math.max(0f, Math.min(1f, fraction));
        if (f != progress) {
            progress = f;
            invalidate();
        }
    }

    public void setMode(@NonNull Mode newMode) {
        if (newMode != mode) {
            mode = newMode;
            updateShaders(getWidth(), getHeight());
            onLightChanged();
        }
    }

    /** Grows the arc from nothing to its value (a session starts). */
    public void sweepIn() {
        ring.startSweep(this);
    }

    /** The light moves while true (a still flame with the system animations off). */
    public void setBreathing(boolean on) {
        if (breathingWanted != on) {
            breathingWanted = on;
            onLightChanged();
        }
    }

    private float targetLevel() {
        return mode == Mode.PAUSED ? PAUSED_LIGHT_LEVEL : 1f;
    }

    private float targetPace() {
        return !breathingWanted ? 0f : mode == Mode.REST ? PACE_REST : PACE_FOCUS;
    }

    private float targetSageMix() {
        return mode == Mode.REST ? 1f : 0f;
    }

    /** Mode or motion changed: eases to it on screen, jumps to it otherwise. */
    private void onLightChanged() {
        if (canAnimate()) {
            startFrames();
        } else {
            jumpToTargets();
        }
        invalidate();
    }

    private void jumpToTargets() {
        level = targetLevel();
        pace = targetPace();
        sageMix = targetSageMix();
    }

    private boolean canAnimate() {
        return onScreen && getWidth() > 0 && Motion.enabled(getContext());
    }

    private void startFrames() {
        if (!framePosted && canAnimate()) {
            framePosted = true;
            lastFrameMs = AnimationUtils.currentAnimationTimeMillis();
            postOnAnimation(frame);
        }
    }

    private void stopFrames() {
        framePosted = false;
        removeCallbacks(frame);
    }

    private void onFrame() {
        framePosted = false;
        if (!canAnimate()) {
            jumpToTargets();
            invalidate();
            return;
        }
        long now = AnimationUtils.currentAnimationTimeMillis();
        float step = Math.min(MAX_STEP_MS, Math.max(0L, now - lastFrameMs)) / 1000f;
        lastFrameMs = now;
        float ease = 1f - (float) Math.exp(-step / SETTLE_S);
        level += (targetLevel() - level) * ease;
        pace += (targetPace() - pace) * ease;
        sageMix += (targetSageMix() - sageMix) * ease;
        flameTime += step * pace;
        renderFlame();
        invalidate();
        if (breathingWanted || !settled()) {
            framePosted = true;
            postOnAnimationDelayed(frame, FRAME_DELAY_MS);
        } else {
            jumpToTargets();
        }
    }

    private boolean settled() {
        return Math.abs(targetLevel() - level) < SETTLED
                && Math.abs(targetPace() - pace) < SETTLED
                && Math.abs(targetSageMix() - sageMix) < SETTLED;
    }

    private void renderFlame() {
        flame.render(flameTime, flameAlpha);
        flameBuffer.rewind();
        flameMap.copyPixelsFromBuffer(flameBuffer);
    }

    /** Covers attach / detach, the app going to the background and the screen turning off. */
    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        onScreen = visibility == VISIBLE;
        if (!onScreen) {
            stopFrames();
            jumpToTargets();
        } else if (breathingWanted) {
            startFrames();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        onScreen = false;
        stopFrames();
        jumpToTargets();
        ring.cancelSweep();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateShaders(w, h);
        if (breathingWanted) {
            startFrames();
        }
    }

    private void updateShaders(int w, int h) {
        if (w == 0 || h == 0) {
            return;
        }
        float cx = w / 2f;
        float cy = h / 2f;
        float size = Math.min(w, h);
        ring.setBounds(cx, cy, size * RING_RADIUS_OF_SIZE);

        boolean rest = mode == Mode.REST;
        ring.setRest(rest);
        ring.setArcAlpha(mode == Mode.PAUSED ? PAUSED_ARC_ALPHA : 1f);

        flameBounds.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        // Inner sage wash (bg-secondary/10 blur-2xl, 240/300 box), under every mode.
        sageGlowPaint.setShader(new RadialGradient(cx, cy, size * 0.4f,
                new int[]{sageGlow, ColorUtils.setAlphaComponent(sageGlow, 0)},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float light = level * (BREATH_MIN + (1f - BREATH_MIN) * FocusFlame.breath(flameTime));
        float amberAlpha = AMBER_ALPHA_START + (AMBER_ALPHA_FULL - AMBER_ALPHA_START) * progress;
        float centre = amberAlpha + (SAGE_ALPHA - amberAlpha) * sageMix;
        flamePaint.setColor(ColorUtils.blendARGB(amber, sage, sageMix));
        flamePaint.setAlpha(Math.round(255 * light * centre));
        canvas.drawBitmap(flameMap, null, flameBounds, flamePaint);
        sageGlowPaint.setAlpha(Math.round(255 * light));
        canvas.drawCircle(flameBounds.centerX(), flameBounds.centerY(), flameBounds.width() * 0.4f,
                sageGlowPaint);
        ring.draw(canvas, progress);
    }
}
