using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Linq;
using System.Windows.Forms;

namespace QuietOwl {
    /** Tabs, window buttons, navigation and the address bar, drawn as one strip at the top of the window. */
    sealed class TopBar : Control {
        public interface IHost {
            IList<Tab> Tabs { get; } Tab Current { get; } bool Maximized { get; } bool Active { get; }
            void Pick(Tab t); void Close(Tab t); void NewTab(bool priv); void Moved(Tab t, int to); void TabMenu(Tab t, Point at);
            void Do(string what); void Go(string typed); void Typing(string s); void Key(Keys k); bool Marked { get; } bool Floating { get; } bool VideoHere { get; } bool Translated { get; } string FocusLeft { get; } bool InSplit(Tab t);
        }
        public const float TABS = 42, BAR = 48;
        readonly IHost host;
        public readonly TextBox Box = new TextBox { BorderStyle = BorderStyle.None, AccessibleName = "Address and search" };
        readonly ToolTip tip = new ToolTip { InitialDelay = 500 };
        string over = "", tipFor = "", pressed = "";
        Tab drag; int dragX; bool dragging;
        public bool Busy;

        public TopBar(IHost h) {
            host = h;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            Controls.Add(Box);
            Box.GotFocus += (s, e) => { BeginInvoke((Action)Box.SelectAll); Invalidate(); };
            Box.LostFocus += (s, e) => { Invalidate(); host.Typing(null); Address(); };
            Box.TextChanged += (s, e) => { if (Box.Focused && !setting) host.Typing(Box.Text); };
            Box.KeyDown += (s, e) => {
                if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; host.Go(Box.Text); }
                else if (e.KeyCode == Keys.Escape) { e.SuppressKeyPress = true; Address(); host.Do("focus"); }
                else if (e.KeyCode == Keys.Up || e.KeyCode == Keys.Down) { e.SuppressKeyPress = true; host.Key(e.KeyCode); }
                else if (e.Control && e.KeyCode == Keys.A) { e.SuppressKeyPress = true; Box.SelectAll(); }
            };
        }
        bool setting;
        public void SetText(string s) { setting = true; Box.Text = s; Box.SelectionStart = s.Length; setting = false; }
        /** While not typing, the bar shows the page's address. */
        public void Address() { if (Box.Focused && !setting) { Tab t = host.Current; setting = true; Box.Text = t == null ? "" : t.Shown; Box.SelectAll(); setting = false; return; } Tab c = host.Current; setting = true; Box.Text = c == null ? "" : Ui.Short(c.ShownHost); setting = false; Invalidate(); }

        // ------------------------------------------------------------ layout

        int CapW { get { return Ui.Dp(46); } }
        Rectangle Cap(int i) { return new Rectangle(Width - CapW * (3 - i), 0, CapW, Ui.Dp(TABS - 8)); }
        int TabW { get { int n = Math.Max(1, host.Tabs.Count), room = Width - CapW * 3 - Ui.Dp(8 + 40 + 40); return Math.Max(Ui.Dp(44), Math.Min(Ui.Dp(224), room / n)); } }
        Rectangle TabR(int i) { return new Rectangle(Ui.Dp(8) + i * TabW, Ui.Dp(6), TabW - Ui.Dp(4), Ui.Dp(TABS - 6)); }
        Rectangle Plus { get { int n = host.Tabs.Count; return new Rectangle(Ui.Dp(8) + n * TabW + Ui.Dp(2), Ui.Dp(8), Ui.Dp(30), Ui.Dp(30)); } }
        static readonly string[] LEFT = { "back", "forward", "reload", "home" }, ALWAYS = { "translate", "float", "later", "download", "more" }, TIMED = { "timer", "translate", "float", "later", "download", "more" };
        string[] RIGHT { get { return host.FocusLeft == "" ? ALWAYS : TIMED; } }
        Rectangle Btn(string n) {
            int s = Ui.Dp(36), y = Ui.Dp(TABS) + (Ui.Dp(BAR) - s) / 2, i = Array.IndexOf(LEFT, n);
            if (i >= 0) return new Rectangle(Ui.Dp(8) + i * (s + Ui.Dp(2)), y, s, s);
            i = Array.IndexOf(ALWAYS, n); int x = Width - Ui.Dp(8) - (ALWAYS.Length - Math.Max(0, i)) * (s + Ui.Dp(2));
            return i < 0 ? new Rectangle(x - Ui.Dp(84), y, Ui.Dp(82), s) : new Rectangle(x, y, s, s);
        }
        public Rectangle Pill { get { int l = Btn("home").Right + Ui.Dp(8), r = Btn(RIGHT[0]).Left - Ui.Dp(8), h = Ui.Dp(36); return new Rectangle(l, Ui.Dp(TABS) + (Ui.Dp(BAR) - h) / 2, Math.Max(Ui.Dp(80), r - l), h); } }
        bool Inside { get { Tab t = host.Current; return t != null && !t.Own; } }
        Rectangle Shield { get { var p = Pill; return new Rectangle(p.X + Ui.Dp(3), p.Y + Ui.Dp(3), Ui.Dp(56), p.Height - Ui.Dp(6)); } }
        Rectangle Star { get { var p = Pill; return new Rectangle(p.Right - Ui.Dp(34), p.Y + Ui.Dp(3), Ui.Dp(30), p.Height - Ui.Dp(6)); } }
        public Rectangle ShieldOnScreen { get { return RectangleToScreen(Shield); } }
        public Rectangle StarOnScreen { get { return RectangleToScreen(Star); } }
        public Rectangle TranslateOnScreen { get { return RectangleToScreen(Btn("translate")); } }
        public Rectangle MoreOnScreen { get { return RectangleToScreen(Btn("more")); } }

        protected override void OnLayout(LayoutEventArgs e) { base.OnLayout(e); Place(); }
        public void Place() {
            var p = Pill; Box.Font = Ui.Font(14, false); Box.BackColor = Ui.FIELD; Box.ForeColor = Ui.TEXT;
            int l = Inside ? Shield.Right + Ui.Dp(6) : p.X + Ui.Dp(38);
            Box.SetBounds(l, p.Y + (p.Height - Box.PreferredHeight) / 2, Math.Max(20, (Inside ? Star.Left - Ui.Dp(4) : p.Right - Ui.Dp(14)) - l), Box.PreferredHeight);
        }

        /** What is under the mouse: "tab3", "x3", "plus", "cap0".., a button name, "pill", "shield", "star" or "" for empty strip. */
        string Hit(Point m) {
            for (int i = 0; i < 3; i++) if (Cap(i).Contains(m)) return "cap" + i;
            if (m.Y < Ui.Dp(TABS)) {
                for (int i = 0; i < host.Tabs.Count; i++) { var r = TabR(i); if (r.Contains(m)) return (CloseR(r, i).Contains(m) ? "x" : "tab") + i; }
                return Plus.Contains(m) ? "plus" : "";
            }
            foreach (string b in LEFT.Concat(RIGHT)) if (Btn(b).Contains(m)) return b;
            if (Inside && Shield.Contains(m)) return "shield"; if (Inside && Star.Contains(m)) return "star";
            return Pill.Contains(m) ? "pill" : "bar";
        }
        Rectangle CloseR(Rectangle r, int i) { return r.Width < Ui.Dp(70) && host.Tabs[i] != host.Current ? Rectangle.Empty : new Rectangle(r.Right - Ui.Dp(28), r.Y + (r.Height - Ui.Dp(22)) / 2, Ui.Dp(22), Ui.Dp(22)); }
        /** Empty strip moves the window, and Windows itself handles the maximise button so its snap layouts work. */
        public bool WindowArea(Point screen, out bool max) { var m = PointToClient(screen); string h = Hit(m); max = h == "cap1"; return max || h == ""; }
        public void MaxHover(bool on, bool down) { string o = on ? "cap1" : ""; if (over != o && (on || over == "cap1")) { over = o; Invalidate(); } pressed = down ? "cap1" : ""; }

        // ------------------------------------------------------------ drawing

        protected override void OnPaint(PaintEventArgs e) {
            Graphics g = e.Graphics; g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Ui.BG);
            using (var b = new SolidBrush(Ui.CARD)) g.FillRectangle(b, 0, Ui.Dp(TABS), Width, Height - Ui.Dp(TABS));
            for (int i = 0; i < host.Tabs.Count; i++) if (host.Tabs[i] != host.Current) DrawTab(g, i);
            int cur = host.Tabs.IndexOf(host.Current); if (cur >= 0) DrawTab(g, cur);
            Button(g, "plus", Plus, "plus", 18, Ui.TEXT);
            for (int i = 0; i < 3; i++) Caption(g, i);
            Tab t = host.Current;
            Button(g, "back", Btn("back"), "back", 20, t != null && t.CanBack ? Ui.TEXT : Ui.LINE);
            Button(g, "forward", Btn("forward"), "forward", 20, t != null && t.CanForward ? Ui.TEXT : Ui.LINE);
            Button(g, "reload", Btn("reload"), t != null && t.Loading ? "close" : "reload", 20, Ui.TEXT);
            Button(g, "home", Btn("home"), "home", 20, Ui.TEXT);
            Button(g, "translate", Btn("translate"), "translate", 20, host.Translated ? Ui.INK : Ui.TEXT);
            Button(g, "float", Btn("float"), "float", 20, host.Floating || host.VideoHere ? Ui.INK : Ui.TEXT);
            if (host.FocusLeft != wasLeft) { bool moved = (wasLeft == "") != (host.FocusLeft == ""); wasLeft = host.FocusLeft; if (moved) BeginInvoke((Action)(() => { Place(); Invalidate(); })); }
            if (host.FocusLeft != "") { var f = Btn("timer"); Ui.Fill(g, over == "timer" ? Ui.HOVER : Ui.FIELD, f, f.Height / 2f); Ui.Icon(g, "timer", new RectangleF(f.X + Ui.Dp(6), f.Y, Ui.Dp(22), f.Height), 18 * Ui.S, Ui.INK); Ui.Text(g, host.FocusLeft, Ui.Font(13, true), Ui.INK, new Rectangle(f.X + Ui.Dp(29), f.Y, f.Width - Ui.Dp(31), f.Height), TextFormatFlags.Left | TextFormatFlags.NoPadding); }
            Button(g, "later", Btn("later"), "later", 20, Ui.TEXT); Button(g, "download", Btn("download"), "download", 20, Ui.TEXT); Button(g, "more", Btn("more"), "more", 20, Ui.TEXT);
            var p = Pill; Ui.Fill(g, Ui.FIELD, p, Ui.Dp(18));
            if (Box.Focused || t != null && t.Priv) using (var pen = new Pen(Box.Focused ? Ui.ACCENT : Ui.INK, Ui.Dp(2))) using (var path = Ui.Round(new RectangleF(p.X + 1, p.Y + 1, p.Width - 2, p.Height - 2), Ui.Dp(17))) g.DrawPath(pen, path);
            if (Inside) {
                var s = Shield; if (over == "shield") Ui.Fill(g, Ui.HOVER, s, s.Height / 2f);
                Ui.Icon(g, "shield", new RectangleF(s.X, s.Y, Ui.Dp(32), s.Height), 18 * Ui.S, t.Off ? Ui.MUTED : Ui.INK);
                Ui.Text(g, t.Off ? "off" : t.Blocked > 999 ? "999+" : "" + t.Blocked, Ui.Font(12.5f, true), t.Off ? Ui.MUTED : Ui.INK, new Rectangle(s.X + Ui.Dp(27), s.Y, s.Width - Ui.Dp(27), s.Height), TextFormatFlags.Left | TextFormatFlags.NoPadding);
                Button(g, "star", Star, "star", 18, host.Marked ? Ui.INK : Ui.MUTED);
            } else Ui.Icon(g, t != null && t.Priv ? "private" : "mark", new RectangleF(p.X + Ui.Dp(6), p.Y, Ui.Dp(28), p.Height), 20 * Ui.S, Ui.MARK);
            if (Box.Text == "" && !Box.Focused) Ui.Text(g, t != null && t.Priv ? "Search or enter a site privately" : "Search or enter a site", Ui.Font(14, false), Ui.MUTED, new Rectangle(Box.Left - Ui.Dp(2), p.Y, Box.Width, p.Height), TextFormatFlags.Left | TextFormatFlags.NoPadding);
            if (Box.Visible != (Box.Text != "" || Box.Focused)) BeginInvoke((Action)(() => { Box.Visible = Box.Text != "" || Box.Focused; }));
            if (t != null && t.Loading && !t.Own) using (var b = new SolidBrush(Ui.ACCENT)) g.FillRectangle(b, 0, Height - Ui.Dp(2), Width, Ui.Dp(2));      // one steady line: a moving one looks like stutter
            else using (var b = new SolidBrush(Ui.LINE)) g.FillRectangle(b, 0, Height - 1, Width, 1);
        }
        string wasLeft = "";
        void Button(Graphics g, string id, Rectangle r, string icon, float size, Color c) { if (over == id && c != Ui.LINE) Ui.Fill(g, Ui.HOVER, r, r.Height / 2f); Ui.Icon(g, icon, r, size * Ui.S, c); }
        void Caption(Graphics g, int i) {
            var r = Cap(i); bool o = over == "cap" + i; Color c = host.Active ? Ui.TEXT : Ui.MUTED;
            if (o) { using (var b = new SolidBrush(i == 2 ? Ui.RED : Ui.HOVER)) g.FillRectangle(b, r); if (i == 2) c = Color.White; }
            float s = Ui.Dp(10), x = (float)Math.Floor(r.X + (r.Width - s) / 2), y = (float)Math.Floor(r.Y + (r.Height - s) / 2);
            using (var pen = new Pen(c, Math.Max(1, Ui.S))) {
                g.SmoothingMode = i == 2 ? SmoothingMode.AntiAlias : SmoothingMode.None;
                if (i == 0) g.DrawLine(pen, x, y + s / 2, x + s, y + s / 2);
                else if (i == 1 && !host.Maximized) g.DrawRectangle(pen, x, y, s, s);
                else if (i == 1) { float k = Ui.Dp(2); g.DrawRectangle(pen, x, y + k, s - k, s - k); g.DrawLines(pen, new[] { new PointF(x + k, y + k), new PointF(x + k, y), new PointF(x + s, y), new PointF(x + s, y + s - k), new PointF(x + s - k, y + s - k) }); }
                else { g.DrawLine(pen, x, y, x + s, y + s); g.DrawLine(pen, x + s, y, x, y + s); }
                g.SmoothingMode = SmoothingMode.AntiAlias;
            }
        }
        void DrawTab(Graphics g, int i) {
            Tab t = host.Tabs[i]; bool cur = t == host.Current; var r = TabR(i);
            if (dragging && t == drag) r.X = Math.Max(Ui.Dp(8), PointToClient(MousePosition).X - dragX);
            if (cur) { using (var b = new SolidBrush(Ui.CARD)) using (var p = new GraphicsPath()) { float d = Ui.Dp(20); p.AddArc(r.X, r.Y, d, d, 180, 90); p.AddArc(r.Right - d, r.Y, d, d, 270, 90); p.AddLine(r.Right, r.Bottom, r.X, r.Bottom); g.FillPath(b, p); } }
            else if (over == "tab" + i || over == "x" + i) Ui.Fill(g, Ui.HOVER, new RectangleF(r.X, r.Y, r.Width, r.Height - Ui.Dp(5)), Ui.Dp(10));
            if (host.InSplit(t)) using (var b = new SolidBrush(Ui.ACCENT)) g.FillRectangle(b, r.X + Ui.Dp(12), r.Y, r.Width - Ui.Dp(24), Ui.Dp(2));
            int y = r.Y, h = cur ? r.Height : r.Height - Ui.Dp(4), s = Ui.Dp(16); bool tiny = r.Width < Ui.Dp(70);
            var ic = new Rectangle(tiny ? r.X + (r.Width - s) / 2 : r.X + Ui.Dp(12), y + (h - s) / 2, s, s);
            var cl = CloseR(r, i);
            if (!(tiny && cur)) {
                if (t.Priv) Ui.Icon(g, "private", ic, 18 * Ui.S, Ui.INK);
                else if (t.Own) Ui.Icon(g, "mark", ic, 18 * Ui.S, Ui.MARK);
                else if (t.Icon != null) { g.InterpolationMode = InterpolationMode.HighQualityBicubic; g.DrawImage(t.Icon, ic); }
                else { string n = Ui.Short(t.ShownHost); Ui.Fill(g, Ui.Tile(n), ic, Ui.Dp(4)); if (n != "") Ui.Text(g, n.Substring(0, 1).ToUpperInvariant(), Ui.Font(10, true), Color.White, ic, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPadding); }
            }
            if (!tiny) Ui.Text(g, (t.Loud ? "♪ " : "") + t.Name, Ui.Font(13, false), cur ? Ui.TEXT : Ui.MUTED, new Rectangle(ic.Right + Ui.Dp(6), y, cl.Left - ic.Right - Ui.Dp(8), h), TextFormatFlags.Left);
            if (!cl.IsEmpty && (cur || over == "tab" + i || over == "x" + i)) { if (over == "x" + i) Ui.Fill(g, cur ? Ui.HOVER : Ui.LINE, cl, cl.Height / 2f); Ui.Icon(g, "close", tiny ? new RectangleF(r.X + (r.Width - cl.Width) / 2, cl.Y, cl.Width, cl.Height) : (RectangleF)cl, 14 * Ui.S, Ui.MUTED); }
        }

        // ------------------------------------------------------------ mouse

        protected override void OnMouseMove(MouseEventArgs e) {
            base.OnMouseMove(e);
            if (drag != null && !dragging && Math.Abs(e.X - TabR(host.Tabs.IndexOf(drag)).X - dragX) > Ui.Dp(8)) dragging = true;
            if (dragging) { int to = Math.Max(0, Math.Min(host.Tabs.Count - 1, (e.X - dragX + TabW / 2 - Ui.Dp(8)) / TabW)); if (to != host.Tabs.IndexOf(drag)) host.Moved(drag, to); Invalidate(); return; }
            string o = Hit(e.Location);
            if (o != over) { over = o; Invalidate(); Hint(o); Cursor = o == "pill" ? Cursors.IBeam : Cursors.Default; }
        }
        void Hint(string o) {
            string s = o.StartsWith("tab") ? host.Tabs[int.Parse(o.Substring(3))].Name : o == "back" ? "Back (Alt+Left)" : o == "forward" ? "Forward (Alt+Right)" : o == "reload" ? "Reload (Ctrl+R)" : o == "home" ? "Home (Alt+Home)" : o == "float" ? (host.Floating ? "Bring the floating window back (Ctrl+Shift+F)" : "Float this video or site over other apps (Ctrl+Shift+F)") : o == "translate" ? "Translate this page" : o == "timer" ? "Focus timer" : o == "later" ? "Watch later" : o == "download" ? "Downloads (Ctrl+J)" : o == "more" ? "Menu" : o == "plus" ? "New tab (Ctrl+T)" : o == "shield" ? "Protection on this site" : o == "star" ? "Bookmark this page (Ctrl+D)" : "";
            if (s != tipFor) { tipFor = s; tip.SetToolTip(this, s); }
        }
        protected override void OnMouseLeave(EventArgs e) { base.OnMouseLeave(e); if (over != "" && !dragging) { over = ""; Invalidate(); } }
        bool again;      // this press closed the menu its own button opened
        protected override void OnMouseDown(MouseEventArgs e) {
            base.OnMouseDown(e); string h = Hit(e.Location); pressed = h; again = MenuLook.JustClosed(h);
            if (h.StartsWith("tab") && e.Button == MouseButtons.Left) { drag = host.Tabs[int.Parse(h.Substring(3))]; dragX = e.X - TabR(host.Tabs.IndexOf(drag)).X; host.Pick(drag); }
            else if (h == "pill") { Box.Visible = true; Box.Focus(); }
        }
        protected override void OnMouseUp(MouseEventArgs e) {
            base.OnMouseUp(e); bool was = dragging; drag = null; dragging = false; if (was) { Invalidate(); return; }
            string h = Hit(e.Location); if (h != pressed) return;
            int n; Tab t = (h.StartsWith("tab") || h.StartsWith("x")) && int.TryParse(h.Substring(h[0] == 'x' ? 1 : 3), out n) && n < host.Tabs.Count ? host.Tabs[n] : null;
            if (t != null) { if (e.Button == MouseButtons.Middle || h[0] == 'x' && e.Button == MouseButtons.Left) host.Close(t); else if (e.Button == MouseButtons.Right) host.TabMenu(t, PointToScreen(e.Location)); return; }
            if (e.Button != MouseButtons.Left || again) return;
            if (h == "plus") host.NewTab(false); else if (h != "" && h != "pill" && h != "bar") host.Do(h);
        }
        const int WM_NCHITTEST = 0x84;
        protected override void WndProc(ref Message m) {
            if (m.Msg == WM_NCHITTEST && drag == null) { bool max; long l = m.LParam.ToInt64(); var at = new Point((short)(l & 0xffff), (short)(l >> 16 & 0xffff)); if (PointToClient(at).Y < Ui.Dp(5) || WindowArea(at, out max)) { m.Result = (IntPtr)(-1); return; } }
            base.WndProc(ref m);
        }
    }
}
