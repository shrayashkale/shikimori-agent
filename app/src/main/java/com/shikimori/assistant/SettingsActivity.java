package com.shikimori.assistant;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Settings (v1.5): cloud voice + phone-voice fallback, free brain
 * presets (Groq recommended / Gemini / OpenRouter / Custom) with a
 * Test brain button, and the Lenovo bridge. Keys are AES-GCM
 * encrypted via SecureStore, never shown after saving. Senpai
 * pastes keys here only — never in chat.
 */
public class SettingsActivity extends Activity {
    private SecureStore store;
    private EditText brainUrl, brainKey, brainModel, bridgeUrl, bridgeKey;
    private LinearLayout voiceList, cloudVoiceList, presetRows;
    private TextView brainHelp, brainStatus;
    private String selectedProvider = "groq";

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new SecureStore(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.pageBackground());
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        root.setPadding(pad, Ui.dp(this, 28), pad, Ui.dp(this, 32));
        scroll.addView(root);

        root.addView(Ui.text(this, "Settings", 28, Ui.INK, true));
        root.addView(Ui.text(this, "Make me sound and think like your Shikimori, senpai.",
                14, Ui.PINK_SOFT, false));

        // --- Voice ---
        root.addView(Ui.sectionLabel(this, "My voice"));
        LinearLayout voiceCard = Ui.cardLayout(this);
        voiceCard.addView(Ui.text(this,
                "Shikimori cloud voice: a sweet neural voice, free with no "
                        + "key. It needs internet; if it ever fails I quietly "
                        + "use the phone voice below instead, so I never go silent.",
                14, Ui.MUTED, false));
        voiceCard.addView(cloudToggleRow());
        cloudVoiceList = new LinearLayout(this);
        cloudVoiceList.setOrientation(LinearLayout.VERTICAL);
        voiceCard.addView(cloudVoiceList);
        fillCloudVoices();

        TextView deviceLabel = Ui.text(this, "PHONE VOICE (OFFLINE FALLBACK)",
                11, Ui.PINK_SOFT, true);
        deviceLabel.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(this, 20);
        deviceLabel.setLayoutParams(dlp);
        voiceCard.addView(deviceLabel);
        voiceCard.addView(Ui.text(this,
                "Tap Preview on each phone voice and pick the one that "
                        + "sounds most like me. I will remember your choice.",
                14, Ui.MUTED, false));
        voiceList = new LinearLayout(this);
        voiceList.setOrientation(LinearLayout.VERTICAL);
        voiceCard.addView(voiceList);
        root.addView(voiceCard);
        AssistantTts.get(this).whenReady(() -> runOnUiThread(this::fillVoices));

        // --- Brain ---
        root.addView(Ui.sectionLabel(this, "Brain plug-in — free, no card"));
        LinearLayout brainCard = Ui.cardLayout(this);
        brainCard.addView(Ui.text(this,
                "Pick a free brain, paste its key, tap Test brain, then Save. "
                        + "After that I answer anything as myself. Paste keys "
                        + "here only, senpai — never share them in chat.",
                14, Ui.MUTED, false));
        presetRows = new LinearLayout(this);
        presetRows.setOrientation(LinearLayout.VERTICAL);
        brainCard.addView(presetRows);
        brainHelp = Ui.text(this, "", 13, Ui.PINK_SOFT, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, 12);
        brainHelp.setLayoutParams(hlp);
        brainCard.addView(brainHelp);

        String savedUrl = store.get(BrainClient.KEY_URL);
        String savedModel = store.get(BrainClient.KEY_MODEL);
        selectedProvider = inferProvider(savedUrl);
        brainUrl = field(brainCard, "Endpoint URL (…/v1/chat/completions)", savedUrl, false);
        brainModel = field(brainCard, "Model name (you can change this)", savedModel, false);
        brainKey = field(brainCard, store.has(BrainClient.KEY_KEY)
                ? "API key saved (type to replace)" : "Paste your free API key here",
                "", true);
        // First run: preselect Groq and prefill, so only the key is missing.
        applyPreset(selectedProvider, savedUrl.isEmpty());

        Button test = Ui.ghost(this, "Test brain");
        test.setOnClickListener(v -> testBrain());
        brainCard.addView(test);
        brainStatus = Ui.text(this, "", 14, Ui.MUTED, false);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(this, 10);
        brainStatus.setLayoutParams(stlp);
        brainCard.addView(brainStatus);
        root.addView(brainCard);

        // --- Lenovo bridge ---
        root.addView(Ui.sectionLabel(this, "Lenovo PC bridge"));
        LinearLayout bridgeCard = Ui.cardLayout(this);
        bridgeCard.addView(Ui.text(this,
                "Your PC bridge URL (Tailscale funnel) + API key. Then just say: "
                        + "“PC, play a song”.", 14, Ui.MUTED, false));
        bridgeUrl = field(bridgeCard, "Bridge URL", store.get(LenovoBridgeClient.KEY_URL), false);
        bridgeKey = field(bridgeCard, store.has(LenovoBridgeClient.KEY_KEY)
                ? "Bridge key saved (type to replace)" : "Bridge API key", "", true);
        root.addView(bridgeCard);

        // --- Wake word (v1.7) ---
        root.addView(Ui.sectionLabel(this, "Wake word"));
        LinearLayout wakeCard = Ui.cardLayout(this);
        wakeCard.addView(Ui.text(this,
                "Say “Hey Tars” (or “Hey Shikimori”), then your command — "
                        + "like Hey Google. Honest note: while it is on I keep "
                        + "the mic warm and use extra battery, with a permanent "
                        + "notification so you always know. I pause inside "
                        + "payment apps and while I am speaking. Vivo: keep "
                        + "Autostart ON and battery Unrestricted, or I get put "
                        + "to sleep in the background.", 14, Ui.MUTED, false));
        wakeCard.addView(wakeToggleRow());
        root.addView(wakeCard);

        // --- Payment safety note (v1.6) ---
        root.addView(Ui.sectionLabel(this, "Payment safety"));
        LinearLayout payCard = Ui.cardLayout(this);
        payCard.addView(Ui.text(this,
                "I hide my bubble and stop my hands automatically inside banking "
                        + "and UPI apps, senpai. Honest note: some payment apps check "
                        + "whether ANY accessibility service is switched on at all, and "
                        + "auto-hiding cannot satisfy those. If one still complains, use "
                        + "\u201cPause hands for payments\u201d on the home screen (or say "
                        + "\u201cpause hands\u201d) and switch Shikimori hands OFF in "
                        + "Accessibility settings while you pay.", 14, Ui.MUTED, false));
        root.addView(payCard);

        Button save = Ui.primary(this, "Save");
        LinearLayout.LayoutParams slp = (LinearLayout.LayoutParams) save.getLayoutParams();
        slp.topMargin = Ui.dp(this, 22);
        save.setOnClickListener(v -> {
            store.put(BrainClient.KEY_PROVIDER, selectedProvider);
            store.put(BrainClient.KEY_URL,
                    BrainClient.normalizeEndpoint(brainUrl.getText().toString()));
            store.put(BrainClient.KEY_MODEL, brainModel.getText().toString().trim());
            if (!brainKey.getText().toString().trim().isEmpty()) {
                store.put(BrainClient.KEY_KEY, brainKey.getText().toString().trim());
            }
            store.put(LenovoBridgeClient.KEY_URL, bridgeUrl.getText().toString().trim());
            if (!bridgeKey.getText().toString().trim().isEmpty()) {
                store.put(LenovoBridgeClient.KEY_KEY, bridgeKey.getText().toString().trim());
            }
            Toast.makeText(this, "Saved, senpai 💗 Your keys stay encrypted on this phone.",
                    Toast.LENGTH_LONG).show();
            finish();
        });
        root.addView(save);
        setContentView(scroll);
    }

    // --- Wake word ---

    private View wakeToggleRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 14);
        row.setLayoutParams(rlp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Ui.text(this, "Wake word: “Hey Tars”", 15, Ui.INK, true));
        col.addView(Ui.text(this, "Off by default — you choose, senpai",
                12, Ui.MUTED, false));
        row.addView(col);

        Switch toggle = new Switch(this);
        toggle.setShowText(false);
        toggle.setChecked(WakeWordService.isEnabled(this));
        toggle.setThumbTintList(ColorStateList.valueOf(Ui.PINK));
        toggle.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Ui.PINK_DEEP, Ui.CARD_EDGE}));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (checked && checkSelfPermission(
                    android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        android.Manifest.permission.RECORD_AUDIO}, 12);
            }
            WakeWordService.setEnabled(this, checked);
            Toast.makeText(this, checked
                            ? "Wake word on, senpai 💗 Say Hey Tars."
                            : "Wake word off, senpai.",
                    Toast.LENGTH_SHORT).show();
        });
        row.addView(toggle);
        return row;
    }

    // --- Cloud voice ---

    private View cloudToggleRow() {
        AssistantTts tts = AssistantTts.get(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 14);
        row.setLayoutParams(rlp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Ui.text(this, "Use my cloud voice", 15, Ui.INK, true));
        col.addView(Ui.text(this, "Sweetest me, senpai — Ana by default",
                12, Ui.MUTED, false));
        row.addView(col);

        Switch toggle = new Switch(this);
        toggle.setShowText(false);
        toggle.setChecked(tts.isCloudEnabled());
        toggle.setThumbTintList(ColorStateList.valueOf(Ui.PINK));
        toggle.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Ui.PINK_DEEP, Ui.CARD_EDGE}));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            tts.setCloudEnabled(checked);
            Toast.makeText(this, checked
                            ? "Cloud voice on, senpai 💗"
                            : "Phone voice only, senpai.",
                    Toast.LENGTH_SHORT).show();
            if (checked) tts.previewCloud(tts.cloudVoiceId());
        });
        row.addView(toggle);
        return row;
    }

    private void fillCloudVoices() {
        cloudVoiceList.removeAllViews();
        AssistantTts tts = AssistantTts.get(this);
        String current = tts.cloudVoiceId();
        for (String[] voice : EdgeTtsClient.VOICES) {
            boolean active = voice[0].equals(current);
            LinearLayout row = voiceRow(active,
                    voice[1] + (active ? " 💗" : ""),
                    active ? "My voice right now — " + voice[2] : voice[2],
                    () -> tts.previewCloud(voice[0]),
                    active ? null : () -> {
                        tts.chooseCloudVoice(voice[0]);
                        fillCloudVoices();
                    });
            cloudVoiceList.addView(row);
        }
    }

    // --- Phone voices ---

    private void fillVoices() {
        voiceList.removeAllViews();
        AssistantTts tts = AssistantTts.get(this);
        List<Voice> voices = tts.englishVoices();
        if (voices.isEmpty()) {
            voiceList.addView(Ui.text(this,
                    "No English voices found on this phone yet, senpai. "
                            + "Install Google Speech Services voices and come back.",
                    14, Ui.MUTED, false));
            return;
        }
        String current = tts.currentVoiceName();
        int shown = 0;
        for (Voice v : voices) {
            if (shown++ >= 8) break;   // best 8 is plenty to choose from
            boolean active = v.getName().equals(current);
            voiceList.addView(voiceRow(active,
                    AssistantTts.describe(v),
                    active ? "My phone voice right now 💗" : v.getName(),
                    () -> tts.preview(v),
                    active ? null : () -> {
                        tts.chooseVoice(v);
                        fillVoices();
                    }));
        }
    }

    /** Shared voice row: dot, title/subtitle, Preview, Pick/Chosen. */
    private LinearLayout voiceRow(boolean active, String title, String subtitle,
                                  Runnable preview, Runnable pick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 12);
        row.setLayoutParams(rlp);
        row.addView(Ui.dot(this, active));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Ui.text(this, title, 15, Ui.INK, active));
        col.addView(Ui.text(this, subtitle, 12,
                active ? Ui.PINK_SOFT : Ui.MUTED, false));
        row.addView(col);

        Button previewBtn = Ui.ghost(this, "▶ Preview");
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = 0;
        plp.rightMargin = Ui.dp(this, 8);
        previewBtn.setLayoutParams(plp);
        previewBtn.setMinHeight(Ui.dp(this, 42));
        previewBtn.setOnClickListener(x -> preview.run());
        row.addView(previewBtn);

        Button pickBtn = active ? Ui.primary(this, "Chosen") : Ui.ghost(this, "Pick");
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = 0;
        pickBtn.setLayoutParams(klp);
        pickBtn.setMinHeight(Ui.dp(this, 42));
        pickBtn.setEnabled(!active);
        if (pick != null) pickBtn.setOnClickListener(x -> pick.run());
        row.addView(pickBtn);
        return row;
    }

    // --- Brain presets ---

    private String inferProvider(String savedUrl) {
        String saved = store.get(BrainClient.KEY_PROVIDER);
        if (!saved.isEmpty()) return saved;
        if (savedUrl.isEmpty()) return "groq";
        for (String[] preset : BrainClient.PRESETS) {
            if (!preset[2].isEmpty()
                    && BrainClient.normalizeEndpoint(savedUrl).equals(preset[2])) {
                return preset[0];
            }
        }
        return "custom";
    }

    private void applyPreset(String providerId, boolean fillFields) {
        selectedProvider = providerId;
        String[] chosen = BrainClient.PRESETS[BrainClient.PRESETS.length - 1];
        for (String[] preset : BrainClient.PRESETS) {
            if (preset[0].equals(providerId)) chosen = preset;
        }
        if (fillFields && !chosen[2].isEmpty()) {
            brainUrl.setText(chosen[2]);
            brainModel.setText(chosen[3]);
        }
        brainHelp.setText(chosen[4]);
        rebuildPresetButtons();
    }

    private void rebuildPresetButtons() {
        presetRows.removeAllViews();
        for (int i = 0; i < BrainClient.PRESETS.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 2, BrainClient.PRESETS.length); j++) {
                String[] preset = BrainClient.PRESETS[j];
                boolean active = preset[0].equals(selectedProvider);
                Button b = active ? Ui.primary(this, preset[1]) : Ui.ghost(this, preset[1]);
                b.setTextSize(13);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.topMargin = Ui.dp(this, 10);
                if (j == i) lp.rightMargin = Ui.dp(this, 8);
                b.setLayoutParams(lp);
                b.setOnClickListener(v -> applyPreset(preset[0], true));
                row.addView(b);
            }
            presetRows.addView(row);
        }
    }

    private void testBrain() {
        String key = brainKey.getText().toString().trim();
        if (key.isEmpty()) key = store.get(BrainClient.KEY_KEY);
        brainStatus.setTextColor(Ui.MUTED);
        brainStatus.setText("Testing my brain, senpai…");
        BrainClient.test(brainUrl.getText().toString(), key,
                brainModel.getText().toString(), new BrainClient.Callback() {
                    @Override public void onReply(String reply) {
                        runOnUiThread(() -> {
                            brainStatus.setTextColor(Ui.GREEN);
                            brainStatus.setText("It works, senpai! I said: “" + reply
                                    + "” Now tap Save and ask me anything.");
                            AssistantTts.get(SettingsActivity.this).speak(reply);
                        });
                    }

                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            brainStatus.setTextColor(Ui.AMBER);
                            brainStatus.setText(message);
                        });
                    }
                });
    }

    private EditText field(LinearLayout parent, String hint, String value, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setHintTextColor(Ui.MUTED);
        e.setTextColor(Ui.INK);
        e.setTextSize(15);
        e.setBackground(Ui.input(this));
        e.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 12);
        e.setLayoutParams(lp);
        parent.addView(e);
        return e;
    }
}
