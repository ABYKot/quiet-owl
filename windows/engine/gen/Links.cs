// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** Removes codes that only follow people from one site to another. Names come from the filter lists ("removeparam"). */
public class Links {
    internal JSet<string> any = new JSet<string>(Arrays.asList("utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id", "utm_name",
            "utm_cid", "utm_reader", "utm_viz_id", "utm_pubreferrer", "utm_swu", "utm_social", "utm_brand", "utm_source_platform", "utm_creative_format",
            "utm_marketing_tactic", "fbclid", "gclid", "msclkid", "igshid"));
    internal JMap<string, JSet<string>> per = new JMap<string, JSet<string>>();
    internal JSet<string> never = new JSet<string>();

    internal Links() { put("youtube.com", "si"); put("x.com", "t"); put("twitter.com", "t"); }

    /** One filter line that contains "removeparam". Lines that need more than a site and a name are skipped. */
    internal void rule(string s) {
        bool exc = s.startsWith("@@");
        if (exc) s = s.substring(2);
        int o = s.lastIndexOf('$', s.indexOf("removeparam"));
        if (o < 0) return;
        string pat = s.substring(0, o), name = null, to = null;
        bool doc = false, other = false;
        foreach (string x_ in s.substring(o + 1).split(",")) { string x = x_;
            if (x.startsWith("removeparam=")) name = x.substring(12);
            else if (x.equals("removeparam")) name = "";
            else if (x.startsWith("to=")) to = x.substring(3);
            else if (x.equals("doc") || x.equals("document")) doc = true;
            else other = true;
        }
        string host = null, path = "";
        if (pat.startsWith("||")) {
            int e = 2;
            while (e < pat.Length && "^/?".indexOf(pat.charAt(e)) < 0) e++;
            host = pat.substring(2, e);
            string rest = pat.substring(e);
            if (rest.matches("(/[A-Za-z0-9_\\-]+)+/")) path = rest;
            else if (!exc && !rest.matches("\\^?\\*?")) return;
            if (host.isEmpty() || host.replaceFirst("\\.\\*$", "").indexOf('*') >= 0) return;
        } else if (!pat.isEmpty() && !pat.equals("*")) return;
        if (exc) { if (host != null && (name == null || name.isEmpty())) never.add(host); return; }
        if (other && !doc || name == null || name.isEmpty() || !name.matches("[A-Za-z0-9_.\\-]+")) return;
        if (other) return;
        if (to != null) foreach (string t in to.split("\\|")) { if (!t.startsWith("~") && !t.startsWith("/")) put(t, path + name); }
        else if (host != null) put(host, path + name);
        else any.add(name);
    }

    internal void put(string host, string name) {
        JSet<string> s = per.get(host);
        if (s == null) per.put(host, s = new JSet<string>());
        s.add(name);
    }

    /** A name that only counts below a certain path, kept as "/path/name". */
    internal static bool part(JSet<string> s, string path, string n) {
        for (int i = path.indexOf('/', 1); i > 0; i = path.indexOf('/', i + 1)) if (s.contains(path.substring(0, i + 1) + n)) return true;
        return false;
    }

    /** The same address without tracking codes, or the very same string when there are none. */
    public string clean(string u) {
        int q = u.indexOf('?');
        if (q < 0) return u;
        int f = u.indexOf('#');
        if (f >= 0 && f < q) return u;
        string tail = f < 0 ? "" : u.substring(f), query = u.substring(q + 1, f < 0 ? u.Length : f);
        JSet<string> keys = Hosts.keys(Hosts.of(u));
        foreach (string k in keys) if (never.contains(k)) return u;
        int at = u.indexOf('/', u.indexOf("://") + 3);
        string path = at < 0 || at > q ? "/" : u.substring(at, q);
        StringBuilder b = new StringBuilder();
        bool cut = false;
        foreach (string p_ in query.split("&", -1)) { string p = p_;
            int e = p.indexOf('=');
            string n = e < 0 ? p : p.substring(0, e);
            bool drop = any.contains(n);
            if (!drop) foreach (string k in keys) { JSet<string> s = per.get(k); if (s != null && (s.contains(n) || part(s, path, n))) { drop = true; break; } }
            if (drop) { cut = true; continue; }
            if (b.Length > 0) b.append('&');
            b.append(p);
        }
        if (!cut) return u;
        return u.substring(0, q) + (b.Length > 0 ? "?" + b : "") + tail;
    }
}

}
