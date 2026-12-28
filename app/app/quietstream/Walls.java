package app.quietstream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import app.quietstream.core.Engine;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Home wallpapers: drawn ones, the person's own photo, and free 4K pictures. Previews come with the app; a full picture is fetched only when someone picks it. */
final class Walls {
    static String base = "https://ayk-arena.github.io/quiet-owl/wall/";
    static final class Pic { String id, name, by, sum; int size; }
    private static List<Pic> all;
    private static String busy;
    private Walls() { }

    static synchronized List<Pic> all() {
        if (all != null) return all;
        all = new ArrayList<Pic>();
        try {
            InputStream in = App.me.getAssets().open("wall/hd.json");
            JSONArray a;
            try { a = new JSONArray(Engine.text(in)); } finally { in.close(); }
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pic p = new Pic();
                p.id = o.getString("id"); p.name = o.getString("name"); p.by = o.getString("by"); p.sum = o.getString("phone"); p.size = o.getInt("phonesize");
                all.add(p);
            }
        } catch (Exception e) { /* only the drawn ones */ }
        return all;
    }
    private static SharedPreferences prefs() { return App.me.prefs(); }
    private static File file(String id) { return new File(new File(App.me.getFilesDir(), "walls"), id + ".jpg"); }
    /** The free picture in use, or null. */
    static Pic hd() { String id = prefs().getString("wallhd", ""); for (Pic p : all()) if (p.id.equals(id) && file(id).exists()) return p; return null; }
    private static int drawn() { return Math.max(0, Math.min(App.WALL.length - 1, prefs().getInt("wall", 0))); }
    static String name() { Pic p = hd(); return p != null ? p.name : App.WALLS[drawn()]; }
    /** Changes whenever another picture is shown. */
    static String key() {
        Pic p = hd();
        if (p != null) return p.id + file(p.id).lastModified();
        String w = App.WALL[drawn()];
        return w.equals("own") ? w + App.me.ownWall().lastModified() : w;
    }
    static Bitmap load(int shrink) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = shrink > 1 ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;      // full colour on screen, or night skies show bands
        o.inSampleSize = shrink;
        Pic p = hd();
        String w = App.WALL[drawn()];
        try {
            if (p != null) return BitmapFactory.decodeFile(file(p.id).getPath(), o);
            if (w.isEmpty()) return null;
            if (w.equals("own")) return BitmapFactory.decodeFile(App.me.ownWall().getPath(), o);
            return asset(w, o);
        } catch (IOException | OutOfMemoryError e) { return null; }
    }
    private static Bitmap asset(String name, BitmapFactory.Options o) throws IOException {
        InputStream in = App.me.getAssets().open("wall/" + name + ".jpg");
        try { return BitmapFactory.decodeStream(in, null, o); } finally { in.close(); }
    }
    /** {hue, brightness} of the wallpaper, or null for the standard colours. Read once per picture. */
    static int[] mood() {
        if (!prefs().getBoolean("match", true)) return null;
        String k = key();
        if (k.isEmpty()) return null;
        String[] m = prefs().getString("mood", "").split(" ");
        if (m.length == 3 && m[0].equals(k)) return new int[]{Integer.parseInt(m[1]), Integer.parseInt(m[2])};
        Bitmap b = load(8);
        if (b == null) return null;
        int[] r = Look.read(b);
        prefs().edit().putString("mood", k + " " + r[0] + " " + r[1]).apply();
        return r;
    }

    private static void use(int drawn, String hd) { prefs().edit().putInt("wall", drawn).putString("wallhd", hd).apply(); }

    /** The chooser. done runs after a change; own opens the photo picker. */
    static void choose(final Activity a, final Runnable own, final Runnable done) {
        ScrollView s = new ScrollView(a);
        LinearLayout l = Ui.column(a);
        int p = Ui.dp(a, 16);
        l.setPadding(p, Ui.dp(a, 8), p, p);
        s.addView(l);
        final AlertDialog d = new Ui.Ask(a).setTitle("Home wallpaper").setView(s).setNegativeButton("Close", null).create();
        if (!all().isEmpty()) l.addView(Ui.text(a, "Real pictures in high resolution, free for everyone to use. These are small previews. Tap one you like to download it.", 14, Ui.MUTED));
        List<View> v = new ArrayList<View>();
        final Pic now = hd();
        for (final Pic x : all()) {
            final boolean have = file(x.id).exists();
            Bitmap b = null;
            try { b = asset(x.id + "-s", null); } catch (IOException e) { /* plain tile */ }
            final TextView[] note = new TextView[1];
            final FrameLayout t = tile(a, b, x.name, have ? null : String.format("Download %.1f MB", x.size / 1048576f), x == now, note);
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View w) {
                if (have) { use(0, x.id); d.dismiss(); done.run(); return; }
                if (busy != null) return;
                note[0].setText("Downloading\u2026");
                fetch(x, new App.Done() { public void done(String m) {
                    if (m == null) use(0, x.id);
                    if (a.isDestroyed()) return;
                    if (m != null) { Toast.makeText(a, m, Toast.LENGTH_LONG).show(); note[0].setText("Try again"); return; }
                    if (d.isShowing()) d.dismiss();
                    done.run();
                } });
            } });
            v.add(t);
        }
        grid(a, l, v);
        v.clear();
        for (int i = 0; i < App.WALL.length; i++) {
            final int n = i;
            Bitmap b = null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            try { b = App.WALL[i].isEmpty() ? null : App.WALL[i].equals("own") ? App.me.ownWall().exists() ? BitmapFactory.decodeFile(App.me.ownWall().getPath(), o) : null : asset(App.WALL[i], o); } catch (IOException e) { /* plain tile */ }
            FrameLayout t = tile(a, b, App.WALL[i].equals("own") && now == null && drawn() == i ? "Change your photo" : App.WALLS[i], null, now == null && drawn() == i, new TextView[1]);
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View w) { d.dismiss(); if (App.WALL[n].equals("own") && (!App.me.ownWall().exists() || now == null && drawn() == n)) own.run(); else { use(n, ""); done.run(); } } });
            v.add(t);
        }
        grid(a, l, v);
        d.show();
    }

    private static void grid(Activity a, LinearLayout l, List<View> v) {
        for (int i = 0; i < v.size(); i += 2) {
            LinearLayout r = Ui.row(a);
            LinearLayout.LayoutParams x = Ui.lp(0, Ui.dp(a, 92), 1), y = Ui.lp(0, Ui.dp(a, 92), 1);
            y.leftMargin = Ui.dp(a, 10);
            r.addView(v.get(i), x);
            r.addView(i + 1 < v.size() ? v.get(i + 1) : new View(a), y);
            l.addView(r, Ui.wide(a, 10));
        }
    }

    private static FrameLayout tile(final Activity a, Bitmap b, String name, String size, boolean on, TextView[] note) {
        FrameLayout f = new FrameLayout(a);
        f.setBackgroundColor(Ui.FIELD);
        f.setClipToOutline(true);
        f.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(a, 12)); } });
        if (b != null) {
            ImageView i = new ImageView(a);
            i.setImageBitmap(b);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(i, -1, -1);
            View veil = new View(a);
            veil.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xB3000000, 0x00000000}));
            f.addView(veil, new FrameLayout.LayoutParams(-1, Ui.dp(a, 48), Gravity.BOTTOM));
        }
        int p = Ui.dp(a, 10);
        TextView t = Ui.weight(Ui.text(a, name, 14, b == null ? Ui.TEXT : 0xFFFFFFFF), 500);
        t.setPadding(p, p, p, Ui.dp(a, 7));
        f.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        TextView n = note[0] = Ui.text(a, size == null ? "" : size, 12, 0xFFFFFFFF);
        n.setBackground(Ui.box(a, 0xAA000000, 7));
        n.setPadding(Ui.dp(a, 7), Ui.dp(a, 2), Ui.dp(a, 7), Ui.dp(a, 2));
        if (size != null) { FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT); q.setMargins(0, Ui.dp(a, 7), Ui.dp(a, 7), 0); f.addView(n, q); }
        if (on) { android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setCornerRadius(Ui.dp(a, 12)); g.setStroke(Ui.dp(a, 3), Ui.ACCENT); f.setForeground(g); }
        f.setContentDescription(name + (on ? ", in use" : ""));
        return Ui.soft(f);
    }

    private static void fetch(final Pic p, final App.Done cb) {
        busy = p.id;
        new Thread("qs-wall") { public void run() {
            String m = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(base + p.id + "-phone.jpg").openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                InputStream in = c.getInputStream();
                try { byte[] k = new byte[65536]; int n; while ((n = in.read(k)) > 0) { o.write(k, 0, n); if (o.size() > 12000000) throw new IOException("too large"); } } finally { in.close(); }
                StringBuilder h = new StringBuilder();
                for (byte x : java.security.MessageDigest.getInstance("SHA-256").digest(o.toByteArray())) h.append(String.format("%02x", x));
                if (!h.toString().equals(p.sum)) m = "The picture was damaged on the way. Please try again.";
                else {
                    File f = file(p.id), t = new File(f.getPath() + ".new");
                    f.getParentFile().mkdirs();
                    FileOutputStream w = new FileOutputStream(t);
                    try { w.write(o.toByteArray()); } finally { w.close(); }
                    if (!t.renameTo(f)) m = "Could not save the picture";
                }
            } catch (Exception e) { m = "Could not get the picture. Check your connection."; }
            busy = null;
            final String r = m;
            App.me.ui.post(new Runnable() { public void run() { cb.done(r); } });
        } }.start();
    }
}
