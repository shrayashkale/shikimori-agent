package com.shikimori.assistant;

import com.phoneuse.R;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Hi-tech voice overlay (v1.8): full-screen translucent sheet shown
 * over other apps when the wake word triggers — animated voice ring,
 * live captions of what senpai is saying (partial results), then her
 * reply, then it fades away. Tap anywhere to dismiss.
 *
 * Needs "draw over other apps" (same permission as the bubble). If it
 * is missing we simply skip the overlay; voice still works. Never
 * shown during payment safety mode.
 */
public final class VoiceOverlay {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static FrameLayout root;
    private static VoiceRingView ring;
    private static TextView caption;
    private static TextView subCaption;
    private static WindowManager wm;
    private static Runnable dismissRunnable;

    private VoiceOverlay() { }

    public static boolean isShowing() { return root != null; }

    /** Show (or refresh) the listening overlay with a caption line. */
    public static void showListening(Context ctx, String captionText) {
        MAIN.post(() -> {
            if (ShikimoriAccessibilityService.isPaymentMode()) { dismissNow(); return; }
            if (!ensureAttached(ctx)) return;
            cancelDismiss();
            caption.setText(captionText == null || captionText.isEmpty()
                    ? "Listening, senpai…" : captionText);
            subCaption.setText("Say your command · tap anywhere to close");
        });
    }

    /** Live caption update from partial recognition results. */
    public static void updateCaption(String text) {
        MAIN.post(() -> {
            if (root == null || text == null || text.trim().isEmpty()) return;
            caption.setText("“" + text.trim() + "”");
        });
    }

    public static void setAmplitudeRms(float rmsDb) {
        MAIN.post(() -> { if (ring != null) ring.setAmplitudeRms(rmsDb); });
    }

    /** Show her reply, then auto-dismiss. Pending confirmations keep it up. */
    public static void showReply(Context ctx, String reply, boolean keepOpen) {
        MAIN.post(() -> {
            if (ShikimoriAccessibilityService.isPaymentMode()) { dismissNow(); return; }
            if (!ensureAttached(ctx)) return;
            caption.setText(reply);
            subCaption.setText(keepOpen
                    ? "Say yes or no, senpai · tap anywhere to close"
                    : "Shikimori 💗");
            if (ring != null) ring.setSpeakingPulse();
            cancelDismiss();
            if (!keepOpen) {
                long ms = Math.min(7000, 2600 + reply.length() * 45L);
                dismissRunnable = VoiceOverlay::dismissNow;
                MAIN.postDelayed(dismissRunnable, ms);
            }
        });
    }

    public static void dismiss() { MAIN.post(VoiceOverlay::dismissNow); }

    private static void cancelDismiss() {
        if (dismissRunnable != null) MAIN.removeCallbacks(dismissRunnable);
        dismissRunnable = null;
    }

    private static boolean ensureAttached(Context ctx) {
        if (root != null) return true;
        Context app = ctx.getApplicationContext();
        if (!Settings.canDrawOverlays(app)) return false;
        try {
            wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            float density = app.getResources().getDisplayMetrics().density;

            root = new FrameLayout(app);
            root.setBackgroundColor(0xD907061F);   // dark translucent backdrop
            root.setOnClickListener(v -> dismissNow());

            LinearLayout col = new LinearLayout(app);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            int pad = (int) (32 * density);
            col.setPadding(pad, pad, pad, pad);
            FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            col.setLayoutParams(colLp);

            ring = new VoiceRingView(app);
            Bitmap icon = BitmapFactory.decodeResource(
                    app.getResources(), R.drawable.ic_bubble);
            ring.setIcon(icon);
            int ringSize = (int) (250 * density);
            LinearLayout.LayoutParams ringLp =
                    new LinearLayout.LayoutParams(ringSize, ringSize);
            ringLp.gravity = Gravity.CENTER_HORIZONTAL;
            ring.setLayoutParams(ringLp);
            col.addView(ring);

            caption = new TextView(app);
            caption.setTextColor(Ui.INK);
            caption.setTextSize(24);
            caption.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            capLp.topMargin = (int) (28 * density);
            caption.setLayoutParams(capLp);
            col.addView(caption);

            subCaption = new TextView(app);
            subCaption.setTextColor(Ui.PINK_SOFT);
            subCaption.setTextSize(14);
            subCaption.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = (int) (12 * density);
            subCaption.setLayoutParams(subLp);
            col.addView(subCaption);

            root.addView(col);

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.CENTER;
            wm.addView(root, params);
            return true;
        } catch (Exception e) {
            root = null; ring = null; caption = null; subCaption = null;
            return false;
        }
    }

    private static void dismissNow() {
        cancelDismiss();
        if (root != null && wm != null) {
            try { wm.removeView(root); } catch (Exception ignored) { }
        }
        root = null; ring = null; caption = null; subCaption = null; wm = null;
    }
}
