package app.quietstream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared look: one neutral scale per theme, one amber accent. */
final class Ui {
    static int BG, CARD, FIELD, LINE, TEXT, MUTED, INK, WARN, ACCENT = 0xFFF4B544, ON_ACCENT = 0xFF2A1B00, MARK;           // set by theme()
    static boolean light;
    static final String[] THEMES = {"Automatic", "Light", "Dark"};

    static boolean wantLight(Context c) {
        int t = App.me.prefs().getInt("theme", 0);
        int[] m = t == 0 ? Walls.mood() : null;
        if (m != null) return m[1] >= 50;
        return t == 1 || t == 0 && (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** The look the settings ask for. A screen that was built with another one has to be built again. */
    static String look(Context c) { int[] m = Walls.mood(); return wantLight(c) + " " + (m == null ? -1 : m[0]); }
    private static int hue;
    private static int n(int like) { return Look.tone(hue, light ? .22 : .16, like); }
    private static int v(int like) { return Look.tone(hue, .64, like); }

    /** Call before a screen builds its views. */
    static void theme(Activity a) {
        light = wantLight(a);
        int[] m = Walls.mood();
        hue = m == null ? -1 : m[0];
        ACCENT = v(0xFFF4B544);
        ON_ACCENT = v(0xFF2A1B00);
        MARK = v(light ? 0xFFD98E12 : 0xFFF4B544);
        a.setTheme(light ? R.style.AppLight : R.style.App);
        BG = n(light ? 0xFFF3F3F1 : 0xFF151617);
        CARD = n(light ? 0xFFFFFFFF : 0xFF1F2122);
        FIELD = n(light ? 0xFFEAEAE7 : 0xFF2A2D2E);
        LINE = n(light ? 0xFFDDDEDB : 0xFF34383A);
        TEXT = light ? 0xFF1B1C1D : 0xFFF1EFEA;
        MUTED = light ? 0xFF5A5D61 : 0xFFB5B3AC;
        INK = light ? v(0xFF7A5200) : ACCENT;
        WARN = light ? 0xFFA23B1E : 0xFFFF9A7A;
    }

    static int systemFlags() { return light ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10 /* light navigation bar */ : 0; }

    static void bars(Activity a, int bottom) {
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(bottom);
        a.getWindow().getDecorView().setBackgroundColor(BG);
        a.getWindow().getDecorView().setSystemUiVisibility(systemFlags());
    }

    private static final Typeface[] FACE = new Typeface[3];
    /** 400, 500 or 600. */
    static Typeface face(int w) {
        int i = (w - 400) / 100;
        if (FACE[i] == null) try { FACE[i] = Typeface.createFromAsset(App.me.getAssets(), "font/" + w + ".ttf"); } catch (RuntimeException e) { FACE[i] = w == 400 ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD; }
        return FACE[i];
    }

    /** A dialog whose buttons and choices wear the current colours. */
    static final class Ask extends AlertDialog.Builder {
        Ask(Context c) { super(c); }
        @Override public AlertDialog create() {
            final AlertDialog d = super.create();
            d.setOnShowListener(new DialogInterface.OnShowListener() { public void onShow(DialogInterface x) {
                for (int b : new int[]{DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL}) if (d.getButton(b) != null) d.getButton(b).setTextColor(INK);
                final android.widget.ListView l = d.getListView();
                if (l == null || l.getChoiceMode() == android.widget.ListView.CHOICE_MODE_NONE) return;
                for (int i = 0; i < l.getChildCount(); i++) mark(l.getChildAt(i));
                l.setOnHierarchyChangeListener(new android.view.ViewGroup.OnHierarchyChangeListener() { public void onChildViewAdded(View p, View c) { mark(c); } public void onChildViewRemoved(View p, View c) { } });
            } });
            return d;
        }
        private static void mark(View v) { if (v instanceof android.widget.CheckedTextView) ((TextView) v).setCompoundDrawableTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{INK, MUTED})); }
    }
    static TextView weight(TextView t, int w) { t.setTypeface(face(w)); return t; }

    /** Shrinks a label until its text (or its longest word) fits, whatever text size the phone uses. */
    static TextView fit(TextView t, int px, boolean words) {
        float sp = t.getTextSize(), min = dp(t.getContext(), 9);
        String longest = t.getText().toString();
        if (words) { String b = ""; for (String w : longest.split("\\s+")) if (t.getPaint().measureText(w) > t.getPaint().measureText(b)) b = w; longest = b; }
        while (sp > min && t.getPaint().measureText(longest) > px) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sp -= 1);
        return t;
    }

    static boolean still(Context c) { return Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0; }

    static final android.view.animation.Interpolator EASE = new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1);

    /** Fades and rises into place. */
    static void enter(View v, int delay) {
        if (still(v.getContext())) return;
        v.setAlpha(0);
        v.setTranslationY(dp(v.getContext(), 14));
        v.animate().alpha(1).translationY(0).setStartDelay(delay).setDuration(260).setInterpolator(EASE);
    }

    /** Gives a little under the finger. */
    static <T extends View> T soft(T v) {
        android.animation.StateListAnimator a = new android.animation.StateListAnimator();
        a.addState(new int[]{android.R.attr.state_pressed}, scale(v, .95f, 90));
        a.addState(new int[]{}, scale(v, 1, 180));
        v.setStateListAnimator(a);
        return v;
    }
    private static android.animation.Animator scale(View v, float to, int ms) {
        android.animation.ObjectAnimator o = android.animation.ObjectAnimator.ofPropertyValuesHolder(v, android.animation.PropertyValuesHolder.ofFloat("scaleX", to), android.animation.PropertyValuesHolder.ofFloat("scaleY", to));
        o.setDuration(ms);
        return o;
    }

    static void bump(final View v) {
        if (still(v.getContext())) return;
        v.animate().cancel();
        v.setScaleX(1); v.setScaleY(1);
        v.animate().scaleX(1.16f).scaleY(1.16f).setStartDelay(0).setDuration(110).withEndAction(new Runnable() { public void run() { v.animate().scaleX(1).scaleY(1).setDuration(200).setInterpolator(EASE); } });
    }

    static View rule(Context c) { View v = new View(c); v.setBackgroundColor(LINE); return v; }

    static void tint(android.widget.Switch s) {
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{ACCENT, light ? 0xFFFFFFFF : 0xFFB5B3AC}));
        s.setTrackTintList(new ColorStateList(st, new int[]{light ? 0xFFB07A12 : ACCENT, light ? 0xFF8A8D90 : 0xFF6A6F72}));
    }

    private static final int[] TILES = {0xFF2D5E8C, 0xFF2F6B57, 0xFFA33B35, 0xFF8C5A6A, 0xFF7A5A1E, 0xFF4B5563};

    /** A site's own icon when known, else its first letter on a steady colour. */
    static View siteIcon(Context c, String name, String host, int dp) {
        android.graphics.Bitmap b = App.me.icon(host);
        FrameLayout f = new FrameLayout(c);
        if (host.equals("sudoku-arena.net") || host.endsWith(".sudoku-arena.net")) {
            f.setBackground(box(c, 0xFF344861, dp * .22f));
            f.setClipToOutline(true);
            android.widget.ImageView i = new android.widget.ImageView(c);
            i.setImageResource(R.drawable.ic_sudoku);
            f.addView(i, -1, -1);
        } else if (b != null) {
            f.setBackground(box(c, light || dp < 40 ? CARD : FIELD, dp * .3f));
            android.widget.ImageView i = new android.widget.ImageView(c);
            i.setImageBitmap(b);
            int z = dp(c, dp * (dp < 40 ? .8f : .52f));
            f.addView(i, new FrameLayout.LayoutParams(z, z, Gravity.CENTER));
        } else {
            f.setBackground(box(c, TILES[(host.hashCode() & 0x7fffffff) % TILES.length], dp * .3f));
            TextView t = weight(text(c, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), dp * .38f, 0xFFFFFFFF), 600);
            f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        }
        return f;
    }

    /** The text size slider, with a line of text that shows the size. {@code done} runs when the finger lifts. */
    static View sizer(final Context c, final App app, final Runnable done) {
        LinearLayout l = column(c), r = row(c);
        final TextView say = text(c, "", 14, MUTED), show = text(c, "Pages look like this", 16, TEXT);
        final android.widget.SeekBar b = new android.widget.SeekBar(c);
        b.setMax((App.BIG - App.SMALL) / 5);
        b.setProgress((app.zoom() - App.SMALL) / 5);
        b.setContentDescription("Text size");
        b.setProgressTintList(ColorStateList.valueOf(ACCENT));
        b.setThumbTintList(ColorStateList.valueOf(ACCENT));
        b.setProgressBackgroundTintList(ColorStateList.valueOf(MUTED));
        say.setGravity(Gravity.END);
        say.setText(app.zoom() + "%");
        show.setTextSize(16 * app.zoom() / 100f);
        show.setSingleLine();
        show.setGravity(Gravity.CENTER_VERTICAL);
        b.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                int v = App.SMALL + p * 5;
                say.setText(v + "%");
                show.setTextSize(16 * v / 100f);
                app.prefs().edit().putInt("text", v).apply();
                if (user && !s.isPressed()) done.run();       // moved with a keyboard or a screen reader
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { done.run(); }
        });
        r.addView(text(c, "A", 14, MUTED));
        r.addView(b, lp(0, dp(c, 48), 1));
        r.addView(text(c, "A", 22, MUTED));
        r.addView(say, lp(dp(c, 56), -2, 0));
        l.addView(r, wide(c, 0));
        l.addView(show, lp(-1, dp(c, 48), 0));
        return l;
    }

    private Ui() {}

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static Drawable box(Context c, int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, r));
        return g;
    }

    static Drawable press(Context c, int color, float r) {
        return new RippleDrawable(ColorStateList.valueOf(light ? 0x1F000000 : 0x33FFFFFF), box(c, color, r), box(c, 0xFFFFFFFF, r));
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(face(400));
        return t;
    }

    static TextView title(Context c, String s) {
        TextView t = text(c, s, 17, TEXT);
        t.setTypeface(face(600));
        return t;
    }

    static Button button(Context c, String s, boolean main, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(face(600));
        b.setTextColor(main ? ON_ACCENT : TEXT);
        b.setBackground(press(c, main ? ACCENT : FIELD, 26));
        soft(b);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setOnClickListener(l);
        return b;
    }

    static ImageButton icon(Context c, int res, String label, View.OnClickListener l) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(res);
        b.setImageTintList(ColorStateList.valueOf(TEXT));
        b.setBackground(press(c, 0, 24));
        b.setContentDescription(label);
        b.setOnClickListener(l);
        return b;
    }

    static LinearLayout column(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    static LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }
    static LinearLayout.LayoutParams wide(Context c, float top) {
        LinearLayout.LayoutParams p = lp(-1, -2, 0);
        p.topMargin = dp(c, top);
        return p;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(box(c, CARD, 20));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    interface Text { void got(String s); }

    static void ask(Activity a, String title, String hint, String value, String ok, final Text cb) {
        final EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        FrameLayout f = new FrameLayout(a);
        f.setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0);
        f.addView(e);
        new Ui.Ask(a).setTitle(title).setView(f).setNegativeButton("Cancel", null).setPositiveButton(ok, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { String s = e.getText().toString().trim(); if (!s.isEmpty()) cb.got(s); }
        }).show();
    }

    static String url(String s) {
        s = s.trim();
        if (s.matches("(?i)https?://\\S+")) return s;
        if (s.matches("[^\\s/]+\\.[a-zA-Z]{2,}(:\\d+)?(/\\S*)?")) return "https://" + s;
        return null;
    }
}
