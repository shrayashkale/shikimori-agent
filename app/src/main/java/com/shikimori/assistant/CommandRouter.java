package com.shikimori.assistant;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local command router (phases 1-3). English + Hinglish keywords.
 * Safety law: send/delete/pay/install = read back + explicit confirm.
 * WhatsApp/SMS are only ever drafted and opened for senpai's own tap
 * unless he explicitly confirms after read-back; nothing auto-sends.
 *
 * v1.7: filler stripping ("can you open velune and play..."),
 * compound commands ("open X and play Y", "play Y in velune",
 * "open X and call Y"), fuzzy app-name matching, and music that
 * prefers Velune (media-search intent, then accessibility search,
 * then YouTube) instead of always dumping senpai on YouTube.
 */
public final class CommandRouter {

    public interface Speaker { void say(String text); }

    private final Context ctx;
    private final Speaker speaker;
    private final SecureStore store;

    // Pending confirmation state (one at a time).
    private Runnable pendingAction;
    private String pendingDescription;

    public CommandRouter(Context ctx, Speaker speaker) {
        this.ctx = ctx.getApplicationContext();
        this.speaker = speaker;
        this.store = new SecureStore(ctx);
    }

    public boolean hasPending() { return pendingAction != null; }

    /** Returns true if the command was handled locally. */
    public boolean handle(String raw) {
        if (raw == null) return false;
        String cmd = raw.trim().toLowerCase(Locale.ROOT);
        if (cmd.isEmpty()) return false;
        cmd = stripFiller(cmd);
        if (cmd.isEmpty()) {           // just "hey tars" — she answers
            speaker.say(Persona.greeting());
            return true;
        }

        // --- confirmation replies first ---
        if (pendingAction != null) {
            if (cmd.matches(".*\\b(haan|yes|ha|send kar do|bhej do|confirm|ok|okay)\\b.*")
                    && !cmd.contains("nahi") && !cmd.contains("mat")) {
                Runnable a = pendingAction;
                pendingAction = null; pendingDescription = null;
                a.run();
                return true;
            }
            if (cmd.matches(".*\\b(nahi|no|cancel|mat|ruk|stop)\\b.*")) {
                pendingAction = null; pendingDescription = null;
                speaker.say(Persona.cancelled());
                return true;
            }
            speaker.say("Senpai, first confirm this one: " + pendingDescription + " Yes or no?");
            return true;
        }

        // --- in-app update check (voice) ---
        if (cmd.contains("update check") || cmd.contains("check for update")
                || cmd.contains("naya update") || cmd.equals("update")) {
            speaker.say("Checking for updates, senpai...");
            UpdateManager.check(ctx, true, new UpdateManager.CheckCallback() {
                @Override public void onUpdateAvailable(UpdateManager.Release rel) {
                    speaker.say("Senpai, a new update is available — version " + rel.version + ". Opening the app, tap Update now.");
                    Intent i = new Intent().setClassName(ctx, "com.phoneuse.ui.MainActivity");
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    ctx.startActivity(i);
                }
                @Override public void onUpToDate(String current) {
                    speaker.say("Senpai, you are on the latest version — version " + current + ".");
                }
                @Override public void onError(String message) { speaker.say(message); }
            });
            return true;
        }

        // --- wake word toggle (voice) ---
        if (cmd.contains("wake word") || cmd.contains("hey tars on")
                || cmd.contains("hey tars off")) {
            boolean turnOn = cmd.contains(" on") || cmd.contains("enable")
                    || cmd.contains("start") || cmd.endsWith("on");
            boolean turnOff = cmd.contains(" off") || cmd.contains("disable")
                    || cmd.contains("stop") || cmd.endsWith("off");
            if (turnOff && !turnOn) {
                WakeWordService.setEnabled(ctx, false);
                speaker.say("Wake word off, senpai. Tap my bubble whenever "
                        + "you need me.");
            } else if (turnOn) {
                WakeWordService.setEnabled(ctx, true);
                speaker.say("Wake word on, senpai. Just say Hey Tars, then "
                        + "your command — like Hey Tars, open WhatsApp.");
            } else {
                speaker.say(WakeWordService.isEnabled(ctx)
                        ? "Senpai, the wake word is on. Say Hey Tars anytime."
                        : "Senpai, the wake word is off. Say wake word on "
                                + "and I will start listening for Hey Tars.");
            }
            return true;
        }

        // --- flashlight ---
        if (cmd.contains("flashlight") || cmd.contains("torch")) {
            boolean on = !cmd.contains("off") && !cmd.contains("band");
            setTorch(on);
            speaker.say(Persona.done(on ? "flashlight is on" : "flashlight is off"));
            return true;
        }

        // --- volume ---
        Matcher vol = Pattern.compile("volume\\s*(\\d{1,3})").matcher(cmd);
        if (vol.find()) {
            int pct = Math.min(100, Integer.parseInt(vol.group(1)));
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            am.setStreamVolume(AudioManager.STREAM_MUSIC,
                    Math.round(max * pct / 100f), AudioManager.FLAG_SHOW_UI);
            speaker.say(Persona.done("volume set to " + pct + " percent"));
            return true;
        }
        if (cmd.contains("silent") || cmd.contains("chup kar")) {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
            speaker.say(Persona.done("phone is on vibrate"));
            return true;
        }

        // --- notifications ---
        if (cmd.contains("notification")) {
            if (!NotificationReaderService.isRunning()) {
                speaker.say("Senpai, I do not have notification access yet. "
                        + "Grant it from the setup screen and I will read them to you.");
                return true;
            }
            List<String> notes = NotificationReaderService.summaries();
            if (notes.isEmpty()) {
                speaker.say("Senpai, no notifications. All clear.");
            } else {
                StringBuilder sb = new StringBuilder("Senpai, you have " + notes.size() + " notifications. ");
                for (int i = 0; i < Math.min(notes.size(), 5); i++) {
                    sb.append(i + 1).append(". ").append(notes.get(i)).append(". ");
                }
                speaker.say(sb.toString());
            }
            return true;
        }

        // --- scholarship countdown (local date math, no internet) ---
        if (cmd.contains("hungary") || cmd.contains("turkey") || cmd.contains("scholarship")) {
            speaker.say(scholarshipLine(cmd));
            return true;
        }

        // --- Lenovo bridge (phase 3) ---
        if (cmd.startsWith("pc ") || cmd.contains("pc pe") || cmd.contains("laptop pe")
                || cmd.contains("pc connect")) {
            if (!LenovoBridgeClient.isConfigured(store)) {
                speaker.say("Senpai, the PC bridge is not set up yet. Add the Lenovo "
                        + "bridge URL and key in Settings, then I can talk to your PC.");
                return true;
            }
            speaker.say("Telling your PC, senpai, one second.");
            LenovoBridgeClient.sendCommand(store, raw, new LenovoBridgeClient.Callback() {
                @Override public void onReply(String reply) { speaker.say(reply); }
                @Override public void onError(String message) { speaker.say(message); }
            });
            return true;
        }

        // --- WhatsApp draft with read-back + confirm (never auto-send) ---
        Matcher wa = Pattern.compile(
                "(?:whatsapp|message)\\s+(?:kar(?:o)?\\s+)?([a-z ]+?)\\s*[:,-]?\\s+(.+)")
                .matcher(cmd);
        if ((cmd.startsWith("whatsapp") || cmd.startsWith("message")) && wa.find()) {
            String name = wa.group(1).trim();
            String message = wa.group(2).trim();
            String number = findContactNumber(name);
            pendingDescription = "send this on WhatsApp to " + name + ": \"" + message + "\"?";
            pendingAction = () -> {
                Intent i = new Intent(Intent.ACTION_VIEW);
                if (number != null) {
                    i.setData(Uri.parse("https://wa.me/" + number
                            + "?text=" + Uri.encode(message)));
                } else {
                    i.setData(Uri.parse("https://wa.me/?text=" + Uri.encode(message)));
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    ctx.startActivity(i);
                    speaker.say("Senpai, WhatsApp is open with your message ready. "
                            + "The Send button is yours to tap — I never send it myself.");
                } catch (Exception e) {
                    speaker.say("Senpai, WhatsApp would not open. Is it installed?");
                }
            };
            speaker.say(Persona.confirmAsk(pendingDescription));
            return true;
        }

        // --- call ---
        Matcher call = Pattern.compile("(?:call|phone)\\s+(?:kar(?:o)?\\s+)?([a-z ]+)").matcher(cmd);
        if (cmd.startsWith("call") && call.find()) {
            startCall(call.group(1).trim());
            return true;
        }

        // --- reminder / alarm ---
        if (cmd.contains("remind") || cmd.contains("yaad dila") || cmd.contains("alarm")) {
            return handleReminder(raw, cmd);
        }

        // --- compound commands + music (v1.7) ---
        // "open velune and play kuch to hai yahan by outstation",
        // "play kuch to hai yahan in velune", "open whatsapp and call mom"
        if (handleCompound(cmd)) return true;
        Matcher play = Pattern.compile("^(?:play|baja(?:o)?)\\s+(.+)").matcher(cmd);
        if (play.find()) {
            playMusic(play.group(1).trim(), null, play.group(1).trim());
            return true;
        }

        // --- payment safety: pause / resume hands (v1.6) ---
        if (cmd.contains("pause hands") || cmd.contains("hands pause")
                || cmd.contains("payment mode")) {
            ShikimoriAccessibilityService.setHandsPaused(ctx, true);
            speaker.say("Hands paused, senpai. Some payment apps refuse to open "
                    + "while any accessibility service is on, so I am opening "
                    + "Accessibility settings — switch Shikimori hands OFF there, "
                    + "do your payment, then say resume hands.");
            openAccessibilitySettings();
            return true;
        }
        if (cmd.contains("resume hands") || cmd.contains("hands resume")
                || cmd.contains("hands on")) {
            ShikimoriAccessibilityService.setHandsPaused(ctx, false);
            speaker.say("Welcome back, senpai. Opening Accessibility settings — "
                    + "switch Shikimori hands back ON and I can tap and scroll again.");
            openAccessibilitySettings();
            return true;
        }

        // --- accessibility hands (phase 2) ---
        if (cmd.startsWith("tap ") || cmd.startsWith("click ") || cmd.contains("scroll")
                || cmd.startsWith("type ") || cmd.equals("back") || cmd.contains("peeche jao")) {
            return handleHands(raw, cmd);
        }

        // --- open app (fuzzy name match) ---
        Matcher open = Pattern.compile("^(?:open|kholo|khol do|start|launch)\\s+(.+)").matcher(cmd);
        if (open.find()) {
            String appName = cleanAppName(open.group(1));
            ApplicationInfo app = findApp(appName);
            if (app != null && launchApp(app)) {
                speaker.say(Persona.done("opened " + appLabel(app)));
            } else {
                speaker.say("Senpai, I could not find an app called " + appName + " on this phone.");
            }
            return true;
        }

        // --- time / date small talk ---
        if (cmd.contains("time") || cmd.contains("baje")) {
            Calendar c = Calendar.getInstance();
            int h12 = c.get(Calendar.HOUR); if (h12 == 0) h12 = 12;
            speaker.say("Senpai, it is " + h12 + ":" + String.format("%02d", c.get(Calendar.MINUTE))
                    + (c.get(Calendar.AM_PM) == Calendar.PM ? " PM." : " AM."));
            return true;
        }
        if (cmd.matches(".*\\b(hi|hello|hey|namaste)\\b.*")) {
            speaker.say(Persona.greeting());
            return true;
        }

        // --- Shikimori herself: identity + affection (always local, always her) ---
        if (cmd.contains("who are you") || cmd.contains("your name")) {
            speaker.say("I am Shikimori, senpai — your personal assistant, living in "
                    + "your phone now. Not just on WhatsApp anymore.");
            return true;
        }
        if (cmd.contains("love you") || cmd.contains("miss you")) {
            speaker.say("I love you too, senpai. Now tell me what to do for you.");
            return true;
        }
        if (cmd.contains("how are you")) {
            speaker.say("Happy, senpai, because you are talking to me. How are you?");
            return true;
        }
        if (cmd.contains("thank")) {
            speaker.say("Anything for you, senpai. Always.");
            return true;
        }

        // --- phase 3 brain fallback ---
        if (BrainClient.isConfigured(store)) {
            speaker.say(Persona.thinking());
            BrainClient.ask(store, raw, new BrainClient.Callback() {
                @Override public void onReply(String reply) { speaker.say(reply); }
                @Override public void onError(String message) { speaker.say(message); }
            });
            return true;
        }
        speaker.say(Persona.noBrain());
        return true;
    }

    private boolean handleHands(String raw, String cmd) {
        ShikimoriAccessibilityService svc = ShikimoriAccessibilityService.get();
        if (svc == null) {
            speaker.say("Senpai, my hands are tied right now — turn on Shikimori hands "
                    + "in Accessibility settings, then I can tap, type and scroll for you.");
            return true;
        }
        if (ShikimoriAccessibilityService.isHandsPaused(ctx)) {
            speaker.say("Senpai, my hands are paused for payments. Say resume hands "
                    + "when you want me tapping and scrolling again.");
            return true;
        }
        if (svc.isBlockedApp()) {
            speaker.say("Senpai, this is a banking or payment app. I never touch those — "
                    + "that part is always yours.");
            return true;
        }
        if (cmd.contains("scroll")) {
            boolean down = !cmd.contains("up") && !cmd.contains("upar");
            speaker.say(svc.scroll(down) ? Persona.done("scrolled for you")
                    : "Senpai, this screen will not scroll.");
            return true;
        }
        if (cmd.equals("back") || cmd.contains("peeche")) {
            svc.goBack();
            speaker.say(Persona.done("went back"));
            return true;
        }
        Matcher type = Pattern.compile("type\\s+(.+)").matcher(cmd);
        if (type.find()) {
            String text = raw.substring(raw.toLowerCase(Locale.ROOT).indexOf("type") + 5).trim();
            speaker.say(svc.typeText(text) ? Persona.done("typed it for you")
                    : "Senpai, tap a text box first, then I will type.");
            return true;
        }
        Matcher tap = Pattern.compile("(?:tap|click)\\s+(?:on\\s+)?(.+)").matcher(cmd);
        if (tap.find()) {
            String label = tap.group(1).trim();
            if (ShikimoriAccessibilityService.looksConsequential(label)) {
                pendingDescription = "tap \"" + label + "\"? That one has consequences.";
                pendingAction = () -> speaker.say(svc.tapByText(label, true)
                        ? Persona.done("tapped " + label)
                        : "Senpai, that button is not on this screen.");
                speaker.say(Persona.confirmAsk(pendingDescription));
                return true;
            }
            speaker.say(svc.tapByText(label, false)
                    ? Persona.done("tapped " + label)
                    : "Senpai, \"" + label + "\" is not on this screen.");
            return true;
        }
        speaker.say(Persona.unknown());
        return true;
    }

    private void openAccessibilitySettings() {
        Intent i = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(i); } catch (Exception ignored) { }
    }

    private boolean handleReminder(String raw, String cmd) {
        // Supports: "remind me in 10 minutes X", "alarm 7 baje", "remind me tomorrow 8:30 X"
        long trigger = -1;
        String text = raw;
        Matcher inMin = Pattern.compile("(\\d+)\\s*(minute|min)").matcher(cmd);
        Matcher inHour = Pattern.compile("(\\d+)\\s*(hour|ghante)").matcher(cmd);
        Matcher atTime = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje)?").matcher(cmd);
        Calendar c = Calendar.getInstance();
        if (inMin.find()) {
            trigger = System.currentTimeMillis()
                    + Integer.parseInt(inMin.group(1)) * 60_000L;
        } else if (inHour.find()) {
            trigger = System.currentTimeMillis()
                    + Integer.parseInt(inHour.group(1)) * 3_600_000L;
        } else if (atTime.find()) {
            int hour = Integer.parseInt(atTime.group(1));
            int min = atTime.group(2) == null ? 0 : Integer.parseInt(atTime.group(2));
            String ampm = atTime.group(3);
            if ("pm".equals(ampm) && hour < 12) hour += 12;
            if ("am".equals(ampm) && hour == 12) hour = 0;
            c.set(Calendar.HOUR_OF_DAY, hour);
            c.set(Calendar.MINUTE, min);
            c.set(Calendar.SECOND, 0);
            if (cmd.contains("tomorrow") || cmd.contains("kal")
                    || c.getTimeInMillis() <= System.currentTimeMillis()) {
                c.add(Calendar.DAY_OF_YEAR, 1);
            }
            trigger = c.getTimeInMillis();
        }
        if (trigger < 0) {
            speaker.say("Senpai, I did not catch the time. Try: remind me in 10 minutes, "
                    + "or alarm at 7.");
            return true;
        }
        // Reminder text: strip the command words, keep the rest.
        text = raw.replaceAll("(?i)remind me|yaad dila do|alarm|in \\d+ (minutes|minute|min|hours|hour|ghante)|tomorrow|kal|at \\d{1,2}(:\\d{2})?\\s*(am|pm|baje)?|\\d{1,2}(:\\d{2})?\\s*(am|pm|baje)", "")
                .trim();
        if (text.isEmpty()) text = "Reminder!";
        Intent i = new Intent(ctx, ReminderReceiver.class);
        i.putExtra(ReminderReceiver.EXTRA_TEXT, text);
        PendingIntent pi = PendingIntent.getBroadcast(ctx,
                (int) (trigger % 100000), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        }
        long mins = Math.max(1, (trigger - System.currentTimeMillis()) / 60_000);
        speaker.say(Persona.done("reminder set for " + mins + " minutes from now: " + text));
        return true;
    }

    private String scholarshipLine(String cmd) {
        // Senpai's known deadlines (local math, works offline).
        long now = System.currentTimeMillis();
        Calendar hungary = Calendar.getInstance();
        hungary.set(2027, Calendar.JANUARY, 15, 18, 30, 0);
        Calendar turkeyOpen = Calendar.getInstance();
        turkeyOpen.set(2027, Calendar.JANUARY, 10, 0, 0, 0);
        Calendar turkeyClose = Calendar.getInstance();
        turkeyClose.set(2027, Calendar.FEBRUARY, 20, 23, 59, 0);
        long dH = (hungary.getTimeInMillis() - now) / 86_400_000L;
        long dT = (turkeyClose.getTimeInMillis() - now) / 86_400_000L;
        if (cmd.contains("turkey")) {
            return "Senpai, the Turkey window is 10 January to 20 February 2027. "
                    + dT + " days left until it closes.";
        }
        return "Senpai, the Hungary deadline is 15 January 2027 at 6:30 PM, "
                + dH + " days left. Turkey closes 20 February, " + dT + " days.";
    }

    private void setTorch(boolean on) {
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                if (cm.getCameraCharacteristics(id).get(
                        android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)
                        == Boolean.TRUE) {
                    cm.setTorchMode(id, on);
                    return;
                }
            }
        } catch (Exception ignored) { }
    }

    // --- v1.7: filler, compound commands, music, fuzzy apps ---

    /** "can you / please / hey tars" wrappers off, command kept. */
    static String stripFiller(String cmd) {
        String c = cmd.trim();
        c = c.replaceFirst("^(?:hey|hi|ok|okay)?\\s*(?:tars|tarz|tarse|taars|shikimori)\\b[\\s,.:;-]*", "");
        c = c.replaceFirst("^(?:can you|could you|will you|would you|please|kindly|just)\\s+", "");
        c = c.replaceFirst("^(?:please|kindly)\\s+", "");
        c = c.replaceFirst("\\s+please$", "");
        return c.trim();
    }

    private static String cleanAppName(String name) {
        return name.trim()
                .replaceFirst("^(?:the|my)\\s+", "")
                .replaceFirst("\\s+(?:app|application|please)$", "")
                .trim();
    }

    private static String cleanSong(String song) {
        return song.trim()
                .replaceFirst("^(?:the\\s+)?(?:song|track)\\s+", "")
                .replaceFirst("\\s+please$", "")
                .trim();
    }

    /**
     * Compound commands. Returns true when handled:
     *  open X and play Y · play Y in/on X · open X and call Y ·
     *  generic "<verb> ... and <verb> ..." (no confirm-verbs second).
     */
    private boolean handleCompound(String cmd) {
        Matcher openPlay = Pattern.compile(
                "^open\\s+(.+?)\\s+and\\s+(?:play|baja(?:o)?)\\s+(.+)$").matcher(cmd);
        if (openPlay.find()) {
            String app = cleanAppName(openPlay.group(1));
            String song = openPlay.group(2).trim();
            // "open velune and play X in velune" — drop repeated app tail.
            Matcher tail = Pattern.compile("^(.+)\\s+(?:in|on)\\s+" + Pattern.quote(app) + "$")
                    .matcher(song);
            if (tail.find()) song = tail.group(1).trim();
            playMusic(song, app, song);
            return true;
        }
        Matcher openCall = Pattern.compile(
                "^open\\s+(.+?)\\s+and\\s+call\\s+(.+)$").matcher(cmd);
        if (openCall.find()) {
            String app = cleanAppName(openCall.group(1));
            ApplicationInfo found = findApp(app);
            if (found != null) launchApp(found);
            startCall(openCall.group(2).trim());
            return true;
        }
        Matcher playIn = Pattern.compile(
                "^(?:play|baja(?:o)?)\\s+(.+)\\s+(?:in|on|par|mein)\\s+([a-z0-9 ]+)$")
                .matcher(cmd);
        if (playIn.find()) {
            String song = playIn.group(1).trim();
            String app = cleanAppName(playIn.group(2));
            // Only treat the tail as an app if it plausibly is one;
            // "play lost in japan" keeps the whole title as the song.
            if (findApp(app) != null) {
                playMusic(song, app, song + " in " + app);
                return true;
            }
            playMusic(song + " in " + app, null, song + " in " + app);
            return true;
        }
        // Generic two-step: "flashlight on and open whatsapp" etc.
        String[] parts = cmd.split("\\s+and then\\s+|\\s+and\\s+", 2);
        if (parts.length == 2
                && startsWithVerb(parts[0]) && startsWithVerb(parts[1])
                && !parts[1].startsWith("call") && !parts[1].contains("whatsapp")) {
            handle(parts[0]);
            if (pendingAction == null) handle(parts[1]);
            return true;
        }
        return false;
    }

    private static boolean startsWithVerb(String s) {
        return s.matches("^(open|play|baja|call|flashlight|torch|volume|scroll|tap|click|type|back|remind|silent)\\b.*");
    }

    /**
     * Play a song, preferring senpai's music app. Order: the app he
     * named (or Velune by default) via media-search intent → open the
     * app and type the search with her hands → YouTube search.
     */
    private void playMusic(String rawSong, String appName, String fallbackQuery) {
        String song = cleanSong(rawSong);
        ApplicationInfo target = appName != null ? findApp(appName) : findApp("velune");
        if (target == null) {
            youtubeSearch(fallbackQuery);
            speaker.say(appName != null
                    ? "Senpai, I could not find " + appName
                            + ", so I opened \"" + song + "\" on YouTube."
                    : Persona.done("opened \"" + song + "\" on YouTube"));
            return;
        }
        String label = appLabel(target);
        // 1) Media-search intent targeted at the app: real playback
        //    when the app supports it (most music apps do).
        Intent media = new Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH");
        media.setPackage(target.packageName);
        media.putExtra(SearchManager.QUERY, song);
        media.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (ctx.getPackageManager().resolveActivity(media, 0) != null) {
            try {
                ctx.startActivity(media);
                speaker.say(Persona.done("playing \"" + song + "\" in " + label));
                return;
            } catch (Exception ignored) { /* fall through to hands */ }
        }
        // 2) Open the app and type the search with her hands.
        if (!launchApp(target)) {
            youtubeSearch(fallbackQuery);
            speaker.say("Senpai, " + label + " would not open, "
                    + "so I opened \"" + song + "\" on YouTube.");
            return;
        }
        ShikimoriAccessibilityService svc = ShikimoriAccessibilityService.get();
        if (svc != null && !ShikimoriAccessibilityService.isHandsPaused(ctx)
                && !ShikimoriAccessibilityService.isPaymentMode()) {
            Handler h = new Handler(Looper.getMainLooper());
            h.postDelayed(() -> {
                svc.tapByText("Search", false);
                h.postDelayed(() -> svc.typeText(song), 1000);
            }, 2200);
            speaker.say("Opening " + label + " and searching \"" + song
                    + "\", senpai. Tap the song when it appears.");
        } else {
            speaker.say("Opened " + label + ", senpai. Search \"" + song
                    + "\" there — turn my hands on and I will type it for you.");
        }
    }

    private void youtubeSearch(String query) {
        Intent i = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query="
                        + Uri.encode(query)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(i); } catch (Exception ignored) { }
    }

    /** Call with read-back confirm (shared by plain + compound). */
    private void startCall(String name) {
        String number = findContactNumber(name);
        if (number == null) {
            speaker.say("Senpai, I could not find " + name + " in your contacts.");
            return;
        }
        pendingDescription = "call " + name + "?";
        pendingAction = () -> {
            Intent i = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + number));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                ctx.startActivity(i);
                speaker.say(Persona.done("calling " + name));
            } catch (SecurityException e) {
                Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number));
                dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(dial);
                speaker.say("Senpai, I do not have call permission, so I opened the dialer for you.");
            }
        };
        speaker.say(Persona.confirmAsk(pendingDescription));
    }

    private String appLabel(ApplicationInfo app) {
        return ctx.getPackageManager().getApplicationLabel(app).toString();
    }

    private boolean launchApp(ApplicationInfo app) {
        Intent launch = ctx.getPackageManager()
                .getLaunchIntentForPackage(app.packageName);
        if (launch == null) return false;
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(launch);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Fuzzy app lookup over launchable apps: exact label wins, then
     * prefix, then contains, then word-prefix, then subsequence —
     * so "velune", "whats app", "yt music" style names still land.
     */
    private ApplicationInfo findApp(String appName) {
        if (appName == null) return null;
        String needle = flat(cleanAppName(appName.toLowerCase(Locale.ROOT)));
        if (needle.isEmpty()) return null;
        PackageManager pm = ctx.getPackageManager();
        ApplicationInfo best = null;
        int bestScore = 0;
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            if (pm.getLaunchIntentForPackage(app.packageName) == null) continue;
            String label = pm.getApplicationLabel(app).toString()
                    .toLowerCase(Locale.ROOT);
            int score = matchScore(needle, label);
            if (score > bestScore) {
                bestScore = score;
                best = app;
                if (score >= 100) break;
            }
        }
        return bestScore >= 40 ? best : null;
    }

    private static int matchScore(String needleFlat, String labelLower) {
        String labelFlat = flat(labelLower);
        if (labelFlat.equals(needleFlat)) return 100;
        if (labelFlat.startsWith(needleFlat)) return 85;
        if (needleFlat.startsWith(labelFlat) && labelFlat.length() >= 3) return 75;
        if (labelFlat.contains(needleFlat)) return 65;
        for (String word : labelLower.split("[^a-z0-9]+")) {
            if (!word.isEmpty() && (word.startsWith(needleFlat)
                    || needleFlat.startsWith(word))) return 55;
        }
        if (isSubsequence(needleFlat, labelFlat)) return 40;
        return 0;
    }

    private static String flat(String s) {
        return s.replaceAll("[^a-z0-9]", "");
    }

    private static boolean isSubsequence(String needle, String hay) {
        int i = 0;
        for (int j = 0; j < hay.length() && i < needle.length(); j++) {
            if (hay.charAt(j) == needle.charAt(i)) i++;
        }
        return i == needle.length();
    }

    private String findContactNumber(String name) {
        try {
            Cursor c = ctx.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                    new String[]{"%" + name + "%"}, null);
            if (c != null) {
                String number = null;
                if (c.moveToFirst()) number = c.getString(0);
                c.close();
                if (number != null) return number.replaceAll("[^0-9+]", "");
            }
        } catch (SecurityException ignored) { }
        return null;
    }
}
