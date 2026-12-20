package com.shikimori.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shikimori's voice (v1.5). First choice: her cloud voice — a sweet
 * neural voice (Microsoft Edge read-aloud, free, no key; see
 * EdgeTtsClient) with a slight pitch/rate sweetening. It needs
 * internet and is unofficial, so ANY failure (offline, timeout,
 * service change) silently falls back to the phone's own voice:
 * the best female English voice on the device, pitch 1.15 / rate
 * 0.95, previewable in Settings. After a cloud failure she stops
 * retrying for 5 minutes so replies never stall. Choices persist
 * in SharedPreferences.
 */
public final class AssistantTts {
    public static final String PREFS = "shikimori_voice";
    public static final String KEY_VOICE = "chosen_voice_name";
    public static final String KEY_CLOUD_ENABLED = "cloud_voice_enabled";
    public static final String KEY_CLOUD_VOICE = "cloud_voice_id";
    private static final long CLOUD_TIMEOUT_MS = 8000;
    private static final long CLOUD_COOLDOWN_MS = 5 * 60 * 1000;
    private static final long CACHE_MAX_AGE_MS = 24 * 60 * 60 * 1000;
    private static final int CLOUD_MAX_CHARS = 900;
    public static final String PREVIEW_LINE =
            "Hi senpai, it's me, your Shikimori. Do I sound like myself now?";

    private static AssistantTts instance;
    private final Context appCtx;
    private TextToSpeech tts;
    private boolean ready;
    private Runnable onReady;
    private MediaPlayer player;
    private volatile int speakSeq;
    private volatile long cloudCooldownUntil;
    /** True while cloud audio is being fetched (before playback). */
    private volatile boolean cloudPending;

    private AssistantTts(Context ctx) {
        appCtx = ctx.getApplicationContext();
        tts = new TextToSpeech(appCtx, status -> {
            if (status == TextToSpeech.SUCCESS) {
                applyBestVoice();
                ready = true;
                if (onReady != null) onReady.run();
            }
        });
    }

    public static synchronized AssistantTts get(Context ctx) {
        if (instance == null) instance = new AssistantTts(ctx);
        return instance;
    }

    /** Callback for Settings voice list (TTS init is async). */
    public void whenReady(Runnable r) {
        if (ready) r.run(); else onReady = r;
    }

    public boolean isReady() { return ready; }

    /**
     * Is she talking right now (fetching cloud audio, playing it, or
     * speaking with the phone voice)? The wake-word loop waits for
     * silence so she never wakes herself with her own voice.
     */
    public boolean isSpeaking() {
        if (cloudPending || player != null) return true;
        try {
            return ready && tts != null && tts.isSpeaking();
        } catch (Exception e) {
            return false;
        }
    }

    /** Saved voice if still present, else best-scoring female English voice. */
    private void applyBestVoice() {
        tts.setPitch(1.15f);
        tts.setSpeechRate(0.95f);
        String saved = prefs().getString(KEY_VOICE, null);
        List<Voice> voices = englishVoices();
        if (saved != null) {
            for (Voice v : voices) {
                if (v.getName().equals(saved)) { tts.setVoice(v); return; }
            }
        }
        if (!voices.isEmpty()) {
            tts.setVoice(voices.get(0));
            return;
        }
        int r = tts.setLanguage(new Locale("en", "IN"));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.US);
        }
    }

    /**
     * All English voices on the device, best first: female-sounding,
     * en-IN then en-US/en-GB, higher quality, local (offline) preferred.
     * Gender isn't an API field — name heuristics are the honest best.
     */
    public List<Voice> englishVoices() {
        List<Voice> out = new ArrayList<>();
        if (tts == null) return out;
        Set<Voice> all = tts.getVoices();
        if (all == null) return out;
        for (Voice v : all) {
            Locale loc = v.getLocale();
            if (loc != null && "en".equals(loc.getLanguage())) out.add(v);
        }
        out.sort(Comparator.comparingInt(AssistantTts::score).reversed());
        return out;
    }

    private static int score(Voice v) {
        int s = 0;
        String name = v.getName().toLowerCase(Locale.ROOT);
        Locale loc = v.getLocale();
        String country = loc == null ? "" : loc.getCountry();
        // Female heuristics: Google TTS female voices often carry -female
        // or known female variant tags; male ones carry -male.
        if (name.contains("female")) s += 60;
        if (name.contains("male") && !name.contains("female")) s -= 80;
        // Common female voice ids across Google/Samsung engines.
        for (String tag : new String[]{"sfg", "iob", "tpf", "kpf", "aub", "gbb",
                "eng", "ene", "enf", "female", "woman", "zira", "samantha"}) {
            if (name.contains(tag)) s += 12;
        }
        if ("IN".equals(country)) s += 30;
        else if ("US".equals(country)) s += 20;
        else if ("GB".equals(country) || "AU".equals(country)) s += 12;
        s += v.getQuality() / 100;              // 100..500 -> +1..5
        if (!v.isNetworkConnectionRequired()) s += 8;  // works offline
        if (name.contains("network")) s -= 4;
        return s;
    }

    /** Human label for the voice picker, e.g. "English (India) · female · offline". */
    public static String describe(Voice v) {
        Locale loc = v.getLocale();
        String lang = loc == null ? "English" : loc.getDisplayName(Locale.ENGLISH);
        String name = v.getName().toLowerCase(Locale.ROOT);
        String gender = name.contains("female") ? "female"
                : (name.contains("male") ? "male" : "voice");
        return lang + " · " + gender
                + (v.isNetworkConnectionRequired() ? " · online" : " · offline");
    }

    public String currentVoiceName() {
        if (!ready || tts.getVoice() == null) return null;
        return tts.getVoice().getName();
    }

    /** Senpai picked this voice in Settings: apply + persist + preview. */
    public void chooseVoice(Voice v) {
        if (!ready || v == null) return;
        tts.setVoice(v);
        tts.setPitch(1.15f);
        tts.setSpeechRate(0.95f);
        prefs().edit().putString(KEY_VOICE, v.getName()).apply();
        speakDevice(PREVIEW_LINE);
    }

    public void preview(Voice v) {
        if (!ready || v == null) return;
        tts.setVoice(v);
        tts.setPitch(1.15f);
        tts.setSpeechRate(0.95f);
        speakDevice(PREVIEW_LINE);
    }

    private SharedPreferences prefs() {
        return appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // --- Cloud voice (v1.5) ---

    public boolean isCloudEnabled() {
        return prefs().getBoolean(KEY_CLOUD_ENABLED, true);
    }

    public void setCloudEnabled(boolean enabled) {
        prefs().edit().putBoolean(KEY_CLOUD_ENABLED, enabled).apply();
        if (!enabled) stop();
    }

    public String cloudVoiceId() {
        return prefs().getString(KEY_CLOUD_VOICE, EdgeTtsClient.DEFAULT_VOICE);
    }

    /** Senpai picked this cloud voice in Settings: persist + preview. */
    public void chooseCloudVoice(String voiceId) {
        prefs().edit().putString(KEY_CLOUD_VOICE, voiceId).apply();
        previewCloud(voiceId);
    }

    /** Preview always tries the cloud, even if the toggle is off. */
    public void previewCloud(String voiceId) {
        speakCloud(PREVIEW_LINE, voiceId, true);
    }

    public void speak(String text) {
        if (text == null || text.trim().isEmpty()) return;
        String cleaned = cleanForSpeech(text);
        if (isCloudEnabled() && System.currentTimeMillis() > cloudCooldownUntil
                && !cleaned.isEmpty() && cleaned.length() <= CLOUD_MAX_CHARS) {
            speakCloud(cleaned, cloudVoiceId(), false);
        } else {
            speakDevice(text);
        }
    }

    private void speakCloud(String text, String voiceId, boolean force) {
        final int seq = ++speakSeq;
        cloudPending = true;
        stopPlayer();
        if (ready) tts.stop();
        new Thread(() -> {
            try {
                File file = cachedAudio(text, voiceId);
                if (seq != speakSeq) { cloudPending = false; return; }
                new Handler(Looper.getMainLooper()).post(() -> playFile(file, text, seq));
            } catch (Exception e) {
                // Silent fallback: phone voice, and no cloud retries
                // for a while so replies stay snappy while offline.
                if (!force) {
                    cloudCooldownUntil = System.currentTimeMillis() + CLOUD_COOLDOWN_MS;
                }
                cloudPending = false;
                if (seq == speakSeq) speakDevice(text);
            }
        }).start();
    }

    private File cachedAudio(String text, String voiceId) throws Exception {
        File dir = new File(appCtx.getCacheDir(), "cloud-voice");
        if (!dir.exists()) dir.mkdirs();
        String name = sha256Hex(voiceId + "\n" + text) + ".mp3";
        File file = new File(dir, name);
        if (file.exists() && file.length() > 0
                && System.currentTimeMillis() - file.lastModified() < CACHE_MAX_AGE_MS) {
            return file;
        }
        byte[] mp3 = EdgeTtsClient.synthesize(text, voiceId, CLOUD_TIMEOUT_MS);
        File tmp = new File(dir, name + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(mp3);
        }
        if (!tmp.renameTo(file)) {
            tmp.delete();
            throw new IllegalStateException("Could not cache cloud audio");
        }
        pruneCache(dir);
        return file;
    }

    private void pruneCache(File dir) {
        File[] files = dir.listFiles();
        if (files == null || files.length <= 60) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - 60; i++) files[i].delete();
    }

    private void playFile(File file, String text, int seq) {
        cloudPending = false;
        if (seq != speakSeq) return;
        stopPlayer();
        try {
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(file.getAbsolutePath());
            mp.setOnPreparedListener(m -> {
                if (seq == speakSeq) m.start(); else releasePlayer(m);
            });
            mp.setOnCompletionListener(this::releasePlayer);
            mp.setOnErrorListener((m, what, extra) -> {
                releasePlayer(m);
                if (seq == speakSeq) speakDevice(text);
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            if (seq == speakSeq) speakDevice(text);
        }
    }

    private void releasePlayer(MediaPlayer mp) {
        try { mp.release(); } catch (Exception ignored) {}
        if (player == mp) player = null;
    }

    private void stopPlayer() {
        MediaPlayer mp = player;
        player = null;
        if (mp != null) {
            try { mp.stop(); } catch (Exception ignored) {}
            try { mp.release(); } catch (Exception ignored) {}
        }
    }

    /** Stop whatever she is saying (cloud or phone voice). */
    public void stop() {
        speakSeq++;
        cloudPending = false;
        stopPlayer();
        if (ready) tts.stop();
    }

    /** Phone-voice speech; also the silent cloud fallback. */
    public void speakDevice(String text) {
        speakSeq++;
        cloudPending = false;
        stopPlayer();
        if (ready && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shikimori");
        }
    }

    /** Strip emoji/markdown so the cloud voice does not read them out. */
    static String cleanForSpeech(String text) {
        String cleaned = text.replaceAll("[*#`~]", " ")
                .replaceAll("[^\\p{L}\\p{N}\\p{P}\\p{Z}\\n]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned;
    }

    private static String sha256Hex(String s) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }
}
