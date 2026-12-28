package app.quietstream.core;

import java.util.Set;
import java.util.regex.Pattern;

/** One network filter rule (EasyList / uBlock Origin syntax subset). */
final class Rule {
    static final int SCRIPT = 1, IMAGE = 2, STYLE = 4, XHR = 8, FRAME = 16, MEDIA = 32, FONT = 64, PING = 128,
            WS = 256, OTHER = 512, DOC = 1024, POPUP = 2048, GHIDE = 4096, EHIDE = 8192, SHIDE = 16384;
    static final int DEFAULT = SCRIPT | IMAGE | STYLE | XHR | FRAME | MEDIA | FONT | PING | WS | OTHER;

    Rule next;               // chain inside an index bucket
    String pat;              // lower-case pattern body
    boolean hostAnchor, startAnchor, endAnchor;
    int types = DEFAULT;
    int party;               // 0 any, 1 first-party only, 3 third-party only
    String[] in, ex;         // source domains
    boolean important, exception, redirectRule;
    String redirect;
    int priority;
    String regexSrc;
    private Pattern regex;
    private boolean badRegex;

    boolean matches(String url, int hostStart, int hostEnd, int type, boolean third, Set<String> src) {
        if ((types & type) == 0) return false;
        if (party == 1 && third || party == 3 && !third) return false;
        if (in != null && !any(in, src)) return false;
        if (ex != null && any(ex, src)) return false;
        return matchUrl(url, hostStart, hostEnd);
    }

    private static boolean any(String[] a, Set<String> src) {
        for (String s : a) if (src.contains(s)) return true;
        return false;
    }

    private boolean matchUrl(String url, int hs, int he) {
        if (regexSrc != null) {
            if (badRegex) return false;
            if (regex == null) {
                try { regex = Pattern.compile(regexSrc, Pattern.CASE_INSENSITIVE); }
                catch (RuntimeException e) { badRegex = true; return false; }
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
    private boolean glob(String u, int ui, int pi, boolean floating) {
        int n = u.length(), m = pat.length();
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

    private boolean onlySep(int pi) {
        for (; pi < pat.length(); pi++) { char c = pat.charAt(pi); if (c != '^' && c != '*') return false; }
        return true;
    }

    private static boolean sep(char c) {
        return !(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c == '_' || c == '-' || c == '.' || c == '%');
    }
}
