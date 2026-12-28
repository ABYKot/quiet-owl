#if SELFTEST      // only in the build that runs the checks
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Timer = System.Windows.Forms.Timer;

namespace QuietOwl {
    /** How long the app's own work takes, and how long its window makes people wait. */
    static class Clock_ {
        sealed class Sum { public int n; public double ms, top; }
        static readonly Dictionary<string, Sum> all = new Dictionary<string, Sum>();
        public static T Time<T>(string what, Func<T> f) { var w = Stopwatch.StartNew(); try { return f(); } finally { Add(what, w.Elapsed.TotalMilliseconds); } }
        public static void Add(string what, double ms) { lock (all) { Sum s; if (!all.TryGetValue(what, out s)) all[what] = s = new Sum(); s.n++; s.ms += ms; s.top = Math.Max(s.top, ms); } }
        public static string Take() { lock (all) { string r = string.Join("; ", all.OrderByDescending(x => x.Value.ms).Select(x => x.Key + " " + x.Value.n + "x " + x.Value.ms.ToString("0") + " ms, longest " + x.Value.top.ToString("0.0"))); all.Clear(); return r; } }
    }

    sealed partial class MainForm {
        /** Asks the window for an answer again and again while something runs: the longest and typical waits in ms. */
        async Task<string> Waits(Func<Task> work) {
            var l = new List<double>(); bool stop = false; var th = new Thread(() => { while (!stop) { var w = Stopwatch.StartNew(); try { Invoke((Action)(() => { })); } catch (Exception) { return; } lock (l) l.Add(w.Elapsed.TotalMilliseconds); Thread.Sleep(5); } }) { IsBackground = true }; th.Start();
            await work(); stop = true; await Task.Delay(50); lock (l) { l.Sort(); return "window answers in " + l[l.Count / 2].ToString("0.0") + " ms, slowest of 100: " + l[l.Count * 99 / 100].ToString("0") + ", longest " + l.Last().ToString("0"); }
        }
        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
        /** Sharp icons, a new tab that is ready, and the way back from the floating window. */
        async Task TestQuick(Tab t, string a, string dir, Action<string, bool, string> ok, Func<Func<bool>, int, Task<bool>> until, Func<string, Task<string>> js) {
            ok("a tab is kept ready", await until(() => spare != null && spare.Drawn, 12000), null); await Task.Delay(500);
            Func<int, byte[]> png = n => { using (var b = new Bitmap(n, n)) { using (var g = Graphics.FromImage(b)) { g.Clear(Color.Teal); g.FillEllipse(Brushes.White, n / 5, n / 5, n * 3 / 5, n * 3 / 5); } using (var m = new MemoryStream()) { b.Save(m, System.Drawing.Imaging.ImageFormat.Png); return m.ToArray(); } } };
            Served["/small.png"] = png(16); Served["/big.png"] = png(180); string near = "http://127.0.0.1:" + new Uri(a).Port + "/"; Load(t, near + "logo"); await until(() => t.Url.EndsWith("/logo") && !t.Loading, 8000);
            string f = IconFile("127.0.0.1"); ok("large icon kept", await until(() => PngWidth(f) == 128, 8000), PngWidth(f) + " px"); await Task.Delay(1500); ok("small one does not replace it", PngWidth(f) == 128, null); ok("nothing left over", raw.Count == 0, null); string gone = IconFile("visited.test"); File.WriteAllBytes(gone, png(16));
            var l = store.Sites(); l.Add(new Item { url = near, title = "Test site" }); store.SaveSites(l); int before = tabs.Count; var w = Stopwatch.StartNew(); NewTab(false); bool shown = cur.Web != null && cur.Web.Visible; double ms = w.Elapsed.TotalMilliseconds;
            ok("new tab opens at once", shown && tabs.Count == before + 1 && ms < 100, ms.ToString("0") + " ms"); ok("typing goes to the address bar", top.Box.Focused, null); await Task.Delay(800); ok("it shows the newest sites", await js("document.querySelectorAll('.site').length") == "5", await js("document.querySelectorAll('.site').length")); ok("icon on the page is sharp", await js("(()=>{const i=[...document.querySelectorAll('.tile.has img')];return i.length+' '+i.map(x=>x.naturalWidth)})()") == "1 128", null); await Pic(dir, "40 new tab");
            ok("another is made ready", await until(() => spare != null && spare != cur && spare.Drawn, 8000), null); ok("the owl still counts what was blocked", (State("home", false, null, cur)).Contains("caught"), null); Tab first = cur; NewTab(false); NewTab(false); await until(() => cur.Web != null && cur.Web.Visible, 8000); ok("two quick new tabs", tabs.Count == before + 3 && cur.Web != null && cur.Web.Visible, tabs.Count + " of " + (before + 3)); foreach (Tab x in tabs.ToArray()) if (x != t) Close(x); await Task.Delay(500);
            store.Set("theme", 1); Restyle(); Own_(); await until(() => spare != null && spare.Drawn, 8000); NewTab(false); await Task.Delay(600); ok("a ready tab follows a new theme", await js("document.documentElement.classList.contains('light')+''") == "true" || await js("document.body.className+document.documentElement.className") != "", await js("getComputedStyle(document.body).backgroundColor")); await Pic(dir, "41 light"); store.Set("theme", 2); Restyle(); Own_(); foreach (Tab x in tabs.ToArray()) if (x != t) Close(x); await Task.Delay(500);
            ForgetIcons(); ok("clearing history forgets visited icons, keeps the home page", !File.Exists(gone) && File.Exists(f), null);
            foreach (string way in new[] { "behind other windows", "minimized", "maximized, then minimized" }) {
                WindowState = way.StartsWith("max") ? FormWindowState.Maximized : FormWindowState.Normal; Pick(t); Load(t, a + "video?" + way.Length); await until(() => t.Url.Contains("/video") && !t.Loading && video.On, 12000); Float_(); await until(() => flo != null && flo.OnlyVideo, 8000); if (flo == null) { ok("floats, " + way, false, null); continue; }
                if (way.Contains("minimized")) WindowState = FormWindowState.Minimized; else SendToBack(); await Task.Delay(700); flo.Show_ = true; await Task.Delay(500); Cursor.Position = flo.Spot("full"); await Task.Delay(200); bool hit = GetAncestor(WindowFromPoint(Cursor.Position), 2) == flo.Handle; if (hit) { mouse_event(2, 0, 0, 0, IntPtr.Zero); mouse_event(4, 0, 0, 0, IntPtr.Zero); } bool back = await until(() => flo == null && cur == t && t.Web.Visible && WindowState != FormWindowState.Minimized, 6000); await Task.Delay(500);
                ok("expand opens the main page, " + way, back && GetForegroundWindow() == Handle && Maximized == way.StartsWith("max"), "clicked " + hit + ", in front " + (GetForegroundWindow() == Handle) + ", " + WindowState);
            }
            WindowState = FormWindowState.Normal; await Task.Delay(300);
        }
        static bool SpeedOff(string what) { return (Environment.GetEnvironmentVariable("QO_OFF") ?? "").Contains(what); }
        /** Turns the mouse wheel over the page for two seconds and reports how evenly it moves. */
        async Task<string> Wheel(Func<string, Task<string>> js) {
            await js("window.Q=[];window.LT=0;try{new PerformanceObserver(l=>{for(const e of l.getEntries())LT+=e.duration}).observe({type:'longtask'})}catch(e){}(()=>{let l=performance.now();const s=l,f=(x)=>{Q.push(x-l);l=x;if(x-s<2200)requestAnimationFrame(f)};requestAnimationFrame(f)})()");
            for (int i = 0; i < 40; i++) { await cur.Core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", "{\"type\":\"mouseWheel\",\"x\":400,\"y\":300,\"deltaX\":0,\"deltaY\":" + (i < 30 ? 120 : -120) + "}"); await Task.Delay(35); }
            await Task.Delay(1000); return await js("(()=>{const q=Q.slice(3).sort((a,b)=>a-b);return 'scrolling '+Math.round(scrollY)+' px: '+q.filter(x=>x>25).length+' stutters of '+q.length+' frames, longest '+q[q.length-1].toFixed(0)+' ms, page busy '+Math.round(LT)+' ms'})()");
        }
        async Task TestSpeed(Tab t, string a, string dir, Action<string, bool, string> ok, Func<Func<bool>, int, Task<bool>> until, Func<string, Task<string>> js) {
            Clock_.Take(); var each = new List<double>();
            if (!SpeedOff("tabs")) for (int i = 0; i < 6; i++) { Load(t, a + "many?" + i); await until(() => t.Url.EndsWith("many?" + i), 10000); string r = ""; for (int k = 0; k < 150 && (r = await js("window.T||''")) == ""; k++) await Task.Delay(50); double d; if (i > 0 && double.TryParse(r, out d)) each.Add(d); }
            each.Sort(); if (!SpeedOff("tabs")) ok("page with 400 pictures and scripts", each.Count == 5, each.Count == 0 ? "" : each[2].ToString("0") + " ms in the middle, " + each[0].ToString("0") + " to " + each.Last().ToString("0") + " | " + Clock_.Take());
            foreach (string u in (Environment.GetEnvironmentVariable("QO_SITES") ?? "").Split(new[] { ' ' }, StringSplitOptions.RemoveEmptyEntries)) {
                string w = await Waits(async () => { Load(t, u); await until(() => t.Loading, 4000); await until(() => !t.Loading, 25000); await Task.Delay(2500); });
                string n = await js("(()=>{const n=performance.getEntriesByType('navigation')[0]||{},p=performance.getEntriesByName('first-contentful-paint')[0]||{};return 'first picture '+Math.round(p.startTime||0)+', finished '+Math.round(n.loadEventEnd||0)+' ms, '+performance.getEntriesByType('resource').length+' files'})()"); ok(u, true, n + " | " + w + " | " + Clock_.Take()); ok("  " + u, true, await Wheel(js) + " | " + Clock_.Take());
            }
            if (SpeedOff("rest")) { await Task.Delay(3000); Page("home", false); await until(() => t.Url.EndsWith("home") && !t.Loading, 8000); await Task.Delay(1200); await Pic(dir, "50 real icons"); return; }
            foreach (int m in new[] { 0, 1, 2 }) {
                store.Set("motion", m); store.Set("wall", "sea"); WallMood(); Page("home", false); await until(() => t.Url.EndsWith("home") && !t.Loading, 8000); await Task.Delay(1500); string line = "";
                foreach (string how in new[] { "still", "mouse moving" }) {
                    if (how != "still") await js("(()=>{let i=0;window.QI=setInterval(()=>{i+=7;dispatchEvent(new PointerEvent('pointermove',{clientX:200+i%600,clientY:300}))},16)})()+''");
                    var b = Engines(); await Task.Delay(4000); var e = Engines(); line += how + " " + (e.Where(x => b.ContainsKey(x.Key)).Sum(x => x.Value - b[x.Key]) / 40).ToString("0.0") + "%  ";
                }
                await js("clearInterval(QI)"); ok("home, animations " + m, true, "processor, of one core: " + line);
            }
            store.Set("wall", null); WallMood(); if (SpeedOff("tabs")) return;
            var go = new List<double>(); for (int i = 0; i < 5; i++) { var w = Stopwatch.StartNew(); NewTab(false); await until2(() => cur != t && cur.Core != null && cur.Url.EndsWith("home") && !cur.Loading, 8000); while (await js("document.querySelectorAll('.site').length") == "0" && w.ElapsedMilliseconds < 8000) await Task.Delay(5); go.Add(w.Elapsed.TotalMilliseconds); await Task.Delay(400); Close(cur); await Task.Delay(400); }
            go.Sort(); ok("new tab", true, go[2].ToString("0") + " ms in the middle, " + go[0].ToString("0") + " to " + go[4].ToString("0") + " | " + Clock_.Take());
            Tab o = Open(a + "two", false, false); await Task.Delay(2500); go.Clear(); for (int i = 0; i < 10; i++) { var w = Stopwatch.StartNew(); Pick(i % 2 == 0 ? o : t); go.Add(w.Elapsed.TotalMilliseconds); await Task.Delay(150); } go.Sort(); ok("switch tabs", true, go[5].ToString("0.0") + " ms in the middle, longest " + go[9].ToString("0.0") + " | " + Clock_.Take()); Pick(t); Close(o);
        }
        async Task<bool> until2(Func<bool> f, int ms) { var w = Stopwatch.StartNew(); while (!f() && w.ElapsedMilliseconds < ms) await Task.Delay(5); return f(); }
        /** Processor time of this app and its engine so far, in ms. */
        Dictionary<int, double> Engines() { var d = new Dictionary<int, double> { { 0, Process.GetCurrentProcess().TotalProcessorTime.TotalMilliseconds } }; foreach (var p in env.GetProcessInfos()) try { d[p.ProcessId] = Process.GetProcessById(p.ProcessId).TotalProcessorTime.TotalMilliseconds; } catch (Exception) { } return d; }
    }
}
#endif
