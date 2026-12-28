using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Net;
using System.Text;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using QuietOwl.Core;

namespace QuietOwl {
    /** Work done ahead of time, so that new tabs open at once and site icons are sharp. */
    sealed partial class MainForm {
        // ------------------------------------------------------------ one new tab, kept ready

        Tab spare; bool warming;
        IEnumerable<Tab> Live { get { return spare == null ? tabs : tabs.Concat(new[] { spare }); } }
        async void Warm(int wait) {
            if (warming || spare != null || fake) return; warming = true;
            try {
                await Task.Delay(wait); if (IsDisposed || env == null) return;
                var t = new Tab(); if (await Make(t) == null || IsDisposed) return;
                t.Web.Bounds = blank.Bounds; spare = t; Load(t, t.Url);
            } catch (Exception x) { Log("no tab kept ready: " + x.Message); } finally { warming = false; }
        }
        /** The tab kept ready, when it has finished loading. Another is made in its place. */
        Tab TakeSpare() {
            Tab t = spare; if (t == null || t.Core == null || !t.Drawn || t.Url != Tab.OWN + "home") return null;
            spare = null; t.Core.PostWebMessageAsJson(State("home", false, null, t)); Warm(700); return t;
        }

        // ------------------------------------------------------------ memory

        /** Tabs left alone for ten minutes give memory back. Doing it sooner made returning to them slow. */
        void Doze() {
            foreach (Tab t in tabs) if (t.Core != null) try {
                if (t == cur || t == Partner || IsFloat(t) || t.Loud) Awake(t);
                else if (!t.Low && Store.Now - t.Seen > 600000) { t.Low = true; t.Core.MemoryUsageTargetLevel = CoreWebView2MemoryUsageTargetLevel.Low; }
            } catch (Exception) { /* the page is going away */ }
        }
        static void Awake(Tab t) { t.Seen = Store.Now; if (!t.Low) return; t.Low = false; try { t.Core.MemoryUsageTargetLevel = CoreWebView2MemoryUsageTargetLevel.Normal; } catch (Exception) { } }

        // ------------------------------------------------------------ site icons

        /** Icons as the sites gave them. They are only ever decoded inside the browser engine, which hands back a plain PNG. */
        readonly Dictionary<string, byte[]> raw = new Dictionary<string, byte[]>(); readonly HashSet<string> asked = new HashSet<string>();
        static int PngWidth(string f) { try { using (var s = File.OpenRead(f)) { var b = new byte[24]; return s.Read(b, 0, 24) == 24 && b[1] == 'P' ? b[16] << 24 | b[17] << 16 | b[18] << 8 | b[19] : 0; } } catch (Exception) { return 0; } }
        bool Sharp(string host) { return PngWidth(IconFile(host)) >= 64; }
        long IconStamp(string host) { var f = new FileInfo(IconFile(host)); return f.Exists ? f.LastWriteTimeUtc.Ticks / 10000 : 0; }

        const string LINKS = "(()=>{const l=[];for(const e of document.querySelectorAll('link[rel][href]')){const r=e.rel.toLowerCase();if(!/(^|\\s)(icon|apple-touch-icon(-precomposed)?)(\\s|$)/.test(r))continue;const m=/(\\d+)x\\d+/i.exec(e.sizes&&e.sizes.value||''),s=m?+m[1]:/svg/.test(e.type)||/\\.svg($|\\?)/.test(e.href)?128:/apple/.test(r)?180:16;l.push([s,e.href])}l.sort((a,b)=>(a[0]>=96?a[0]:9999-a[0])-(b[0]>=96?b[0]:9999-b[0]));return l.filter(x=>x[0]>=48).slice(0,3).map(x=>x[1])})()";
        /** Looks for a large icon after a page has loaded: at most once a week for a site, and never in private tabs. */
        async void BigIcon(Tab t) {
            if (t.Priv || t.Own || t.Core == null || !t.Url.StartsWith("http") || !store.On("history", true)) return;
            string host = t.Top, site = Hosts.site(host), page = t.Url; bool main = host == site || host == "www." + site, sharp = Sharp(host);
            if (sharp && (!main || (DateTime.UtcNow - File.GetLastWriteTimeUtc(IconFile(host))).TotalDays < 7) || !asked.Add(site + main)) return;
            try {
                await Task.Delay(1200); if (t.Core == null || t.Top != host) { asked.Remove(site + main); return; }
                var l = ((store.Parse(await t.Core.ExecuteScriptAsync(LINKS)) as object[]) ?? new object[0]).Select(x => x + "").ToList(); l.Add(new Uri(new Uri(page), "/apple-touch-icon.png").AbsoluteUri);
                foreach (string u in l.Distinct()) {
                    if (!(u.StartsWith("https://") || u.StartsWith("http://") && Hosts.of(u) == host) || guard.Engine.check(u, Rule.IMAGE, host).blocked) continue;
                    string agent = t.Core == null ? null : t.Core.Settings.UserAgent; byte[] b = await Task.Run(() => Picture(u, agent)); if (b == null) continue;
                    raw[site] = b; Redraw(site); return;
                }
            } catch (Exception x) { Log("no large icon for " + site + ": " + x.Message); }
        }
        static byte[] Picture(string u, string agent) {
            try {
                var r = (HttpWebRequest)WebRequest.Create(u); r.Timeout = r.ReadWriteTimeout = 10000; r.MaximumAutomaticRedirections = 3; r.UserAgent = agent; r.Accept = "image/*"; r.AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate;
                using (var a = r.GetResponse()) using (var s = a.GetResponseStream()) using (var m = new MemoryStream()) { var b = new byte[16384]; int n; while ((n = s.Read(b, 0, b.Length)) > 0) { m.Write(b, 0, n); if (m.Length > 600000) return null; } var all = m.ToArray(); return Kind(all) == null ? null : all; }
            } catch (Exception) { return null; }
        }
        static string Kind(byte[] b) {
            if (b.Length < 40) return null; if (b[0] == 0x89 && b[1] == 'P') return "image/png"; if (b[0] == 0xFF && b[1] == 0xD8) return "image/jpeg"; if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return "image/gif"; if (b[0] == 'R' && b[1] == 'I' && b[8] == 'W') return "image/webp"; if (b[0] == 0 && b[1] == 0 && b[2] == 1 && b[3] == 0) return "image/x-icon";
            return Encoding.UTF8.GetString(b, 0, Math.Min(b.Length, 2000)).Contains("<svg") ? "image/svg+xml" : null;
        }
        /** Icons of sites that are neither on the home page nor bookmarked would tell where someone has been. */
        void ForgetIcons() {
            raw.Clear(); asked.Clear(); var keep = new HashSet<string>(store.Sites().Concat(store.Marks).Select(x => IconFile(Hosts.of(x.url))), StringComparer.OrdinalIgnoreCase);
            try { foreach (string f in Directory.GetFiles(Path.Combine(store.Dir, "icons"))) if (!keep.Contains(f)) File.Delete(f); } catch (IOException) { } catch (UnauthorizedAccessException) { }
        }
        void Redraw(string site) { Tab w = Live.FirstOrDefault(x => x.Core != null && x.Drawn && x.Url == Tab.OWN + "home" && !x.Priv); if (w != null) w.Core.PostWebMessageAsJson(store.Json(new { page = "icon", site })); }
        void Drawn(string site, string png) {
            if (site == null || !raw.Remove(site) || png == null || !png.StartsWith("data:image/png;base64,") || png.Length > 400000) return;
            try { var b = Convert.FromBase64String(png.Substring(22)); string f = IconFile(site); File.WriteAllBytes(f, b); if (PngWidth(f) != 128) { File.Delete(f); return; } marks.Fresh(site); foreach (Tab t in tabs) if (t.Core != null && t.Url == Tab.OWN + "home") t.Core.PostWebMessageAsJson("{\"page\":\"again\"}"); } catch (Exception x) { Log("icon not kept: " + x.Message); }
        }

        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool ShowWindow(IntPtr h, int how);
        /** Brings the window up as it was, maximized or not. */
        void Front() { if (WindowState == FormWindowState.Minimized) ShowWindow(Handle, 9); Activate(); }
    }
}
