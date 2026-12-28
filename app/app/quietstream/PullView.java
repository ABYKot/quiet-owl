package app.quietstream;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.webkit.WebView;

/** A page that reloads after one long, deliberate pull down from its very top. Ordinary scrolling, quick flicks, sideways moves and pinches do nothing. */
class PullView extends WebView {
    /** How far to pull, in dp: a hint after HINT, a reload after FULL. */
    static final int HINT = 110, FULL = 260, LEAST = 350;
    interface Pull { void pulled(float part); void let(boolean reload); }
    private final Pull to;
    private boolean down, top, spoiled, told;
    private float x0, y0, from, y;
    private long at;
    private final float dp = getResources().getDisplayMetrics().density;

    PullView(Context c, Pull p) { super(c); to = p; }

    /** The web view says this only when neither the page nor anything inside it used the movement. */
    @Override protected void onOverScrolled(int sx, int sy, boolean cx, boolean cy) {
        super.onOverScrolled(sx, sy, cx, cy);
        if (down && cy && sy <= 0 && !top) { top = true; from = y; }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: down = true; top = told = false; spoiled = canScrollVertically(-1); x0 = e.getX(); y0 = y; at = SystemClock.uptimeMillis(); break;
            case MotionEvent.ACTION_POINTER_DOWN: spoiled = true; stop(false); break;
            case MotionEvent.ACTION_MOVE:
                if (spoiled || !top) break;
                if (Math.abs(e.getX() - x0) > Math.max(60 * dp, (y - y0) * .6f)) { spoiled = true; stop(false); break; }
                float d = (y - from) / dp;
                if (d > HINT) { told = true; to.pulled(Math.min(1, (d - HINT) / (FULL - HINT))); } else if (told) stop(false);
                break;
            case MotionEvent.ACTION_UP: down = false; stop(!spoiled && top && (y - from) / dp >= FULL && SystemClock.uptimeMillis() - at > LEAST); break;
            case MotionEvent.ACTION_CANCEL: down = false; stop(false); break;
        }
        return super.onTouchEvent(e);
    }
    private void stop(boolean go) { if (told) { told = false; to.let(go); } }
}
