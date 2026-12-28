using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Globalization;
using System.Linq;
using System.Windows.Forms;

namespace QuietOwl {
    /** Colours, sizes and icons. The same palette as the phone app. */
    static class Ui {
        public static bool Light;
        public static Color BG, CARD, FIELD, LINE, TEXT, MUTED, INK, WARN, HOVER, ACCENT = Color.FromArgb(0xF4, 0xB5, 0x44), ON_ACCENT = Color.FromArgb(0x2A, 0x1B, 0x00), MARK;
        /** The wallpaper's hue, or -1 for the standard amber. */
        public static int Hue = -1;
        static Color N(int like) { return C(Look.Tone(Hue, Light ? .22 : .16, like)); }
        static Color V(int like) { return C(Look.Tone(Hue, .64, like)); }
        public static readonly Color RED = Color.FromArgb(0xC4, 0x2B, 0x1C);
        static Color C(int x) { return Color.FromArgb(255, x >> 16 & 255, x >> 8 & 255, x & 255); }
        public static void Theme(Store s) {
            int t = s.Int("theme", 0);
            string[] m = s.On("match", true) ? s.Str("wall.mood", "").Split(' ') : new string[0]; bool on = m.Length == 4; Hue = on ? int.Parse(m[2]) : -1;
            Light = t == 1 || t == 0 && (on ? int.Parse(m[3]) >= 50 : SystemLight());
            BG = N(Light ? 0xE6E6E3 : 0x101112); CARD = N(Light ? 0xF9F9F8 : 0x1F2122); FIELD = N(Light ? 0xEAEAE7 : 0x2A2D2E); LINE = N(Light ? 0xDDDEDB : 0x34383A);
            TEXT = C(Light ? 0x1B1C1D : 0xF1EFEA); MUTED = C(Light ? 0x5A5D61 : 0xB5B3AC); INK = V(Light ? 0x7A5200 : 0xF4B544); ACCENT = V(0xF4B544); ON_ACCENT = V(0x2A1B00); MARK = V(Light ? 0xD98E12 : 0xF4B544); WARN = C(Light ? 0xA23B1E : 0xFF9A7A); HOVER = N(Light ? 0xDADAD6 : 0x303335);
        }
        static bool SystemLight() { try { object v = Microsoft.Win32.Registry.GetValue(@"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize", "AppsUseLightTheme", 1); return !(v is int) || (int)v != 0; } catch (Exception) { return true; } }

        public static float S = 1;
        public static int Dp(float x) { return (int)Math.Round(x * S); }
        static readonly Dictionary<string, Font> fonts = new Dictionary<string, Font>();
        public static Font Font(float px, bool strong) {
            string k = px + "/" + strong + "/" + S; Font f;
            if (!fonts.TryGetValue(k, out f)) fonts[k] = f = new Font(strong ? "Segoe UI Semibold" : "Segoe UI", px * S, FontStyle.Regular, GraphicsUnit.Pixel);
            return f;
        }

        public static GraphicsPath Round(RectangleF r, float d) {
            var p = new GraphicsPath(); d = Math.Min(d * 2, Math.Min(r.Width, r.Height)); if (d <= 0) { p.AddRectangle(r); return p; }
            p.AddArc(r.X, r.Y, d, d, 180, 90); p.AddArc(r.Right - d, r.Y, d, d, 270, 90); p.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90); p.AddArc(r.X, r.Bottom - d, d, d, 90, 90); p.CloseFigure(); return p;
        }
        public static void Fill(Graphics g, Color c, RectangleF r, float round) { using (var b = new SolidBrush(c)) using (var p = Round(r, round)) g.FillPath(b, p); }

        static PointF[] Points(string s) { return s.Split(';').Select(x => { string[] a = x.Split(','); return new PointF(float.Parse(a[0], CultureInfo.InvariantCulture), float.Parse(a[1], CultureInfo.InvariantCulture)); }).ToArray(); }
        /** Draws a shared line icon centred in a box. */
        public static void Icon(Graphics g, string name, RectangleF box, float size, Color c) {
            string[] parts; if (!IconData.All.TryGetValue(name, out parts) && !IconMore.All.TryGetValue(name, out parts)) return;
            var old = g.Save();
            g.SmoothingMode = SmoothingMode.AntiAlias; g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            g.TranslateTransform(box.X + (box.Width - size) / 2, box.Y + (box.Height - size) / 2); g.ScaleTransform(size / 24, size / 24);
            foreach (string part in parts) {
                string[] a = part.Split('|'); float w = float.Parse(a[0], CultureInfo.InvariantCulture);
                using (var path = new GraphicsPath(FillMode.Alternate)) {
                    for (int i = 1; i < a.Length; i++) { bool z = a[i].EndsWith("z"); PointF[] pt = Points(a[i].TrimEnd('z')); if (pt.Length < 2) continue; path.StartFigure(); path.AddLines(pt); if (z) path.CloseFigure(); }
                    if (w > 0) using (var pen = new Pen(c, w) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawPath(pen, path);
                    else using (var b = new SolidBrush(c)) g.FillPath(b, path);
                }
            }
            g.Restore(old);
        }
        public static Bitmap IconImage(string name, int size, Color c) { var b = new Bitmap(size, size); using (var g = Graphics.FromImage(b)) Icon(g, name, new RectangleF(0, 0, size, size), size, c); return b; }
        public static void Text(Graphics g, string s, Font f, Color c, Rectangle r, TextFormatFlags extra) { TextRenderer.DrawText(g, s, f, r, c, TextFormatFlags.NoPrefix | TextFormatFlags.EndEllipsis | TextFormatFlags.SingleLine | TextFormatFlags.VerticalCenter | extra); }
        static readonly Color[] TILES = { C(0x2D5E8C), C(0x2F6B57), C(0xA33B35), C(0x8C5A6A), C(0x7A5A1E), C(0x4B5563) };
        public static Color Tile(string s) { int h = 0; foreach (char c in s ?? "") h = h * 31 + c & 0xffffff; return TILES[h % TILES.Length]; }
        public static string Clock(double s) { int x = Math.Max(0, (int)s); return x >= 3600 ? string.Format("{0}:{1:00}:{2:00}", x / 3600, x / 60 % 60, x % 60) : string.Format("{0}:{1:00}", x / 60, x % 60); }
        public static string Short(string host) { return System.Text.RegularExpressions.Regex.Replace(host ?? "", "^(www|m)\\.", ""); }
    }

    /** Menus in the app's colours. */
    sealed class MenuLook : ToolStripProfessionalRenderer {
        sealed class Table : ProfessionalColorTable {
            public override Color ToolStripDropDownBackground { get { return Ui.CARD; } } public override Color ImageMarginGradientBegin { get { return Ui.CARD; } } public override Color ImageMarginGradientMiddle { get { return Ui.CARD; } } public override Color ImageMarginGradientEnd { get { return Ui.CARD; } }
            public override Color MenuBorder { get { return Ui.LINE; } } public override Color MenuItemBorder { get { return Ui.HOVER; } } public override Color MenuItemSelected { get { return Ui.HOVER; } } public override Color SeparatorDark { get { return Ui.LINE; } } public override Color SeparatorLight { get { return Ui.CARD; } }
        }
        public MenuLook() : base(new Table()) { RoundedEdges = false; }
        protected override void OnRenderItemText(ToolStripItemTextRenderEventArgs e) { e.TextColor = e.Item.Tag as string == "warn" ? Ui.WARN : e.Item.Enabled ? Ui.TEXT : Ui.MUTED; e.TextRectangle = new Rectangle(e.TextRectangle.X, 0, e.TextRectangle.Width, e.Item.Height); e.TextFormat = e.TextFormat & ~TextFormatFlags.Bottom | TextFormatFlags.VerticalCenter; base.OnRenderItemText(e); }
        protected override void OnRenderItemImage(ToolStripItemImageRenderEventArgs e) { if (e.Image != null) e.Graphics.DrawImage(e.Image, new Rectangle(e.ImageRectangle.X, (e.Item.Height - e.ImageRectangle.Height) / 2, e.ImageRectangle.Width, e.ImageRectangle.Height)); }
        protected override void OnRenderArrow(ToolStripArrowRenderEventArgs e) { e.ArrowColor = Ui.MUTED; base.OnRenderArrow(e); }
        protected override void OnRenderItemCheck(ToolStripItemImageRenderEventArgs e) { Ui.Icon(e.Graphics, "check", new RectangleF(e.ImageRectangle.X, e.ImageRectangle.Y, e.ImageRectangle.Width, e.ImageRectangle.Height), Ui.Dp(18), Ui.INK); }
        // Web pages live in another process, so Windows Forms never hears a click on one and a menu would stay open. While a menu is open, look for that ourselves.
        static ContextMenuStrip open; static string openId = "", shutId = ""; static int shutAt; static readonly Timer watch = Watch();
        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern short GetAsyncKeyState(int k); [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr WindowFromPoint(Point p); [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
        static IntPtr front;
        // Windows reports each mouse press while a menu is open, so even the quickest tap is noticed. Gone again as soon as the menu closes.
        delegate IntPtr Mouse(int code, IntPtr what, IntPtr info); static readonly Mouse heard = Heard; static IntPtr ear;
        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr SetWindowsHookEx(int id, Mouse f, IntPtr mod, uint thread); [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool UnhookWindowsHookEx(IntPtr h); [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr CallNextHookEx(IntPtr h, int code, IntPtr what, IntPtr info); [System.Runtime.InteropServices.DllImport("kernel32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode)] static extern IntPtr GetModuleHandle(string n);
        static IntPtr Heard(int code, IntPtr what, IntPtr info) {
            int w = (int)what; var m = open;
            if (code >= 0 && (w == 0x201 || w == 0x204 || w == 0x207) && m != null && m.IsHandleCreated) { var p = new Point(System.Runtime.InteropServices.Marshal.ReadInt32(info), System.Runtime.InteropServices.Marshal.ReadInt32(info, 4)); if (!(Control.FromHandle(WindowFromPoint(p)) is ToolStripDropDown)) m.BeginInvoke((Action)(() => { if (open == m) CloseOpen(); })); }
            return CallNextHookEx(IntPtr.Zero, code, what, info);
        }
        static void Listen(bool on) { if (ear != IntPtr.Zero) { UnhookWindowsHookEx(ear); ear = IntPtr.Zero; } if (on) ear = SetWindowsHookEx(14, heard, GetModuleHandle(null), 0); }
        static Timer Watch() {
            var t = new Timer { Interval = 30 }; t.Tick += (s, e) => {
                if (open == null || !open.Visible) { t.Stop(); return; }
                bool press = new[] { 1, 2, 4 }.Any(k => (GetAsyncKeyState(k) & 0x8001) != 0);
                if ((GetAsyncKeyState(27) & 0x8001) != 0 || GetForegroundWindow() != front && !(Control.FromHandle(GetForegroundWindow()) is ToolStripDropDown) || press && !(Control.FromHandle(WindowFromPoint(Cursor.Position)) is ToolStripDropDown)) CloseOpen();
            }; return t;
        }
        public static bool IsOpen { get { return open != null && open.Visible; } }
        public static void CloseOpen() { if (IsOpen) open.Close(ToolStripDropDownCloseReason.AppClicked); }
        /** True right after a press closed this very menu: the same press must not open it again. */
        public static bool JustClosed(string id) { return id == openId && IsOpen || id == shutId && Environment.TickCount - shutAt < 250; }
        public static ContextMenuStrip New(string id = "") {
            CloseOpen(); var m = new ContextMenuStrip { Renderer = new MenuLook(), Font = Ui.Font(13.5f, false), BackColor = Ui.CARD, ImageScalingSize = new Size(Ui.Dp(18), Ui.Dp(18)), Padding = new Padding(Ui.Dp(4)) };
            m.Opened += (s, e) => { open = m; openId = id; front = GetForegroundWindow(); foreach (int k in new[] { 1, 2, 4, 27 }) GetAsyncKeyState(k); watch.Start(); Listen(true); };
            m.Closed += (s, e) => { shutId = id; shutAt = Environment.TickCount; if (open == m) { open = null; openId = ""; Listen(false); } }; return m;
        }
        public static ToolStripMenuItem Add(ToolStripItemCollection to, string icon, string text, string keys, Action act) {
            var i = new ToolStripMenuItem(text) { Padding = new Padding(0, Ui.Dp(5), 0, Ui.Dp(5)), ShortcutKeyDisplayString = keys };
            if (icon != null) i.Image = Ui.IconImage(icon, Ui.Dp(18), Ui.MUTED);
            if (act != null) i.Click += (s, e) => act();
            to.Add(i); return i;
        }
    }

    /** A flat button drawn with a shared icon or a word. */
    sealed class Flat : Control {
        public string Icon, Label; public bool Main; public Color? Ink, Back, Hover; bool over, down; public float IconSize = 20;
        readonly ToolTip tip = new ToolTip();
        public Flat(string icon, string label, string hint, Action act) { Icon = icon; Label = label; SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.SupportsTransparentBackColor, true); AccessibleName = hint ?? label; AccessibleRole = AccessibleRole.PushButton; if (hint != null) tip.SetToolTip(this, hint); Click += (s, e) => act(); TabStop = false; Cursor = Cursors.Hand; }
        protected override void OnMouseEnter(EventArgs e) { over = true; Invalidate(); base.OnMouseEnter(e); }
        protected override void OnMouseLeave(EventArgs e) { over = down = false; Invalidate(); base.OnMouseLeave(e); }
        protected override void OnMouseDown(MouseEventArgs e) { down = true; Invalidate(); base.OnMouseDown(e); }
        protected override void OnMouseUp(MouseEventArgs e) { down = false; Invalidate(); base.OnMouseUp(e); }
        protected override void OnPaint(PaintEventArgs e) {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            Color b = Main ? Ui.ACCENT : over ? Hover ?? Ui.HOVER : Back ?? Color.Transparent;
            if (b.A > 0) Ui.Fill(e.Graphics, down && Main ? ControlPaint.Dark(b, .02f) : b, new RectangleF(0, 0, Width - 1, Height - 1), Main || Label != null ? Ui.Dp(8) : Height / 2f);
            Color ink = Main ? Ui.ON_ACCENT : Ink ?? Ui.TEXT;
            if (Icon != null) Ui.Icon(e.Graphics, Icon, new RectangleF(0, 0, Width, Height), IconSize * Ui.S, ink);
            if (Label != null) Ui.Text(e.Graphics, Label, Ui.Font(13.5f, true), ink, ClientRectangle, TextFormatFlags.HorizontalCenter);
        }
        public void Hint(string s) { if (AccessibleName == s) return; AccessibleName = s; tip.SetToolTip(this, s); }
        public int Fit() { return TextRenderer.MeasureText(Label, Ui.Font(13.5f, true)).Width + Ui.Dp(24); }
    }
}
