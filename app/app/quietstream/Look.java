package app.quietstream;

import android.graphics.Bitmap;

/**
 * Colours taken from the wallpaper. Every colour keeps the brightness of the one it replaces and only its hue changes,
 * so text stays exactly as readable as in the standard theme. Look.cs in the Windows app does the same sums.
 */
final class Look {
    private Look() { }

    /** {hue in degrees or -1 when the picture has no clear colour, brightness from 0 to 100}. */
    static int[] read(int[] px) {
        double[] h = new double[36];
        double light = 0, all = 0;
        for (int c : px) {
            double r = (c >> 16 & 255) / 255.0, g = (c >> 8 & 255) / 255.0, b = (c & 255) / 255.0, hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b)), d = hi - lo;
            light += .299 * r + .587 * g + .114 * b;
            if (d < .04) continue;
            double w = d * d / hi * (.3 + hi), a = hi == r ? (g - b) / d : hi == g ? 2 + (b - r) / d : 4 + (r - g) / d;
            h[((int) Math.floor(a * 6) % 36 + 36) % 36] += w;
            all += w;
        }
        int bright = px.length == 0 ? 0 : (int) Math.round(100 * light / px.length);
        if (px.length == 0 || all / px.length < .012) return new int[]{-1, bright};
        int best = 0;
        double top = -1;
        for (int i = 0; i < 36; i++) { double s = h[i] * 2 + h[(i + 1) % 36] + h[(i + 35) % 36]; if (s > top) { top = s; best = i; } }
        double p = h[(best + 35) % 36], q = h[best], n = h[(best + 1) % 36];
        return new int[]{((int) Math.round(best * 10 + 5 + 10 * (n - p) / Math.max(1e-9, p + q + n)) + 360) % 360, bright};
    }

    static int[] read(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 48, 48, true).copy(Bitmap.Config.ARGB_8888, false);
        int[] px = new int[48 * 48];
        s.getPixels(px, 0, 48, 0, 0, 48, 48);
        return read(px);
    }

    private static double lin(double v) { return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4); }
    static double lum(int c) { return .2126 * lin((c >> 16 & 255) / 255.0) + .7152 * lin((c >> 8 & 255) / 255.0) + .0722 * lin((c & 255) / 255.0); }
    private static int part(double n, double h, double a, double l) { double k = (n + h / 30) % 12; return (int) Math.round(255 * (l - a * Math.max(-1, Math.min(k - 3, Math.min(9 - k, 1))))); }
    private static int hsl(double h, double s, double l) { double a = s * Math.min(l, 1 - l); return 0xFF000000 | part(0, h, a, l) << 16 | part(8, h, a, l) << 8 | part(4, h, a, l); }

    /** The colour with this hue and strength that is as bright as the given one. */
    static int tone(int hue, double s, int like) {
        if (hue < 0) return like;
        double want = lum(like), lo = 0, hi = 1;
        for (int i = 0; i < 20; i++) { double l = (lo + hi) / 2; if (lum(hsl(hue, s, l)) < want) lo = l; else hi = l; }
        return hsl(hue, s, hi);
    }
}
