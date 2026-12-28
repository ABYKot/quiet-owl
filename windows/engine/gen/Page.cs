// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;


/** Builds the page-protection script and puts it into HTML. */
public class Page {
    internal Engine engine;
    internal string js;

    public Page(Engine e, Engine.Source assets)  { engine = e; js = Engine.text(assets.open("page.js")); }

    /** Script registered once in the built-in browser. It asks the app for each frame's rules, then removes the link to it. */
    public string browserScript(string bridge) {
        string b = Engine.quote(bridge);
        return "(function(){\nconst n=" + b + ",b=window[n];try{delete window[n]}catch(e){}\nif(!b)return;\n"
                + "let u=location.href,h=location.hostname;if(!h){try{u=parent.location.href;h=parent.location.hostname}catch(e){}}\nif(!h)return;\n"
                + "let X;try{X=JSON.parse(b.cfg(u,h))}catch(e){return}\n"
                + engine.library(null) + js + "\nqsRun(X,F,X.g?(t)=>b.hide(h,t):null,b);\n})();";
    }

    public string config(string url, string host) {
        return config(url, host, !engine.isOff(host));
    }

    /** level: fingerprint protection 0 off, 1 standard, 2 strict. seed: keeps strict's small changes the same within a site and a session. */
    public string config(string url, string host, bool on, int level, int seed) {
        string c = config(url, host, on);
        return !on || level == 0 || CHECKS.matcher(host).find() ? c : c.substring(0, c.Length - 1) + ",\"f\":" + level + ",\"n\":" + seed + "}";
    }
    /** "Are you human" boxes judge odd answers harshly, so they see the phone as it is. */
    internal static Pattern CHECKS = Pattern.compile("(^|\\.)(challenges\\.cloudflare\\.com|hcaptcha\\.com|recaptcha\\.net|arkoselabs\\.com|funcaptcha\\.com|captcha-delivery\\.com|geetest\\.com)$");

    public string config(string url, string host, bool on) {
        if (!on) return "{\"on\":false,\"g\":false,\"s\":[],\"c\":\"\"}";
        return "{\"on\":true,\"g\":" + (engine.genericAllowed(url, host) ? "true" : "false") + ",\"s\":" + Engine.json(engine.scriptletsFor(host))
                + ",\"c\":" + Engine.quote(engine.cssFor(url, host)) + "}";
    }

}

}
