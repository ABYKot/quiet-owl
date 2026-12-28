// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** Host name helpers. */
public class Hosts {
    internal Hosts() {}
    internal static JSet<string> SECOND = new JSet<string>(Arrays.asList(
            "co", "com", "net", "org", "gov", "ac", "edu", "gen", "firm", "ind", "nic", "or", "ne", "go"));

    public static string of(string url) {
        if (url == null) return "";
        int a = url.indexOf("://");
        if (a < 0) return "";
        a += 3;
        int e = a;
        while (e < url.Length && "/?#\\".indexOf(url.charAt(e)) < 0) e++;
        string h = url.substring(a, e);
        int at = h.lastIndexOf('@');
        if (at >= 0) h = h.substring(at + 1);
        if (h.startsWith("[")) { int c = h.indexOf(']'); return c > 0 ? h.substring(0, c + 1) : h; }
        int p = h.indexOf(':');
        if (p >= 0) h = h.substring(0, p);
        return h.toLowerCase(Locale.ROOT);
    }

    internal static bool ip(string h) {
        if (h.startsWith("[")) return true;
        for (int i = 0; i < h.Length; i++) { char c = h.charAt(i); if (c != '.' && (c < '0' || c > '9')) return false; }
        return true;
    }

    /** A device on the home network or this phone, such as a router page. These rarely have secure connections. */
    public static bool local(string h) {
        if (h.isEmpty() || h.equals("[::1]") || h.startsWith("[fe80") || h.startsWith("[fc") || h.startsWith("[fd")) return true;
        if (h.startsWith("[")) return false;
        if (h.indexOf('.') < 0 || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.endsWith(".internal") || h.endsWith(".home.arpa")) return true;
        return ip(h) && h.matches("10\\..*|127\\..*|192\\.168\\..*|169\\.254\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*");
    }

    /** Approximate registrable domain. */
    public static string site(string h) {
        if (h.isEmpty() || ip(h)) return h;
        string[] p = h.split("\\.");
        int n = p.Length;
        if (n <= 2) return h;
        int k = p[n - 1].Length == 2 && SECOND.contains(p[n - 2]) ? 3 : 2;
        StringBuilder b = new StringBuilder();
        for (int i = n - k; i < n; i++) { if (b.Length > 0) b.append('.'); b.append(p[i]); }
        return b.toString();
    }

    public static bool sameSite(string a, string b) { return site(a).equals(site(b)); }

    /** host, its parents, and "name.*" entity forms. */
    internal static JSet<string> keys(string h) {
        JSet<string> s = new JSet<string>();
        if (h == null || h.isEmpty()) return s;
        string[] p = h.split("\\.");
        int n = p.Length;
        int tail = n > 2 && p[n - 1].Length == 2 && SECOND.contains(p[n - 2]) ? 2 : 1;
        string x = h;
        for (int i = 0; i < n; i++) {
            s.add(x);
            if (i < n - tail) {
                StringBuilder b = new StringBuilder();
                for (int j = i; j < n - tail; j++) b.append(p[j]).append('.');
                s.add(b.append('*').toString());
            }
            int d = x.indexOf('.');
            if (d < 0) break;
            x = x.substring(d + 1);
        }
        return s;
    }

    internal static bool inSet(string h, JSet<string> set) {
        while (true) {
            if (set.contains(h)) return true;
            int d = h.indexOf('.');
            if (d < 0) return false;
            h = h.substring(d + 1);
        }
    }

    /** Hosts whose encrypted traffic is never opened, whatever the settings say. */
    public static bool sensitive(string h) {
        string[] w = {"bank", "paypal", "paytm", "razorpay", "phonepe", "billdesk", "payu", "stripe", "ccavenue", "cashfree",
                "juspay", "visa", "mastercard", "rupay", "upi", "npci", "sbi", "hdfc", "icici", "axis", "kotak", "zerodha",
                "groww", "upstox", "incometax", "uidai", "digilocker", "checkout", "payment", "netbanking"};
        foreach (string x in w) if (h.contains(x)) return true;
        return h.endsWith(".gov.in") || h.endsWith(".nic.in") || h.endsWith(".gov") || h.startsWith("accounts.")
                || h.startsWith("login.") || h.startsWith("auth.") || h.startsWith("mail.") || h.startsWith("pay.");
    }
}

}
