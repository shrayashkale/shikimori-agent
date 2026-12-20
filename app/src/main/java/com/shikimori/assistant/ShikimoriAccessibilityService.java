package com.shikimori.assistant;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Path;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

/**
 * Phase 2: Shikimori's hands — tap, type, scroll inside apps.
 * Safety law (senpai's risky-action rule):
 *  - Never interacts with banking / payment apps (hard blocklist).
 *  - Consequential actions (send/delete/pay/buy/install/uninstall) are
 *    only performed after the router has read the action back and
 *    senpai explicitly said yes.
 *
 * v1.6 payment safety mode: payment apps flagged Shikimori as a
 * "harmful app" because an accessibility service + overlay were active.
 * So the moment a banking/UPI/wallet app comes to the foreground, she
 * vanishes: bubble hidden, hands disabled, listening stopped, nothing
 * on screen. Leaving the payment app restores everything.
 *
 * HONEST LIMITATION: some payment apps check whether ANY accessibility
 * service is enabled system-wide, not whether it is doing anything.
 * Auto-pause cannot satisfy those — the service is still "on". For
 * those, senpai uses "Pause hands for payments" (main screen button or
 * voice command), which deep-links to Accessibility settings so he can
 * switch Shikimori hands fully OFF, then back on afterwards. Android
 * does not let an app disable its own accessibility service silently
 * in a way that reliably re-enables later, so that last tap is his.
 */
public class ShikimoriAccessibilityService extends AccessibilityService {
    private static ShikimoriAccessibilityService instance;

    private static final String PREFS = "shikimori_prefs";
    private static final String KEY_HANDS_PAUSED = "hands_paused_for_payments";

    /** True while a payment app is in the foreground: she is invisible. */
    private static volatile boolean paymentMode = false;

    private static final String[] BLOCKED_PACKAGES = {
        // UPI / wallet apps
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app", "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.amazon.mShop.android.shopping", // Amazon (Amazon Pay lives inside)
        "com.dreamplug.androidapp", // CRED
        "money.jupiter", "com.fi.money", // Jupiter, Fi
        "com.freecharge.android", "com.mobikwik_new",
        "com.myairtelapp", // Airtel Thanks (Airtel Payments Bank inside)
        "com.hdfcbank.payzapp", // PayZapp
        "com.paypal.android.p2pmobile",
        // Banks (substring rules below catch most others)
        "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus", // SBI YONO / Freedom
        "com.csam.icici.bank.imobile", // ICICI iMobile
        "com.hdfcbank.android.now", "com.snapwork.hdfc", // HDFC
        "com.axis.mobile", "com.msf.kbank.mobile", // Axis, Kotak
        "com.idfcfirstbank.optimus", // IDFC FIRST
        // Crypto
        "com.binance.dev", "com.coinbase.android"
        // NOTE: WhatsApp Pay lives inside WhatsApp (com.whatsapp). Blocking
        // all of WhatsApp would hide her in senpai's main chat app, so it is
        // deliberately NOT blocked; she still never taps consequential
        // buttons there without his explicit confirm.
    };
    private static final String[] BLOCKED_SUBSTRINGS = {
        "bank", "upi", "wallet", "pay"
    };
    /** Foreground changes that must NOT end payment mode (overlays of the
     *  payment app itself: keyboard, permission dialogs, system UI). */
    private static final String[] IGNORED_PACKAGES = {
        "com.shikimori.agent", "com.android.systemui", "android",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller", "com.google.android.packageinstaller"
    };
    private static final String[] CONSEQUENTIAL_WORDS = {
        "send", "delete", "pay", "buy", "purchase", "install", "uninstall",
        "confirm payment", "place order", "transfer"
    };

    @Override protected void onServiceConnected() {
        instance = this;
        // If senpai enables hands while already inside a payment app,
        // enter payment mode immediately.
        updatePaymentMode(foregroundPackage());
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        updatePaymentMode(pkgCs.toString());
    }

    /** Enter/leave payment safety mode based on the foreground package. */
    private void updatePaymentMode(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String ignored : IGNORED_PACKAGES) if (p.equals(ignored)) return;
        if (p.contains("inputmethod") || p.contains("keyboard")) return;
        boolean payment = isPaymentPackage(p);
        if (payment == paymentMode) return;
        paymentMode = payment;
        if (payment) {
            // Vanish completely: no bubble, no listening, no voice.
            BubbleService.setSuppressed(true);
            VoiceActivity.closeForPayment();
            AssistantTts.get(this).stop();
        } else {
            BubbleService.setSuppressed(false);
        }
    }

    @Override public void onInterrupt() { }
    @Override public boolean onUnbind(android.content.Intent intent) {
        if (instance == this) instance = null;
        paymentMode = false;
        BubbleService.setSuppressed(false);
        return super.onUnbind(intent);
    }

    public static boolean isRunning() { return instance != null; }
    public static ShikimoriAccessibilityService get() { return instance; }
    public static boolean isPaymentMode() { return paymentMode; }

    /** User-level pause (for payment apps that reject ANY enabled
     *  accessibility service). Persisted so UI/voice agree on state. */
    public static boolean isHandsPaused(Context ctx) {
        return prefs(ctx).getBoolean(KEY_HANDS_PAUSED, false);
    }

    public static void setHandsPaused(Context ctx, boolean paused) {
        prefs(ctx).edit().putBoolean(KEY_HANDS_PAUSED, paused).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Hands may act only outside payment apps and when not user-paused. */
    private boolean handsAllowed() {
        return !paymentMode && !isHandsPaused(this) && !isBlockedApp();
    }

    public String foregroundPackage() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        return root == null || root.getPackageName() == null
                ? "" : root.getPackageName().toString();
    }

    public static boolean isPaymentPackage(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(Locale.ROOT);
        if (p.equals("com.shikimori.agent")) return false;
        for (String b : BLOCKED_PACKAGES) if (p.equals(b.toLowerCase(Locale.ROOT))) return true;
        for (String s : BLOCKED_SUBSTRINGS) if (p.contains(s)) return true;
        return false;
    }

    public boolean isBlockedApp() {
        return isPaymentPackage(foregroundPackage());
    }

    public static boolean looksConsequential(String label) {
        if (label == null) return false;
        String l = label.toLowerCase(Locale.ROOT);
        for (String w : CONSEQUENTIAL_WORDS) if (l.contains(w)) return true;
        return false;
    }

    /** Tap the first on-screen element whose text/description matches. */
    public boolean tapByText(String text, boolean confirmed) {
        if (!handsAllowed()) return false;
        if (looksConsequential(text) && !confirmed) return false;
        AccessibilityNodeInfo node = findByText(text);
        if (node == null) return false;
        AccessibilityNodeInfo clickable = node;
        while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
        if (clickable != null) return clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        android.graphics.Rect r = new android.graphics.Rect();
        node.getBoundsInScreen(r);
        return tapAt(r.centerX(), r.centerY());
    }

    public boolean tapAt(int x, int y) {
        if (!handsAllowed()) return false;
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 80)).build();
        return dispatchGesture(g, null, null);
    }

    /** Type into the currently focused editable field. */
    public boolean typeText(String text) {
        if (!handsAllowed()) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focus == null) return false;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    public boolean scroll(boolean down) {
        if (!handsAllowed()) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        return scrollNode(root, down);
    }

    private boolean scrollNode(AccessibilityNodeInfo node, boolean down) {
        if (node.isScrollable()) {
            return node.performAction(down
                    ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null && scrollNode(child, down)) return true;
        }
        return false;
    }

    public boolean goBack() {
        return handsAllowed() && performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public boolean goHome() {
        return handsAllowed() && performGlobalAction(GLOBAL_ACTION_HOME);
    }

    private AccessibilityNodeInfo findByText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByText(text);
        return found == null || found.isEmpty() ? null : found.get(0);
    }
}
