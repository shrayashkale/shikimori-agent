package com.shikimori.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * In-app self-update via GitHub Releases (public repo, no auth).
 * Never auto-installs: senpai taps "Update now", then taps Install in
 * the system installer. Background network, main-thread callbacks.
 */
public final class UpdateManager {
    private static final String LATEST_API =
            "https://api.github.com/repos/shrayashkale/shikimori-agent/releases/latest";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Last update found (voice command hands off to ShikimoriHomeActivity UI). */
    public static volatile Release pendingRelease;

    public static final class Release {
        public String version;      // e.g. "1.4"
        public String tag;          // e.g. "v1.4"
        public String notes;
        public String apkUrl;
        public long apkSize;
    }

    public interface CheckCallback {
        void onUpdateAvailable(Release release);
        void onUpToDate(String currentVersion);
        void onError(String personaMessage);
    }

    public interface DownloadCallback {
        void onProgress(int percent);
        void onReady(File apk);
        void onError(String personaMessage);
    }

    private UpdateManager() {}

    public static String currentVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "0" : pi.versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    /** manual=true: report up-to-date/errors. manual=false: only report updates. */
    public static void check(Context ctx, boolean manual, CheckCallback cb) {
        String current = currentVersion(ctx);
        new Thread(() -> {
            try {
                HttpURLConnection conn = openFollowingRedirects(LATEST_API);
                int code = conn.getResponseCode();
                if (code == 403 || code == 429) {
                    if (manual) post(() -> cb.onError(
                            "Senpai, GitHub asked us to wait a little. Please try again in a few minutes."));
                    return;
                }
                if (code != 200) throw new Exception("HTTP " + code);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(
                        conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                JSONObject json = new JSONObject(sb.toString());
                Release rel = new Release();
                rel.tag = json.optString("tag_name", "");
                rel.version = rel.tag.startsWith("v") ? rel.tag.substring(1) : rel.tag;
                rel.notes = json.optString("body", "");
                JSONArray assets = json.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        String name = a.optString("name", "");
                        if (name.toLowerCase().endsWith(".apk")) {
                            rel.apkUrl = a.optString("browser_download_url", "");
                            rel.apkSize = a.optLong("size", 0);
                            break;
                        }
                    }
                }
                if (rel.version.isEmpty() || rel.apkUrl == null || rel.apkUrl.isEmpty()) {
                    if (manual) post(() -> cb.onError(
                            "Senpai, the latest release has no APK attached. "
                            + "Let us check again in a little while, senpai."));
                    return;
                }
                if (isNewer(rel.version, current)) {
                    pendingRelease = rel;
                    post(() -> cb.onUpdateAvailable(rel));
                } else if (manual) {
                    post(() -> cb.onUpToDate(current));
                }
            } catch (Exception e) {
                if (manual) post(() -> cb.onError(
                        "Senpai, I could not check for updates. Please check the internet and try again."));
            }
        }).start();
    }

    public static void download(Context ctx, Release rel, DownloadCallback cb) {
        File dir = new File(ctx.getCacheDir(), "updates");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File out = new File(dir, "shikimori-assistant-" + rel.version + ".apk");
        new Thread(() -> {
            try {
                HttpURLConnection conn = openFollowingRedirects(rel.apkUrl);
                if (conn.getResponseCode() != 200) {
                    throw new Exception("HTTP " + conn.getResponseCode());
                }
                long total = conn.getContentLengthLong();
                if (total <= 0) total = rel.apkSize;
                long done = 0;
                int lastPct = -1;
                try (InputStream in = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        fos.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int pct = (int) Math.min(100, done * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                post(() -> cb.onProgress(pct));
                            }
                        }
                    }
                }
                if (out.length() == 0) throw new Exception("empty download");
                post(() -> cb.onReady(out));
            } catch (Exception e) {
                post(() -> cb.onError(
                        "Senpai, the download stopped midway. Check the internet and tap Update now again."));
            }
        }).start();
    }

    /** Returns false if install-unknown-apps permission still needed. */
    public static boolean launchInstall(Activity activity, File apk) {
        if (Build.VERSION.SDK_INT >= 26
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            return false;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ApkFileProvider.uriForFile(apk),
                "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(i);
        return true;
    }

    public static void openInstallPermissionSettings(Activity activity) {
        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + activity.getPackageName()));
        activity.startActivity(i);
    }

    static boolean isNewer(String candidate, String current) {
        int[] a = parse(candidate), b = parse(current);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] parse(String v) {
        String[] parts = v.trim().split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (Exception e) {
                out[i] = 0;
            }
        }
        return out;
    }

    /** HttpURLConnection won't reliably follow cross-host redirects; do it manually. */
    private static HttpURLConnection openFollowingRedirects(String url) throws Exception {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", "ShikimoriAssistant");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new Exception("redirect without Location");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("too many redirects");
    }

    private static void post(Runnable r) { MAIN.post(r); }
}
