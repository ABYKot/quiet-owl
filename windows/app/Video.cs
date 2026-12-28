using System;
using System.Collections.Generic;
using System.Drawing;
using System.Globalization;
using System.Windows.Forms;

namespace QuietOwl {
    /** The video on the page in front, as its frames report it. */
    sealed class VideoState {
        string frame = ""; long seen, area; int fails = -1;
        public bool Paused, Live, BuiltIn, Learned; public double Pos, Start, End, Rate = 1;
        public Action<string> Send = s => { };
        public Action Refused = () => { };
        static long T { get { return Environment.TickCount & int.MaxValue; } }
        public void Report(string id, string s, Action<string> back) {
            long t = T;
            if (string.IsNullOrEmpty(s)) { if (id == frame) { frame = ""; seen = 0; } return; }
            try {
                string[] p = s.Split(' '); long a = long.Parse(p[0]); bool stopped = p[1] == "1"; Func<int, double> f = i => double.Parse(p[i], CultureInfo.InvariantCulture);
                if (id != frame && t - seen < 1500 && !(Paused && !stopped) && (stopped || a <= area * 1.2)) return;
                if (id != frame) { frame = id; fails = -1; }
                seen = t; area = a; Paused = stopped; Pos = f(2); Start = f(3); End = f(4); Live = p[5] == "1"; Rate = f(6); BuiltIn = p[7] != "0"; Learned = p[7] == "2"; Send = back;
                int n = int.Parse(p[8]); if (fails >= 0 && n > fails) Refused(); fails = n;
            } catch (Exception) { /* not our message */ }
        }
        public void Reset() { frame = ""; seen = 0; }
        public bool On { get { return seen != 0 && T - seen < 2500 && End - Start > 20; } }
        public bool Playing { get { return On && !Paused; } }
        public string Time { get { string b = End - Pos < 15 ? "Live" : "Live −" + Ui.Clock(End - Pos); return Live ? b : Ui.Clock(Pos) + " / " + Ui.Clock(End); } }
        public static string Num(double d) { return d.ToString("0.##", CultureInfo.InvariantCulture); }
        public void Faster() { double[] s = { 1, 1.25, 1.5, 2, .75 }; int i = 0; for (int k = 0; k < s.Length; k++) if (Math.Abs(s[k] - Rate) < .01) i = k + 1; Rate = s[i % s.Length]; Send("r" + Num(Rate)); }
    }

    /** Skip, pause, seek and speed. Under the page, or over a full-screen video. */
    sealed class VideoStrip : Panel {
        public readonly VideoState V; readonly Flat play, speed; readonly Label time; readonly Seek seek; readonly bool over;
        public Action Hide_, Sleep;
        internal sealed class Seek : Control {
            public double At; public bool Down; public Action<double> Done, Moving = x => { }; public Color Track;
            public Seek() { SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true); Cursor = Cursors.Hand; AccessibleName = "Position in the video"; }
            void Set(int x) { At = Math.Max(0, Math.Min(1, (x - Ui.Dp(8)) / (double)Math.Max(1, Width - Ui.Dp(16)))); Invalidate(); }
            protected override void OnMouseDown(MouseEventArgs e) { Down = true; Set(e.X); } protected override void OnMouseMove(MouseEventArgs e) { if (Down) { Set(e.X); Moving(At); } } protected override void OnMouseUp(MouseEventArgs e) { if (Down) { Down = false; Set(e.X); Done(At); } }
            protected override void OnPaint(PaintEventArgs e) { var g = e.Graphics; g.Clear(BackColor); g.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias; int x = Ui.Dp(8), w = Width - 2 * x, y = Height / 2, h = Ui.Dp(4); Ui.Fill(g, Track, new RectangleF(x, y - h / 2f, w, h), h / 2f); Ui.Fill(g, Ui.ACCENT, new RectangleF(x, y - h / 2f, (float)(w * At), h), h / 2f); int d = Ui.Dp(12); Ui.Fill(g, Ui.ACCENT, new RectangleF((float)(x + w * At) - d / 2f, y - d / 2f, d, d), d / 2f); }
        }
        public VideoStrip(VideoState v, bool full) {
            V = v; over = full; DoubleBuffered = true; Height = Ui.Dp(full ? 56 : 46); BackColor = full ? Color.FromArgb(0x12, 0x14, 0x15) : Ui.CARD;
            Color ink = full ? Color.FromArgb(0xF1, 0xEF, 0xEA) : Ui.TEXT;
            Func<string, string, Action, Flat> b = (i, n, a) => { var f = new Flat(i, null, n, a) { Ink = ink, IconSize = 22 }; Controls.Add(f); return f; };
            b("back10", "Back 10 seconds (F7)", () => V.Send("s-10")); play = b("pause", "Play or pause (F8)", () => V.Send("p")); b("fwd10", "Forward 10 seconds (F9)", () => V.Send("s10"));
            Controls.Add(time = new Label { ForeColor = full ? ink : Ui.MUTED, Font = Ui.Font(13, false), TextAlign = ContentAlignment.MiddleCenter, AutoSize = false });
            Controls.Add(seek = new Seek { Track = full ? Color.FromArgb(0x55, 0x58, 0x5A) : Ui.LINE, Done = x => V.Send("t" + VideoState.Num(V.Start + (V.End - V.Start) * x)) });
            speed = new Flat(null, "1×", "Playback speed", () => { V.Faster(); Tick(); }) { Ink = ink }; Controls.Add(speed);
            b("moon", "Sleep timer", () => Sleep()); if (!full) b("close", "Hide video controls on this site", () => Hide_());
        }
        protected override void OnLayout(LayoutEventArgs e) {
            base.OnLayout(e); if (Controls.Count < 7) return;
            int s = Ui.Dp(38), y = (Height - s) / 2, x = Ui.Dp(8);
            for (int i = 0; i < 3; i++) { Controls[i].SetBounds(x, y, s, s); x += s + Ui.Dp(2); }
            time.SetBounds(x + Ui.Dp(4), y, Ui.Dp(120), s); x = time.Right;
            int r = Width - Ui.Dp(8);
            for (int i = Controls.Count - 1; i >= 6; i--) { r -= s; Controls[i].SetBounds(r, y, s, s); r -= Ui.Dp(2); }
            r -= Ui.Dp(52); speed.SetBounds(r, y, Ui.Dp(50), s); seek.SetBounds(x + Ui.Dp(4), y, Math.Max(20, r - x - Ui.Dp(8)), s);
        }
        public void Tick() {
            play.Icon = V.Paused ? "play" : "pause"; play.Invalidate(); time.Text = V.Time; speed.Label = VideoState.Num(V.Rate) + "×"; speed.Invalidate();
            if (!seek.Down) { seek.At = (V.Pos - V.Start) / Math.Max(1, V.End - V.Start); seek.Invalidate(); }
        }
        protected override void OnPaint(PaintEventArgs e) { base.OnPaint(e); if (!over) using (var b = new SolidBrush(Ui.LINE)) e.Graphics.FillRectangle(b, 0, 0, Width, 1); }
    }

    /** Holds the controls over a full-screen video without taking the keyboard from it. */
    sealed class OverVideo : Form {
        public readonly VideoStrip Strip;
        public OverVideo(VideoState v) { FormBorderStyle = FormBorderStyle.None; ShowInTaskbar = false; StartPosition = FormStartPosition.Manual; BackColor = Color.FromArgb(0x12, 0x14, 0x15); Opacity = .92; Controls.Add(Strip = new VideoStrip(v, true) { Dock = DockStyle.Fill }); }
        protected override bool ShowWithoutActivation { get { return true; } }
        protected override CreateParams CreateParams { get { var p = base.CreateParams; p.ExStyle |= 0x08000000 | 0x80; return p; } }      // no activate, tool window
        public void Place(Rectangle screen) { int w = Math.Min(Ui.Dp(860), screen.Width - Ui.Dp(48)), h = Ui.Dp(56); Bounds = new Rectangle(screen.X + (screen.Width - w) / 2, screen.Bottom - h - Ui.Dp(96), w, h); using (var p = Ui.Round(new RectangleF(0, 0, w, h), Ui.Dp(16))) Region = new Region(p); }
    }

    /** Suggestions under the address bar. The keyboard stays in the bar. */
    sealed class Suggest : Form {
        readonly List<string[]> rows = new List<string[]>(); int sel = -1; public Action<string> Open;
        public Suggest() { FormBorderStyle = FormBorderStyle.None; ShowInTaskbar = false; StartPosition = FormStartPosition.Manual; SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true); }
        protected override bool ShowWithoutActivation { get { return true; } }
        protected override CreateParams CreateParams { get { var p = base.CreateParams; p.ExStyle |= 0x08000000 | 0x80; p.ClassStyle |= 0x20000; return p; } }
        static int H { get { return Ui.Dp(40); } }
        /** Rows of icon, title, detail, address. */
        public void Fill(List<string[]> l, Rectangle under) { rows.Clear(); rows.AddRange(l); sel = -1; BackColor = Ui.CARD; Bounds = new Rectangle(under.X, under.Bottom + Ui.Dp(4), under.Width, rows.Count * H + Ui.Dp(12)); Invalidate(); }
        public string Move(int by) { if (rows.Count == 0) return null; sel = (sel + by + rows.Count + 1 + 1) % (rows.Count + 1) - 1; Invalidate(); return sel < 0 ? null : rows[sel][3]; }
        protected override void OnPaint(PaintEventArgs e) {
            var g = e.Graphics; g.Clear(Ui.CARD); g.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias; using (var p = new Pen(Ui.LINE)) g.DrawRectangle(p, 0, 0, Width - 1, Height - 1);
            for (int i = 0; i < rows.Count; i++) {
                var r = new Rectangle(Ui.Dp(6), Ui.Dp(6) + i * H, Width - Ui.Dp(12), H); if (i == sel) Ui.Fill(g, Ui.HOVER, r, Ui.Dp(8));
                Ui.Icon(g, rows[i][0], new RectangleF(r.X + Ui.Dp(8), r.Y, Ui.Dp(20), r.Height), 18 * Ui.S, Ui.MUTED);
                int x = r.X + Ui.Dp(38), w = r.Right - x - Ui.Dp(8), tw = Math.Min(w * 6 / 10, TextRenderer.MeasureText(rows[i][1], Ui.Font(14, false)).Width + Ui.Dp(8));
                Ui.Text(g, rows[i][1], Ui.Font(14, false), Ui.TEXT, new Rectangle(x, r.Y, tw, r.Height), TextFormatFlags.Left);
                Ui.Text(g, rows[i][2], Ui.Font(13, false), Ui.MUTED, new Rectangle(x + tw, r.Y, w - tw, r.Height), TextFormatFlags.Left);
            }
        }
        protected override void OnMouseMove(MouseEventArgs e) { int i = (e.Y - Ui.Dp(6)) / H; if (i != sel && i >= 0 && i < rows.Count) { sel = i; Invalidate(); } }
        protected override void OnMouseDown(MouseEventArgs e) { int i = (e.Y - Ui.Dp(6)) / H; if (i >= 0 && i < rows.Count) Open(rows[i][3]); }
        protected override void WndProc(ref Message m) { if (m.Msg == 0x21) { m.Result = (IntPtr)3; return; } base.WndProc(ref m); }      // clicks do not take focus
    }

    /** One sentence at the bottom of the window, with at most one thing to do about it. */
    sealed class Notice : Panel {
        readonly Label text = new Label { AutoSize = false, TextAlign = ContentAlignment.MiddleLeft, AutoEllipsis = true, UseMnemonic = false }; Flat act, act2; readonly Flat x; readonly Timer t = new Timer { Interval = 7000 }; Action todo, todo2;
        public Notice() { Height = Ui.Dp(46); Visible = false; Controls.Add(text); act = new Flat(null, "Open", null, () => { var a = todo; Visible = false; if (a != null) a(); }); Controls.Add(act); act2 = new Flat(null, "", null, () => { var a = todo2; Visible = false; if (a != null) a(); }) { Visible = false }; Controls.Add(act2); x = new Flat("close", null, "Dismiss", () => Visible = false) { IconSize = 16 }; Controls.Add(x); t.Tick += (s, e) => { if (!Bounds.Contains(Parent.PointToClient(MousePosition))) { Visible = false; t.Stop(); } }; }
        /** A question that stays until it is answered or something newer is said. */
        public void Ask(string s, string label, Action a, string label2, Action b) { Tell(s, label, a); t.Stop(); act.Main = true; act2.Ink = Ui.INK; act2.Label = label2; act2.Visible = true; todo2 = b; PerformLayout(); act.Invalidate(); act2.Invalidate(); }
        public void Tell(string s, string label, Action a) { act.Main = false; act2.Visible = false; act2.Label = ""; BackColor = Ui.CARD; text.Font = Ui.Font(14, false); text.ForeColor = Ui.TEXT; act.Ink = Ui.INK; text.Text = s; todo = a; act.Visible = label != null; act.Label = label ?? ""; Visible = true; PerformLayout(); act.Invalidate(); t.Stop(); t.Start(); }
        protected override void OnLayout(LayoutEventArgs e) { base.OnLayout(e); if (x == null) return; int h = Ui.Dp(32), y = (Height - h) / 2; x.SetBounds(Width - Ui.Dp(8) - h, y, h, h); int w = act.Label == "" ? 0 : act.Fit(); act.SetBounds(x.Left - Ui.Dp(8) - w, y, w, h); int w2 = act2 == null || act2.Label == "" ? 0 : act2.Fit(); if (act2 != null) act2.SetBounds(act.Left - Ui.Dp(8) - w2, y, w2, h); text.SetBounds(Ui.Dp(18), 1, Math.Max(10, act.Left - w2 - Ui.Dp(34)), Height - 1); }
        protected override void OnPaint(PaintEventArgs e) { base.OnPaint(e); using (var b = new SolidBrush(Ui.LINE)) e.Graphics.FillRectangle(b, 0, 0, Width, 1); }
    }
}
