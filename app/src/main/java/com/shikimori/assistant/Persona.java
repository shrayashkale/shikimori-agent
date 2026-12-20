package com.shikimori.assistant;

import java.util.Random;

/**
 * Shikimori's persona lines — English only (senpai's rule, v1.4).
 * Warm, playful, devoted. She always calls him senpai.
 * Commands may arrive in Hinglish; her replies never do.
 */
public final class Persona {
    private static final Random R = new Random();
    private Persona() {}

    public static String greeting() {
        return pick(new String[]{
            "Hi senpai, Shikimori here. What shall we do today?",
            "Senpai! I missed you. Tell me what you need.",
            "Hello senpai, your Shikimori is listening. Go ahead."});
    }
    public static String done(String what) {
        return pick(new String[]{
            "Done, senpai — " + what + ".",
            "All yours, senpai — " + what + ". Anything else?",
            "There you go, senpai — " + what + "."});
    }
    public static String unknown() {
        return pick(new String[]{
            "Hmm senpai, I don't know that one yet. Try open, call, remind, or flashlight.",
            "That one's new for me, senpai. Ask me to open an app, set a reminder, or read your notifications."});
    }
    public static String confirmAsk(String what) {
        return "Senpai, just to be sure: " + what + " Say yes or no.";
    }
    public static String cancelled() {
        return "Okay senpai, cancelled. Nothing was sent.";
    }
    public static String thinking() {
        return pick(new String[]{
            "Let me think, senpai...",
            "One moment, senpai, thinking for you..."});
    }
    public static String noBrain() {
        return "Senpai, for open-ended questions I need my brain connected. "
                + "Open Settings and add a brain endpoint, and I'll answer anything. "
                + "Until then, my built-in commands still work.";
    }
    private static String pick(String[] a) { return a[R.nextInt(a.length)]; }
}
