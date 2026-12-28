package app.quietstream.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Sites reported for malware, phishing or scams. Checked on the device; only hashes are kept in memory. */
public final class Threats {
    /** A damaged or tampered list must never be able to block these. Their subdomains can still be listed. */
    private static final Set<String> NEVER = new HashSet<String>(Arrays.asList("google.com", "google.co.in", "youtube.com", "wikipedia.org", "github.com",
            "facebook.com", "instagram.com", "whatsapp.com", "x.com", "twitter.com", "microsoft.com", "apple.com", "amazon.com", "amazon.in", "duckduckgo.com",
            "bing.com", "brave.com", "archive.org", "netflix.com", "hotstar.com", "sudoku-arena.net", "gov.in", "nic.in", "co.in", "ac.in", "org.in", "net.in",
            "co.uk", "com.au", "onlinesbi.sbi", "sbi.co.in", "hdfcbank.com", "icicibank.com", "axisbank.com", "kotak.com", "gstatic.com", "googleapis.com", "cloudflare.com"));

    private long[] all = new long[1 << 17];
    private int n;
    private boolean sorted;
    private final Set<String> excepted = new HashSet<String>();

    public int size() { return n; }

    /** Reads plain host lines, or "||host^" filter lines that cover a whole site. Returns how many were added. */
    public int read(InputStream in) throws IOException {
        int before = n;
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"), 1 << 16);
        try {
            for (String s; (s = r.readLine()) != null; ) {
                if (s.startsWith("@@||")) { int e = s.indexOf('^'); if (e > 4) excepted.add(s.substring(4, e).toLowerCase(Locale.ROOT)); continue; }
                String h = host(s.trim());
                if (h == null || NEVER.contains(h)) continue;
                if (n == all.length) all = Arrays.copyOf(all, n * 2);
                all[n++] = hash(h);
            }
        } finally { r.close(); }
        sorted = false;
        return n - before;
    }

    static String host(String s) {
        if (s.isEmpty()) return null;
        if (s.startsWith("||")) {
            int e = s.indexOf('^');
            if (e < 0) return null;
            String o = s.substring(e + 1);
            if (!o.isEmpty() && !o.equals("$doc") && !o.equals("$document") && !o.equals("$all")) return null;
            s = s.substring(2, e);
        }
        boolean dot = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.') dot |= i > 0 && i < s.length() - 1;
            else if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c >= 'A' && c <= 'Z')) return null;
        }
        return dot ? s.toLowerCase(Locale.ROOT) : null;
    }

    private static long hash(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) { h ^= s.charAt(i); h *= 0x100000001b3L; }
        h ^= h >>> 32; h *= 0xd6e8feb86659fd93L; h ^= h >>> 32;
        return h;
    }

    public void done() { all = Arrays.copyOf(all, n); Arrays.sort(all); sorted = true; }

    /** Is this host, or a site it belongs to, on a list? */
    public boolean has(String h) {
        if (!sorted || h == null) return false;
        while (h.indexOf('.') > 0) {
            if (excepted.contains(h)) return false;
            if (Arrays.binarySearch(all, hash(h)) >= 0) return true;
            h = h.substring(h.indexOf('.') + 1);
        }
        return false;
    }
}
