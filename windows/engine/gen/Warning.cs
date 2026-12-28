// Generated from the Android source by tools/j2cs.py. Do not edit.
namespace QuietOwl.Core {
using QuietOwl.Core.J;
using System.Text;

/** The page shown instead of a dangerous or unencrypted one. No scripts; its two links only work with the token made for it. */
public class Warning {
    internal Warning() {}
    public static int PLAIN = 0, DANGER = 1, FAKE = 2;
    internal static string OWL = "M27,30C34,31 39,34 42,38H66C69,34 74,31 81,30C83,38 83,44 81,49V60C81,76 69,85 54,85C39,85 27,76 27,60V49C25,44 25,38 27,30z";

    internal static string esc(string s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    public static string html(int kind, string host, string real, string token, bool light) {
        string h = esc(host.Length > 80 ? "…" + host.substring(host.Length - 80) : host), bg = light ? "#F3F3F1" : "#151617", fg = light ? "#1B1D1E" : "#ECEDEC", dim = light ? "#5A5F62" : "#A3A9AC", owl = light ? "#D98E12" : "#F4B544";
        bool danger = kind == DANGER, fake = kind == FAKE;
        string r = esc(JString.valueOf(real));
        string title = danger ? "This site may be dangerous" : fake ? "Is this the site you wanted?" : "This site is not secure";
        string text = danger
                ? "<b>" + h + "</b> is on a list of sites reported for malware, stolen passwords or scams. It could harm your phone or trick you into giving away money or personal details.</p><p>Lists can be wrong. Only continue if you know this site and are sure of its address."
                : fake ? "<b>" + h + "</b> looks a lot like <b>" + r + "</b>, but it is a different site. Copies like this are often used to steal passwords and money.</p><p>If you did mean to come here, you can continue. You will not be asked again for this site."
                : "<b>" + h + "</b> did not offer a secure connection. Anyone on the same network could see what you do there, or change the page.</p><p>Reading is usually fine. Do not enter passwords, card details or personal information.";
        string back = fake ? "<a class=\"go\" href=\"quietowl:real/" + token + "\">Go to " + r + "</a>" : "<a class=\"go\" href=\"quietowl:back/" + token + "\">Go back</a>",
                on = "<a class=\"on\" href=\"quietowl:open/" + token + "\">" + (danger ? "Open the dangerous site" : fake ? "Continue to " + h : "Open without security") + "</a>";
        return "<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>" + title + "</title><style>"
                + "body{margin:0;background:" + bg + ";color:" + fg + ";font:16px/1.55 sans-serif}main{max-width:440px;margin:0 auto;padding:12vh 24px 40px}"
                + "svg{width:88px;height:88px;margin-left:-6px}h1{font-size:26px;line-height:1.25;font-weight:600;margin:20px 0 12px}p{margin:0 0 14px;color:" + dim + "}b{color:" + fg + ";font-weight:600;overflow-wrap:anywhere}"
                + "a{display:block;text-align:center;text-decoration:none;border-radius:14px;padding:14px 16px;margin-top:12px;overflow-wrap:anywhere}.go{background:" + owl + ";color:#1B1D1E;font-weight:600;margin-top:28px}.on{color:" + dim + "}"
                + "</style><main><svg viewBox=\"23 26 62 62\" aria-hidden=true><path fill=\"" + owl + "\" d=\"" + OWL + "\"/><g fill=\"" + bg + "\"><circle cx=42 cy=54 r=12.5 /><circle cx=66 cy=54 r=12.5 /><path d=\"M50.5 66h7L54 73z\"/></g><g fill=\"" + owl + "\"><circle cx=42 cy=54 r=4 /><circle cx=66 cy=54 r=4 /></g></svg>"
                + "<h1>" + title + "</h1><p>" + text + "</p>" + back + on + "</main></html>";
    }
}

}
