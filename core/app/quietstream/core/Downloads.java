package app.quietstream.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What to tell someone before they download a file. */
public final class Downloads {
    private Downloads() {}
    private static final Set<String> PROGRAM = new HashSet<String>(Arrays.asList("apk", "apks", "apkm", "xapk", "aab", "dex", "jar", "exe", "msi", "msix", "appx", "bat",
            "cmd", "scr", "pif", "ps1", "vbs", "vbe", "js", "jse", "wsf", "hta", "lnk", "reg", "dmg", "pkg", "deb", "rpm", "run", "sh", "iso", "img", "dll", "cpl", "ipa"));
    private static final Set<String> MACRO = new HashSet<String>(Arrays.asList("docm", "xlsm", "pptm", "dotm", "xltm", "xlam"));
    private static final Set<String> HARMLESS = new HashSet<String>(Arrays.asList("mp4", "mkv", "avi", "mov", "webm", "m4v", "ts", "mp3", "m4a", "wav", "flac", "jpg", "jpeg", "png",
            "gif", "webp", "pdf", "txt", "srt", "vtt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "epub", "zip", "rar"));

    /** 0 nothing special, 1 be careful, 2 likely a trick. */
    public static final class Risk { public int level; public final List<String> why = new ArrayList<String>(); }

    /** A name without the invisible characters that can make "gpj.exe" look like "exe.jpg". */
    public static String name(String s) {
        String c = s.replaceAll("[\\p{Cntrl}\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]", "").replaceAll("\\s+", " ").trim();
        return c.isEmpty() || c.equals(".") || c.equals("..") ? "download" : c;
    }

    private static String ext(String n) { int d = n.lastIndexOf('.'); return d < 0 ? "" : n.substring(d + 1).trim().toLowerCase(Locale.ROOT); }

    public static Risk check(String raw, String mime, String url, String page) {
        Risk r = new Risk();
        String n = name(raw), e = ext(n), m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        int d = n.lastIndexOf('.');
        String inner = d > 0 ? ext(n.substring(0, d).replaceAll("[\\s_\\-]+$", "")) : "";
        boolean app = PROGRAM.contains(e), appType = m.startsWith("application/vnd.android.package-archive") || m.startsWith("application/x-msdownload")
                || m.startsWith("application/x-msdos-program") || m.startsWith("application/x-ms-installer") || m.startsWith("application/java-archive");
        if (!name(raw).equals(raw.replaceAll("\\s+", " ").trim())) { r.level = 2; r.why.add("Its name contains hidden characters, a trick used to disguise files."); }
        if (app && HARMLESS.contains(inner)) { r.level = 2; r.why.add("It is an app or program made to look like a ." + inner + " file."); }
        else if (appType && !app) { r.level = 2; r.why.add("The site sent an app or program under the name of a different kind of file."); }
        else if (app) {
            r.level = Math.max(r.level, 1);
            r.why.add("This is an app or program. Only continue if you came here for it.");
            if (!page.isEmpty() && !Hosts.sameSite(Hosts.of(url), page)) r.why.add("It comes from " + Hosts.of(url) + ", not from the site you are on.");
        } else if (MACRO.contains(e)) { r.level = Math.max(r.level, 1); r.why.add("This document can run commands. Do not turn on macros unless you trust the sender."); }
        if (url.toLowerCase(Locale.ROOT).startsWith("http://") && !Hosts.local(Hosts.of(url))) {
            r.level = Math.max(r.level, 1);
            r.why.add("The connection is not encrypted, so the file could be changed on its way to you.");
        }
        return r;
    }
}
