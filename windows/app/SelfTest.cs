#if SELFTEST      // only in the build that runs the checks, never in the one people download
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
            EngineArgs = " --host-resolver-rules=\"MAP *.test 127.0.0.1\""; store.Set("restore", false); store.Set("upd.checked", Store.Now); store.Set("updated", Store.Now); store.Set("threats", Store.Now);
            Started = async () => {
                try {
                    ok("engine " + env.BrowserVersionString, true, null); ok("lists", guard.Engine.ruleCount > 100000 && guard.ThreatCount > 100000, guard.Engine.ruleCount + " rules, " + guard.ThreatCount + " danger sites"); ok("scale", true, Dots + " dpi, " + Environment.OSVersion.Version);
                    Func<Func<bool>, int, Task<bool>> until = async (f, ms) => { for (int i = 0; i < ms / 100; i++) { if (f()) return true; await Task.Delay(100); } return f(); };
                    Func<string, Task<string>> js = async s => cur.Core == null ? "none" : (await cur.Core.ExecuteScriptAsync(s)).Trim('"').Replace("\\\"", "\"");
                    await until(() => cur != null && cur.Core != null && !cur.Loading, 15000); await Task.Delay(1500); Tab t = cur;
                    for (int i = 0; i < 40 && await js("document.querySelectorAll('.site').length") != "5"; i++) await Task.Delay(100);
                    ok("home page", await js("document.querySelectorAll('.site').length") == "5", await js("location.href+' '+document.body.innerText.slice(0,60)")); await Pic(dir, "1 home");
                    string a = "http://site.test:" + port + "/", part = Environment.GetEnvironmentVariable("QO_PART") ?? ""; Func<string, bool> run = x => part == "" || part == x;
                    if (run("base")) {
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
                    }
                    if (!run("base")) { plainOk.Add("site.test"); plainOk.Add("third.test"); Load(t, a); await until(() => t.Url == a && !t.Loading, 8000); }
                    if (run("new")) { await TestNew(t, a, dir, ok, until, js); t = cur; } if (run("float")) { await TestFloat(t, a, dir, ok, until, js); t = cur; }
                    if (run("look")) {
                        // colours: same brightness as the standard ones for every hue, so text stays readable
                        double worst = 0; foreach (int like in new[] { 0x101112, 0x1F2122, 0x34383A, 0xF4B544, 0x2A1B00, 0x7A5200, 0xE6E6E3, 0xF9F9F8 }) for (int h = 0; h < 360; h += 15) worst = Math.Max(worst, Math.Abs((Look.Lum(Look.Tone(h, .82, like)) + .05) / (Look.Lum(like) + .05) - 1)); ok("wallpaper colours keep their brightness", worst < .04, worst.ToString("0.000"));
                        store.Set("theme", 0); string all = "";
                        foreach (string w in new[] { "train", "dusk", "pines", "dunes", "sea" }) { Wall(w); all += w + " " + Ui.Hue + (Ui.Light ? " light " : " dark ") + Css(Ui.ACCENT) + "; "; if (w == "dusk" || w == "pines" || w == "sea") { Page("home", false); await until(() => t.Url.EndsWith("home") && !t.Loading, 5000); await Task.Delay(700); await Pic(dir, "22 " + w); } }
                        ok("colours follow the wallpaper", Ui.Hue >= 0, all); Page("settings", false); await until(() => t.Url.EndsWith("settings") && !t.Loading, 5000); await Task.Delay(600); ok("pages use them too", (await js("getComputedStyle(document.documentElement).getPropertyValue('--amber')")).Contains(Css(Ui.ACCENT)), null);
                        await js("document.querySelector('.walls').scrollIntoView({block:'center'})"); await Task.Delay(300); await Pic(dir, "23 chooser");
                        await js("document.querySelector('[data-set=match]').click()"); ok("matching can be turned off", await until(() => Ui.Hue < 0, 4000), null); store.Set("match", null); Wall(null); ok("no wallpaper, standard colours", Css(Ui.ACCENT) == "#f4b544", Css(Ui.ACCENT));
                        string from = Environment.GetEnvironmentVariable("QO_WALL");      // folder address with the full pictures
                        if (from != null) {
                            pics.Base = from; Page("settings", false); await until(() => t.Url.EndsWith("settings") && !t.Loading, 5000); await Task.Delay(500); await js("document.querySelector('.walls.hd').scrollIntoView({block:'center'})"); await Task.Delay(500); await Pic(dir, "24 free pictures"); int got = 0; string moods = "";
                            foreach (var p in pics.All.ToArray()) { await js("document.querySelector('[data-wall=" + p.id + "]').click()"); if (await until(() => store.Str("wall", "") == p.id && pics.Busy == null, 15000)) got++; moods += p.id + " " + Ui.Hue + (Ui.Light ? " light; " : " dark; "); Page("home", false); await until(() => t.Url.EndsWith("home") && !t.Loading, 5000); await Task.Delay(600); await Pic(dir, "25 " + p.id); Page("settings", false); await until(() => t.Url.EndsWith("settings") && !t.Loading, 5000); await Task.Delay(300); }
                            ok("every free picture downloads and applies", got == pics.All.Count && got > 0, got + ": " + moods);
                        }
                        // own photo: turned upright, and a second one replaces the first
                        string shot = Path.Combine(store.Dir, "shot.jpg");
                        using (var b = new Bitmap(400, 200)) { using (var g = Graphics.FromImage(b)) { g.Clear(Color.Red); g.FillRectangle(Brushes.Blue, 0, 0, 200, 200); } var tag = (System.Drawing.Imaging.PropertyItem)System.Runtime.Serialization.FormatterServices.GetUninitializedObject(typeof(System.Drawing.Imaging.PropertyItem)); tag.Id = 0x112; tag.Type = 3; tag.Len = 2; tag.Value = new byte[] { 6, 0 }; b.SetPropertyItem(tag); b.Save(shot, System.Drawing.Imaging.ImageFormat.Jpeg); }
                        OwnPhoto(shot); bool up; using (var i = Image.FromFile(pics.Find("own"))) using (var b = new Bitmap(i)) up = b.Width == 200 && b.Height == 400 && b.GetPixel(100, 50).B > 150 && b.GetPixel(100, 350).R > 150; ok("a sideways photo is turned upright", up, null);
                        long one = OwnStamp(); await Task.Delay(30); OwnPhoto(shot); ok("a new photo replaces the old one on screen", OwnStamp() != one && State("home", false, null).Contains(OwnStamp() + ""), null); File.Delete(pics.Find("own")); WallMood(); ok("a missing photo falls back to no wallpaper", store.Str("wall", "") == "", null); Wall(null);
                        // free pictures: fetched from a stand-in server, and refused when they are not the promised file
                        if (pics.All.Count > 0) {
                            var p = pics.All[0]; string real = pics.Base, sum = p.sum; if (pics.Find(p.id) != null) File.Delete(pics.Find(p.id)); pics.Base = a + "wall-"; p.sum = "00"; PickWall(p.id, () => { }); await until(() => pics.Busy == null, 8000); await Task.Delay(300); ok("a wrong picture is refused", pics.Find(p.id) == null && store.Str("wall", "") == "", null); p.sum = sum; pics.Base = real;
                        }
                    }
                    if (run("web")) {
                    Load(t, "https://hdfcbannk.com/"); ok("fake site", await until(() => t.WarnKind == Warning.FAKE && t.WarnUrl != null, 8000), t.WarnReal);
                    string evil = Engine.text(File.OpenRead(Path.Combine(data, "threats", "tif.txt"))).Split('\n').First(x => x.Length > 5 && x[0] != '#').Trim(); Load(t, "https://" + evil + "/"); ok("dangerous site", await until(() => t.WarnKind == Warning.DANGER && t.WarnUrl != null, 8000), evil);
                    Load(t, "http://example.com/?utm_source=x&id=1"); bool net = await until(() => t.Url == "https://example.com/?id=1", 15000); ok("secure first and clean link (needs internet)", net, t.Url);
                    Load(t, "https://www.youtube.com/"); await until(() => t.Url.Contains("youtube.com") && !t.Loading, 20000); await Task.Delay(5000); ok("YouTube opens (needs internet)", (await js("document.title")).Contains("YouTube"), await js("document.title+' '+document.querySelectorAll('ytd-app').length")); await Pic(dir, "4 youtube");
                    Page("settings", false); await until(() => t.Url.EndsWith("settings"), 8000); await Task.Delay(1000); ok("settings page", int.Parse(await js("document.querySelectorAll('.set').length")) > 12, null); Page("safety", false); await Task.Delay(1500); await Pic(dir, "5 safety");
                    }
                    if (run("youtube")) {
                        Load(t, "https://www.youtube.com/watch?v=aqz-KE-bpKQ"); await until(() => t.Url.Contains("watch") && !t.Loading, 20000); await Task.Delay(3000); Log("before a click: " + await js("(v=>v?v.paused+' ready='+v.readyState+' at='+v.currentTime:'no video')(document.querySelector('#movie_player video'))")); if (!video.Playing) await Click("#movie_player video"); bool plays = await until(() => video.On && video.Playing, 12000); await Task.Delay(2000); Float_(); ok("YouTube video floats (needs internet)", await until(() => flo != null && flo.OnlyVideo && flo.Video.Playing, 12000), "playing before " + plays); if (flo != null) { var f = flo; f.Wide(720); f.Show_ = true; await Task.Delay(2500); FloatShot(f, Path.Combine(dir, "20 youtube floating.png")); double y0 = f.Video.Pos; f.Video.Send("s10"); ok("YouTube +10 seconds in it", await until(() => f.Video.Pos > y0 + 8, 6000), y0 + " to " + f.Video.Pos); Dock(true); ok("YouTube comes back", await until(() => flo == null && cur == t && t.Web.Parent == this, 6000), null); await Task.Delay(1200); await Pic(dir, "21 youtube back"); }
                    }
                    var pv = Open(a, true, true); ok("private tab", await until(() => pv.Core != null, 10000) && pv.Core.Profile.IsInPrivateModeEnabled, null); await Task.Delay(1000); Close(pv);
                    ok("problems file", !File.Exists(Path.Combine(store.Dir, "problems.txt")), File.Exists(Path.Combine(store.Dir, "problems.txt")) ? File.ReadAllText(Path.Combine(store.Dir, "problems.txt")) : null);
                } catch (Exception x) { ok("stopped early", false, x.ToString()); }
                log.AppendLine(n + " checks, " + bad + " failed"); File.WriteAllText(Path.Combine(dir, "report.txt"), log.ToString()); srv.Stop(); Environment.ExitCode = bad; installing = true; Close();
            };
        }
        /** The features new in 1.3. */
        async Task TestNew(Tab t, string a, string dir, Action<string, bool, string> ok, Func<Func<bool>, int, Task<bool>> until, Func<string, Task<string>> js) {
            // menus: a press inside the page, which Windows Forms never hears about
            TopMost = true; Activate(); Cursor.Position = PointToScreen(new Point(ClientSize.Width / 3, ClientSize.Height * 2 / 3)); Do("more"); await Task.Delay(400); bool was = MenuLook.IsOpen; await Pic(dir, "6 menu"); Do("more"); await Task.Delay(300); if (GetAncestor(WindowFromPoint(Cursor.Position), 2) == Handle) { mouse_event(2, 0, 0, 0, IntPtr.Zero); mouse_event(4, 0, 0, 0, IntPtr.Zero); } else Log("another window is in the way: no click made"); ok("menu closes on a click in the page", was && await until(() => !MenuLook.IsOpen, 1500), "was open " + was);
            int shut = 0, tries = 0; for (int i = 0; i < 25; i++) { Do("more"); await Task.Delay(120 + i * 3); if (!MenuLook.IsOpen || GetAncestor(WindowFromPoint(Cursor.Position), 2) != Handle) { MenuLook.CloseOpen(); await Task.Delay(280); continue; } tries++; mouse_event(2, 0, 0, 0, IntPtr.Zero); mouse_event(4, 0, 0, 0, IntPtr.Zero); if (await until(() => !MenuLook.IsOpen, 400)) shut++; MenuLook.CloseOpen(); await Task.Delay(60); } ok("even the quickest taps close it", tries > 15 && shut == tries, shut + " of " + tries);
            cur.Web.Focus(); await Task.Delay(300); Do("more"); await Task.Delay(300); string during = await cur.Core.ExecuteScriptAsync("document.hasFocus()"); MenuLook.CloseOpen(); await Task.Delay(300); string after = await cur.Core.ExecuteScriptAsync("document.hasFocus()"); ok("the page can be typed in again after a menu", after == "true", during + " then " + after); TopMost = false;
            // bookmarks bar
            store.SetMark(null, a + "two", "Second page", ""); store.SetMark(null, "https://archive.org/", "Internet Archive", "Reading"); store.SetMark(null, "https://en.wikipedia.org/", "Wikipedia", "Reading"); for (int i = 0; i < 16; i++) store.SetMark(null, "https://example.com/" + i, "Bookmark number " + i, ""); await Task.Delay(400);
            ok("bookmarks bar", marks.Visible && marks.Top == top.Bottom && marks.Count == 18 && marks.Shown > 3 && marks.Shown < 18 && t.Web.Top == marks.Bottom, marks.Shown + " of " + marks.Count); await Pic(dir, "7 bookmarks bar"); marks.Open(a + "two", "here"); ok("bookmark opens", await until(() => t.Url.EndsWith("/two") && !t.Loading, 8000), t.Url);
            MarksShow(false); await Task.Delay(200); ok("bar can be hidden", !marks.Visible && t.Web.Top == top.Bottom, null); MarksShow(true);
            // split view
            SplitWith(new Tab { Url = a, Top = "site.test" }); Tab p = sb; ok("split view", await until(() => p.Core != null && p.Url == a && !p.Loading && t.Web.Visible && p.Web.Visible, 10000) && t.Web.Right < p.Web.Left && cur == p, t.Web.Bounds + " " + p.Web.Bounds); await Task.Delay(600); await Pic(dir, "8 split"); pickedAt = 0; Side(t); ok("other half takes the address bar", cur == t && top.Box.Text == "site.test", top.Box.Text); Close(p); await Task.Delay(500); ok("split ends when a half closes", sa == null && t.Web.Visible && t.Web.Width == blank.Width, null);
            // notes
            Notes_(); notes.Text_ = "Owl facts\r\nThey turn their heads 270 degrees"; await Task.Delay(300); ok("quick notes", notes.Visible && t.Web.Right <= notes.Left && store.Notes.Count == 1, null); await Pic(dir, "9 notes"); store.Flush(); ok("notes are saved", File.ReadAllText(Path.Combine(store.Dir, "notes.json")).Contains("270"), null); Notes_();
            // focus timer
            store.SetList("focus.sites", new[] { "site.test" }); Load(cur, a); await until(() => cur.Url == a && !cur.Loading, 8000); FocusStart(25); ok("focus rests an open site", await until(() => cur.Url.StartsWith(Tab.OWN + "focus"), 6000), cur.Url); await Task.Delay(900); await Pic(dir, "13 focus"); Load(cur, a); await Task.Delay(1200); ok("and keeps it closed", cur.Url.StartsWith(Tab.OWN + "focus") && FocusLeft != "", cur.Url + " " + FocusLeft); store.Set("focus.start", Store.Now - 60000); store.Set("focus.end", Store.Now - 1); await until(() => FocusEnd == 0, 3000); ok("focus ends by itself", FocusEnd == 0 && store.Counted("f", 0) == 1, store.Counted("f", 0) + " min"); Load(cur, a); ok("site opens again", await until(() => cur.Url == a, 6000), cur.Url);
            // report
            for (int i = 1; i < 14; i++) store.Set("d:" + ((long)(DateTime.Now.Date - new DateTime(2020, 1, 1)).TotalDays - i), 200 + i * 137 % 900); Page("report", false); await until(() => cur.Url.EndsWith("report"), 6000); await Task.Delay(1000); ok("weekly report", await js("document.querySelectorAll('.col').length") == "7", null); await Pic(dir, "14 report");
            await TestUpdate(a, dir, ok, until, js);
        }
        async Task TestFloat(Tab t, string a, string dir, Action<string, bool, string> ok, Func<Func<bool>, int, Task<bool>> until, Func<string, Task<string>> js) {
            // floating window
            Load(t, a + "video"); await until(() => t.Url.EndsWith("/video") && video.On, 12000); Float_(); ok("floating window opens", await until(() => flo != null && flo.Visible, 5000), null); var f = flo; if (f != null) {
                ok("only the video", await until(() => f.OnlyVideo, 6000), null); ok("still playing", await until(() => f.Video.Playing, 6000), null); double x0 = f.Video.Pos; await Task.Delay(1200); ok("video moves on", f.Video.Pos != x0, x0 + " to " + f.Video.Pos); ok("above other apps", f.TopMost && cur != t, null);
                f.Wide(720); await Task.Delay(500); ok("resize keeps the shape", Math.Abs(f.Width - Ui.Dp(720)) < 3 && Math.Abs((f.Width - 10.0) / (f.Height - 10) - 16 / 9.0) < .03, f.Width + "x" + f.Height); f.Show_ = true; await Task.Delay(500); FloatShot(f, Path.Combine(dir, "10 floating.png")); f.Wide(320); await Task.Delay(500); FloatShot(f, Path.Combine(dir, "11 floating small.png")); f.Corner(0); ok("corner", f.Left < Ui.Dp(40) && f.Top < Ui.Dp(40), f.Location + ""); f.Show_ = false;
                f.Video.Send("p"); ok("pause", await until(() => f.Video.Paused, 5000), null); f.Video.Send("p"); f.Big(true); await Task.Delay(400); ok("floating full screen", f.Bounds == Screen.FromControl(f).Bounds, null); f.Big(false); Dock(true); ok("comes back to its tab", await until(() => flo == null && cur == t && t.Web.Visible && t.Web.Parent == this && !t.Core.ContainsFullScreenElement, 6000), null); ok("page has room again", await until(() => t.Web.Width == blank.Width, 2000), null);
                Load(t, a + "embed"); await until(() => t.Url.EndsWith("/embed") && video.On, 12000); Float_(); ok("a video embedded from another site floats", await until(() => flo != null && flo.OnlyVideo && flo.Video.Playing, 9000), null); if (flo != null) { await Task.Delay(400); FloatShot(flo, Path.Combine(dir, "13 floating embed.png")); Dock(true); await until(() => flo == null && cur == t, 5000); await Task.Delay(500); }
                Load(t, a + "two"); await until(() => t.Url.EndsWith("/two") && !t.Loading, 8000); Float_(); await until(() => flo != null, 5000); await Task.Delay(1200); ok("a site without a video floats whole", flo != null && !flo.OnlyVideo && flo.T.Web.Visible, null); if (flo != null) { FloatShot(flo, Path.Combine(dir, "12 floating site.png")); Tab z = flo.T; Close(z); await Task.Delay(400); ok("closing a floating tab", flo == null && !tabs.Contains(z) && cur != null && cur.Web != null, null); }
            }
        }
        /** Updates, against a feed signed with a key made for this test. */
        async Task TestUpdate(string a, string dir, Action<string, bool, string> ok, Func<Func<bool>, int, Task<bool>> until, Func<string, Task<string>> js) {
            string real = upd.Key, ran = null; byte[] file = Encoding.ASCII.GetBytes("not a real installer"); using (var r = new System.Security.Cryptography.RSACng(2048)) using (var sha = System.Security.Cryptography.SHA256.Create()) {
                Func<string, string, byte[]> feed = (v, sum) => { byte[] b = Encoding.UTF8.GetBytes(store.Json(new { version = v, date = "2026-12-28", url = a + "setup.exe", sha256 = sum, notes = new[] { "A first change", "A second change" } })); return Encoding.ASCII.GetBytes(Convert.ToBase64String(r.SignData(b, System.Security.Cryptography.HashAlgorithmName.SHA256, System.Security.Cryptography.RSASignaturePadding.Pkcs1)) + "\n").Concat(b).ToArray(); };
                string good = BitConverter.ToString(sha.ComputeHash(file)).Replace("-", ""); string local = a.Replace("site.test", "127.0.0.1"); Served["/setup.exe"] = file; upd.Feed = local + "feed"; upd.Start = (f, x) => ran = x;
                Served["/feed"] = feed("9.0", good); string s1 = await upd.Check(); ok("update signed by someone else is refused", !upd.Ready && s1.Contains("not signed"), s1); upd.Key = BitConverter.ToString(r.ExportParameters(false).Modulus).Replace("-", "");
                string s2 = await upd.Check(); ok("update from another address is refused", !upd.Ready && s2.Contains("another address"), s2); upd.Allowed = a;
                Func<string, string, byte[]> feed2 = (v, sum) => { byte[] b = Encoding.UTF8.GetBytes(store.Json(new { version = v, date = "2026-12-28", url = local + "setup.exe", sha256 = sum, notes = new[] { "A first change", "A second change" } })); return Encoding.ASCII.GetBytes(Convert.ToBase64String(r.SignData(b, System.Security.Cryptography.HashAlgorithmName.SHA256, System.Security.Cryptography.RSASignaturePadding.Pkcs1)) + "\n").Concat(b).ToArray(); }; upd.Allowed = local;
                Served["/feed"] = feed2("9.0", new string('a', 64)); string s3 = await upd.Check(); ok("damaged update is thrown away", !upd.Ready && s3.Contains("damaged"), s3); Served["/feed"] = feed2(VERSION, good); string s4 = await upd.Check(); ok("same version is not an update", !upd.Ready && s4.Contains("up to date"), s4);
                Served["/feed"] = feed2("9.0", good); string s5 = await upd.Check(); ok("good update is ready", upd.Ready && !upd.Due, s5); Offer(); await Task.Delay(300); await Pic(dir, "15 update asked"); Page("update", false); await until(() => cur.Url.EndsWith("update"), 6000); await Task.Delay(900); ok("update page shows what changed", (await js("document.body.innerText")).Contains("A second change"), null); await Pic(dir, "16 update page");
                store.Set("upd.since", Store.Now - Updater.WAIT - 1000); ok("due after three days", upd.Due, null); ok("installer would start quietly", upd.Run(false) && ran == "/S /UPDATE", ran); File.WriteAllText(upd.File_, "changed"); ran = null; ok("a changed installer never runs", !upd.Run(false) && ran == null, null); store.Set("autoupdate", false); ok("can be switched off", !upd.Due, null); upd.Version = null; upd.Key = real; notice.Visible = false;
            }
        }
        static readonly System.Collections.Concurrent.ConcurrentDictionary<string, byte[]> Served = new System.Collections.Concurrent.ConcurrentDictionary<string, byte[]>();
        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern void mouse_event(int f, int x, int y, int d, IntPtr e); [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr GetAncestor(IntPtr h, int f); [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr WindowFromPoint(Point p);
        static void FloatShot(Form w, string f) { using (var b = new Bitmap(w.Width, w.Height)) { using (var g = Graphics.FromImage(b)) g.CopyFromScreen(w.Location, Point.Empty, w.Size); b.Save(f, System.Drawing.Imaging.ImageFormat.Png); } }
        async Task Pic(string dir, string name) { try { Activate(); await Task.Delay(200); Shot(Path.Combine(dir, name + ".png")); using (var f = File.Create(Path.Combine(dir, name + " page.png"))) await cur.Core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png, f); } catch (Exception x) { Log("no picture: " + x.Message); } }
        /** A real mouse click, as far as the page can tell. */
        async Task Click(string css) {
            string r = await cur.Core.ExecuteScriptAsync("(()=>{const r=document.querySelector(" + store.Json(css) + ").getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()"); var p = store.Parse(r) as object[]; if (p == null) return;
            foreach (string k in new[] { "mousePressed", "mouseReleased" }) await cur.Core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", store.Json(new { type = k, x = Convert.ToDouble(p[0]), y = Convert.ToDouble(p[1]), button = "left", buttons = 1, clickCount = 1 }));
        }
        static void Serve(TcpClient c, int port) {
            try { using (c) { var s = c.GetStream(); s.ReadTimeout = 5000; var b = new byte[8192]; int n = 0; string q = ""; while (!q.Contains("\r\n\r\n")) { int k = s.Read(b, 0, b.Length); if (k <= 0) return; n += k; q += Encoding.ASCII.GetString(b, 0, k); }
                string path = q.Split(' ')[1], type = "text/html", extra = "", status = "200 OK"; byte[] body, made;
                string check = "R.cores=navigator.hardwareConcurrency;R.gpc=navigator.globalPrivacyControl;R.webview=!!(window.chrome&&chrome.webview);";
                if (Served.TryGetValue(path, out made)) { body = made; type = "application/octet-stream"; } else if (path == "/v.webm") {
                    byte[] v = File.ReadAllBytes(Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "data", "test.webm")); int f = 0, e = v.Length - 1; int at = q.IndexOf("Range: bytes=", StringComparison.OrdinalIgnoreCase); if (at >= 0) { string[] r = q.Substring(at + 13).Split('\r')[0].Split('-'); f = int.Parse(r[0]); if (r[1] != "") e = int.Parse(r[1]); status = "206 Partial Content"; extra = "Content-Range: bytes " + f + "-" + e + "/" + v.Length + "\r\n"; }
                    body = v.Skip(f).Take(e - f + 1).ToArray(); type = "video/webm"; extra += "Accept-Ranges: bytes\r\n";
                } else body = Encoding.UTF8.GetBytes(path == "/frame" ? "<script>var R={};" + check + "parent.postMessage(R,'*')</script>frame"
                    : path == "/jump" ? "<title>jump</title>moving<script>setTimeout(()=>{location.href='http://other.test:" + port + "/'},1500)</script>" : path == "/embed" ? "<title>embed</title><h1>Embedded player</h1><iframe id=f src='http://frame.test:" + port + "/video' width=820 height=470 allowfullscreen allow='autoplay; fullscreen'></iframe>" : path == "/two" ? "<title>two</title>second page" : path == "/video" ? "<title>video</title><body style='margin:0'><video id=v src=/v.webm width=800 height=450 muted autoplay loop></video><script>v.play()</script>"
                    : "<title>site</title><style>body{font:16px sans-serif}</style><script>var R={};" + check + "addEventListener('message',e=>{if(e.data&&e.data.cores)R.frame=e.data})</script><h1>Test page</h1><p><a id=same href=/two>same site</a> <a id=blank target=_blank href='http://third.test:" + port + "/two'>new tab</a></p><div id=ad class='adsbygoogle-noablate ad-slot-banner'>promo</div><div id=b class='adsbox ad-banner'>x</div><iframe src='http://frame.test:" + port + "/frame' width=300 height=60></iframe><script>R.ad='failed'</script><script src='https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js' onload=\"R.ad='stand-in'\"></script><script>setTimeout(()=>{R.bait=b.offsetHeight>0;R.hidden=true},900)</script>");
                byte[] h = Encoding.ASCII.GetBytes("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.Length + "\r\n" + extra + "Connection: close\r\n\r\n"); s.Write(h, 0, h.Length); if (!q.StartsWith("HEAD")) s.Write(body, 0, body.Length); } } catch (Exception) { /* the browser hung up */ }
        }
    }
}
#endif
