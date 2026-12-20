package com.shikimori.assistant;

import com.phoneuse.R;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Tap-to-talk + wake-word test sheet (v1.8 hi-tech redesign):
 * full-screen dark sheet, animated voice ring pulsing with his
 * voice, live captions from partial results as he speaks, then her
 * reply. Tap anywhere / back to dismiss.
 *
 * Test mode (extra "wake_test"): loops listening and shows exactly
 * what the phone hears — partials, finals, and whether the wake
 * phrase matched — without routing commands. This is how senpai
 * (and we) can see why "Hey Tars" does or doesn't trigger.
 */
public class VoiceActivity extends Activity {
    public static final String EXTRA_WAKE_TEST = "wake_test";
    private static VoiceActivity instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private VoiceRingView ring;
    private TextView caption;
    private TextView status;
    private CommandRouter router;
    private SpeechRecognizer recognizer;
    private boolean testMode;
    private boolean finished;
    private int testRounds;
    private java.util.List<SpeechEngine.Combo> combos;
    private int comboIndex;

    /** Wake-word loop pauses while tap-to-talk owns the mic. */
    public static boolean isOpen() { return instance != null; }

    /** Payment safety mode: stop listening and vanish immediately. */
    public static void closeForPayment() {
        VoiceActivity v = instance;
        if (v != null) v.runOnUiThread(() -> {
            if (v.recognizer != null) v.recognizer.cancel();
            AssistantTts.get(v).stop();
            VoiceOverlay.dismiss();
            v.finish();
        });
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        instance = this;
        testMode = getIntent().getBooleanExtra(EXTRA_WAKE_TEST, false);
        VoiceOverlay.dismiss();   // this sheet is the overlay now

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xE607061F);
        root.setOnClickListener(v -> finish());

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(this, 32);
        col.setPadding(pad, pad, pad, pad);
        col.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        TextView title = Ui.text(this, testMode
                ? "Wake word test" : "Shikimori", 20, Ui.PINK_SOFT, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);

        ring = new VoiceRingView(this);
        ring.setIcon(BitmapFactory.decodeResource(getResources(), R.drawable.ic_bubble));
        int ringSize = Ui.dp(this, 250);
        LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(ringSize, ringSize);
        ringLp.gravity = Gravity.CENTER_HORIZONTAL;
        ringLp.topMargin = Ui.dp(this, 20);
        ring.setLayoutParams(ringLp);
        col.addView(ring);

        caption = Ui.text(this, testMode
                ? "Say “Hey Tars” — I will show exactly what the phone hears."
                : "Listening, senpai…", 24, Ui.INK, false);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        capLp.topMargin = Ui.dp(this, 28);
        caption.setLayoutParams(capLp);
        col.addView(caption);

        status = Ui.text(this, testMode
                ? "Live captions below · tap anywhere to close"
                : "Speak now · tap anywhere to close", 14, Ui.PINK_SOFT, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = Ui.dp(this, 12);
        status.setLayoutParams(stLp);
        col.addView(status);

        Button close = Ui.ghost(this, "✕  Close");
        close.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.gravity = Gravity.CENTER_HORIZONTAL;
        closeLp.topMargin = Ui.dp(this, 24);
        close.setLayoutParams(closeLp);
        col.addView(close);

        root.addView(col);
        setContentView(root);

        router = new CommandRouter(this, text -> runOnUiThread(() -> {
            caption.setText(text);
            status.setText(router.hasPending()
                    ? "Say yes or no, senpai" : "Shikimori 💗");
            ring.setSpeakingPulse();
            AssistantTts.get(this).speak(text);
            handler.removeCallbacksAndMessages(null);
            if (router.hasPending()) {
                handler.postDelayed(this::listen, 2600);
            } else {
                long ms = Math.min(8000, 3200 + text.length() * 45L);
                handler.postDelayed(this::finish, ms);
            }
        }));
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7);
        } else {
            listen();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) listen();
        else {
            caption.setText("Senpai, without mic permission I cannot hear you.");
            handler.postDelayed(this::finish, 3000);
        }
    }

    private void listen() {
        if (finished) return;
        if (!SpeechEngine.isAvailable(this)) {
            caption.setText("Senpai, speech recognition is not available on this phone.");
            status.setText("No recognition service found — that is also why "
                    + "the wake word cannot work on this phone.");
            return;
        }
        if (combos == null) combos = SpeechEngine.attempts(this);
        if (comboIndex >= combos.size()) comboIndex = 0;
        final SpeechEngine.Combo combo = combos.get(comboIndex);
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechEngine.create(this, combo);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle results) {
                SpeechEngine.remember(VoiceActivity.this, combo);
                ArrayList<String> heard = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                String text = (heard == null || heard.isEmpty()) ? "" : heard.get(0);
                if (testMode) { onTestHeard(text, heard); return; }
                if (!text.trim().isEmpty()) {
                    caption.setText("“" + text + "”");
                    status.setText("On it, senpai…");
                    router.handle(text);
                } else {
                    caption.setText("Senpai, I did not hear anything. Say it again?");
                    handler.postDelayed(VoiceActivity.this::finish, 2500);
                }
            }
            @Override public void onPartialResults(Bundle partial) {
                SpeechEngine.remember(VoiceActivity.this, combo);
                ArrayList<String> heard = partial.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (heard == null || heard.isEmpty()) return;
                String text = heard.get(0);
                if (text == null || text.trim().isEmpty()) return;
                caption.setText("“" + text.trim() + "”");
                if (testMode) {
                    status.setText(WakeWordService.wakePattern(VoiceActivity.this).matcher(text).find()
                            ? "✅ Wake phrase heard!"
                            : "Hearing you… (no wake phrase yet)");
                }
            }
            @Override public void onError(int error) {
                if (SpeechEngine.isLanguageError(error)) {
                    // Wrong engine/language combo (v1.8 bug: offline
                    // pack missing). Switch and retry transparently.
                    SpeechEngine.forget(VoiceActivity.this);
                    comboIndex++;
                    if (comboIndex < combos.size()) {
                        status.setText("Switching speech engine ("
                                + combos.get(comboIndex).label() + ")…");
                        handler.postDelayed(VoiceActivity.this::listen, 350);
                        return;
                    }
                    caption.setText(SpeechEngine.ALL_FAILED_MESSAGE);
                    status.setText("Tap anywhere to close");
                    comboIndex = 0;
                    combos = null;
                    if (testMode) {
                        handler.postDelayed(VoiceActivity.this::listen, 8000);
                    } else {
                        handler.postDelayed(VoiceActivity.this::finish, 6000);
                    }
                    return;
                }
                if (testMode) {
                    status.setText("Recognizer: " + WakeWordService.errorName(error)
                            + " — listening again, say “Hey Tars”");
                    if (++testRounds < 40 && !finished) {
                        handler.postDelayed(VoiceActivity.this::listen, 400);
                    }
                    return;
                }
                caption.setText("Senpai, that was not clear ("
                        + WakeWordService.errorName(error)
                        + "). Tap my bubble and try again.");
                handler.postDelayed(VoiceActivity.this::finish, 2800);
            }
            @Override public void onReadyForSpeech(Bundle p) {
                if (!testMode) status.setText("Speak now, senpai…");
            }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { ring.setAmplitudeRms(v); }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onEvent(int t, Bundle p) { }
        });
        recognizer.startListening(SpeechEngine.intent(this, combo));
    }

    /** Test mode: show finals + wake match, loop, never route. */
    private void onTestHeard(String text, ArrayList<String> all) {
        if (text == null || text.trim().isEmpty()) {
            status.setText("Heard nothing that time — say “Hey Tars” again");
        } else {
            boolean wake = WakeWordService.wakePattern(VoiceActivity.this).matcher(text).find();
            caption.setText("“" + text.trim() + "”");
            StringBuilder sb = new StringBuilder(wake
                    ? "✅ Wake phrase matched! The wake word can hear you, senpai."
                    : "❌ No wake phrase in that. Try “Hey Tars” clearly.");
            if (all != null && all.size() > 1) {
                sb.append("\nAlso heard: ");
                for (int i = 1; i < Math.min(4, all.size()); i++) {
                    sb.append("“").append(all.get(i)).append("”  ");
                }
            }
            status.setText(sb.toString());
            if (wake) ring.setSpeakingPulse();
        }
        if (++testRounds < 40 && !finished) {
            handler.postDelayed(this::listen, 900);
        }
    }

    @Override public void finish() {
        finished = true;
        super.finish();
    }

    @Override protected void onDestroy() {
        finished = true;
        if (instance == this) instance = null;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) { }
            recognizer.destroy();
        }
        super.onDestroy();
    }
}
