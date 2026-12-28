package app.quietstream;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Random;

/** Home's scrolling page, with the living owl on it and fireflies, stars or snow behind it. Nothing runs while Home is hidden or left alone. owl.js in the Windows app does the same. */
final class Perch extends ScrollView {
    static final String[] LEVELS = {"Off", "Calm", "Playful"}, SKIES = {"None", "Fireflies", "Stars", "Snow"};
    static final int FRAME = 33, NAP = 15000, REST = 60000;
    final Owl owl;
    final TextView says;
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random();
    private final float dp = getResources().getDisplayMetrics().density;
    private float[][] bits = new float[0][];      // x, y, size, phase, speed
    private int level, kind, seeded = -1, seenW, seenH;
    private long moved = SystemClock.uptimeMillis(), last, until;
    private float fx = -1, fy;                    // the finger, on screen; fx < 0 when it was lifted a while ago
    private String under;
    private boolean wall;
    private final Runnable tick = new Runnable() { public void run() { frame(); } };

    Perch(Context c) {
        super(c);
        setWillNotDraw(false);
        owl = new Owl(c);
        says = Ui.text(c, "", 14, Ui.MUTED);
        says.setGravity(Gravity.CENTER);
        says.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    static int level(App a) { return a.prefs().getInt("motion", Ui.still(a) ? 0 : 2); }

    /** Puts the owl at the top of a freshly built Home. {@code line} stays under it, or null. */
    void place(ViewGroup c, App app, int caught, String line, boolean onWall) {
        PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        level = pm != null && pm.isPowerSaveMode() ? 0 : level(app);
        kind = level == 0 ? 0 : app.prefs().getInt("sky", 1);
        wall = onWall;
        for (View v : new View[]{owl, says}) if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
        c.addView(owl, 0, new android.widget.LinearLayout.LayoutParams(-1, Ui.dp(getContext(), 112)));
        android.widget.LinearLayout.LayoutParams sp = Ui.wide(getContext(), 2);
        sp.bottomMargin = Ui.dp(getContext(), 10);
        c.addView(says, 1, sp);
        says.setTextColor(onWall ? 0xFFFFFFFF : Ui.MUTED);
        if (onWall) says.setShadowLayer(4 * dp, 0, dp, 0xE6000000); else says.setShadowLayer(0, 0, 0, 0);
        under = line;
        owl.phones = line != null;
        if (caught > 0) {
            says.setText(caught == 1 ? "Caught 1 ad or tracker since you were last here" : String.format("Caught %,d ads and trackers since you were last here", caught));
            until = SystemClock.uptimeMillis() + 6000;
            owl.eat(level);
            removeCallbacks(hush);
            postDelayed(hush, 6000);
        } else if (SystemClock.uptimeMillis() > until) says.setText(line == null ? "" : line);
        says.setVisibility(says.length() == 0 ? GONE : VISIBLE);
        if (level == 0) owl.reset();
        seed();
        moved = owl.blinkAt = SystemClock.uptimeMillis();
        owl.asleep = false;
        invalidate();
        owl.invalidate();
        go();
    }
    private final Runnable hush = new Runnable() { public void run() { says.setText(under == null ? "" : under); } };     // the empty line keeps its place, so nothing jumps

    private void seed() {
        int w = getWidth(), h = getHeight();
        if (seeded == kind && w == seenW && h == seenH || w == 0) return;
        seeded = kind; seenW = w; seenH = h;
        bits = new float[kind == 0 ? 0 : kind == 1 ? 18 : 46][];
        for (int i = 0; i < bits.length; i++) bits[i] = new float[]{rnd.nextFloat() * w, rnd.nextFloat() * h, dp * (kind == 1 ? 1.3f + rnd.nextFloat() * 1.5f : .5f + rnd.nextFloat() * 1.3f), rnd.nextFloat() * 6.3f, .3f + rnd.nextFloat() * .7f};
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); seed(); go(); }

    private boolean idle() { return level == 0 || !isShown() || getWindowVisibility() != VISIBLE || SystemClock.uptimeMillis() - moved > REST; }
    private void go() { removeCallbacks(tick); if (!idle()) { last = 0; postOnAnimation(tick); } }
    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); if (v == VISIBLE) { moved = SystemClock.uptimeMillis(); go(); } else removeCallbacks(tick); }
    @Override protected void onVisibilityChanged(View v, int s) { super.onVisibilityChanged(v, s); if (tick != null) go(); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(tick); removeCallbacks(hush); }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        boolean slept = owl.asleep;
        moved = SystemClock.uptimeMillis();
        fx = e.getX(); fy = e.getY();
        if (slept) { owl.asleep = false; if (level == 2) owl.hopAt = moved; }
        if (slept || e.getActionMasked() == MotionEvent.ACTION_DOWN) go();
        return super.dispatchTouchEvent(e);
    }

    /** 30 pictures a second at most. */
    private void frame() {
        if (idle()) { owl.still(); return; }
        long now = SystemClock.uptimeMillis();
        float d = last == 0 ? 1 : Math.min(4, (now - last) / 16f), v = d * dp * (level == 2 ? 1 : .4f);
        last = now;
        boolean held = fx >= 0 && now - moved < 2500;
        if (!held) fx = -1;
        for (float[] p : bits) {
            p[3] += .02f * d * (level == 2 ? 1 : .4f);
            if (kind == 1) {
                p[0] += Math.cos(p[3]) * p[4] * .7f * v; p[1] += Math.sin(p[3] * 1.3) * p[4] * .5f * v;
                if (held && level == 2) { float x = fx - p[0], y = fy - p[1], l = (float) Math.hypot(x, y); if (l < 140 * dp && l > 18 * dp) { p[0] += x / l * .8f * v; p[1] += y / l * .8f * v; } }
            } else if (kind == 3) { p[1] += p[4] * .7f * v; p[0] += Math.cos(p[3]) * .25f * v; }
            p[0] = (p[0] + seenW) % seenW; p[1] = (p[1] + seenH) % seenH;
        }
        if (now - moved > NAP) owl.asleep = true;
        owl.step(now, d, level, held ? fx - owl.getWidth() / 2f - owlLeft() : 0, held ? fy + getScrollY() - owl.getTop() - owl.getHeight() * .54f : 0, held);
        if (bits.length > 0) invalidate();
        postDelayed(tick, FRAME);
    }
    private float owlLeft() { return owl.getParent() instanceof View && owl.getParent() != this ? ((View) owl.getParent()).getLeft() + owl.getLeft() : owl.getLeft(); }

    /** Between the background and everything on the page, and it does not scroll. */
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (bits.length == 0) return;
        c.save();
        c.translate(getScrollX(), getScrollY());
        int colour = kind == 1 ? (wall ? Ui.ACCENT : Ui.MARK) : wall || !Ui.light ? 0xFFF1EFEA : 0xFF6D7F95;
        for (float[] p : bits) {
            dot.setColor(colour);
            dot.setAlpha(kind == 3 ? 165 : 75 + (int) (150 * Math.abs(Math.sin(p[3]))));
            c.drawCircle(p[0], p[1], p[2], dot);
        }
        c.restore();
    }

    /** The owl itself, drawn from the same shapes as the logo. */
    static final class Owl extends View {
        boolean asleep, phones;
        long hopAt, tiltAt;
        private long eatAt, happyTill, blinkAt, now;
        private float ex, ey, lid, gear;
        private int level;
        private final float dp = getResources().getDisplayMetrics().density;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), chip = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path body = new Path(), beak = new Path(), play = new Path(), band = new Path(), arc = new Path();

        Owl(Context c) {
            super(c);
            body.moveTo(27, 30); body.cubicTo(34, 31, 39, 34, 42, 38); body.lineTo(66, 38); body.cubicTo(69, 34, 74, 31, 81, 30); body.cubicTo(83, 38, 83, 44, 81, 49); body.lineTo(81, 60);
            body.cubicTo(81, 76, 69, 85, 54, 85); body.cubicTo(39, 85, 27, 76, 27, 60); body.lineTo(27, 49); body.cubicTo(25, 44, 25, 38, 27, 30); body.close();
            beak.moveTo(50.5f, 66); beak.lineTo(57.5f, 66); beak.lineTo(54, 73); beak.close();
            play.moveTo(62.5f, 47.5f); play.lineTo(62.5f, 60.5f); play.lineTo(73, 54); play.close();
            band.moveTo(25, 54); band.cubicTo(22, 12, 86, 12, 83, 54);
            line.setStyle(Paint.Style.STROKE); line.setStrokeCap(Paint.Cap.ROUND); line.setStrokeJoin(Paint.Join.ROUND);
            chip.setTypeface(Ui.face(600)); chip.setTextSize(13 * dp); chip.setTextAlign(Paint.Align.CENTER);
            setContentDescription("Pet the owl");
            setOnClickListener(new OnClickListener() { public void onClick(View v) {
                happyTill = SystemClock.uptimeMillis() + 1100;
                if (level == 2) hopAt = SystemClock.uptimeMillis();
                invalidate();
                postDelayed(new Runnable() { public void run() { invalidate(); } }, 1150);
            } });
        }

        /** Only a touch on the owl itself counts, not the empty space beside it. */
        @Override public boolean onTouchEvent(MotionEvent e) { return !(e.getActionMasked() == MotionEvent.ACTION_DOWN && Math.abs(e.getX() - getWidth() / 2f) > getHeight() * .6f) && super.onTouchEvent(e); }

        void eat(int l) { long t = SystemClock.uptimeMillis(); if (l == 2) { eatAt = t + 350; happyTill = t + 2000; } else if (l == 1) happyTill = t + 1000; }
        void reset() { ex = ey = lid = 0; level = 0; hopAt = tiltAt = eatAt = 0; asleep = false; gear = phones ? 1 : 0; }
        void still() { if (level > 0 && asleep) { lid = 1; invalidate(); } }

        void step(long t, float d, int l, float x, float y, boolean look) {
            now = t; level = l;
            float w = 0, h = 0, k = Math.min(1, .16f * d);
            if (look && !asleep) { float r = (float) Math.hypot(x, y); if (r > 0) { float m = Math.min(5, r / (22 * dp)); w = x / r * m; h = y / r * m; } }
            ex += (w - ex) * k; ey += (h - ey) * k;
            if (t > blinkAt + 170) { if (blinkAt == 0 || t > blinkAt + 4200) blinkAt = t; }
            float want = asleep || t - blinkAt < 170 ? 1 : 0;
            lid += Math.max(-.12f * d, Math.min(.12f * d, want - lid));
            gear += Math.max(-.05f * d, Math.min(.05f * d, (phones ? 1 : 0) - gear));
            invalidate();
        }
        private float part(long from, int ms) { return from == 0 ? 0 : Math.max(0, Math.min(1, (now - from) / (float) ms)); }

        @Override protected void onDraw(Canvas c) {
            now = SystemClock.uptimeMillis();
            boolean happy = now < happyTill && !(eatAt > 0 && now < eatAt + 650);
            float u = getHeight() / 73f, cx = getWidth() / 2f;
            c.save();
            c.translate(cx, getHeight() - dp);
            c.scale(u, u);
            float hop = part(hopAt, 480), gulp = part(eatAt == 0 ? 0 : eatAt + 650, 380), tilt = part(tiltAt, 650);
            if (hop > 0 && hop < 1) { float s = (float) Math.sin(Math.PI * hop); c.translate(0, -7 * s); c.scale(1 - .03f * s, 1 + .04f * s); }
            if (gulp > 0 && gulp < 1) { float s = (float) Math.sin(2 * Math.PI * gulp) * (1 - gulp * .5f); c.scale(1 + .1f * s, 1 - .1f * s); }
            if (tilt > 0 && tilt < 1) c.rotate(-9 * (float) Math.sin(2 * Math.PI * tilt), 0, 0);
            c.translate(-54, -86);
            fill.setColor(Ui.MARK);
            c.drawPath(body, fill);
            fill.setColor(Ui.BG);
            c.drawCircle(42, 54, 12.5f, fill);
            c.drawCircle(66, 54, 12.5f, fill);
            c.drawPath(beak, fill);
            line.setStrokeWidth(2); line.setColor(Ui.BG);
            c.drawPath(beak, line);
            if (happy) { line.setColor(Ui.MARK); line.setStrokeWidth(3.2f); smile(c, 42, -8); smile(c, 66, -8); }
            else {
                fill.setColor(Ui.MARK);
                if (lid < .8f) {
                    c.drawCircle(42 + ex, 54 + ey, 5.5f, fill);
                    c.save(); c.translate(ex * .7f, ey * .7f); c.drawPath(play, fill); line.setColor(Ui.MARK); c.drawPath(play, line); c.restore();
                }
                if (lid > 0) {
                    int m = Ui.MARK;
                    fill.setColor(0xFF000000 | (int) ((m >> 16 & 255) * .9f) << 16 | (int) ((m >> 8 & 255) * .9f) << 8 | (int) ((m & 255) * .9f));
                    for (int x = 42; x < 70; x += 24) { c.save(); c.clipRect(x - 14, 40, x + 14, 41 + 26.5f * lid); c.drawCircle(x, 54, 13, fill); c.restore(); }
                    if (lid > .8f) { line.setColor(Ui.BG); line.setStrokeWidth(3.2f); smile(c, 42, 7); smile(c, 66, 7); }
                }
            }
            if (gear > 0) {
                int a = Math.round(255 * gear), sea = Ui.light ? 0x2F8A6C : 0x7CC4A8;
                c.save(); c.translate(0, -10 * (1 - gear));
                line.setStrokeWidth(4); line.setColor(sea | a << 24); fill.setColor(sea | a << 24);
                c.drawPath(band, line);
                c.drawRoundRect(20, 47, 28, 64, 4, 4, fill); c.drawRoundRect(80, 47, 88, 64, 4, 4, fill);
                c.restore();
            }
            c.restore();
            float fly = part(eatAt, 650);
            if (eatAt > 0 && now > eatAt - 350 && fly < 1) {      // a blocked ad on its way to the beak
                float f = fly * fly * fly, x = cx - getHeight() * 1.25f * (1 - f), y = getHeight() * (.42f + .3f * f), s = 1 - .9f * f;
                c.save(); c.translate(x, y); c.rotate(200 * f); c.scale(s, s);
                fill.setColor(0xFFFFE600); c.drawRoundRect(-20 * dp, -14 * dp, 20 * dp, 14 * dp, 5 * dp, 5 * dp, fill);
                chip.setColor(0xFF8A1010); c.drawText("AD", 0, 5 * dp, chip);
                c.restore();
            }
            if (asleep && level == 2 && lid > .9f) for (int i = 0; i < 2; i++) {
                float p = (now % 2800 / 2800f + i * .5f) % 1;
                chip.setColor(Ui.MARK); chip.setAlpha(Math.round(255 * (float) Math.sin(Math.PI * p)));
                c.drawText("z", cx + getHeight() * .5f + 14 * dp * p, getHeight() * (.45f - .35f * p), chip);
            }
        }
        private void smile(Canvas c, float x, float bend) { arc.rewind(); arc.moveTo(x - 6.5f, 55); arc.quadTo(x, 55 + bend, x + 6.5f, 55); c.drawPath(arc, line); }
    }
}
