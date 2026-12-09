package id.audioku.app;
// FEATURE_PREMIUM_UI FEATURE_CHIP_SELECTOR FEATURE_CHIP_GRID
// FEATURE_GLASS_CARDS FEATURE_PROFILE_ACCENT
// FEATURE_THEMES FEATURE_FOLD_CARD FEATURE_FLOW_ROW
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Blue-dominant premium palette: navy background, cyan accent.
 *  v1.6.0 (FEATURE_THEMES): the palette is no longer hard-coded — the
 *  fields below are (re)filled from the active theme by applyTheme().
 *  All four themes stay inside the blue family (brand rule: blue
 *  dominant, orange forbidden) and keep light text on dark surfaces. */
public final class Ui {
    public static int BG, CARD, CARD2, LINE, INK, MUTED, DARKTXT, ACCENT, BLUE, GREEN, RED;
    public static int HDR_END, GLASS_A, GLASS_B, EDGE;
    public static final String[] THEME_NAMES = {"Samudra", "Midnight", "Nebula", "Teal Abyss"};
    static { applyTheme(0); }
    /** Fill every palette field from a theme index (0..3). Call early in
     *  onCreate (MainActivity, SplashActivity) with Store.theme(). */
    public static void applyTheme(int idx) {
        DARKTXT = Color.rgb(3, 10, 24);
        GREEN = Color.rgb(34, 197, 130);
        RED = Color.rgb(239, 68, 68);
        switch (idx) {
            case 1: // Midnight — black-navy + ice blue
                BG = Color.rgb(3, 6, 14); CARD = Color.rgb(8, 14, 28); CARD2 = Color.rgb(12, 22, 42);
                LINE = Color.rgb(30, 48, 84); INK = Color.rgb(226, 238, 255); MUTED = Color.rgb(140, 165, 205);
                ACCENT = Color.rgb(96, 190, 255); BLUE = Color.rgb(59, 130, 246);
                HDR_END = Color.rgb(10, 32, 72);
                GLASS_A = Color.argb(215, 12, 24, 52); GLASS_B = Color.argb(185, 5, 10, 26); EDGE = Color.rgb(60, 100, 170);
                break;
            case 2: // Nebula — dark indigo + soft blue-violet
                BG = Color.rgb(10, 8, 30); CARD = Color.rgb(20, 16, 48); CARD2 = Color.rgb(28, 22, 66);
                LINE = Color.rgb(58, 50, 110); INK = Color.rgb(233, 236, 255); MUTED = Color.rgb(165, 160, 220);
                ACCENT = Color.rgb(120, 140, 255); BLUE = Color.rgb(99, 102, 241);
                HDR_END = Color.rgb(38, 32, 96);
                GLASS_A = Color.argb(215, 32, 26, 72); GLASS_B = Color.argb(185, 16, 12, 44); EDGE = Color.rgb(100, 95, 180);
                break;
            case 3: // Teal Abyss — greenish navy teal + light cyan
                BG = Color.rgb(3, 16, 20); CARD = Color.rgb(7, 28, 34); CARD2 = Color.rgb(10, 40, 48);
                LINE = Color.rgb(24, 70, 80); INK = Color.rgb(224, 246, 250); MUTED = Color.rgb(140, 195, 200);
                ACCENT = Color.rgb(45, 212, 191); BLUE = Color.rgb(13, 148, 180);
                HDR_END = Color.rgb(8, 52, 64);
                GLASS_A = Color.argb(215, 10, 44, 52); GLASS_B = Color.argb(185, 4, 24, 32); EDGE = Color.rgb(50, 130, 140);
                break;
            default: // 0 Samudra — the original navy + cyan
                BG = Color.rgb(5, 11, 26); CARD = Color.rgb(13, 25, 48); CARD2 = Color.rgb(18, 36, 68);
                LINE = Color.rgb(38, 64, 110); INK = Color.rgb(230, 240, 255); MUTED = Color.rgb(148, 175, 215);
                ACCENT = Color.rgb(0, 200, 255); BLUE = Color.rgb(37, 99, 235);
                HDR_END = Color.rgb(18, 48, 96);
                GLASS_A = Color.argb(215, 20, 40, 78); GLASS_B = Color.argb(185, 10, 22, 48); EDGE = Color.rgb(70, 110, 180);
                break;
        }
    }

    public static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }
    public static GradientDrawable bg(int color, int radius, int stroke) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(radius);
        if (stroke > 0) g.setStroke(stroke, LINE); return g;
    }
    public static GradientDrawable headerBg(Context c) { return headerBg(c, HDR_END); }
    /** v1.5.0 (FEATURE_PROFILE_ACCENT): the header gradient's deep end
     *  shifts gently with the active profile — always inside the
     *  blue/cyan/teal family, never orange or loud red. */
    public static GradientDrawable headerBg(Context c, int accentEnd) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{ Color.rgb(7, 16, 36), Color.rgb(13, 32, 66), accentEnd });
        g.setCornerRadius(0); return g;
    }
    /** Soft blue-family accent for a profile name (header gradient end). */
    public static int profileAccent(String profile) {
        if (profile == null) return Color.rgb(18, 48, 96);
        switch (profile) {
            case "Gaming": return Color.rgb(0, 90, 130);
            case "Film": return Color.rgb(20, 50, 140);
            case "Musik": return Color.rgb(0, 105, 120);
            case "Podcast": return Color.rgb(30, 90, 170);
            case "Tidur": return Color.rgb(16, 34, 96);
            case "Konser": return Color.rgb(0, 80, 140);
            case "Studio": return Color.rgb(24, 60, 110);
            case "Panggung": return Color.rgb(0, 110, 110);
            case "Tabung": return Color.rgb(28, 70, 130);
            case "Dialog": return Color.rgb(20, 80, 150);
            default: return Color.rgb(18, 48, 96);
        }
    }
    /** v1.5.0 (FEATURE_GLASS_CARDS): glass-style card background — a
     *  semi-transparent blue gradient with a thin bright edge line. */
    public static GradientDrawable glassBg(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{ GLASS_A, GLASS_B });
        g.setCornerRadius(dp(c, 20));
        g.setStroke(dp(c, 1), EDGE);
        return g;
    }
    public static TextView tv(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c); t.setText(Lang.tr(c, s)); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); return t;
    }
    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(glassBg(c)); l.setPadding(dp(c,16), dp(c,14), dp(c,16), dp(c,14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, 0, 0, dp(c,12)); l.setLayoutParams(p); return l;
    }
    public static Button btn(Context c, String s, boolean primary) {
        Button b = new Button(c); b.setText(Lang.tr(c, s)); b.setTextSize(14); b.setAllCaps(false);
        b.setTextColor(primary ? DARKTXT : INK);
        b.setBackground(bg(primary ? ACCENT : CARD2, dp(c,12), primary ? 0 : 1));
        if (primary) b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setMinHeight(dp(c, 52));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(c,4), 0, dp(c,4)); b.setLayoutParams(p); return b;
    }
    public static Button btnSmall(Context c, String s) {
        Button b = new Button(c); b.setText(Lang.tr(c, s)); b.setTextSize(13); b.setAllCaps(false);
        b.setTextColor(INK); b.setBackground(bg(CARD2, dp(c,10), 1)); b.setMinHeight(0); b.setMinimumHeight(0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(0, dp(c,3), dp(c,6), dp(c,3)); b.setLayoutParams(p); return b;
    }
    public static Button chip(Context c, String label, boolean active) {
        Button b = new Button(c); b.setText(Lang.tr(c, label)); b.setTextSize(13); b.setAllCaps(false);
        b.setSingleLine(true); b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setMinHeight(0); b.setMinimumHeight(0);
        b.setPadding(dp(c,14), dp(c,8), dp(c,14), dp(c,8));
        if (active) { b.setBackground(bg(ACCENT, dp(c,18), 0)); b.setTextColor(DARKTXT); b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); }
        else { b.setBackground(bg(CARD2, dp(c,18), 1)); b.setTextColor(INK); }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(0, 0, dp(c,8), dp(c,4)); b.setLayoutParams(p); return b;
    }
    public static LinearLayout chipGrid(Context c, String[] labels, int cur, java.util.function.IntConsumer pick) {
        LinearLayout grid = new LinearLayout(c); grid.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < labels.length; r += 2) {
            LinearLayout row = new LinearLayout(c); row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = r; i < Math.min(r + 2, labels.length); i++) { final int idx = i;
                Button ch = chip(c, labels[i], i == cur);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
                cp.setMargins(i % 2 == 0 ? 0 : dp(c, 4), 0, i % 2 == 0 ? dp(c, 4) : 0, dp(c, 6));
                ch.setLayoutParams(cp);
                ch.setOnClickListener(v -> pick.accept(idx));
                row.addView(ch);
            }
            if (r + 2 > labels.length && labels.length % 2 == 1) {
                View spacer = new View(c); spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 0, 1f)); row.addView(spacer);
            }
            grid.addView(row);
        }
        return grid;
    }
    public static LinearLayout chipRow(Context c, String[] labels, int cur, java.util.function.IntConsumer pick) {
        LinearLayout row = new LinearLayout(c); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < labels.length; i++) { final int idx = i;
            Button ch = chip(c, labels[i], i == cur);
            ch.setOnClickListener(v -> pick.accept(idx));
            row.addView(ch);
        }
        return row;
    }
    public static LinearLayout cardHeader(Context c, String s) {
        LinearLayout r = new LinearLayout(c); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(c); bar.setBackgroundColor(ACCENT);
        bar.setLayoutParams(new LinearLayout.LayoutParams(dp(c,4), dp(c,16))); r.addView(bar);
        r.addView(tv(c, "  " + s, 15, INK, true));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, 0, 0, dp(c,8)); r.setLayoutParams(p); return r;
    }
    public static LinearLayout sectionTitle(Context c, String s) {
        LinearLayout r = new LinearLayout(c); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(c); bar.setBackgroundColor(ACCENT);
        bar.setLayoutParams(new LinearLayout.LayoutParams(dp(c,4), dp(c,20))); r.addView(bar);
        TextView t = tv(c, "  " + s, 18, INK, true); r.addView(t);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(c,4), 0, dp(c,8)); r.setLayoutParams(p); return r;
    }
    public static TextView pill(Context c, String s) {
        TextView t = tv(c, s, 11, ACCENT, true);
        GradientDrawable g = new GradientDrawable(); g.setColor(CARD2); g.setCornerRadius(dp(c,12)); g.setStroke(dp(c,1), ACCENT);
        t.setBackground(g);
        t.setPadding(dp(c,10), dp(c,4), dp(c,10), dp(c,4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(0, dp(c,8), 0, 0); t.setLayoutParams(p); return t;
    }
    // ------------------------------------------------ v1.6.0 foldable card (FEATURE_FOLD_CARD)
    /** A glass card whose body can be collapsed to just its header.
     *  The open/closed state is persisted per fold key in the Store;
     *  tapping the header flips it and runs onToggle (the activity
     *  rebuilds the tab so every card re-reads its state). Add content
     *  to {@code body}; when closed the body is simply not attached. */
    public static class Fold extends LinearLayout {
        public final LinearLayout body;
        Fold(Context c, LinearLayout body) { super(c); this.body = body; }
    }
    public static Fold foldCard(final Context c, final String foldKey, String title, boolean defOpen, final Runnable onToggle) {
        final boolean open = Store.foldOpen(c, foldKey, defOpen);
        LinearLayout body = new LinearLayout(c); body.setOrientation(LinearLayout.VERTICAL);
        Fold f = new Fold(c, body);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setBackground(glassBg(c));
        f.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2); rp.setMargins(0, 0, 0, dp(c, 12)); f.setLayoutParams(rp);
        LinearLayout head = new LinearLayout(c); head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(c); bar.setBackgroundColor(ACCENT);
        bar.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 4), dp(c, 16))); head.addView(bar);
        TextView t = tv(c, "  " + title, 15, INK, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); head.addView(t);
        TextView arrow = new TextView(c); arrow.setText(open ? "▾" : "▸"); arrow.setTextSize(16); arrow.setTextColor(ACCENT);
        head.addView(arrow);
        head.setOnClickListener(v -> { Store.setFoldOpen(c, foldKey, !open); if (onToggle != null) onToggle.run(); });
        f.addView(head);
        if (open) {
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2); bp.setMargins(0, dp(c, 8), 0, 0); body.setLayoutParams(bp);
            f.addView(body);
        }
        return f;
    }
    // ------------------------------------------------ v1.6.0 wrapping chip flow (FEATURE_FLOW_ROW)
    /** Chips arranged in wrapping rows (rows are built greedily by label
     *  length so each visual row stays within the card width). */
    public static LinearLayout flowRow(Context c, String[] labels, int cur, java.util.function.IntConsumer pick) {
        LinearLayout wrap = new LinearLayout(c); wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        int rowLen = 0;
        for (int i = 0; i < labels.length; i++) { final int idx = i;
            int est = labels[i].length() + 4; // rough width units incl. padding
            if (row == null || rowLen + est > 34) {
                row = new LinearLayout(c); row.setOrientation(LinearLayout.HORIZONTAL);
                wrap.addView(row); rowLen = 0;
            }
            Button ch = chip(c, labels[i], i == cur);
            ch.setOnClickListener(v -> pick.accept(idx));
            row.addView(ch); rowLen += est;
        }
        return wrap;
    }
    public static android.widget.EditText input(Context c, String hint) {
        android.widget.EditText e = new android.widget.EditText(c);
        e.setHint(Lang.tr(c, hint)); e.setHintTextColor(MUTED); e.setTextColor(INK); e.setTextSize(14);
        e.setSingleLine(true);
        e.setBackground(bg(CARD2, dp(c,12), 1));
        e.setPadding(dp(c,14), dp(c,10), dp(c,14), dp(c,10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(c,4), 0, dp(c,6)); e.setLayoutParams(p); return e;
    }
    public static void gap(LinearLayout parent, Context c, int h) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(c,h))); parent.addView(v); }
    private Ui() {}
}
