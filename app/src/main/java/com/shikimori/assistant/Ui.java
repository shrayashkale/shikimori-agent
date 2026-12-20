package com.shikimori.assistant;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shikimori design system (v1.4): deep navy night + sakura pink,
 * matching the sakura voice-ring icon. Framework views only — cards,
 * chips and buttons are GradientDrawables, depth comes from layered
 * borders + elevation. One place for tokens so every screen matches.
 */
public final class Ui {
    // Palette
    public static final int NAVY = 0xFF0A0929;        // page background
    public static final int NAVY_SOFT = 0xFF14123D;   // header gradient end
    public static final int CARD = 0xFF1B1948;        // card surface
    public static final int CARD_EDGE = 0xFF322E6E;   // card border
    public static final int PINK = 0xFFFF7BAC;        // sakura accent
    public static final int PINK_DEEP = 0xFFE75480;   // pressed / deep accent
    public static final int PINK_SOFT = 0xFFFFB7CE;   // soft pink text
    public static final int INK = 0xFFF4F1FF;         // primary text on navy
    public static final int MUTED = 0xFFA9A3D6;       // secondary text
    public static final int GREEN = 0xFF5EEAD4;       // ok status dot
    public static final int AMBER = 0xFFFBBF24;       // pending status dot

    private Ui() {}

    public static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Page background: vertical navy gradient, subtle and premium. */
    public static GradientDrawable pageBackground() {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{NAVY_SOFT, NAVY, 0xFF07061F});
        return g;
    }

    /** Header band: navy melting into a sakura glow at the corner. */
    public static GradientDrawable headerBackground() {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF241E5E, NAVY_SOFT, 0xFF3A1450});
        g.setCornerRadius(0f);
        return g;
    }

    /** Standard card: rounded, bordered, slightly lifted. */
    public static GradientDrawable card(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(c, 20));
        g.setStroke(dp(c, 1), CARD_EDGE);
        return g;
    }

    /** Accent card (update / hero actions): pink-tinted surface. */
    public static GradientDrawable accentCard(Context c) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3A1B52, 0xFF2A1748});
        g.setCornerRadius(dp(c, 20));
        g.setStroke(dp(c, 1), 0xFF7A3A63);
        return g;
    }

    /** Primary pill button background (sakura gradient). */
    public static GradientDrawable primaryButton(Context c) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{PINK, PINK_DEEP});
        g.setCornerRadius(dp(c, 999));
        return g;
    }

    /** Secondary pill button background (ghost on card). */
    public static GradientDrawable ghostButton(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF23205C);
        g.setCornerRadius(dp(c, 999));
        g.setStroke(dp(c, 1), CARD_EDGE);
        return g;
    }

    /** Small rounded chip background. */
    public static GradientDrawable chip(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF262260);
        g.setCornerRadius(dp(c, 999));
        g.setStroke(dp(c, 1), 0xFF3D3890);
        return g;
    }

    /** Text input background. */
    public static GradientDrawable input(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF12103A);
        g.setCornerRadius(dp(c, 14));
        g.setStroke(dp(c, 1), CARD_EDGE);
        return g;
    }

    public static LinearLayout cardLayout(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(card(c));
        l.setElevation(dp(c, 4));
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 14);
        l.setLayoutParams(lp);
        return l;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Section label: small caps feel via letter spacing + muted pink. */
    public static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 11, PINK_SOFT, true);
        t.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 22);
        lp.bottomMargin = dp(c, 2);
        t.setLayoutParams(lp);
        return t;
    }

    public static Button primary(Context c, String label) {
        Button b = baseButton(c, label);
        b.setBackground(primaryButton(c));
        b.setTextColor(0xFFFFFFFF);
        b.setElevation(dp(c, 6));
        return b;
    }

    public static Button ghost(Context c, String label) {
        Button b = baseButton(c, label);
        b.setBackground(ghostButton(c));
        b.setTextColor(INK);
        return b;
    }

    private static Button baseButton(Context c, String label) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 12));
        b.setMinHeight(dp(c, 50));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 10);
        b.setLayoutParams(lp);
        return b;
    }

    /** Command example chip — tappable, runs the example. */
    public static TextView chipView(Context c, String label, View.OnClickListener click) {
        TextView t = text(c, label, 13, INK, false);
        t.setBackground(chip(c));
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(c, 8);
        lp.topMargin = dp(c, 8);
        t.setLayoutParams(lp);
        t.setOnClickListener(click);
        return t;
    }

    /** Status dot: green = ready, amber = needs senpai. */
    public static View dot(Context c, boolean ok) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(ok ? GREEN : AMBER);
        v.setBackground(g);
        int s = dp(c, 10);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        lp.rightMargin = dp(c, 12);
        lp.gravity = Gravity.CENTER_VERTICAL;
        v.setLayoutParams(lp);
        return v;
    }
}
