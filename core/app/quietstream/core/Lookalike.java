package app.quietstream.core;

import java.net.IDN;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Spots addresses made to look like a well-known site. Prefers staying silent over a false alarm. */
public final class Lookalike {
    private Lookalike() {}
    /** name people look for -> its real address */
    private static final Map<String, String> REAL = new LinkedHashMap<String, String>();
    /** Money sites: also watched for names such as "hdfcbank-kyc.com". */
    private static final Set<String> MONEY = new HashSet<String>();
    private static final Set<String> OFFICIAL = new HashSet<String>(Arrays.asList("sbi.co.in", "onlinesbi.sbi", "bank.sbi", "sbicard.com", "hdfcbank.bank.in", "icicibank.bank.in", "axisbank.bank.in",
            "kotak.bank.in", "sbi.bank.in", "google.com", "youtu.be", "fb.com", "amazonaws.com", "netflix.net", "microsoftonline.com", "paytmbank.com", "paytmmoney.com", "phonepe.co.in"));
    /** Real sites whose names happen to sit close to a famous one. */
    private static final Set<String> FINE = new HashSet<String>(Arrays.asList("onlinesbh", "onlinesbp", "onlinesbm", "onlinesbt", "onlinesbbj", "paypay", "goggle", "googles", "googled", "instagrams", "facebooks", "flipkarts", "netflixa", "amazona", "amazone", "amazons", "amazing",
            "twitters", "twitten", "whatsapps", "microsofts", "telegraf", "telegrams", "telegra", "youtuber", "youtubes", "coinbases", "binances", "hotstars", "discords", "githubs"));
    private static final Set<String> BAIT = new HashSet<String>(Arrays.asList("login", "signin", "verify", "verification", "kyc", "secure", "security", "update", "support", "reward", "rewards", "refund",
            "netbanking", "helpline", "customercare", "care", "account", "unlock", "blocked", "offer", "cashback", "claim", "ekyc", "pan", "alert"));

    private static final Set<String> CHEAP = new HashSet<String>(Arrays.asList("xyz", "top", "online", "site", "info", "live", "icu", "shop", "club", "vip", "buzz", "cfd", "sbs", "click", "link", "store", "website", "fun", "space", "cyou", "rest", "work", "life"));

    private static void add(boolean money, String... pairs) { for (int i = 0; i < pairs.length; i += 2) { REAL.put(pairs[i], pairs[i + 1]); OFFICIAL.add(pairs[i + 1]); if (money) MONEY.add(pairs[i]); } }
    static {
        add(true, "onlinesbi", "onlinesbi.sbi", "sbi", "sbi.co.in", "hdfcbank", "hdfcbank.com", "icicibank", "icicibank.com", "axisbank", "axisbank.com", "kotakbank", "kotak.com", "pnbindia", "pnbindia.in",
                "bankofbaroda", "bankofbaroda.in", "canarabank", "canarabank.com", "idfcfirstbank", "idfcfirstbank.com", "paytm", "paytm.com", "phonepe", "phonepe.com", "paypal", "paypal.com",
                "razorpay", "razorpay.com", "zerodha", "zerodha.com", "groww", "groww.in", "upstox", "upstox.com", "binance", "binance.com", "coinbase", "coinbase.com", "hdfc", "hdfcbank.com", "icici", "icicibank.com", "incometax", "incometax.gov.in", "epfindia", "epfindia.gov.in");
        add(false, "google", "google.com", "youtube", "youtube.com", "facebook", "facebook.com", "instagram", "instagram.com", "whatsapp", "whatsapp.com", "telegram", "telegram.org", "twitter", "twitter.com",
                "linkedin", "linkedin.com", "microsoft", "microsoft.com", "netflix", "netflix.com", "hotstar", "hotstar.com", "amazon", "amazon.in", "flipkart", "flipkart.com", "myntra", "myntra.com",
                "snapchat", "snapchat.com", "discord", "discord.com", "spotify", "spotify.com", "github", "github.com", "swiggy", "swiggy.com", "makemytrip", "makemytrip.com");
    }

    // letters from other alphabets that look like Latin ones
    private static final String FROM = "\u0430\u0435\u043e\u0440\u0441\u0443\u0445\u0456\u0458\u0455\u0501\u04bb\u051b\u0261\u03bf\u03b1\u03bd\u03c1\u0131\u1d0f\u043a\u043c\u0442\u0432\u043d\u03b9\u03ba\u03c4\u04cf\u0251", TO = "aeopcyxijsdhqgoavpiokmtbhikTla";

    private static String latin(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int k = FROM.indexOf(c);
            if (k >= 0) b.append(TO.charAt(k));
            else { String d = java.text.Normalizer.normalize("" + c, java.text.Normalizer.Form.NFD); b.append(d.charAt(0)); }
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    /** One form for characters that are easily mistaken for each other. */
    private static String shape(String s) { return s.replace("rn", "m").replace("vv", "w").replace('0', 'o').replace('1', 'l').replace('i', 'l').replace('5', 's').replace('3', 'e').replace("-", ""); }

    /** One letter changed, added, dropped, or two neighbours swapped. */
    static boolean near(String a, String b) {
        int n = a.length(), m = b.length();
        if (Math.abs(n - m) > 1) return false;
        int i = 0;
        while (i < n && i < m && a.charAt(i) == b.charAt(i)) i++;
        if (n == m) {
            if (i == n) return false;
            return a.substring(i + 1).equals(b.substring(i + 1)) || i + 1 < n && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2));
        }
        return n > m ? a.substring(i + 1).equals(b.substring(i)) : a.substring(i).equals(b.substring(i + 1));
    }

    /** The real site this address seems to copy, or null. */
    public static String of(String host) {
        if (host == null || host.indexOf('.') < 0 || Hosts.local(host)) return null;
        String site = Hosts.site(host);
        for (String o : OFFICIAL) if (host.equals(o) || host.endsWith("." + o)) return null;
        String raw = site.substring(0, site.indexOf('.'));
        boolean foreign = raw.startsWith("xn--");
        String label = raw;
        if (foreign) try { label = latin(IDN.toUnicode(raw)); } catch (RuntimeException e) { return null; }
        // a real address used as the start of somebody else's: hdfcbank.com.verify.example
        String front = host.length() > site.length() ? host.substring(0, host.length() - site.length()) : "";
        for (String o : new HashSet<String>(REAL.values())) if (front.startsWith(o + ".") || front.contains("." + o + ".") || front.startsWith(o.replace('.', '-') + ".")) return o;
        if (FINE.contains(label)) return null;
        for (Map.Entry<String, String> e : REAL.entrySet()) {
            String b = e.getKey();
            if (label.equals(b)) { if (foreign || MONEY.contains(b) && CHEAP.contains(site.substring(site.lastIndexOf('.') + 1))) return e.getValue(); continue; }      // the same name under another ending is usually the same company
            if (b.length() >= 5 && shape(label).equals(shape(b))) return e.getValue();
            if (b.length() >= 6 && label.length() >= 6 && label.charAt(0) == b.charAt(0) && near(label, b)) return e.getValue();
            if (MONEY.contains(b) && label.indexOf('-') > 0) {
                boolean name = false, bait = false;
                for (String p : label.split("-")) { name |= p.equals(b); bait |= BAIT.contains(p); }
                if (name && bait) return e.getValue();
            }
        }
        return null;
    }
}
