package com.shikimori.assistant;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.List;

/**
 * Speech engine selection (v1.9 fix).
 *
 * v1.8 preferred the ON-DEVICE recognizer; on senpai's Vivo it has
 * no English pack downloaded, so every listen died with
 * ERROR_LANGUAGE_UNAVAILABLE ("language unavailable offline").
 *
 * Now: ONLINE (default) recognizer first — en-IN, then en-US — and
 * the on-device engine only as a last resort (it is only kept if it
 * actually accepts English; a language error moves straight on).
 * On any language error the caller advances to the next combo and
 * retries transparently; the first combo that returns speech is
 * remembered in prefs and tried first next time.
 */
final class SpeechEngine {
    private static final String PREFS = "shikimori_prefs";
    private static final String KEY_ENGINE = "speech_engine";
    private static final String KEY_LANG = "speech_lang";

    static final class Combo {
        final boolean onDevice;
        final String lang;
        Combo(boolean onDevice, String lang) {
            this.onDevice = onDevice;
            this.lang = lang;
        }
        String label() {
            return (onDevice ? "on-device " : "online ") + lang;
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Combo)) return false;
            Combo c = (Combo) o;
            return onDevice == c.onDevice && lang.equals(c.lang);
        }
        @Override public int hashCode() {
            return (onDevice ? 1 : 0) * 31 + lang.hashCode();
        }
    }

    private SpeechEngine() { }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * Ordered attempts: remembered working combo first (if any),
     * then online en-IN → online en-US → on-device en-IN →
     * on-device en-US (on-device only if the phone offers it).
     */
    static List<Combo> attempts(Context ctx) {
        List<Combo> list = new ArrayList<>();
        SharedPreferences p = prefs(ctx);
        String engine = p.getString(KEY_ENGINE, null);
        String lang = p.getString(KEY_LANG, null);
        if (engine != null && lang != null) {
            list.add(new Combo("ondevice".equals(engine), lang));
        }
        addIfAbsent(list, new Combo(false, "en-IN"));
        addIfAbsent(list, new Combo(false, "en-US"));
        if (Build.VERSION.SDK_INT >= 31
                && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
            addIfAbsent(list, new Combo(true, "en-IN"));
            addIfAbsent(list, new Combo(true, "en-US"));
        }
        return list;
    }

    private static void addIfAbsent(List<Combo> list, Combo c) {
        if (!list.contains(c)) list.add(c);
    }

    static boolean isAvailable(Context ctx) {
        return SpeechRecognizer.isRecognitionAvailable(ctx)
                || (Build.VERSION.SDK_INT >= 31
                        && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx));
    }

    static SpeechRecognizer create(Context ctx, Combo combo) {
        if (combo.onDevice && Build.VERSION.SDK_INT >= 31) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx);
        }
        return SpeechRecognizer.createSpeechRecognizer(ctx);
    }

    static Intent intent(Context ctx, Combo combo) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, combo.lang);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, combo.lang);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName());
        if (combo.onDevice) {
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        }
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 400);
        return i;
    }

    /** Language errors that mean "this engine+language combo is wrong". */
    static boolean isLanguageError(int error) {
        return error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                || error == 14; // ERROR_CANNOT_CHECK_SUPPORT (API 31)
    }

    /** Remember a combo that actually returned speech. */
    static void remember(Context ctx, Combo combo) {
        prefs(ctx).edit()
                .putString(KEY_ENGINE, combo.onDevice ? "ondevice" : "online")
                .putString(KEY_LANG, combo.lang)
                .apply();
    }

    /** Forget a remembered combo that stopped working. */
    static void forget(Context ctx) {
        prefs(ctx).edit().remove(KEY_ENGINE).remove(KEY_LANG).apply();
    }

    static final String ALL_FAILED_MESSAGE =
            "Senpai, I tried every speech engine on this phone and none "
            + "could listen in English. Please check your internet, and in "
            + "Google app Settings → Voice → Offline speech recognition, "
            + "download English. Then tap my bubble again.";
}
