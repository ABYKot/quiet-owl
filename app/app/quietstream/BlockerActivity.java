package app.quietstream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import app.quietstream.core.Hosts;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Controls for blocking ads in other browsers. */
public class BlockerActivity extends Activity {
    private App app;
    private LinearLayout list, activity;
    private boolean cert;

    @Override protected void onCreate(Bundle b) {
        Ui.theme(this);
        super.onCreate(b);
        app = (App) getApplication();
        Ui.bars(this, Ui.BG);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.BG);
        s.setFitsSystemWindows(true);
        list = Ui.column(this);
        int p = Ui.dp(this, 20);
        list.setPadding(p, p, p, p);
        s.addView(list);
        setContentView(s);
    }

    private final Runnable tick = new Runnable() { public void run() {
        boolean on = BlockService.running != null;
        if (on != shownOn || BlockService.error != shownError) draw(); else drawActivity();
        list.postDelayed(this, 1500);
    } };
    private boolean shownOn;
    private String shownError;

    @Override protected void onResume() {
        super.onResume();
        cert = app.certInstalled();
        draw();
        list.postDelayed(tick, 1000);
    }
    @Override protected void onPause() { super.onPause(); list.removeCallbacks(tick); }

    private void draw() {
        final boolean on = shownOn = BlockService.running != null;
        shownError = BlockService.error;
        list.removeAllViews();
        TextView h = Ui.weight(Ui.text(this, on ? "Blocker is on" : "Blocker is off", 26, on ? Ui.INK : Ui.TEXT), 600);
        list.addView(h);
        list.addView(Ui.text(this, "Filters Chrome, Brave, Opera and other Chromium browsers on this phone. It appears as a VPN, but your traffic is not sent to a VPN server.", 14, Ui.MUTED), Ui.wide(this, 6));
        if (shownError != null && !on) list.addView(Ui.text(this, "Could not start: " + shownError, 14, Ui.WARN), Ui.wide(this, 12));
        if ("hostname".equals(Settings.Global.getString(getContentResolver(), "private_dns_mode")))
            list.addView(Ui.text(this, "Private DNS is set to a fixed provider on this phone. Set it to Automatic or Off in network settings, or pages may not load.", 14, Ui.WARN), Ui.wide(this, 12));
        list.addView(Ui.button(this, on ? "Turn off" : "Turn on", !on, new View.OnClickListener() { public void onClick(View v) { if (on) send("stop"); else ask(); } }), Ui.wide(this, 16));
        toggle(list, "Block across the whole phone", "Covers other apps too. Some may misbehave.", app.prefs().getBoolean("whole", false), new Set() { public void set(boolean x) {
            app.prefs().edit().putBoolean("whole", x).apply();
            if (BlockService.running != null) send("restart");
        } });

        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, "Full cleaning"));
        c.addView(Ui.text(this, "Basic blocking refuses ad servers, which a site can notice. Full cleaning answers with harmless stand-ins and cleans the pages of sites you choose.", 14, Ui.MUTED), Ui.wide(this, 4));
        if (!cert) {
            c.addView(Ui.text(this, "This needs a certificate created on this phone. While it is installed, this app can read the encrypted pages of the sites you add below, and of ad servers. All other sites stay sealed, and bank and payment sites are refused.", 14, Ui.TEXT), Ui.wide(this, 12));
            c.addView(Ui.text(this, "1. Save the certificate to Downloads.\n2. Open Settings and search for \"CA certificate\".\n3. Choose Install anyway, then pick quiet-stream-ca.crt.\n4. Come back here.", 14, Ui.TEXT), Ui.wide(this, 12));
            c.addView(Ui.button(this, "Save certificate", true, new View.OnClickListener() { public void onClick(View v) { saveCert(); } }), Ui.wide(this, 12));
            c.addView(Ui.button(this, "Open security settings", false, new View.OnClickListener() { public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            } }), Ui.wide(this, 8));
        } else {
            toggle(c, "Use full cleaning", "Certificate installed", app.prefs().getBoolean("full", false), new Set() { public void set(boolean x) {
                app.prefs().edit().putBoolean("full", x).apply();
                BlockService.settingsChanged();
            } });
            c.addView(Ui.title(this, "Sites to clean"), Ui.wide(this, 16));
            java.util.Set<String> sites = app.set("clean");
            if (sites.isEmpty()) c.addView(Ui.text(this, "None yet. Add the streaming sites you open in Chrome, Brave or Opera.", 14, Ui.MUTED), Ui.wide(this, 4));
            for (final String x : sites) hostRow(c, x, "Remove", Ui.MUTED, new View.OnClickListener() { public void onClick(View v) { app.change("clean", x, false); draw(); } });
            c.addView(Ui.button(this, "Add a site", false, new View.OnClickListener() { public void onClick(View v) {
                Ui.ask(BlockerActivity.this, "Site to clean", "example.com", "", "Add", new Ui.Text() { public void got(String t) { addClean(Hosts.of(String.valueOf(Ui.url(t)))); } });
            } }), Ui.wide(this, 12));
            c.addView(Ui.text(this, "To undo this, open User certificates in your phone settings and remove \"Quiet Owl\". If you set this up before version 5.1, it is called \"Quiet Stream\".", 13, Ui.MUTED), Ui.wide(this, 12));
        }
        list.addView(c, Ui.wide(this, 24));

        java.util.Set<String> allow = app.set("allow");
        if (!allow.isEmpty()) {
            LinearLayout a = Ui.card(this);
            a.addView(Ui.title(this, "Always allowed"));
            for (final String x : allow) hostRow(a, x, "Remove", Ui.MUTED, new View.OnClickListener() { public void onClick(View v) { app.change("allow", x, false); draw(); } });
            list.addView(a, Ui.wide(this, 16));
        }
        activity = Ui.column(this);
        list.addView(activity, Ui.wide(this, 24));
        drawActivity();
    }

    private void drawActivity() {
        activity.removeAllViews();
        activity.addView(Ui.title(this, "Recent activity"));
        activity.addView(Ui.text(this, app.blockedCount + " requests blocked since the app started. Tap a name to allow or clean it.", 14, Ui.MUTED), Ui.wide(this, 4));
        List<Map.Entry<String, String>> l;
        synchronized (app.recent) { l = new ArrayList<Map.Entry<String, String>>(); for (Map.Entry<String, String> e : app.recent.entrySet()) l.add(new java.util.AbstractMap.SimpleEntry<String, String>(e)); }
        Collections.reverse(l);
        for (final Map.Entry<String, String> e : l.subList(0, Math.min(25, l.size()))) {
            final String w = e.getValue();
            hostRow(activity, e.getKey(), w.equals("blocked") ? "Blocked" : w.equals("cleaned") ? "Cleaned" : "Passed", w.equals("blocked") ? Ui.WARN : w.equals("cleaned") ? Ui.INK : Ui.MUTED,
                    new View.OnClickListener() { public void onClick(View v) { host(e.getKey(), w); } });
        }
    }

    private void hostRow(LinearLayout to, String host, String action, int color, View.OnClickListener l) {
        LinearLayout r = Ui.row(this);
        r.setMinimumHeight(Ui.dp(this, 48));
        r.setBackground(Ui.press(this, 0, 8));
        TextView t = Ui.text(this, host, 14, Ui.TEXT);
        t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        r.addView(t, Ui.lp(0, -2, 1));
        TextView a = Ui.text(this, action, 14, color);
        a.setPadding(Ui.dp(this, 12), 0, 0, 0);
        r.addView(a);
        r.setOnClickListener(l);
        to.addView(r);
    }

    private void host(final String h, String what) {
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(h).setNegativeButton("Close", null);
        if (what.equals("blocked")) b.setMessage("Allow this server if something you need stopped working.").setPositiveButton("Always allow", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { app.change("allow", h, true); draw(); }
        });
        else if (cert) b.setMessage("Clean this site's pages if ads still show on it.").setPositiveButton("Add to sites to clean", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { addClean(h); }
        });
        b.show();
    }

    private void addClean(String h) {
        h = h.replaceFirst("^(www|m)\\.", "");
        if (h.isEmpty()) Toast.makeText(this, "Enter a web address, such as example.com", Toast.LENGTH_LONG).show();
        else if (Hosts.sensitive(h)) Toast.makeText(this, "Bank, payment and sign-in sites are not opened", Toast.LENGTH_LONG).show();
        else { app.change("clean", h, true); draw(); }
    }

    private interface Set { void set(boolean on); }

    private void toggle(LinearLayout to, String name, String sub, boolean value, final Set cb) {
        LinearLayout r = Ui.row(this);
        r.setMinimumHeight(Ui.dp(this, 64));
        LinearLayout t = Ui.column(this);
        t.addView(Ui.text(this, name, 16, Ui.TEXT));
        t.addView(Ui.text(this, sub, 13, Ui.MUTED));
        r.addView(t, Ui.lp(0, -2, 1));
        final Switch s = new Switch(this);
        Ui.tint(s);
        s.setChecked(value);
        s.setContentDescription(name);
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean x) { cb.set(x); } });
        r.addView(s);
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { s.toggle(); } });
        to.addView(r, Ui.wide(this, 8));
    }

    private void ask() {
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        else vpn();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { if (c == 2) vpn(); }

    private void vpn() {
        Intent i = VpnService.prepare(this);
        if (i != null) startActivityForResult(i, 1); else send("start");
    }

    @Override protected void onActivityResult(int q, int r, Intent d) { if (q == 1 && r == RESULT_OK) send("start"); }

    private void send(String a) {
        Intent i = new Intent(this, BlockService.class).setAction(a);
        startService(i);      // this screen is visible, so a normal start is allowed; the service then goes to the foreground
    }

    private void saveCert() {
        try {
            ContentValues v = new ContentValues();
            v.put("_display_name", "quiet-stream-ca.crt");
            v.put("mime_type", "application/x-x509-ca-cert");
            Uri u = getContentResolver().insert(Uri.parse("content://media/external/downloads"), v);
            OutputStream o = getContentResolver().openOutputStream(u);
            try { o.write(app.certs().pem().getBytes("US-ASCII")); } finally { o.close(); }
            Toast.makeText(this, "Saved to Downloads", Toast.LENGTH_LONG).show();
        } catch (Exception e) { Toast.makeText(this, "Could not save it: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }
}
