package app.quietstream;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Browsing history, kept on this phone only. */
final class Db extends SQLiteOpenHelper {
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    Db(Context c) { super(c, "history.db", null, 4); }
    @Override public void onCreate(SQLiteDatabase d) { d.execSQL("CREATE TABLE h(url TEXT PRIMARY KEY, title TEXT, t INTEGER, n INTEGER)"); marks(d); pages(d); later(d); }
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) { if (a < 2) marks(d); if (a < 3) pages(d); if (a < 4) later(d); }
    private static void later(SQLiteDatabase d) { d.execSQL("CREATE TABLE w(url TEXT PRIMARY KEY, title TEXT, pos REAL, len REAL, t INTEGER)"); }
    private static void pages(SQLiteDatabase d) { d.execSQL("CREATE TABLE p(id INTEGER PRIMARY KEY, url TEXT, title TEXT, file TEXT, t INTEGER)"); }
    private static void marks(SQLiteDatabase d) { d.execSQL("CREATE TABLE b(id INTEGER PRIMARY KEY, url TEXT, title TEXT, folder TEXT, t INTEGER)"); }

    void visit(final String url, final String title) {
        if (!App.me.prefs().getBoolean("history", true) || !url.startsWith("http")) return;
        bg.execute(new Runnable() { public void run() { try {
            SQLiteDatabase d = getWritableDatabase();
            ContentValues v = new ContentValues();
            v.put("url", url); v.put("title", title == null ? "" : title); v.put("t", System.currentTimeMillis()); v.put("n", 0);
            d.insertWithOnConflict("h", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            d.execSQL("UPDATE h SET n=n+1,t=?,title=CASE WHEN ?='' THEN title ELSE ? END WHERE url=?", new Object[]{System.currentTimeMillis(), title == null ? "" : title, title == null ? "" : title, url});
            d.execSQL("DELETE FROM h WHERE url NOT IN (SELECT url FROM h ORDER BY t DESC LIMIT 3000)");
        } catch (RuntimeException e) { /* history is a convenience */ } } });
    }

    void remove(final String url) { bg.execute(new Runnable() { public void run() { try { if (url == null) getWritableDatabase().delete("h", null, null); else getWritableDatabase().delete("h", "url=?", new String[]{url}); } catch (RuntimeException e) { /* nothing to remove */ } } }); }

    /** {title, url}; best matches first for a query, newest first without one. */
    List<String[]> find(String q, int limit) {
        List<String[]> l = new ArrayList<String[]>();
        try {
            String like = "%" + q.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            Cursor c = q.isEmpty() ? getReadableDatabase().rawQuery("SELECT title,url FROM h ORDER BY t DESC LIMIT " + limit, null)
                    : getReadableDatabase().rawQuery("SELECT title,url FROM h WHERE url LIKE ? ESCAPE '!' OR title LIKE ? ESCAPE '!' ORDER BY n DESC,t DESC LIMIT " + limit, new String[]{like, like});
            try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1)}); } finally { c.close(); }
        } catch (RuntimeException e) { /* show nothing */ }
        return l;
    }

    // ---------------------------------------------------------------- bookmarks

    /** id 0 adds a new one. */
    void mark(long id, String url, String title, String folder) {
        ContentValues v = new ContentValues();
        v.put("url", url); v.put("title", title); v.put("folder", folder);
        if (id == 0) { v.put("t", System.currentTimeMillis()); getWritableDatabase().insert("b", null, v); } else getWritableDatabase().update("b", v, "id=?", new String[]{"" + id});
    }
    void unmark(long id) { getWritableDatabase().delete("b", "id=?", new String[]{"" + id}); }
    void renameFolder(String from, String to) { ContentValues v = new ContentValues(); v.put("folder", to); getWritableDatabase().update("b", v, "folder=?", new String[]{from}); }

    /** {title, url, id, folder} */
    private List<String[]> read(String where, String[] args) {
        List<String[]> l = new ArrayList<String[]>();
        try {
            Cursor c = getReadableDatabase().rawQuery("SELECT title,url,id,folder FROM b " + where, args);
            try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1), c.getString(2), c.getString(3)}); } finally { c.close(); }
        } catch (RuntimeException e) { /* show nothing */ }
        return l;
    }
    List<String[]> inFolder(String f) { return read("WHERE folder=? ORDER BY t DESC", new String[]{f}); }
    String[] markFor(String url) { List<String[]> l = read("WHERE url=? LIMIT 1", new String[]{url}); return l.isEmpty() ? null : l.get(0); }
    List<String[]> findMarks(String q) { String k = "%" + q.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"; return read("WHERE url LIKE ? ESCAPE '!' OR title LIKE ? ESCAPE '!' ORDER BY t DESC LIMIT 6", new String[]{k, k}); }

    /** {folder, count} */
    List<String[]> folders() {
        List<String[]> l = new ArrayList<String[]>();
        try {
            Cursor c = getReadableDatabase().rawQuery("SELECT folder,COUNT(*) FROM b WHERE folder<>'' GROUP BY folder ORDER BY folder COLLATE NOCASE", null);
            try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1)}); } finally { c.close(); }
        } catch (RuntimeException e) { /* show nothing */ }
        return l;
    }

    // ---------------------------------------------------------------- saved pages

    void page(String url, String title, String file) {
        ContentValues v = new ContentValues();
        v.put("url", url); v.put("title", title); v.put("file", file); v.put("t", System.currentTimeMillis());
        getWritableDatabase().insert("p", null, v);
    }
    void unpage(long id) { getWritableDatabase().delete("p", "id=?", new String[]{"" + id}); }
    /** {title, url, id, file} */
    List<String[]> savedPages() {
        List<String[]> l = new ArrayList<String[]>();
        try {
            Cursor c = getReadableDatabase().rawQuery("SELECT title,url,id,file FROM p ORDER BY t DESC", null);
            try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1), c.getString(2), c.getString(3)}); } finally { c.close(); }
        } catch (RuntimeException e) { /* show nothing */ }
        return l;
    }
    // ---------------------------------------------------------------- watch later

    /** Adds a video, or moves it to the top. Keeps how far it was watched. */
    void later(String url, String title, float pos, float len) {
        ContentValues v = new ContentValues();
        v.put("url", url); v.put("title", title); v.put("pos", pos); v.put("len", len); v.put("t", System.currentTimeMillis());
        SQLiteDatabase d = getWritableDatabase();
        if (d.insertWithOnConflict("w", null, v, SQLiteDatabase.CONFLICT_IGNORE) < 0) { v.remove("pos"); v.remove("len"); d.update("w", v, "url=?", new String[]{url}); }
    }
    void unlater(String url) { getWritableDatabase().delete("w", "url=?", new String[]{url}); }
    /** Only changes videos that are on the list. */
    void watched(final String url, final String title, final float pos, final float len) {
        bg.execute(new Runnable() { public void run() { try {
            ContentValues v = new ContentValues();
            v.put("pos", pos); v.put("len", len);
            if (title != null && !title.isEmpty()) v.put("title", title);
            getWritableDatabase().update("w", v, "url=?", new String[]{url});
        } catch (RuntimeException e) { /* the list still opens the video */ } } });
    }
    /** {title, url, position, length}, newest first */
    List<String[]> laters() {
        List<String[]> l = new ArrayList<String[]>();
        try {
            Cursor c = getReadableDatabase().rawQuery("SELECT title,url,pos,len FROM w ORDER BY t DESC", null);
            try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1), "" + c.getFloat(2), "" + c.getFloat(3)}); } finally { c.close(); }
        } catch (RuntimeException e) { /* show nothing */ }
        return l;
    }
    List<String[]> allMarks() { return read("ORDER BY t", null); }
}
