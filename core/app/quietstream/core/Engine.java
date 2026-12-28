package app.quietstream.core;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Filter engine: decides what to block, what to replace, and what to run or hide on a page. */
public final class Engine {
    public interface Source { InputStream open(String name) throws IOException; }

    public static final class Verdict {
        public static final Verdict ALLOW = new Verdict(false, null);
        public final boolean blocked;
        public final String redirect;      // canonical stand-in name or null
        Verdict(boolean b, String r) { blocked = b; redirect = r; }
    }

    private static final class Scriptlet { String name, fn, code; String[] deps; }

    private final Source src;
    private final Map<String, Rule> byHost = new HashMap<String, Rule>(1 << 17);
    private final Map<String, Rule> byToken = new HashMap<String, Rule>(1 << 13);
    private final Map<String, Rule> byDomain = new HashMap<String, Rule>(1 << 12);
    private Rule anyRules;
    private final Map<String, List<String>> cos = new HashMap<String, List<String>>(1 << 15);
    private final Map<String, Set<String>> cosEx = new HashMap<String, Set<String>>();
    private final Map<String, List<String>> js = new HashMap<String, List<String>>(1 << 13);
    private final Map<String, Set<String>> jsEx = new HashMap<String, Set<String>>();
    private final Map<String, List<String>> generic = new HashMap<String, List<String>>(1 << 14);
    private final List<String> genericHigh = new ArrayList<String>();
    private final Set<String> genericEx = new HashSet<String>();
    private final Map<String, Scriptlet> scriptlets = new HashMap<String, Scriptlet>();
    private final List<Scriptlet> order = new ArrayList<Scriptlet>();
    private final Map<String, String> resAlias = new HashMap<String, String>();
    private final Map<String, byte[]> resCache = Collections.synchronizedMap(new HashMap<String, byte[]>());
    private volatile Set<String> allowed = Collections.emptySet();
    private volatile Set<String> offSites = Collections.emptySet();
    public final Links links = new Links();
    /** Known dangerous sites, or null when the check is off. */
    public volatile Threats threats;
    /** Dangerous sites the person chose to open anyway. Forgotten when the app closes. */
    public static final Set<String> accepted = Collections.synchronizedSet(new HashSet<String>());
    private Set<String> bad = new HashSet<String>();
    public int ruleCount;

    public Engine(Source assets) throws IOException {
        src = assets;
        for (String line : lines(assets.open("resindex.txt"))) {
            String[] p = line.split("\t");
            for (String a : p) resAlias.put(a, p[0]);
        }
        for (String rec : text(assets.open("scriptlets.dat")).split("\u0001")) {
            String[] f = rec.split("\u0002", -1);
            Scriptlet s = new Scriptlet();
            s.name = f[0]; s.deps = f[2].isEmpty() ? new String[0] : f[2].split(","); s.fn = f[3]; s.code = f[4];
            order.add(s);
            scriptlets.put(s.name, s);
            if (!f[1].isEmpty()) for (String a : f[1].split(",")) scriptlets.put(a, s);
        }
    }

    // ---------------------------------------------------------------- loading

    public void load(List<String> texts) {
        List<List<String>> all = new ArrayList<List<String>>();
        for (String t : texts) all.add(preprocess(t));
        for (List<String> l : all) for (String s : l)
            if (s.endsWith("badfilter")) bad.add(s.replace(",badfilter", "").replace("$badfilter", ""));
        for (List<String> l : all) for (String s : l) if (!s.endsWith("badfilter") && !bad.contains(s)) add(s);
        bad = new HashSet<String>();
    }

    private static List<String> preprocess(String t) {
        List<String> out = new ArrayList<String>();
        ArrayList<Boolean> st = new ArrayList<Boolean>();
        int i = 0, n = t.length();
        while (i < n) {
            int e = t.indexOf('\n', i);
            if (e < 0) e = n;
            String s = t.substring(i, e).trim();
            i = e + 1;
            if (s.isEmpty()) continue;
            if (s.startsWith("!#if")) { st.add(cond(s.substring(4).trim())); continue; }
            if (s.startsWith("!#else")) { if (!st.isEmpty()) st.add(!st.remove(st.size() - 1)); continue; }
            if (s.startsWith("!#endif")) { if (!st.isEmpty()) st.remove(st.size() - 1); continue; }
            if (st.contains(Boolean.FALSE)) continue;
            char c = s.charAt(0);
            if (c == '!' || c == '[' || s.startsWith("# ")) continue;
            out.add(s);
        }
        return out;
    }

    /** Lists have parts meant for phones or for computers only. Set before loading. */
    public static boolean mobile = true;

    private static boolean cond(String e) {
        for (String o : e.split("\\|\\|")) {
            boolean and = true;
            for (String a : o.split("&&")) {
                a = a.trim().replace("(", "").replace(")", "");
                boolean neg = a.startsWith("!");
                if (neg) a = a.substring(1).trim();
                boolean v = a.equals("env_chromium") || a.equals("env_mobile") && mobile || a.equals("ext_ublock") || a.equals("true")
                        || a.equals("cap_user_stylesheet");
                and &= v != neg;
            }
            if (and) return true;
        }
        return false;
    }

    void add(String s) {
        int h = s.indexOf('#');
        while (h >= 0 && h + 1 < s.length()) {
            if (s.startsWith("##", h)) { cosmetic(s.substring(0, h), s.substring(h + 2), false); return; }
            if (s.startsWith("#@#", h)) { cosmetic(s.substring(0, h), s.substring(h + 3), true); return; }
            if (s.startsWith("#?#", h)) { cosmetic(s.substring(0, h), s.substring(h + 3), false); return; }
            if (s.startsWith("#$#", h) || s.startsWith("#%#", h) || s.startsWith("#@$#", h) || s.startsWith("#@?#", h)) return;
            h = s.indexOf('#', h + 1);
        }
        network(s);
    }

    private static final String[] PROC = {":has-text(", ":upward(", ":xpath(", ":matches-", ":min-text-length(", ":watch-attr", ":remove(",
            ":remove-attr(", ":remove-class(", ":others(", ":nth-ancestor(", ":-abp-", ":shadow(", ":contains(", ":if(", ":if-not(", "{"};
    /** Names pages use as bait. Hiding these is what gives a blocker away, so they are left visible. */
    private static final Set<String> BAIT = new HashSet<String>(Arrays.asList(
            ".adsbox", ".ad-banner", ".adbanner", ".banner-ads", ".banner_ads", ".banner-ad", ".banner_ad", ".text-ad", ".textAd", ".text_ad",
            ".text_ads", ".text-ads", ".text-ad-links", ".textads", ".pub_300x250", ".pub_300x250m", ".pub_728x90", ".ad-text", ".adBanner",
            ".ad-placement", ".ad-placeholder", ".adsbygoogle", "ins.adsbygoogle", ".ad", ".ads", "#ad", "#ads", ".advertisement", ".Ad-Container",
            ".AdSense", ".sponsored-text", "#adBanner", "#ad-banner", "#banner_ad", "#adsbox", ".ad-box", ".ad_box", ".adBox", ".ad-zone", ".ad-space",
            ".adSense", ".doubleclick", ".ad-unit", ".ad_unit", "#google_ads", "#adContent", "#ad_banner", "#AdHeader", "#AdContainer", "#detect"));

    private void cosmetic(String doms, String sel, boolean exc) {
        sel = sel.trim();
        if (sel.isEmpty() || sel.charAt(0) == '^') return;
        if (sel.startsWith("+js(") && sel.endsWith(")")) {
            String a = sel.substring(4, sel.length() - 1).trim();
            if (doms.isEmpty()) return;
            for (String d : doms.split(",")) {
                d = d.trim().toLowerCase(Locale.ROOT);
                if (d.isEmpty() || d.charAt(0) == '/') continue;
                boolean neg = d.charAt(0) == '~';
                if (neg) d = d.substring(1);
                if (exc || neg) putSet(jsEx, d, a); else put(js, d, a);
            }
            ruleCount++;
            return;
        }
        String css = null;
        int st = sel.lastIndexOf(":style(");
        if (st > 0 && sel.endsWith(")")) { css = sel.substring(st + 7, sel.length() - 1); sel = sel.substring(0, st); }
        for (String p : PROC) if (sel.contains(p)) return;
        String rule = css == null ? sel : sel + "\u0003" + css;
        ruleCount++;
        boolean positive = false;
        if (!doms.isEmpty()) for (String d : doms.split(",")) {
            d = d.trim().toLowerCase(Locale.ROOT);
            if (d.isEmpty() || d.charAt(0) == '/') { positive = true; continue; }
            if (d.charAt(0) == '~') { putSet(cosEx, d.substring(1), rule); continue; }
            positive = true;
            if (exc) putSet(cosEx, d, rule); else put(cos, d, rule);
        }
        if (positive) return;
        if (exc) { genericEx.add(rule); return; }
        if (BAIT.contains(sel)) return;
        char c = sel.charAt(0);
        if (css == null && (c == '.' || c == '#')) {
            int e = 1;
            while (e < sel.length() && (Character.isLetterOrDigit(sel.charAt(e)) || sel.charAt(e) == '-' || sel.charAt(e) == '_')) e++;
            if (e > 1 && (e == sel.length() || sel.charAt(e) != '\\')) { put(generic, sel.substring(0, e), sel); return; }
        }
        genericHigh.add(rule);
    }

    private static void put(Map<String, List<String>> m, String k, String v) {
        List<String> l = m.get(k);
        if (l == null) m.put(k, l = new ArrayList<String>(2));
        l.add(v);
    }

    private static void putSet(Map<String, Set<String>> m, String k, String v) {
        Set<String> l = m.get(k);
        if (l == null) m.put(k, l = new HashSet<String>());
        l.add(v);
    }

    private static int optionsAt(String s) {
        int from = s.length();
        while (true) {
            int d = s.lastIndexOf('$', from - 1);
            if (d < 0) return -1;
            if (d + 1 < s.length()) {
                char c = s.charAt(d + 1);
                if (c == '~' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                    int e = d + 1;
                    while (e < s.length() && (Character.isLetterOrDigit(s.charAt(e)) || s.charAt(e) == '-' || s.charAt(e) == '_' || s.charAt(e) == '~')) e++;
                    if (e == s.length() || s.charAt(e) == ',' || s.charAt(e) == '=') return d;
                }
            }
            from = d;
            if (d == 0) return -1;
        }
    }

    private void network(String s) {
        if (s.contains("removeparam")) { links.rule(s); return; }
        Rule r = new Rule();
        if (s.startsWith("@@")) { r.exception = true; s = s.substring(2); }
        int o = s.length() > 1 && s.charAt(0) == '/' && s.endsWith("/") ? -1 : optionsAt(s);
        if (o >= 0) {
            if (!options(r, s.substring(o + 1))) return;
            s = s.substring(0, o);
        }
        if (s.length() > 2 && s.charAt(0) == '/' && s.endsWith("/")) {
            r.regexSrc = s.substring(1, s.length() - 1);
            r.pat = "";
        } else {
            s = s.toLowerCase(Locale.ROOT);
            if (s.startsWith("||")) { r.hostAnchor = true; s = s.substring(2); }
            else if (s.startsWith("|")) { r.startAnchor = true; s = s.substring(1); }
            if (s.endsWith("|")) { r.endAnchor = true; s = s.substring(0, s.length() - 1); }
            while (!r.hostAnchor && !r.startAnchor && s.startsWith("*")) s = s.substring(1);
            while (!r.endAnchor && s.endsWith("*")) s = s.substring(0, s.length() - 1);
            if (s.length() < 4 && r.in == null && !s.isEmpty() && !r.hostAnchor) return;
            if (s.isEmpty() && r.in == null && !r.redirectRule) return;
            // bare "example.com" lines are host rules
            if (o < 0 && !r.hostAnchor && !r.startAnchor && s.matches("[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}")) { r.hostAnchor = true; s += "^"; }
            r.pat = s;
        }
        ruleCount++;
        if (r.hostAnchor) {
            int e = 0;
            while (e < r.pat.length() && (Character.isLetterOrDigit(r.pat.charAt(e)) || r.pat.charAt(e) == '-' || r.pat.charAt(e) == '.' || r.pat.charAt(e) == '_')) e++;
            if (e > 0 && e < r.pat.length() && (r.pat.charAt(e) == '^' || r.pat.charAt(e) == '/' || r.pat.charAt(e) == ':')) {
                chain(byHost, r.pat.substring(0, e), r);
                return;
            }
        }
        String t = r.regexSrc == null ? token(r) : null;
        if (t != null) { chain(byToken, t, r); return; }
        if (r.in != null) {
            for (String d : r.in) { Rule c = r.in.length == 1 ? r : copy(r); chain(byDomain, d, c); }
            return;
        }
        r.next = anyRules;
        anyRules = r;
    }

    private static Rule copy(Rule r) {
        Rule c = new Rule();
        c.pat = r.pat; c.hostAnchor = r.hostAnchor; c.startAnchor = r.startAnchor; c.endAnchor = r.endAnchor; c.types = r.types; c.party = r.party;
        c.in = r.in; c.ex = r.ex; c.important = r.important; c.exception = r.exception; c.redirectRule = r.redirectRule; c.redirect = r.redirect;
        c.priority = r.priority; c.regexSrc = r.regexSrc;
        return c;
    }

    private static void chain(Map<String, Rule> m, String k, Rule r) { r.next = m.get(k); m.put(k, r); }

    private static boolean tok(char c) { return c >= 'a' && c <= 'z' || c >= '0' && c <= '9'; }
    private static final Set<String> COMMON = new HashSet<String>(Arrays.asList("http", "https", "www", "com", "js", "net", "org", "php", "html"));

    private static String token(Rule r) {
        String p = r.pat, best = null;
        for (int i = 0; i < p.length(); ) {
            if (!tok(p.charAt(i))) { i++; continue; }
            int e = i;
            while (e < p.length() && tok(p.charAt(e))) e++;
            boolean left = i > 0 ? p.charAt(i - 1) != '*' : r.hostAnchor || r.startAnchor;
            boolean right = e < p.length() ? p.charAt(e) != '*' : r.endAnchor;
            if (left && right && e - i >= 2) {
                String t = p.substring(i, e);
                if (!COMMON.contains(t) && (best == null || t.length() > best.length())) best = t;
            }
            i = e;
        }
        return best;
    }

    private boolean options(Rule r, String opts) {
        int pos = 0, neg = 0;
        for (String o : opts.split(",")) {
            o = o.trim();
            if (o.isEmpty() || o.matches("_+")) continue;
            boolean no = o.charAt(0) == '~';
            if (no) o = o.substring(1);
            String v = null;
            int q = o.indexOf('=');
            if (q > 0) { v = o.substring(q + 1); o = o.substring(0, q); }
            int t = 0;
            if (o.equals("script")) t = Rule.SCRIPT;
            else if (o.equals("image")) t = Rule.IMAGE;
            else if (o.equals("stylesheet") || o.equals("css")) t = Rule.STYLE;
            else if (o.equals("xmlhttprequest") || o.equals("xhr")) t = Rule.XHR;
            else if (o.equals("subdocument") || o.equals("frame")) t = Rule.FRAME;
            else if (o.equals("media")) t = Rule.MEDIA;
            else if (o.equals("font")) t = Rule.FONT;
            else if (o.equals("ping") || o.equals("beacon")) t = Rule.PING;
            else if (o.equals("websocket")) t = Rule.WS;
            else if (o.equals("other") || o.equals("object") || o.equals("object-subrequest")) t = Rule.OTHER;
            else if (o.equals("document") || o.equals("doc")) t = Rule.DOC;
            else if (o.equals("popup")) t = Rule.POPUP;
            else if (o.equals("all")) t = Rule.DEFAULT | Rule.DOC | Rule.POPUP;
            else if (o.equals("generichide") || o.equals("ghide")) t = Rule.GHIDE;
            else if (o.equals("elemhide") || o.equals("ehide")) t = Rule.EHIDE;
            else if (o.equals("specifichide") || o.equals("shide")) t = Rule.SHIDE;
            if (t != 0) { if (no) neg |= t; else pos |= t; continue; }
            if (o.equals("third-party") || o.equals("3p")) r.party = no ? 1 : 3;
            else if (o.equals("first-party") || o.equals("1p")) r.party = no ? 3 : 1;
            else if (o.equals("important")) r.important = true;
            else if (o.equals("match-case")) { /* matched case-insensitively */ }
            else if ((o.equals("domain") || o.equals("from")) && v != null) {
                List<String> in = new ArrayList<String>(), ex = new ArrayList<String>();
                for (String d : v.toLowerCase(Locale.ROOT).split("\\|")) {
                    if (d.isEmpty() || d.charAt(0) == '/') continue;
                    if (d.charAt(0) == '~') ex.add(d.substring(1)); else in.add(d);
                }
                if (in.isEmpty() && ex.isEmpty()) return false;
                if (!in.isEmpty()) r.in = in.toArray(new String[0]);
                if (!ex.isEmpty()) r.ex = ex.toArray(new String[0]);
            } else if ((o.equals("redirect") || o.equals("redirect-rule") || o.equals("rewrite")) && v != null) {
                int c = v.lastIndexOf(':');
                if (c > 0 && v.substring(c + 1).matches("-?\\d+")) { r.priority = Integer.parseInt(v.substring(c + 1)); v = v.substring(0, c); }
                r.redirect = resAlias.get(v);
                r.redirectRule = o.equals("redirect-rule");
                if (r.exception || r.redirect == null && !v.equals("empty")) return false;
            } else if (o.equals("empty")) r.redirect = "empty";
            else if (o.equals("mp4")) { r.redirect = "noop-1s.mp4"; pos |= Rule.MEDIA; }
            else return false;    // unsupported option: skip the rule rather than guess
        }
        if (pos != 0) r.types = pos;
        if (neg != 0) r.types = (pos != 0 ? pos : Rule.DEFAULT) & ~neg;
        return true;
    }

    // ---------------------------------------------------------------- user settings

    /** allow: hosts never blocked. off: sites on which protection is switched off. */
    public void setUser(Set<String> allow, Set<String> off) { allowed = new HashSet<String>(allow); offSites = new HashSet<String>(off); }
    private volatile Map<String, List<String>> hidden = Collections.emptyMap();
    /** Things the person chose to hide: "host TAB selector". */
    public void setHidden(Iterable<String> items) {
        Map<String, List<String>> m = new HashMap<String, List<String>>();
        for (String s : items) { int t = s.indexOf('\t'); if (t > 0 && s.indexOf('{') < 0) put(m, s.substring(0, t), s.substring(t + 1)); }
        hidden = m;
    }
    public boolean isOff(String host) { return Hosts.inSet(host, offSites); }

    // ---------------------------------------------------------------- matching

    public static int typeOf(String url, String dest, String accept) {
        if (dest != null) {
            if (dest.equals("script") || dest.endsWith("worker")) return Rule.SCRIPT;
            if (dest.equals("image")) return Rule.IMAGE;
            if (dest.equals("style")) return Rule.STYLE;
            if (dest.equals("iframe") || dest.equals("frame")) return Rule.FRAME;
            if (dest.equals("document")) return Rule.DOC;
            if (dest.equals("video") || dest.equals("audio") || dest.equals("track")) return Rule.MEDIA;
            if (dest.equals("font")) return Rule.FONT;
            if (dest.equals("empty")) return Rule.XHR;
        }
        int q = url.indexOf('?');
        String p = (q < 0 ? url : url.substring(0, q)).toLowerCase(Locale.ROOT);
        if (p.endsWith(".js") || p.endsWith(".mjs")) return Rule.SCRIPT;
        if (p.endsWith(".css")) return Rule.STYLE;
        if (p.endsWith(".woff") || p.endsWith(".woff2") || p.endsWith(".ttf")) return Rule.FONT;
        if (p.endsWith(".mp4") || p.endsWith(".webm") || p.endsWith(".mp3") || p.endsWith(".m4a")) return Rule.MEDIA;
        if (p.endsWith(".m3u8") || p.endsWith(".ts") || p.endsWith(".mpd") || p.endsWith(".m4s") || p.endsWith(".json") || p.endsWith(".xml")) return Rule.XHR;
        if (accept != null) {
            if (accept.startsWith("text/html")) return Rule.FRAME;
            if (accept.startsWith("text/css")) return Rule.STYLE;
            if (accept.startsWith("image/")) return Rule.IMAGE;
        }
        if (p.endsWith(".png") || p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".gif") || p.endsWith(".webp") || p.endsWith(".svg")) return Rule.IMAGE;
        return Rule.SCRIPT | Rule.XHR;
    }

    public boolean threat(String host) {
        Threats t = threats;
        return t != null && t.has(host) && !Hosts.inSet(host, allowed) && !Hosts.inSet(host, accepted);
    }

    public Verdict check(String url, int type, String srcHost) {
        String host = Hosts.of(url);
        if (host.isEmpty() || Hosts.inSet(host, allowed)) return Verdict.ALLOW;
        if (threat(host)) return new Verdict(true, null);
        if (srcHost != null && !srcHost.isEmpty() && Hosts.inSet(srcHost, offSites)) return Verdict.ALLOW;
        String u = url.toLowerCase(Locale.ROOT);
        int hs = u.indexOf("://") + 3, he = hs + host.length();
        boolean third = srcHost == null || srcHost.isEmpty() || !Hosts.sameSite(host, srcHost);
        Set<String> keys = Hosts.keys(srcHost);
        Acc a = new Acc();
        for (String h = host; ; ) {
            scan(byHost.get(h), u, hs, he, type, third, keys, a);
            int d = h.indexOf('.');
            if (d < 0) break;
            h = h.substring(d + 1);
        }
        Set<String> seen = new HashSet<String>();
        for (int i = 0, n = u.length(); i < n; ) {
            if (!tok(u.charAt(i))) { i++; continue; }
            int e = i;
            while (e < n && tok(u.charAt(e))) e++;
            if (e - i >= 2 && e - i < 80) {
                String t = u.substring(i, e);
                if (seen.add(t)) scan(byToken.get(t), u, hs, he, type, third, keys, a);
            }
            i = e;
        }
        for (String k : keys) scan(byDomain.get(k), u, hs, he, type, third, keys, a);
        scan(anyRules, u, hs, he, type, third, keys, a);
        if (a.block == null || a.exc && !a.important) return Verdict.ALLOW;
        return new Verdict(true, a.redirect);
    }

    private static final class Acc { Rule block; boolean exc, important; String redirect; int prio = Integer.MIN_VALUE; }

    private static void scan(Rule r, String u, int hs, int he, int type, boolean third, Set<String> keys, Acc a) {
        for (; r != null; r = r.next) {
            if (r.exception ? a.exc : a.block != null && r.redirect == null && !r.important) continue;
            if (!r.matches(u, hs, he, type, third, keys)) continue;
            if (r.exception) { a.exc = true; continue; }
            if (r.redirect != null && r.priority > a.prio) { a.redirect = r.redirect; a.prio = r.priority; }
            if (r.redirectRule) continue;
            a.block = r;
            a.important |= r.important;
        }
    }

    /** Is this whole host an ad or tracking server? */
    public boolean hostBlocked(String host) { return check("https://" + host + "/", Rule.SCRIPT, null).blocked; }

    public boolean popupBlocked(String url, String srcHost) {
        return check(url, Rule.POPUP | Rule.DOC, srcHost).blocked || hostBlocked(Hosts.of(url));
    }

    // ---------------------------------------------------------------- page protection

    private boolean flag(String url, String host, int f) {
        String u = url.toLowerCase(Locale.ROOT);
        int hs = u.indexOf("://") + 3;
        Set<String> k = Hosts.keys(host);
        for (String h = host; ; ) {
            for (Rule r = byHost.get(h); r != null; r = r.next)
                if (r.exception && r.matches(u, hs, hs + host.length(), f, false, k)) return true;
            int d = h.indexOf('.');
            if (d < 0) break;
            h = h.substring(d + 1);
        }
        for (String d : k) for (Rule r = byDomain.get(d); r != null; r = r.next)
            if (r.exception && r.matches(u, hs, hs + host.length(), f, false, k)) return true;
        return false;
    }

    public boolean genericAllowed(String url, String host) { return !isOff(host) && !flag(url, host, Rule.GHIDE | Rule.EHIDE); }

    /** Scriptlet calls for this page: each entry is name followed by its arguments. */
    public List<List<String>> scriptletsFor(String host) {
        List<List<String>> out = new ArrayList<List<String>>();
        if (isOff(host)) return out;
        Set<String> k = Hosts.keys(host), ex = new HashSet<String>(), seen = new LinkedHashSet<String>();
        for (String d : k) { Set<String> s = jsEx.get(d); if (s != null) ex.addAll(s); }
        if (ex.contains("")) return out;
        for (String d : k) { List<String> l = js.get(d); if (l != null) for (String x : l) if (!ex.contains(x)) seen.add(x); }
        for (String x : seen) {
            List<String> a = args(x);
            Scriptlet s = scriptlets.get(a.get(0));
            if (s == null) s = scriptlets.get(a.get(0) + ".js");
            if (s == null || s.name.endsWith(".fn")) continue;
            a.set(0, s.name);
            out.add(a);
        }
        return out;
    }

    /** Splits on commas that are not escaped or quoted. */
    static List<String> args(String s) {
        List<String> out = new ArrayList<String>();
        int i = 0, n = s.length();
        while (i <= n) {
            while (i < n && s.charAt(i) == ' ') i++;
            char q = i < n ? s.charAt(i) : 0;
            if (q == '\'' || q == '"' || q == '`') {
                int e = i + 1;
                while (e < n && !(s.charAt(e) == q && s.charAt(e - 1) != '\\')) e++;
                int c = e + 1;
                while (c < n && s.charAt(c) == ' ') c++;
                if (e < n && (c >= n || s.charAt(c) == ',')) {
                    out.add(s.substring(i + 1, e).replace("\\" + q, "" + q));
                    if (c >= n) return out;
                    i = c + 1;
                    continue;
                }
            }
            StringBuilder b = new StringBuilder();
            while (i < n && s.charAt(i) != ',') {
                if (s.charAt(i) == '\\' && i + 1 < n && s.charAt(i + 1) == ',') i++;
                b.append(s.charAt(i++));
            }
            out.add(b.toString().trim());
            if (i >= n) return out;
            i++;
        }
        return out;
    }

    private static void rule(StringBuilder b, String r) {
        int c = r.indexOf('\u0003');
        if (c < 0) b.append(r).append("{display:none!important}\n");
        else b.append(r, 0, c).append('{').append(r, c + 1, r.length()).append("}\n");
    }

    private Set<String> cosExceptions(Set<String> k) {
        Set<String> ex = new HashSet<String>(genericEx);
        for (String d : k) { Set<String> s = cosEx.get(d); if (s != null) ex.addAll(s); }
        return ex;
    }

    public String cssFor(String url, String host) {
        if (isOff(host)) return "";
        Set<String> k = Hosts.keys(host);
        StringBuilder b = new StringBuilder();
        for (String d : k) { List<String> l = hidden.get(d); if (l != null) for (String s : l) rule(b, s); }
        if (flag(url, host, Rule.EHIDE)) return b.toString();
        Set<String> ex = cosExceptions(k);
        if (!flag(url, host, Rule.SHIDE))
            for (String d : k) { List<String> l = cos.get(d); if (l != null) for (String s : l) if (!ex.contains(s)) rule(b, s); }
        if (!flag(url, host, Rule.GHIDE)) for (String s : genericHigh) if (!ex.contains(s)) rule(b, s);
        return b.toString();
    }

    /** Generic hiding rules for the class (".x") and id ("#x") names actually on the page. */
    public String cssForTokens(String host, Iterable<String> tokens) {
        Set<String> ex = cosExceptions(Hosts.keys(host));
        StringBuilder b = new StringBuilder();
        for (String t : tokens) { List<String> l = generic.get(t); if (l != null) for (String s : l) if (!ex.contains(s)) rule(b, s); }
        return b.toString();
    }

    /** JavaScript that defines the given scriptlets (null = all) as `F`, name to function. */
    public String library(Set<String> names) {
        Set<Scriptlet> need = new HashSet<Scriptlet>();
        if (names == null) need.addAll(order); else for (String n : names) close(scriptlets.get(n), need);
        StringBuilder b = new StringBuilder("const scriptletGlobals={};\n"), m = new StringBuilder("const F={");
        for (Scriptlet s : order) if (need.contains(s)) {
            b.append(s.code).append(";\n");
            if (!s.name.endsWith(".fn")) m.append(quote(s.name)).append(':').append(s.fn).append(',');
        }
        return b.append(m).append("};\n").toString();
    }

    private void close(Scriptlet s, Set<Scriptlet> need) {
        if (s == null || !need.add(s)) return;
        for (String d : s.deps) close(scriptlets.get(d), need);
    }

    /** JSON/JS string literal, ASCII only and safe inside a script element. */
    public static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32 || c > 126 || c == '<' || c == '>') b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    public static String json(List<List<String>> calls) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < calls.size(); i++) {
            b.append(i > 0 ? ",[" : "[");
            for (int j = 0; j < calls.get(i).size(); j++) b.append(j > 0 ? "," : "").append(quote(calls.get(i).get(j)));
            b.append(']');
        }
        return b.append(']').toString();
    }

    // ---------------------------------------------------------------- stand-ins

    public static final class StandIn { public String mime; public byte[] body; }

    /** A harmless successful answer for a blocked request. */
    public StandIn standIn(String redirect, String url, int type) {
        String n = redirect;
        if (n == null || n.equals("empty")) {
            String p = url.toLowerCase(Locale.ROOT);
            int q = p.indexOf('?');
            if (q >= 0) p = p.substring(0, q);
            if (type == Rule.IMAGE) n = "1x1.gif";
            else if (type == Rule.STYLE) n = "noop.css";
            else if (type == Rule.FRAME || type == Rule.DOC) n = "noop.html";
            else if (type == Rule.SCRIPT || p.endsWith(".js")) n = "noop.js";
            else if (type == Rule.MEDIA) n = "noop-1s.mp4";
            else if (p.contains("vast")) n = "noop-vast3.xml";
            else if (p.contains("vmap")) n = "noop-vmap1.xml";
            else if (p.endsWith(".json")) n = "noop.json";
            else n = "noop.txt";
        }
        StandIn s = new StandIn();
        s.mime = n.endsWith(".js") ? "text/javascript" : n.endsWith(".gif") ? "image/gif" : n.endsWith(".png") ? "image/png" : n.endsWith(".css") ? "text/css"
                : n.endsWith(".html") ? "text/html" : n.endsWith(".mp4") ? "video/mp4" : n.endsWith(".mp3") ? "audio/mpeg" : n.endsWith(".xml") ? "text/xml"
                : n.endsWith(".json") ? "application/json" : "text/plain";
        s.body = resCache.get(n);
        if (s.body == null) {
            try { s.body = bytes(src.open("res/" + n)); } catch (IOException e) { s.body = new byte[0]; }
            resCache.put(n, s.body);
        }
        return s;
    }

    // ---------------------------------------------------------------- io

    public static byte[] bytes(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        } finally { in.close(); }
    }

    public static String text(InputStream in) throws IOException { return new String(bytes(in), "UTF-8"); }

    static List<String> lines(InputStream in) throws IOException {
        List<String> l = new ArrayList<String>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        try { for (String s; (s = r.readLine()) != null; ) if (!s.isEmpty()) l.add(s); } finally { r.close(); }
        return l;
    }
}
