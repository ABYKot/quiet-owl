package app.quietstream;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

/** Opening moment: the owl opens its eyes, one becomes the play button, it winks, then the browser appears. One second, then a short fade; a tap skips it. */
final class Intro extends View {
    private static final int MS = 1200;
    private final Paint amber = new Paint(Paint.ANTI_ALIAS_FLAG), dark = new Paint(Paint.ANTI_ALIAS_FLAG), amberRound = new Paint(Paint.ANTI_ALIAS_FLAG), darkRound = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path body = new Path(), beak = new Path(), play = new Path();
    private final ValueAnimator run = ValueAnimator.ofFloat(0, 1);
    private float t;

    Intro(Context c) {
        super(c);
        int a = Ui.light ? 0xFFD98E12 : Ui.ACCENT;
        amber.setColor(a);
        dark.setColor(Ui.BG);
        round(amberRound, a);
        round(darkRound, Ui.BG);
        body.moveTo(27, 30);
        body.cubicTo(34, 31, 39, 34, 42, 38);
        body.lineTo(66, 38);
        body.cubicTo(69, 34, 74, 31, 81, 30);
        body.cubicTo(83, 38, 83, 44, 81, 49);
        body.lineTo(81, 60);
        body.cubicTo(81, 76, 69, 85, 54, 85);
        body.cubicTo(39, 85, 27, 76, 27, 60);
        body.lineTo(27, 49);
        body.cubicTo(25, 44, 25, 38, 27, 30);
        body.close();
        triangle(beak, 50.5f, 66, 57.5f, 66, 54, 73);
        triangle(play, 62.5f, 47.5f, 62.5f, 60.5f, 73, 54);
        setClickable(true);
        setOnClickListener(new OnClickListener() { public void onClick(View v) { run.cancel(); } });
    }

    private static void round(Paint p, int color) {
        p.setColor(color);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeWidth(2);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    private static void triangle(Path p, float a, float b, float c, float d, float e, float f) { p.moveTo(a, b); p.lineTo(c, d); p.lineTo(e, f); p.close(); }

    private float line(float a, float b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }

    /** Smooth 0 to 1 between two moments of the timeline. */
    private float part(float a, float b) { float x = 1 - line(a, b); return 1 - x * x * x; }

    /** The same with a small overshoot, then rest. */
    private float snap(float a, float b) { float x = line(a, b) - 1; return 1 + 2.4f * x * x * x + 1.4f * x * x; }

    void play(final Runnable reveal) {
        run.setDuration(MS);
        run.setInterpolator(new LinearInterpolator());
        final boolean[] shown = {false};
        run.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator a) {
            t = (Float) a.getAnimatedValue();
            if (t > .83f && !shown[0]) { shown[0] = true; reveal.run(); }
            setAlpha(1 - part(.845f, 1));
            invalidate();
        } });
        run.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator a) {
            if (!shown[0]) { shown[0] = true; reveal.run(); }
            post(new Runnable() { public void run() { if (getParent() != null) ((ViewGroup) getParent()).removeView(Intro.this); } });
        } });
        run.start();
    }

    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); run.cancel(); }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(Ui.BG);
        float in = part(0, .14f), k = Ui.dp(getContext(), 132) / 62f * (.86f + .14f * in + .3f * part(.835f, 1));
        c.save();
        c.translate(getWidth() / 2f, getHeight() / 2f);
        c.scale(k, k);
        c.translate(-54, -57.5f);
        amber.setAlpha(Math.round(255 * in));
        c.drawPath(body, amber);
        amber.setAlpha(255);
        c.drawPath(beak, darkRound);
        float open = .14f + .86f * snap(.11f, .31f);
        float wink = 1 - .86f * (float) Math.sin(Math.PI * line(.57f, .74f));
        eye(c, 42, open * wink, 0);
        eye(c, 66, open, line(.32f, .5f));
        c.restore();
    }

    /** One eye. {@code open} squeezes it shut; {@code turn} changes the round pupil into the play button. */
    private void eye(Canvas c, float x, float open, float turn) {
        c.save();
        c.scale(1, open, x, 54);
        c.drawCircle(x, 54, 12.5f, dark);
        if (open > .3f) {
            if (turn < 1) c.drawCircle(x, 54, 5.5f * (1 - turn) * (1 - turn), amber);
            if (turn > 0) {
                float s = snap(.32f, .5f);
                c.save();
                c.rotate(-90 * (1 - part(.32f, .5f)), x, 54);
                c.scale(s, s, x, 54);
                c.drawPath(play, amberRound);
                c.restore();
            }
        }
        c.restore();
    }
}
