// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** What to tell someone before they download a file. */
public class Downloads {
    internal Downloads() {}
    internal static JSet<string> PROGRAM = new JSet<string>(Arrays.asList("apk", "apks", "apkm", "xapk", "aab", "dex", "jar", "exe", "msi", "msix", "appx", "bat",
            "cmd", "scr", "pif", "ps1", "vbs", "vbe", "js", "jse", "wsf", "hta", "lnk", "reg", "dmg", "pkg", "deb", "rpm", "run", "sh", "iso", "img", "dll", "cpl", "ipa"));
    internal static JSet<string> MACRO = new JSet<string>(Arrays.asList("docm", "xlsm", "pptm", "dotm", "xltm", "xlam"));
    internal static JSet<string> HARMLESS = new JSet<string>(Arrays.asList("mp4", "mkv", "avi", "mov", "webm", "m4v", "ts", "mp3", "m4a", "wav", "flac", "jpg", "jpeg", "png",
            "gif", "webp", "pdf", "txt", "srt", "vtt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "epub", "zip", "rar"));

    /** 0 nothing special, 1 be careful, 2 likely a trick. */
    public class Risk { public int level; public JList<string> why = new JList<string>(); }

    /** A name without the invisible characters that can make "gpj.exe" look like "exe.jpg". */
    public static string name(string s) {
        string c = s.replaceAll("[\\p{Cntrl}\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]", "").replaceAll("\\s+", " ").trim();
        return c.isEmpty() || c.equals(".") || c.equals("..") ? "download" : c;
    }

    internal static string ext(string n) { int d = n.lastIndexOf('.'); return d < 0 ? "" : n.substring(d + 1).trim().toLowerCase(Locale.ROOT); }

    public static Risk check(string raw, string mime, string url, string page) {
        Risk r = new Risk();
        string n = name(raw), e = ext(n), m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        int d = n.lastIndexOf('.');
        string inner = d > 0 ? ext(n.substring(0, d).replaceAll("[\\s_\\-]+$", "")) : "";
        bool app = PROGRAM.contains(e), appType = m.startsWith("application/vnd.android.package-archive") || m.startsWith("application/x-msdownload")
                || m.startsWith("application/x-msdos-program") || m.startsWith("application/x-ms-installer") || m.startsWith("application/java-archive");
        if (!name(raw).equals(raw.replaceAll("\\s+", " ").trim())) { r.level = 2; r.why.add("Its name contains hidden characters, a trick used to disguise files."); }
        if (app && HARMLESS.contains(inner)) { r.level = 2; r.why.add("It is an app or program made to look like a ." + inner + " file."); }
        else if (appType && !app) { r.level = 2; r.why.add("The site sent an app or program under the name of a different kind of file."); }
        else if (app) {
            r.level = System.Math.Max(r.level, 1);
            r.why.add("This is an app or program. Only continue if you came here for it.");
            if (!page.isEmpty() && !Hosts.sameSite(Hosts.of(url), page)) r.why.add("It comes from " + Hosts.of(url) + ", not from the site you are on.");
        } else if (MACRO.contains(e)) { r.level = System.Math.Max(r.level, 1); r.why.add("This document can run commands. Do not turn on macros unless you trust the sender."); }
        if (url.toLowerCase(Locale.ROOT).startsWith("http://") && !Hosts.local(Hosts.of(url))) {
            r.level = System.Math.Max(r.level, 1);
            r.why.add("The connection is not encrypted, so the file could be changed on its way to you.");
        }
        return r;
    }
}

}
