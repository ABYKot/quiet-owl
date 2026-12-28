package app.quietstream;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.util.Date;
import java.util.Set;

/** One look at what protects the person, with a tap to fix what does not. */
public class SafetyActivity extends Activity {
    private App app;
    private LinearLayout l;
    private boolean updating;
    private int todo;

    @Override protected void onCreate(Bundle b) {
        Ui.theme(this);
        super.onCreate(b);
        app = (App) getApplication();
        Ui.bars(this, Ui.BG);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.BG);
        s.setFitsSystemWindows(true);
        l = Ui.column(this);
        int p = Ui.dp(this, 20);
        l.setPadding(p, p, p, p);
        s.addView(l);
        setContentView(s);
    }

    @Override protected void onResume() { super.onResume(); draw(); }

    private String date(long t) { return android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(t)); }
    private static long days(long t) { return (System.currentTimeMillis() - t) / 86400000L; }

    private void draw() {
        l.removeAllViews();
        todo = 0;
        LinearLayout up = Ui.card(this), on = Ui.card(this), more = Ui.card(this);

        PackageInfo w = engine();
        final String pkg = w == null ? "com.google.android.webview" : w.packageName;
        boolean fresh = w != null && days(w.lastUpdateTime) <= 45;
        row(up, fresh, "Browser engine", w == null ? "Could not read its version" : w.versionName + (fresh ? ", updated " + date(w.lastUpdateTime) : ". Not updated for a while. Tap to check the Play Store."), new View.OnClickListener() { public void onClick(View v) {
            if (!go(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)))) Toast.makeText(SafetyActivity.this, "Update Android System WebView from your app store", Toast.LENGTH_LONG).show();
        } });
        long patch = 0;
        try { patch = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(Build.VERSION.SECURITY_PATCH).getTime(); } catch (java.text.ParseException e) { /* shown as old */ }
        boolean sys = patch > 0 && days(patch) <= 180;
        row(up, sys, "Phone security update", patch == 0 ? "Not reported by this phone" : date(patch) + (sys ? "" : ". Over six months old. Tap to look for an update."), new View.OnClickListener() { public void onClick(View v) {
            if (!go(new Intent("android.settings.SYSTEM_UPDATE_SETTINGS"))) go(new Intent(android.provider.Settings.ACTION_SETTINGS));
        } });
        long f = app.prefs().getLong("updated", 0), t = app.prefs().getLong("threats", 0), old = Math.min(f, t);
        boolean lists = old > 0 && days(old) <= 14;
        row(up, lists, "Ad and danger lists", updating ? "Updating…" : old == 0 ? "Came with the app. Tap to update." : "Updated " + date(old) + (lists ? "" : ". Tap to update."), new View.OnClickListener() { public void onClick(View v) {
            if (updating) return;
            updating = true;
            draw();
            app.update(new App.Done() { public void done(String s) { updating = false; Toast.makeText(app, s, Toast.LENGTH_LONG).show(); if (!isDestroyed()) draw(); } });
        } });

        View.OnClickListener settings = new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(SafetyActivity.this, SettingsActivity.class)); } };
        check(on, "guard", "Warnings for dangerous and fake sites");
        check(on, "https", "Secure connections first");
        check(on, "links", "Clean links");
        int k = app.finger();
        row(on, k > 0, "Fingerprint protection", App.FINGERS[k], settings);
        boolean third = app.prefs().getBoolean("cookies3", false);
        row(on, !third, "Third-party cookies", third ? "Allowed. Tap to block them in Settings." : "Blocked", settings);
        final Set<String> off = app.set("off");
        off.remove("sudoku-arena.net");
        row(on, off.isEmpty(), "Sites with protection off", off.isEmpty() ? "None" : android.text.TextUtils.join(", ", off), settings);

        row(more, null, "App lock", app.prefs().getBoolean("lock", false) ? "On" : "Off. Asks for your fingerprint or PIN.", settings);
        row(more, null, "Forget sites when their tab closes", app.prefs().getBoolean("forget", false) ? "On" : "Off", settings);

        l.addView(Ui.weight(Ui.text(this, todo == 0 ? "You are well protected" : todo == 1 ? "One thing to improve" : todo + " things to improve", 26, Ui.TEXT), 600));
        l.addView(Ui.text(this, app.week() + " ads and trackers blocked this week", 15, Ui.MUTED), Ui.wide(this, 6));
        part("Up to date", up);
        part("Switched on", on);
        part("Extra privacy", more);
        l.addView(Ui.text(this, "No browser stops everything. Quiet Owl does not hide your IP address and cannot remove a virus that is already on your phone.", 13, Ui.MUTED), Ui.wide(this, 20));
    }

    private void part(String s, View c) { l.addView(Ui.text(this, s, 14, Ui.INK), Ui.wide(this, 24)); l.addView(c, Ui.wide(this, 8)); }

    private void check(LinearLayout to, final String key, String name) {
        boolean x = app.prefs().getBoolean(key, true);
        row(to, x, name, x ? "On" : "Off. Tap to turn on.", x ? null : new View.OnClickListener() { public void onClick(View v) { app.prefs().edit().putBoolean(key, true).apply(); app.applyUser(); BlockService.settingsChanged(); draw(); } });
    }

    /** ok: true fine, false needs attention, null just information. */
    private void row(LinearLayout to, Boolean ok, String a, String b, View.OnClickListener c) {
        if (ok != null && !ok) todo++;
        LinearLayout r = Ui.row(this), t = Ui.column(this);
        r.setMinimumHeight(Ui.dp(this, 60));
        if (c != null) { r.setBackground(Ui.press(this, 0, 12)); r.setOnClickListener(c); }
        ImageView i = new ImageView(this);
        i.setImageResource(ok == null ? R.drawable.ic_lock : ok ? R.drawable.ic_check : R.drawable.ic_alert);
        i.setImageTintList(ColorStateList.valueOf(ok == null ? Ui.MUTED : ok ? (Ui.light ? 0xFF2F6B57 : 0xFF7CC4A8) : Ui.WARN));
        i.setContentDescription(ok == null ? null : ok ? "Fine" : "Needs attention");
        r.addView(i, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24), 0));
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        t.addView(Ui.text(this, a, 16, Ui.TEXT));
        t.addView(Ui.text(this, b, 13, ok != null && !ok ? Ui.WARN : Ui.MUTED));
        r.addView(t, Ui.lp(0, -2, 1));
        to.addView(r);
    }

    private boolean go(Intent i) { try { startActivity(i); return true; } catch (ActivityNotFoundException | SecurityException e) { return false; } }

    private static PackageInfo engine() {
        try { return (PackageInfo) WebView.class.getMethod("getCurrentWebViewPackage").invoke(null); } catch (Exception e) { return null; }
    }
}
