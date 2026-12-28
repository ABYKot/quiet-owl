package app.quietstream;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import app.quietstream.core.Certs;
import app.quietstream.core.Engine;
import app.quietstream.core.Page;
import app.quietstream.core.Threats;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class App extends Application implements Engine.Source {
    static App me;
    final Handler ui = new Handler(Looper.getMainLooper());
    private final CountDownLatch ready = new CountDownLatch(1);
    volatile Engine engine;
    volatile Page page;
    volatile String problem;
    private Certs certs;
    /** host -> last thing that happened, newest last */
    final Map<String, String> recent = new LinkedHashMap<String, String>() {
        protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 60; }
    };
    volatile int blockedCount;
    Db db;

    @Override public void onCreate() {
        super.onCreate();
        me = this;
        db = new Db(this);
        upgrade();
        upgrade5();
        upgrade58();
        watchBackground();
        new Thread("qs-load") { public void run() { reload(); loadThreats(); ready.countDown(); } }.start();
    }

    public InputStream open(String name) throws IOException { return getAssets().open(name); }

    SharedPreferences prefs() { return getSharedPreferences("qs", MODE_PRIVATE); }

    Engine await() {
        try { ready.await(20, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return engine;
    }

    private List<String[]> manifest() throws IOException {
        List<String[]> l = new ArrayList<String[]>();
        for (String s : Engine.text(open("lists.txt")).split("\n")) if (!s.isEmpty()) l.add(s.split("\t", -1));
        return l;
    }

    private File listFile(String n) { return new File(new File(getFilesDir(), "lists"), n); }

    /** One-time additions for version 4. */
    private void upgrade() {
        SharedPreferences p = prefs();
        if (p.contains("v4")) return;
        boolean old = !p.getAll().isEmpty();
        List<String[]> l = new ArrayList<String[]>();
        if (old) l = sites();
        else for (String[] x : new String[][]{{"YouTube", "https://m.youtube.com/"}, {"Internet Archive", "https://archive.org/"}}) l.add(x);
        boolean have = false;
        for (String[] x : l) have |= x[1].contains("sudoku-arena.net");
        if (!have) l.add(new String[]{"Sudoku Arena", SupportActivity.ARENA});
        saveSites(l);
        Set<String> off = set("off");
        off.add("sudoku-arena.net");          // our own site: ads there pay for extra hints. The shield says so and can turn blocking on.
        p.edit().putStringSet("off", off).putLong("first", System.currentTimeMillis()).putBoolean("v4", true).apply();
    }

    // ---------------------------------------------------------------- app lock: when did the whole app leave the screen

    long hiddenAt = 1;            // 1 = fresh start
    boolean unlocked;
    private int visible;
    private void watchBackground() {
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { }
            public void onActivityStarted(android.app.Activity a) { visible++; }
            public void onActivityResumed(android.app.Activity a) { }
            public void onActivityPaused(android.app.Activity a) { }
            public void onActivityStopped(android.app.Activity a) { if (--visible <= 0) hiddenAt = android.os.SystemClock.elapsedRealtime(); }
            public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) { }
            public void onActivityDestroyed(android.app.Activity a) { }
        });
    }
    boolean needsUnlock() {
        if (!prefs().getBoolean("lock", false)) return false;
        return !unlocked || android.os.SystemClock.elapsedRealtime() - hiddenAt > 30000 && hiddenAt > 1;
    }

    // ---------------------------------------------------------------- new versions

    /** "owner/name" on GitHub. Empty: no update check. */
    static final String REPO = "ayk-arena/quiet-owl";
    static final String VERSION = "5.8";
    interface Found { void found(String version, String url); }

    void checkUpdate(final Found cb) {
        new Thread("qs-version") { public void run() {
            String v = null, u = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                if (c.getResponseCode() == 200) {
                    org.json.JSONObject j = new org.json.JSONObject(Engine.text(c.getInputStream()));
                    v = j.getString("tag_name").replaceFirst("^[vV]", "");
                    u = "https://github.com/" + REPO + "/releases/latest";
                    prefs().edit().putLong("checked", System.currentTimeMillis()).apply();
                }
            } catch (Exception e) { /* offline: try another day */ }
            final String a = v, b = u;
            ui.post(new Runnable() { public void run() { cb.found(a, b); } });
        } }.start();
    }

    static final String[] WALL = {"", "train", "dusk", "pines", "dunes", "sea", "own"};
    static final String[] WALLS = {"None", "Night train", "Dusk hills", "Misty pines", "Dunes", "Moonlit sea", "Your own photo"};
    File ownWall() { return new File(getFilesDir(), "wall.jpg"); }

    static final int[] ZOOM = {85, 100, 115, 130, 150};
    static final int SMALL = 50, BIG = 200;
    /** Text size in percent. Before 5.8 it was one of five steps. */
    int zoom() { return Math.max(SMALL, Math.min(BIG, prefs().getInt("text", ZOOM[Math.max(0, Math.min(4, prefs().getInt("zoom", 1)))]))); }

    /** Wikipedia was on the first home screens. It leaves once; anyone can add it back. */
    private void upgrade58() {
        SharedPreferences p = prefs();
        if (p.contains("v58")) return;
        List<String[]> l = sites();
        boolean gone = false;
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i)[0].equals("Wikipedia") && l.get(i)[1].equals("https://www.wikipedia.org/")) { l.remove(i); gone = true; }
        if (gone) saveSites(l);
        p.edit().putBoolean("v58", true).apply();
    }

    /** Version 5: Sudoku Arena leads the sites. */
    private void upgrade5() {
        SharedPreferences p = prefs();
        if (p.contains("v5")) return;
        List<String[]> l = sites();
        for (int i = 1; i < l.size(); i++) if (l.get(i)[1].contains("sudoku-arena.net")) { l.add(0, l.remove(i)); break; }
        saveSites(l);
        p.edit().putBoolean("v5", true).apply();
    }

    static final String[] LANG = {"", "en", "hi", "mr", "gu", "ta", "te", "kn", "ml", "bn", "pa", "ur", "es", "fr", "de",
            "af", "ar", "as", "bg", "zh-CN", "zh-TW", "hr", "cs", "da", "nl", "fil", "fi", "el", "iw", "hu", "id", "it", "ja", "ko", "ms", "ne", "no", "or", "fa", "pl", "pt", "ro", "ru", "sa", "sr", "sd", "si", "sw", "sv", "th", "tr", "uk", "vi", "zu"};
    static final String[] LANGS = {"Phone language", "English", "Hindi", "Marathi", "Gujarati", "Tamil", "Telugu", "Kannada", "Malayalam", "Bengali", "Punjabi", "Urdu", "Spanish", "French", "German",
            "Afrikaans", "Arabic", "Assamese", "Bulgarian", "Chinese (Simplified)", "Chinese (Traditional)", "Croatian", "Czech", "Danish", "Dutch", "Filipino", "Finnish", "Greek", "Hebrew", "Hungarian", "Indonesian", "Italian", "Japanese", "Korean", "Malay", "Nepali", "Norwegian", "Odia", "Persian", "Polish", "Portuguese", "Romanian", "Russian", "Sanskrit", "Serbian", "Sindhi", "Sinhala", "Swahili", "Swedish", "Thai", "Turkish", "Ukrainian", "Vietnamese", "Zulu"};
    String lang() { int i = prefs().getInt("tl", 0); return i == 0 ? java.util.Locale.getDefault().getLanguage() : LANG[i]; }

    private volatile Threats threats;

    static final String[] FINGERS = {"Off", "Standard. Rarely affects sites.", "Strict. Some sites may ask you to prove you are human more often."};
    int finger() { return Math.max(0, Math.min(2, prefs().getInt("finger", 1))); }
    private final int session = new java.security.SecureRandom().nextInt();
    /** The same for a site until the app closes, different for every other site. */
    int seed(String host) { return (app.quietstream.core.Hosts.site(host).hashCode() * 31 ^ session) & 0x7fffffff; }

    /** Is this site kept when its tab closes? The home screen's sites always are. */
    boolean keeps(String host) {
        String s = app.quietstream.core.Hosts.site(host);
        if (set("keep").contains(s)) return true;
        for (String[] x : sites()) if (app.quietstream.core.Hosts.site(app.quietstream.core.Hosts.of(x[1])).equals(s)) return true;
        return false;
    }

    boolean guard() { return prefs().getBoolean("guard", true); }
    int threatCount() { Threats t = threats; return t == null ? 0 : t.size(); }

    private List<String[]> threatFiles() throws IOException {
        List<String[]> l = new ArrayList<String[]>();
        for (String s : Engine.text(open("threats.txt")).split("\n")) if (!s.isEmpty()) l.add(s.split("\t"));
        return l;
    }
    private File threatFile(String n) { return new File(new File(getFilesDir(), "threats"), n); }

    private void loadThreats() {
        try {
            Threats t = new Threats();
            for (String[] m : threatFiles()) {
                File f = threatFile(m[0]);
                t.read(f.exists() ? new FileInputStream(f) : open("threats/" + m[0]));
            }
            t.done();
            threats = t;
            applyUser();
        } catch (Exception | OutOfMemoryError x) { /* the lists already in use stay */ }
    }

    private volatile boolean fetching;

    /** Refreshes the dangerous-site lists: daily on Wi-Fi, every three days on mobile data. Unchanged lists are not downloaded again. */
    void updateThreats(final boolean now) {
        long age = System.currentTimeMillis() - prefs().getLong("threats", 0);
        boolean metered = ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).isActiveNetworkMetered();
        if (fetching || !now && (!guard() || age < (metered ? 3 : 1) * 86400000L)) return;
        fetching = true;
        new Thread("qs-threats") { public void run() {
            int ok = 0, fresh = 0, n = 0;
            try {
                for (String[] m : threatFiles()) {
                    n++;
                    try {
                        File f = threatFile(m[0]);
                        f.getParentFile().mkdirs();
                        HttpURLConnection c = (HttpURLConnection) new URL(m[1]).openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(30000);
                        String tag = prefs().getString("etag:" + m[0], null);
                        if (tag != null && f.exists()) c.setRequestProperty("If-None-Match", tag);
                        int code = c.getResponseCode();
                        if (code == 304) { ok++; continue; }
                        if (code != 200) throw new IOException("HTTP " + code);
                        File tmp = new File(f.getPath() + ".tmp");
                        InputStream in = c.getInputStream();
                        FileOutputStream o = new FileOutputStream(tmp);
                        try { byte[] b = new byte[65536]; int k; long all = 0; while ((k = in.read(b)) > 0) { if ((all += k) > 20000000) throw new IOException("too large"); o.write(b, 0, k); } } finally { o.close(); in.close(); }
                        Threats was = new Threats(), is = new Threats();
                        if (is.read(new FileInputStream(tmp)) < was.read(open("threats/" + m[0])) / 3) throw new IOException("unexpected content");
                        if (!tmp.renameTo(f)) throw new IOException("save failed");
                        String e = c.getHeaderField("ETag");
                        if (e != null) prefs().edit().putString("etag:" + m[0], e).apply();
                        ok++;
                        fresh++;
                    } catch (Exception e) { /* the older copy stays in use */ }
                }
                if (fresh > 0) loadThreats();
                if (ok == n) prefs().edit().putLong("threats", System.currentTimeMillis()).apply();
            } catch (IOException e) { /* the older copies stay in use */ }
            fetching = false;
        } }.start();
    }

    private void reload() {
        try {
            Engine e = new Engine(this);
            List<String> t = new ArrayList<String>();
            for (String[] m : manifest()) {
                File f = listFile(m[0]);
                t.add(Engine.text(f.exists() ? new FileInputStream(f) : open("lists/" + m[0])));
            }
            e.load(t);
            page = new Page(e, this);
            engine = e;
            applyUser();
            problem = null;
        } catch (Exception | OutOfMemoryError x) { problem = "Filters could not be loaded: " + x; }
    }

    void applyUser() { if (engine != null) { engine.threats = guard() ? threats : null; engine.setUser(set("allow"), set("off")); engine.setHidden(set("hide")); } }

    Set<String> set(String k) { return new LinkedHashSet<String>(prefs().getStringSet(k, new HashSet<String>())); }

    void change(String k, String host, boolean add) {
        Set<String> s = set(k);
        if (add) s.add(host); else s.remove(host);
        prefs().edit().putStringSet(k, s).apply();
        applyUser();
        BlockService.settingsChanged();
    }

    interface Done { void done(String message); }

    /** Downloads fresh filter lists. A list that looks wrong is ignored and the old one kept. */
    void update(final Done cb) {
        updateThreats(true);
        new Thread("qs-update") {
            public void run() {
                int ok = 0, fail = 0;
                try {
                    File dir = new File(getFilesDir(), "lists");
                    dir.mkdirs();
                    for (String[] m : manifest()) {
                        if (m[1].isEmpty()) continue;
                        try {
                            HttpURLConnection c = (HttpURLConnection) new URL(m[1]).openConnection();
                            c.setConnectTimeout(15000);
                            c.setReadTimeout(30000);
                            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                            byte[] b = Engine.bytes(c.getInputStream());
                            long old = Engine.bytes(open("lists/" + m[0])).length;
                            if (b.length < old / 3 || b[0] == '<') throw new IOException("unexpected content");
                            File tmp = new File(dir, m[0] + ".tmp");
                            FileOutputStream o = new FileOutputStream(tmp);
                            try { o.write(b); } finally { o.close(); }
                            if (!tmp.renameTo(listFile(m[0]))) throw new IOException("save failed");
                            ok++;
                        } catch (Exception e) { fail++; }
                    }
                    if (ok > 0) { reload(); BlockService.engineChanged(); }
                    if (fail == 0) prefs().edit().putLong("updated", System.currentTimeMillis()).apply();
                } catch (Exception e) { fail++; }
                final String msg = fail == 0 ? "Filters are up to date" : ok == 0 ? "Could not update filters. Check your connection." : ok + " lists updated, " + fail + " failed. The older copies are still in use.";
                ui.post(new Runnable() { public void run() { cb.done(msg); } });
            }
        }.start();
    }

    // ---------------------------------------------------------------- saved sites: "name\turl" lines

    List<String[]> sites() {
        String d = "YouTube\thttps://m.youtube.com/\nMX Player\thttps://www.mxplayer.in/\nDailymotion\thttps://www.dailymotion.com/\nInternet Archive\thttps://archive.org/details/movies";
        List<String[]> l = new ArrayList<String[]>();
        for (String s : prefs().getString("sites", d).split("\n")) { String[] p = s.split("\t"); if (p.length == 2) l.add(p); }
        return l;
    }

    void saveSites(List<String[]> l) {
        StringBuilder b = new StringBuilder();
        for (String[] s : l) b.append(s[0].replaceAll("[\\t\\n]", " ")).append('\t').append(s[1]).append('\n');
        prefs().edit().putString("sites", b.toString()).apply();
    }

    // ---------------------------------------------------------------- choices

    static final String[][] SEARCH = {{"DuckDuckGo", "https://duckduckgo.com/?q="}, {"Google", "https://www.google.com/search?q="}, {"Bing", "https://www.bing.com/search?q="}, {"Brave Search", "https://search.brave.com/search?q="}};
    String searchUrl(String q) { return SEARCH[Math.min(SEARCH.length - 1, prefs().getInt("search", 0))][1] + android.net.Uri.encode(q); }

    // counts per day, for "blocked this week"
    final java.util.concurrent.atomic.AtomicInteger hits = new java.util.concurrent.atomic.AtomicInteger(), caught = new java.util.concurrent.atomic.AtomicInteger();      // caught: since Home was last shown
    private static long day() { return (System.currentTimeMillis() + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())) / 86400000L; }
    void flushHits() {
        int n = hits.getAndSet(0);
        long d = day();
        if (n > 0) prefs().edit().putInt("d:" + d, prefs().getInt("d:" + d, 0) + n).remove("d:" + (d - 8)).remove("d:" + (d - 9)).remove("d:" + (d - 10)).apply();
    }
    int week() { flushHits(); int n = 0; for (long d = day(), i = 0; i < 7; i++) n += prefs().getInt("d:" + (d - i), 0); return n; }

    // site icons
    private final android.util.LruCache<String, android.graphics.Bitmap> icons = new android.util.LruCache<String, android.graphics.Bitmap>(80);
    private final Set<String> noIcon = java.util.Collections.synchronizedSet(new HashSet<String>());
    private File iconFile(String site) { return new File(new File(getFilesDir(), "icons"), site.replaceAll("[^a-z0-9.\\-]", "_") + ".png"); }
    android.graphics.Bitmap icon(String host) {
        String s = app.quietstream.core.Hosts.site(host);
        android.graphics.Bitmap b = icons.get(s);
        if (b != null || noIcon.contains(s)) return b;
        b = android.graphics.BitmapFactory.decodeFile(iconFile(s).getPath());
        if (b == null) noIcon.add(s); else icons.put(s, b);
        return b;
    }
    void icon(String host, final android.graphics.Bitmap b) {
        final String s = app.quietstream.core.Hosts.site(host);
        android.graphics.Bitmap old = icon(host);
        if (s.isEmpty() || b == null || old != null && old.getWidth() >= b.getWidth()) return;
        icons.put(s, b);
        noIcon.remove(s);
        if (!prefs().getBoolean("history", true)) return;
        new Thread() { public void run() { save(b, iconFile(s), true); } }.start();
    }
    static void save(android.graphics.Bitmap b, File f, boolean png) {
        try {
            f.getParentFile().mkdirs();
            FileOutputStream o = new FileOutputStream(f);
            try { b.compress(png ? android.graphics.Bitmap.CompressFormat.PNG : android.graphics.Bitmap.CompressFormat.JPEG, 86, o); } finally { o.close(); }
        } catch (IOException e) { /* only a picture */ }
    }

    // the video to continue
    File still() { return new File(getFilesDir(), "still.jpg"); }
    void forgetWatching() {
        prefs().edit().remove("ownskip").apply();      // which sites have their own skipping says which were watched
        prefs().edit().remove("w.url").remove("w.title").remove("w.pos").remove("w.end").remove("last").apply();
        still().delete();
        File[] f = new File(getFilesDir(), "icons").listFiles();
        if (f != null) for (File x : f) x.delete();
        icons.evictAll();
    }

    /** Skip buttons for a site: 0 automatic, 1 always, 2 never. */
    int skipMode(String site) { return prefs().getInt("skip:" + site, prefs().getInt("skip", 0)); }

    // ---------------------------------------------------------------- certificate

    synchronized Certs certs() throws Exception {
        if (certs == null) certs = new Certs(new File(getFilesDir(), "local-ca.p12"));
        return certs;
    }

    boolean certInstalled() {
        if (!new File(getFilesDir(), "local-ca.p12").exists()) return false;
        try {
            byte[] mine = certs().ca.getEncoded();
            KeyStore ks = KeyStore.getInstance("AndroidCAStore");
            ks.load(null, null);
            for (Enumeration<String> e = ks.aliases(); e.hasMoreElements(); ) {
                String a = e.nextElement();
                if (!a.startsWith("user:")) continue;
                Certificate c = ks.getCertificate(a);
                if (c != null && Arrays.equals(c.getEncoded(), mine)) return true;
            }
        } catch (Exception e) { /* treated as not installed */ }
        return false;
    }

    void note(String host, String what) {
        synchronized (recent) { recent.remove(host); recent.put(host, what); }
        if (what.equals("blocked")) { blockedCount++; hits.incrementAndGet(); }
    }
}
