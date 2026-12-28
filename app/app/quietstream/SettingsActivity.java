package app.quietstream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import app.quietstream.core.Versions;
import java.util.Date;
import java.util.Set;

public class SettingsActivity extends Activity {
    static final String[] SKIP = {"Automatic: only when the site has none", "Always show", "Never show"};
    private App app;
    private LinearLayout l, all;
    private android.widget.EditText find;
    private TextView none;
    private boolean updating;

    @Override protected void onCreate(Bundle b) {
        Ui.theme(this);
        super.onCreate(b);
        app = (App) getApplication();
        Ui.bars(this, Ui.BG);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.BG);
        s.setFitsSystemWindows(true);
        l = Ui.column(this);
        all = Ui.column(this);
        int p = Ui.dp(this, 20);
        all.setPadding(p, p, p, p);
        all.addView(Ui.weight(Ui.text(this, "Settings", 26, Ui.TEXT), 600));
        find = new android.widget.EditText(this);
        find.setSingleLine();
        find.setHint("Search settings");
        find.setTextSize(16);
        find.setTextColor(Ui.TEXT);
        find.setHintTextColor(Ui.MUTED);
        find.setTypeface(Ui.face(400));
        find.setBackground(Ui.box(this, Ui.FIELD, 24));
        find.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        find.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        find.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int i, int j, int k) { }
            public void onTextChanged(CharSequence x, int i, int j, int k) { }
            public void afterTextChanged(android.text.Editable e) { sift(); }
        });
        LinearLayout.LayoutParams fp = Ui.wide(this, 16);
        fp.height = Ui.dp(this, 48);
        all.addView(find, fp);
        none = Ui.text(this, "No setting matches", 15, Ui.MUTED);
        none.setPadding(0, Ui.dp(this, 32), 0, 0);
        none.setGravity(android.view.Gravity.CENTER);
        none.setVisibility(View.GONE);
        all.addView(none, Ui.wide(this, 0));
        all.addView(l, Ui.wide(this, 0));
        all.setFocusableInTouchMode(true);      // so the keyboard waits until the search is tapped
        s.addView(all);
        setContentView(s);
        if (b == null && getIntent().getBooleanExtra("photo", false)) photo();
    }
    private void photo() { try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 3); } catch (android.content.ActivityNotFoundException e) { Toast.makeText(this, "No app on this phone can choose a photo", Toast.LENGTH_LONG).show(); } }

    @Override protected void onResume() { super.onResume(); draw(); }

    private void head(String s) { TextView t = Ui.text(this, s, 14, Ui.INK); t.setTag("head"); l.addView(t, Ui.wide(this, 24)); }

    /** Other words people look for, by the name of the setting. */
    private static final String[][] ALSO = {{"Text size", "zoom font bigger smaller magnify"}, {"Theme", "dark light night mode colour color"}, {"10-second skip buttons", "video controls bar player forward back youtube"}, {"Translate pages to", "translation language"},
            {"Home wallpaper", "background picture image photo"}, {"Search with", "google engine"}, {"Forget sites", "cookies sign out"}, {"Clear browsing data", "delete cookies cache history"}, {"App lock", "password fingerprint pin"}, {"Fingerprint protection", "tracking privacy"},
            {"Restore a backup", "import"}, {"Save a backup", "export"}, {"Update filters", "ads lists"}, {"Check for a new version", "update upgrade"}, {"Reopen tabs", "startup start session"}, {"Site permissions", "camera microphone location"}};
    private static void words(View v, StringBuilder b) { if (v instanceof TextView) b.append(((TextView) v).getText()).append(' '); else if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) words(((android.view.ViewGroup) v).getChildAt(i), b); }
    private static boolean holds(String s, String[] w) { for (String x : w) if (!s.contains(x)) return false; return true; }

    /** Shows only the settings that hold every word. A section's name brings its whole section. */
    private void sift() {
        String[] w = find.getText().toString().toLowerCase().trim().split("\\s+");
        View head = null;
        boolean whole = false, any = false;
        for (int i = 0; i < l.getChildCount(); i++) {
            View v = l.getChildAt(i);
            StringBuilder b = new StringBuilder();
            words(v, b);
            String s = b.toString();
            if ("head".equals(v.getTag())) { head = v; whole = holds(s.toLowerCase(), w); v.setVisibility(View.GONE); continue; }
            for (String[] x : ALSO) if (s.startsWith(x[0])) s += x[1];
            boolean on = whole || holds(s.toLowerCase(), w);
            v.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) { any = true; if (head != null) head.setVisibility(View.VISIBLE); }
        }
        none.setVisibility(any ? View.GONE : View.VISIBLE);
    }

    private void row(String name, String sub, View.OnClickListener c) {
        LinearLayout r = Ui.column(this);
        r.setBackground(Ui.press(this, 0, 8));
        r.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        r.addView(Ui.text(this, name, 16, Ui.TEXT));
        if (sub != null) r.addView(Ui.text(this, sub, 13, Ui.MUTED));
        r.setOnClickListener(c);
        l.addView(r);
    }

    private void toggle(String name, String sub, final String key, boolean def) {
        LinearLayout r = Ui.row(this), t = Ui.column(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        t.addView(Ui.text(this, name, 16, Ui.TEXT));
        t.addView(Ui.text(this, sub, 13, Ui.MUTED));
        r.addView(t, Ui.lp(0, -2, 1));
        final Switch s = new Switch(this);
        Ui.tint(s);
        s.setChecked(app.prefs().getBoolean(key, def));
        s.setContentDescription(name);
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean x) { app.prefs().edit().putBoolean(key, x).apply(); if (key.equals("guard")) { app.applyUser(); BlockService.settingsChanged(); } if (key.equals("match")) recreate(); } });
        r.addView(s);
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { s.toggle(); } });
        l.addView(r);
    }

    private void pick(String title, final String[] items, final String key) { pick(title, items, key, 0); }
    private void pick(String title, final String[] items, final String key, int def) {
        new Ui.Ask(this).setTitle(title).setSingleChoiceItems(items, app.prefs().getInt(key, def), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) { app.prefs().edit().putInt(key, i).apply(); d.dismiss(); if (key.equals("theme")) recreate(); else draw(); }
        }).show();
    }

    private void draw() {
        l.removeAllViews();
        head("Browser");
        row("Make this the default browser", "Opens Android's default apps screen", new View.OnClickListener() { public void onClick(View v) {
            try { startActivity(new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        } });
        final String[] names = new String[App.SEARCH.length];
        for (int i = 0; i < names.length; i++) names[i] = App.SEARCH[i][0];
        row("Search with", names[app.prefs().getInt("search", 0)], new View.OnClickListener() { public void onClick(View v) { pick("Search with", names, "search"); } });
        toggle("Reopen tabs", "Bring back your tabs when the app starts", "restore", true);
        toggle("Allow third-party cookies", "Turn on only if an embedded player asks you to sign in again and again", "cookies3", false);

        head("Appearance");
        row("Theme", Ui.THEMES[app.prefs().getInt("theme", 0)], new View.OnClickListener() { public void onClick(View v) { pick("Theme", Ui.THEMES, "theme"); } });

        LinearLayout z = Ui.column(this);
        z.setPadding(0, Ui.dp(this, 10), 0, 0);
        z.addView(Ui.text(this, "Text size", 16, Ui.TEXT));
        z.addView(Ui.sizer(this, app, new Runnable() { public void run() { } }));
        l.addView(z);
        row("Translate pages to", App.LANGS[app.prefs().getInt("tl", 0)], new View.OnClickListener() { public void onClick(View v) { pick("Translate pages to", App.LANGS, "tl"); } });

        row("Home wallpaper", Walls.name(), new View.OnClickListener() { public void onClick(View v) {
            Walls.choose(SettingsActivity.this, new Runnable() { public void run() { photo(); } }, new Runnable() { public void run() { recreate(); } });
        } });
        row("Animations", Perch.LEVELS[Perch.level(app)] + ". The owl, and what moves on Home. Rests in battery saver.", new View.OnClickListener() { public void onClick(View v) { pick("Animations", Perch.LEVELS, "motion", Perch.level(app)); } });
        row("Moving background", Perch.SKIES[app.prefs().getInt("sky", 1)], new View.OnClickListener() { public void onClick(View v) { pick("Moving background", Perch.SKIES, "sky", 1); } });
        toggle("Match the wallpaper", "Quiet Owl takes its colours from your picture. With the theme on automatic it also turns light or dark to suit it.", "match", true);

        head("Video");
        row("10-second skip buttons", SKIP[app.prefs().getInt("skip", 0)], new View.OnClickListener() { public void onClick(View v) { pick("10-second skip buttons", SKIP, "skip"); } });
        toggle("Keep playing in the background", "Sound continues when you leave the app, if Android allows it", "bgplay", false);

        head("Safety");
        row("Safety check", "See what is protecting you and what needs attention", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, SafetyActivity.class)); } });
        long th = app.prefs().getLong("threats", 0);
        toggle("Warn about dangerous sites", java.text.NumberFormat.getInstance().format(app.threatCount()) + " sites reported for malware, scams or fake shops, and copies of well-known ones. Checked on this phone. Updated " + (th == 0 ? "with the app" : android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(th))) + ".", "guard", true);
        toggle("Secure connections first", "Uses HTTPS when a site has it, and asks before opening one that does not", "https", true);
        row("Fingerprint protection", App.FINGERS[app.finger()], new View.OnClickListener() { public void onClick(View v) {
            new Ui.Ask(SettingsActivity.this).setTitle("Fingerprint protection").setSingleChoiceItems(App.FINGERS, app.finger(), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int i) { app.prefs().edit().putInt("finger", i).apply(); d.dismiss(); draw(); Toast.makeText(SettingsActivity.this, "Used from the next page you open", Toast.LENGTH_SHORT).show(); } }).show();
        } });
        toggle("Clean links", "Removes codes that track you from one site to another", "links", true);

        head("Blocking");
        row("Blocker for other browsers", BlockService.running != null ? "On" : "Off", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, BlockerActivity.class)); } });
        long u = app.prefs().getLong("updated", 0);
        row("Update filters", updating ? "Updating…" : "Last updated: " + (u == 0 ? "built in" : android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(u))), new View.OnClickListener() { public void onClick(View v) {
            if (updating) return;
            updating = true;
            draw();
            app.update(new App.Done() { public void done(String s) { updating = false; Toast.makeText(app, s, Toast.LENGTH_LONG).show(); if (!isDestroyed()) draw(); } });
        } });
        final Set<String> h = app.set("hide");
        row("Items you have hidden", h.isEmpty() ? "None" : h.size() + ". Tap to manage.", new View.OnClickListener() { public void onClick(View v) { hidden(); } });
        final Set<String> off = app.set("off");
        row("Sites with protection off", off.isEmpty() ? "None" : android.text.TextUtils.join(", ", off), new View.OnClickListener() { public void onClick(View v) {
            if (!off.isEmpty()) new Ui.Ask(SettingsActivity.this).setMessage("Turn protection back on for every site?").setNegativeButton("Cancel", null).setPositiveButton("Turn on", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { app.prefs().edit().remove("off").apply(); app.applyUser(); BlockService.settingsChanged(); draw(); } }).show();
        } });

        head("Privacy");
        LinearLayout lk = Ui.row(this), lt = Ui.column(this);
        lk.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        lt.addView(Ui.text(this, "App lock", 16, Ui.TEXT));
        lt.addView(Ui.text(this, "Ask for your fingerprint or phone PIN when you come back after 30 seconds", 13, Ui.MUTED));
        lk.addView(lt, Ui.lp(0, -2, 1));
        final Switch ls = new Switch(this);
        Ui.tint(ls);
        ls.setChecked(app.prefs().getBoolean("lock", false));
        ls.setContentDescription("App lock");
        ls.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean x) {
            if (x && !((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isDeviceSecure()) { b.setChecked(false); Toast.makeText(SettingsActivity.this, "Set a screen lock on your phone first", Toast.LENGTH_LONG).show(); return; }
            app.unlocked = true;
            app.prefs().edit().putBoolean("lock", x).apply();
        } });
        lk.addView(ls);
        l.addView(lk);
        toggle("Forget sites when their tab closes", "Clears a site's cookies and data, which signs you out. Your home screen sites are kept, and the shield menu can keep others.", "forget", false);
        toggle("Save history", "Kept on this phone only", "history", true);
        final Set<String> perm = new java.util.TreeSet<String>();
        for (java.util.Map.Entry<String, ?> e : app.prefs().getAll().entrySet()) if (e.getKey().startsWith("perm:")) { String[] k = e.getKey().split(":"); if (k.length == 3) perm.add(k[1] + ": " + k[2] + (Integer.valueOf(1).equals(e.getValue()) ? " allowed" : " blocked")); }
        row("Site permissions", perm.isEmpty() ? "No site has asked yet" : perm.size() + " saved. Tap to see or reset.", new View.OnClickListener() { public void onClick(View v) {
            if (!perm.isEmpty()) new Ui.Ask(SettingsActivity.this).setTitle("Site permissions").setItems(perm.toArray(new String[0]), null).setNegativeButton("Close", null).setPositiveButton("Reset all", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    android.content.SharedPreferences.Editor e = app.prefs().edit();
                    for (String k : app.prefs().getAll().keySet()) if (k.startsWith("perm:")) e.remove(k);
                    e.apply();
                    draw();
                } }).show();
        } });
        row("Clear browsing data", "History, cookies and saved page data", new View.OnClickListener() { public void onClick(View v) { clear(); } });

        head("Backup");
        row("Save a backup", "Sites, bookmarks and settings. Not history, passwords or cookies.", new View.OnClickListener() { public void onClick(View v) {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "quiet-backup.json"), 1);
        } });
        row("Restore a backup", "Adds to what you already have", new View.OnClickListener() { public void onClick(View v) {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2);
        } });

        head("About");
        row("Support us", "Report ads, suggest features, contact us", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, SupportActivity.class)); } });
        if (!App.REPO.isEmpty()) row("Check for a new version", null, new View.OnClickListener() { public void onClick(View v) {
            app.checkUpdate(new App.Found() { public void found(String x, String u) {
                if (isDestroyed()) return;
                if (x == null) Toast.makeText(app, "Could not check right now", Toast.LENGTH_SHORT).show();
                else if (!Versions.newer(x, App.VERSION)) Toast.makeText(app, "You have the latest version", Toast.LENGTH_SHORT).show();
                else { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u), SettingsActivity.this, MainActivity.class)); finish(); }
            } });
        } });
        row("Quiet Owl " + App.VERSION, (app.engine == null ? "" : app.engine.ruleCount + " filter rules. ") + "Uses uBlock Origin filters and scripts (GPLv3) and EasyList (GPLv3 / CC BY-SA 3.0). Reader view by Mozilla Readability and QR reading by ZXing (Apache 2.0). Font: Instrument Sans (OFL). This app is free software under GPLv3.", null);
        sift();
    }

    @Override protected void onActivityResult(final int q, int r, final Intent d) {
        if (r != RESULT_OK || d == null || d.getData() == null) return;
        new Thread() { public void run() {
            String m;
            try {
                if (q == 1) { Backup.write(app, d.getData()); m = "Backup saved"; }
                else if (q == 2) { int n = Backup.read(app, d.getData()); m = n == 0 ? "Settings restored. Nothing new to add." : n + " sites and bookmarks added"; }
                else {
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    java.io.InputStream in = getContentResolver().openInputStream(d.getData());
                    try { android.graphics.BitmapFactory.decodeStream(in, null, o); } finally { in.close(); }
                    int k = 1;
                    while (o.outWidth / (k * 2) >= 1080 && o.outHeight / (k * 2) >= 1600) k *= 2;
                    o.inJustDecodeBounds = false;
                    o.inSampleSize = k;
                    in = getContentResolver().openInputStream(d.getData());
                    android.graphics.Bitmap b;
                    try { b = android.graphics.BitmapFactory.decodeStream(in, null, o); } finally { in.close(); }
                    if (b == null) throw new Exception("not a picture");
                    in = getContentResolver().openInputStream(d.getData());
                    int turn = 0;
                    try { int e = new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1); turn = e == 6 ? 90 : e == 3 ? 180 : e == 8 ? 270 : 0; } catch (java.io.IOException e) { /* no such note in the file */ } finally { in.close(); }
                    if (turn != 0) { android.graphics.Matrix t = new android.graphics.Matrix(); t.postRotate(turn); b = android.graphics.Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), t, true); }
                    App.save(b, app.ownWall(), false);
                    app.prefs().edit().putInt("wall", App.WALL.length - 1).putString("wallhd", "").apply();
                    m = "Wallpaper set";
                }
            } catch (Exception | OutOfMemoryError e) { m = q == 1 ? "Could not save the backup" : q == 2 ? "This file is not a Quiet Owl backup" : "Could not use that picture"; }
            final String s = m;
            runOnUiThread(new Runnable() { public void run() { Toast.makeText(app, s, Toast.LENGTH_LONG).show(); if (!isDestroyed()) { if (q == 3) recreate(); else draw(); } } });
        } }.start();
    }

    private void hidden() {
        final String[] a = app.set("hide").toArray(new String[0]);
        if (a.length == 0) return;
        String[] t = new String[a.length];
        for (int i = 0; i < a.length; i++) t[i] = a[i].replace("\t", "\n");
        new Ui.Ask(this).setTitle("Tap an item to show it again").setItems(t, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) { app.change("hide", a[i], false); draw(); }
        }).setNegativeButton("Close", null).show();
    }

    private void clear() {
        new Ui.Ask(this).setMessage("Clear history, cookies and saved page data? You will be signed out of sites in this app. Your saved sites, bookmarks and Watch later list stay.")
                .setNegativeButton("Cancel", null).setPositiveButton("Clear", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            CookieManager.getInstance().removeAllCookies(null);
            WebStorage.getInstance().deleteAllData();
            app.db.remove(null);
            app.forgetWatching();
            app.prefs().edit().putBoolean("wipe", true).apply();
            Toast.makeText(SettingsActivity.this, "Browsing data cleared", Toast.LENGTH_SHORT).show();
        } }).show();
    }
}
