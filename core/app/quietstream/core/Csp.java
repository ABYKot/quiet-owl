package app.quietstream.core;

import java.security.MessageDigest;

/** Lets exactly one known script run under a page's Content-Security-Policy without loosening it for anything else. */
final class Csp {
    private Csp() {}

    private static int scriptDirective(String[] d) {
        int def = -1, src = -1;
        for (int i = 0; i < d.length; i++) {
            String s = d[i].trim().toLowerCase(java.util.Locale.ROOT);
            if (s.startsWith("script-src-elem ")) return i;
            if (s.startsWith("script-src ") || s.equals("script-src")) src = i;
            if (s.startsWith("default-src ") || s.equals("default-src")) def = i;
        }
        return src >= 0 ? src : def;
    }

    static String nonce(String csp) {
        String[] d = csp.split(";");
        int i = scriptDirective(d);
        if (i < 0) return null;
        for (String t : d[i].trim().split("\\s+")) if (t.startsWith("'nonce-") && t.length() > 9) return t.substring(7, t.length() - 1);
        return null;
    }

    static String permit(String csp, String code, String nonce) {
        String[] d = csp.split(";");
        int i = scriptDirective(d);
        if (i < 0) return csp;
        String s = d[i].trim();
        if (nonce != null && s.contains("'nonce-" + nonce + "'")) return csp;
        boolean strict = s.contains("'nonce-") || s.contains("'sha256-") || s.contains("'sha384-") || s.contains("'sha512-") || s.contains("'strict-dynamic'");
        if (s.contains("'unsafe-inline'") && !strict) return csp;    // adding a hash here would switch unsafe-inline off
        String hash;
        try { hash = " 'sha256-" + B64.encode(MessageDigest.getInstance("SHA-256").digest(code.getBytes("ISO-8859-1"))) + "'"; }
        catch (Exception e) { return csp; }
        if (s.toLowerCase(java.util.Locale.ROOT).startsWith("default-src")) {
            // give scripts their own directive so other resource types stay as they were
            String own = "script-src" + s.substring(11).replace("'none'", "") + hash;
            return csp + (csp.trim().endsWith(";") ? " " : "; ") + own;
        }
        d[i] = " " + s.replace("'none'", "") + hash;
        StringBuilder b = new StringBuilder();
        for (int j = 0; j < d.length; j++) { if (j > 0) b.append(';'); b.append(d[j]); }
        return b.toString().trim();
    }
}
