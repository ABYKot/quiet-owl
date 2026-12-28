package app.quietstream;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.text.InputType;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import app.quietstream.core.Engine;
import app.quietstream.core.Downloads;
import app.quietstream.core.Hosts;
import app.quietstream.core.Lookalike;
import app.quietstream.core.Versions;
import app.quietstream.core.Warning;
import java.io.ByteArrayInputStream;
import java.lang.reflect.InvocationHandler;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.chromium.support_lib_boundary.ProfileBoundaryInterface;
import org.chromium.support_lib_boundary.ProfileStoreBoundaryInterface;
import org.chromium.support_lib_boundary.WebSettingsBoundaryInterface;
import org.chromium.support_lib_boundary.WebViewProviderBoundaryInterface;
import org.chromium.support_lib_boundary.WebViewProviderFactoryBoundaryInterface;
import org.chromium.support_lib_boundary.WebkitToCompatConverterBoundaryInterface;

/** The streaming browser: opens whole websites and blocks ads, pop-ups and forced redirects. */
public class MainActivity extends Activity {
    /** One page. `web` is null while the tab is asleep to save memory. */
    private final class Tab {
        WebView web;
        String url, title = "";
        volatile String top = "";
        final AtomicInteger blocked = new AtomicInteger(), pops = new AtomicInteger(), moves = new AtomicInteger();
        Bitmap shot;              // small picture for the tab grid
        float resumeAt, resumeEnd;
        boolean early, desktop;
        volatile boolean pending;
        String group = "";
        boolean priv;             // private: own cookies, nothing saved
        long used;
        // opening securely: the plain address to fall back to while an upgraded one is loading, and when that was tried
        volatile String plainUrl;
        String triedHost = "";
        long triedAt, cleanedAt;
        String cleaned;
        final java.util.Set<String> hosts = new java.util.HashSet<String>();      // sites opened here, for "forget when closed"
        volatile String warnUrl, warnReal, warnToken;      // the warning page on screen, if any
    }

    private static volatile MainActivity live;
    private App app;
    private final List<Tab> tabs = new ArrayList<Tab>();
    private volatile Tab tab;
    private WebView web;                     // tab.web
    private FrameLayout root, holder, sheet;
    private LinearLayout bars, bottom, notice, findBar, pill;
    private TextView noticeText, noticeAction, shield, tabCount, findCount, cancel;
    private ImageButton reload, clear, mic;
    private ImageView mark;
    private EditText address, findText;
    private ProgressBar progress;
    private Perch home;
    private ScrollView panel;          // panel: tabs, history or suggestions
    private boolean editing, restyleLater;
    private String themeUsed;
    private long lastNote, lastStill;
    private boolean nextPriv;                // the page about to be opened is private
    private String privName;
    private ProfileStoreBoundaryInterface store;
    private WebView reader;
    private Runnable granted, refusedPerm;
    private String showGroup;                // null = every tab
    private View lock;
    private boolean asking, firstHome = true;
    private int lastCount;
    private long lastBump;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCallback;
    private VideoBar video;
    private String script;
    private boolean picking, typing;
    private ValueCallback<Uri[]> upload;
    private final String bridge = "_" + Long.toHexString(new SecureRandom().nextLong() | 1L << 62);

    @Override protected void onCreate(Bundle b) {
        Ui.theme(this);
        super.onCreate(b);
        app = (App) getApplication();
        live = this;
        build();
        if (b == null && !Intent.ACTION_VIEW.equals(getIntent().getAction()) && !Ui.still(this) && !app.needsUnlock()) {
            final Intro in = new Intro(this);
            root.addView(in, -1, -1);
            bars.setAlpha(0);
            in.play(new Runnable() { public void run() { bars.animate().alpha(1).setDuration(200); firstHome = true; if (home.getVisibility() == View.VISIBLE && !address.hasFocus()) showHome(); } });
        }
        final Intent i = b == null ? getIntent() : null;
        new Thread() { public void run() {
            Engine got = app.await();
            while (got == null && app.problem == null && !isDestroyed()) got = app.await();      // a slow phone may need longer
            final Engine e = got;
            final String s = e == null ? null : app.page.browserScript(bridge);
            runOnUiThread(new Runnable() { public void run() {
                if (isDestroyed()) return;
                if (e == null) { Toast.makeText(MainActivity.this, app.problem + "", Toast.LENGTH_LONG).show(); return; }
                script = s;
                ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient() {
                    @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest r) { MainActivity m = live; Tab t = m == null ? null : m.tab; return t == null ? null : m.filter(t, r); }
                });
                profiles();
                restore();
                open(i);
                long last = app.prefs().getLong("updated", 0);
                app.updateThreats(false);
                if (System.currentTimeMillis() - last > 5 * 86400000L) app.update(new App.Done() { public void done(String m) { } });
                if (!App.REPO.isEmpty() && System.currentTimeMillis() - app.prefs().getLong("checked", 0) > 3 * 86400000L) app.checkUpdate(new App.Found() { public void found(String v, String u) {
                    if (v != null && !isDestroyed() && Versions.newer(v, App.VERSION)) tell("Version " + v + " is available", u);
                } });
            } });
        } }.start();
        showHome();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); open(i); }

    private void open(Intent i) {
        if (i != null && Intent.ACTION_VIEW.equals(i.getAction()) && i.getDataString() != null) { String u = Ui.url(i.getDataString()); if (u != null) openNew(u); }
        else if (i != null && Intent.ACTION_WEB_SEARCH.equals(i.getAction()) && i.getStringExtra("query") != null) openNew(app.searchUrl(i.getStringExtra("query")));
        else if (i != null && Intent.ACTION_SEND.equals(i.getAction()) && i.getStringExtra(Intent.EXTRA_TEXT) != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(i.getStringExtra(Intent.EXTRA_TEXT));
            openNew(m.find() ? m.group() : app.searchUrl(i.getStringExtra(Intent.EXTRA_TEXT)));
        }
    }

    // ---------------------------------------------------------------- tabs

    private void restore() {
        if (!app.prefs().getBoolean("restore", true)) return;
        for (String x : app.prefs().getString("tabs", "").split("\n")) {
            String[] p = x.split("\t");
            if (p.length < 1 || !p[0].startsWith("http")) continue;
            Tab t = new Tab();
            t.url = p[0];
            t.title = p.length > 1 ? p[1] : "";
            t.group = p.length > 2 ? p[2] : "";
            t.top = Hosts.of(t.url);
            tabs.add(t);
        }
        tabsChanged();
        if (home.getVisibility() == View.VISIBLE) showHome();
    }

    private void tabsChanged() {
        if (!("" + tabs.size()).contentEquals(tabCount.getText())) Ui.bump(tabCount);
        tabCount.setText(tabs.size() > 99 ? "99" : "" + tabs.size());
        tabCount.setContentDescription(tabs.size() + " tabs");
    }

    private void remember() {
        if (script == null) return;
        StringBuilder b = new StringBuilder();
        for (Tab t : tabs) if (t.url != null && !t.pending && !t.priv) b.append(t.url).append('\t').append(t.title == null ? "" : t.title.replaceAll("[\\t\\n]", " ")).append('\t').append(t.group.replaceAll("[\\t\\n]", " ")).append('\n');
        app.prefs().edit().putString("tabs", b.toString()).apply();
    }

    /** The WebView feature that keeps separate cookies and storage. Also removes leftovers of earlier private tabs. */
    private void profiles() {
        try {
            WebViewProviderFactoryBoundaryInterface f = factory();
            if (!Arrays.asList(f.getSupportedFeatures()).contains("MULTI_PROFILE")) return;
            store = cast(ProfileStoreBoundaryInterface.class, f.getProfileStore());
            for (String n : new ArrayList<String>(store.getAllProfileNames())) if (n.startsWith("private")) try { store.deleteProfile(n); } catch (RuntimeException e) { /* in use: tried again next time */ }
        } catch (Exception | LinkageError e) { store = null; }
    }

    private ProfileBoundaryInterface priv() {
        if (privName == null) {
            privName = "private" + System.currentTimeMillis();
            ProfileBoundaryInterface p = cast(ProfileBoundaryInterface.class, store.getOrCreateProfile(privName));
            p.getServiceWorkerController().setServiceWorkerClient(new ServiceWorkerClient() {
                @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest r) { MainActivity m = live; Tab t = m == null ? null : m.tab; return t == null ? null : m.filter(t, r); }
            });
            return p;
        }
        return cast(ProfileBoundaryInterface.class, store.getOrCreateProfile(privName));
    }

    /** Forgets everything once the last private tab is closed. */
    private void endPrivate() {
        if (privName == null) return;
        for (Tab t : tabs) if (t.priv) return;
        try { ProfileBoundaryInterface p = priv(); p.getCookieManager().removeAllCookies(null); p.getWebStorage().deleteAllData(); } catch (RuntimeException e) { /* removed at next start */ }
        privName = null;
    }

    /** Private pages stay out of screenshots and the recent apps picture. */
    private void secure() {
        boolean p = home.getVisibility() != View.VISIBLE && tab != null && tab.priv;
        if (panel.getVisibility() == View.VISIBLE) for (Tab t : tabs) p |= t.priv;
        p |= app.prefs().getBoolean("lock", false);
        if (p) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    private void newPrivate() {
        if (script == null) return;
        if (store != null) {      // try it once on a throwaway view: never fall back to a page that is not private
            WebView w = new WebView(this);
            try { priv(); cast(WebViewProviderBoundaryInterface.class, factory().createWebView(w)).setProfile(privName); }
            catch (Exception | LinkageError e) { store = null; privName = null; }
            w.destroy();
        }
        if (store == null) {
            new Ui.Ask(this).setTitle("Private tabs need an update").setMessage("Update Android System WebView from the Play Store, then restart this app. Until then private tabs could share cookies with your other tabs, so they are switched off.").setPositiveButton("Close", null).show();
            return;
        }
        newPage();
        nextPriv = true;
        topBar();
        tell("Private tab: history, cookies and site data are forgotten when you close it. Your network and the sites you visit can still see you.", null);
    }

    private Tab newTab() {
        Tab t = new Tab();
        t.priv = nextPriv && store != null;
        t.group = t.priv ? "" : showGroup != null ? showGroup : tab != null && home.getVisibility() != View.VISIBLE ? tab.group : "";
        nextPriv = false;
        t.web = makeWeb(t);
        tabs.add(t);
        tabsChanged();
        return t;
    }

    private void openNew(String u) {
        if (script == null) { Toast.makeText(this, "Preparing filters, try again in a moment", Toast.LENGTH_SHORT).show(); return; }
        select(newTab());
        go(u);
    }

    private void select(Tab t) {
        if (tab != t && home.getVisibility() != View.VISIBLE) takeShot(tab);
        if (tab != null && tab != t && tab.web != null) { tab.web.setVisibility(View.INVISIBLE); tab.web.onPause(); }
        leaveFull();
        closeReader();
        if (t.url != null) nextPriv = false;
        video.reset();
        boolean asleep = t.web == null;
        if (asleep) t.web = makeWeb(t);
        tab = t;
        web = t.web;
        t.used = System.currentTimeMillis();
        for (int n = awakeTabs(); n > 5; n--) {       // let the oldest page sleep
            Tab old = null;
            for (Tab x : tabs) if (x != t && x.web != null && !x.pending && (old == null || x.used < old.used)) old = x;
            if (old == null) break;
            drop(old);
        }
        if (asleep && t.url != null) load(t, t.url);
        showWeb();
    }

    private int awakeTabs() { int n = 0; for (Tab x : tabs) if (x.web != null) n++; return n; }

    private void drop(Tab t) {
        if (t.web == null) return;
        WebView w = t.web;
        t.web = null;
        if (w == web) web = null;
        holder.removeView(w);
        w.destroy();
    }

    private void close(Tab t) {
        int i = tabs.indexOf(t);
        if (t == tab) { leaveFull(); video.reset(); }
        drop(t);
        tabs.remove(t);
        if (!t.priv && app.prefs().getBoolean("forget", false)) forget(t);
        tabsChanged();
        remember();
        if (t.priv) endPrivate();
        if (t == tab) { tab = null; web = null; if (panel.getVisibility() != View.VISIBLE) { if (tabs.isEmpty()) showHome(); else select(tabs.get(Math.max(0, i - 1))); } }
    }

    /** Clears cookies and stored data of the sites opened in a tab, unless they are kept or open elsewhere. */
    private void forget(Tab t) {
        java.util.Set<String> open = new java.util.HashSet<String>();
        for (Tab x : tabs) if (!x.priv) { open.add(Hosts.site(Hosts.of(x.url))); for (String h : x.hosts) open.add(Hosts.site(h)); }
        if (t.url != null) t.hosts.add(Hosts.of(t.url));
        CookieManager m = CookieManager.getInstance();
        for (String h : t.hosts) {
            String site = Hosts.site(h);
            if (h.isEmpty() || open.contains(site) || app.keeps(h)) continue;
            for (String s : new String[]{h, site, "www." + site}) {
                String u = "https://" + s, all = m.getCookie(u + "/");
                android.webkit.WebStorage.getInstance().deleteOrigin(u);
                android.webkit.WebStorage.getInstance().deleteOrigin("http://" + s);
                if (all == null) continue;
                for (String c : all.split(";")) {
                    int e = c.indexOf('=');
                    String n = (e < 0 ? c : c.substring(0, e)).trim();
                    m.setCookie(u + "/", n + "=; Max-Age=0; Path=/; Secure");
                    for (String d = s; d.indexOf('.') > 0; d = d.substring(d.indexOf('.') + 1)) { m.setCookie(u + "/", n + "=; Max-Age=0; Path=/; Secure; Domain=" + d); if (d.equals(site)) break; }
                }
            }
        }
        m.flush();
    }

    private LinearLayout openPanel(String title) {
        panel.removeAllViews();
        LinearLayout c = Ui.column(this);
        int p = Ui.dp(this, 20);
        c.setPadding(p, Ui.dp(this, 12), p, p);
        if (title != null) c.addView(Ui.weight(Ui.text(this, title, 24, Ui.TEXT), 600));
        panel.addView(c);
        if (panel.getVisibility() != View.VISIBLE && !Ui.still(this)) { panel.setAlpha(0); panel.animate().alpha(1).setDuration(150); }
        panel.setVisibility(View.VISIBLE);
        panel.scrollTo(0, 0);
        return c;
    }

    private void closePanel() {
        closePanel2();
        if (home.getVisibility() != View.VISIBLE && web == null) { if (tabs.isEmpty()) showHome(); else select(tabs.get(tabs.size() - 1)); }
    }

    private void closePanel2() { panel.setVisibility(View.GONE); typing = false; }

    /** A list row: picture, name, detail, and an optional remove button. */
    private LinearLayout item(LinearLayout to, View icon, String title, String sub, View.OnClickListener open, View.OnClickListener remove) {
        LinearLayout r = Ui.row(this), t = Ui.column(this);
        r.setMinimumHeight(Ui.dp(this, 60));
        r.addView(icon, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24), 0));
        TextView a = Ui.text(this, title, 16, Ui.TEXT), b = Ui.text(this, sub, 13, Ui.MUTED);
        a.setSingleLine(); a.setEllipsize(TextUtils.TruncateAt.END);
        b.setSingleLine(); b.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        t.addView(a);
        t.addView(b);
        r.addView(t, Ui.lp(0, -2, 1));
        if (remove != null) { ImageButton x = Ui.icon(this, R.drawable.ic_close, "Remove " + title, remove); x.setImageTintList(ColorStateList.valueOf(Ui.MUTED)); r.addView(x, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48), 0)); }
        r.setBackground(Ui.press(this, 0, 12));
        r.setOnClickListener(open);
        to.addView(r);
        return r;
    }

    private ImageView glyph(int res, int color) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(color));
        return i;
    }

    /** An empty list: the owl is asleep, with one line on how to fill it. */
    private void rest(LinearLayout c, String s) {
        ImageView owl = glyph(R.drawable.ic_rest, Ui.light ? 0xFFC9CBC6 : 0xFF4A5054);
        c.addView(owl, restSize());
        Ui.enter(owl, 0);
        TextView t = Ui.text(this, s, 15, Ui.MUTED);
        t.setGravity(Gravity.CENTER);
        c.addView(t, Ui.wide(this, 16));
    }

    private LinearLayout.LayoutParams restSize() {
        LinearLayout.LayoutParams p = Ui.lp(Ui.dp(this, 104), Ui.dp(this, 104), 0);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.topMargin = Ui.dp(this, 56);
        return p;
    }

    private void takeShot(Tab t) {
        if (t == null || t.web == null || t.web.getWidth() == 0 || t.web.getVisibility() != View.VISIBLE || fullView != null) return;
        try {
            Bitmap b = Bitmap.createBitmap(360, 324, Bitmap.Config.RGB_565);
            Canvas k = new Canvas(b);
            k.drawColor(0xFFFFFFFF);
            float z = 360f / t.web.getWidth();
            k.scale(z, z);
            k.translate(-t.web.getScrollX(), -t.web.getScrollY());
            t.web.draw(k);
            t.shot = b;
        } catch (RuntimeException | OutOfMemoryError e) { /* the grid shows the site's icon instead */ }
    }

    private GridLayout.LayoutParams cell() {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        return lp;
    }

    private void showTabs() {
        if (home.getVisibility() != View.VISIBLE) takeShot(tab);
        LinearLayout c = openPanel(null);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.weight(Ui.text(this, tabs.isEmpty() ? "No open tabs" : tabs.size() == 1 ? "1 tab" : tabs.size() + " tabs", 24, Ui.TEXT), 600), Ui.lp(0, -2, 1));
        if (tabs.size() > 1 || showGroup != null) {
            TextView all = Ui.weight(Ui.text(this, showGroup == null ? "Close all" : "Close group", 15, Ui.MUTED), 500);
            all.setGravity(Gravity.CENTER);
            all.setPadding(Ui.dp(this, 12), 0, 0, 0);
            all.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                String only = showGroup;
                for (Tab t : tabs.toArray(new Tab[0])) if (only == null || only.equalsIgnoreCase(t.group)) close(t);
                showGroup = null;
                if (tabs.isEmpty()) { closePanel2(); showHome(); } else showTabs();
            } });
            head.addView(all, Ui.lp(-2, Ui.dp(this, 48), 0));
        } else head.setMinimumHeight(Ui.dp(this, 48));
        c.addView(head);
        final java.util.TreeSet<String> groups = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (Tab t : tabs) if (!t.group.isEmpty()) groups.add(t.group);
        if (showGroup != null && !groups.contains(showGroup)) showGroup = null;
        if (!groups.isEmpty()) {
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = Ui.row(this);
            chip(chips, "All", null);
            for (String x : groups) chip(chips, x, x);
            hs.addView(chips);
            c.addView(hs, Ui.wide(this, 4));
        }
        int shownTabs = 0;
        GridLayout g = new GridLayout(this);
        int cols = Math.max(2, (int) (getResources().getConfiguration().screenWidthDp / 190f)), gap = Ui.dp(this, 8);
        g.setColumnCount(cols);
        for (final Tab t : tabs.toArray(new Tab[0])) {
            if (showGroup != null && !showGroup.equalsIgnoreCase(t.group)) continue;
            shownTabs++;
            String site = t.url == null ? "" : Hosts.of(t.url).replaceFirst("^(www|m)\\.", ""), n = t.title == null || t.title.isEmpty() ? (site.isEmpty() ? "New tab" : site) : t.title;
            FrameLayout frame = new FrameLayout(this);
            LinearLayout k = Ui.column(this);
            android.graphics.drawable.GradientDrawable edge = new android.graphics.drawable.GradientDrawable();
            edge.setColor(Ui.CARD);
            edge.setCornerRadius(Ui.dp(this, 16));
            k.setBackground(edge);
            k.setClipToOutline(true);
            LinearLayout top = Ui.row(this);
            top.setPadding(Ui.dp(this, 14), 0, 0, 0);
            TextView a = Ui.weight(Ui.text(this, n, 14, Ui.TEXT), 600);
            a.setSingleLine();
            a.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(a, Ui.lp(0, -2, 1));
            ImageButton x = Ui.icon(this, R.drawable.ic_close, "Close " + n, new View.OnClickListener() { public void onClick(View v) { close(t); showTabs(); } });
            x.setImageTintList(ColorStateList.valueOf(Ui.MUTED));
            x.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int ip = Ui.dp(this, 13);
            x.setPadding(ip, ip, ip, ip);
            top.addView(x, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44), 0));
            k.addView(top);
            FrameLayout pic = new FrameLayout(this);
            pic.setBackgroundColor(Ui.FIELD);
            if (t.shot != null) {
                ImageView im = new ImageView(this);
                im.setScaleType(ImageView.ScaleType.CENTER_CROP);
                im.setImageBitmap(t.shot);
                pic.addView(im, -1, -1);
            } else pic.addView(Ui.siteIcon(this, n, site, 48), new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.CENTER));
            k.addView(pic, Ui.lp(-1, Ui.dp(this, 148), 0));
            TextView b = Ui.text(this, t.priv ? "Private, " + site : showGroup == null && !t.group.isEmpty() ? t.group + ", " + site : site.isEmpty() ? " " : site, 13, t.priv ? Ui.INK : Ui.MUTED);
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 12));
            k.addView(b);
            k.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closePanel2(); select(t); } });
            if (!t.priv) k.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { groupDialog(t, groups); return true; } });
            Ui.soft(k);
            Ui.enter(frame, Math.min(shownTabs, 8) * 25);
            frame.addView(k, -1, -2);
            if (t == tab) {
                android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
                ring.setStroke(Ui.dp(this, 2), Ui.ACCENT);
                ring.setCornerRadius(Ui.dp(this, 16));
                frame.setForeground(ring);
            }
            GridLayout.LayoutParams lp = cell();
            lp.setMargins(gap, gap, gap, gap);
            g.addView(frame, lp);
        }
        for (int i = shownTabs; i % cols != 0; i++) g.addView(new View(this), cell());
        LinearLayout.LayoutParams gp = Ui.wide(this, 4);
        gp.leftMargin = gp.rightMargin = -gap;
        c.addView(g, gp);
        secure();
        if (tabs.isEmpty()) rest(c, "Pages you open will wait here.");
        if (!tabs.isEmpty()) c.addView(Ui.text(this, "Touch and hold a tab to put it in a group.", 13, Ui.MUTED), Ui.wide(this, 8));
        Button2(c, showGroup == null ? "New tab" : "New tab in " + showGroup, new View.OnClickListener() { public void onClick(View v) { nextPriv = false; newPage(); } });
        c.addView(Ui.button(this, "New private tab", false, new View.OnClickListener() { public void onClick(View v) { newPrivate(); } }), Ui.wide(this, 8));
    }

    private void chip(LinearLayout to, String name, final String group) {
        boolean on = group == null ? showGroup == null : group.equalsIgnoreCase(String.valueOf(showGroup));
        TextView t = Ui.weight(Ui.text(this, name, 14, on ? Ui.ON_ACCENT : Ui.TEXT), 500);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        t.setBackground(Ui.press(this, on ? Ui.ACCENT : Ui.FIELD, 20));
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showGroup = group; showTabs(); } });
        LinearLayout.LayoutParams p = Ui.lp(-2, Ui.dp(this, 40), 0);
        p.rightMargin = Ui.dp(this, 8);
        to.addView(Ui.soft(t), p);
    }

    private void groupDialog(final Tab t, java.util.Set<String> groups) {
        final List<String> l = new ArrayList<String>(groups);
        l.add("New group");
        if (!t.group.isEmpty()) l.add("Remove from group");
        new Ui.Ask(this).setTitle("Move tab to").setItems(l.toArray(new String[0]), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) {
            String x = l.get(i);
            if (i == l.size() - (t.group.isEmpty() ? 1 : 2)) Ui.ask(MainActivity.this, "New group", "Group name", "", "Create", new Ui.Text() { public void got(String s) { t.group = s.replaceAll("[\\t\\n]", " "); remember(); showTabs(); } });
            else { t.group = x.equals("Remove from group") && i == l.size() - 1 ? "" : x; remember(); showTabs(); }
        } }).show();
    }

    private void Button2(LinearLayout c, String s, View.OnClickListener l) { c.addView(Ui.button(this, s, true, l), Ui.wide(this, 16)); }

    private void newPage() { closePanel2(); showHome(); address.requestFocus(); keyboard(true); }

    private void showHistory() { showHistory(app.db.find("", 200)); }

    private void showHistory(List<String[]> h) {
        LinearLayout c = openPanel(null), top = Ui.row(this);
        top.addView(Ui.weight(Ui.text(this, "History", 24, Ui.TEXT), 600), Ui.lp(0, -2, 1));
        if (!h.isEmpty()) {
            TextView all = Ui.weight(Ui.text(this, "Clear all", 15, Ui.INK), 500);
            all.setGravity(Gravity.CENTER);
            all.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
            all.setBackground(Ui.press(this, 0, 12));
            all.setContentDescription("Clear all history");
            all.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { clearHistory(); } });
            top.addView(all, Ui.lp(-2, Ui.dp(this, 48), 0));
        }
        c.addView(top, Ui.lp(-1, Ui.dp(this, 48), 0));
        if (h.isEmpty()) rest(c, "Pages you open will be listed here.");
        for (final String[] x : h) {
            String host = Hosts.of(x[1]), n = x[0].isEmpty() ? host : x[0];
            item(c, Ui.siteIcon(this, n, host, 24), n, x[1].replaceFirst("^https?://(www\\.)?", ""), new View.OnClickListener() { public void onClick(View v) { closePanel2(); go(x[1]); } },
                    new View.OnClickListener() { public void onClick(View v) { app.db.remove(x[1]); ((View) v.getParent()).setVisibility(View.GONE); } });
        }
    }

    private void clearHistory() {
        new Ui.Ask(this).setTitle("Clear all history?")
                .setMessage("Every page in this list is removed, and so is the \u201cPick up where you left off\u201d card. You stay signed in to sites. Your bookmarks and Watch later list stay.")
                .setNegativeButton("Cancel", null).setPositiveButton("Clear all", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            app.db.remove(null);
            app.forgetWatching();
            showHistory(new ArrayList<String[]>());
            tell("History cleared", null);
        } }).show();
    }

    private void suggest(String q) {
        if (!typing) return;
        LinearLayout c = openPanel(null);
        if (!q.isEmpty() && Ui.url(q) == null) {
            final String s = q;
            item(c, glyph(R.drawable.ic_search, Ui.MUTED), q, "Search " + App.SEARCH[app.prefs().getInt("search", 0)][0], new View.OnClickListener() { public void onClick(View v) { go(app.searchUrl(s)); } }, null);
        }
        java.util.Set<String> seen = new java.util.HashSet<String>();
        List<String[]> l = new ArrayList<String[]>();
        for (String[] s : app.sites()) if ((s[0] + s[1]).toLowerCase().contains(q.toLowerCase())) l.add(s);
        l.addAll(app.db.findMarks(q));
        l.addAll(app.db.find(q, 12));
        for (final String[] x : l) if (seen.add(x[1])) {
            String host = Hosts.of(x[1]), n = x[0].isEmpty() ? host : x[0];
            item(c, Ui.siteIcon(this, n, host, 24), n, x[1].replaceFirst("^https?://(www\\.)?", ""), new View.OnClickListener() { public void onClick(View v) { go(x[1]); } }, null);
        }
    }

    // ---------------------------------------------------------------- bottom sheet

    private void openSheet(View content) {
        closeSheet();
        sheet = new FrameLayout(this);
        View shade = new View(this);
        shade.setBackgroundColor(0x99080A0C);
        shade.setContentDescription("Close");
        shade.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeSheet(); } });
        sheet.addView(shade, -1, -1);
        ScrollView s = new ScrollView(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Ui.CARD);
        float r = Ui.dp(this, 24);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        s.setBackground(g);
        s.setClipToOutline(true);
        s.setClickable(true);
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 20));
        View grip = new View(this);
        grip.setBackground(Ui.box(this, Ui.LINE, 2));
        LinearLayout.LayoutParams gp = Ui.lp(Ui.dp(this, 36), Ui.dp(this, 4), 0);
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.bottomMargin = Ui.dp(this, 12);
        c.addView(grip, gp);
        c.addView(content);
        s.addView(c);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        sp.topMargin = Ui.dp(this, 40);
        sheet.addView(s, sp);
        root.addView(sheet, -1, -1);
        shade.setAlpha(0);
        shade.animate().alpha(1).setDuration(180);
        s.setTranslationY(Ui.dp(this, 120));
        s.setAlpha(0);
        s.animate().translationY(0).alpha(1).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
    }

    private boolean closeSheet() {
        if (sheet == null) return false;
        final FrameLayout s = sheet;
        sheet = null;
        if (Ui.still(this)) { root.removeView(s); return true; }
        s.getChildAt(1).animate().translationY(Ui.dp(this, 120)).alpha(0).setDuration(140);
        s.getChildAt(0).animate().alpha(0).setDuration(140).withEndAction(new Runnable() { public void run() { root.removeView(s); } });
        s.getChildAt(0).setOnClickListener(null);
        s.getChildAt(0).setClickable(false);
        return true;
    }

    private LinearLayout sheetHead(String a, String b) {
        LinearLayout t = Ui.column(this);
        TextView x = Ui.weight(Ui.text(this, a, 18, Ui.TEXT), 600);
        x.setMaxLines(2);
        x.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(x);
        t.addView(Ui.text(this, b, 14, Ui.MUTED));
        return t;
    }

    private void sheetRow(LinearLayout to, int icon, String name, String value, final Runnable act) {
        LinearLayout r = Ui.row(this);
        r.setBackground(Ui.press(this, 0, 12));
        r.addView(glyph(icon, Ui.MUTED), Ui.lp(Ui.dp(this, 22), Ui.dp(this, 22), 0));
        TextView n = Ui.text(this, name, 16, Ui.TEXT);
        n.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 8), 0);
        r.addView(n, Ui.lp(0, -2, 1));
        if (value != null) r.addView(Ui.text(this, value, 15, Ui.MUTED));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeSheet(); act.run(); } });
        to.addView(r, Ui.lp(-1, Ui.dp(this, 52), 0));
    }

    private void quick(LinearLayout to, int icon, String name, final Runnable act) {
        LinearLayout q = Ui.column(this);
        q.setGravity(Gravity.CENTER);
        q.setBackground(Ui.press(this, Ui.FIELD, 16));
        q.addView(glyph(icon, Ui.TEXT), Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24), 0));
        TextView t = Ui.weight(Ui.text(this, name, 13, Ui.TEXT), 500);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine();
        // four equal buttons, 10 apart, inside 20 of padding on each side
        Ui.fit(t, (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 70)) / 4 - Ui.dp(this, 8), false);
        q.addView(t, Ui.wide(this, 8));
        q.setContentDescription(name);
        q.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeSheet(); act.run(); } });
        LinearLayout.LayoutParams p = Ui.lp(0, Ui.dp(this, 80), 1);
        if (to.getChildCount() > 0) p.leftMargin = Ui.dp(this, 10);
        to.addView(Ui.soft(q), p);
    }

    private void keyboard(boolean show) {
        InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (show) m.showSoftInput(address, 0); else m.hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    // ---------------------------------------------------------------- layout

    private void build() {
        themeUsed = Ui.look(this);
        wallShown = null;
        firstHome = true;
        Ui.bars(this, Ui.CARD);
        sheet = null;
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        root.setFocusableInTouchMode(true);      // so the address bar does not take focus by itself
        bars = Ui.column(this);
        root.addView(bars, -1, -1);

        // address bar: protection, site, reload
        LinearLayout t = Ui.row(this);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        pill = Ui.row(this);
        pill.setBackground(Ui.box(this, Ui.light ? Ui.CARD : Ui.FIELD, 24));
        mark = glyph(R.drawable.ic_mark, Ui.MARK);
        LinearLayout.LayoutParams mp = Ui.lp(Ui.dp(this, 28), Ui.dp(this, 28), 0);
        mp.leftMargin = Ui.dp(this, 12);
        pill.addView(mark, mp);
        shield = Ui.weight(Ui.text(this, "", 15, Ui.INK), 600);
        shield.setGravity(Gravity.CENTER);
        shield.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 10), 0);
        shield.setCompoundDrawablePadding(Ui.dp(this, 4));
        shield.setBackground(Ui.press(this, 0, 24));
        shield.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { siteDialog(); } });
        pill.addView(shield, Ui.lp(-2, -1, 0));
        address = new EditText(this);
        address.setSingleLine();
        address.setHint("Search or enter a site");
        address.setHintTextColor(Ui.MUTED);
        address.setTextColor(Ui.TEXT);
        address.setTextSize(16);
        address.setTypeface(Ui.face(400));
        address.setSelectAllOnFocus(true);
        address.setBackground(null);
        address.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 4), 0);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
                String s = v.getText().toString().trim();
                if (s.isEmpty()) return true;
                final String u = Ui.url(s);
                go(u != null ? u : app.searchUrl(s));
                if (u != null && tab != null && !s.regionMatches(true, 0, "http", 0, 4) && plain("http" + u.substring(5)) && !app.engine.threat(Hosts.of(u))) fallback(tab, "http" + u.substring(5));
                return true;
            }
        });
        address.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) {
            if (f) {
                boolean page = home.getVisibility() != View.VISIBLE && web != null && web.getUrl() != null;
                address.setText(page ? web.getUrl() : "");
                address.selectAll();
                typing = true;
                suggest("");
            } else {
                if (typing) closePanel();
                showAddress();
            }
            topBar();
        } });
        address.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { if (typing && address.hasFocus()) suggest(e.toString().trim()); }
        });
        pill.addView(address, Ui.lp(0, -1, 1));
        reload = Ui.icon(this, R.drawable.ic_reload, "Reload", new View.OnClickListener() { public void onClick(View v) { if (web != null) { if (progress.getVisibility() == View.VISIBLE) web.stopLoading(); else web.reload(); } } });
        pill.addView(reload, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48), 0));
        clear = Ui.icon(this, R.drawable.ic_close, "Clear", new View.OnClickListener() { public void onClick(View v) { address.setText(""); } });
        pill.addView(clear, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48), 0));
        mic = Ui.icon(this, R.drawable.ic_mic, "Search by voice", new View.OnClickListener() { public void onClick(View v) { speak(); } });
        mic.setImageTintList(ColorStateList.valueOf(Ui.MUTED));
        pill.addView(mic, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48), 0));
        t.addView(pill, Ui.lp(0, Ui.dp(this, 48), 1));
        cancel = Ui.weight(Ui.text(this, "Cancel", 16, Ui.TEXT), 500);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 4), 0);
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { keyboard(false); address.clearFocus(); } });
        t.addView(cancel, Ui.lp(-2, Ui.dp(this, 48), 0));
        bars.addView(t);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(0));
        progress.setProgress(100);      // one whole line while a page loads: a growing one looks like stutter
        progress.setVisibility(View.INVISIBLE);
        bars.addView(progress, Ui.lp(-1, Ui.dp(this, 2), 0));

        holder = new FrameLayout(this);
        bars.addView(holder, Ui.lp(-1, 0, 1));
        home = new Perch(this);
        home.setBackgroundColor(Ui.BG);
        home.setFillViewport(true);
        home.setDefaultFocusHighlightEnabled(false);      // it would tint the whole page after a key press
        holder.addView(home, -1, -1);
        panel = new ScrollView(this);
        panel.setBackgroundColor(Ui.BG);
        panel.setClickable(true);
        panel.setVisibility(View.GONE);
        holder.addView(panel, -1, -1);

        findBar = Ui.row(this);
        findBar.setBackgroundColor(Ui.CARD);
        findBar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 4), 0);
        findText = new EditText(this);
        findText.setSingleLine();
        findText.setHint("Find on page");
        findText.setTextSize(15);
        findText.setTextColor(Ui.TEXT);
        findText.setHintTextColor(Ui.MUTED);
        findText.setTypeface(Ui.face(400));
        findText.setBackground(null);
        findText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { if (web != null) web.findAllAsync(e.toString()); }
        });
        findBar.addView(findText, Ui.lp(0, Ui.dp(this, 48), 1));
        findCount = Ui.text(this, "", 13, Ui.MUTED);
        findBar.addView(findCount);
        int bs = Ui.dp(this, 48);
        findBar.addView(Ui.icon(this, R.drawable.ic_up, "Previous match", new View.OnClickListener() { public void onClick(View v) { if (web != null) web.findNext(false); } }), Ui.lp(bs, bs, 0));
        findBar.addView(Ui.icon(this, R.drawable.ic_down, "Next match", new View.OnClickListener() { public void onClick(View v) { if (web != null) web.findNext(true); } }), Ui.lp(bs, bs, 0));
        findBar.addView(Ui.icon(this, R.drawable.ic_close, "Close find", new View.OnClickListener() { public void onClick(View v) { closeFind(); } }), Ui.lp(bs, bs, 0));
        findBar.setVisibility(View.GONE);
        bars.addView(findBar);

        video = new VideoBar(this, new VideoBar.Host() {
            public int mode() { return tab == null || home.getVisibility() == View.VISIBLE ? 2 : app.skipMode(Hosts.site(tab.top)); }
            public void setMode(int m) { skipMode(m); if (m == 2) tell("Video controls hidden on this site. Turn them back on from the menu.", null); }
            public boolean ownSkip(boolean learned) {
                if (tab == null) return false;
                String site = Hosts.site(tab.top);
                Set<String> s = app.set("ownskip");
                if (s.contains(site)) return true;
                if (learned && !tab.priv) { s.add(site); app.prefs().edit().putStringSet("ownskip", s).apply(); }
                return false;
            }
            public void exitFull() { leaveFull(); }
            public void pip() { MainActivity.this.pip(); }
            public void sleep() { sleepMenu(); }
            public String title() { return tab == null || tab.title == null ? "" : tab.title; }
            public void refused() { String m = "This player refuses skipping"; if (fullView != null) Toast.makeText(MainActivity.this, m, Toast.LENGTH_SHORT).show(); else tell(m, null); }
        });
        bars.addView(video.strip);

        notice = Ui.row(this);
        notice.setBackgroundColor(Ui.LINE);
        notice.setMinimumHeight(Ui.dp(this, 52));
        notice.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 4), 0);
        notice.setVisibility(View.GONE);
        noticeText = Ui.text(this, "", 14, Ui.TEXT);
        noticeText.setMaxLines(4);
        noticeText.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        noticeText.setEllipsize(TextUtils.TruncateAt.END);
        notice.addView(noticeText, Ui.lp(0, -2, 1));
        noticeAction = Ui.weight(Ui.text(this, "Open", 15, Ui.INK), 600);
        noticeAction.setGravity(Gravity.CENTER);
        noticeAction.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        noticeAction.setBackground(Ui.press(this, 0, 8));
        notice.addView(noticeAction, Ui.lp(-2, Ui.dp(this, 48), 0));
        bars.addView(notice);

        bottom = Ui.row(this);
        bottom.setBackgroundColor(Ui.CARD);
        nav(R.drawable.ic_back, "Back", new View.OnClickListener() { public void onClick(View v) { onBackPressed(); } });
        nav(R.drawable.ic_forward, "Forward", new View.OnClickListener() { public void onClick(View v) { if (web != null && web.canGoForward()) { showWeb(); web.goForward(); } } });
        nav(R.drawable.ic_home, "Home", new View.OnClickListener() { public void onClick(View v) { nextPriv = false; showHome(); } });
        FrameLayout tf = new FrameLayout(this);
        tabCount = Ui.weight(Ui.text(this, "" + tabs.size(), 12, Ui.TEXT), 600);
        tabCount.setGravity(Gravity.CENTER);
        tabCount.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setStroke(Ui.dp(this, 2), Ui.TEXT);
        g.setCornerRadius(Ui.dp(this, 6));
        tabCount.setBackground(g);
        tf.addView(tabCount, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24), Gravity.CENTER));
        tf.setBackground(Ui.press(this, 0, 24));
        tf.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { address.clearFocus(); keyboard(false); if (panel.getVisibility() == View.VISIBLE && !typing) closePanel(); else showTabs(); } });
        bottom.addView(tf, Ui.lp(0, Ui.dp(this, 52), 1));
        nav(R.drawable.ic_more, "Menu", new View.OnClickListener() { public void onClick(View v) { address.clearFocus(); keyboard(false); menu(); } });
        bars.addView(bottom);
        View line = Ui.rule(this);
        bars.addView(line, bars.indexOfChild(bottom), new LinearLayout.LayoutParams(-1, 1));
        root.addView(video.over, -1, -1);
        setContentView(root);
        count();
        topBar();
        root.post(pulse);
    }

    private final Runnable pulse = new Runnable() { public void run() { video.update(); watching(); sleeping(); root.postDelayed(this, 500); } };

    /** Which parts of the address bar show: on a page, on Home, or while typing. */
    private void topBar() {
        boolean f = address.hasFocus(), h = home.getVisibility() == View.VISIBLE;
        mark.setVisibility(h && !f ? View.VISIBLE : View.GONE);
        shield.setVisibility(!h && !f ? View.VISIBLE : View.GONE);
        reload.setVisibility(!h && !f ? View.VISIBLE : View.GONE);
        clear.setVisibility(f ? View.VISIBLE : View.GONE);
        mic.setVisibility(h && !f ? View.VISIBLE : View.GONE);
        cancel.setVisibility(f ? View.VISIBLE : View.GONE);
        boolean p = h ? nextPriv : tab != null && tab.priv;
        mark.setImageResource(p ? R.drawable.ic_private : R.drawable.ic_mark);
        address.setHint(p && h ? "Search or enter a site privately" : "Search or enter a site");
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Ui.light ? Ui.CARD : Ui.FIELD);
        g.setCornerRadius(Ui.dp(this, 24));
        if (p) g.setStroke(Ui.dp(this, 2), Ui.INK);
        pill.setBackground(g);
        address.setGravity(Gravity.CENTER_VERTICAL | (h || f ? Gravity.START : Gravity.CENTER_HORIZONTAL));
        address.setPadding(Ui.dp(this, f ? 18 : 10), 0, Ui.dp(this, 4), 0);
    }

    /** While not typing, a page shows just its site name. */
    private void showAddress() {
        if (address.hasFocus()) return;
        String u = tab == null ? null : tab.url;
        address.setText(home.getVisibility() == View.VISIBLE || u == null ? "" : Hosts.of(u).replaceFirst("^(www|m)\\.", ""));
    }

    /** Remembers the video being watched, so Home can offer to continue it. */
    private void watching() {
        Tab t = tab;
        if (t == null || t.priv || !video.active() || home.getVisibility() == View.VISIBLE) return;
        if (t.resumeAt > 0 && Math.abs(video.end - t.resumeEnd) < 4) {
            final float to = t.resumeAt;
            t.resumeAt = 0;
            if (to - video.pos > 15) tell("You stopped at " + VideoBar.clock(to), "Resume", new View.OnClickListener() { public void onClick(View v) { video.send("t" + to); } });
            lastNote = System.currentTimeMillis();
        }
        long now = System.currentTimeMillis();
        if (!video.playing() || video.isLive() || video.end - video.start < 180 || now - lastNote < 5000 || !app.prefs().getBoolean("history", true) || t.url == null) return;
        if (t.resumeAt == 0 && video.pos < 30) return;        // not until it is really being watched
        boolean same = t.url.equals(app.prefs().getString("w.url", ""));
        lastNote = now;
        app.db.watched(t.url, t.title, video.end - video.pos < 45 ? video.end : video.pos, video.end);
        if (video.end - video.pos < 45) { if (same) { app.prefs().edit().remove("w.url").apply(); app.still().delete(); } return; }
        app.prefs().edit().putString("w.url", t.url).putString("w.title", t.title == null || t.title.isEmpty() ? Hosts.of(t.url) : t.title).putFloat("w.pos", video.pos).putFloat("w.end", video.end).apply();
        if (!same) { app.still().delete(); lastStill = 0; }
        if (now - lastStill > 45000) still();
    }

    // ---------------------------------------------------------------- sleep timer

    private long sleepAt;                    // elapsed time at which to pause, 0 = off
    private boolean sleepEnd;                // pause when this video ends
    private float sleptPos, sleptLen;

    private String sleepText() {
        if (sleepEnd) return "End of video";
        if (sleepAt == 0) return "Off";
        return Math.max(1, Math.round((sleepAt - android.os.SystemClock.elapsedRealtime()) / 60000f)) + " min left";
    }

    private void sleepMenu() {
        final int[] min = {0, 15, 30, 45, 60, 90, -1};
        new Ui.Ask(this).setTitle(sleepAt == 0 && !sleepEnd ? "Pause the video after" : "Sleep timer: " + sleepText()).setItems(new String[]{"Off", "15 minutes", "30 minutes", "45 minutes", "1 hour", "1 hour 30 minutes", "End of this video"}, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) {
                sleepEnd = min[i] < 0;
                sleepAt = min[i] > 0 ? android.os.SystemClock.elapsedRealtime() + min[i] * 60000L : 0;
                sleptPos = sleptLen = 0;
                String s = i == 0 ? "Sleep timer is off" : sleepEnd ? "The video will pause at its end" : "The video will pause in " + min[i] + " minutes";
                if (fullView != null) Toast.makeText(MainActivity.this, s, Toast.LENGTH_SHORT).show(); else tell(s, null);
            } }).show();
    }

    private void sleeping() {
        if (sleepAt == 0 && !sleepEnd) return;
        boolean now = sleepAt > 0 && android.os.SystemClock.elapsedRealtime() >= sleepAt;
        if (sleepEnd && video.playing() && !video.isLive()) {
            now = video.end - video.pos < 1.5f || sleptLen > 0 && sleptLen - sleptPos < 8 && (video.pos < sleptPos - 5 || Math.abs(video.end - sleptLen) > 4);      // or the next one has started
            sleptPos = video.pos;
            sleptLen = video.end;
        }
        if (!now) return;
        sleepAt = 0;
        sleepEnd = false;
        if (!video.playing()) return;
        video.send("h");
        if (fullView != null) Toast.makeText(this, "Paused by the sleep timer", Toast.LENGTH_LONG).show(); else tell("Paused by the sleep timer", null);
    }

    // ---------------------------------------------------------------- watch later

    private void later(String u, String title) {
        if (!u.startsWith("http")) return;
        u = tidy(u);
        boolean here = tab != null && u.equals(tab.url) && video.active() && !video.isLive();
        app.db.later(u, title == null || title.isEmpty() ? Hosts.of(u).replaceFirst("^(www|m)\\.", "") : title, here ? video.pos : 0, here ? video.end : 0);
        tell("Added to Watch later", "View", new View.OnClickListener() { public void onClick(View v) { showLater(); } });
    }

    private void showLater() {
        LinearLayout c = openPanel("Watch later");
        List<String[]> l = app.db.laters();
        if (l.isEmpty()) rest(c, "Open a video, then choose Add to Watch later in the menu. You can also touch and hold any link.");
        for (final String[] x : l) {
            final float pos = Float.parseFloat(x[2]), len = Float.parseFloat(x[3]);
            String host = Hosts.of(x[1]).replaceFirst("^(www|m)\\.", ""), left = len <= 0 ? "" : pos >= len - 1 ? "Watched, " : pos < 30 ? "" : Math.max(1, Math.round((len - pos) / 60)) + " min left, ";
            item(c, Ui.siteIcon(this, x[0], Hosts.of(x[1]), 24), x[0], left + host, new View.OnClickListener() { public void onClick(View v) {
                for (Tab t : tabs) if (!t.priv && x[1].equals(t.url)) { if (t.web == null && pos > 30 && pos < len - 1) { t.resumeAt = pos; t.resumeEnd = len; } select(t); return; }
                nextPriv = false;
                openNew(x[1]);
                if (tab != null && pos > 30 && pos < len - 1) { tab.resumeAt = pos; tab.resumeEnd = len; }
            } }, new View.OnClickListener() { public void onClick(View v) { app.db.unlater(x[1]); showLater(); } });
        }
    }

    /** Copies the picture on screen. Protected video comes out black and is skipped. */
    private void still() {
        try {
            Rect r = new Rect();
            if (fullView != null) {
                if (video.over.getVisibility() == View.VISIBLE) return;
                fullView.getGlobalVisibleRect(r);
            } else {
                float[] at4 = video.place[2] > 0 ? video.place : video.outer;
                if (at4 == null || at4[2] < .3f || web == null || panel.getVisibility() == View.VISIBLE || sheet != null) return;
                int[] at = new int[2];
                web.getLocationInWindow(at);
                float k = web.getWidth();
                r.set(at[0] + (int) (at4[0] * k), at[1] + (int) (at4[1] * k), at[0] + (int) ((at4[0] + at4[2]) * k), at[1] + (int) ((at4[1] + at4[3]) * k));
                if (!r.intersect(at[0], at[1], at[0] + web.getWidth(), at[1] + web.getHeight()) || r.height() < k * .3f) return;
            }
            lastStill = System.currentTimeMillis();
            final Bitmap b = Bitmap.createBitmap(720, Math.max(1, 720 * r.height() / Math.max(1, r.width())), Bitmap.Config.ARGB_8888);
            PixelCopy.request(getWindow(), r, b, new PixelCopy.OnPixelCopyFinishedListener() { public void onPixelCopyFinished(int res) {
                if (res != 0) return;
                long sum = 0;
                for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) { int c = b.getPixel(x * b.getWidth() / 12, y * b.getHeight() / 12); sum += (c >> 16 & 255) + (c >> 8 & 255) + (c & 255); }
                if (sum / 432 < 10) return;
                new Thread() { public void run() { App.save(b, app.still(), false); } }.start();
            } }, root.getHandler());
        } catch (RuntimeException | OutOfMemoryError e) { /* Home shows the card without a picture */ }
    }

    // ---------------------------------------------------------------- theme

    private void restyle() {
        if (fullView != null || lock != null) { restyleLater = true; return; }
        restyleLater = false;
        boolean h = home.getVisibility() == View.VISIBLE;
        root.removeCallbacks(pulse);
        root.removeCallbacks(countLater);
        root.removeCallbacks(hideNotice);
        for (Tab t : tabs) if (t.web != null) holder.removeView(t.web);
        typing = false;
        closeReader();
        Ui.theme(this);
        build();
        for (Tab t : tabs) if (t.web != null) holder.addView(t.web, 0, new FrameLayout.LayoutParams(-1, -1));
        tabsChanged();
        if (h || web == null) showHome(); else showWeb();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (!Ui.look(this).equals(themeUsed)) restyle();
        else if (home.getVisibility() == View.VISIBLE && panel.getVisibility() != View.VISIBLE) showHome();
    }

    private void closeFind() { findBar.setVisibility(View.GONE); keyboard(false); if (web != null) web.clearMatches(); }

    private void skipMode(int m) { if (tab != null) { String site = Hosts.site(tab.top); Set<String> s = app.set("ownskip"); s.remove(site); app.prefs().edit().putInt("skip:" + site, m).putStringSet("ownskip", s).apply(); video.update(); } }

    private void nav(int icon, String label, View.OnClickListener l) { bottom.addView(Ui.soft(Ui.icon(this, icon, label, l)), Ui.lp(0, Ui.dp(this, 52), 1)); }

    private void showHome() {
        closeReader();
        if (home.getVisibility() != View.VISIBLE) { takeShot(tab); editing = false; }
        boolean fresh = firstHome || home.getVisibility() != View.VISIBLE;
        firstHome = false;
        home.removeAllViews();
        panel.setVisibility(View.GONE);
        wallpaper();
        LinearLayout c = Ui.column(this);
        int p = Ui.dp(this, 20);
        c.setPadding(p, Ui.dp(this, 8), p, p);
        home.addView(c);
        continueCard(c);
        int nl = app.db.laters().size();
        if (nl > 0) {
            LinearLayout wl = Ui.card(this);
            wl.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
            sheetRow(wl, R.drawable.ic_later, "Watch later", nl == 1 ? "1 video" : nl + " videos", new Runnable() { public void run() { showLater(); } });
            c.addView(wl, Ui.wide(this, 12));
        }
        if (fresh && c.getChildCount() > 0) Ui.enter(c.getChildAt(0), 20);
        home.place(c, app, app.caught.getAndSet(0), sleepEnd ? "Pausing at the end of the video" : sleepAt > 0 ? "Pausing at " + android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(System.currentTimeMillis() + sleepAt - android.os.SystemClock.elapsedRealtime())) : null, wall);

        LinearLayout h = Ui.row(this);
        TextView yt = Ui.title(this, "Your sites");
        yt.setTextColor(onWall(Ui.TEXT)); lit(yt);
        h.addView(yt, Ui.lp(0, -2, 1));
        TextView ed = lit(Ui.weight(Ui.text(this, editing ? "Done" : "Edit", 15, wall ? Ui.ACCENT : Ui.INK), 600));
        ed.setGravity(Gravity.CENTER);
        ed.setPadding(Ui.dp(this, 16), 0, 0, 0);
        ed.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { editing = !editing; showHome(); } });
        h.addView(ed, Ui.lp(-2, Ui.dp(this, 48), 0));
        c.addView(h, Ui.wide(this, 12));
        if (editing) {
            TextView tip = lit(Ui.text(this, "Hold and drag to move. Tap to rename or change the address.", 14, onWall(Ui.MUTED)));
            LinearLayout.LayoutParams tp = Ui.wide(this, 0);
            tp.bottomMargin = Ui.dp(this, 4);
            c.addView(tip, tp);
        }
        final GridLayout g = new GridLayout(this);
        final int cols = Math.max(4, (int) (getResources().getConfiguration().screenWidthDp / 100f));
        g.setColumnCount(cols);
        List<String[]> sites = app.sites();
        int n = sites.size() + 1, tileW = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 24)) / cols - Ui.dp(this, 6);
        for (int i = 0; i < n || i % cols != 0; i++) {
            if (i >= n) { g.addView(new android.widget.Space(this), cell()); continue; }
            final String[] s = i < sites.size() ? sites.get(i) : null;
            final LinearLayout tile = Ui.column(this);
            tile.setTag(s);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setBackground(Ui.press(this, 0, 16));
            tile.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 10));
            FrameLayout f = new FrameLayout(this);
            int z = Ui.dp(this, 60);
            if (s != null) f.addView(Ui.siteIcon(this, s[0], Hosts.of(s[1]), 60), new FrameLayout.LayoutParams(z, z));
            else {
                android.graphics.drawable.GradientDrawable b = new android.graphics.drawable.GradientDrawable();
                b.setColor(Ui.CARD);
                b.setStroke(Ui.dp(this, 1), Ui.LINE);
                b.setCornerRadius(Ui.dp(this, 18));
                f.setBackground(b);
                f.addView(glyph(R.drawable.ic_plus, Ui.INK), new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24), Gravity.CENTER));
            }
            if (s != null && editing) {
                ImageView x = glyph(R.drawable.ic_close, Ui.BG);
                x.setBackground(Ui.box(this, Ui.TEXT, 14));
                int q = Ui.dp(this, 6);
                x.setPadding(q, q, q, q);
                x.setContentDescription("Remove " + s[0]);
                x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { removeSite(s); } });
                f.addView(x, new FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28), Gravity.TOP | Gravity.END));
            }
            tile.addView(f, Ui.lp(z, z, 0));
            TextView t = lit(Ui.text(this, s == null ? "Add site" : s[0], 13, onWall(Ui.TEXT)));
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);      // room for letters that lean out of their box
            Ui.fit(t, tileW - Ui.dp(this, 12), true);
            tile.addView(t, Ui.wide(this, 8));
            tile.setContentDescription(s == null ? "Add site" : editing ? "Change " + s[0] : s[0]);
            tile.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (s == null) addSite(); else if (editing) changeSite(s); else openSite(s[1]); } });
            if (s != null) tile.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {
                if (!editing) { editing = true; showHome(); return true; }
                v.startDrag(ClipData.newPlainText("", ""), new View.DragShadowBuilder(v), v, 0);
                v.setAlpha(.25f);
                v.setPressed(false);
                return true;
            } });
            Ui.soft(tile);
            if (fresh) Ui.enter(tile, 60 + i * 22);
            g.addView(tile, cell());
        }
        if (editing) g.setOnDragListener(new View.OnDragListener() { public boolean onDrag(View v, android.view.DragEvent e) {
            if (!(e.getLocalState() instanceof View)) return false;
            final View d = (View) e.getLocalState();
            if (d.getParent() != g) return false;
            if (e.getAction() == android.view.DragEvent.ACTION_DRAG_LOCATION) {
                int sitesN = 0;
                for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i).getTag() != null) sitesN++;
                final int col = Math.max(0, Math.min(cols - 1, (int) (e.getX() * cols / g.getWidth()))), rowH = Math.max(1, d.getHeight());
                final int to = Math.max(0, Math.min(sitesN - 1, (int) (e.getY() / rowH) * cols + col));
                if (to != g.indexOfChild(d)) g.post(new Runnable() { public void run() {
                    if (d.getParent() != g || g.indexOfChild(d) == to) return;
                    android.transition.TransitionManager.beginDelayedTransition(g, new android.transition.ChangeBounds().setDuration(160));
                    g.removeView(d);
                    g.addView(d, to, cell());
                } });
            } else if (e.getAction() == android.view.DragEvent.ACTION_DRAG_ENDED) g.post(new Runnable() { public void run() {
                List<String[]> l = new ArrayList<String[]>();
                for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i).getTag() instanceof String[]) l.add((String[]) g.getChildAt(i).getTag());
                if (l.size() == app.sites().size()) app.saveSites(l);
                showHome();
            } });
            return true;
        } });
        LinearLayout.LayoutParams gp = Ui.wide(this, 0);
        gp.leftMargin = gp.rightMargin = -Ui.dp(this, 8);
        c.addView(g, gp);

        c.addView(Ui.rule(this), new LinearLayout.LayoutParams(-1, 1));
        if (System.currentTimeMillis() - app.prefs().getLong("first", Long.MAX_VALUE) > 14 * 86400000L && !app.prefs().getBoolean("asked", false)) {
            LinearLayout k = Ui.card(this);
            k.addView(Ui.title(this, "Enjoying Quiet Owl?"));
            k.addView(Ui.text(this, "See how you can help it get better. We only ask once.", 14, Ui.MUTED), Ui.wide(this, 2));
            LinearLayout r = Ui.row(this);
            r.addView(Ui.button(this, "Support us", true, new View.OnClickListener() { public void onClick(View v) { app.prefs().edit().putBoolean("asked", true).apply(); startActivity(new Intent(MainActivity.this, SupportActivity.class)); } }), Ui.lp(0, -2, 1));
            LinearLayout.LayoutParams np = Ui.lp(0, -2, 1);
            np.leftMargin = Ui.dp(this, 10);
            r.addView(Ui.button(this, "No thanks", false, new View.OnClickListener() { public void onClick(View v) { app.prefs().edit().putBoolean("asked", true).apply(); showHome(); } }), np);
            k.addView(r, Ui.wide(this, 14));
            c.addView(k, Ui.wide(this, 12));
        }
        homeRow(c, R.drawable.ic_settings, "Blocker for Chrome, Brave and Opera", BlockService.running != null ? "On" : "Off");
        // the count sits in the bottom left corner, below whatever space is left
        c.addView(new View(this), Ui.lp(-1, 0, 1));
        int w = app.week();
        LinearLayout k = Ui.row(this);
        if (wall) k.setBackground(Ui.box(this, 0x73000000, 14));
        k.setPadding(wall ? Ui.dp(this, 12) : 0, Ui.dp(this, 8), wall ? Ui.dp(this, 14) : 0, Ui.dp(this, 8));
        k.addView(glyph(R.drawable.ic_shield, onWall(Ui.MUTED)), Ui.lp(Ui.dp(this, 18), Ui.dp(this, 18), 0));
        TextView kt = Ui.text(this, w == 0 ? "Blocked ads will be counted here" : w == 1 ? "1 ad or tracker blocked this week" : String.format("%,d ads and trackers blocked this week", w), 13, onWall(Ui.MUTED));
        kt.setPadding(Ui.dp(this, 8), 0, 0, 0);
        k.addView(kt);
        LinearLayout.LayoutParams kp = Ui.lp(-2, -2, 0);
        kp.topMargin = Ui.dp(this, 16);
        kp.gravity = Gravity.START;
        c.addView(k, kp);

        home.setVisibility(View.VISIBLE);
        if (web != null) { web.setVisibility(View.INVISIBLE); web.onPause(); }
        video.reset();
        closeFind();
        notice.setVisibility(View.GONE);
        progress.setVisibility(View.INVISIBLE);
        showAddress();
        topBar();
        secure();
    }

    private boolean wall;                     // Home shows a picture
    private String wallShown;
    private int onWall(int c) { return wall ? (c == Ui.MUTED ? 0xFFDFDCD5 : 0xFFFFFFFF) : c; }

    /** Text straight on a picture gets a soft dark edge, so it reads over snow and branches too. */
    private TextView lit(TextView t) { if (wall) t.setShadowLayer(Ui.dp(this, 4), 0, Ui.dp(this, 1), 0xE6000000); return t; }

    private void newWall() { if (!Ui.look(this).equals(themeUsed)) restyle(); firstHome = true; showHome(); }

    private void wallpaper() {
        String k = Walls.key();
        if (k.equals(wallShown)) return;
        wallShown = k;
        Bitmap b = k.isEmpty() ? null : Walls.load(1);
        wall = b != null;
        if (!wall) { home.setBackgroundColor(Ui.BG); return; }
        final Bitmap pic = b;
        home.setBackground(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas c) {      // fills the space, cropped, with a veil so text stays readable
                Rect r = getBounds();
                float k = Math.max(r.width() / (float) pic.getWidth(), r.height() / (float) pic.getHeight());
                int w = (int) (r.width() / k), h = (int) (r.height() / k), x = (pic.getWidth() - w) / 2, y = (pic.getHeight() - h) / 2;
                c.drawBitmap(pic, new Rect(x, y, x + w, y + h), r, p);
                c.drawColor(0x66000000);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(android.graphics.ColorFilter f) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
        });
    }

    private void homeRow(LinearLayout c, int icon, String s, String value) {
        LinearLayout r = Ui.row(this);
        r.setMinimumHeight(Ui.dp(this, 52));
        if (wall) { r.setBackground(Ui.press(this, 0x73000000, 16)); r.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0); }
        r.addView(glyph(icon, onWall(Ui.MUTED)), Ui.lp(Ui.dp(this, 22), Ui.dp(this, 22), 0));
        TextView t = Ui.text(this, s, 15, onWall(Ui.MUTED));
        t.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        r.addView(t, Ui.lp(0, -2, 1));
        if (value != null) {
            r.addView(Ui.weight(Ui.text(this, value, 15, value.equals("On") ? (wall ? Ui.ACCENT : Ui.INK) : onWall(Ui.TEXT)), 500));
            if (!wall) r.setBackground(Ui.press(this, 0, 12));
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(MainActivity.this, BlockerActivity.class)); } });
        }
        c.addView(r, Ui.wide(this, wall ? 10 : 4));
    }

    private void continueCard(LinearLayout c) {
        final String vid = app.prefs().getString("w.url", null), last = app.prefs().getString("last", null), u = vid != null ? vid : last;
        if (u == null) return;
        final float pos = app.prefs().getFloat("w.pos", 0), end = app.prefs().getFloat("w.end", 0);
        final LinearLayout k = Ui.column(this);
        k.setBackground(Ui.press(this, Ui.CARD, 20));
        k.setClipToOutline(true);
        if (vid != null) {
            Bitmap b = app.still().exists() ? android.graphics.BitmapFactory.decodeFile(app.still().getPath()) : null;
            if (b != null) {
                ImageView im = new ImageView(this);
                im.setScaleType(ImageView.ScaleType.CENTER_CROP);
                im.setImageBitmap(b);
                k.addView(im, Ui.lp(-1, Ui.dp(this, 188), 0));
            }
            LinearLayout bar = Ui.row(this);
            bar.setBackgroundColor(Ui.LINE);
            View done = new View(this);
            done.setBackgroundColor(Ui.ACCENT);
            float part = Math.max(.01f, Math.min(1, pos / Math.max(1, end)));
            bar.addView(done, Ui.lp(0, -1, part));
            bar.addView(new View(this), Ui.lp(0, -1, 1 - part));
            k.addView(bar, Ui.lp(-1, Ui.dp(this, 4), 0));
        }
        LinearLayout r = Ui.row(this), t = Ui.column(this);
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        String host = Hosts.of(u).replaceFirst("^(www|m)\\.", "");
        TextView a = Ui.title(this, vid != null ? app.prefs().getString("w.title", host) : "Pick up where you left off");
        if (vid != null) a.setSingleLine(); else a.setMaxLines(2);
        a.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(a);
        int min = Math.max(1, Math.round((end - pos) / 60));
        TextView b = Ui.text(this, vid != null ? (min >= 60 ? min / 60 + " h " + min % 60 : "" + min) + " min left on " + host : host, 14, Ui.MUTED);
        b.setSingleLine();
        b.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(b);
        r.addView(t, Ui.lp(0, -2, 1));
        ImageView pl = glyph(R.drawable.ic_play, Ui.ON_ACCENT);
        pl.setBackground(Ui.box(this, Ui.ACCENT, 22));
        int q = Ui.dp(this, 12);
        pl.setPadding(q, q, q, q);
        r.addView(pl, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44), 0));
        ImageButton no = Ui.icon(this, R.drawable.ic_close, "Remove " + a.getText(), new View.OnClickListener() { public void onClick(View v) {
            final String title = app.prefs().getString("w.title", null);
            app.forgetWatching();
            k.setVisibility(View.GONE);
            tell("Removed from Home", "Undo", new View.OnClickListener() { public void onClick(View v) {
                android.content.SharedPreferences.Editor e = app.prefs().edit().putString("last", last);
                if (vid != null) e.putString("w.url", vid).putString("w.title", title).putFloat("w.pos", pos).putFloat("w.end", end);
                e.apply();
                if (home.getVisibility() == View.VISIBLE) showHome();
            } });
        } });
        no.setImageTintList(ColorStateList.valueOf(Ui.MUTED));
        r.addView(no, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48), 0));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12));
        k.addView(r);
        k.setContentDescription("Continue " + a.getText());
        k.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (!nextPriv) for (Tab x : tabs) if (!x.priv && u.equals(x.url)) { if (x.web == null && vid != null) { x.resumeAt = pos; x.resumeEnd = end; } select(x); return; }
            if (script == null) { openNew(u); return; }
            openNew(u);
            if (vid != null && tab != null) { tab.resumeAt = pos; tab.resumeEnd = end; }
        } });
        c.addView(k, Ui.wide(this, 4));
    }

    private void showWeb() {
        if (web == null) return;
        home.setVisibility(View.GONE);
        panel.setVisibility(View.GONE);
        if (web.getVisibility() != View.VISIBLE && !Ui.still(this)) { web.setAlpha(0); web.animate().alpha(1).setDuration(160); }
        web.setVisibility(View.VISIBLE);
        web.onResume();
        showAddress();
        topBar();
        count();
        secure();
    }

    /** A saved site that is already open in a tab is shown again rather than opened twice. */
    private void openSite(String u) {
        if (Perch.level(app) == 2) home.owl.tiltAt = android.os.SystemClock.uptimeMillis();
        if (!nextPriv) for (Tab t : tabs) if (!t.priv && Hosts.of(t.url).equals(Hosts.of(u)) && !Hosts.of(u).isEmpty()) { select(t); return; }
        openNew(u);
    }

    private void go(String u) {
        closeReader();
        typing = false;
        keyboard(false);
        address.clearFocus();
        panel.setVisibility(View.GONE);
        if (script == null) { Toast.makeText(this, "Preparing filters, try again in a moment", Toast.LENGTH_SHORT).show(); return; }
        if (web == null || nextPriv || home.getVisibility() == View.VISIBLE && tab.url != null) select(newTab());
        tab.top = Hosts.of(u);
        tab.url = u;
        showWeb();
        load(tab, u);
    }

    // ---------------------------------------------------------------- safe opening

    /** Sites the person chose to open without encryption. Forgotten when the app closes. */
    private static final java.util.Set<String> plainOk = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** Would this address be opened without encryption, and has nobody agreed to that yet? */
    private boolean plain(String u) {
        String h = Hosts.of(u);
        return u.regionMatches(true, 0, "http://", 0, 7) && app.prefs().getBoolean("https", true) && !Hosts.local(h) && !plainOk.contains(h) && !app.engine.isOff(h);
    }

    /** The address to really open: without tracking codes, and encrypted where possible. */
    private String ready(final Tab t, String u) {
        t.plainUrl = null;
        String h = Hosts.of(u);
        if (app.prefs().getBoolean("links", true) && !app.engine.isOff(h)) {
            String c = app.engine.links.clean(u);
            long now = System.currentTimeMillis();
            if (!c.equals(u) && (!c.equals(t.cleaned) || now - t.cleanedAt > 10000)) { t.cleaned = u = c; t.cleanedAt = now; }      // a site that insists on its codes gets them
        }
        if (!plain(u) || app.engine.threat(h)) return u;
        String rest = u.substring(7), auth = rest.split("[/?#]", 2)[0];
        if (auth.endsWith(":80")) rest = auth.substring(0, auth.length() - 3) + rest.substring(auth.length());
        else if (auth.matches(".*:\\d+")) return u;
        if (h.equals(t.triedHost) && System.currentTimeMillis() - t.triedAt < 10000) return u;      // the site keeps sending us back
        t.triedHost = h;
        t.triedAt = System.currentTimeMillis();
        fallback(t, u);
        return "https://" + rest;
    }

    /** If the secure address does not work, or does not answer in time, ask about this one. */
    private void fallback(final Tab t, final String u) {
        t.plainUrl = u;
        root.postDelayed(new Runnable() { public void run() { if (t.plainUrl == u) fell(t); } }, 10000);
    }

    private boolean fell(final Tab t) {
        final String u = t.plainUrl;
        if (u == null) return false;
        t.plainUrl = null;
        root.post(new Runnable() { public void run() { if (t.web != null) { t.web.stopLoading(); t.web.loadUrl(u); } } });
        return true;
    }

    private void load(Tab t, String u) { t.triedHost = ""; t.web.loadUrl(ready(t, u)); }

    /** The well-known site this one seems to copy, unless the person said it is fine. */
    private String fake(String h) { return !app.guard() || app.engine.isOff(h) || app.set("lookok").contains(Hosts.site(h)) ? null : Lookalike.of(h); }

    private boolean risky(String h) { return app.engine.threat(h) || fake(h) != null; }

    private WebResourceResponse warn(Tab t, String u, int kind, String real) {
        t.warnReal = real;
        t.warnToken = Long.toHexString(new SecureRandom().nextLong());
        t.warnUrl = u;
        Map<String, String> h = new HashMap<String, String>();
        h.put("Cache-Control", "no-store");
        h.put("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'");
        try { return new WebResourceResponse("text/html", "utf-8", 200, "OK", h, new ByteArrayInputStream(Warning.html(kind, Hosts.of(u), real, t.warnToken, Ui.light).getBytes("UTF-8"))); }
        catch (java.io.UnsupportedEncodingException e) { throw new RuntimeException(e); }
    }

    /** The two links on a warning page. */
    private void answered(final Tab t, String link) {
        String u = t.warnUrl;
        if (u == null || !link.endsWith("/" + t.warnToken)) return;
        t.warnUrl = t.warnToken = null;
        if (link.startsWith("quietowl:open/")) {
            String h = Hosts.of(u).replaceFirst("^www\\.", "");
            if (app.engine.threat(Hosts.of(u))) Engine.accepted.add(h);
            else if (fake(Hosts.of(u)) != null) { java.util.Set<String> k = app.set("lookok"); k.add(Hosts.site(h)); app.prefs().edit().putStringSet("lookok", k).apply(); }
            else if (plain(u)) { plainOk.add(h); plainOk.add("www." + h); }
            t.web.loadUrl(u);
        } else if (link.startsWith("quietowl:real/") && t.warnReal != null) load(t, "https://" + t.warnReal + "/");
        else if (t.web.canGoBack()) t.web.goBack();
        else root.post(new Runnable() { public void run() { if (tabs.contains(t)) close(t); } });
    }

    private void addSite() {
        Ui.ask(this, "Add a site", "example.com", "", "Add", new Ui.Text() { public void got(String s) {
            String u = Ui.url(s);
            if (u == null) { Toast.makeText(MainActivity.this, "Enter a web address, such as example.com", Toast.LENGTH_LONG).show(); return; }
            save(Hosts.of(u).replaceFirst("^(www|m)\\.", ""), u);
            showHome();
        } });
    }

    private void save(String name, String url) {
        List<String[]> l = app.sites();
        l.add(new String[]{name, url});
        app.saveSites(l);
    }

    private void changeSite(final String[] s) {
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), 0);
        final EditText a = new EditText(this), b = new EditText(this);
        a.setSingleLine(); a.setHint("Name"); a.setText(s[0]);
        b.setSingleLine(); b.setHint("Address"); b.setText(s[1]);
        b.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        c.addView(a);
        c.addView(b);
        new Ui.Ask(this).setTitle("Change site").setView(c).setNegativeButton("Cancel", null).setNeutralButton("Move to first", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { put(s, s, true); } })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            String u = Ui.url(b.getText().toString()), n = a.getText().toString().trim();
            if (u == null) { Toast.makeText(MainActivity.this, "Enter a web address, such as example.com", Toast.LENGTH_LONG).show(); return; }
            put(s, new String[]{n.isEmpty() ? Hosts.of(u) : n, u}, false);
        } }).show();
    }

    private void put(String[] old, String[] now, boolean first) {
        List<String[]> l = app.sites();
        for (int i = 0; i < l.size(); i++) if (Arrays.equals(l.get(i), old)) { if (first) l.add(0, l.remove(i)); else l.set(i, now); break; }
        app.saveSites(l);
        showHome();
    }

    private void removeSite(final String[] s) {
        new Ui.Ask(this).setMessage("Remove " + s[0] + " from your sites?").setNegativeButton("Keep", null).setPositiveButton("Remove", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                List<String[]> l = app.sites();
                for (int i = l.size() - 1; i >= 0; i--) if (Arrays.equals(l.get(i), s)) l.remove(i);
                app.saveSites(l);
                showHome();
            }
        }).show();
    }

    private final Runnable countLater = new Runnable() { public void run() { count(); } };

    private void count() {
        Tab t = tab;
        int n = t == null ? 0 : t.blocked.get();
        boolean off = t != null && app.engine != null && app.engine.isOff(t.top);
        int col = off ? Ui.WARN : Ui.INK;
        if (n > lastCount && System.currentTimeMillis() - lastBump > 900 && shield.getVisibility() == View.VISIBLE) { lastBump = System.currentTimeMillis(); Ui.bump(shield); }
        lastCount = n;
        shield.setText(off ? "Off" : n > 999 ? "999+" : "" + n);
        shield.setTextColor(col);
        android.graphics.drawable.Drawable d = getDrawable(R.drawable.ic_shield).mutate();
        int z = Ui.dp(this, 20);
        d.setBounds(0, 0, z, z);
        d.setTint(col);
        shield.setCompoundDrawables(d, null, null, null);
        shield.setContentDescription(off ? "Protection is off for this site" : "Protection on, " + n + " blocked on this page");
    }

    private void hit(Tab t) { t.blocked.incrementAndGet(); app.hits.incrementAndGet(); app.caught.incrementAndGet(); root.removeCallbacks(countLater); root.postDelayed(countLater, 250); }

    private final Runnable hideNotice = new Runnable() { public void run() { notice.setVisibility(View.GONE); } };

    private void tell(String s, final String openUrl) {
        tell(s, openUrl == null ? null : "Open", new View.OnClickListener() { public void onClick(View v) { nextPriv = tab != null && tab.priv && home.getVisibility() != View.VISIBLE; openNew(openUrl); } });
    }

    private void tell(String s, String action, final View.OnClickListener act) {
        noticeText.setText(s);
        noticeAction.setText(action);
        noticeAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        noticeAction.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { notice.setVisibility(View.GONE); act.onClick(v); } });
        if (notice.getVisibility() != View.VISIBLE) { notice.setVisibility(View.VISIBLE); Ui.enter(notice, 0); }
        root.removeCallbacks(hideNotice);
        root.postDelayed(hideNotice, 6000);
    }

    private void siteDialog() {
        if (tab == null || tab.top.isEmpty() || app.engine == null) return;
        final String h = tab.top;
        final boolean off = app.engine.isOff(h);
        LinearLayout c = Ui.column(this), top = Ui.row(this);
        top.addView(sheetHead(off ? "Protection is off" : "Protection is on", "for " + h.replaceFirst("^(www|m)\\.", "")), Ui.lp(0, -2, 1));
        android.widget.Switch sw = new android.widget.Switch(this);
        Ui.tint(sw);
        sw.setChecked(!off);
        sw.setContentDescription("Protection for this site");
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { closeSheet(); toggle(h, !on); } });
        top.addView(sw, Ui.lp(-2, Ui.dp(this, 48), 0));
        c.addView(top);
        if (off) c.addView(Ui.text(this, h.endsWith("sudoku-arena.net") ? "Sudoku Arena is made by us. Ads are allowed there because they give extra hints and let you keep playing after three mistakes. Turn protection on if you would rather block them." : "Ads, pop-ups and redirects are allowed here.", 15, Ui.MUTED), Ui.wide(this, 12));
        else {
            int n = tab.blocked.get(), p = tab.pops.get(), m = tab.moves.get();
            LinearLayout big = Ui.row(this);
            TextView a = Ui.weight(Ui.text(this, "" + n, 52, Ui.INK), 600);
            a.setFontFeatureSettings("tnum");
            big.addView(a);
            TextView b = Ui.text(this, "blocked on this page", 16, Ui.MUTED);
            b.setPadding(Ui.dp(this, 10), Ui.dp(this, 14), 0, 0);
            big.addView(b);
            c.addView(big, Ui.wide(this, 8));
            tally(c, "Ads and trackers", Math.max(0, n - p - m));
            tally(c, "Pop-ups", p);
            tally(c, "Forced redirects", m);
            c.addView(Ui.text(this, "Still seeing an ad? Tap it once and it stays hidden on this site.", 14, Ui.MUTED), Ui.wide(this, 12));
            c.addView(Ui.button(this, "Hide an ad", true, new View.OnClickListener() { public void onClick(View v) { closeSheet(); startPick(); } }), Ui.wide(this, 12));
            c.addView(Ui.button(this, "Report it to us", false, new View.OnClickListener() { public void onClick(View v) { closeSheet(); SupportActivity.reportAd(MainActivity.this, h); } }), Ui.wide(this, 8));
        }
        if (app.prefs().getBoolean("forget", false) && !tab.priv) {
            final String site = Hosts.site(h);
            boolean home = app.keeps(h) && !app.set("keep").contains(site);
            LinearLayout kr = Ui.row(this), kt = Ui.column(this);
            kt.addView(Ui.text(this, "Stay signed in here", 16, Ui.TEXT));
            kt.addView(Ui.text(this, home ? "Kept because it is one of your home screen sites" : "Off: this site is forgotten when you close the tab", 13, Ui.MUTED));
            kr.addView(kt, Ui.lp(0, -2, 1));
            android.widget.Switch ks = new android.widget.Switch(this);
            Ui.tint(ks);
            ks.setChecked(app.keeps(h));
            ks.setEnabled(!home);
            ks.setContentDescription("Stay signed in here");
            ks.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { java.util.Set<String> k = app.set("keep"); if (on) k.add(site); else k.remove(site); app.prefs().edit().putStringSet("keep", k).apply(); } });
            kr.addView(ks, Ui.lp(-2, Ui.dp(this, 48), 0));
            c.addView(kr, Ui.wide(this, 12));
        }
        if (web != null && web.getUrl() != null && web.getUrl().startsWith("http://") && !Hosts.local(h)) c.addView(Ui.text(this, "This site is not encrypted. Do not enter passwords or card details.", 14, Ui.WARN), Ui.wide(this, 12));
        openSheet(c);
    }

    private void tally(LinearLayout to, String s, int n) {
        LinearLayout r = Ui.row(this);
        r.setMinimumHeight(Ui.dp(this, 40));
        r.addView(Ui.text(this, s, 16, Ui.TEXT), Ui.lp(0, -2, 1));
        r.addView(Ui.weight(Ui.text(this, "" + n, 16, Ui.TEXT), 600));
        to.addView(r);
    }

    private void toggle(String host, boolean off) {
        String s = Hosts.site(host);
        app.change("off", host, off);
        app.change("off", s, off);
        tab.blocked.set(0);
        count();
        web.reload();
    }

    private void startPick() {
        picking = true;
        tell("Tap the ad you want to hide", "Cancel", new View.OnClickListener() { public void onClick(View v) { picking = false; } });
        root.removeCallbacks(hideNotice);
    }

    private void picked(String host, String sel) {
        picking = false;
        if (sel.isEmpty()) { tell("That would hide the video or most of the page. Tap a smaller part.", "Try again", new View.OnClickListener() { public void onClick(View v) { startPick(); } }); return; }
        if (sel.length() > 600 || sel.indexOf('{') >= 0 || sel.indexOf('\n') >= 0) return;
        final String k = host.toLowerCase() + "\t" + sel;
        app.change("hide", k, true);
        tell("Hidden here from now on", "Undo", new View.OnClickListener() { public void onClick(View v) { app.change("hide", k, false); if (web != null) web.reload(); } });
    }

    private void menu() {
        final boolean on = home.getVisibility() != View.VISIBLE && tab != null && web != null && web.getUrl() != null;
        LinearLayout c = Ui.column(this), q = Ui.row(this);
        if (on) {
            String t = web.getTitle();
            c.addView(sheetHead(t == null || t.isEmpty() ? tab.top : t, tab.top.replaceFirst("^(www|m)\\.", "")));
        }
        quick(q, R.drawable.ic_plus, "New tab", new Runnable() { public void run() { nextPriv = false; newPage(); } });
        quick(q, R.drawable.ic_private, "Private", new Runnable() { public void run() { newPrivate(); } });
        if (on) {
            final String[] old = app.db.markFor(web.getUrl());
            quick(q, R.drawable.ic_star, old == null ? "Bookmark" : "Saved", new Runnable() { public void run() {
                if (old != null) markDialog(Long.parseLong(old[2]), old[0], old[1], old[3]);
                else markDialog(0, web.getTitle() == null || web.getTitle().isEmpty() ? tab.top : web.getTitle(), web.getUrl(), "");
            } });
            quick(q, R.drawable.ic_share, "Share", new Runnable() { public void run() { share(web.getUrl()); } });
        } else {
            quick(q, R.drawable.ic_star, "Bookmarks", new Runnable() { public void run() { showMarks(""); } });
            quick(q, R.drawable.ic_qr, "Scan", new Runnable() { public void run() { scan(); } });
        }
        LinearLayout.LayoutParams qp = Ui.wide(this, on ? 16 : 0);
        qp.bottomMargin = Ui.dp(this, 8);
        c.addView(q, qp);
        if (on) {
            final String site = Hosts.site(tab.top);
            if (!tab.priv) sheetRow(c, R.drawable.ic_later, "Add to Watch later", null, new Runnable() { public void run() { later(web.getUrl(), web.getTitle()); } });
            if (video.active() || sleepAt > 0 || sleepEnd) sheetRow(c, R.drawable.ic_moon, "Sleep timer", sleepText(), new Runnable() { public void run() { sleepMenu(); } });
            sheetRow(c, R.drawable.ic_reader, "Reader view", null, new Runnable() { public void run() { openReader(); } });
            sheetRow(c, R.drawable.ic_search, "Find on page", null, new Runnable() { public void run() { closeReader(); findBar.setVisibility(View.VISIBLE); findText.requestFocus(); ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(findText, 0); } });
            sheetRow(c, R.drawable.ic_textsize, "Text size", app.zoom() + "%", new Runnable() { public void run() {
                View z = Ui.sizer(MainActivity.this, app, new Runnable() { public void run() {
                    for (Tab t : tabs) if (t.web != null) t.web.getSettings().setTextZoom(app.zoom());
                    if (reader != null) reader.getSettings().setTextZoom(app.zoom());
                } });
                z.setPadding(Ui.dp(MainActivity.this, 24), Ui.dp(MainActivity.this, 12), Ui.dp(MainActivity.this, 24), 0);
                new Ui.Ask(MainActivity.this).setTitle("Text size").setView(z).setPositiveButton("Done", null).show();
            } });
            sheetRow(c, R.drawable.ic_translate, "Translate", App.LANGS[app.prefs().getInt("tl", 0)], new Runnable() { public void run() { translate(); } });
            sheetRow(c, R.drawable.ic_desktop, "Desktop site", tab.desktop ? "On" : "Off", new Runnable() { public void run() { tab.desktop = !tab.desktop; agent(tab); web.reload(); } });
            if (!tab.priv) sheetRow(c, R.drawable.ic_offline, "Save offline", null, new Runnable() { public void run() { savePage(); } });
            sheetRow(c, R.drawable.ic_home, "Add to home", null, new Runnable() { public void run() {
                String n = web.getTitle();
                save(n == null || n.trim().isEmpty() ? tab.top : n.length() > 24 ? n.substring(0, 24) : n, web.getUrl());
                tell("Added to your sites", null);
            } });
            sheetRow(c, R.drawable.ic_hide, "Hide an ad", null, new Runnable() { public void run() { startPick(); } });
            sheetRow(c, R.drawable.ic_skip, "Video controls", new String[]{"Automatic", "Always", "Never"}[app.skipMode(site)], new Runnable() { public void run() {
                new Ui.Ask(MainActivity.this).setTitle("Video controls on " + site).setSingleChoiceItems(SettingsActivity.SKIP, app.skipMode(site), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { skipMode(w); d.dismiss(); }
                }).show();
            } });
            menuRule(c);
            sheetRow(c, R.drawable.ic_star, "Bookmarks", null, new Runnable() { public void run() { showMarks(""); } });
        }
        sheetRow(c, R.drawable.ic_later, "Watch later", null, new Runnable() { public void run() { showLater(); } });
        sheetRow(c, R.drawable.ic_clock, "History", null, new Runnable() { public void run() { showHistory(); } });
        sheetRow(c, R.drawable.ic_offline, "Saved pages", null, new Runnable() { public void run() { showPages(); } });
        sheetRow(c, R.drawable.ic_download, "Downloads", null, new Runnable() { public void run() {
            showDownloads();
        } });
        if (on) sheetRow(c, R.drawable.ic_qr, "Scan QR code", null, new Runnable() { public void run() { scan(); } });
        menuRule(c);
        sheetRow(c, R.drawable.ic_theme, "Theme", Ui.THEMES[app.prefs().getInt("theme", 0)], new Runnable() { public void run() {
            new Ui.Ask(MainActivity.this).setTitle("Theme").setSingleChoiceItems(Ui.THEMES, app.prefs().getInt("theme", 0), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { app.prefs().edit().putInt("theme", w).apply(); d.dismiss(); restyle(); }
            }).show();
        } });
        if (!on) sheetRow(c, R.drawable.ic_wall, "Wallpaper", Walls.name(), new Runnable() { public void run() {
            Walls.choose(MainActivity.this, new Runnable() { public void run() {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class).putExtra("photo", true));
            } }, new Runnable() { public void run() { newWall(); } });
        } });
        sheetRow(c, R.drawable.ic_shield, "Safety check", null, new Runnable() { public void run() { startActivity(new Intent(MainActivity.this, SafetyActivity.class)); } });
        sheetRow(c, R.drawable.ic_heart, "Support us", null, new Runnable() { public void run() { startActivity(new Intent(MainActivity.this, SupportActivity.class)); } });
        sheetRow(c, R.drawable.ic_settings, "Settings", null, new Runnable() { public void run() { startActivity(new Intent(MainActivity.this, SettingsActivity.class)); } });
        openSheet(c);
    }

    private void menuRule(LinearLayout c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
        lp.topMargin = lp.bottomMargin = Ui.dp(this, 8);
        c.addView(Ui.rule(this), lp);
    }

    // ---------------------------------------------------------------- bookmarks

    private void showMarks(final String folder) {
        LinearLayout c = openPanel(folder.isEmpty() ? "Bookmarks" : folder);
        List<String[]> f = folder.isEmpty() ? app.db.folders() : new ArrayList<String[]>(), l = app.db.inFolder(folder);
        if (!folder.isEmpty()) {
            LinearLayout r = Ui.row(this);
            r.addView(Ui.button(this, "All bookmarks", false, new View.OnClickListener() { public void onClick(View v) { showMarks(""); } }));
            LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0);
            p.leftMargin = Ui.dp(this, 10);
            r.addView(Ui.button(this, "Rename", false, new View.OnClickListener() { public void onClick(View v) {
                Ui.ask(MainActivity.this, "Rename folder", "Folder name", folder, "Rename", new Ui.Text() { public void got(String s) { app.db.renameFolder(folder, s); showMarks(s); } });
            } }), p);
            c.addView(r, Ui.wide(this, 8));
        }
        if (f.isEmpty() && l.isEmpty()) rest(c, "Open a page, then choose Bookmark in the menu.");
        for (final String[] x : f) item(c, glyph(R.drawable.ic_folder, Ui.INK), x[0], x[1].equals("1") ? "1 page" : x[1] + " pages", new View.OnClickListener() { public void onClick(View v) { showMarks(x[0]); } }, null);
        // bookmarks saved without a name are only their icons, side by side
        final GridLayout icons = new GridLayout(this);
        icons.setColumnCount(Math.max(4, (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 40)) / Ui.dp(this, 64)));
        for (final String[] x : l) if (x[0].isEmpty()) {
            String host = Hosts.of(x[1]);
            FrameLayout b = new FrameLayout(this);
            b.addView(Ui.siteIcon(this, host.replaceFirst("^(www|m)\\.", ""), host, 44), new FrameLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44), Gravity.CENTER));
            b.setContentDescription(host);
            b.setBackground(Ui.press(this, 0, 16));
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closePanel2(); go(x[1]); } });
            b.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { markDialog(Long.parseLong(x[2]), x[0], x[1], x[3]); return true; } });
            GridLayout.LayoutParams ip = new GridLayout.LayoutParams();
            ip.width = ip.height = Ui.dp(this, 64);
            icons.addView(b, ip);
        }
        if (icons.getChildCount() > 0) c.addView(icons, Ui.wide(this, 8));
        for (final String[] x : l) if (!x[0].isEmpty()) {
            LinearLayout r = item(c, Ui.siteIcon(this, x[0], Hosts.of(x[1]), 24), x[0], x[1].replaceFirst("^https?://(www\\.)?", ""), new View.OnClickListener() { public void onClick(View v) { closePanel2(); go(x[1]); } },
                    new View.OnClickListener() { public void onClick(View v) { app.db.unmark(Long.parseLong(x[2])); showMarks(folder); } });
            r.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { markDialog(Long.parseLong(x[2]), x[0], x[1], x[3]); return true; } });
        }
        if (!l.isEmpty()) c.addView(Ui.text(this, "Touch and hold a bookmark to change or remove it.", 13, Ui.MUTED), Ui.wide(this, 12));
    }

    private void markDialog(final long id, String title, final String url, String folder) {
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), 0);
        final EditText a = new EditText(this);
        a.setSingleLine();
        a.setHint("Name");
        a.setText(title);
        c.addView(a);
        final android.widget.CheckBox only = new android.widget.CheckBox(this);
        only.setText("Save only the icon");
        only.setTextColor(Ui.TEXT);
        only.setTextSize(15);
        only.setTypeface(Ui.face(400));
        only.setButtonTintList(ColorStateList.valueOf(Ui.INK));
        only.setMinHeight(Ui.dp(this, 48));
        only.setChecked(title.isEmpty());
        // the box and an empty name mean the same, so they follow each other; the name is kept in case it is wanted again
        final String[] was = {title.isEmpty() ? tab != null && web != null && url.equals(web.getUrl()) && web.getTitle() != null ? web.getTitle() : Hosts.of(url).replaceFirst("^(www|m)\\.", "") : title};
        only.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(android.widget.CompoundButton b, boolean x) {
            String n = a.getText().toString().trim();
            if (x && !n.isEmpty()) { was[0] = n; a.setText(""); } else if (!x && n.isEmpty()) a.setText(was[0]);
        } });
        a.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int j, int k) { }
            public void onTextChanged(CharSequence s, int i, int j, int k) { }
            public void afterTextChanged(Editable e) { boolean none = e.toString().trim().isEmpty(); if (none != only.isChecked()) { if (none || a.hasFocus()) only.setChecked(none); } }
        });
        c.addView(only);
        final android.widget.AutoCompleteTextView b = new android.widget.AutoCompleteTextView(this);
        b.setSingleLine();
        b.setHint("Folder (optional)");
        b.setText(folder);
        List<String> names = new ArrayList<String>();
        for (String[] x : app.db.folders()) names.add(x[0]);
        b.setThreshold(1);
        b.setAdapter(new android.widget.ArrayAdapter<String>(this, android.R.layout.simple_dropdown_item_1line, names));
        c.addView(b);
        if (!names.isEmpty()) c.addView(Ui.text(this, "Folders: " + TextUtils.join(", ", names), 13, Ui.MUTED));
        AlertDialog.Builder d = new Ui.Ask(this).setTitle(id == 0 ? "Add bookmark" : "Edit bookmark").setView(c).setNegativeButton("Cancel", null).setPositiveButton("Save", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                String n = a.getText().toString().trim(), f = b.getText().toString().trim();
                app.db.mark(id, url, n, f);
                if (panel.getVisibility() == View.VISIBLE) showMarks(f); else tell(f.isEmpty() ? "Bookmark saved" : "Bookmark saved in " + f, null);
            }
        });
        if (id != 0) d.setNeutralButton("Delete", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { app.db.unmark(id); if (panel.getVisibility() == View.VISIBLE) showMarks(""); else tell("Bookmark removed", null); } });
        d.show();
    }

    // ---------------------------------------------------------------- reader view

    private void openReader() {
        if (reader != null) { closeReader(); return; }
        final Tab t = tab;
        final String u = web.getUrl();
        String js;
        try { js = Engine.text(app.open("readability.js")); } catch (java.io.IOException e) { return; }
        web.evaluateJavascript("(function(){try{" + js + ";var r=new Readability(document.cloneNode(true),{charThreshold:300}).parse();return r&&r.length>300?JSON.stringify({t:r.title||'',b:r.byline||'',c:r.content,d:r.dir||''}):''}catch(e){return ''}})()", new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (t != tab || t.web == null || home.getVisibility() == View.VISIBLE || isDestroyed()) return;
                try {
                    Object o = new org.json.JSONTokener(v).nextValue();
                    if (!(o instanceof String) || ((String) o).isEmpty()) { tell("No article found on this page", null); return; }
                    org.json.JSONObject j = new org.json.JSONObject((String) o);
                    showReader(t, u, j.getString("t"), j.getString("b"), j.getString("c"), j.getString("d"));
                } catch (org.json.JSONException e) { tell("No article found on this page", null); }
            }
        });
    }

    private static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }

    /** The article is shown with scripts switched off, so nothing in it can run. */
    private void showReader(final Tab t, String u, String title, String by, String body, String dir) {
        reader = new WebView(this);
        if (t.priv) try { cast(WebViewProviderBoundaryInterface.class, factory().createWebView(reader)).setProfile(privName); } catch (Exception e) { reader.destroy(); reader = null; return; }
        reader.getSettings().setJavaScriptEnabled(false);
        reader.getSettings().setAllowFileAccess(false);
        reader.getSettings().setAllowContentAccess(false);
        reader.getSettings().setTextZoom(app.zoom());
        reader.setBackgroundColor(Ui.BG);
        reader.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String x) { if (x.startsWith("http")) { closeReader(); go(x); } return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return filter(t, r); }
        });
        String css = "body{margin:0 auto;max-width:680px;padding:20px 20px 60px;background:" + hex(Ui.BG) + ";color:" + hex(Ui.TEXT) + ";font:18px/1.65 Georgia,'Noto Serif',serif;overflow-wrap:break-word}h1{font-size:28px;line-height:1.25;margin:8px 0}h2,h3{line-height:1.3}"
                + ".by{color:" + hex(Ui.MUTED) + ";font:15px sans-serif;margin-bottom:24px}a{color:" + hex(Ui.INK) + "}img,video,svg{max-width:100%;height:auto}pre{overflow-x:auto}table{display:block;overflow-x:auto}blockquote{margin:0;padding-left:16px;border-left:2px solid " + hex(Ui.LINE) + "}figcaption{font-size:15px;color:" + hex(Ui.MUTED) + "}";
        String safe = "<!doctype html><html" + (dir.equals("rtl") ? " dir=rtl" : "") + "><head><meta charset=utf-8><meta name=viewport content='width=device-width'><meta http-equiv=Content-Security-Policy content=\"script-src 'none';frame-src 'none';object-src 'none';form-action 'none'\"><style>" + css + "</style></head><body><h1>"
                + TextUtils.htmlEncode(title) + "</h1><div class=by>" + TextUtils.htmlEncode((by.isEmpty() ? "" : by + ", ") + Hosts.of(u).replaceFirst("^www\\.", "")) + "</div>" + body + "</body></html>";
        holder.addView(reader, holder.indexOfChild(home), new FrameLayout.LayoutParams(-1, -1));
        reader.loadDataWithBaseURL(u, safe, "text/html", "utf-8", null);
        tell("Reader view", "Close", new View.OnClickListener() { public void onClick(View v) { closeReader(); } });
    }

    private void closeReader() {
        if (reader == null) return;
        WebView r = reader;
        reader = null;
        if (r.getParent() != null) ((android.view.ViewGroup) r.getParent()).removeView(r);
        r.destroy();
    }

    /** The page behind a translated copy, or null: en-m-site--name-org.translate.goog/a?b=c&_x_tr_sl=auto is en.m.site-name.org/a?b=c. */
    static String original(String s) {
        Uri u = s == null ? null : Uri.parse(s);
        if (u == null || u.getHost() == null || !u.getHost().endsWith(".translate.goog")) return null;
        String h = u.getHost().substring(0, u.getHost().length() - 15), scheme = "https", q = u.getEncodedQuery(), f = u.getEncodedFragment();
        StringBuilder b = new StringBuilder();
        boolean marked = false;
        if (q != null) for (String p : q.split("&")) {
            if (p.equals("_x_tr_sch=http")) scheme = "http";
            if (p.startsWith("_x_tr_enc=")) marked = true;
            if (!p.isEmpty() && !p.startsWith("_x_tr_")) b.append(b.length() == 0 ? "?" : "&").append(p);
        }
        if (marked && h.matches("[01]-.+")) h = h.substring(2);
        return scheme + "://" + h.replace("--", "\n").replace('-', '.').replace('\n', '-') + (u.getEncodedPath() == null ? "" : u.getEncodedPath()) + b + (f == null ? "" : "#" + f);
    }

    private void translate() {
        final String now = web.getUrl(), first = original(now), u = first == null ? now : first;
        if (Hosts.local(Hosts.of(u))) { tell("Only pages on the internet can be translated", null); return; }
        AlertDialog.Builder d = new Ui.Ask(this).setTitle("Translate this page to").setSingleChoiceItems(App.LANGS, app.prefs().getInt("tl", 0), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { d.dismiss(); app.prefs().edit().putInt("tl", w).apply(); translate(u, first != null); } })
                .setNegativeButton("Cancel", null).setPositiveButton("Translate", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { translate(u, first != null); } });
        if (first != null) d.setNeutralButton("Show original", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { go(first); } });
        d.show();
    }

    private void translate(final String u, final boolean here) {
        final Runnable go = new Runnable() { public void run() { String to = "https://translate.google.com/translate?sl=auto&tl=" + app.lang() + "&u=" + Uri.encode(u); if (here) go(to); else { nextPriv = tab.priv; openNew(to); } } };
        if (app.prefs().getBoolean("tlok", false) && !tab.priv) { go.run(); return; }
        new Ui.Ask(this).setTitle("Translate with Google?").setMessage("This page's address is sent to Google Translate, which opens a translated copy in a new tab. Pages that need you to sign in will not work.")
                .setNegativeButton("Cancel", null).setPositiveButton("Translate", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { app.prefs().edit().putBoolean("tlok", true).apply(); go.run(); } }).show();
    }

    private void speak() {
        try { startActivityForResult(new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH).putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say what to search for"), 10); }
        catch (ActivityNotFoundException e) { tell("Voice typing is not available on this phone", null); }
    }

    // ---------------------------------------------------------------- saved pages

    private void savePage() {
        final String u = web.getUrl(), n = web.getTitle() == null || web.getTitle().isEmpty() ? tab.top : web.getTitle();
        java.io.File dir = new java.io.File(getFilesDir(), "pages");
        dir.mkdirs();
        final java.io.File f = new java.io.File(dir, System.currentTimeMillis() + ".mht");
        tell("Saving page…", null);
        web.saveWebArchive(f.getPath(), false, new ValueCallback<String>() { public void onReceiveValue(String p) {
            if (p == null || !f.exists()) { tell("This page could not be saved", null); return; }
            app.db.page(u, n, f.getName());
            tell("Saved for offline reading", "View", new View.OnClickListener() { public void onClick(View v) { showPages(); } });
        } });
    }

    private void showPages() {
        LinearLayout c = openPanel("Saved pages");
        List<String[]> l = app.db.savedPages();
        if (l.isEmpty()) rest(c, "Open a page, then choose Save offline in the menu. Text and pictures are kept, videos are not.");
        for (final String[] x : l) {
            final java.io.File f = new java.io.File(new java.io.File(getFilesDir(), "pages"), x[3]);
            item(c, Ui.siteIcon(this, x[0], Hosts.of(x[1]), 24), x[0], Hosts.of(x[1]) + ", " + android.text.format.Formatter.formatShortFileSize(this, f.length()), new View.OnClickListener() { public void onClick(View v) { openPage(f, x[1]); } },
                    new View.OnClickListener() { public void onClick(View v) { f.delete(); app.db.unpage(Long.parseLong(x[2])); showPages(); } });
        }
    }

    /** Saved copies open with scripts and network off. */
    private void openPage(java.io.File f, final String url) {
        closePanel2();
        closeReader();
        reader = new WebView(this);
        reader.getSettings().setJavaScriptEnabled(false);
        reader.getSettings().setAllowFileAccess(true);
        reader.getSettings().setAllowContentAccess(false);
        reader.getSettings().setBlockNetworkLoads(true);
        reader.getSettings().setUseWideViewPort(true);
        reader.getSettings().setLoadWithOverviewMode(true);
        reader.getSettings().setBuiltInZoomControls(true);
        reader.getSettings().setDisplayZoomControls(false);
        reader.getSettings().setTextZoom(app.zoom());
        reader.setWebViewClient(new WebViewClient() { @Override public boolean shouldOverrideUrlLoading(WebView v, String x) { if (x.startsWith("http")) { closeReader(); openNew(x); } return true; } });
        holder.addView(reader, holder.indexOfChild(panel), new FrameLayout.LayoutParams(-1, -1));
        reader.loadUrl(Uri.fromFile(f).toString());
        tell("Saved copy", "Open live page", new View.OnClickListener() { public void onClick(View v) { closeReader(); openNew(url); } });
    }

    // ---------------------------------------------------------------- app lock

    private void guard() {
        secure();
        if (!app.needsUnlock()) { if (lock != null && app.unlocked) unlock(); return; }
        if (lock == null) {
            app.unlocked = false;
            closeSheet();
            if (web != null) web.onPause();
            LinearLayout c = Ui.column(this);
            c.setGravity(Gravity.CENTER);
            c.setBackgroundColor(Ui.BG);
            c.setClickable(true);
            c.addView(glyph(R.drawable.ic_mark, Ui.MARK), Ui.lp(Ui.dp(this, 88), Ui.dp(this, 88), 0));
            TextView t = Ui.title(this, "Locked");
            t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 20));
            c.addView(t);
            c.addView(Ui.button(this, "Unlock", true, new View.OnClickListener() { public void onClick(View v) { askUnlock(); } }), Ui.lp(Ui.dp(this, 200), -2, 0));
            lock = c;
            root.addView(c, -1, -1);
            bars.setVisibility(View.INVISIBLE);
        }
        if (!asking) askUnlock();
    }

    private void askUnlock() {
        Intent i = ((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).createConfirmDeviceCredentialIntent("Unlock your browser", null);
        if (i == null) { app.unlocked = true; app.prefs().edit().putBoolean("lock", false).apply(); unlock(); Toast.makeText(this, "App lock was turned off because this phone has no screen lock", Toast.LENGTH_LONG).show(); return; }
        asking = true;
        startActivityForResult(i, 11);
    }

    private void unlock() {
        if (lock == null) return;
        root.removeView(lock);
        lock = null;
        if (fullView == null) bars.setVisibility(View.VISIBLE);
        if (restyleLater) restyle();
        if (web != null && home.getVisibility() != View.VISIBLE) web.onResume();
    }

    private void scan() { startActivityForResult(new Intent(this, ScanActivity.class), 8); }

    private void scanned(final String s) {
        final String u = Ui.url(s);
        new Ui.Ask(this).setTitle(u != null ? "Open this link?" : "QR code text").setMessage(s.length() > 600 ? s.substring(0, 600) + "…" : s).setNegativeButton("Close", null)
                .setNeutralButton("Copy", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("QR code", s)); tell("Copied", null); } })
                .setPositiveButton(u != null ? "Open" : "Search", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { openNew(u != null ? u : app.searchUrl(s)); } }).show();
    }

    // ---------------------------------------------------------------- site permissions

    /** Asks the person first, then Android. The answer is kept per site unless they choose "Only this time". */
    private void permit(final Tab t, String origin, final String kind, final String[] perms, final Runnable yes, final Runnable no) {
        final String host = Hosts.of(origin.endsWith("/") ? origin : origin + "/"), key = "perm:" + host + ":" + kind;
        int saved = t.priv ? 0 : app.prefs().getInt(key, 0);
        if (t != tab || home.getVisibility() == View.VISIBLE || saved == 2 || host.isEmpty()) { no.run(); return; }
        final Runnable sys = new Runnable() { public void run() {
            List<String> need = new ArrayList<String>();
            for (String p : perms) if (checkSelfPermission(p) != android.content.pm.PackageManager.PERMISSION_GRANTED) need.add(p);
            if (need.isEmpty()) { yes.run(); return; }
            if (refusedPerm != null) refusedPerm.run();
            granted = yes;
            refusedPerm = no;
            requestPermissions(need.toArray(new String[0]), 9);
        } };
        if (saved == 1) { sys.run(); return; }
        final boolean[] done = {false};
        new Ui.Ask(this).setTitle(host + " wants to use your " + kind).setPositiveButton("Allow", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { done[0] = true; if (!t.priv) app.prefs().edit().putInt(key, 1).apply(); sys.run(); } })
                .setNeutralButton("Only this time", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { done[0] = true; sys.run(); } })
                .setNegativeButton("Block", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { done[0] = true; if (!t.priv) app.prefs().edit().putInt(key, 2).apply(); no.run(); } })
                .setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface d) { if (!done[0]) no.run(); } }).show();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (c != 9 || granted == null) return;
        boolean ok = r.length > 0;
        for (int i = 0; i < r.length; i++) if (r[i] != 0 && !p[i].endsWith("FINE_LOCATION")) ok = false;   // approximate location is enough
        Runnable a = granted, b = refusedPerm;
        granted = refusedPerm = null;
        if (ok) a.run(); else { b.run(); tell("Android did not allow it. You can change this in the app's settings.", null); }
    }

    // ---------------------------------------------------------------- small window

    private boolean inPip() { try { return (Boolean) Activity.class.getMethod("isInPictureInPictureMode").invoke(this); } catch (Exception e) { return false; } }

    private void pip() {
        if (fullView == null) return;
        try {
            video.setSmall(true);
            android.app.PictureInPictureParams p = new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16, 9)).build();
            if (!Boolean.TRUE.equals(Activity.class.getMethod("enterPictureInPictureMode", android.app.PictureInPictureParams.class).invoke(this, p))) video.setSmall(false);
        } catch (Exception e) { video.setSmall(false); Toast.makeText(this, "Small window is not available on this phone", Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onUserLeaveHint() { super.onUserLeaveHint(); if (fullView != null && video.playing()) pip(); }

    public void onPictureInPictureModeChanged(boolean on, Configuration c) { video.setSmall(on); if (!on && fullView != null) immersive(); }

    @Override protected void onStop() {
        super.onStop();
        if (web != null && !(app.prefs().getBoolean("bgplay", false) && video.playing())) web.onPause();
    }

    private String tidy(String u) { return app.engine != null && app.prefs().getBoolean("links", true) ? app.engine.links.clean(u) : u; }

    private void share(String u) { u = tidy(u); startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, u), null)); }

    private void linkMenu(final String u) {
        new Ui.Ask(this).setTitle(u.length() > 120 ? u.substring(0, 120) + "…" : u).setItems(new String[]{"Open in new tab", "Copy link", "Share link", "Add to Watch later"}, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) { nextPriv = tab != null && tab.priv; openNew(u); }
                else if (w == 1) { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Link", tidy(u))); tell("Link copied", null); }
                else if (w == 2) share(u);
                else later(u, null);
            }
        }).show();
    }

    private void download(final String u, final String agent, String disposition, String mime, long size) {
        if (!u.startsWith("http")) { tell("This page's download type is not supported", null); return; }
        if (app.engine.threat(Hosts.of(u))) {
            new Ui.Ask(this).setTitle("Dangerous download stopped").setMessage(Hosts.of(u) + " is on a list of sites reported for malware or scams.").setPositiveButton("Close", null).show();
            return;
        }
        String raw = URLUtil.guessFileName(u, disposition, mime);
        final String name = Downloads.name(raw);
        Downloads.Risk k = Downloads.check(raw, mime, u, tab == null ? "" : tab.top);
        StringBuilder m = new StringBuilder(name).append("\nfrom ").append(Hosts.of(u));
        if (size > 0) m.append("\n").append(android.text.format.Formatter.formatFileSize(this, size));
        for (String x : k.why) m.append("\n\n").append(x);
        AlertDialog.Builder ask = new Ui.Ask(this).setTitle(k.level == 2 ? "This file looks like a trick" : "Download this file?").setMessage(m);
        DialogInterface.OnClickListener yes = new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            try {
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(u));
                r.setTitle(name);      // or the lists show no name until the file is here
                String c = cookies(tab).getCookie(u);
                if (c != null) r.addRequestHeader("Cookie", c);
                r.addRequestHeader("User-Agent", agent);
                if (web != null && web.getUrl() != null && web.getUrl().startsWith("http")) r.addRequestHeader("Referer", web.getUrl());
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
                tell("Downloading " + name, "View", new View.OnClickListener() { public void onClick(View v) { showDownloads(); } });
            } catch (RuntimeException e) { tell("Could not start the download", null); }
        } };
        // for a likely trick, stopping is the main button
        if (k.level == 2) ask.setPositiveButton("Do not download", null).setNeutralButton("Download anyway", yes).show();
        else ask.setNegativeButton("Cancel", null).setPositiveButton("Download", yes).show();
    }

    // ---------------------------------------------------------------- web view

    public final class Bridge {
        private final Tab t;
        Bridge(Tab t) { this.t = t; }
        @JavascriptInterface public String cfg(String url, String host) { host = host.toLowerCase(); return app.page.config(url, host, !app.engine.isOff(t.top) && !app.engine.isOff(host), app.finger(), app.seed(t.top)); }
        @JavascriptInterface public String hide(String host, String tokens) { return app.engine.cssForTokens(host.toLowerCase(), Arrays.asList(tokens.split(" "))); }
        @JavascriptInterface public String video(String id, String s) { return t == tab ? video.report(id, s) : ""; }
        @JavascriptInterface public void frame(String s) {
            if (t != tab) return;
            try { String[] p = s.split(" "); video.outer = p.length != 4 ? null : new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])}; } catch (NumberFormatException e) { video.outer = null; }
        }
        @JavascriptInterface public boolean picking() { return picking && t == tab; }
        @JavascriptInterface public void picked(final String host, final String sel) {
            if (picking && t == tab) runOnUiThread(new Runnable() { public void run() { if (picking) MainActivity.this.picked(host, sel); } });
        }
    }

    private CookieManager cookies(Tab t) { return t != null && t.priv ? priv().getCookieManager() : CookieManager.getInstance(); }

    private void agent(Tab t) {
        String m = WebSettings.getDefaultUserAgent(this).replace("; wv)", ")").replaceFirst("Version/\\d+\\.\\d+ ", "");
        // the same short form Chrome sends: no phone model, no exact version
        if (app.finger() > 0) m = m.replaceFirst("\\(Linux; Android [^)]*\\)", "(Linux; Android 10; K)").replaceFirst("Chrome/(\\d+)\\.[\\d.]+", "Chrome/$1.0.0.0");
        t.web.getSettings().setUserAgentString(t.desktop ? m.replaceFirst("\\([^)]*\\)", "(X11; Linux x86_64)").replace(" Mobile ", " ") : m);
    }

    /** The hint while the page is pulled down: -1 hides it, 1 means letting go reloads. */
    private TextView pull;
    private boolean pullFull;
    private void pulling(float part) {
        if (part < 0) { if (pull != null) pull.setVisibility(View.GONE); pullFull = false; return; }
        if (pull == null) {
            pull = Ui.weight(Ui.text(this, "", 14, Ui.TEXT), 500);
            pull.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
            pull.setElevation(Ui.dp(this, 6));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            holder.addView(pull, p);
        }
        boolean full = part >= 1;
        if (pull.getVisibility() != View.VISIBLE || full != pullFull) {
            pull.setVisibility(View.VISIBLE);
            pull.setText(full ? "Let go to reload" : "Keep pulling to reload");
            pull.setTextColor(full ? Ui.ON_ACCENT : Ui.TEXT);
            pull.setBackground(Ui.box(this, full ? Ui.ACCENT : Ui.CARD, 20));
            if (full) pull.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
            pullFull = full;
        }
        pull.setTranslationY(Ui.dp(this, 12 + 36 * part));
    }

    // ---------------------------------------------------------------- downloads

    /** Files this app downloaded, newest first. Android keeps the list; only this app's own downloads are in it. */
    private void showDownloads() {
        final LinearLayout c = openPanel("Downloads"), l = Ui.column(this);
        c.addView(l);
        LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0);
        p.topMargin = Ui.dp(this, 16);
        c.addView(Ui.button(this, "Open the phone's Downloads", false, new View.OnClickListener() { public void onClick(View v) { phoneDownloads(); } }), p);
        fillDownloads(l, null);
    }

    private void phoneDownloads() { try { startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); } catch (ActivityNotFoundException e) { tell("Open your Files app to see downloads", null); } }

    private void fillDownloads(final LinearLayout l, String was) {
        final DownloadManager m = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        final Set<String> hidden = app.set("dlhide");
        List<Object[]> rows = new ArrayList<Object[]>();
        StringBuilder all = new StringBuilder();
        boolean busy = false;
        try (android.database.Cursor q = m.query(new DownloadManager.Query())) {
            while (q != null && q.moveToNext()) {
                long id = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)), size = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)), have = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)), t = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
                if (hidden.contains("" + id)) continue;
                int st = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                String at = q.getString(q.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)), from = q.getString(q.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)), name = at == null ? null : Uri.parse(at).getLastPathSegment();
                if (name == null || name.isEmpty()) name = q.getString(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                java.util.function.LongFunction<String> f = new java.util.function.LongFunction<String>() { public String apply(long n) { return android.text.format.Formatter.formatShortFileSize(MainActivity.this, n); } };
                String host = Hosts.of(from == null ? "" : from).replaceFirst("^www\\.", "");
                String say = st == DownloadManager.STATUS_SUCCESSFUL ? f.apply(Math.max(size, have)) + ", " + (System.currentTimeMillis() - t < 60000 ? "just now" : android.text.format.DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)) + ", " + host
                        : st == DownloadManager.STATUS_FAILED ? "Failed, " + host
                        : st == DownloadManager.STATUS_PAUSED ? "Waiting for the network" + (have == 0 ? "" : ", " + f.apply(have)) + (size > 0 ? " of " + f.apply(size) : "")
                        : st == DownloadManager.STATUS_PENDING || have == 0 ? "Starting…" : size > 0 ? 100 * have / size + "%, " + f.apply(have) + " of " + f.apply(size) : f.apply(have);
                busy |= st != DownloadManager.STATUS_SUCCESSFUL && st != DownloadManager.STATUS_FAILED;
                rows.add(new Object[]{id, st, name == null ? "File" : name, say, t});
                all.append(id).append(say).append('\n');
            }
        } catch (RuntimeException e) { /* the list is not available: shown as empty */ }
        java.util.Collections.sort(rows, new java.util.Comparator<Object[]>() { public int compare(Object[] a, Object[] b) { return Long.compare((Long) b[4], (Long) a[4]); } });
        final String now = all.toString();
        if (!now.equals(was)) {
            l.removeAllViews();
            if (rows.isEmpty()) rest(l, "Files you download in Quiet Owl will be listed here.");
            for (Object[] r : rows) {
                final long id = (Long) r[0];
                final int st = (Integer) r[1];
                final String name = (String) r[2];
                item(l, glyph(R.drawable.ic_download, st == DownloadManager.STATUS_FAILED ? Ui.MUTED : Ui.INK), name, (String) r[3], new View.OnClickListener() { public void onClick(View v) { openDownload(m, id, st, name); } },
                        new View.OnClickListener() { public void onClick(View v) { dropDownload(m, l, id, st, name); } });
            }
        }
        if (busy) l.postDelayed(new Runnable() { public void run() { if (l.isAttachedToWindow() && panel.getVisibility() == View.VISIBLE) fillDownloads(l, now); } }, 1000);
    }

    private void openDownload(DownloadManager m, long id, int st, String name) {
        if (st == DownloadManager.STATUS_FAILED) { tell("This download did not finish. Open its page and try again.", null); return; }
        if (st != DownloadManager.STATUS_SUCCESSFUL) { tell("Still downloading", null); return; }
        Uri u = null;
        try { u = m.getUriForDownloadedFile(id); if (u != null) getContentResolver().openFileDescriptor(u, "r").close(); } catch (Exception e) { u = null; }
        if (u == null) { tell("This file was moved or deleted", null); return; }
        String type = m.getMimeTypeForDownloadedFile(id), end = name.substring(name.lastIndexOf('.') + 1).toLowerCase(), known = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(end);
        if (type == null || type.equals("application/octet-stream")) type = known == null ? "*/*" : known;
        // Android ignores an install started by an app without the right to install, and this app does not ask for that right
        if (end.equals("apk") || type.equals("application/vnd.android.package-archive")) {
            new Ui.Ask(this).setMessage("Android installs apps from its own Downloads list. Open it, then tap " + name + ".").setNegativeButton("Cancel", null)
                    .setPositiveButton("Open Downloads", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { phoneDownloads(); } }).show();
            return;
        }
        try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
        catch (ActivityNotFoundException | SecurityException e) { tell("No app on this phone can open this file", null); }
    }

    private void dropDownload(final DownloadManager m, final LinearLayout l, final long id, int st, String name) {
        if (st != DownloadManager.STATUS_SUCCESSFUL) { m.remove(id); fillDownloads(l, null); return; }
        new Ui.Ask(this).setTitle(name).setMessage("Take it off this list, or delete the file from the phone too?").setNeutralButton("Cancel", null)
                .setNegativeButton("Delete file", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { m.remove(id); fillDownloads(l, null); tell("File deleted", null); } })
                .setPositiveButton("Off the list", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { Set<String> s = app.set("dlhide"); s.add("" + id); app.prefs().edit().putStringSet("dlhide", s).apply(); fillDownloads(l, null); } }).show();
    }

    private WebView makeWeb(final Tab t) {
        final WebView web = new PullView(this, new PullView.Pull() {
            public void pulled(float part) { pulling(part); }
            public void let(boolean reload) { pulling(-1); if (reload && t == tab && t.web != null) t.web.reload(); }
        });
        t.web = web;
        if (t.priv) try { priv(); cast(WebViewProviderBoundaryInterface.class, factory().createWebView(web)).setProfile(privName); } catch (Exception e) { throw new IllegalStateException("private tab", e); }
        web.setBackgroundColor(0xFFFFFFFF);
        web.setVisibility(View.INVISIBLE);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        agent(t);
        s.setTextZoom(app.zoom());
        s.setGeolocationEnabled(true);
        cookies(t).setAcceptThirdPartyCookies(web, !t.priv && app.prefs().getBoolean("cookies3", false));
        web.addJavascriptInterface(new Bridge(t), bridge);
        t.early = startScript(web);
        quiet(web);
        web.setWebViewClient(new Client(t));
        web.setWebChromeClient(new Chrome(t));
        web.setDownloadListener(new DownloadListener() { public void onDownloadStart(String u, String a, String c, String m, long n) { if (t == tab) download(u, a, c, m, n); } });
        web.setFindListener(new WebView.FindListener() { public void onFindResultReceived(int i, int n, boolean done) { findCount.setText(n == 0 ? "0" : i + 1 + " of " + n); } });
        web.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {
            WebView.HitTestResult h = web.getHitTestResult();
            if (h == null || h.getExtra() == null) return false;
            if (h.getType() == WebView.HitTestResult.SRC_ANCHOR_TYPE) { if (h.getExtra().startsWith("http")) linkMenu(h.getExtra()); return true; }
            if (h.getType() == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                Message m = new android.os.Handler() { @Override public void handleMessage(Message x) { String u = x.getData().getString("url"); if (u != null && u.startsWith("http")) linkMenu(u); } }.obtainMessage();
                web.requestFocusNodeHref(m);
                return true;
            }
            return false;
        } });
        holder.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
        return web;
    }

    private static WebViewProviderFactoryBoundaryInterface factory() throws Exception {
        ClassLoader cl = (ClassLoader) WebView.class.getMethod("getWebViewClassLoader").invoke(null);
        InvocationHandler f = (InvocationHandler) Class.forName("org.chromium.support_lib_glue.SupportLibReflectionUtil", false, cl).getDeclaredMethod("createWebViewProviderFactory").invoke(null);
        return cast(WebViewProviderFactoryBoundaryInterface.class, f);
    }

    /** Stops the web view from telling every site which app it is in. */
    private void quiet(WebView w) {
        try {
            WebViewProviderFactoryBoundaryInterface fac = factory();
            for (String x : fac.getSupportedFeatures()) if (x.startsWith("REQUESTED_WITH_HEADER_ALLOW_LIST")) {
                cast(WebSettingsBoundaryInterface.class, cast(WebkitToCompatConverterBoundaryInterface.class, fac.getWebkitToCompatConverter()).convertSettings(w.getSettings())).setRequestedWithHeaderOriginAllowList(new java.util.HashSet<String>());
                return;
            }
        } catch (Exception | LinkageError e) { /* older web view */ }
    }

    /** Registers the script to run before any page script, in every frame. */
    private boolean startScript(WebView w) {
        try {
            WebViewProviderFactoryBoundaryInterface fac = factory();
            boolean has = false;
            for (String x : fac.getSupportedFeatures()) has |= x.startsWith("DOCUMENT_START_SCRIPT");
            if (!has) return false;
            cast(WebViewProviderBoundaryInterface.class, fac.createWebView(w)).addDocumentStartJavaScript(script, new String[]{"*"});
            return true;
        } catch (Exception | LinkageError e) { return false; }
    }

    private static <T> T cast(Class<T> c, InvocationHandler h) { return c.cast(java.lang.reflect.Proxy.newProxyInstance(MainActivity.class.getClassLoader(), new Class<?>[]{c}, h)); }

    private static String header(WebResourceRequest r, String n) {
        Map<String, String> m = r.getRequestHeaders();
        if (m != null) for (Map.Entry<String, String> e : m.entrySet()) if (e.getKey().equalsIgnoreCase(n)) return e.getValue();
        return null;
    }

    private WebResourceResponse filter(Tab tb, WebResourceRequest r) {
        String u = r.getUrl().toString();
        if (!u.startsWith("http")) return null;
        Engine e = app.engine;
        int t = Engine.typeOf(u, header(r, "Sec-Fetch-Dest"), header(r, "Accept"));
        Engine.Verdict v = e.check(u, t, tb.top);
        if (!v.blocked) return null;
        hit(tb);
        Engine.StandIn s = e.standIn(v.redirect, u, t);
        Map<String, String> h = new HashMap<String, String>();
        String o = header(r, "Origin");
        h.put("Access-Control-Allow-Origin", o == null ? "*" : o);
        if (o != null) h.put("Access-Control-Allow-Credentials", "true");
        h.put("Cross-Origin-Resource-Policy", "cross-origin");
        h.put("Cache-Control", "no-store");
        return new WebResourceResponse(s.mime, "utf-8", 200, "OK", h, new ByteArrayInputStream(s.body));
    }

    private final class Client extends WebViewClient {
        private final Tab t;
        Client(Tab t) { this.t = t; }

        /** Decides on a window a page asked for. Until then nothing in it loads. Returns true to stop the load. */
        private boolean pop(WebView v, String u) {
            if (!t.pending) return false;
            if (u.startsWith("about:")) return false;
            Tab o = tab;
            String from = o == null ? "" : o.top, to = Hosts.of(u);
            t.pending = false;
            boolean login = to.equals("accounts.google.com") || to.equals("appleid.apple.com") || to.equals("www.facebook.com") || to.equals("m.facebook.com");
            if (u.startsWith("http") && (app.engine.isOff(from) || login || Hosts.sameSite(to, from) && !app.engine.popupBlocked(u, from))) {
                tabs.add(t);
                t.url = u;
                t.top = to;
                tabsChanged();
                select(t);
                return false;
            }
            t.pending = true;      // stays an empty window that looks open to the page
            if (o != null) { hit(o); o.pops.incrementAndGet(); }
            tell("Pop-up blocked" + (to.isEmpty() ? "" : ": " + to), u.startsWith("http") ? u : null);
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            if (t.pending) return new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream(new byte[0]));
            if (r.isForMainFrame()) {
                String u = r.getUrl().toString();
                t.top = Hosts.of(u);
                if (u.startsWith("http")) {
                    if (app.engine.threat(t.top)) return warn(t, u, Warning.DANGER, null);
                    String real = fake(t.top);
                    if (real != null) return warn(t, u, Warning.FAKE, real);
                    if (plain(u)) return warn(t, u, Warning.PLAIN, null);
                }
                t.warnUrl = t.warnToken = null;
                return null;
            }
            return filter(t, r);
        }

        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString();
            if (t.pending && pop(v, u)) return true;
            if (t.pending) return false;
            if (u.startsWith("quietowl:")) { if (r.isForMainFrame() && r.hasGesture()) answered(t, u); return true; }
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                if (!u.startsWith("about:")) { hit(t); t.moves.incrementAndGet(); tell("Blocked a link that tried to open another app", null); }
                return true;
            }
            String to = Hosts.of(u), from = Hosts.of(v.getUrl());
            if (!r.isForMainFrame()) return app.engine.threat(to);
            if (from.isEmpty() || Hosts.sameSite(to, from) || app.engine.isOff(from)) return open(v, u, r);
            if (r.hasGesture() && risky(to)) return open(v, u, r);
            if (app.engine.popupBlocked(u, from)) { hit(t); t.moves.incrementAndGet(); tell("Ad redirect blocked: " + to, u); return true; }
            if (r.hasGesture() || r.isRedirect()) return open(v, u, r);
            hit(t);
            t.moves.incrementAndGet();
            tell("Redirect blocked: " + to, u);
            return true;
        }

        /** Lets the page go on, or opens a cleaned, encrypted or checked address in its place. */
        private boolean open(WebView v, String u, WebResourceRequest r) {
            if (r.hasGesture() && !r.isRedirect()) t.triedHost = "";      // a new tap, not a site sending us in circles
            String n = ready(t, u);
            if (n.equals(u) && !plain(n) && !risky(Hosts.of(n))) return false;
            String from = v.getUrl();
            Map<String, String> h = new HashMap<String, String>();
            if (from != null && from.startsWith("http") && t.warnUrl == null) h.put("Referer", from.startsWith("https") ? "https://" + Hosts.of(from) + "/" : from);
            v.loadUrl(n, h);
            return true;
        }

        @Override public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
            if (!r.isForMainFrame() || t.plainUrl == null) return;
            String d = String.valueOf(e.getDescription());
            if (d.contains("ABORTED")) return;
            if (d.contains("DISCONNECTED") || d.contains("NAME_NOT_RESOLVED") || d.contains("NETWORK_CHANGED") || e.getErrorCode() == ERROR_HOST_LOOKUP) { t.plainUrl = null; return; }
            fell(t);
        }

        @Override public void onPageStarted(WebView v, String u, Bitmap i) {
            if (t.pending) { if (pop(v, u)) v.stopLoading(); else if (!t.pending) v.loadUrl(ready(t, u)); return; }
            t.top = Hosts.of(u);
            t.blocked.set(0);
            t.pops.set(0);
            t.moves.set(0);
            if (!t.early) v.evaluateJavascript(script, null);
            if (t != tab) return;
            picking = false;
            video.reset();
            count();
            t.url = u;
            showAddress();
        }

        @Override public void doUpdateVisitedHistory(WebView v, String u, boolean reload) {
            if (t.pending || !u.startsWith("http")) return;
            t.plainUrl = null;
            t.url = u;
            if (t.warnUrl == null) t.hosts.add(Hosts.of(u));
            if (t == tab) showAddress();
            if (t.priv || t.warnUrl != null) return;
            if (app.prefs().getBoolean("history", true)) app.prefs().edit().putString("last", u).apply();
            if (!reload) app.db.visit(u, null);
        }

        @Override public void onPageFinished(WebView v, String u) { if (!t.pending) remember(); }

        @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
            h.cancel();
            if (fell(t)) return;
            tell("Blocked an unsafe connection to " + Hosts.of(e.getUrl()), null);
        }

        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            holder.removeView(v);
            v.destroy();
            t.web = null;
            if (t == tab) { MainActivity.this.web = null; leaveFull(); showHome(); Toast.makeText(MainActivity.this, "The page stopped working. Open its tab again to continue.", Toast.LENGTH_LONG).show(); }
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        private final Tab t;
        Chrome(Tab t) { this.t = t; }

        @Override public void onReceivedTitle(WebView v, String s) { t.title = s; if (!t.pending && !t.priv && t.warnUrl == null && v.getUrl() != null) app.db.visit(v.getUrl(), s); }

        @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (upload != null) upload.onReceiveValue(null);
            upload = cb;
            try { startActivityForResult(p.createIntent(), 7); } catch (ActivityNotFoundException e) { upload = null; cb.onReceiveValue(null); }
            return true;
        }

        @Override public void onReceivedIcon(WebView v, Bitmap b) { if (!t.pending && !t.priv && b != null) app.icon(t.top, b); }

        @Override public void onCloseWindow(WebView w) { root.post(new Runnable() { public void run() { if (tabs.contains(t)) close(t); } }); }

        @Override public void onProgressChanged(WebView v, int p) { if (t != tab) return; progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE); }

        /** The page gets a real but empty window, so to it the pop-up opened. Only its address is read. */
        @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, Message m) {
            if (t != tab) return false;
            final Tab n = new Tab();
            n.pending = true;
            n.priv = t.priv;
            n.group = t.group;
            final WebView w = makeWeb(n);
            ((WebView.WebViewTransport) m.obj).setWebView(w);
            m.sendToTarget();
            root.postDelayed(new Runnable() { public void run() { if (n.pending) drop(n); } }, 15000);
            return true;
        }

        @Override public void onPermissionRequest(final PermissionRequest r) {
            final List<String> ask = new ArrayList<String>();
            boolean cam = false, mic = false;
            for (String x : r.getResources()) {
                if (x.equals(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) { r.grant(new String[]{x}); return; }
                if (x.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) { cam = true; ask.add(x); }
                if (x.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) { mic = true; ask.add(x); }
            }
            if (ask.isEmpty()) { r.deny(); return; }
            String[] p = cam && mic ? new String[]{"android.permission.CAMERA", "android.permission.RECORD_AUDIO"} : new String[]{cam ? "android.permission.CAMERA" : "android.permission.RECORD_AUDIO"};
            permit(t, r.getOrigin().toString(), cam && mic ? "camera and microphone" : cam ? "camera" : "microphone", p,
                    new Runnable() { public void run() { try { r.grant(ask.toArray(new String[0])); } catch (IllegalStateException e) { /* the page gave up waiting */ } } },
                    new Runnable() { public void run() { try { r.deny(); } catch (IllegalStateException e) { /* the page gave up waiting */ } } });
        }

        @Override public void onGeolocationPermissionsShowPrompt(final String origin, final GeolocationPermissions.Callback cb) {
            permit(t, origin, "location", new String[]{"android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION"},
                    new Runnable() { public void run() { cb.invoke(origin, true, false); } }, new Runnable() { public void run() { cb.invoke(origin, false, false); } });
        }

        @Override public void onShowCustomView(View v, CustomViewCallback cb) {
            if (fullView != null) { cb.onCustomViewHidden(); return; }
            closeSheet();
            fullView = v;
            fullCallback = cb;
            root.setFitsSystemWindows(false);
            root.setPadding(0, 0, 0, 0);
            v.setBackgroundColor(0xFF000000);
            root.addView(v, -1, -1);
            bars.setVisibility(View.INVISIBLE);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            video.over.bringToFront();
            video.setFull(true);
            immersive();
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }

        @Override public void onHideCustomView() { leaveFull(); }
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private void leaveFull() {
        if (fullView == null) return;
        root.removeView(fullView);
        fullView = null;
        video.setFull(false);
        bars.setVisibility(View.VISIBLE);
        root.setFitsSystemWindows(true);
        root.requestApplyInsets();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(Ui.systemFlags());
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (fullCallback != null) fullCallback.onCustomViewHidden();
        fullCallback = null;
        if (restyleLater) root.post(new Runnable() { public void run() { if (!isDestroyed()) restyle(); } });
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f && fullView != null) immersive(); }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        boolean done = super.dispatchTouchEvent(e);
        if (fullView != null && e.getActionMasked() == MotionEvent.ACTION_DOWN) video.awake();   // afterwards, so a first tap never lands on a hidden button
        return done;
    }

    @Override public void onBackPressed() {
        if (lock != null) { moveTaskToBack(true); return; }
        if (closeSheet()) return;
        if (reader != null && fullView == null && panel.getVisibility() != View.VISIBLE) { closeReader(); return; }
        if (picking) { picking = false; notice.setVisibility(View.GONE); }
        else if (fullView != null) leaveFull();
        else if (findBar.getVisibility() == View.VISIBLE) closeFind();
        else if (panel.getVisibility() == View.VISIBLE) { if (address.hasFocus()) address.clearFocus(); else closePanel(); }
        else if (home.getVisibility() == View.VISIBLE) super.onBackPressed();
        else if (web != null && web.canGoBack()) web.goBack();
        else showHome();
    }

    @Override protected void onActivityResult(int q, int r, Intent d) {
        if (q == 7 && upload != null) { upload.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r, d)); upload = null; }
        else if (q == 8 && r == RESULT_OK && d != null && d.getStringExtra("text") != null) scanned(d.getStringExtra("text"));
        else if (q == 10 && r == RESULT_OK && d != null) {
            List<String> l = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (l != null && !l.isEmpty()) { String u = Ui.url(l.get(0)); go(u != null ? u : app.searchUrl(l.get(0))); }
        } else if (q == 11) {
            if (r == RESULT_OK) { app.unlocked = true; app.hiddenAt = android.os.SystemClock.elapsedRealtime(); unlock(); }
            root.postDelayed(new Runnable() { public void run() { asking = false; } }, 500);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        remember();
        app.flushHits();
        if (web != null && !inPip() && !(app.prefs().getBoolean("bgplay", false) && video.playing())) web.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        live = this;
        if (!Ui.look(this).equals(themeUsed)) restyle();
        if (app.prefs().getBoolean("wipe", false)) {
            app.prefs().edit().remove("wipe").apply();
            for (Tab t : tabs) if (t.web != null) { t.web.clearCache(true); t.web.clearHistory(); }
        }
        for (Tab t : tabs) if (t.web != null) { t.web.getSettings().setTextZoom(app.zoom()); if (!t.priv) CookieManager.getInstance().setAcceptThirdPartyCookies(t.web, app.prefs().getBoolean("cookies3", false)); }
        if (home.getVisibility() == View.VISIBLE) { if (panel.getVisibility() != View.VISIBLE) showHome(); } else if (web != null) web.onResume();
        guard();
    }

    @Override protected void onDestroy() {
        root.removeCallbacks(countLater);
        root.removeCallbacks(hideNotice);
        root.removeCallbacks(pulse);
        if (live == this) live = null;
        closeReader();
        for (Tab t : tabs) drop(t);
        tabs.clear();
        endPrivate();
        super.onDestroy();
    }
}
