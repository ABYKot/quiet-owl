// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** Sites reported for malware, phishing or scams. Checked on the device; only hashes are kept in memory. */
public class Threats {
    /** A damaged or tampered list must never be able to block these. Their subdomains can still be listed. */
    internal static JSet<string> NEVER = new JSet<string>(Arrays.asList("google.com", "google.co.in", "youtube.com", "wikipedia.org", "github.com",
            "facebook.com", "instagram.com", "whatsapp.com", "x.com", "twitter.com", "microsoft.com", "apple.com", "amazon.com", "amazon.in", "duckduckgo.com",
            "bing.com", "brave.com", "archive.org", "netflix.com", "hotstar.com", "sudoku-arena.net", "gov.in", "nic.in", "co.in", "ac.in", "org.in", "net.in",
            "co.uk", "com.au", "onlinesbi.sbi", "sbi.co.in", "hdfcbank.com", "icicibank.com", "axisbank.com", "kotak.com", "gstatic.com", "googleapis.com", "cloudflare.com"));

    internal long[] all = new long[1 << 17];
    internal int n;
    internal bool sorted;
    internal JSet<string> excepted = new JSet<string>();

    public int size() { return n; }

    /** Reads plain host lines, or "||host^" filter lines that cover a whole site. Returns how many were added. */
    public int read(System.IO.Stream @in)  {
        int before = n;
        BufferedReader r = new BufferedReader(new InputStreamReader(@in, "UTF-8"), 1 << 16);
        try {
            for (string s; (s = r.readLine()) != null; ) {
                if (s.startsWith("@@||")) { int e = s.indexOf('^'); if (e > 4) excepted.add(s.substring(4, e).toLowerCase(Locale.ROOT)); continue; }
                string h = host(s.trim());
                if (h == null || NEVER.contains(h)) continue;
                if (n == all.Length) all = Arrays.copyOf(all, n * 2);
                all[n++] = hash(h);
            }
        } finally { r.close(); }
        sorted = false;
        return n - before;
    }

    internal static string host(string s) {
        if (s.isEmpty()) return null;
        if (s.startsWith("||")) {
            int e = s.indexOf('^');
            if (e < 0) return null;
            string o = s.substring(e + 1);
            if (!o.isEmpty() && !o.equals("$doc") && !o.equals("$document") && !o.equals("$all")) return null;
            s = s.substring(2, e);
        }
        bool dot = false;
        for (int i = 0; i < s.Length; i++) {
            char c = s.charAt(i);
            if (c == '.') dot |= i > 0 && i < s.Length - 1;
            else if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c >= 'A' && c <= 'Z')) return null;
        }
        return dot ? s.toLowerCase(Locale.ROOT) : null;
    }

    internal static long hash(string s) {
        long h = unchecked((long)0xcbf29ce484222325UL);
        for (int i = 0; i < s.Length; i++) { h ^= s.charAt(i); h *= 0x100000001b3L; }
        h ^= h >>> 32; h *= unchecked((long)0xd6e8feb86659fd93UL); h ^= h >>> 32;
        return h;
    }

    public void done() { all = Arrays.copyOf(all, n); Arrays.sort(all); sorted = true; }

    /** Is this host, or a site it belongs to, on a list? */
    public bool has(string h) {
        if (!sorted || h == null) return false;
        while (h.indexOf('.') > 0) {
            if (excepted.contains(h)) return false;
            if (Arrays.binarySearch(all, hash(h)) >= 0) return true;
            h = h.substring(h.indexOf('.') + 1);
        }
        return false;
    }
}

}
