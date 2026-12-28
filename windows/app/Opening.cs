using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using QuietOwl.Core;

namespace QuietOwl {
    /** Everything between a click and a page: blocking, encryption, warnings, pop-ups and downloads. The rules are the phone app's. */
    sealed partial class MainForm {
        readonly HashSet<string> plainOk = new HashSet<string>();      // sites opened without encryption after asking; forgotten when the app closes

        void Nav(Tab t, string u) { if (t.Core == null) return; if (!t.Set) { t.Next = u; return; } t.ByUs = true; try { t.Core.Navigate(u); } catch (ArgumentException) { t.ByUs = false; Tell("That address does not work", null, null); } }
        void Load(Tab t, string u) { if (!t.Set) { t.Next = u; return; } t.Tried = "";      // still being prepared: opened as soon as it is ready
            Nav(t, u.StartsWith(Tab.OWN) || !u.StartsWith("http") ? u : Ready(t, u)); }

        bool Plain(string u) { string h = Hosts.of(u); return u.StartsWith("http://", StringComparison.OrdinalIgnoreCase) && store.On("https", true) && !Hosts.local(h) && !plainOk.Contains(h) && !guard.Engine.isOff(h); }

        /** The address to really open: without tracking codes, and encrypted where possible. */
        string Ready(Tab t, string u) {
            t.PlainUrl = null; string h = Hosts.of(u); long now = Store.Now;
            if (store.On("links", true) && !guard.Engine.isOff(h)) { string c = guard.Engine.links.clean(u); if (c != u && (c != t.Cleaned || now - t.CleanedAt > 10000)) { t.Cleaned = u = c; t.CleanedAt = now; } }
            if (!Plain(u) || guard.Engine.threat(h)) return u;
            string rest = u.Substring(7), auth = rest.Split('/', '?', '#')[0];
            if (auth.EndsWith(":80")) rest = auth.Substring(0, auth.Length - 3) + rest.Substring(auth.Length); else if (Regex.IsMatch(auth, @":\d+$")) return u;
            if (h == t.Tried && now - t.TriedAt < 10000) return u;      // the site keeps sending us back
            t.Tried = h; t.TriedAt = now; Fallback(t, u); return "https://" + rest;
        }
        /** If the secure address does not work, or does not answer in time, ask about this one. */
        async void Fallback(Tab t, string u) { t.PlainUrl = u; await Task.Delay(10000); if ((object)t.PlainUrl == u && !IsDisposed) Fell(t); }
        bool Fell(Tab t) { string u = t.PlainUrl; if (u == null) return false; t.PlainUrl = null; Later(() => { if (t.Core != null) { t.Core.Stop(); Warn(t, u, Warning.PLAIN, null); } }); return true; }

        void Warn(Tab t, string u, int kind, string real) { t.WarnUrl = u; t.WarnKind = kind; t.WarnReal = real; t.WarnToken = Guid.NewGuid().ToString("N"); t.Loading = false; if (kind != Warning.PLAIN) store.Count("w", 1); Log("warn " + kind + " " + u); Nav(t, Tab.OWN + "warn/" + t.WarnToken); if (t == cur) top.Address(); }
        /** Shows a warning if one is due. */
        bool Stopped(Tab t, string u) {
            string h = Hosts.of(u);
            if (guard.Engine.threat(h)) { Warn(t, u, Warning.DANGER, null); return true; }
            string real = guard.Fake(h); if (real != null) { Warn(t, u, Warning.FAKE, real); return true; }
            if (Plain(u)) { Warn(t, u, Warning.PLAIN, null); return true; }
            return false;
        }
        void Answered(Tab t, string link) {
            string u = t.WarnUrl, real = t.WarnReal; if (u == null || !link.EndsWith("/" + t.WarnToken)) return;
            t.WarnUrl = t.WarnToken = null; string h = Regex.Replace(Hosts.of(u), "^www\\.", "");
            if (link.Contains("/act/open/")) {
                if (guard.Engine.threat(Hosts.of(u))) lock (Engine.accepted) Engine.accepted.Add(h);
                else if (guard.Fake(Hosts.of(u)) != null) store.Change("lookok", Hosts.site(h), true);
                else if (Plain(u)) { plainOk.Add(h); plainOk.Add("www." + h); }
                Load(t, u);
            } else if (link.Contains("/act/real/") && real != null) Load(t, "https://" + real + "/");
            else if (t.CanBack) t.Core.GoBack(); else Nav(t, Tab.OWN + "home");
        }

        void Stop(Tab t, string say, string to) { Hit(t); t.Moves++; store.Count("p", 1); Tell(say + Ui.Short(Hosts.of(to)), "Open", () => Open(to, t.Priv, true)); }

        void NavStart(Tab t, CoreWebView2NavigationStartingEventArgs e) {
            string u = e.Uri; bool ours = t.ByUs || e.IsRedirected && t.Chain; if (!e.IsRedirected) { ours = t.ByUs; t.Chain = t.ByUs; } t.ByUs = false;
            Log("nav " + u + (ours ? " (ours)" : "") + (e.IsRedirected ? " redirected" : "") + (e.IsUserInitiated ? " clicked" : ""));
            if (u.StartsWith(Tab.OWN)) {
                if (u.StartsWith(Tab.OWN + "act/")) { e.Cancel = true; Later(() => Answered(t, u)); return; }
                if (!ours && !t.Own && e.NavigationKind != CoreWebView2NavigationKind.BackOrForward && e.NavigationKind != CoreWebView2NavigationKind.Reload) { e.Cancel = true; return; }      // sites cannot open our pages
                t.LastMain = u; if (!u.StartsWith(Tab.OWN + "warn/")) t.WarnUrl = null; return;
            }
            if (!u.StartsWith("http://", StringComparison.OrdinalIgnoreCase) && !u.StartsWith("https://", StringComparison.OrdinalIgnoreCase)) {
                if (u.StartsWith("file:") && !ours && !t.Url.StartsWith("file:")) e.Cancel = true; return;
            }
            string to = Hosts.of(u), from = t.Own || t.WarnUrl != null || !t.Url.StartsWith("http") ? "" : Hosts.of(t.Url); bool again = e.NavigationKind == CoreWebView2NavigationKind.BackOrForward || e.NavigationKind == CoreWebView2NavigationKind.Reload;
            if (!ours && !again && from != "" && !Hosts.sameSite(to, from) && !guard.Engine.isOff(from) && !(e.IsUserInitiated && guard.Risky(to))) {
                if (guard.Engine.popupBlocked(u, from)) { e.Cancel = true; Stop(t, "Ad redirect blocked: ", u); return; }
                if (!e.IsUserInitiated && !e.IsRedirected) { e.Cancel = true; Stop(t, "Redirect blocked: ", u); return; }
            }
            bool form = false; try { form = e.RequestHeaders.Contains("Content-Type"); } catch (Exception) { }
            if (e.IsUserInitiated && !e.IsRedirected) t.Tried = "";
            string n = form || again || ours && !e.IsRedirected ? u : Ready(t, u);
            if (n != u) { e.Cancel = true; Later(() => Nav(t, n)); return; }
            if (guard.Risky(to) || Plain(u) && !form) { e.Cancel = true; Later(() => Stopped(t, u)); return; }
            if (Resting(to)) { e.Cancel = true; Later(() => Rest(t, u)); return; }
            t.WarnUrl = null; t.LastMain = u; t.Top = to; t.Off = guard.Engine.isOff(to); t.Loading = true; if (!e.IsRedirected) { t.Blocked = t.Pops = t.Moves = 0; }
            if (IsFloat(t)) flo.Moved(); if (t == cur) { video.Reset(); top.Invalidate(); }
        }
        /** Sites that set no background expect white; our own pages start in the theme's colour. */
        static System.Drawing.Color Paper(Tab t) { return t.Own || !t.Url.StartsWith("http") ? Ui.CARD : System.Drawing.Color.White; }
        void Source(Tab t) {
            string u = t.Core.Source; bool warn = u.StartsWith(Tab.OWN + "warn/"); if (!warn) t.WarnUrl = null;
            t.Url = u; t.Web.DefaultBackgroundColor = Paper(t); if (u.StartsWith("http") && !t.Own) { t.PlainUrl = null; t.Top = Hosts.of(u); t.Off = guard.Engine.isOff(t.Top); t.Hosts_.Add(t.Top); if (!t.Priv) store.Visit(u, null); } else { t.Title = ""; t.Icon = null; }
            if (t == cur) { top.Place(); top.Address(); } Titles(); Remember();
        }
        void NavDone(Tab t, CoreWebView2NavigationCompletedEventArgs e) {
            t.Loading = false; if (t == cur) top.Invalidate(); Log("done " + t.LastMain + " " + e.IsSuccess + " " + e.WebErrorStatus);
            if (e.IsSuccess) BigIcon(t);
            if (e.IsSuccess || e.WebErrorStatus == CoreWebView2WebErrorStatus.OperationCanceled) return;
            if (e.WebErrorStatus == CoreWebView2WebErrorStatus.HostNameNotResolved || e.WebErrorStatus == CoreWebView2WebErrorStatus.Disconnected) { t.PlainUrl = null; return; }
            Fell(t);
        }

        // ------------------------------------------------------------ requests

        void Hit(Tab t) { t.Blocked++; store.Hit(); if (t == cur) top.Invalidate(); }
        static int TypeOf(CoreWebView2WebResourceContext c, string u, string accept) {
            switch (c) { case CoreWebView2WebResourceContext.Script: return 1; case CoreWebView2WebResourceContext.Image: return 2; case CoreWebView2WebResourceContext.Stylesheet: return 4; case CoreWebView2WebResourceContext.XmlHttpRequest: case CoreWebView2WebResourceContext.Fetch: case CoreWebView2WebResourceContext.EventSource: return 8; case CoreWebView2WebResourceContext.Document: return 16; case CoreWebView2WebResourceContext.Media: case CoreWebView2WebResourceContext.TextTrack: return 32; case CoreWebView2WebResourceContext.Font: return 64; case CoreWebView2WebResourceContext.Ping: return 128; case CoreWebView2WebResourceContext.Websocket: return 256; default: return Engine.typeOf(u, null, accept); }
        }
        void Request(Tab t, CoreWebView2WebResourceRequestedEventArgs e) {
            string u = e.Request.Uri;
            if (u.StartsWith(Tab.OWN)) { e.Response = t.LastMain.StartsWith(Tab.OWN) ? OwnFile(t, u.Substring(Tab.OWN.Length)) : env.CreateWebResourceResponse(null, 404, "Not Found", ""); return; }
            if (!u.StartsWith("http") && !u.StartsWith("ws")) return;
            if (e.ResourceContext == CoreWebView2WebResourceContext.Document && u == t.LastMain.Split('#')[0]) return;
            string accept = null, origin = null; try { if (e.Request.Headers.Contains("Accept")) accept = e.Request.Headers.GetHeader("Accept"); if (e.Request.Headers.Contains("Origin")) origin = e.Request.Headers.GetHeader("Origin"); } catch (Exception) { }
            int type = TypeOf(e.ResourceContext, u, accept); var v = guard.Engine.check(u, type, t.LastMain.StartsWith(Tab.OWN) ? "" : t.Top);
            if (!v.blocked) return;
            Hit(t); var s = guard.Engine.standIn(v.redirect, u, type);
            string h = "Content-Type: " + s.mime + "; charset=utf-8\r\nAccess-Control-Allow-Origin: " + (origin ?? "*") + (origin != null ? "\r\nAccess-Control-Allow-Credentials: true" : "") + "\r\nCross-Origin-Resource-Policy: cross-origin\r\nCache-Control: no-store";
            e.Response = env.CreateWebResourceResponse(new MemoryStream(s.body), 200, "OK", h);
        }

        // ------------------------------------------------------------ words from pages

        void Heard(Tab t, string json, Action<string> back) {
            Dictionary<string, object> m; try { m = store.Parse(json) as Dictionary<string, object>; } catch (Exception) { return; }
            object k; if (m == null || !m.TryGetValue("k", out k) || !Equals(k, guard.Key)) return; Func<string, string> s = n => { object v; return m.TryGetValue(n, out v) ? v + "" : ""; };
            switch (s("t")) {
                case "v": if (IsFloat(t)) flo.Video.Report(s("id"), s("s"), c => back(store.Json(new { k = guard.Key, c }))); else if (t == cur) video.Report(s("id"), s("s"), c => back(store.Json(new { k = guard.Key, c }))); break;
                case "l": t.LinkUrl = s("h"); t.LinkAt = Store.Now; t.LinkButton = s("b") == "1" ? 1 : 0; break;
                case "c": Log("late rules for " + s("h")); back(store.Json(new { k = guard.Key, cfg = guard.Config(s("u"), s("h"), t.Top) })); break;
                case "p": string sel = s("sel"), host = s("host").ToLowerInvariant();
                    if (sel == "") { Tell("That would hide the video or most of the page. Click a smaller part.", "Try again", StartPick); break; } if (sel.Length > 600 || sel.IndexOf('{') >= 0 || sel.IndexOf('\n') >= 0) break;
                    store.Change("hide", host + "\t" + sel, true); guard.Apply(); Tell("Hidden here from now on", "Undo", () => { store.Change("hide", host + "\t" + sel, false); guard.Apply(); if (t.Core != null) t.Core.Reload(); }); break;
            }
        }

        // ------------------------------------------------------------ new windows

        static readonly HashSet<string> LOGIN = new HashSet<string> { "accounts.google.com", "appleid.apple.com", "www.facebook.com", "m.facebook.com", "login.microsoftonline.com", "login.live.com" };
        async void Popup(Tab t, CoreWebView2NewWindowRequestedEventArgs e) {
            e.Handled = true; string u = e.Uri ?? "", from = t.Top, to = Hosts.of(u); bool blank_ = !u.StartsWith("http");
            bool link = e.IsUserInitiated && Store.Now - t.LinkAt < 2000 && Same(t.LinkUrl, u), bad = !blank_ && guard.Engine.popupBlocked(u, from);
            bool ok = t.Own || guard.Engine.isOff(from) || LOGIN.Contains(to) || !blank_ && !bad && (Hosts.sameSite(to, from) || link);
            bool back = link && (t.LinkButton == 1 || (ModifierKeys & Keys.Control) != 0); Log("window " + u + " link=" + link + " ok=" + ok);
            var d = e.GetDeferral();
            try {
                if (ok) {
                    if (link && (guard.Risky(to) || Plain(u))) { Open(u, t.Priv, !back); return; }
                    var n = new Tab { Priv = t.Priv, Url = blank_ ? "about:blank" : u, Top = to }; tabs.Insert(Math.Max(0, tabs.IndexOf(t)) + 1, n); top.Invalidate();
                    var w = await Make(n); if (w == null) return; n.ByUs = true; e.NewWindow = w.CoreWebView2; if (!back) Pick(n); else w.Visible = false; return;
                }
                // to the page the window opened; in truth it stays empty and unseen
                Hit(t); t.Pops++; store.Count("p", 1); if (!blank_) Tell("Pop-up blocked: " + Ui.Short(to), "Open", () => Open(u, t.Priv, true));
                var g = new Tab { Priv = t.Priv }; var hidden = await Ghost(g, t); if (hidden != null) e.NewWindow = hidden;
            } catch (Exception x) { Log("window failed " + x.Message); } finally { d.Complete(); }
        }
        static bool Same(string a, string b) { return a != "" && a.TrimEnd('/') == (b ?? "").TrimEnd('/'); }
        async Task<CoreWebView2> Ghost(Tab g, Tab opener) {
            var w = new WebView2 { Visible = false, Size = new System.Drawing.Size(1, 1) }; Controls.Add(w); var o = env.CreateCoreWebView2ControllerOptions(); o.ProfileName = g.Priv ? "Private" : "Default"; o.IsInPrivateModeEnabled = g.Priv;
            await w.EnsureCoreWebView2Async(env, o); var c = w.CoreWebView2; c.IsMuted = true;
            // a window opened empty first and pointed somewhere later: decide when the address is known
            c.NavigationStarting += (x, e) => {
                if (!e.Uri.StartsWith("http")) return; e.Cancel = true; string u = e.Uri, h = Hosts.of(u);
                if (LOGIN.Contains(h) || Hosts.sameSite(h, opener.Top) && !guard.Engine.popupBlocked(u, opener.Top)) Later(() => Open(u, opener.Priv, true)); else Later(() => Tell("Pop-up blocked: " + Ui.Short(h), "Open", () => Open(u, opener.Priv, true)));
            };
            c.NewWindowRequested += (x, e) => e.Handled = true; c.DownloadStarting += (x, e) => e.Cancel = true;
            Drop(w); return c;
        }
        async void Drop(WebView2 w) { await Task.Delay(15000); if (!IsDisposed && !w.IsDisposed) { Controls.Remove(w); w.Dispose(); } }

        void External(CoreWebView2LaunchingExternalUriSchemeEventArgs e) {
            string u = e.Uri, s = u.Split(':')[0].ToLowerInvariant(); e.Cancel = true; if (s == "mailto") { try { Process.Start(u); } catch (Exception) { } return; }
            if (Regex.IsMatch(s, "^(file|search|search-ms|ms-msdt|ms-officecmd|ms-cxh.*|javascript|vbscript|data|res|shell|ldap)$") || !Regex.IsMatch(u, "^[a-zA-Z][a-zA-Z0-9+.-]*:")) { Tell("Blocked a link that tried to open a part of Windows", null, null); return; }
            Tell("This site wants to open another app (" + s + ")", "Allow", () => { try { Process.Start(u); } catch (Exception) { Tell("No app on this PC opens that link", null, null); } });
        }

        // ------------------------------------------------------------ downloads

        void Download(Tab t, CoreWebView2DownloadStartingEventArgs e) {
            string u = e.DownloadOperation.Uri, name = Path.GetFileName(e.ResultFilePath); string where = u.StartsWith("blob:") || u.StartsWith("data:") ? "https://" + t.Top + "/" : u;
            if (guard.Engine.threat(Hosts.of(where))) { e.Cancel = true; Tell("Dangerous download stopped: " + Ui.Short(Hosts.of(where)) + " is on a list of harmful sites", null, null); return; }
            var r = Downloads.check(name, e.DownloadOperation.MimeType, where, t.Top); if (r.level == 0) return;
            var d = e.GetDeferral();
            Later(() => {
                try {
                    string s = Downloads.name(name) + "\nfrom " + Hosts.of(where) + "\n\n" + string.Join("\n\n", r.why);
                    e.Cancel = MessageBox.Show(this, s + "\n\nDownload it?", r.level == 2 ? "This file looks like a trick" : "Download this file?", MessageBoxButtons.YesNo, r.level == 2 ? MessageBoxIcon.Warning : MessageBoxIcon.None, r.level == 2 ? MessageBoxDefaultButton.Button2 : MessageBoxDefaultButton.Button1) != DialogResult.Yes;
                } finally { d.Complete(); }
            });
        }

        void RightClick(Tab t, CoreWebView2ContextMenuRequestedEventArgs e) {
            if (t.Own) return; int at = 0; Action<string, Action> add = (s, a) => { var i = env.CreateContextMenuItem(s, null, CoreWebView2ContextMenuItemKind.Command); i.CustomItemSelected += (x, y) => Later(a); e.MenuItems.Insert(at++, i); };
            if (e.ContextMenuTarget.HasLinkUri && e.ContextMenuTarget.LinkUri.StartsWith("http")) {
                string l = e.ContextMenuTarget.LinkUri, w = e.ContextMenuTarget.HasLinkText ? e.ContextMenuTarget.LinkText : null;
                foreach (var i in e.MenuItems.Where(x => x.Name == "openLinkInNewWindow" || x.Name == "openLinkInNewTab").ToList()) e.MenuItems.Remove(i);
                add("Open link in new tab", () => Open(l, t.Priv, false)); add("Open link in split view", () => SplitWith(new Tab { Url = l, Top = Hosts.of(l), Priv = t.Priv })); add("Open link in private tab", () => Open(l, true, true)); if (!t.Priv) add("Add link to Watch later", () => AddLater(l, w));
            } else if (e.ContextMenuTarget.Kind == CoreWebView2ContextMenuTargetKind.Page) { if (!t.Priv) add("Add page to Watch later", () => AddLater(t.Url, t.Title)); add("Hide an ad", StartPick); }
            if (at > 0) e.MenuItems.Insert(at, env.CreateContextMenuItem("", null, CoreWebView2ContextMenuItemKind.Separator));
        }

        // ------------------------------------------------------------ reader view

        async void Read_() {
            Tab t = cur; if (t == null || t.Core == null || t.Own) return; string u = t.Url;
            string js = "(function(){try{" + File.ReadAllText(Path.Combine(data, "readability.js")) + ";var r=new Readability(document.cloneNode(true),{charThreshold:300}).parse();return r&&r.length>300?JSON.stringify({t:r.title||'',b:r.byline||'',c:r.content,d:r.dir||''}):''}catch(e){return ''}})()";
            Dictionary<string, object> j = null; try { j = store.Parse(store.Parse(await t.Core.ExecuteScriptAsync(js)) as string) as Dictionary<string, object>; } catch (Exception) { }
            if (j == null || t.Url != u) { Tell("No article found on this page", null, null); return; }
            Func<System.Drawing.Color, string> c = System.Drawing.ColorTranslator.ToHtml; Func<object, string> h = x => System.Security.SecurityElement.Escape(x + "");
            t.Reader = "<!doctype html><html" + (j["d"] as string == "rtl" ? " dir=rtl" : "") + "><head><meta charset=utf-8><title>" + h(j["t"]) + "</title><base href=\"" + h(u) + "\"><style>body{margin:0 auto;max-width:700px;padding:48px 24px 80px;background:" + c(Ui.CARD) + ";color:" + c(Ui.TEXT) + ";font:19px/1.65 Georgia,serif;overflow-wrap:break-word}h1{font-size:34px;line-height:1.2;margin:0 0 8px}.by{color:" + c(Ui.MUTED) + ";font:15px 'Segoe UI',sans-serif;margin-bottom:32px}a{color:" + c(Ui.INK) + "}img,video,svg{max-width:100%;height:auto}pre{overflow-x:auto}blockquote{margin:0;padding-left:18px;border-left:3px solid " + c(Ui.LINE) + "}</style></head><body><h1>"
                + h(j["t"]) + "</h1><div class=by>" + h((j["b"] as string == "" ? "" : j["b"] + ", ") + Ui.Short(Hosts.of(u))) + "</div>" + j["c"] + "</body></html>";
            Nav(t, Tab.OWN + "reader");
        }
    }
}
