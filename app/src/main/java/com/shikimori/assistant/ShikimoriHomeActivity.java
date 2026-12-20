package com.shikimori.assistant;

import com.phoneuse.R;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;

/**
 * Home screen (v1.4 premium redesign): navy night + sakura pink,
 * gradient header with the voice-ring icon, card sections, tappable
 * setup checklist with status dots, command chips, styled update card.
 * Vivo note: autostart ON + battery unrestricted, or FuntouchOS kills
 * background services silently — the checklist says so plainly.
 */
public class ShikimoriHomeActivity extends Activity {
    private CommandRouter router;
    private TextView log;
    private LinearLayout checks;
    private LinearLayout updateSlot;
    private TextView statusLine;
    private Button pauseHandsBtn;
    private Switch wakeSwitch;
    private TextView wakeStatus;
    private TextView wakeHeard;
    private final android.os.Handler uiHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean syncingWakeSwitch;
    private File downloadedApk;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.pageBackground());
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);

        root.addView(header());

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        body.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 32));
        root.addView(body);

        // Update card slot (appears only when an update exists)
        updateSlot = new LinearLayout(this);
        updateSlot.setOrientation(LinearLayout.VERTICAL);
        body.addView(updateSlot);

        // Talk card
        body.addView(Ui.sectionLabel(this, "Talk to Shikimori"));
        LinearLayout talkCard = Ui.cardLayout(this);
        Button talk = Ui.primary(this, "🎤  Tap to talk");
        talk.setOnClickListener(v -> startActivity(new Intent(this, VoiceActivity.class)));
        talkCard.addView(talk);
        Button bubble = Ui.ghost(this, "🌸  Start floating bubble");
        bubble.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } else {
                startForegroundService(new Intent(this, BubbleService.class));
                say("Your bubble is out, senpai. Tap it anywhere to talk to me.");
            }
        });
        talkCard.addView(bubble);
        talkCard.addView(chipsRow());
        body.addView(talkCard);

        // Setup checklist
        body.addView(Ui.sectionLabel(this, "Setup checklist"));
        checks = new LinearLayout(this);
        checks.setOrientation(LinearLayout.VERTICAL);
        body.addView(checks);

        // Payment safety (v1.6)
        body.addView(Ui.sectionLabel(this, "Payment safety"));
        LinearLayout payCard = Ui.cardLayout(this);
        payCard.addView(Ui.text(this,
                "When a banking or UPI app opens, I hide my bubble and stop my "
                        + "hands automatically, senpai. If a payment app still says "
                        + "\u201charmful app detected\u201d, it is checking whether ANY "
                        + "accessibility service is on — pause my hands below, switch "
                        + "Shikimori hands OFF in the settings that open, pay, then "
                        + "resume. Voice and bubble keep working either way.",
                14, Ui.MUTED, false));
        pauseHandsBtn = Ui.primary(this, "🛡  Pause hands for payments");
        pauseHandsBtn.setOnClickListener(v -> togglePauseHands());
        payCard.addView(pauseHandsBtn);
        body.addView(payCard);

        // Wake word (v1.7): "Hey Tars", like Hey Google
        body.addView(Ui.sectionLabel(this, "Wake word"));
        LinearLayout wakeCard = Ui.cardLayout(this);
        LinearLayout wakeRow = new LinearLayout(this);
        wakeRow.setOrientation(LinearLayout.HORIZONTAL);
        wakeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout wakeCol = new LinearLayout(this);
        wakeCol.setOrientation(LinearLayout.VERTICAL);
        wakeCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wakeCol.addView(Ui.text(this, "Wake word: “Hey Tars”", 16, Ui.INK, true));
        wakeCol.addView(Ui.text(this,
                "Say “Tars, open WhatsApp” or “Tars, play kuch to hai yahan "
                        + "in Velune” — no tapping needed. “Hey Shikimori” works too.",
                13, Ui.MUTED, false));
        wakeRow.addView(wakeCol);
        wakeSwitch = new Switch(this);
        wakeSwitch.setShowText(false);
        wakeSwitch.setThumbTintList(ColorStateList.valueOf(Ui.PINK));
        wakeSwitch.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Ui.PINK_DEEP, Ui.CARD_EDGE}));
        wakeSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (syncingWakeSwitch) return;
            if (checked && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{Manifest.permission.RECORD_AUDIO}, 11);
            }
            WakeWordService.setEnabled(this, checked);
            say(checked
                    ? "Wake word on, senpai. Say Hey Tars, then your command."
                    : "Wake word off, senpai. Tap my bubble when you need me.");
        });
        wakeRow.addView(wakeSwitch);
        wakeCard.addView(wakeRow);
        TextView wakeNote = Ui.text(this,
                "Honest note, senpai: while this is on I keep the mic warm "
                        + "and use extra battery, and a notification stays up so "
                        + "you always know. I pause myself inside payment apps "
                        + "and while I am speaking. On Vivo, keep Autostart ON "
                        + "and battery Unrestricted or the phone will put me to "
                        + "sleep; after a reboot, open me once if I go quiet.",
                13, Ui.MUTED, false);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Ui.dp(this, 12);
        wakeNote.setLayoutParams(wlp);
        wakeCard.addView(wakeNote);
        // v1.8: live wake status + last heard + test screen, so a
        // silent wake-word failure is visible instead of mysterious.
        wakeStatus = Ui.text(this, WakeWordService.statusText(this),
                14, Ui.GREEN, true);
        LinearLayout.LayoutParams wsp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wsp.topMargin = Ui.dp(this, 14);
        wakeStatus.setLayoutParams(wsp);
        wakeCard.addView(wakeStatus);
        wakeHeard = Ui.text(this, "Last heard:\n"
                + WakeWordService.lastHeardText(this), 13, Ui.MUTED, false);
        LinearLayout.LayoutParams whp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        whp.topMargin = Ui.dp(this, 8);
        wakeHeard.setLayoutParams(whp);
        wakeCard.addView(wakeHeard);
        Button testWake = Ui.ghost(this, "🎧  Test wake word");
        testWake.setOnClickListener(v -> {
            Intent i = new Intent(this, VoiceActivity.class);
            i.putExtra(VoiceActivity.EXTRA_WAKE_TEST, true);
            startActivity(i);
        });
        wakeCard.addView(testWake);
        body.addView(wakeCard);

        // Type a command
        body.addView(Ui.sectionLabel(this, "Type a command"));
        LinearLayout typeCard = Ui.cardLayout(this);
        EditText input = new EditText(this);
        input.setHint("open WhatsApp · flashlight on · Hungary deadline…");
        input.setHintTextColor(Ui.MUTED);
        input.setTextColor(Ui.INK);
        input.setTextSize(15);
        input.setBackground(Ui.input(this));
        input.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        typeCard.addView(input);
        Button send = Ui.primary(this, "Tell Shikimori");
        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                log.append("\nSenpai: " + text);
                input.setText("");
                router.handle(text);
            }
        });
        typeCard.addView(send);
        body.addView(typeCard);

        // Conversation log
        body.addView(Ui.sectionLabel(this, "Conversation"));
        LinearLayout logCard = Ui.cardLayout(this);
        log = Ui.text(this, "Shikimori: Hi senpai, I am here. 💗", 15, Ui.INK, false);
        logCard.addView(log);
        body.addView(logCard);

        // Settings + updates
        body.addView(Ui.sectionLabel(this, "Shikimori settings"));
        LinearLayout setCard = Ui.cardLayout(this);
        Button settings = Ui.ghost(this, "⚙  Voice, brain + PC bridge");
        settings.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        setCard.addView(settings);
        Button checkUpdate = Ui.ghost(this, "🔄  Check for updates  ·  v"
                + UpdateManager.currentVersion(this));
        checkUpdate.setOnClickListener(v -> checkForUpdates(true));
        setCard.addView(checkUpdate);
        body.addView(setCard);

        setContentView(scroll);
        router = new CommandRouter(this, this::say);
        requestRuntimePermissions();
        if (UpdateManager.pendingRelease != null) {
            showUpdateCard(UpdateManager.pendingRelease);
        } else {
            checkForUpdates(false);
        }
    }

    /** Gradient header: icon, name, live status line. */
    private View header() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackground(Ui.headerBackground());
        int pad = Ui.dp(this, 22);
        h.setPadding(pad, Ui.dp(this, 34), pad, Ui.dp(this, 26));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_bubble);
        int s = Ui.dp(this, 64);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(s, s);
        ilp.rightMargin = Ui.dp(this, 16);
        icon.setLayoutParams(ilp);
        h.addView(icon);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, "Shikimori", 30, Ui.INK, true);
        col.addView(title);
        statusLine = Ui.text(this, "Your personal assistant, senpai 💗", 14, Ui.PINK_SOFT, false);
        col.addView(statusLine);
        h.addView(col);
        return h;
    }

    /** Example command chips — tap one and she just does it. */
    private View chipsRow() {
        String[] examples = {"open WhatsApp", "flashlight on", "read notifications",
                "Hungary deadline", "remind me in 10 minutes", "check for updates"};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String ex : examples) {
            row.addView(Ui.chipView(this, ex, v -> {
                log.append("\nSenpai: " + ex);
                router.handle(ex);
            }));
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        hs.setLayoutParams(lp);
        hs.addView(row);
        return hs;
    }

    private void checkForUpdates(boolean manual) {
        if (manual) say("Checking for updates, senpai...");
        UpdateManager.check(this, manual, new UpdateManager.CheckCallback() {
            @Override public void onUpdateAvailable(UpdateManager.Release rel) {
                say("Senpai, a new update is available — version " + rel.version + ".");
                showUpdateCard(rel);
            }
            @Override public void onUpToDate(String current) {
                say("Senpai, you are on the latest version — v" + current + ".");
            }
            @Override public void onError(String message) { say(message); }
        });
    }

    private void showUpdateCard(UpdateManager.Release rel) {
        runOnUiThread(() -> {
            updateSlot.removeAllViews();
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.accentCard(this));
            card.setElevation(Ui.dp(this, 6));
            int p = Ui.dp(this, 18);
            card.setPadding(p, p, p, p);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 14);
            card.setLayoutParams(lp);

            card.addView(Ui.text(this, "🌸  New update: v" + rel.version
                    + (rel.apkSize > 0 ? "  ·  " + Math.max(1, rel.apkSize / 1024) + " KB" : ""),
                    17, Ui.INK, true));
            if (rel.notes != null && !rel.notes.trim().isEmpty()) {
                String n = rel.notes.trim();
                TextView notes = Ui.text(this,
                        n.length() > 300 ? n.substring(0, 300) + "…" : n, 13, Ui.MUTED, false);
                LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                nlp.topMargin = Ui.dp(this, 8);
                notes.setLayoutParams(nlp);
                card.addView(notes);
            }
            ProgressBar bar = new ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setVisibility(View.GONE);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = Ui.dp(this, 12);
            bar.setLayoutParams(blp);
            card.addView(bar);
            TextView status = Ui.text(this, "", 13, Ui.PINK_SOFT, false);
            card.addView(status);

            Button updateNow = Ui.primary(this, "⬇  Update now");
            updateNow.setOnClickListener(v -> {
                if (downloadedApk != null && downloadedApk.isFile()) {
                    installDownloaded(status, updateNow);
                    return;
                }
                updateNow.setEnabled(false);
                bar.setVisibility(View.VISIBLE);
                status.setText("Downloading, senpai... 0%");
                UpdateManager.download(this, rel, new UpdateManager.DownloadCallback() {
                    @Override public void onProgress(int pct) {
                        runOnUiThread(() -> {
                            bar.setProgress(pct);
                            status.setText("Downloading, senpai... " + pct + "%");
                        });
                    }
                    @Override public void onReady(File apk) {
                        runOnUiThread(() -> {
                            downloadedApk = apk;
                            bar.setProgress(100);
                            status.setText("Download complete, senpai!");
                            installDownloaded(status, updateNow);
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            status.setText(message);
                            updateNow.setEnabled(true);
                            say(message);
                        });
                    }
                });
            });
            card.addView(updateNow);
            updateSlot.addView(card);
        });
    }

    private void installDownloaded(TextView status, Button updateNow) {
        if (downloadedApk == null) return;
        if (!UpdateManager.launchInstall(this, downloadedApk)) {
            status.setText("Senpai, first allow Shikimori to install apps — "
                    + "settings is opening. Allow it, come back, tap Update now again.");
            say("Senpai, I need install permission. Please allow it in settings.");
            updateNow.setEnabled(true);
            UpdateManager.openInstallPermissionSettings(this);
        } else {
            say("The installer is open, senpai. Tap Install and I will be brand new.");
        }
    }

    private void say(String text) {
        runOnUiThread(() -> {
            log.append("\nShikimori: " + text);
            AssistantTts.get(this).speak(text);
        });
    }

    private void requestRuntimePermissions() {
        String[] perms = {Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE,
                Manifest.permission.POST_NOTIFICATIONS};
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (String p : perms) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 3);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshChecks();
        refreshPauseButton();
        if (wakeSwitch != null) {
            syncingWakeSwitch = true;
            wakeSwitch.setChecked(WakeWordService.isEnabled(this));
            syncingWakeSwitch = false;
        }
        // If senpai left the wake word on but Vivo/boot killed the
        // service, opening the app brings her back (foreground start).
        if (WakeWordService.isEnabled(this) && !WakeWordService.isRunning()) {
            WakeWordService.start(this);
        }
        uiHandler.removeCallbacks(wakePoll);
        uiHandler.post(wakePoll);
    }

    @Override protected void onPause() {
        uiHandler.removeCallbacks(wakePoll);
        super.onPause();
    }

    /** Refresh wake status + last-heard once a second while visible. */
    private final Runnable wakePoll = new Runnable() {
        @Override public void run() {
            if (wakeStatus != null) {
                wakeStatus.setText(WakeWordService.statusText(ShikimoriHomeActivity.this));
                wakeHeard.setText("Last heard:\n"
                        + WakeWordService.lastHeardText(ShikimoriHomeActivity.this));
            }
            uiHandler.postDelayed(this, 1000);
        }
    };

    private void togglePauseHands() {
        boolean paused = ShikimoriAccessibilityService.isHandsPaused(this);
        ShikimoriAccessibilityService.setHandsPaused(this, !paused);
        refreshPauseButton();
        if (!paused) {
            say("Hands paused, senpai. In Accessibility settings, switch "
                    + "Shikimori hands OFF, then your payment apps will open. "
                    + "Come back and tap Resume when you are done.");
        } else {
            say("Welcome back, senpai. Switch Shikimori hands back ON in "
                    + "Accessibility settings and I can tap and scroll again.");
        }
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void refreshPauseButton() {
        if (pauseHandsBtn == null) return;
        pauseHandsBtn.setText(ShikimoriAccessibilityService.isHandsPaused(this)
                ? "🌸  Resume hands"
                : "🛡  Pause hands for payments");
    }

    private void refreshChecks() {
        checks.removeAllViews();
        LinearLayout card = Ui.cardLayout(this);
        card.addView(checkRow("Draw over other apps", "For my floating bubble",
                Settings.canDrawOverlays(this),
                () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())))));
        card.addView(divider());
        card.addView(checkRow("Notification access", "So I can read them to you",
                NotificationReaderService.isRunning(),
                () -> startActivity(new Intent(
                        "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))));
        card.addView(divider());
        card.addView(checkRow("Accessibility hands", "Tap, type and scroll for you",
                isAccessibilityEnabled(),
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        checks.addView(card);

        TextView vivo = Ui.text(this,
                "Vivo tip, senpai: Settings → Battery → Shikimori Assistant → "
                        + "Unrestricted, and Autostart ON — otherwise the phone puts me "
                        + "to sleep in the background.", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 12);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        vivo.setLayoutParams(lp);
        checks.addView(vivo);
        updateStatusLine();
    }

    private void updateStatusLine() {
        boolean ready = Settings.canDrawOverlays(this)
                && NotificationReaderService.isRunning() && isAccessibilityEnabled();
        statusLine.setText(ready
                ? "All set, senpai — I am fully awake 💗"
                : "Your personal assistant, senpai 💗");
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(Ui.CARD_EDGE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        lp.topMargin = Ui.dp(this, 14);
        lp.bottomMargin = Ui.dp(this, 14);
        v.setLayoutParams(lp);
        return v;
    }

    /** Tappable checklist row: status dot + title/subtitle + chevron. */
    private View checkRow(String title, String sub, boolean ok, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.dot(this, ok));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        col.setLayoutParams(clp);
        col.addView(Ui.text(this, title, 15, Ui.INK, true));
        col.addView(Ui.text(this, ok ? "Ready" : sub, 13,
                ok ? Ui.GREEN : Ui.MUTED, false));
        row.addView(col);
        row.addView(Ui.text(this, "›", 22, Ui.MUTED, false));
        row.setOnClickListener(v -> action.run());
        return row;
    }

    private boolean isAccessibilityEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(flat)) return false;
        ComponentName me = new ComponentName(this, ShikimoriAccessibilityService.class);
        for (String part : flat.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (cn != null && cn.equals(me)) return true;
        }
        return ShikimoriAccessibilityService.isRunning();
    }
}
