// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;

public class Versions {
    internal Versions() {}
    /** Compares dotted numbers: 5.10 is newer than 5.9. Anything that is not a version is never newer. */
    public static bool newer(string a, string b) {
        if (a == null || !a.matches("\\d{1,6}(\\.\\d{1,6}){0,3}")) return false;
        string[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < System.Math.Max(x.Length, y.Length); i++) {
            int p = i < x.Length ? int.Parse(x[i]) : 0, q = i < y.Length ? int.Parse(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }
}

}
