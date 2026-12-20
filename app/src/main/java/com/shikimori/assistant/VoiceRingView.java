package com.shikimori.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.Choreographer;
import android.view.View;

/**
 * Hi-tech voice ring (v1.8), Hey-Google style: rotating sakura-pink
 * to cyan gradient arcs that pulse with the speaker's voice amplitude
 * (fed from SpeechRecognizer.onRmsChanged), sakura icon in the centre.
 * Custom View + Choreographer frames; no third-party libs.
 */
public class VoiceRingView extends View {
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private Bitmap icon;
    private float rotation;
    private float amplitude;        // smoothed 0..1
    private float targetAmplitude;
    private boolean animating;
    private long lastFrameNs;

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNs) {
            if (!animating) return;
            float dt = lastFrameNs == 0 ? 0.016f
                    : Math.min(0.05f, (frameTimeNs - lastFrameNs) / 1_000_000_000f);
            lastFrameNs = frameTimeNs;
            rotation = (rotation + dt * 70f) % 360f;          // steady spin
            amplitude += (targetAmplitude - amplitude) * Math.min(1f, dt * 10f);
            targetAmplitude *= (float) Math.pow(0.25, dt);    // decay to idle
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public VoiceRingView(Context ctx) {
        super(ctx);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setIcon(Bitmap bitmap) { icon = bitmap; invalidate(); }

    /** RMS from the recognizer is roughly -2..10 dB; normalise to 0..1. */
    public void setAmplitudeRms(float rmsDb) {
        float v = (rmsDb + 2f) / 12f;
        targetAmplitude = Math.max(0f, Math.min(1f, v));
    }

    public void setSpeakingPulse() { targetAmplitude = 0.55f; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animating = true;
        lastFrameNs = 0;
        Choreographer.getInstance().postFrameCallback(frame);
    }

    @Override protected void onDetachedFromWindow() {
        animating = false;
        Choreographer.getInstance().removeFrameCallback(frame);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float base = Math.min(getWidth(), getHeight()) / 2f;
        float pulse = 1f + amplitude * 0.10f;
        float r = base * 0.78f * pulse;
        float stroke = base * (0.055f + amplitude * 0.05f);

        // Soft outer glow ring, breathing with the voice.
        glowPaint.setColor(0x33FF7BAC);
        glowPaint.setStrokeWidth(stroke * 2.6f);
        oval.set(cx - r, cy - r, cx + r, cy + r);
        canvas.drawArc(oval, 0, 360, false, glowPaint);

        // Main gradient arcs: pink -> violet -> cyan, rotating.
        SweepGradient gradient = new SweepGradient(cx, cy,
                new int[]{0xFFFF7BAC, 0xFFE75480, 0xFF8B7CFF, 0xFF38E1FF, 0xFFFF7BAC},
                new float[]{0f, 0.3f, 0.55f, 0.8f, 1f});
        arcPaint.setShader(gradient);
        arcPaint.setStrokeWidth(stroke);
        canvas.save();
        canvas.rotate(rotation, cx, cy);
        canvas.drawArc(oval, -40, 250, false, arcPaint);
        canvas.drawArc(oval, 235, 70, false, arcPaint);
        canvas.restore();

        // Counter-rotating inner dashed-feel arc.
        float r2 = r * 0.82f;
        oval.set(cx - r2, cy - r2, cx + r2, cy + r2);
        arcPaint.setStrokeWidth(stroke * 0.45f);
        canvas.save();
        canvas.rotate(-rotation * 1.6f, cx, cy);
        for (int i = 0; i < 6; i++) {
            canvas.drawArc(oval, i * 60f, 34f, false, arcPaint);
        }
        canvas.restore();
        arcPaint.setShader(null);

        // Centre icon, gently scaling with amplitude.
        if (icon != null) {
            float s = base * 0.92f * (1f + amplitude * 0.05f);
            RectF dst = new RectF(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f);
            canvas.drawBitmap(icon, null, dst, iconPaint);
        }
    }
}
