package app.quietstream;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Player controls that belong to the app, not the page, so they work on any player, stay above page overlays and
 * cannot be seen by the site. Pages report their video here and collect commands in return.
 */
final class VideoBar {
    interface Host { int mode(); void setMode(int m); void refused(); void exitFull(); void pip(); void sleep(); String title(); boolean ownSkip(boolean learned); }

    final LinearLayout strip;          // under the page
    final FrameLayout over;            // on top of a fullscreen video
    private final Context c;
    private final Host host;
    private final ImageButton play1, play2;
    private final TextView time1, speed1, speed2, from, to, title;
    private final SeekBar seek;
    private boolean full, dragging, small;
    private long quietUntil;

    // written by page threads
    private String frame = "";
    private long seen, area;
    private int fails = -1;
    private boolean paused, live, builtin, learned;
    float pos, start, end, rate = 1;
    final float[] place = new float[4];
    volatile float[] outer;            // the page's largest embedded player, for videos inside frames
    private final StringBuilder out = new StringBuilder();

    private static final int WHITE = 0xFFF1EFEA, SHADE = 0x9E0C1014;

    VideoBar(final Context c, Host h) {
        this.c = c;
        host = h;
        strip = Ui.row(c);
        strip.setBackgroundColor(Ui.CARD);
        strip.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
        int s = Ui.dp(c, 48);
        strip.addView(skip(-10, Ui.TEXT, 0, 11), Ui.lp(s, s, 0));
        strip.addView(play1 = play(Ui.TEXT, 0, 13), Ui.lp(s, s, 0));
        strip.addView(skip(10, Ui.TEXT, 0, 11), Ui.lp(s, s, 0));
        time1 = Ui.text(c, "", 14, Ui.MUTED);
        time1.setFontFeatureSettings("tnum");
        time1.setGravity(Gravity.CENTER);
        time1.setSingleLine();
        strip.addView(time1, Ui.lp(0, -2, 1));
        strip.addView(speed1 = speed(Ui.TEXT), Ui.lp(Ui.dp(c, 52), s, 0));
        strip.addView(Ui.icon(c, R.drawable.ic_close, "Hide video controls on this site", new View.OnClickListener() { public void onClick(View v) { host.setMode(2); } }), Ui.lp(s, s, 0));
        strip.setVisibility(View.GONE);

        over = new FrameLayout(c);
        LinearLayout up = Ui.row(c);
        up.setBackgroundColor(SHADE);
        up.setClickable(true);
        up.setPadding(Ui.dp(c, 28), Ui.dp(c, 8), Ui.dp(c, 28), Ui.dp(c, 8));
        ImageButton x = Ui.icon(c, R.drawable.ic_back, "Exit fullscreen", new View.OnClickListener() { public void onClick(View v) { host.exitFull(); } });
        x.setImageTintList(ColorStateList.valueOf(WHITE));
        up.addView(x, Ui.lp(s, s, 0));
        title = Ui.weight(Ui.text(c, "", 17, WHITE), 600);
        title.setSingleLine();
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        up.addView(title, Ui.lp(0, -2, 1));
        TextView site = Ui.weight(Ui.text(c, "Site controls", 15, WHITE), 500);
        site.setGravity(Gravity.CENTER);
        site.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
        site.setBackground(Ui.press(c, 0, 24));
        site.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { quietUntil = System.currentTimeMillis() + 10000; update(); } });
        up.addView(site, Ui.lp(-2, s, 0));
        ImageButton sl = Ui.icon(c, R.drawable.ic_moon, "Sleep timer", new View.OnClickListener() { public void onClick(View v) { host.sleep(); } });
        sl.setImageTintList(ColorStateList.valueOf(WHITE));
        up.addView(sl, Ui.lp(s, s, 0));
        ImageButton pp = Ui.icon(c, R.drawable.ic_pip, "Play in a small window", new View.OnClickListener() { public void onClick(View v) { host.pip(); } });
        pp.setImageTintList(ColorStateList.valueOf(WHITE));
        up.addView(pp, Ui.lp(s, s, 0));
        up.addView(speed2 = speed(WHITE), Ui.lp(Ui.dp(c, 60), s, 0));
        over.addView(up, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout mid = Ui.row(c);
        int big = Ui.dp(c, 72);
        mid.addView(skip(-10, WHITE, SHADE, 16), Ui.lp(big, big, 0));
        play2 = play(Ui.ON_ACCENT, Ui.ACCENT, 24);
        LinearLayout.LayoutParams p = Ui.lp(Ui.dp(c, 84), Ui.dp(c, 84), 0);
        p.leftMargin = p.rightMargin = Ui.dp(c, 64);
        mid.addView(play2, p);
        mid.addView(skip(10, WHITE, SHADE, 16), Ui.lp(big, big, 0));
        over.addView(mid, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout low = Ui.row(c);
        low.setBackgroundColor(SHADE);
        low.setClickable(true);
        low.setPadding(Ui.dp(c, 36), Ui.dp(c, 8), Ui.dp(c, 36), Ui.dp(c, 8));
        from = Ui.weight(Ui.text(c, "", 14, WHITE), 500);
        to = Ui.weight(Ui.text(c, "", 14, WHITE), 500);
        from.setFontFeatureSettings("tnum");
        to.setFontFeatureSettings("tnum");
        low.addView(from);
        seek = new SeekBar(c);
        seek.setMax(1000);
        seek.setContentDescription("Position in the video");
        seek.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x80F1EFEA));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private float at(int v) { return start + (end - start) * v / 1000f; }
            public void onProgressChanged(SeekBar b, int v, boolean user) { if (user) { from.setText(clock(at(v))); wake = System.currentTimeMillis(); } }
            public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            public void onStopTrackingTouch(SeekBar b) { dragging = false; pos = at(b.getProgress()); send("t" + pos); awake(); }
        });
        low.addView(seek, Ui.lp(0, s, 1));
        low.addView(to);
        over.addView(low, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        over.setVisibility(View.GONE);
    }

    private ImageButton round(int icon, String label, int color, int bg, int pad, View.OnClickListener l) {
        ImageButton b = Ui.icon(c, icon, label, l);
        b.setImageTintList(ColorStateList.valueOf(color));
        b.setBackground(Ui.press(c, bg, 44));
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        int p = Ui.dp(c, pad);
        b.setPadding(p, p, p, p);
        return b;
    }

    private View skip(final int by, int color, int bg, int pad) {
        return round(by < 0 ? R.drawable.ic_back10 : R.drawable.ic_fwd10, by < 0 ? "Back 10 seconds" : "Forward 10 seconds", color, bg, pad, new View.OnClickListener() { public void onClick(View v) { send("s" + by); awake(); } });
    }

    private ImageButton play(int color, int bg, int pad) {
        return round(R.drawable.ic_pause, "Play or pause", color, bg, pad, new View.OnClickListener() { public void onClick(View v) { send("p"); awake(); } });
    }

    private TextView speed(int color) {
        TextView t = Ui.weight(Ui.text(c, "1×", 15, color), 600);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.press(c, 0, 24));
        t.setContentDescription("Playback speed");
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            float[] s = {1f, 1.25f, 1.5f, 2f, 0.75f};
            int i = 0;
            float r = rate;
            for (int k = 0; k < s.length; k++) if (Math.abs(s[k] - r) < .01f) i = k + 1;
            rate = s[i % s.length];
            send("r" + rate);
            awake();
        } });
        return t;
    }

    synchronized void send(String s) { if (out.length() < 200) out.append(out.length() > 0 ? ";" : "").append(s); }

    /** Called by the page's frames. Returns the commands waiting for the frame that holds the main video. */
    synchronized String report(String id, String s) {
        long t = System.currentTimeMillis();
        if (s == null || s.isEmpty()) { if (id.equals(frame)) { frame = ""; seen = 0; } return ""; }
        try {
            String[] p = s.split(" ");
            long a = Long.parseLong(p[0]);
            boolean stopped = p[1].equals("1");
            if (!id.equals(frame) && t - seen < 1500 && !(paused && !stopped) && (stopped || a <= area * 1.2)) return "";
            if (!id.equals(frame)) { frame = id; fails = -1; out.setLength(0); }
            seen = t;
            area = a; paused = stopped; pos = Float.parseFloat(p[2]); start = Float.parseFloat(p[3]); end = Float.parseFloat(p[4]);
            live = p[5].equals("1"); rate = Float.parseFloat(p[6]); builtin = !p[7].equals("0"); learned = p[7].equals("2");
            int f = Integer.parseInt(p[8]);
            for (int i = 0; i < 4; i++) place[i] = p.length > 12 ? Float.parseFloat(p[9 + i]) : 0;
            if (fails >= 0 && f > fails) App.me.ui.post(new Runnable() { public void run() { host.refused(); } });
            fails = f;
            String r = out.toString();
            out.setLength(0);
            return r;
        } catch (RuntimeException e) { return ""; }
    }

    synchronized void reset() { outer = null; frame = ""; seen = 0; out.setLength(0); }
    synchronized boolean active() { return System.currentTimeMillis() - seen < 2500 && end - start > 20; }
    synchronized boolean playing() { return active() && !paused; }
    synchronized boolean isLive() { return live; }

    private long wake;
    void awake() { wake = System.currentTimeMillis(); update(); }
    void setSmall(boolean b) { small = b; update(); }
    void setFull(boolean f) { full = f; quietUntil = 0; awake(); }

    static String clock(float s) {
        int x = Math.max(0, (int) s);
        return x >= 3600 ? String.format("%d:%02d:%02d", x / 3600, x / 60 % 60, x % 60) : String.format("%d:%02d", x / 60, x % 60);
    }

    void update() {
        int m = host.mode();
        long t = System.currentTimeMillis();
        boolean want = active() && (m == 1 || m == 0 && !builtin && !host.ownSkip(false));
        if (learned && m == 0 && active()) { learned = false; host.ownSkip(true); }
        strip.setVisibility(want && !full ? View.VISIBLE : View.GONE);
        over.setVisibility(want && full && !small && t > quietUntil && (dragging || t - wake < 3500) ? View.VISIBLE : View.GONE);
        if (!want) return;
        String back = end - pos < 15 ? "Live" : "Live −" + clock(end - pos);
        time1.setText(live ? back : clock(pos) + " / " + clock(end));
        if (full) {
            title.setText(host.title());
            if (!dragging) {
                from.setText(live ? back : clock(pos));
                seek.setProgress((int) (1000 * (pos - start) / Math.max(1, end - start)));
            }
            to.setText(live ? "" : clock(end));
        }
        int r = paused ? R.drawable.ic_play : R.drawable.ic_pause;
        play1.setImageResource(r);
        play2.setImageResource(r);
        String s = (rate == Math.round(rate) ? "" + Math.round(rate) : "" + rate) + "×";
        speed1.setText(s);
        speed2.setText(s);
    }
}
