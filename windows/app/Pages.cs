using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Text;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using QuietOwl.Core;

namespace QuietOwl {
    /** The app's own pages: home, history, bookmarks, watch later, settings, safety check, support. */
    sealed partial class MainForm {
        CoreWebView2WebResourceResponse OwnFile(Tab t, string path) {
            path = path.Split('?', '#')[0]; byte[] b = null; string type = "text/html", policy = "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";
            try {
                if (path.StartsWith("warn/")) { if (t.WarnUrl == null || !path.EndsWith("/" + t.WarnToken)) path = "home"; else { b = Encoding.UTF8.GetBytes(Warning.html(t.WarnKind, Hosts.of(t.WarnUrl), t.WarnReal, t.WarnToken, Ui.Light).Replace("quietowl:", Tab.OWN + "act/").Replace("harm your phone", "harm your PC").Replace("font:16px/1.55 sans-serif", "font:17px/1.55 'Segoe UI',sans-serif")); policy = "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'"; } }
                else if (path == "reader" && t.Reader != null) { b = Encoding.UTF8.GetBytes(t.Reader); policy = "default-src 'none'; img-src https: http: data:; media-src https: http:; style-src 'unsafe-inline'"; }
                else if (path.StartsWith("icon/raw/")) { if (raw.TryGetValue(path.Substring(9), out b)) type = Kind(b); policy = "default-src 'none'; style-src 'unsafe-inline'; sandbox"; }
                else if (path.StartsWith("icon/")) { string f = IconFile(path.Substring(5)); type = "image/png"; if (File.Exists(f)) b = File.ReadAllBytes(f); }
                else if (path.IndexOf("..") < 0 && System.Text.RegularExpressions.Regex.IsMatch(path, "^[a-z]+/?[a-z_-]*\\.(js|css|woff2?|ttf|jpg|png)$", System.Text.RegularExpressions.RegexOptions.IgnoreCase)) {
                    string f = path.StartsWith("wall/") && path.EndsWith(".jpg") && path.IndexOf('-') < 0 ? pics.Find(path.Substring(5, path.Length - 9)) ?? "" : Path.Combine(data, "pages", path.Replace('/', Path.DirectorySeparatorChar)); if (File.Exists(f)) b = File.ReadAllBytes(f);
                    type = path.EndsWith(".js") ? "text/javascript" : path.EndsWith(".css") ? "text/css" : path.EndsWith(".jpg") ? "image/jpeg" : path.EndsWith(".png") ? "image/png" : "font/" + Path.GetExtension(path).Substring(1);
                }
                if (b == null && path.IndexOf('.') < 0 && path.IndexOf('/') < 0) b = File.ReadAllBytes(Path.Combine(data, "pages", "app.html"));
            } catch (IOException) { b = null; }
            if (b == null) return env.CreateWebResourceResponse(null, 404, "Not Found", "Cache-Control: no-store");
            return env.CreateWebResourceResponse(new MemoryStream(b), 200, "OK", "Content-Type: " + type + "; charset=utf-8\r\nContent-Security-Policy: " + policy + "\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nCache-Control: no-store");
        }

        static object Row(Item i) { return new { i.url, title = i.title == "" ? Ui.Short(Hosts.of(i.url)) : i.title, host = Ui.Short(Hosts.of(i.url)), i.folder, i.t, i.pos, i.len }; }
        internal string State(string page, bool priv, string q, Tab t = null) {
            var o = new Dictionary<string, object> { { "page", page }, { "light", Ui.Light }, { "priv", priv }, { "version", VERSION }, { "colors", Ui.Hue < 0 ? null : PageColors() } };
            switch (page) {
                case "history": o["rows"] = (string.IsNullOrEmpty(q) ? store.History.Take(400) : store.Find(q, 400)).Select(Row).ToList(); o["on"] = store.On("history", true); break;
                case "bookmarks": o["rows"] = store.Marks.Select(i => new { i.url, title = i.title == "" ? Ui.Short(Hosts.of(i.url)) : i.title, bare = i.title == "", host = Ui.Short(Hosts.of(i.url)), i.folder }).ToList(); break;
                case "later": o["rows"] = store.Later.Select(Row).ToList(); break;
                case "settings":
                    foreach (string k in new[] { "restore", "guard", "https", "links", "history", "passwords", "smartscreen", "marksbar", "autoupdate", "report" }) o[k] = store.On(k, true); o["forget"] = store.On("forget", false);
                    o["search"] = store.Int("search", 0); o["searches"] = SEARCH.Select(x => x[0]).ToList(); o["theme"] = store.Int("theme", 0); o["finger"] = guard.Finger; o["skip"] = store.Int("skip", 0); o["text"] = TextSize; o["tl"] = Array.FindIndex(LANGS, x => x[0] == Lang); o["langs"] = LANGS.Select(x => x[1]).ToList(); o["motion"] = store.Int("motion", -1); o["sky"] = store.Int("sky", 1); o["wall"] = store.Str("wall", ""); o["match"] = store.On("match", true); o["hd"] = pics.List(); o["getting"] = pics.Busy; o["ownwall"] = OwnStamp();
                    o["threats"] = guard.ThreatCount; o["updated"] = Math.Min(store.Long("updated", 0), store.Long("threats", 0)); o["updating"] = guard.Updating; o["rules"] = guard.Engine == null ? 0 : guard.Engine.ruleCount; o["off"] = store.List("off"); o["hide"] = store.List("hide"); o["keep"] = store.List("keep"); break;
                case "safety":
                    string v = ""; try { v = env == null ? "" : env.BrowserVersionString; } catch (Exception) { }
                    long up = Math.Min(store.Long("updated", 0), store.Long("threats", 0)); o["engine"] = v.Split(' ')[0]; o["updated"] = up; o["updating"] = guard.Updating; o["old"] = up == 0 || Store.Now - up > 14 * 86400000L;
                    foreach (string k in new[] { "guard", "https", "links", "smartscreen" }) o[k] = store.On(k, true); o["finger"] = guard.Finger; o["forget"] = store.On("forget", false); o["off"] = store.List("off").Where(x => x != "sudoku-arena.net").ToList(); o["week"] = store.Week(); o["isdefault"] = IsDefault(); break;
                case "focus": o["end"] = FocusEnd; o["now"] = Store.Now; o["min"] = store.Int("focus.min", 25); o["sites"] = FocusSites; o["from"] = t == null ? null : t.FocusUrl; o["host"] = t == null || t.FocusUrl == null ? "" : Ui.Short(Hosts.of(t.FocusUrl)); o["today"] = store.Counted("f", 0); break;
                case "report": store.Week(); o["days"] = Enumerable.Range(0, 14).Select(i => 13 - i).Select(i => new { t = (long)(DateTime.Now.Date.AddDays(-i).ToUniversalTime() - new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc)).TotalMilliseconds, n = store.Counted("d", i), p = store.Counted("p", i), w = store.Counted("w", i), f = store.Counted("f", i) }).ToList(); break;
                case "update": o["busy"] = upd.Busy; o["ready"] = upd.Ready; o["next"] = upd.Version; o["notes"] = upd.Notes; o["date"] = upd.Date; o["auto"] = store.On("autoupdate", true); o["due"] = store.Long("upd.since", Store.Now) + Updater.WAIT; o["checked"] = store.Long("upd.checked", 0); break;
                case "support": o["mail"] = MAIL; break;
                default:
                    o["page"] = "home"; o["sites"] = store.Sites().Select(x => new { x.url, x.title, host = Hosts.site(Hosts.of(x.url)), pic = IconStamp(Hosts.of(x.url)) }).ToList(); o["week"] = store.Week(); o["wall"] = store.Str("wall", ""); o["ownwall"] = OwnStamp(); string[] mood = store.Str("wall.mood", "").Split(' '); o["pale"] = mood.Length == 4 && int.Parse(mood[3]) >= 50; string w = store.Str("w.url", null);
                    if (!priv && w != null) o["cont"] = new { url = w, title = store.Str("w.title", ""), pos = Convert.ToDouble(store.Get("w.pos") ?? 0), len = Convert.ToDouble(store.Get("w.len") ?? 0), host = Ui.Short(Hosts.of(w)) };
                    o["motion"] = store.Int("motion", -1); o["sky"] = store.Int("sky", 1); o["focus"] = Focusing ? FocusEnd : 0; if (!priv && (t == null || t != spare)) o["caught"] = store.Caught();
                    if (!priv) o["later"] = store.Later.Take(4).Select(Row).ToList(); break;
            }
            return store.Json(o);
        }

        void PageAsks(Tab t, string json) {
            Dictionary<string, object> m; try { m = store.Parse(json) as Dictionary<string, object>; } catch (Exception) { return; } if (m == null) return;
            Func<string, string> s = n => { object v; return m.TryGetValue(n, out v) ? v as string ?? (v == null ? null : v + "") : null; }; string page = t.Url.Substring(Tab.OWN.Length).Split('?', '#')[0], url = s("url");
            Action again = () => { if (t.Core != null && t.Own) t.Core.PostWebMessageAsJson(State(t.Url.Substring(Tab.OWN.Length).Split('?', '#')[0], t.Priv, s("q"), t)); };
            Log("page " + s("do"));
            switch (s("do")) {
                case "load": again(); t.Drawn = true; if (page == "home") foreach (string k in raw.Keys.ToList()) Redraw(k); break;
                case "icon": Drawn(s("site"), s("png")); break;
                case "go": if (url != null) { if (url.StartsWith(Tab.OWN)) Nav(t, url); else Go(url); } break;
                case "open": {
                    if (url == null || !url.StartsWith("http")) break; Item l = store.Later.Find(x => x.url == url); double pos = l != null ? l.pos : url == store.Str("w.url", "") ? Convert.ToDouble(store.Get("w.pos") ?? 0) : 0, len = l != null ? l.len : Convert.ToDouble(store.Get("w.len") ?? 0);
                    Tab have = s("new") == null ? tabs.FirstOrDefault(x => !x.Priv && x.Url == url) : null; if (have != null && !t.Priv) { Pick(have); break; }
                    Tab n = s("new") != null ? Open(url, t.Priv, false) : t; if (pos > 30 && pos < len - 1) { n.ResumeAt = pos; n.ResumeLen = len; } if (n == t) Load(t, url); break; }
                case "site.save": {
                    string u = Typed(s("address") ?? "") , name = (s("name") ?? "").Trim(); if (u == null || !u.StartsWith("http")) { Tell("Enter a web address, such as example.com", null, null); break; } var l = store.Sites(); int i = l.FindIndex(x => x.url == url); var n = new Item { url = u, title = name == "" ? Ui.Short(Hosts.of(u)) : name }; if (i >= 0) l[i] = n; else l.Add(n); store.SaveSites(l); again(); break; }
                case "site.remove": { var l = store.Sites(); var gone = l.Find(x => x.url == url); int i = l.IndexOf(gone); if (gone == null) break; l.Remove(gone); store.SaveSites(l); again(); Tell("Removed " + gone.title, "Undo", () => { var k = store.Sites(); k.Insert(Math.Min(i, k.Count), gone); store.SaveSites(k); again(); }); break; }
                case "site.order": { var want = ((m["urls"] as object[]) ?? new object[0]).Select(x => x + "").ToList(); var l = store.Sites(); store.SaveSites(l.OrderBy(x => { int i = want.IndexOf(x.url); return i < 0 ? 999 : i; })); break; }
                case "later.remove": store.Unlater(url); again(); break;
                case "cont.remove": { string was = store.Str("w.url", null); store.Set("w.url", null); again(); if (was != null) Tell("Removed from Home", "Undo", () => { store.Set("w.url", was); again(); }); break; }
                case "hist.remove": store.Forget(url); again(); break;
                case "mark.remove": store.Unmark(url); again(); top.Invalidate(); break;
                case "mark.save": { string u = Typed(s("address") ?? ""); if (u != null) store.SetMark(url, u, s("name") ?? "", s("folder") ?? ""); again(); break; }
                case "wall": PickWall(s("id") ?? "", again); break;
                case "set": SetFromPage(s("key"), m.ContainsKey("value") ? m["value"] : null); again(); break;
                case "focus.start": { int min; if (int.TryParse(s("value"), out min)) FocusStart(min); again(); break; }
                case "focus.stop": FocusStop(); again(); break;
                case "focus.add": FocusSite(s("address"), true); again(); break;
                case "focus.remove": if (!Focusing) FocusSite(s("item"), false); again(); break;
                case "focus.open": if (t.FocusUrl != null && !Focusing) { string u = t.FocusUrl; t.FocusUrl = null; Load(t, u); } break;
                case "upd.check": { var up = upd.Check(); again(); up.ContinueWith(x => Later(() => { Tell(x.Result, null, null); again(); })); break; }
                case "upd.now": UpdateNow(); break; case "upd.later": UpdateLater(); again(); break;
                case "update": { var up = guard.Update(true); again(); up.ContinueWith(x => Later(() => { Tell(x.Result, null, null); again(); })); break; }
                case "unhide": store.Change("hide", s("item"), false); guard.Apply(); again(); break;
                case "protect": store.Change("off", s("item"), false); guard.Apply(); again(); break;
                case "unkeep": store.Change("keep", s("item"), false); again(); break;
                case "clear": Clear_(t, again); break;
                case "hist.clear": ClearHistory(again); break;
                case "backup": using (var d = new SaveFileDialog { FileName = "Quiet Owl backup.json", Filter = "Quiet Owl backup|*.json" }) if (d.ShowDialog(this) == DialogResult.OK) try { File.WriteAllText(d.FileName, store.Backup(), new UTF8Encoding(false)); Tell("Backup saved", null, null); } catch (Exception) { Tell("The backup could not be saved there", null, null); } break;
                case "bring": using (var d = new OpenFileDialog { Filter = "Quiet Owl backup|*.json|All files|*.*" }) if (d.ShowDialog(this) == DialogResult.OK) try { int n = store.Restore(File.ReadAllText(d.FileName)); guard.Apply(); again(); Tell(n == 0 ? "Nothing new to add" : n + " sites and bookmarks added", null, null); } catch (Exception) { Tell("This file is not a Quiet Owl backup", null, null); } break;
                case "photo": using (var d = new OpenFileDialog { Filter = "Pictures|*.jpg;*.jpeg;*.png;*.bmp" }) if (d.ShowDialog(this) == DialogResult.OK) try { OwnPhoto(d.FileName); } catch (Exception) { Tell("That picture could not be used", null, null); } break;
                case "default": MakeDefault(); break;
                case "mail": Mail(s("subject") ?? "Quiet Owl", "\r\n\r\nQuiet Owl for Windows " + VERSION); break;
            }
        }
        static Dictionary<string, string> PageColors() {
            Func<int, int, double, string> f = (dark, light, s) => Css(System.Drawing.Color.FromArgb(Look.Tone(Ui.Hue, s, Ui.Light ? light : dark))); double n = Ui.Light ? .22 : .16;
            return new Dictionary<string, string> { { "bg", f(0x151617, 0xF3F3F1, n) }, { "card", f(0x1F2122, 0xFFFFFF, n) }, { "field", f(0x2A2D2E, 0xEAEAE7, n) }, { "line", f(0x34383A, 0xDDDEDB, n) }, { "hover", f(0x262A2B, 0xF0F0ED, n) }, { "ink", Css(Ui.INK) }, { "amber", Css(Ui.ACCENT) }, { "on", Css(Ui.ON_ACCENT) }, { "mark", Css(Ui.MARK) } };
        }
        void SetFromPage(string k, object v) {
            if (v is bool && new[] { "restore", "guard", "https", "links", "history", "passwords", "smartscreen", "forget", "marksbar", "autoupdate", "report", "match" }.Contains(k)) store.Set(k, v);
            else if (k == "text" && v is int) { Resize_((int)v); return; }
            else if (k == "tl" && v is int && (int)v >= 0 && (int)v < LANGS.Length) { store.Set("tl", LANGS[(int)v][0]); return; }
            else if (v is int && new[] { "search", "theme", "finger", "skip", "motion", "sky" }.Contains(k)) store.Set(k, v);
            else return;
            if (k == "marksbar") Arrange(); if (k == "theme" || k == "match") { Restyle(); Own_(); } guard.Apply();
            if (k == "smartscreen" || k == "passwords" || k == "finger") foreach (Tab t in Live) if (t.Core != null) { t.Core.Settings.IsReputationCheckingRequired = store.On("smartscreen", true); t.Core.Settings.IsPasswordAutosaveEnabled = !t.Priv && store.On("passwords", true); t.Core.Profile.PreferredTrackingPreventionLevel = guard.Finger == 2 ? CoreWebView2TrackingPreventionLevel.Strict : CoreWebView2TrackingPreventionLevel.Balanced; }
            if (k == "history" && Equals(v, false)) store.Set("w.url", null);
        }
        async void ClearHistory(Action again) {
            if (MessageBox.Show(this, "Clear all history? Every page in this list is removed, and so is the Continue watching card. You stay signed in to sites. Your bookmarks and Watch later list stay.", "Clear all history", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
            store.Forget(null); store.Set("w.url", null); store.Set("ownskip", null); closed.Clear(); ForgetIcons(); again();
            Tab any = tabs.FirstOrDefault(x => !x.Priv && x.Core != null); if (any != null) try { await any.Core.Profile.ClearBrowsingDataAsync(CoreWebView2BrowsingDataKinds.BrowsingHistory); } catch (Exception) { /* the tab was closed */ }
            Tell("History cleared", null, null);
        }
        async void Clear_(Tab t, Action again) {
            if (MessageBox.Show(this, "Clear history, cookies and saved page data? You will be signed out of sites in Quiet Owl. Your sites, bookmarks, passwords and Watch later list stay.", "Clear browsing data", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
            store.Forget(null); store.Set("w.url", null); store.Set("ownskip", null); closed.Clear(); raw.Clear(); asked.Clear(); try { Directory.Delete(Path.Combine(store.Dir, "icons"), true); } catch (IOException) { }
            Tab any = tabs.FirstOrDefault(x => !x.Priv && x.Core != null); if (any != null) await any.Core.Profile.ClearBrowsingDataAsync(CoreWebView2BrowsingDataKinds.AllSite | CoreWebView2BrowsingDataKinds.DiskCache | CoreWebView2BrowsingDataKinds.BrowsingHistory | CoreWebView2BrowsingDataKinds.DownloadHistory);
            Tell("Browsing data cleared", null, null); again();
        }

        static bool IsDefault() { try { return Microsoft.Win32.Registry.GetValue(@"HKEY_CURRENT_USER\Software\Microsoft\Windows\Shell\Associations\UrlAssociations\https\UserChoice", "ProgId", "") as string == "QuietOwlURL"; } catch (Exception) { return false; } }
        void MakeDefault() {
            try { Program.Register(Application.ExecutablePath); Process.Start("ms-settings:defaultapps?registeredAppUser=Quiet%20Owl"); Tell("Choose Quiet Owl for HTTP and HTTPS in the window that opened", null, null); }
            catch (Exception) { Tell("Open Windows Settings, Default apps, and choose Quiet Owl", null, null); }
        }
    }
}
