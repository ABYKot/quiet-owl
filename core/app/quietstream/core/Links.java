package app.quietstream.core;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Removes codes that only follow people from one site to another. Names come from the filter lists ("removeparam"). */
public final class Links {
    private final Set<String> any = new HashSet<String>(Arrays.asList("utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id", "utm_name",
            "utm_cid", "utm_reader", "utm_viz_id", "utm_pubreferrer", "utm_swu", "utm_social", "utm_brand", "utm_source_platform", "utm_creative_format",
            "utm_marketing_tactic", "fbclid", "gclid", "msclkid", "igshid"));
    private final Map<String, Set<String>> per = new HashMap<String, Set<String>>();
    private final Set<String> never = new HashSet<String>();

    Links() { put("youtube.com", "si"); put("x.com", "t"); put("twitter.com", "t"); }

    /** One filter line that contains "removeparam". Lines that need more than a site and a name are skipped. */
    void rule(String s) {
        boolean exc = s.startsWith("@@");
        if (exc) s = s.substring(2);
        int o = s.lastIndexOf('$', s.indexOf("removeparam"));
        if (o < 0) return;
        String pat = s.substring(0, o), name = null, to = null;
        boolean doc = false, other = false;
        for (String x : s.substring(o + 1).split(",")) {
            if (x.startsWith("removeparam=")) name = x.substring(12);
            else if (x.equals("removeparam")) name = "";
            else if (x.startsWith("to=")) to = x.substring(3);
            else if (x.equals("doc") || x.equals("document")) doc = true;
            else other = true;
        }
        String host = null, path = "";
        if (pat.startsWith("||")) {
            int e = 2;
            while (e < pat.length() && "^/?".indexOf(pat.charAt(e)) < 0) e++;
            host = pat.substring(2, e);
            String rest = pat.substring(e);
            if (rest.matches("(/[A-Za-z0-9_\\-]+)+/")) path = rest;
            else if (!exc && !rest.matches("\\^?\\*?")) return;
            if (host.isEmpty() || host.replaceFirst("\\.\\*$", "").indexOf('*') >= 0) return;
        } else if (!pat.isEmpty() && !pat.equals("*")) return;
        if (exc) { if (host != null && (name == null || name.isEmpty())) never.add(host); return; }
        if (other && !doc || name == null || name.isEmpty() || !name.matches("[A-Za-z0-9_.\\-]+")) return;
        if (other) return;
        if (to != null) for (String t : to.split("\\|")) { if (!t.startsWith("~") && !t.startsWith("/")) put(t, path + name); }
        else if (host != null) put(host, path + name);
        else any.add(name);
    }

    private void put(String host, String name) {
        Set<String> s = per.get(host);
        if (s == null) per.put(host, s = new HashSet<String>());
        s.add(name);
    }

    /** A name that only counts below a certain path, kept as "/path/name". */
    private static boolean part(Set<String> s, String path, String n) {
        for (int i = path.indexOf('/', 1); i > 0; i = path.indexOf('/', i + 1)) if (s.contains(path.substring(0, i + 1) + n)) return true;
        return false;
    }

    /** The same address without tracking codes, or the very same string when there are none. */
    public String clean(String u) {
        int q = u.indexOf('?');
        if (q < 0) return u;
        int f = u.indexOf('#');
        if (f >= 0 && f < q) return u;
        String tail = f < 0 ? "" : u.substring(f), query = u.substring(q + 1, f < 0 ? u.length() : f);
        Set<String> keys = Hosts.keys(Hosts.of(u));
        for (String k : keys) if (never.contains(k)) return u;
        int at = u.indexOf('/', u.indexOf("://") + 3);
        String path = at < 0 || at > q ? "/" : u.substring(at, q);
        StringBuilder b = new StringBuilder();
        boolean cut = false;
        for (String p : query.split("&", -1)) {
            int e = p.indexOf('=');
            String n = e < 0 ? p : p.substring(0, e);
            boolean drop = any.contains(n);
            if (!drop) for (String k : keys) { Set<String> s = per.get(k); if (s != null && (s.contains(n) || part(s, path, n))) { drop = true; break; } }
            if (drop) { cut = true; continue; }
            if (b.length() > 0) b.append('&');
            b.append(p);
        }
        if (!cut) return u;
        return u.substring(0, q) + (b.length() > 0 ? "?" + b : "") + tail;
    }
}
