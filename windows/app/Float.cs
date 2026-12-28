using System;
using System.Collections.Generic;
using System.Drawing;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;

namespace QuietOwl {
    /** A small window that stays above other apps. It shows one tab: only its video, or the whole site. */
    sealed class FloatWin : Form {
        public readonly Tab T; public readonly VideoState Video = new VideoState(); readonly Store store;
        public Action<bool> Back = s => { }; public Action Sleep = () => { }; public Action<string> Log = x => { };      // back: true to show the tab again, false to only put it away
        readonly Panel head = new Panel(), bar = new Panel(); readonly Label title = new Label(), time = new Label(); readonly VideoStrip.Seek seek, vol; readonly Timer tick = new Timer { Interval = 150 };
        readonly Flat mode, size, pin, big, play, sound, speed, cc; readonly List<Flat> headB = new List<Flat>();
        double ratio = 16 / 9.0; bool entering, full, menu; Rectangle before; Point last; int still; Func<string, Task<string>> run; double level = 1; bool muted; int beat;
        public bool OnlyVideo { get; private set; }
        static readonly Color DARK = Color.FromArgb(0x12, 0x14, 0x15), INK = Color.FromArgb(0xF1, 0xEF, 0xEA);

        public FloatWin(Tab t, Store s) {
            T = t; store = s; AutoScaleMode = AutoScaleMode.None; FormBorderStyle = FormBorderStyle.None; ShowInTaskbar = false; TopMost = store.On("float.top", true); StartPosition = FormStartPosition.Manual; BackColor = DARK; Text = "Quiet Owl floating window"; MinimumSize = new Size(Ui.Dp(280), Ui.Dp(160)); KeyPreview = true;
            Bounds = Start(); Opacity = Math.Max(.4, Math.Min(1, store.Int("float.see", 100) / 100.0));
            head.BackColor = bar.BackColor = DARK; Controls.Add(head); Controls.Add(bar);
            title.ForeColor = INK; title.Font = Ui.Font(13, false); title.AutoEllipsis = true; title.UseMnemonic = false; title.TextAlign = ContentAlignment.MiddleLeft; head.Controls.Add(title);
            Func<Panel, string, string, string, Action, Flat> b = (p, icon, label, hint, a) => { var f = new Flat(icon, label, hint, a) { Ink = INK, IconSize = 18, Hover = Color.FromArgb(0x38, 0x3C, 0x3E) }; p.Controls.Add(f); if (p == head) headB.Add(f); return f; };
            mode = b(head, "desktop", null, "Show the whole site", () => { if (OnlyVideo) Whole(); else Only(); });
            size = b(head, "settings", null, "Size, place and see-through", SizeMenu);
            pin = b(head, "pin", null, "Stay above other windows", () => { TopMost = !TopMost; store.Set("float.top", TopMost); Look(); });
            big = b(head, "full", null, "Open in the browser", () => { if (full) Big(false); else Back(true); });
            b(head, "close", null, "Close the floating window", () => Back(false));
            b(bar, "back10", null, "Back 10 seconds", () => Video.Send("s-10")).IconSize = 22; play = b(bar, "pause", null, "Play or pause", () => Video.Send("p")); play.IconSize = 22; b(bar, "fwd10", null, "Forward 10 seconds", () => Video.Send("s10")).IconSize = 22;
            sound = b(bar, "volume", null, "Sound on or off", () => { muted = !muted; Do("v.muted=" + (muted ? "true" : "false")); Look(); });
            cc = b(bar, null, "CC", "Subtitles, when the video has them", () => Do("const y=document.querySelector('.ytp-subtitles-button');if(y)y.click();else{const l=[...v.textTracks].filter(t=>t.kind==='subtitles'||t.kind==='captions'),o=l.find(t=>t.mode==='showing');if(o)o.mode='disabled';else if(l[0])l[0].mode='showing'}"));
            speed = b(bar, null, "1×", "Playback speed", () => { Video.Faster(); Look(); }); b(bar, "moon", null, "Sleep timer", () => Sleep());
            bar.Controls.Add(seek = new VideoStrip.Seek { Track = Color.FromArgb(0x55, 0x58, 0x5A), Done = x => Video.Send("t" + VideoState.Num(Video.Start + (Video.End - Video.Start) * x)) });
            Action<double> set = x => { level = x; muted = x <= 0; Do("v.volume=" + VideoState.Num(x) + ";v.muted=" + (muted ? "true" : "false")); sound.Icon = muted ? "mute" : "volume"; sound.Invalidate(); };
            bar.Controls.Add(vol = new VideoStrip.Seek { Track = seek.Track, Done = set, Moving = set, AccessibleName = "Volume" });
            time.ForeColor = INK; time.Font = Ui.Font(12.5f, false); time.TextAlign = ContentAlignment.MiddleLeft; bar.Controls.Add(time);
            foreach (Control c in new Control[] { head, title }) { c.MouseDown += (x, e) => { if (e.Button == MouseButtons.Left && !full) { if (e.Clicks == 2) { Big(true); return; } ReleaseCapture(); SendMessage(Handle, 0xA1, (IntPtr)2, IntPtr.Zero); } }; }
            tick.Tick += (x, e) => Tick(); Look();
        }
        protected override CreateParams CreateParams { get { var p = base.CreateParams; p.ExStyle |= 0x80; p.Style |= 0x20000; return p; } }      // tool window
        protected override bool ShowWithoutActivation { get { return true; } }
        int B { get { return full ? 0 : Ui.Dp(5); } }

        // ------------------------------------------------------------ taking and returning the page

        public async void Take() {
            var w = T.Web; Controls.Add(w); w.Visible = true; Show(); try { int r = 2; DwmSetWindowAttribute(Handle, 33, ref r, 4); } catch (Exception) { /* older Windows: square corners */ }
            title.Text = T.Name; Place(); head.BringToFront(); bar.BringToFront(); tick.Start();
            await Task.Delay(150); if (!IsDisposed) Only();
        }
        public const string FIND = "(()=>{const a=[],go=(r)=>{a.push(...r.querySelectorAll('video'));for(const e of r.querySelectorAll('*'))if(e.shadowRoot)go(e.shadowRoot)};go(document);let b=null,m=0;for(const v of a){const r=v.getBoundingClientRect(),s=r.width*r.height*(v.paused?.5:1);if(s>m&&v.readyState>0){m=s;b=v}}return b})()";
        /** Finds the page's main video, wherever it is, and remembers how to reach it. */
        async Task<bool> Find() {
            run = null; double best = 0; var all = new List<Func<string, Task<string>>> { x => T.Core.ExecuteScriptAsync(x) }; foreach (var f in T.Frames.ToArray()) { var g = f; all.Add(x => g.ExecuteScriptAsync(x)); }
            foreach (var go in all) try {
                var j = store.Parse(await go("(()=>{const v=" + FIND + ";if(!v)return null;const r=v.getBoundingClientRect();return[r.width*r.height*(v.paused?.5:1),v.videoWidth,v.videoHeight,v.volume,v.muted?1:0]})()")) as object[]; if (j == null) continue;
                double a = Convert.ToDouble(j[0]), vw = Convert.ToDouble(j[1]), vh = Convert.ToDouble(j[2]); if (a <= best) continue; best = a; run = go; if (vw > 0 && vh > 0) ratio = Math.Max(.4, Math.Min(3, vw / vh)); level = Convert.ToDouble(j[3]); muted = Convert.ToInt32(j[4]) == 1;
            } catch (Exception) { /* that frame has gone */ }
            return run != null;
        }
        async void Do(string js) { if (run == null) return; try { await run("(()=>{const v=" + FIND + ";if(!v)return;" + js + "})()"); } catch (Exception) { /* the page moved on */ } }

        /** Only the video: it goes full screen inside this window, so any player keeps its own subtitles and quality. */
        public async void Only() {
            if (entering || T.Core == null) return; entering = true;
            try {
                if (!await Find()) { Site(); return; }
                // pages may only go full screen after a key or click, and only with the keyboard: give this one a key that no site uses
                // another window may take the focus just then, so ask up to three times
                for (int n = 0; n < 3 && !IsDisposed && T.Core != null && !T.Core.ContainsFullScreenElement; n++) {
                Activate(); T.Web.Focus(); await Task.Delay(250 + n * 250); await run("window.focus()"); foreach (string k in new[] { "rawKeyDown", "keyUp" }) await T.Core.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent", "{\"type\":\"" + k + "\",\"key\":\"F24\",\"code\":\"F24\",\"windowsVirtualKeyCode\":135}");
                await run("(()=>{const v=" + FIND + ";if(!v)return;if(!document.qoFloat){const s=new CSSStyleSheet();s.replaceSync('.ytp-chrome-bottom,.ytp-chrome-top,.ytp-gradient-top,.ytp-gradient-bottom,.ytp-overlays-container,.ytp-generic-popup{display:none!important}video:fullscreen{object-fit:contain!important;background:#000!important}video:fullscreen::-webkit-media-controls{display:none!important}');document.adoptedStyleSheets=[...document.adoptedStyleSheets,s];Object.defineProperty(document,'qoFloat',{value:s,configurable:true})}const p=v.closest('#movie_player,.html5-video-player');(p||v).requestFullscreen().catch(e=>{document.qoWhy=String(e)})})()");
                for (int i = 0; i < 20 && T.Core != null && !T.Core.ContainsFullScreenElement; i++) await Task.Delay(75);
                }
                if (IsDisposed || T.Core == null) return; if (!T.Core.ContainsFullScreenElement) { Log("no full screen: " + await run("document.qoWhy+' '+(navigator.userActivation&&navigator.userActivation.isActive)+' '+document.visibilityState+' '+!!document.fullscreenElement")); Site(); return; }
                OnlyVideo = true; if (!full) { var r = Bounds; r.Height = Tall(r.Width); Bounds = Keep(r); } last = MousePosition; still = 0; Place(); Look();
            } catch (Exception) { if (!IsDisposed) Site(); } finally { entering = false; }
        }
        void Site() { OnlyVideo = false; Place(); Look(); }
        async void Whole() { entering = true; Site(); await Leave(); entering = false; if (!IsDisposed && !full && Height < Ui.Dp(420)) { var r = Bounds; r.Height = Ui.Dp(480); Bounds = Keep(r); } }
        public async Task Leave() {
            try { foreach (var go in new[] { run, x => T.Core.ExecuteScriptAsync(x) }) if (go != null) await go("(()=>{const s=document.qoFloat;if(s){document.adoptedStyleSheets=document.adoptedStyleSheets.filter(x=>x!==s);delete document.qoFloat}if(document.fullscreenElement)document.exitFullscreen().catch(()=>{})})()"); for (int i = 0; i < 12 && T.Core != null && T.Core.ContainsFullScreenElement; i++) await Task.Delay(50); } catch (Exception) { /* the page has gone */ }
        }
        /** The page itself left full screen: Esc was pressed, or it opened something else. */
        public void PageFull(bool on) { if (on || entering || !OnlyVideo) return; if (full) { Big(false); Only(); } else if (T.Loading) Site(); else Back(true); }
        public void Moved() { run = null; Video.Reset(); }

        // ------------------------------------------------------------ size and place

        int Tall(int w) { return (int)Math.Round((w - 2 * B) / ratio) + 2 * B; }
        Rectangle Start() {
            var a = Screen.PrimaryScreen.WorkingArea; string[] p = store.Str("float", "").Split(','); int x, y, w, h;
            if (p.Length == 4 && int.TryParse(p[0], out x) && int.TryParse(p[1], out y) && int.TryParse(p[2], out w) && int.TryParse(p[3], out h) && Screen.AllScreens.Any(s => s.WorkingArea.IntersectsWith(new Rectangle(x, y, w, h)))) return Keep(new Rectangle(x, y, w, h));
            w = Ui.Dp(480); h = Ui.Dp(270); return new Rectangle(a.Right - w - Ui.Dp(20), a.Bottom - h - Ui.Dp(20), w, h);
        }
        /** Fully on a screen, and no larger than it. */
        Rectangle Keep(Rectangle r) { var a = Screen.FromRectangle(r).WorkingArea; if (r.Height > a.Height) { if (OnlyVideo) r.Width = (int)(r.Width * (double)a.Height / r.Height); r.Height = a.Height; } r.Width = Math.Min(r.Width, a.Width); r.X = Math.Max(a.X, Math.Min(a.Right - r.Width, r.X)); r.Y = Math.Max(a.Y, Math.Min(a.Bottom - r.Height, r.Y)); return r; }
        public void Wide(int w) { if (full) Big(false); var r = Bounds; int nw = Ui.Dp(w), nh = OnlyVideo ? Tall(nw) : nw * 5 / 8; var a = Screen.FromRectangle(r).WorkingArea; if (r.X + r.Width / 2 > a.X + a.Width / 2) r.X = r.Right - nw; if (r.Y + r.Height / 2 > a.Y + a.Height / 2) r.Y = r.Bottom - nh; r.Width = nw; r.Height = nh; Bounds = Keep(r); Save(); }
        public void Corner(int i) { if (full) Big(false); var a = Screen.FromRectangle(Bounds).WorkingArea; int m = Ui.Dp(16); Location = new Point(i % 2 == 0 ? a.X + m : a.Right - Width - m, i < 2 ? a.Y + m : a.Bottom - Height - m); Save(); }
        void Save() { if (!full) store.Set("float", Bounds.X + "," + Bounds.Y + "," + Bounds.Width + "," + Bounds.Height); }
        public void Big(bool on) { if (full == on) return; if (on) before = Bounds; full = on; Bounds = on ? Screen.FromControl(this).Bounds : before; Place(); Look(); }
        void SizeMenu() {
            var m = MenuLook.New(); MenuLook.Add(m.Items, "full", "Full screen", "F11", () => Big(!full)); m.Items.Add(new ToolStripSeparator()); string[] n = { "Small", "Medium", "Large", "Extra large" }; int[] w = { 320, 480, 720, 960 }; string[] c = { "Top left", "Top right", "Bottom left", "Bottom right" };
            for (int i = 0; i < 4; i++) { int q = i; MenuLook.Add(m.Items, null, n[i], null, () => Wide(w[q])).Checked = !full && Math.Abs(Width - Ui.Dp(w[i])) < 4; } m.Items.Add(new ToolStripSeparator());
            for (int i = 0; i < 4; i++) { int q = i; MenuLook.Add(m.Items, null, c[i], null, () => Corner(q)); } m.Items.Add(new ToolStripSeparator());
            foreach (int p in new[] { 100, 85, 70, 50 }) { int q = p; MenuLook.Add(m.Items, null, p == 100 ? "Solid" : 100 - p + "% see-through", null, () => { Opacity = q / 100.0; store.Set("float.see", q); }).Checked = Math.Abs(Opacity * 100 - p) < 1; }
            menu = true; m.Closed += (x, e) => menu = false; m.Show(size.PointToScreen(new Point(0, size.Height)));
        }

        // ------------------------------------------------------------ look

        void Look() {
            mode.Icon = OnlyVideo ? "desktop" : "play"; mode.Hint(OnlyVideo ? "Show the whole site" : "Show only the video"); pin.Ink = TopMost ? Ui.ACCENT : INK; big.Hint(full ? "Leave full screen" : "Open in the browser"); sound.Icon = muted || level <= 0 ? "mute" : "volume";
            play.Icon = Video.Paused ? "play" : "pause"; speed.Label = VideoState.Num(Video.Rate) + "×"; time.Text = Video.On ? Video.Time : ""; if (!seek.Down) { seek.At = (Video.Pos - Video.Start) / Math.Max(1, Video.End - Video.Start); seek.Invalidate(); } if (!vol.Down) { vol.At = muted ? 0 : level; vol.Invalidate(); }
            foreach (var f in new[] { mode, pin, big, sound, play, speed }) f.Invalidate();
        }
        void Place() {
            if (T.Web == null || T.Web.IsDisposed || T.Web.Parent != this) return; int b = B, w = ClientSize.Width - 2 * b, h = ClientSize.Height - 2 * b, hh = Ui.Dp(36), bh = Ui.Dp(68);
            head.SetBounds(b, b, w, hh); T.Web.SetBounds(b, OnlyVideo ? b : b + hh, w, Math.Max(10, OnlyVideo ? h : h - hh)); bar.SetBounds(b, b + h - bh, w, bh);
            int s = Ui.Dp(32), x = w - Ui.Dp(2); for (int i = headB.Count - 1; i >= 0; i--) { x -= s; headB[i].SetBounds(x, (hh - s) / 2, s, s); } title.SetBounds(Ui.Dp(10), 0, Math.Max(0, x - Ui.Dp(12)), hh);
            seek.SetBounds(Ui.Dp(2), Ui.Dp(2), w - Ui.Dp(4), Ui.Dp(24)); int y = Ui.Dp(28), k = Ui.Dp(36); x = Ui.Dp(4); foreach (Control c in bar.Controls.OfType<Flat>().Take(4)) { c.SetBounds(x, y, k, k); x += k; }
            var right = bar.Controls.OfType<Flat>().Skip(4).ToArray(); int r = w - Ui.Dp(4); for (int i = right.Length - 1; i >= 0; i--) { int q = i == 1 ? Ui.Dp(44) : k; r -= q; right[i].SetBounds(r, y, q, k); }
            vol.Visible = r - x > Ui.Dp(90); if (vol.Visible) { vol.SetBounds(x, y, Ui.Dp(84), k); x += Ui.Dp(88); } time.Visible = r - x > Ui.Dp(84); time.SetBounds(x + Ui.Dp(4), y, Math.Max(0, r - x - Ui.Dp(6)), k); Bars();
        }
        void Bars() { bool near = Bounds.Contains(MousePosition) && still < 18 || menu, over = head.Visible && (Bounds.Contains(MousePosition) && (head.Bounds.Contains(PointToClient(MousePosition)) || bar.Bounds.Contains(PointToClient(MousePosition)))) || Show_; bool on = near || over || seek.Down || vol.Down; if (head.Visible != (!OnlyVideo || on)) head.Visible = !OnlyVideo || on; if (bar.Visible != (OnlyVideo && on)) bar.Visible = OnlyVideo && on; }
#if SELFTEST
        internal Point Spot(string icon) { var b = headB.First(x => x.Icon == icon); return b.PointToScreen(new Point(b.Width / 2, b.Height / 2)); }
#endif
        internal bool Show_;      // the self-test keeps the controls in view for a picture
        void Tick() { if (MousePosition != last) { last = MousePosition; still = 0; } else still++; Bars(); if (beat++ % 2 == 0) { if (title.Text != T.Name) title.Text = T.Name; Look(); } }
        protected override void OnResize(EventArgs e) { base.OnResize(e); if (title != null && T != null) Place(); }
        protected override void OnFormClosing(FormClosingEventArgs e) { if (e.CloseReason == CloseReason.UserClosing) { e.Cancel = true; Back(false); } base.OnFormClosing(e); }
        protected override void Dispose(bool d) { if (d) tick.Dispose(); base.Dispose(d); }
        public bool Key(Keys k) {
            switch (k) { case Keys.F7: Video.Send("s-10"); return true; case Keys.F8: Video.Send("p"); return true; case Keys.F9: Video.Send("s10"); return true; case Keys.F11: Big(!full); return true; case Keys.Control | Keys.W: Back(false); return true; case Keys.Control | Keys.Shift | Keys.F: Back(true); return true; case Keys.Escape: if (full) { if (!OnlyVideo) { Big(false); return true; } } return false; }
            return false;
        }
        protected override bool ProcessCmdKey(ref Message m, Keys k) { return Key(k) || base.ProcessCmdKey(ref m, k); }
        protected override void WndProc(ref Message m) {
            if (m.Msg == 0x84 && !full) {
                long l = m.LParam.ToInt64(); var p = PointToClient(new Point((short)(l & 0xffff), (short)(l >> 16 & 0xffff))); int g = Ui.Dp(16), b = Ui.Dp(6); bool L = p.X < b, R = p.X >= Width - b, U = p.Y < b, D = p.Y >= Height - b;
                if (L || R || U || D) { bool nl = p.X < g, nr = p.X >= Width - g, nu = p.Y < g, nd = p.Y >= Height - g; m.Result = (IntPtr)(nl && nu ? 13 : nr && nu ? 14 : nl && nd ? 16 : nr && nd ? 17 : L ? 10 : R ? 11 : U ? 12 : 15); return; }
            }
            if (m.Msg == 0x214 && OnlyVideo && !full) {      // resizing keeps the video's shape
                var r = (RECT)Marshal.PtrToStructure(m.LParam, typeof(RECT)); int e = (int)m.WParam;
                if (e == 3 || e == 6) r.r = r.l + (int)Math.Round((r.b - r.t - 2 * B) * ratio) + 2 * B; else if (e == 4 || e == 5) r.t = r.b - Tall(r.r - r.l); else r.b = r.t + Tall(r.r - r.l);
                Marshal.StructureToPtr(r, m.LParam, false); m.Result = (IntPtr)1; return;
            }
            if (m.Msg == 0x232) {      // let go near an edge: sit neatly against it
                var a = Screen.FromControl(this).WorkingArea; int n = Ui.Dp(18), k = Ui.Dp(10); var at = Location; if (Math.Abs(Left - a.X) < n) at.X = a.X + k; else if (Math.Abs(Right - a.Right) < n) at.X = a.Right - Width - k; if (Math.Abs(Top - a.Y) < n) at.Y = a.Y + k; else if (Math.Abs(Bottom - a.Bottom) < n) at.Y = a.Bottom - Height - k; Location = at; Save();
            }
            base.WndProc(ref m);
        }
        [StructLayout(LayoutKind.Sequential)] struct RECT { public int l, t, r, b; }
        [DllImport("user32.dll")] static extern bool ReleaseCapture(); [DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr h, int m, IntPtr w, IntPtr l); [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr h, int a, ref int v, int n);
    }

    sealed partial class MainForm {
        internal FloatWin flo;
        public bool Floating { get { return flo != null; } }
        bool IsFloat(Tab t) { return flo != null && flo.T == t; }
        /** Moves the page in front into the floating window; the tab stays in the list and brings it back. */
        public async void Float_() {
            Tab t = cur; if (t == null || t.Core == null || t.Own) { if (flo != null) Dock(true); else Tell("Open a video or a site first, then press this again", null, null); return; }
            if (flo != null) await Docked(false, false); if (t != cur) return;
            if (full) { try { await t.Core.ExecuteScriptAsync("document.fullscreenElement&&document.exitFullscreen()"); } catch (Exception) { } Full(false); await Task.Delay(200); }
            if (InSplit(t)) Unsplit(); if (tabs.All(x => x == t)) tabs.Add(new Tab());
            int i = tabs.IndexOf(t); Tab next = i + 1 < tabs.Count ? tabs[i + 1] : tabs[i - 1];
            var f = new FloatWin(t, store) { Back = s => Dock(s), Log = Log }; f.Sleep = () => { sleepFloat = true; SleepList(); }; flo = f; Pick(next); f.Take();
        }
        void Dock(bool show) { var x = Docked(show, true); }
        async Task Docked(bool show, bool quiet) {
            var f = flo; if (f == null) return; Tab t = f.T; if (show) Front(); else f.Video.Send("h"); f.Hide();      // come forward first: once the small window hides, Windows gives the front to another app
            await f.Leave(); if (flo != f) return;
            flo = null; sleepFloat = false; if (t.Web != null && !t.Web.IsDisposed) { t.Web.Visible = false; Controls.Add(t.Web); } f.Dispose(); Arrange(); top.Invalidate();
            if (show && tabs.Contains(t)) { Pick(t); Activate(); }
        }
    }
}
