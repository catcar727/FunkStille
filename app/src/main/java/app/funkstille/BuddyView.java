package app.funkstille;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Funki: der Ruhepol-Ring mit Gesicht. Die Kugel im Ringspalt ist das Ruhepol-Zeichen. */
public class BuddyView extends View {
    static final int IDLE = 0, HAPPY = 1, SLEEPY = 2;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private ValueAnimator anim;
    private float t;
    private int mood = IDLE;

    public BuddyView(Context c) {
        super(c);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    void setMood(int m) {
        mood = m;
        invalidate();
    }

    void pulse() {
        animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).withEndAction(new Runnable() {
            @Override public void run() { animate().scaleX(1f).scaleY(1f).setDuration(180).start(); }
        }).start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(5000);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                t = a.getAnimatedFraction();
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        float rad = Math.min(w, h) * 0.32f;
        float speed = mood == HAPPY ? 4f : (mood == SLEEPY ? 1f : 2f);
        float amp = mood == SLEEPY ? 0.01f : 0.025f;
        float cx = w / 2f;
        float cy = h / 2f + (float) Math.sin(t * 2 * Math.PI * speed) * h * amp;
        int alpha = mood == SLEEPY ? 140 : 255;

        // Ring mit Spalt oben rechts
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0xFFFFFFFF);
        p.setAlpha(alpha);
        p.setStrokeWidth(rad * 0.16f);
        r.set(cx - rad, cy - rad, cx + rad, cy + rad);
        cv.drawArc(r, -20f, 310f, false, p);

        // Kugel im Spalt
        p.setStyle(Paint.Style.FILL);
        double a = Math.toRadians(-45);
        float pulse = mood == HAPPY ? 1f + 0.25f * (float) Math.sin(t * 2 * Math.PI * 4) : 1f;
        cv.drawCircle(cx + (float) Math.cos(a) * rad, cy + (float) Math.sin(a) * rad, rad * 0.17f * pulse, p);

        // Augen
        float ex = rad * 0.36f, ey = cy - rad * 0.10f, er = rad * 0.10f;
        boolean blink = (t * 2) % 1f > 0.93f;
        if (mood == SLEEPY) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(rad * 0.07f);
            cv.drawLine(cx - ex - er, ey, cx - ex + er, ey, p);
            cv.drawLine(cx + ex - er, ey, cx + ex + er, ey, p);
        } else if (mood == HAPPY) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(rad * 0.07f);
            r.set(cx - ex - er, ey - er, cx - ex + er, ey + er);
            cv.drawArc(r, 200f, 140f, false, p);
            r.set(cx + ex - er, ey - er, cx + ex + er, ey + er);
            cv.drawArc(r, 200f, 140f, false, p);
        } else {
            p.setStyle(Paint.Style.FILL);
            float ry = blink ? er * 0.15f : er;
            r.set(cx - ex - er, ey - ry, cx - ex + er, ey + ry);
            cv.drawOval(r, p);
            r.set(cx + ex - er, ey - ry, cx + ex + er, ey + ry);
            cv.drawOval(r, p);
        }

        // Mund
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(rad * 0.07f);
        float my = cy + rad * 0.32f;
        if (mood == HAPPY) {
            r.set(cx - rad * 0.28f, my - rad * 0.16f, cx + rad * 0.28f, my + rad * 0.16f);
            cv.drawArc(r, 20f, 140f, false, p);
        } else if (mood == SLEEPY) {
            cv.drawLine(cx - rad * 0.1f, my + rad * 0.04f, cx + rad * 0.1f, my + rad * 0.04f, p);
        } else {
            r.set(cx - rad * 0.2f, my - rad * 0.10f, cx + rad * 0.2f, my + rad * 0.10f);
            cv.drawArc(r, 30f, 120f, false, p);
        }

        // z z z beim Schlafen
        if (mood == SLEEPY) {
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(rad * 0.45f);
            for (int i = 0; i < 2; i++) {
                float f = (t * 2 + i * 0.5f) % 1f;
                p.setAlpha((int) (200 * (1f - f)));
                cv.drawText("z", cx + rad * (0.9f + 0.3f * f), cy - rad * (0.7f + 0.6f * f), p);
            }
        }
    }
}
