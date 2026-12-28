// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** One network filter rule (EasyList / uBlock Origin syntax subset). */
internal class Rule {
    internal static int SCRIPT = 1, IMAGE = 2, STYLE = 4, XHR = 8, FRAME = 16, MEDIA = 32, FONT = 64, PING = 128,
            WS = 256, OTHER = 512, DOC = 1024, POPUP = 2048, GHIDE = 4096, EHIDE = 8192, SHIDE = 16384;
    internal static int DEFAULT = SCRIPT | IMAGE | STYLE | XHR | FRAME | MEDIA | FONT | PING | WS | OTHER;

    internal Rule next;               // chain inside an index bucket
    internal string pat;              // lower-case pattern body
    internal bool hostAnchor, startAnchor, endAnchor;
    internal int types = DEFAULT;
    internal int party;               // 0 any, 1 first-party only, 3 third-party only
    internal string[] @in, ex;         // source domains
    internal bool important, exception, redirectRule;
    internal string redirect;
    internal int priority;
    internal string regexSrc;
    internal Pattern regex;
    internal bool badRegex;

    internal bool matches(string url, int hostStart, int hostEnd, int type, bool third, JSet<string> src) {
        if ((types & type) == 0) return false;
        if (party == 1 && third || party == 3 && !third) return false;
        if (@in != null && !any(@in, src)) return false;
        if (ex != null && any(ex, src)) return false;
        return matchUrl(url, hostStart, hostEnd);
    }

    internal static bool any(string[] a, JSet<string> src) {
        foreach (string s in a) if (src.contains(s)) return true;
        return false;
    }

    internal bool matchUrl(string url, int hs, int he) {
        if (regexSrc != null) {
            if (badRegex) return false;
            if (regex == null) {
                try { regex = Pattern.compile(regexSrc, Pattern.CASE_INSENSITIVE); }
                catch (System.Exception e) { badRegex = true; return false; }
            }
            return regex.matcher(url).find();
        }
        if (pat.isEmpty()) return true;
        if (hostAnchor) {
            if (glob(url, hs, 0, false)) return true;
            for (int i = url.indexOf('.', hs); i >= 0 && i < he; i = url.indexOf('.', i + 1))
                if (glob(url, i + 1, 0, false)) return true;
            return false;
        }
        return startAnchor ? glob(url, 0, 0, false) : glob(url, 0, 0, true);
    }

    /** Wildcard matcher: '*' any run, '^' separator or end of URL. */
    internal bool glob(string u, int ui, int pi, bool floating) {
        int n = u.Length, m = pat.Length;
        int starP = floating ? pi : -1, starU = ui;
        while (true) {
            if (pi == m) {
                if (!endAnchor || ui == n) return true;
            } else {
                char p = pat.charAt(pi);
                if (p == '*') { starP = ++pi; starU = ui; continue; }
                if (ui < n) {
                    char c = u.charAt(ui);
                    if (p == '^' ? sep(c) : p == c) { pi++; ui++; continue; }
                } else if (p == '^' && onlySep(pi)) return true;
            }
            if (starP < 0 || starU >= n) return false;
            pi = starP;
            ui = ++starU;
        }
    }

    internal bool onlySep(int pi) {
        for (; pi < pat.Length; pi++) { char c = pat.charAt(pi); if (c != '^' && c != '*') return false; }
        return true;
    }

    internal static bool sep(char c) {
        return !(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c == '_' || c == '-' || c == '.' || c == '%');
    }
}

}
