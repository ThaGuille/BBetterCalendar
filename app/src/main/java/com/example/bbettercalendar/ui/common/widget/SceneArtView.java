package com.example.bbettercalendar.ui.common.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.common.motion.Motion;

import java.lang.ref.SoftReference;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * El dibujo de una pantalla (Inicio), a sangre y fundido por abajo con {@code bb_surface}. El alto sale de las
 * proporciones del dibujo. Se decodifica al ancho de la vista (no entero) y fuera del hilo principal: hasta que
 * llega se ve el color del cielo. Lo ya decodificado se guarda mientras haya memoria, para que volver a la pestaña
 * no parpadee. Es decorativo: TalkBack no lo lee.
 */
public final class SceneArtView extends View {

    private static final int FADE_MS = 180;
    private static final float MELT_MIDDLE_ALPHA = 0.82f;
    /** Solo desde el hilo principal. Clave: dibujo, ancho y modo de noche. */
    private static final Map<String, SoftReference<Bitmap>> CACHE = new HashMap<>();
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "scene-art");
        thread.setDaemon(true);
        return thread;
    });

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint artPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint meltPaint = new Paint();
    private final RectF artBounds = new RectF();
    private final int artRes;
    private final int skyColor;
    private final int surfaceColor;
    private final float meltStart;
    private final float meltEnd;
    private final int maxHeight;
    private int artWidth;
    private int artHeight;
    @Nullable private Bitmap art;
    @Nullable private String wanted;

    public SceneArtView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SceneArtView);
        try {
            artRes = a.getResourceId(R.styleable.SceneArtView_sceneArt, 0);
            meltStart = a.getFloat(R.styleable.SceneArtView_sceneMeltStart, 1f);
            meltEnd = a.getFloat(R.styleable.SceneArtView_sceneMeltEnd, 1f);
            maxHeight = a.getDimensionPixelSize(R.styleable.SceneArtView_sceneMaxHeight, Integer.MAX_VALUE);
        } finally {
            a.recycle();
        }
        skyColor = ContextCompat.getColor(context, R.color.bb_art_sky);
        surfaceColor = ContextCompat.getColor(context, R.color.bb_surface);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (artRes != 0) {
            BitmapFactory.Options size = new BitmapFactory.Options();
            size.inJustDecodeBounds = true;
            size.inScaled = false;
            BitmapFactory.decodeResource(getResources(), artRes, size);
            artWidth = size.outWidth;
            artHeight = size.outHeight;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = artWidth <= 0 ? 0 : Math.round(width * (float) artHeight / artWidth);
        setMeasuredDimension(width, Math.min(height, maxHeight));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0 || artWidth <= 0) return;
        // Más alto que la vista solo en pantallas anchas: se recorta por igual arriba y abajo.
        float full = w * (float) artHeight / artWidth;
        artBounds.set(0f, (h - full) / 2f, w, (h + full) / 2f);
        meltPaint.setShader(new LinearGradient(0f, h * meltStart, 0f, h * meltEnd,
                new int[] {ColorUtils.setAlphaComponent(surfaceColor, 0),
                        ColorUtils.setAlphaComponent(surfaceColor, Math.round(255 * MELT_MIDDLE_ALPHA)), surfaceColor},
                null, Shader.TileMode.CLAMP));
        if (w != oldw) load(w);
    }

    private void load(int width) {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        String key = artRes + "/" + width + "/" + night;
        wanted = key;
        SoftReference<Bitmap> cached = CACHE.get(key);
        Bitmap ready = cached == null ? null : cached.get();
        if (ready != null) {
            show(ready, false);
            return;
        }
        Resources res = getResources();
        int sourceWidth = artWidth;
        DECODER.execute(() -> {
            Bitmap decoded = decode(res, artRes, sourceWidth, width);
            main.post(() -> {
                if (decoded == null) return;
                CACHE.put(key, new SoftReference<>(decoded));
                if (key.equals(wanted)) show(decoded, true);
            });
        });
    }

    /** null si no hay memoria: se queda el color del cielo. */
    @Nullable
    private static Bitmap decode(@NonNull Resources res, int artRes, int sourceWidth, int width) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        if (width < sourceWidth) {
            options.inDensity = sourceWidth;
            options.inTargetDensity = width;
        } else {
            options.inScaled = false;
        }
        try {
            return BitmapFactory.decodeResource(res, artRes, options);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    private void show(@NonNull Bitmap bitmap, boolean fade) {
        art = bitmap;
        artPaint.setAlpha(255);
        if (fade && isAttachedToWindow() && Motion.enabled(getContext())) {
            ValueAnimator in = ValueAnimator.ofInt(0, 255).setDuration(FADE_MS);
            in.addUpdateListener(animator -> {
                artPaint.setAlpha((int) animator.getAnimatedValue());
                invalidate();
            });
            artPaint.setAlpha(0);
            in.start();
        }
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (art == null || artPaint.getAlpha() < 255) canvas.drawColor(skyColor);
        if (art != null) canvas.drawBitmap(art, null, artBounds, artPaint);
        canvas.drawRect(0f, getHeight() * meltStart, getWidth(), getHeight(), meltPaint);
    }
}
