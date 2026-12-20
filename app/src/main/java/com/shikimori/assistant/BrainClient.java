package com.shikimori.assistant;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Brain plug-in (v1.5): free, no-credit-card providers as presets,
 * all OpenAI-compatible /chat/completions. Groq is the recommended
 * default (permanent free plan, very fast); Gemini and OpenRouter
 * are alternatives; Custom keeps any other endpoint. The API key is
 * entered by senpai in Settings and stored encrypted on-device
 * (SecureStore), never hardcoded. Unknown commands fall back here;
 * if unconfigured, the router answers locally and says so honestly.
 */
public final class BrainClient {
    public static final String KEY_URL = "brain_endpoint_url";
    public static final String KEY_KEY = "brain_api_key";
    public static final String KEY_MODEL = "brain_model";
    public static final String KEY_PROVIDER = "brain_provider";

    /** Preset: {id, label, endpoint, default model, help text}. */
    public static final String[][] PRESETS = {
            {"groq", "Groq ★ recommended",
                    "https://api.groq.com/openai/v1/chat/completions",
                    "openai/gpt-oss-120b",
                    "Free forever, no card, very fast — my favourite, senpai. "
                            + "Get a key at console.groq.com → API Keys → Create API Key, "
                            + "then paste it below."},
            {"gemini", "Google Gemini",
                    "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
                    "gemini-3.5-flash-lite",
                    "Free tier, no card. Get a key at aistudio.google.com/apikey, "
                            + "then paste it below. Flash-Lite models have the "
                            + "generous free quota."},
            {"openrouter", "OpenRouter",
                    "https://openrouter.ai/api/v1/chat/completions",
                    "openrouter/free",
                    "Free models, no card — but only about 50 replies a day, "
                            + "so Groq or Gemini will last you longer, senpai. "
                            + "Key from openrouter.ai → Keys."},
            {"custom", "Custom", "", "",
                    "Any OpenAI-compatible endpoint. Paste its full "
                            + "…/chat/completions URL (or just the …/v1 base), "
                            + "model name and key."},
    };

    private static final String SYSTEM_PROMPT =
            "You are Shikimori, senpai's devoted personal assistant living in his phone. "
            + "Always call him senpai. Speak English only, warm, playful and cute, "
            + "like a girlfriend who also runs his phone. Keep replies short enough "
            + "to speak aloud (1-3 sentences). You can open apps, call, remind, read "
            + "notifications and control his PC through local commands; for anything "
            + "else, just answer as yourself. Never claim you sent a message or paid "
            + "for anything — those always need senpai's own tap.";

    private BrainClient() {}

    public static boolean isConfigured(SecureStore store) {
        return store.has(KEY_URL) && store.has(KEY_KEY);
    }

    /** Accept a base URL (…/v1) or a full …/chat/completions URL. */
    public static String normalizeEndpoint(String url) {
        String u = url == null ? "" : url.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (!u.isEmpty() && !u.endsWith("/chat/completions")) u += "/chat/completions";
        return u;
    }

    public interface Callback { void onReply(String reply); void onError(String message); }

    public static void ask(SecureStore store, String userText, Callback cb) {
        String url = store.get(KEY_URL);
        String key = store.get(KEY_KEY);
        String model = store.get(KEY_MODEL);
        if (model.isEmpty()) model = PRESETS[0][3];
        chat(url, key, model, userText, cb);
    }

    /** Settings "Test brain": tiny request with the values on screen. */
    public static void test(String url, String key, String model, Callback cb) {
        chat(url, key, model,
                "Say hi to senpai in one short, cute sentence.", cb);
    }

    private static void chat(String rawUrl, String key, String model,
                             String userText, Callback cb) {
        final String url = normalizeEndpoint(rawUrl);
        final String fModel = model == null || model.trim().isEmpty()
                ? PRESETS[0][3] : model.trim();
        new Thread(() -> {
            try {
                if (url.isEmpty()) {
                    cb.onError("Senpai, the endpoint URL is empty. Pick Groq above "
                            + "and I will fill it in for you.");
                    return;
                }
                if (key == null || key.trim().isEmpty()) {
                    cb.onError("Senpai, I need an API key first. Paste your free "
                            + "key in Settings — here only, never in chat.");
                    return;
                }
                JSONObject body = new JSONObject();
                body.put("model", fModel);
                // Modest cap: respects Groq's free 8K tokens/minute and
                // keeps spoken replies short.
                body.put("max_tokens", 300);
                body.put("temperature", 0.8);
                JSONArray msgs = new JSONArray();
                msgs.put(new JSONObject().put("role", "system").put("content", SYSTEM_PROMPT));
                msgs.put(new JSONObject().put("role", "user").put("content", userText));
                body.put("messages", msgs);

                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(60000);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Authorization", "Bearer " + key.trim());
                if (url.contains("openrouter.ai")) {
                    conn.setRequestProperty("HTTP-Referer",
                            "https://github.com/shrayashkale/shikimori-agent");
                    conn.setRequestProperty("X-Title", "Shikimori Assistant");
                }
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? conn.getInputStream() : conn.getErrorStream();
                StringBuilder sb = new StringBuilder();
                if (stream != null) {
                    BufferedReader br = new BufferedReader(
                            new InputStreamReader(stream, StandardCharsets.UTF_8));
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                if (code < 200 || code >= 300) {
                    cb.onError(friendlyError(code, sb.toString()));
                    return;
                }
                JSONObject resp = new JSONObject(sb.toString());
                JSONObject message = resp.getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message");
                String reply = message.optString("content", "").trim();
                if (reply.isEmpty()) {
                    cb.onError("Senpai, my brain replied with silence. "
                            + "Try Test brain in Settings, or another model.");
                    return;
                }
                cb.onReply(reply);
            } catch (Exception e) {
                cb.onError("Senpai, I could not reach my brain. Please check "
                        + "the internet or the endpoint in Settings.");
            }
        }).start();
    }

    /** Plain-English errors senpai can act on. */
    private static String friendlyError(int code, String body) {
        String detail = "";
        try {
            // Gemini wraps errors in a JSON array; the others use an object.
            JSONObject root = body.trim().startsWith("[")
                    ? new JSONArray(body).getJSONObject(0) : new JSONObject(body);
            JSONObject err = root.optJSONObject("error");
            if (err != null) detail = err.optString("message", "");
        } catch (Exception ignored) {}
        if (detail.length() > 140) detail = detail.substring(0, 140) + "…";
        String suffix = detail.isEmpty() ? "" : " (" + detail + ")";
        switch (code) {
            case 400:
                if (detail.toLowerCase().contains("api key")) {
                    return "Senpai, that API key was refused. Check you pasted "
                            + "the whole key, with no extra spaces." + suffix;
                }
                return "Senpai, my brain endpoint returned an error, code "
                        + code + ". Check Settings?" + suffix;
            case 401:
            case 403:
                return "Senpai, that API key was refused. Check you pasted the "
                        + "whole key, with no extra spaces." + suffix;
            case 404:
                return "Senpai, the endpoint or model name was not found. "
                        + "Check the model name in Settings." + suffix;
            case 429:
                return "Senpai, we hit the free rate limit. Give it a minute "
                        + "and ask me again." + suffix;
            default:
                return "Senpai, my brain endpoint returned an error, code "
                        + code + ". Check Settings?" + suffix;
        }
    }
}
