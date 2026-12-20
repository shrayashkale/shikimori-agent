package com.shikimori.assistant;

import com.phoneuse.R;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wake word: "Hey Tars" / "Tars" / "Hey Shikimori", like Hey Google.
 * Senpai asked for it by his old name for her — Tars — so both names
 * wake her. No third-party engine: a foreground service runs the
 * system SpeechRecognizer in a restart loop with partial results.
 *
 * v1.8 robustness (BOSS: "wake up call doesn't work" on his Vivo):
 * the v1.7 loop died silently — it never recreated a wedged
 * recognizer, had no watchdog, ignored partials, and showed no
 * status, so a FuntouchOS recognizer hiccup (ERROR_CLIENT /
 * RECOGNIZER_BUSY / a session that never returns) killed it forever.
 * Now: error-specific restart delays with backoff, recognizer
 * destroyed + recreated on fatal errors, a watchdog that cancels
 * stuck sessions, on-device recognizer preferred when the phone has
 * one (falls back to the default engine on language/network errors),
 * live partial captions in the hi-tech overlay the moment the wake
 * phrase is heard, and a visible status + last-heard log in the app
 * (plus a "Test wake word" screen) so failures are diagnosable.
 *
 * Still pauses during payment safety mode, while she is speaking
 * (never wakes herself), and while tap-to-talk owns the mic.
 * Default OFF — senpai enables it; mic + battery cost said plainly.
 */
public class WakeWordService extends Service {
    private static final String PREFS = "shikimori_prefs";
    private static final String KEY_ENABLED = "wake_word_enabled";
    private static final String KEY_STATUS = "wake_status";
    private static final String KEY_HEARD = "wake_last_heard";
    private static final String KEY_NAME = "wake_name";
    public static final String KEY_SKYDIVE_PROVIDER = "skydive_any_ai_provider";
    public static final String KEY_BUBBLE = "bubble_enabled";
    private static final String CHANNEL = "shikimori_wake";
    private static final int NOTIFICATION_ID = 2;

    /** Wake phrase + optional command. Name is user-settable in
     *  Settings (default Tars); Shikimori always works as an alias,
     *  plus common mishears of Tars. */
    static Pattern wakePattern(Context ctx) {
        String name = wakeName(ctx).trim().toLowerCase(Locale.ROOT);
        StringBuilder alt = new StringBuilder("shikimori|tars|tarz|tarse|taars|tarsu");
        if (!name.isEmpty() && !name.equals("tars") && !name.equals("shikimori")) {
            alt.insert(0, Pattern.quote(name) + "|");
        }
        return Pattern.compile(
                "\\b(?:hey\\s+|hi\\s+|ok\\s+)?(" + alt + ")\\b[\\s,.:;-]*(.*)",
                Pattern.CASE_INSENSITIVE);
    }

    public static String wakeName(Context ctx) {
        String n = prefs(ctx).getString(KEY_NAME, "Tars");
        return n == null || n.trim().isEmpty() ? "Tars" : n.trim();
    }

    public static void setWakeName(Context ctx, String name) {
        prefs(ctx).edit().putString(KEY_NAME,
                name == null || name.trim().isEmpty() ? "Tars" : name.trim()).apply();
    }

    public static String skydiveProvider(Context ctx) {
        String v = prefs(ctx).getString(KEY_SKYDIVE_PROVIDER, "Gemini");
        return v == null ? "Gemini" : v;
    }

    public static void setSkydiveProvider(Context ctx, String v) {
        prefs(ctx).edit().putString(KEY_SKYDIVE_PROVIDER, v).apply();
    }

    public static boolean bubbleEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_BUBBLE, false); // default OFF
    }

    public static void setBubbleEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_BUBBLE, on).apply();
        if (on) BubbleService.start(ctx); else BubbleService.stop(ctx);
    }

    private static WakeWordService instance;
    private static volatile String status = "off";
    private static final ArrayList<String> heardLog = new ArrayList<>();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private java.util.List<SpeechEngine.Combo> combos;
    private int comboIndex;
    private SpeechEngine.Combo currentCombo;
    private CommandRouter router;
    private boolean listening;
    private boolean destroyed;
    private long awaitingCommandUntil;
    private int errorStreak;
    private int sessionId;

    // --- enable / disable / status (for the app UI) ---

    public static boolean isEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (enabled) start(ctx); else { stop(ctx); setStatus(ctx, "off"); }
    }

    public static boolean isRunning() { return instance != null; }

    /** Human status line shown in the app: listening / paused / error. */
    public static String statusText(Context ctx) {
        if (!isEnabled(ctx)) return "Wake word: off";
        String s = instance != null ? status
                : prefs(ctx).getString(KEY_STATUS, "starting…");
        return "Wake word: " + s;
    }

    /** Last phrases the phone actually heard (newest first). */
    public static String lastHeardText(Context ctx) {
        synchronized (heardLog) {
            if (!heardLog.isEmpty()) return String.join("\n", heardLog);
        }
        String saved = prefs(ctx).getString(KEY_HEARD, "");
        return saved == null || saved.isEmpty()
                ? "Nothing heard yet, senpai." : saved;
    }

    private static void setStatus(Context ctx, String s) {
        status = s;
        prefs(ctx).edit().putString(KEY_STATUS, s).apply();
    }

    private void setStatus(String s) { setStatus(this, s); }

    private void recordHeard(String text) {
        if (text == null || text.trim().isEmpty()) return;
        synchronized (heardLog) {
            heardLog.add(0, "“" + text.trim() + "”");
            while (heardLog.size() > 5) heardLog.remove(heardLog.size() - 1);
            prefs(this).edit()
                    .putString(KEY_HEARD, String.join("\n", heardLog)).apply();
        }
    }

    public static void start(Context ctx) {
        try {
            ctx.startForegroundService(new Intent(ctx, WakeWordService.class));
        } catch (Exception e) {
            // Background FGS restrictions (boot / FuntouchOS): toggle
            // stays saved, status explains, opening the app retries.
            setStatus(ctx, "paused — open the app once to restart me");
        }
    }

    public static void stop(Context ctx) {
        ctx.stopService(new Intent(ctx, WakeWordService.class));
        VoiceOverlay.dismiss();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String errorName(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "network timeout";
            case SpeechRecognizer.ERROR_NETWORK: return "network error";
            case SpeechRecognizer.ERROR_AUDIO: return "audio error";
            case SpeechRecognizer.ERROR_SERVER: return "server error";
            case SpeechRecognizer.ERROR_CLIENT: return "client error";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "speech timeout";
            case SpeechRecognizer.ERROR_NO_MATCH: return "no match";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "recognizer busy";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "mic permission missing";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS: return "too many requests";
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED: return "server disconnected";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                return "language not supported";
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "language unavailable offline";
            case 14: return "cannot check language support";
            default: return "error " + error;
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        instance = this;
        destroyed = false;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Shikimori wake word", NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent().setClassName(this, "com.phoneuse.ui.MainActivity");
        PendingIntent tap = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Shikimori is listening for “Hey Tars”")
                .setContentText("Say “Tars” then your command, senpai. "
                        + "Turn me off anytime in the app — I use mic + battery.")
                .setContentIntent(tap)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, n);
            }
        } catch (Exception e) {
            setStatus("error — mic service refused by the phone; "
                    + "check mic permission + Vivo autostart, then toggle me off/on");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (router == null) {
            router = new CommandRouter(this, text -> {
                VoiceOverlay.showReply(this, text, router.hasPending());
                AssistantTts.get(this).speak(text);
            });
        }
        setStatus("starting…");
        scheduleListen(300);
        return START_STICKY;
    }

    private void scheduleListen(long delayMs) {
        handler.removeCallbacks(listenRunnable);
        if (!destroyed) handler.postDelayed(listenRunnable, delayMs);
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override public void onResults(Bundle results) {
            listening = false;
            if (currentCombo != null) SpeechEngine.remember(WakeWordService.this, currentCombo);
            errorStreak = 0;
            ArrayList<String> heard = results.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION);
            boolean acted = false;
            if (heard != null) {
                for (String candidate : heard) {
                    if (handleHeard(candidate)) { acted = true; break; }
                }
                if (!acted && !heard.isEmpty()) recordHeard(heard.get(0));
            }
            setStatus(awaitingCommandUntil > System.currentTimeMillis()
                    ? "listening for your command, senpai"
                    : "listening for “Hey Tars”");
            scheduleListen(acted ? 700 : 150);
        }

        @Override public void onPartialResults(Bundle partial) {
            if (currentCombo != null) SpeechEngine.remember(WakeWordService.this, currentCombo);
            ArrayList<String> heard = partial.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION);
            if (heard == null || heard.isEmpty()) return;
            String text = heard.get(0);
            if (text == null || text.trim().isEmpty()) return;
            // The moment the wake phrase (or a follow-up command) is
            // heard, the hi-tech overlay pops with live captions.
            if (wakePattern(WakeWordService.this).matcher(text).find()
                    || System.currentTimeMillis() < awaitingCommandUntil) {
                VoiceOverlay.showListening(WakeWordService.this, null);
                VoiceOverlay.updateCaption(text);
            }
        }

        @Override public void onError(int error) {
            listening = false;
            errorStreak++;
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    // Silence is normal. Restart fast so "Hey Tars"
                    // is never spoken into a dead gap. A wedged engine
                    // that only ever no-matches gets recreated too.
                    if (errorStreak >= 12) { recreateRecognizer(); errorStreak = 0; }
                    setStatus("listening for “Hey Tars”");
                    scheduleListen(120);
                    break;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                    // Classic FuntouchOS wedge: cancel + recreate.
                    recreateRecognizer();
                    setStatus("restarting my ears (recognizer busy)…");
                    scheduleListen(Math.min(3000, 500L * errorStreak));
                    break;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    setStatus("error — mic permission missing; grant it in the app");
                    scheduleListen(8000);
                    break;
                case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                case 14: // ERROR_CANNOT_CHECK_SUPPORT
                    // Wrong engine/language combo: advance through
                    // online en-IN -> online en-US -> on-device and
                    // retry transparently (v1.9 fix).
                    SpeechEngine.forget(WakeWordService.this);
                    if (combos == null) combos = SpeechEngine.attempts(WakeWordService.this);
                    comboIndex++;
                    recreateRecognizer();
                    if (comboIndex < combos.size()) {
                        setStatus("switching speech engine ("
                                + combos.get(comboIndex).label() + ")…");
                        scheduleListen(500);
                    } else {
                        comboIndex = 0;
                        combos = null;
                        setStatus("error — no speech engine could listen in English; "
                                + "check internet or download English offline pack, retrying…");
                        scheduleListen(15000);
                    }
                    break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                case SpeechRecognizer.ERROR_SERVER:
                case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
                    recreateRecognizer();
                    setStatus("error — " + errorName(error) + ", retrying…");
                    scheduleListen(Math.min(8000, 1000L * errorStreak));
                    break;
                default:   // AUDIO / CLIENT / unknown: recreate, back off
                    recreateRecognizer();
                    setStatus("error — " + errorName(error) + ", restarting my ears…");
                    scheduleListen(Math.min(5000, 700L * errorStreak));
                    break;
            }
        }

        @Override public void onReadyForSpeech(Bundle p) {
            setStatus(awaitingCommandUntil > System.currentTimeMillis()
                    ? "listening for your command, senpai"
                    : "listening for “Hey Tars”"
                            + (currentCombo != null && currentCombo.onDevice
                                    ? " (on-device)" : ""));
        }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) {
            VoiceOverlay.setAmplitudeRms(v);
        }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int t, Bundle p) { }
    };

    private SpeechRecognizer createRecognizer() {
        // Online engine first (v1.9): on-device only as last resort,
        // it may lack an English pack. See SpeechEngine.
        if (combos == null) combos = SpeechEngine.attempts(this);
        if (comboIndex >= combos.size()) comboIndex = 0;
        currentCombo = combos.get(comboIndex);
        return SpeechEngine.create(this, currentCombo);
    }

    private void recreateRecognizer() {
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) { }
            try { recognizer.destroy(); } catch (Exception ignored) { }
            recognizer = null;
        }
        listening = false;
    }

    private final Runnable listenRunnable = () -> {
        if (destroyed || listening) return;
        if (awaitingCommandUntil != 0
                && System.currentTimeMillis() > awaitingCommandUntil
                && (router == null || !router.hasPending())) {
            awaitingCommandUntil = 0;
            VoiceOverlay.dismiss();   // he never gave the command
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            setStatus("error — mic permission missing; grant it in the app");
            scheduleListen(5000);
            return;
        }
        if (ShikimoriAccessibilityService.isPaymentMode()) {
            VoiceOverlay.dismiss();
            setStatus("paused — payment app open");
            scheduleListen(2500);
            return;
        }
        if (VoiceActivity.isOpen()) {
            setStatus("paused — tap-to-talk is open");
            scheduleListen(1200);
            return;
        }
        if (AssistantTts.get(this).isSpeaking()) {
            scheduleListen(500);   // never wake herself with her own voice
            return;
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) {
            // Screen off: many ROMs starve the mic. Keep trying
            // slowly instead of spinning; status says why.
            setStatus("paused — screen off (say Hey Tars after waking the phone)");
            scheduleListen(4000);
            return;
        }
        if (!SpeechEngine.isAvailable(this)) {
            setStatus("error — no speech recognition service on this phone");
            scheduleListen(10000);
            return;
        }
        try {
            if (recognizer == null) {
                recognizer = createRecognizer();
                recognizer.setRecognitionListener(listener);
            }
            recognizer.startListening(SpeechEngine.intent(this, currentCombo));
            listening = true;
            final int session = ++sessionId;
            // Watchdog: a session that never returns (FuntouchOS
            // wedge) gets cancelled and the recognizer recreated.
            handler.postDelayed(() -> {
                if (!destroyed && listening && session == sessionId) {
                    setStatus("restarting my ears (stuck session)…");
                    recreateRecognizer();
                    scheduleListen(400);
                }
            }, 15000);
        } catch (Exception e) {
            listening = false;
            recreateRecognizer();
            setStatus("error — could not start listening, retrying…");
            scheduleListen(1500);
        }
    };

    /**
     * Returns true if this utterance was for her: wake + command in
     * one breath, wake alone (overlay + listen), or a bare
     * command/yes-no right after a wake or confirmation.
     */
    private boolean handleHeard(String raw) {
        if (raw == null) return false;
        String text = raw.trim();
        if (text.isEmpty()) return false;
        if (ShikimoriAccessibilityService.isPaymentMode()) return false;

        Matcher m = wakePattern(WakeWordService.this).matcher(text);
        if (m.find()) {
            recordHeard(text);
            String command = m.group(2) == null ? "" : m.group(2).trim();
            command = command.replaceFirst("(?i)^(please|senpai)[\\s,]+", "").trim();
            if (command.length() >= 2) {
                VoiceOverlay.showListening(this, "“" + command + "”");
                route(command);
            } else {
                beep();
                VoiceOverlay.showListening(this, "Yes, senpai?");
                awaitingCommandUntil = System.currentTimeMillis() + 10000;
            }
            return true;
        }
        if (System.currentTimeMillis() < awaitingCommandUntil
                || (router != null && router.hasPending())) {
            recordHeard(text);
            awaitingCommandUntil = 0;
            VoiceOverlay.showListening(this, "“" + text + "”");
            route(text);
            return true;
        }
        return false;   // not for her: stay quiet, keep listening
    }

    /** Complex/multi-step tasks go to the OpenPhoneUse agent loop
     *  (screen-reading, confirm-before-send/pay preserved upstream);
     *  simple commands stay local and instant. */
    private boolean isAgentTask(String command) {
        String c = command.toLowerCase(Locale.ROOT);
        if (router != null && router.hasPending()) return false;
        if (c.contains(" and ") || c.contains(" then ")) return true;
        String[] verbs = {"text ", "message ", "whatsapp", "edit ", "compare",
                "find ", "search ", "book ", "order ", "buy ", "download",
                "make me", "create ", "write ", "send ", "reply", "check my",
                "play ", "watch ", "open wp", "alight"};
        for (String v : verbs) if (c.contains(v)) return true;
        return false;
    }

    private void routeToAgent(String command) {
        VoiceOverlay.showReply(this, "On it, senpai.", false);
        AssistantTts.get(this).speak("On it, senpai.");
        try {
            Object result = com.phoneuse.assist.AssistSession.INSTANCE.getSender()
                    .submit(command, null, false, () -> kotlin.Unit.INSTANCE);
            if (result instanceof com.phoneuse.assist.SubmitResult.Blocked) {
                String reason = ((com.phoneuse.assist.SubmitResult.Blocked) result).getReason();
                VoiceOverlay.showReply(this, reason, false);
                AssistantTts.get(this).speak("Senpai, " + reason);
            }
        } catch (Exception e) {
            router.handle(command); // never drop his words
        }
    }

    private void route(String command) {
        if (isAgentTask(command)) { routeToAgent(command); return; }
        router.handle(command);
        if (router.hasPending()) {
            awaitingCommandUntil = System.currentTimeMillis() + 20000;
        }
    }

    private void beep() {
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70);
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 160);
            handler.postDelayed(tg::release, 400);
        } catch (Exception ignored) { }
    }

    @Override public void onDestroy() {
        destroyed = true;
        if (instance == this) instance = null;
        handler.removeCallbacksAndMessages(null);
        recreateRecognizer();
        VoiceOverlay.dismiss();
        if (!isEnabled(this)) setStatus("off");
        super.onDestroy();
    }
}
