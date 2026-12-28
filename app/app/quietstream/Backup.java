package app.quietstream;

import android.content.SharedPreferences;
import android.net.Uri;
import app.quietstream.core.Engine;
import app.quietstream.core.Hosts;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Sites, bookmarks and choices in one readable file. No history, cookies, passwords, permissions or certificate. */
final class Backup {
    private Backup() {}
    private static final String[] SETS = {"off", "allow", "hide", "clean"}, INTS = {"search", "skip", "theme", "zoom", "text", "tl", "wall"}, BOOLS = {"restore", "cookies3", "bgplay", "history"};

    static void write(App a, Uri to) throws Exception {
        JSONObject j = new JSONObject();
        j.put("app", "app.quietstream").put("format", 1);
        JSONArray s = new JSONArray(), b = new JSONArray();
        for (String[] x : a.sites()) s.put(new JSONObject().put("name", x[0]).put("url", x[1]));
        for (String[] x : a.db.allMarks()) b.put(new JSONObject().put("name", x[0]).put("url", x[1]).put("folder", x[3]));
        j.put("sites", s).put("bookmarks", b);
        SharedPreferences p = a.prefs();
        JSONObject c = new JSONObject();
        for (String k : SETS) c.put(k, new JSONArray(a.set(k)));
        for (String k : INTS) if (p.contains(k)) c.put(k, p.getInt(k, 0));
        for (String k : BOOLS) if (p.contains(k)) c.put(k, p.getBoolean(k, false));
        j.put("choices", c);
        OutputStream o = a.getContentResolver().openOutputStream(to);
        try { o.write(j.toString(2).getBytes("UTF-8")); } finally { o.close(); }
    }

    /** Adds what the file holds. Anything unexpected in it is ignored. Returns how many sites and bookmarks were added. */
    static int read(App a, Uri from) throws Exception {
        InputStream in = a.getContentResolver().openInputStream(from);
        byte[] raw = Engine.bytes(in);
        if (raw.length > 8 << 20) throw new Exception("too large");
        JSONObject j = new JSONObject(new String(raw, "UTF-8"));
        if (!"app.quietstream".equals(j.optString("app"))) throw new Exception("not a backup");
        int n = 0;
        List<String[]> sites = a.sites();
        Set<String> have = new HashSet<String>();
        for (String[] x : sites) have.add(x[1]);
        JSONArray s = j.optJSONArray("sites"), b = j.optJSONArray("bookmarks");
        for (int i = 0; s != null && i < Math.min(500, s.length()); i++) {
            String u = s.getJSONObject(i).optString("url"), name = s.getJSONObject(i).optString("name");
            if (web(u) && have.add(u)) { sites.add(new String[]{name.isEmpty() ? Hosts.of(u) : name, u}); n++; }
        }
        a.saveSites(sites);
        for (int i = 0; b != null && i < Math.min(20000, b.length()); i++) {
            JSONObject x = b.getJSONObject(i);
            String u = x.optString("url");
            if (web(u) && a.db.markFor(u) == null) { a.db.mark(0, u, x.optString("name"), x.optString("folder")); n++; }
        }
        JSONObject c = j.optJSONObject("choices");
        if (c != null) {
            SharedPreferences.Editor e = a.prefs().edit();
            for (String k : SETS) {
                JSONArray l = c.optJSONArray(k);
                if (l == null) continue;
                Set<String> v = a.set(k);
                for (int i = 0; i < Math.min(5000, l.length()); i++) {
                    String x = l.optString(i);
                    if (k.equals("clean") && Hosts.sensitive(x)) continue;
                    if (!x.isEmpty() && x.length() < 800) v.add(x);
                }
                e.putStringSet(k, v);
            }
            for (String k : INTS) if (c.opt(k) instanceof Integer) { int v = c.getInt(k), max = k.equals("search") ? App.SEARCH.length : k.equals("tl") ? App.LANG.length : k.equals("zoom") ? 5 : k.equals("text") ? App.BIG + 1 : k.equals("wall") ? 6 : 3; if (v >= 0 && v < max) e.putInt(k, v); }
            for (String k : BOOLS) if (c.opt(k) instanceof Boolean) e.putBoolean(k, c.getBoolean(k));
            e.apply();
        }
        a.applyUser();
        BlockService.settingsChanged();
        return n;
    }

    private static boolean web(String u) { return u.matches("(?i)https?://\\S+") && u.length() < 4000 && u.indexOf('\t') < 0; }
}
