// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** Filter engine: decides what to block, what to replace, and what to run or hide on a page. */
public class Engine {
    public interface Source { System.IO.Stream open(string name) ; }

    public class Verdict {
        public static Verdict ALLOW = new Verdict(false, null);
        public bool blocked;
        public string redirect;      // canonical stand-in name or null
        internal Verdict(bool b, string r) { blocked = b; redirect = r; }
    }

    internal class Scriptlet { internal string name, fn, code; internal string[] deps; }

    internal Source src;
    internal JMap<string, Rule> byHost = new JMap<string, Rule>(1 << 17);
    internal JMap<string, Rule> byToken = new JMap<string, Rule>(1 << 13);
    internal JMap<string, Rule> byDomain = new JMap<string, Rule>(1 << 12);
    internal Rule anyRules;
    internal JMap<string, JList<string>> cos = new JMap<string, JList<string>>(1 << 15);
    internal JMap<string, JSet<string>> cosEx = new JMap<string, JSet<string>>();
    internal JMap<string, JList<string>> js = new JMap<string, JList<string>>(1 << 13);
    internal JMap<string, JSet<string>> jsEx = new JMap<string, JSet<string>>();
    internal JMap<string, JList<string>> generic = new JMap<string, JList<string>>(1 << 14);
    internal JList<string> genericHigh = new JList<string>();
    internal JSet<string> genericEx = new JSet<string>();
    internal JMap<string, Scriptlet> scriptlets = new JMap<string, Scriptlet>();
    internal JList<Scriptlet> order = new JList<Scriptlet>();
    internal JMap<string, string> resAlias = new JMap<string, string>();
    internal JMap<string, byte[]> resCache = (new JMap<string, byte[]>());
    internal JSet<string> allowed = new JSet<string>();
    internal JSet<string> offSites = new JSet<string>();
    public Links links = new Links();
    /** Known dangerous sites, or null when the check is off. */
    public Threats threats;
    /** Dangerous sites the person chose to open anyway. Forgotten when the app closes. */
    public static JSet<string> accepted = (new JSet<string>());
    internal JSet<string> bad = new JSet<string>();
    public int ruleCount;

    public Engine(Source assets)  {
        src = assets;
        foreach (string line_ in lines(assets.open("resindex.txt"))) { string line = line_;
            string[] p = line.split("\t");
            foreach (string a in p) resAlias.put(a, p[0]);
        }
        foreach (string rec_ in text(assets.open("scriptlets.dat")).split("\u0001")) { string rec = rec_;
            string[] f = rec.split("\u0002", -1);
            Scriptlet s = new Scriptlet();
            s.name = f[0]; s.deps = f[2].isEmpty() ? new string[0] : f[2].split(","); s.fn = f[3]; s.code = f[4];
            order.add(s);
            scriptlets.put(s.name, s);
            if (!f[1].isEmpty()) foreach (string a in f[1].split(",")) scriptlets.put(a, s);
        }
    }

    // ---------------------------------------------------------------- loading

    public void load(JList<string> texts) {
        JList<JList<string>> all = new JList<JList<string>>();
        foreach (string t in texts) all.add(preprocess(t));
        foreach (JList<string> l in all) foreach (string s in l)
            if (s.endsWith("badfilter")) bad.add(s.replace(",badfilter", "").replace("$badfilter", ""));
        foreach (JList<string> l in all) foreach (string s in l) if (!s.endsWith("badfilter") && !bad.contains(s)) add(s);
        bad = new JSet<string>();
    }

    internal static JList<string> preprocess(string t) {
        JList<string> @out = new JList<string>();
        JList<bool> st = new JList<bool>();
        int i = 0, n = t.Length;
        while (i < n) {
            int e = t.indexOf('\n', i);
            if (e < 0) e = n;
            string s = t.substring(i, e).trim();
            i = e + 1;
            if (s.isEmpty()) continue;
            if (s.startsWith("!#if")) { st.add(cond(s.substring(4).trim())); continue; }
            if (s.startsWith("!#else")) { if (!st.isEmpty()) st.add(!st.remove(st.size() - 1)); continue; }
            if (s.startsWith("!#endif")) { if (!st.isEmpty()) st.remove(st.size() - 1); continue; }
            if (st.contains(false)) continue;
            char c = s.charAt(0);
            if (c == '!' || c == '[' || s.startsWith("# ")) continue;
            @out.add(s);
        }
        return @out;
    }

    /** Lists have parts meant for phones or for computers only. Set before loading. */
    public static bool mobile = true;

    internal static bool cond(string e) {
        foreach (string o_ in e.split("\\|\\|")) { string o = o_;
            bool and = true;
            foreach (string a_ in o.split("&&")) { string a = a_;
                a = a.trim().replace("(", "").replace(")", "");
                bool neg = a.startsWith("!");
                if (neg) a = a.substring(1).trim();
                bool v = a.equals("env_chromium") || a.equals("env_mobile") && mobile || a.equals("ext_ublock") || a.equals("true")
                        || a.equals("cap_user_stylesheet");
                and &= v != neg;
            }
            if (and) return true;
        }
        return false;
    }

    internal void add(string s) {
        int h = s.indexOf('#');
        while (h >= 0 && h + 1 < s.Length) {
            if (s.startsWith("##", h)) { cosmetic(s.substring(0, h), s.substring(h + 2), false); return; }
            if (s.startsWith("#@#", h)) { cosmetic(s.substring(0, h), s.substring(h + 3), true); return; }
            if (s.startsWith("#?#", h)) { cosmetic(s.substring(0, h), s.substring(h + 3), false); return; }
            if (s.startsWith("#$#", h) || s.startsWith("#%#", h) || s.startsWith("#@$#", h) || s.startsWith("#@?#", h)) return;
            h = s.indexOf('#', h + 1);
        }
        network(s);
    }

    internal static string[] PROC = {":has-text(", ":upward(", ":xpath(", ":matches-", ":min-text-length(", ":watch-attr", ":remove(",
            ":remove-attr(", ":remove-class(", ":others(", ":nth-ancestor(", ":-abp-", ":shadow(", ":contains(", ":if(", ":if-not(", "{"};
    /** Names pages use as bait. Hiding these is what gives a blocker away, so they are left visible. */
    internal static JSet<string> BAIT = new JSet<string>(Arrays.asList(
            ".adsbox", ".ad-banner", ".adbanner", ".banner-ads", ".banner_ads", ".banner-ad", ".banner_ad", ".text-ad", ".textAd", ".text_ad",
            ".text_ads", ".text-ads", ".text-ad-links", ".textads", ".pub_300x250", ".pub_300x250m", ".pub_728x90", ".ad-text", ".adBanner",
            ".ad-placement", ".ad-placeholder", ".adsbygoogle", "ins.adsbygoogle", ".ad", ".ads", "#ad", "#ads", ".advertisement", ".Ad-Container",
            ".AdSense", ".sponsored-text", "#adBanner", "#ad-banner", "#banner_ad", "#adsbox", ".ad-box", ".ad_box", ".adBox", ".ad-zone", ".ad-space",
            ".adSense", ".doubleclick", ".ad-unit", ".ad_unit", "#google_ads", "#adContent", "#ad_banner", "#AdHeader", "#AdContainer", "#detect"));

    internal void cosmetic(string doms, string sel, bool exc) {
        sel = sel.trim();
        if (sel.isEmpty() || sel.charAt(0) == '^') return;
        if (sel.startsWith("+js(") && sel.endsWith(")")) {
            string a = sel.substring(4, sel.Length - 1).trim();
            if (doms.isEmpty()) return;
            foreach (string d_ in doms.split(",")) { string d = d_;
                d = d.trim().toLowerCase(Locale.ROOT);
                if (d.isEmpty() || d.charAt(0) == '/') continue;
                bool neg = d.charAt(0) == '~';
                if (neg) d = d.substring(1);
                if (exc || neg) putSet(jsEx, d, a); else put(js, d, a);
            }
            ruleCount++;
            return;
        }
        string css = null;
        int st = sel.lastIndexOf(":style(");
        if (st > 0 && sel.endsWith(")")) { css = sel.substring(st + 7, sel.Length - 1); sel = sel.substring(0, st); }
        foreach (string p in PROC) if (sel.contains(p)) return;
        string rule = css == null ? sel : sel + "\u0003" + css;
        ruleCount++;
        bool positive = false;
        if (!doms.isEmpty()) foreach (string d_ in doms.split(",")) { string d = d_;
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
            while (e < sel.Length && (char.IsLetterOrDigit(sel.charAt(e)) || sel.charAt(e) == '-' || sel.charAt(e) == '_')) e++;
            if (e > 1 && (e == sel.Length || sel.charAt(e) != '\\')) { put(generic, sel.substring(0, e), sel); return; }
        }
        genericHigh.add(rule);
    }

    internal static void put(JMap<string, JList<string>> m, string k, string v) {
        JList<string> l = m.get(k);
        if (l == null) m.put(k, l = new JList<string>(2));
        l.add(v);
    }

    internal static void putSet(JMap<string, JSet<string>> m, string k, string v) {
        JSet<string> l = m.get(k);
        if (l == null) m.put(k, l = new JSet<string>());
        l.add(v);
    }

    internal static int optionsAt(string s) {
        int from = s.Length;
        while (true) {
            int d = s.lastIndexOf('$', from - 1);
            if (d < 0) return -1;
            if (d + 1 < s.Length) {
                char c = s.charAt(d + 1);
                if (c == '~' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                    int e = d + 1;
                    while (e < s.Length && (char.IsLetterOrDigit(s.charAt(e)) || s.charAt(e) == '-' || s.charAt(e) == '_' || s.charAt(e) == '~')) e++;
                    if (e == s.Length || s.charAt(e) == ',' || s.charAt(e) == '=') return d;
                }
            }
            from = d;
            if (d == 0) return -1;
        }
    }

    internal void network(string s) {
        if (s.contains("removeparam")) { links.rule(s); return; }
        Rule r = new Rule();
        if (s.startsWith("@@")) { r.exception = true; s = s.substring(2); }
        int o = s.Length > 1 && s.charAt(0) == '/' && s.endsWith("/") ? -1 : optionsAt(s);
        if (o >= 0) {
            if (!options(r, s.substring(o + 1))) return;
            s = s.substring(0, o);
        }
        if (s.Length > 2 && s.charAt(0) == '/' && s.endsWith("/")) {
            r.regexSrc = s.substring(1, s.Length - 1);
            r.pat = "";
        } else {
            s = s.toLowerCase(Locale.ROOT);
            if (s.startsWith("||")) { r.hostAnchor = true; s = s.substring(2); }
            else if (s.startsWith("|")) { r.startAnchor = true; s = s.substring(1); }
            if (s.endsWith("|")) { r.endAnchor = true; s = s.substring(0, s.Length - 1); }
            while (!r.hostAnchor && !r.startAnchor && s.startsWith("*")) s = s.substring(1);
            while (!r.endAnchor && s.endsWith("*")) s = s.substring(0, s.Length - 1);
            if (s.Length < 4 && r.@in == null && !s.isEmpty() && !r.hostAnchor) return;
            if (s.isEmpty() && r.@in == null && !r.redirectRule) return;
            // bare "example.com" lines are host rules
            if (o < 0 && !r.hostAnchor && !r.startAnchor && s.matches("[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}")) { r.hostAnchor = true; s += "^"; }
            r.pat = s;
        }
        ruleCount++;
        if (r.hostAnchor) {
            int e = 0;
            while (e < r.pat.Length && (char.IsLetterOrDigit(r.pat.charAt(e)) || r.pat.charAt(e) == '-' || r.pat.charAt(e) == '.' || r.pat.charAt(e) == '_')) e++;
            if (e > 0 && e < r.pat.Length && (r.pat.charAt(e) == '^' || r.pat.charAt(e) == '/' || r.pat.charAt(e) == ':')) {
                chain(byHost, r.pat.substring(0, e), r);
                return;
            }
        }
        string t = r.regexSrc == null ? token(r) : null;
        if (t != null) { chain(byToken, t, r); return; }
        if (r.@in != null) {
            foreach (string d in r.@in) { Rule c = r.@in.Length == 1 ? r : copy(r); chain(byDomain, d, c); }
            return;
        }
        r.next = anyRules;
        anyRules = r;
    }

    internal static Rule copy(Rule r) {
        Rule c = new Rule();
        c.pat = r.pat; c.hostAnchor = r.hostAnchor; c.startAnchor = r.startAnchor; c.endAnchor = r.endAnchor; c.types = r.types; c.party = r.party;
        c.@in = r.@in; c.ex = r.ex; c.important = r.important; c.exception = r.exception; c.redirectRule = r.redirectRule; c.redirect = r.redirect;
        c.priority = r.priority; c.regexSrc = r.regexSrc;
        return c;
    }

    internal static void chain(JMap<string, Rule> m, string k, Rule r) { r.next = m.get(k); m.put(k, r); }

    internal static bool tok(char c) { return c >= 'a' && c <= 'z' || c >= '0' && c <= '9'; }
    internal static JSet<string> COMMON = new JSet<string>(Arrays.asList("http", "https", "www", "com", "js", "net", "org", "php", "html"));

    internal static string token(Rule r) {
        string p = r.pat, best = null;
        for (int i = 0; i < p.Length; ) {
            if (!tok(p.charAt(i))) { i++; continue; }
            int e = i;
            while (e < p.Length && tok(p.charAt(e))) e++;
            bool left = i > 0 ? p.charAt(i - 1) != '*' : r.hostAnchor || r.startAnchor;
            bool right = e < p.Length ? p.charAt(e) != '*' : r.endAnchor;
            if (left && right && e - i >= 2) {
                string t = p.substring(i, e);
                if (!COMMON.contains(t) && (best == null || t.Length > best.Length)) best = t;
            }
            i = e;
        }
        return best;
    }

    internal bool options(Rule r, string opts) {
        int pos = 0, neg = 0;
        foreach (string o_ in opts.split(",")) { string o = o_;
            o = o.trim();
            if (o.isEmpty() || o.matches("_+")) continue;
            bool no = o.charAt(0) == '~';
            if (no) o = o.substring(1);
            string v = null;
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
                JList<string> @in = new JList<string>(), ex = new JList<string>();
                foreach (string d_ in v.toLowerCase(Locale.ROOT).split("\\|")) { string d = d_;
                    if (d.isEmpty() || d.charAt(0) == '/') continue;
                    if (d.charAt(0) == '~') ex.add(d.substring(1)); else @in.add(d);
                }
                if (@in.isEmpty() && ex.isEmpty()) return false;
                if (!@in.isEmpty()) r.@in = @in.toArray(new string[0]);
                if (!ex.isEmpty()) r.ex = ex.toArray(new string[0]);
            } else if ((o.equals("redirect") || o.equals("redirect-rule") || o.equals("rewrite")) && v != null) {
                int c = v.lastIndexOf(':');
                if (c > 0 && v.substring(c + 1).matches("-?\\d+")) { r.priority = int.Parse(v.substring(c + 1)); v = v.substring(0, c); }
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
    public void setUser(JSet<string> allow, JSet<string> off) { allowed = new JSet<string>(allow); offSites = new JSet<string>(off); }
    internal JMap<string, JList<string>> hidden = new JMap<string, JList<string>>();
    /** Things the person chose to hide: "host TAB selector". */
    public void setHidden(JList<string> items) {
        JMap<string, JList<string>> m = new JMap<string, JList<string>>();
        foreach (string s in items) { int t = s.indexOf('\t'); if (t > 0 && s.indexOf('{') < 0) put(m, s.substring(0, t), s.substring(t + 1)); }
        hidden = m;
    }
    public bool isOff(string host) { return Hosts.inSet(host, offSites); }

    // ---------------------------------------------------------------- matching

    public static int typeOf(string url, string dest, string accept) {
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
        string p = (q < 0 ? url : url.substring(0, q)).toLowerCase(Locale.ROOT);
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

    public bool threat(string host) {
        Threats t = threats;
        return t != null && t.has(host) && !Hosts.inSet(host, allowed) && !Hosts.inSet(host, accepted);
    }

    public Verdict check(string url, int type, string srcHost) {
        string host = Hosts.of(url);
        if (host.isEmpty() || Hosts.inSet(host, allowed)) return Verdict.ALLOW;
        if (threat(host)) return new Verdict(true, null);
        if (srcHost != null && !srcHost.isEmpty() && Hosts.inSet(srcHost, offSites)) return Verdict.ALLOW;
        string u = url.toLowerCase(Locale.ROOT);
        int hs = u.indexOf("://") + 3, he = hs + host.Length;
        bool third = srcHost == null || srcHost.isEmpty() || !Hosts.sameSite(host, srcHost);
        JSet<string> keys = Hosts.keys(srcHost);
        Acc a = new Acc();
        for (string h = host; ; ) {
            scan(byHost.get(h), u, hs, he, type, third, keys, a);
            int d = h.indexOf('.');
            if (d < 0) break;
            h = h.substring(d + 1);
        }
        JSet<string> seen = new JSet<string>();
        for (int i = 0, n = u.Length; i < n; ) {
            if (!tok(u.charAt(i))) { i++; continue; }
            int e = i;
            while (e < n && tok(u.charAt(e))) e++;
            if (e - i >= 2 && e - i < 80) {
                string t = u.substring(i, e);
                if (seen.add(t)) scan(byToken.get(t), u, hs, he, type, third, keys, a);
            }
            i = e;
        }
        foreach (string k in keys) scan(byDomain.get(k), u, hs, he, type, third, keys, a);
        scan(anyRules, u, hs, he, type, third, keys, a);
        if (a.block == null || a.exc && !a.important) return Verdict.ALLOW;
        return new Verdict(true, a.redirect);
    }

    internal class Acc { internal Rule block; internal bool exc, important; internal string redirect; internal int prio = int.MinValue; }

    internal static void scan(Rule r, string u, int hs, int he, int type, bool third, JSet<string> keys, Acc a) {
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
    public bool hostBlocked(string host) { return check("https://" + host + "/", Rule.SCRIPT, null).blocked; }

    public bool popupBlocked(string url, string srcHost) {
        return check(url, Rule.POPUP | Rule.DOC, srcHost).blocked || hostBlocked(Hosts.of(url));
    }

    // ---------------------------------------------------------------- page protection

    internal bool flag(string url, string host, int f) {
        string u = url.toLowerCase(Locale.ROOT);
        int hs = u.indexOf("://") + 3;
        JSet<string> k = Hosts.keys(host);
        for (string h = host; ; ) {
            for (Rule r = byHost.get(h); r != null; r = r.next)
                if (r.exception && r.matches(u, hs, hs + host.Length, f, false, k)) return true;
            int d = h.indexOf('.');
            if (d < 0) break;
            h = h.substring(d + 1);
        }
        foreach (string d in k) for (Rule r = byDomain.get(d); r != null; r = r.next)
            if (r.exception && r.matches(u, hs, hs + host.Length, f, false, k)) return true;
        return false;
    }

    public bool genericAllowed(string url, string host) { return !isOff(host) && !flag(url, host, Rule.GHIDE | Rule.EHIDE); }

    /** Scriptlet calls for this page: each entry is name followed by its arguments. */
    public JList<JList<string>> scriptletsFor(string host) {
        JList<JList<string>> @out = new JList<JList<string>>();
        if (isOff(host)) return @out;
        JSet<string> k = Hosts.keys(host), ex = new JSet<string>(), seen = new JSet<string>();
        foreach (string d in k) { JSet<string> s = jsEx.get(d); if (s != null) ex.addAll(s); }
        if (ex.contains("")) return @out;
        foreach (string d in k) { JList<string> l = js.get(d); if (l != null) foreach (string x in l) if (!ex.contains(x)) seen.add(x); }
        foreach (string x_ in seen) { string x = x_;
            JList<string> a = args(x);
            Scriptlet s = scriptlets.get(a.get(0));
            if (s == null) s = scriptlets.get(a.get(0) + ".js");
            if (s == null || s.name.endsWith(".fn")) continue;
            a.set(0, s.name);
            @out.add(a);
        }
        return @out;
    }

    /** Splits on commas that are not escaped or quoted. */
    internal static JList<string> args(string s) {
        JList<string> @out = new JList<string>();
        int i = 0, n = s.Length;
        while (i <= n) {
            while (i < n && s.charAt(i) == ' ') i++;
            char q = i < n ? s.charAt(i) : '\0';
            if (q == '\'' || q == '"' || q == '`') {
                int e = i + 1;
                while (e < n && !(s.charAt(e) == q && s.charAt(e - 1) != '\\')) e++;
                int c = e + 1;
                while (c < n && s.charAt(c) == ' ') c++;
                if (e < n && (c >= n || s.charAt(c) == ',')) {
                    @out.add(s.substring(i + 1, e).replace("\\" + q, "" + q));
                    if (c >= n) return @out;
                    i = c + 1;
                    continue;
                }
            }
            StringBuilder b = new StringBuilder();
            while (i < n && s.charAt(i) != ',') {
                if (s.charAt(i) == '\\' && i + 1 < n && s.charAt(i + 1) == ',') i++;
                b.append(s.charAt(i++));
            }
            @out.add(b.toString().trim());
            if (i >= n) return @out;
            i++;
        }
        return @out;
    }

    internal static void rule(StringBuilder b, string r) {
        int c = r.indexOf('\u0003');
        if (c < 0) b.append(r).append("{display:none!important}\n");
        else b.append(r, 0, c).append('{').append(r, c + 1, r.Length).append("}\n");
    }

    internal JSet<string> cosExceptions(JSet<string> k) {
        JSet<string> ex = new JSet<string>(genericEx);
        foreach (string d in k) { JSet<string> s = cosEx.get(d); if (s != null) ex.addAll(s); }
        return ex;
    }

    public string cssFor(string url, string host) {
        if (isOff(host)) return "";
        JSet<string> k = Hosts.keys(host);
        StringBuilder b = new StringBuilder();
        foreach (string d in k) { JList<string> l = hidden.get(d); if (l != null) foreach (string s in l) rule(b, s); }
        if (flag(url, host, Rule.EHIDE)) return b.toString();
        JSet<string> ex = cosExceptions(k);
        if (!flag(url, host, Rule.SHIDE))
            foreach (string d in k) { JList<string> l = cos.get(d); if (l != null) foreach (string s in l) if (!ex.contains(s)) rule(b, s); }
        if (!flag(url, host, Rule.GHIDE)) foreach (string s in genericHigh) if (!ex.contains(s)) rule(b, s);
        return b.toString();
    }

    /** Generic hiding rules for the class (".x") and id ("#x") names actually on the page. */
    public string cssForTokens(string host, JList<string> tokens) {
        JSet<string> ex = cosExceptions(Hosts.keys(host));
        StringBuilder b = new StringBuilder();
        foreach (string t in tokens) { JList<string> l = generic.get(t); if (l != null) foreach (string s in l) if (!ex.contains(s)) rule(b, s); }
        return b.toString();
    }

    /** JavaScript that defines the given scriptlets (null = all) as `F`, name to function. */
    public string library(JSet<string> names) {
        JSet<Scriptlet> need = new JSet<Scriptlet>();
        if (names == null) need.addAll(order); else foreach (string n in names) close(scriptlets.get(n), need);
        StringBuilder b = new StringBuilder("const scriptletGlobals={};\n"), m = new StringBuilder("const F={");
        foreach (Scriptlet s in order) if (need.contains(s)) {
            b.append(s.code).append(";\n");
            if (!s.name.endsWith(".fn")) m.append(quote(s.name)).append(':').append(s.fn).append(',');
        }
        return b.append(m).append("};\n").toString();
    }

    internal void close(Scriptlet s, JSet<Scriptlet> need) {
        if (s == null || !need.add(s)) return;
        foreach (string d in s.deps) close(scriptlets.get(d), need);
    }

    /** JSON/JS string literal, ASCII only and safe inside a script element. */
    public static string quote(string s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.Length; i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32 || c > 126 || c == '<' || c == '>') b.append(JString.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    public static string json(JList<JList<string>> calls) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < calls.size(); i++) {
            b.append(i > 0 ? ",[" : "[");
            for (int j = 0; j < calls.get(i).size(); j++) b.append(j > 0 ? "," : "").append(quote(calls.get(i).get(j)));
            b.append(']');
        }
        return b.append(']').toString();
    }

    // ---------------------------------------------------------------- stand-ins

    public class StandIn { public string mime; public byte[] body; }

    /** A harmless successful answer for a blocked request. */
    public StandIn standIn(string redirect, string url, int type) {
        string n = redirect;
        if (n == null || n.equals("empty")) {
            string p = url.toLowerCase(Locale.ROOT);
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
            try { s.body = bytes(src.open("res/" + n)); } catch (System.IO.IOException e) { s.body = new byte[0]; }
            resCache.put(n, s.body);
        }
        return s;
    }

    // ---------------------------------------------------------------- io

    public static byte[] bytes(System.IO.Stream @in)  {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = @in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        } finally { @in.close(); }
    }

    public static string text(System.IO.Stream @in)  { return Encoding.UTF8.GetString(bytes(@in)); }

    internal static JList<string> lines(System.IO.Stream @in)  {
        JList<string> l = new JList<string>();
        BufferedReader r = new BufferedReader(new InputStreamReader(@in, "UTF-8"));
        try { for (string s; (s = r.readLine()) != null; ) if (!s.isEmpty()) l.add(s); } finally { r.close(); }
        return l;
    }
}

}
