package com.shikimori.assistant;

import com.phoneuse.R;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * Phase 1 floating bubble: sakura voice-ring icon over other apps.
 * Drag to move, tap to talk. Needs "draw over other apps" permission.
 */
public class BubbleService extends Service {
    private static BubbleService instance;
    /** Payment safety mode: bubble fully hidden while a payment app is open. */
    private static volatile boolean suppressed = false;
    private WindowManager wm;
    private ImageView bubble;
    private WindowManager.LayoutParams params;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(
                "shikimori_bubble", "Shikimori bubble", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "shikimori_bubble")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Shikimori is here 💗")
                .setContentText("Tap the pink bubble to talk, senpai.")
                .build();
        startForeground(1, n);
        instance = this;
        if (bubble == null && Settings.canDrawOverlays(this)) showBubble();
        applySuppression();
        return START_STICKY;
    }

    private void showBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        bubble = new ImageView(this);
        Bitmap icon = BitmapFactory.decodeResource(getResources(), R.drawable.ic_bubble);
        bubble.setImageBitmap(glowRing(circularCrop(icon)));
        bubble.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bubble.setContentDescription("Shikimori bubble — tap to talk");
        int size = (int) (64 * getResources().getDisplayMetrics().density);
        params = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 24;
        params.y = 320;
        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private long downAt;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x; startY = params.y;
                        touchX = e.getRawX(); touchY = e.getRawY();
                        downAt = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = startX + (int) (e.getRawX() - touchX);
                        params.y = startY + (int) (e.getRawY() - touchY);
                        wm.updateViewLayout(bubble, params);
                        return true;
                    case MotionEvent.ACTION_UP:
                        boolean moved = Math.abs(e.getRawX() - touchX) > 12
                                || Math.abs(e.getRawY() - touchY) > 12;
                        if (!moved && System.currentTimeMillis() - downAt < 400) {
                            Intent i = new Intent(BubbleService.this, VoiceActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        }
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, params);
    }

    /** Soft sakura glow ring around the bubble icon. */
    private Bitmap glowRing(Bitmap icon) {
        if (icon == null) return null;
        int pad = Math.max(6, icon.getWidth() / 10);
        int size = icon.getWidth() + pad * 2;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setColor(0x66FF7BAC);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, glow);
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Math.max(3f, pad / 2f));
        ring.setColor(0xFFFF7BAC);
        canvas.drawCircle(size / 2f, size / 2f, icon.getWidth() / 2f + pad / 2f, ring);
        canvas.drawBitmap(icon, pad, pad, new Paint(Paint.ANTI_ALIAS_FLAG));
        return out;
    }

    /** Circular-crop a square bitmap for the floating bubble. */
    private static Bitmap circularCrop(Bitmap src) {
        if (src == null) return null;
        int size = Math.min(src.getWidth(), src.getHeight());
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF rect = new RectF(0, 0, size, size);
        canvas.drawOval(rect, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        int left = (src.getWidth() - size) / 2;
        int top = (src.getHeight() - size) / 2;
        canvas.drawBitmap(src, new Rect(left, top, left + size, top + size), rect, paint);
        return out;
    }

    /** Called by the accessibility service when a payment app opens/closes. */
    public static void start(Context ctx) {
        try { ctx.startForegroundService(new Intent(ctx, BubbleService.class)); }
        catch (Exception ignored) { }
    }

    public static void stop(Context ctx) {
        ctx.stopService(new Intent(ctx, BubbleService.class));
    }

    public static void setSuppressed(boolean hide) {
        suppressed = hide;
        BubbleService b = instance;
        if (b != null) b.applySuppression();
    }

    private void applySuppression() {
        if (bubble == null) return;
        boolean hide = suppressed || ShikimoriAccessibilityService.isPaymentMode();
        bubble.post(() -> bubble.setVisibility(hide ? View.GONE : View.VISIBLE));
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        if (bubble != null && wm != null) wm.removeView(bubble);
        super.onDestroy();
    }
}
