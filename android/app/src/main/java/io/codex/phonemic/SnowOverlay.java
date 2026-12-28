package io.codex.phonemic;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import java.time.LocalDate;
import java.util.Random;

final class SnowOverlay extends View {
    private static final int COUNT = 22;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private final float[] size = new float[COUNT];
    private final float[] speed = new float[COUNT];
    private final float density;
    private long started;
    private boolean seasonal;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            LocalDate today = LocalDate.now();
            seasonal = today.getMonthValue() == 12 && today.getDayOfMonth() >= 23
                    && today.getDayOfMonth() <= 27;
            invalidate();
            postDelayed(this, 30_000);
        }
    };

    SnowOverlay(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
        Random random = new Random(23);
        for (int i = 0; i < COUNT; i++) {
            x[i] = random.nextFloat();
            y[i] = random.nextFloat();
            size[i] = 1.5f + random.nextFloat() * 2.2f;
            speed[i] = 0.025f + random.nextFloat() * 0.035f;
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        started = SystemClock.uptimeMillis();
        refresh.run();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!seasonal || getWidth() == 0 || getHeight() == 0) return;
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        paint.setColor(dark ? 0xffb6dcff : 0xff4587bd);
        paint.setAlpha(145);
        float elapsed = (SystemClock.uptimeMillis() - started) / 1000f;
        for (int i = 0; i < COUNT; i++) {
            float px = ((x[i] + 0.018f * (float)Math.sin(elapsed * 0.55f + i) + 1f) % 1f) * getWidth();
            float py = ((y[i] + elapsed * speed[i]) % 1f) * getHeight();
            float r = size[i] * density;
            if (i % 4 == 0) {
                paint.setStrokeWidth(0.8f * density);
                for (int arm = 0; arm < 3; arm++) {
                    double a = arm * Math.PI / 3;
                    float dx = (float)Math.cos(a) * r, dy = (float)Math.sin(a) * r;
                    canvas.drawLine(px - dx, py - dy, px + dx, py + dy, paint);
                }
            } else canvas.drawCircle(px, py, r * 0.65f, paint);
        }
        if (isShown() && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(33);
    }
}
