package app.quietstream.core;

import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds the page-protection script and puts it into HTML. */
public final class Page {
    private final Engine engine;
    private final String js;

    public Page(Engine e, Engine.Source assets) throws IOException { engine = e; js = Engine.text(assets.open("page.js")); }

    /** Script registered once in the built-in browser. It asks the app for each frame's rules, then removes the link to it. */
    public String browserScript(String bridge) {
        String b = Engine.quote(bridge);
        return "(function(){\nconst n=" + b + ",b=window[n];try{delete window[n]}catch(e){}\nif(!b)return;\n"
                + "let u=location.href,h=location.hostname;if(!h){try{u=parent.location.href;h=parent.location.hostname}catch(e){}}\nif(!h)return;\n"
                + "let X;try{X=JSON.parse(b.cfg(u,h))}catch(e){return}\n"
                + engine.library(null) + js + "\nqsRun(X,F,X.g?(t)=>b.hide(h,t):null,b);\n})();";
    }

    public String config(String url, String host) {
        return config(url, host, !engine.isOff(host));
    }

    /** level: fingerprint protection 0 off, 1 standard, 2 strict. seed: keeps strict's small changes the same within a site and a session. */
    public String config(String url, String host, boolean on, int level, int seed) {
        String c = config(url, host, on);
        return !on || level == 0 || CHECKS.matcher(host).find() ? c : c.substring(0, c.length() - 1) + ",\"f\":" + level + ",\"n\":" + seed + "}";
    }
    /** "Are you human" boxes judge odd answers harshly, so they see the phone as it is. */
    private static final Pattern CHECKS = Pattern.compile("(^|\\.)(challenges\\.cloudflare\\.com|hcaptcha\\.com|recaptcha\\.net|arkoselabs\\.com|funcaptcha\\.com|captcha-delivery\\.com|geetest\\.com)$");

    public String config(String url, String host, boolean on) {
        if (!on) return "{\"on\":false,\"g\":false,\"s\":[],\"c\":\"\"}";
        return "{\"on\":true,\"g\":" + (engine.genericAllowed(url, host) ? "true" : "false") + ",\"s\":" + Engine.json(engine.scriptletsFor(host))
                + ",\"c\":" + Engine.quote(engine.cssFor(url, host)) + "}";
    }

    private String inline(String url, String host, String html) {
        List<List<String>> calls = engine.scriptletsFor(host);
        Set<String> names = new HashSet<String>();
        for (List<String> c : calls) names.add(c.get(0));
        String css = engine.cssFor(url, host);
        if (engine.genericAllowed(url, host)) css += engine.cssForTokens(host, tokens(html));
        // '<' only needs care where it could close the element
        String code = "(function(){" + engine.library(names) + js + "\ntry{document.currentScript.remove()}catch(e){}\nqsRun({on:true,s:" + Engine.json(calls)
                + ",c:" + Engine.quote(css) + ",p:true},F,null,null)})();";
        code = code.replace("</script", "<\\/script").replace("<!--", "<\\!--");
        StringBuilder b = new StringBuilder(code.length());
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c < 128) b.append(c); else b.append(String.format("\\u%04x", (int) c));
        }
        return b.toString();
    }

    private static final Pattern ATTR = Pattern.compile("\\s(class|id)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
    private static Set<String> tokens(String html) {
        Set<String> t = new HashSet<String>();
        Matcher m = ATTR.matcher(html);
        while (m.find()) {
            String v = m.group(2) != null ? m.group(2) : m.group(3), p = m.group(1).equalsIgnoreCase("id") ? "#" : ".";
            for (String s : v.split("\\s+")) if (!s.isEmpty()) t.add(p + s);
        }
        return t;
    }

    private static final Pattern FRAME = Pattern.compile("<iframe[^>]+?src\\s*=\\s*[\"']?((?:https?:)?//[^\"'\\s>]+)", Pattern.CASE_INSENSITIVE);
    static Set<String> frameHosts(String html) {
        Set<String> s = new LinkedHashSet<String>();
        Matcher m = FRAME.matcher(html);
        while (m.find()) { String u = m.group(1); s.add(Hosts.of(u.startsWith("//") ? "https:" + u : u)); }
        return s;
    }

    private static final Pattern HEAD = Pattern.compile("<head(?:\\s[^>]*)?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML = Pattern.compile("<html(?:\\s[^>]*)?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOCTYPE = Pattern.compile("^\\s*(?:<!--.*?-->\\s*)*<!doctype[^>]*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    static final class Out { String html; List<String> csp; }

    /** html is ISO-8859-1 text so bytes survive unchanged. */
    Out inject(String url, String host, String html, List<String> csp) {
        Out o = new Out();
        String code = inline(url, host, html);
        String nonce = null;
        for (String c : csp) { String n = Csp.nonce(c); if (n != null) nonce = n; }
        o.csp = new java.util.ArrayList<String>();
        for (String c : csp) o.csp.add(Csp.permit(c, code, nonce));
        String tag = "<script" + (nonce != null ? " nonce=\"" + nonce + "\"" : "") + ">" + code + "</script>";
        int at = 0;
        Matcher m = HEAD.matcher(html);
        if (m.find()) at = m.end();
        else if ((m = HTML.matcher(html)).find()) at = m.end();
        else if ((m = DOCTYPE.matcher(html)).find()) at = m.end();
        o.html = html.substring(0, at) + tag + html.substring(at);
        return o;
    }

    static List<String> none() { return Collections.emptyList(); }
}
