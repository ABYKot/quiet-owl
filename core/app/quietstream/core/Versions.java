package app.quietstream.core;

public final class Versions {
    private Versions() {}
    /** Compares dotted numbers: 5.10 is newer than 5.9. Anything that is not a version is never newer. */
    public static boolean newer(String a, String b) {
        if (a == null || !a.matches("\\d{1,6}(\\.\\d{1,6}){0,3}")) return false;
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }
}
