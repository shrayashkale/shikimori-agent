package com.shikimori.assistant;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Phase 3 Lenovo bridge client. Sends a JSON command to the bridge
 * endpoint senpai configures in Settings (e.g. the Tailscale funnel URL
 * of his Lenovo MCP bridge) with an X-API-Key header. Key is stored
 * encrypted on-device, never hardcoded. Unconfigured = graceful message.
 */
public final class LenovoBridgeClient {
    public static final String KEY_URL = "lenovo_bridge_url";
    public static final String KEY_KEY = "lenovo_bridge_key";

    private LenovoBridgeClient() {}

    public static boolean isConfigured(SecureStore store) {
        return store.has(KEY_URL);
    }

    public interface Callback { void onReply(String reply); void onError(String message); }

    public static void sendCommand(SecureStore store, String command, Callback cb) {
        String url = store.get(KEY_URL);
        String key = store.get(KEY_KEY);
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("command", command);
                body.put("source", "shikimori-android");
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("Content-Type", "application/json");
                if (!key.isEmpty()) conn.setRequestProperty("X-API-Key", key);
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                BufferedReader br = new BufferedReader(new InputStreamReader(
                        code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                        StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                if (code >= 200 && code < 300) {
                    String msg = "Done, senpai — I told your PC.";
                    try {
                        JSONObject resp = new JSONObject(sb.toString());
                        if (resp.has("reply")) msg = resp.getString("reply");
                        else if (resp.has("message")) msg = resp.getString("message");
                    } catch (Exception ignored) { }
                    cb.onReply(msg);
                } else {
                    cb.onError("Senpai, the PC bridge returned an error, code " + code + ". Is the laptop on and the bridge window open?");
                }
            } catch (Exception e) {
                cb.onError("Senpai, I could not connect to your PC. "
                        + "Is the laptop awake and Shikimori Link running?");
            }
        }).start();
    }
}
