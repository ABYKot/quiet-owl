using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using QuietOwl.Core;

namespace QuietOwl {
    /** Checks the installed app against small pages it serves itself. Run with: QuietOwl.exe --selftest C:\folder  */
    static class SelfTest { public static void Run(MainForm f, string o) { f.TestTo(o); } public static void Look(MainForm f, string o) { f.LookTo(o); } }

    sealed partial class MainForm {
        internal string EngineArgs = "";
        internal async void LookTo(string dir) {      // the window alone, without a browser engine
            await Task.Delay(1500); string[] n = { "Sudoku Arena", "How the Mumbai local runs on time - YouTube", "Indian scops owl", "Private", "Internet Archive: a long page title that does not fit" }, u = { "https://sudoku-arena.net/", "https://www.youtube.com/watch?v=a", "https://en.wikipedia.org/wiki/Owl", Tab.OWN + "home", "https://archive.org/details/movies" };
            for (int i = 0; i < 5; i++) tabs.Add(new Tab { Title = n[i], Url = u[i], Top = Hosts.of(u[i]), Priv = i == 3, Blocked = i * 14, Loud = i == 1 }); cur = tabs[1]; store.SetMark(null, u[1], n[1], ""); top.Place(); top.Address(); Titles();
            strip.Visible = true; video.Report("a", "90000 0 640.0 0.0 1500.0 0 1 0 0 0 0 1 1", s => { }); strip.Tick(); Tell("Pop-up blocked: play-now.example", "Open", () => { }); tick.Stop(); Arrange(); await Task.Delay(400); Shot(Path.Combine(dir, "dark.png"));
            store.Set("theme", 1); Restyle(); strip.Visible = false; notice.Visible = false; cur = tabs[0]; cur.Off = true; top.Address(); Arrange(); await Task.Delay(300); Shot(Path.Combine(dir, "light.png"));
            store.Set("theme", 2); Restyle(); cur = tabs[3]; top.Place(); top.Address(); Typing("owl"); await Task.Delay(400); Shot(Path.Combine(dir, "private.png")); HideSuggest(); MainMenu(); await Task.Delay(500); Shot(Path.Combine(dir, "menu.png")); Environment.Exit(0);
        }
        void Shot(string f) { var r = Bounds; using (var b = new Bitmap(r.Width, r.Height)) { using (var g = Graphics.FromImage(b)) g.CopyFromScreen(r.Location, Point.Empty, r.Size); b.Save(f, System.Drawing.Imaging.ImageFormat.Png); } }

        internal void TestTo(string dir) {
            Directory.CreateDirectory(dir); var log = new StringBuilder(); int bad = 0, n = 0; Action<string, bool, string> ok = (what, good, more) => { n++; if (!good) bad++; log.AppendLine((good ? "ok    " : "FAIL  ") + what + (more == null ? "" : "   [" + more + "]")); File.WriteAllText(Path.Combine(dir, "report.txt"), log.ToString()); };
            Log = s => { log.AppendLine("      " + s); };
            var srv = new TcpListener(IPAddress.Loopback, 0); srv.Start(); int port = ((IPEndPoint)srv.LocalEndpoint).Port; new Thread(() => { while (true) { try { var c = srv.AcceptTcpClient(); ThreadPool.QueueUserWorkItem(_ => Serve(c, port)); } catch (Exception) { return; } } }) { IsBackground = true }.Start();
            EngineArgs = " --host-resolver-rules=\"MAP *.test 127.0.0.1\""; store.Set("restore", false); store.Set("updated", Store.Now); store.Set("threats", Store.Now);
            Started = async () => {
                try {
                    ok("engine " + env.BrowserVersionString, true, null); ok("lists", guard.Engine.ruleCount > 100000 && guard.ThreatCount > 100000, guard.Engine.ruleCount + " rules, " + guard.ThreatCount + " danger sites"); ok("scale", true, Dots + " dpi, " + Environment.OSVersion.Version);
                    Func<Func<bool>, int, Task<bool>> until = async (f, ms) => { for (int i = 0; i < ms / 100; i++) { if (f()) return true; await Task.Delay(100); } return f(); };
                    Func<string, Task<string>> js = async s => cur.Core == null ? "none" : (await cur.Core.ExecuteScriptAsync(s)).Trim('"').Replace("\\\"", "\"");
                    await until(() => cur != null && cur.Core != null && !cur.Loading, 15000); await Task.Delay(1500); Tab t = cur;
                    ok("home page", await js("document.querySelectorAll('.site').length") == "5", await js("location.href+' '+document.body.innerText.slice(0,60)")); await Pic(dir, "1 home");
                    string a = "http://site.test:" + port + "/";
                    Load(t, a); ok("asks before an unencrypted site", await until(() => t.WarnUrl == a && t.Url.StartsWith(Tab.OWN + "warn/"), 15000), t.Url); await Task.Delay(600); await Pic(dir, "2 warning"); await Click("a.on");
                    ok("opens it after asking", await until(() => t.Url == a && !t.Loading, 15000), t.Url); await Task.Delay(2500);
                    string got = await js("JSON.stringify(window.R)"); ok("page checks", got.Contains("\"hidden\":true") && got.Contains("\"webview\":false") && got.Contains("\"cores\":8") && got.Contains("\"gpc\":true") && got.Contains("\"ad\":\"stand-in\"") && got.Contains("\"bait\":true"), got);
                    ok("rules in frames", got.Contains("\"frame\":{") && got.Split(new[] { "\"frame\":{" }, StringSplitOptions.None).Last().Contains("\"gpc\":true"), null); ok("no late rules", !log.ToString().Contains("late rules"), null); ok("counts blocked", t.Blocked > 0, t.Blocked + "");
                    ok("app link hidden from page", await js("String(window.chrome&&chrome.webview)") == "undefined", null);
                    ok("pop-up without a click", await js("window.P=window.open('http://popads.net/x');!!window.P") != "null" && await until(() => t.Pops > 0, 6000) && tabs.Count == 1, "tabs " + tabs.Count + " pops " + t.Pops);
                    Load(t, a + "jump"); ok("forced redirect", await until(() => t.Moves > 0, 8000) && t.Url == a + "jump", t.Url);      // the page moves by itself: scripts run from here count as a click
                    Load(t, a); await until(() => t.Url == a && !t.Loading, 8000); await Task.Delay(1500);
                    await Click("#same"); ok("ordinary link", await until(() => t.Url.EndsWith("/two"), 8000), t.Url); Do("back"); ok("back", await until(() => t.Url == a && !t.Loading, 8000), t.Url); await Task.Delay(1500);
                    await Click("#blank"); ok("clicked link opens a tab", await until(() => tabs.Count == 2 && cur != t, 8000), "tabs " + tabs.Count + " " + cur.Url); await until(() => cur.WarnUrl != null, 5000); if (cur != t) { Close(cur); await Task.Delay(800); } ok("closing goes back", cur == t && t.Web.Visible, null);
                    Load(t, a + "video"); await until(() => t.Url.EndsWith("/video"), 8000); ok("video found", await until(() => video.On, 12000), null); ok("skip buttons shown", await until(() => strip.Visible, 4000), "site has its own: " + video.BuiltIn); double p0 = video.Pos; video.Send("s10"); ok("+10 seconds", await until(() => video.Pos > p0 + 8, 5000), p0 + " to " + video.Pos); await Pic(dir, "3 video"); sleepAt = Store.Now; ok("sleep timer", await until(() => video.On && video.Paused, 5000), null);
                    Full(true); await Task.Delay(500); ok("full screen", Bounds == Screen.FromControl(this).Bounds, Bounds + ""); Full(false); await Task.Delay(500);
                    Load(t, "https://hdfcbannk.com/"); ok("fake site", await until(() => t.WarnKind == Warning.FAKE && t.WarnUrl != null, 8000), t.WarnReal);
                    string evil = Engine.text(File.OpenRead(Path.Combine(data, "threats", "tif.txt"))).Split('\n').First(x => x.Length > 5 && x[0] != '#').Trim(); Load(t, "https://" + evil + "/"); ok("dangerous site", await until(() => t.WarnKind == Warning.DANGER && t.WarnUrl != null, 8000), evil);
                    Load(t, "http://example.com/?utm_source=x&id=1"); bool net = await until(() => t.Url == "https://example.com/?id=1", 15000); ok("secure first and clean link (needs internet)", net, t.Url);
                    Load(t, "https://www.youtube.com/"); await until(() => t.Url.Contains("youtube.com") && !t.Loading, 20000); await Task.Delay(5000); ok("YouTube opens (needs internet)", (await js("document.title")).Contains("YouTube"), await js("document.title+' '+document.querySelectorAll('ytd-app').length")); await Pic(dir, "4 youtube");
                    Page("settings", false); await until(() => t.Url.EndsWith("settings"), 8000); await Task.Delay(1000); ok("settings page", int.Parse(await js("document.querySelectorAll('.set').length")) > 12, null); Page("safety", false); await Task.Delay(1500); await Pic(dir, "5 safety");
                    var pv = Open(a, true, true); ok("private tab", await until(() => pv.Core != null, 10000) && pv.Core.Profile.IsInPrivateModeEnabled, null); await Task.Delay(1000); Close(pv);
                    ok("problems file", !File.Exists(Path.Combine(store.Dir, "problems.txt")), File.Exists(Path.Combine(store.Dir, "problems.txt")) ? File.ReadAllText(Path.Combine(store.Dir, "problems.txt")) : null);
                } catch (Exception x) { ok("stopped early", false, x.ToString()); }
                log.AppendLine(n + " checks, " + bad + " failed"); File.WriteAllText(Path.Combine(dir, "report.txt"), log.ToString()); srv.Stop(); Environment.Exit(bad);
            };
        }
        async Task Pic(string dir, string name) { try { Activate(); await Task.Delay(200); Shot(Path.Combine(dir, name + ".png")); using (var f = File.Create(Path.Combine(dir, name + " page.png"))) await cur.Core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png, f); } catch (Exception x) { Log("no picture: " + x.Message); } }
        /** A real mouse click, as far as the page can tell. */
        async Task Click(string css) {
            string r = await cur.Core.ExecuteScriptAsync("(()=>{const r=document.querySelector(" + store.Json(css) + ").getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()"); var p = store.Parse(r) as object[]; if (p == null) return;
            foreach (string k in new[] { "mousePressed", "mouseReleased" }) await cur.Core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", store.Json(new { type = k, x = Convert.ToDouble(p[0]), y = Convert.ToDouble(p[1]), button = "left", buttons = 1, clickCount = 1 }));
        }
        static void Serve(TcpClient c, int port) {
            try { using (c) { var s = c.GetStream(); s.ReadTimeout = 5000; var b = new byte[8192]; int n = 0; string q = ""; while (!q.Contains("\r\n\r\n")) { int k = s.Read(b, 0, b.Length); if (k <= 0) return; n += k; q += Encoding.ASCII.GetString(b, 0, k); }
                string path = q.Split(' ')[1], type = "text/html", extra = "", status = "200 OK"; byte[] body;
                string check = "R.cores=navigator.hardwareConcurrency;R.gpc=navigator.globalPrivacyControl;R.webview=!!(window.chrome&&chrome.webview);";
                if (path == "/v.webm") {
                    byte[] v = File.ReadAllBytes(Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "data", "test.webm")); int f = 0, e = v.Length - 1; int at = q.IndexOf("Range: bytes=", StringComparison.OrdinalIgnoreCase); if (at >= 0) { string[] r = q.Substring(at + 13).Split('\r')[0].Split('-'); f = int.Parse(r[0]); if (r[1] != "") e = int.Parse(r[1]); status = "206 Partial Content"; extra = "Content-Range: bytes " + f + "-" + e + "/" + v.Length + "\r\n"; }
                    body = v.Skip(f).Take(e - f + 1).ToArray(); type = "video/webm"; extra += "Accept-Ranges: bytes\r\n";
                } else body = Encoding.UTF8.GetBytes(path == "/frame" ? "<script>var R={};" + check + "parent.postMessage(R,'*')</script>frame"
                    : path == "/jump" ? "<title>jump</title>moving<script>setTimeout(()=>{location.href='http://other.test:" + port + "/'},1500)</script>" : path == "/two" ? "<title>two</title>second page" : path == "/video" ? "<title>video</title><body style='margin:0'><video id=v src=/v.webm width=800 height=450 muted autoplay loop></video><script>v.play()</script>"
                    : "<title>site</title><style>body{font:16px sans-serif}</style><script>var R={};" + check + "addEventListener('message',e=>{if(e.data&&e.data.cores)R.frame=e.data})</script><h1>Test page</h1><p><a id=same href=/two>same site</a> <a id=blank target=_blank href='http://third.test:" + port + "/two'>new tab</a></p><div id=ad class='adsbygoogle-noablate ad-slot-banner'>promo</div><div id=b class='adsbox ad-banner'>x</div><iframe src='http://frame.test:" + port + "/frame' width=300 height=60></iframe><script>R.ad='failed'</script><script src='https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js' onload=\"R.ad='stand-in'\"></script><script>setTimeout(()=>{R.bait=b.offsetHeight>0;R.hidden=true},900)</script>");
                byte[] h = Encoding.ASCII.GetBytes("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.Length + "\r\n" + extra + "Connection: close\r\n\r\n"); s.Write(h, 0, h.Length); if (!q.StartsWith("HEAD")) s.Write(body, 0, body.Length); } } catch (Exception) { /* the browser hung up */ }
        }
    }
}
