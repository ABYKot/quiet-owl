using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Windows.Forms;
using QuietOwl.Core;

namespace QuietOwl {
    /** Bookmarks under the address bar: sites, folders that open as menus, and the rest behind an arrow. */
    sealed class MarkBar : Control {
        public const float H = 34;
        sealed class Entry { public string Folder; public List<Item> Marks = new List<Item>(); public Rectangle R; public bool Bare { get { return Folder == null && Marks[0].title == ""; } } public string Name { get { return Folder ?? (Marks[0].title == "" ? Ui.Short(Hosts.of(Marks[0].url)) : Marks[0].title); } } }
        readonly Store store; readonly Func<string, string> file; readonly Dictionary<string, Image> icons = new Dictionary<string, Image>(); List<Entry> all = new List<Entry>(); int shown, over = -1, down = -1, dragX, dragAt; bool drag; readonly ToolTip tip = new ToolTip { InitialDelay = 500 };
        public Action<string, string> Open = (u, how) => { }; public Action Edit = () => { }, Off = () => { };
        public MarkBar(Store s, Func<string, string> iconFile) { store = s; file = iconFile; SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true); AccessibleName = "Bookmarks bar"; Fill(); }

        /** Newest last, as people expect of a bar; a folder sits where its oldest bookmark is. */
        public void Fill() {
            var l = new List<Entry>(); List<Item> marks; lock (store.Marks) marks = store.Marks.ToList(); marks.Reverse();
            foreach (Item i in marks) { string f = i.folder == "" ? null : i.folder; Entry e = f == null ? null : l.Find(x => x.Folder == f); if (e == null) l.Add(e = new Entry { Folder = f }); e.Marks.Add(i); }
            all = l; over = down = -1; drag = false; Lay(); Invalidate();
        }
        public void Fresh(string host) { icons.Remove(Hosts.site(host)); Invalidate(); }
        Image Pic(string url) { string k = Hosts.site(Hosts.of(url)); Image i; if (icons.TryGetValue(k, out i)) return i; try { string f = file(k); if (File.Exists(f)) i = Image.FromStream(new MemoryStream(File.ReadAllBytes(f))); } catch (Exception) { i = null; } return icons[k] = i; }
        internal int Count { get { return all.Count; } } internal int Shown { get { return shown; } }

        void Lay() {
            int x = Ui.Dp(8), h = Ui.Dp(28), y = (Height - h) / 2, end = Width - Ui.Dp(8); shown = 0; if (Width < 50) return;
            for (int i = 0; i < all.Count; i++) { int w = all[i].Bare ? Ui.Dp(32) : Math.Min(Ui.Dp(180), TextRenderer.MeasureText(all[i].Name, Ui.Font(13, false), Size.Empty, TextFormatFlags.NoPrefix).Width + Ui.Dp(36)); if (x + w > end - (i < all.Count - 1 ? Ui.Dp(34) : 0)) break; all[i].R = new Rectangle(x, y, w, h); x += w + Ui.Dp(2); shown++; }
        }
        Rectangle More { get { int s = Ui.Dp(28); return shown < all.Count ? new Rectangle(Width - Ui.Dp(8) - s, (Height - s) / 2, s, s) : Rectangle.Empty; } }
        int Hit(Point p) { for (int i = 0; i < shown; i++) if (all[i].R.Contains(p)) return i; return More.Contains(p) ? 9999 : -1; }
        protected override void OnResize(EventArgs e) { base.OnResize(e); Lay(); }
        protected override void OnPaint(PaintEventArgs e) {
            var g = e.Graphics; g.Clear(Ui.CARD); g.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias; g.InterpolationMode = System.Drawing.Drawing2D.InterpolationMode.HighQualityBicubic;
            if (all.Count == 0) Ui.Text(g, "Click the star in the address bar to keep a page here", Ui.Font(13, false), Ui.MUTED, new Rectangle(Ui.Dp(16), 0, Width - Ui.Dp(32), Height), TextFormatFlags.Left);
            for (int i = 0; i < shown; i++) {
                var b = all[i]; var r = b.R; if (drag && i == down) { r.X = dragAt; Ui.Fill(g, Ui.FIELD, r, Ui.Dp(8)); } else if (i == over && !drag) Ui.Fill(g, Ui.HOVER, r, Ui.Dp(8));
                int s = Ui.Dp(16); var ic = new Rectangle(r.X + Ui.Dp(8), r.Y + (r.Height - s) / 2, s, s);
                if (b.Folder != null) Ui.Icon(g, "folder", ic, 18 * Ui.S, Ui.MUTED);
                else { Image p = Pic(b.Marks[0].url); if (p != null) g.DrawImage(p, ic); else { string n = Ui.Short(Hosts.of(b.Marks[0].url)); Ui.Fill(g, Ui.Tile(n), ic, Ui.Dp(4)); if (n != "") Ui.Text(g, n.Substring(0, 1).ToUpperInvariant(), Ui.Font(10, true), Color.White, ic, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPadding); } }
                if (!b.Bare) Ui.Text(g, b.Name, Ui.Font(13, false), Ui.TEXT, new Rectangle(ic.Right + Ui.Dp(5), r.Y, r.Right - ic.Right - Ui.Dp(7), r.Height), TextFormatFlags.Left);
            }
            if (!More.IsEmpty) { if (over == 9999) Ui.Fill(g, Ui.HOVER, More, Ui.Dp(8)); Ui.Text(g, "»", Ui.Font(16, true), Ui.TEXT, More, TextFormatFlags.HorizontalCenter); }
            using (var b = new SolidBrush(Ui.LINE)) g.FillRectangle(b, 0, Height - 1, Width, 1);
        }
        protected override void OnMouseMove(MouseEventArgs e) {
            if (down >= 0 && down < shown && e.Button == MouseButtons.Left && (drag || Math.Abs(e.X - dragX - all[down].R.X) > Ui.Dp(8))) {
                drag = true; dragAt = e.X - dragX; int to = down; for (int i = 0; i < shown; i++) if (i != down && e.X > all[i].R.X && e.X < all[i].R.Right) to = i;
                if (to != down && (to > down ? e.X > all[to].R.Right - all[down].R.Width : e.X < all[to].R.X + all[down].R.Width)) { var x = all[down]; all.RemoveAt(down); all.Insert(to, x); down = to; Lay(); } Invalidate(); return;
            }
            int o = Hit(e.Location); if (o != over) { over = o; Invalidate(); tip.SetToolTip(this, o == 9999 ? "More bookmarks" : o < 0 ? "" : all[o].Folder != null ? all[o].Folder : all[o].Name + "\n" + all[o].Marks[0].url); }
        }
        protected override void OnMouseLeave(EventArgs e) { if (!drag) { over = -1; Invalidate(); } }
        protected override void OnMouseDown(MouseEventArgs e) { down = Hit(e.Location); if (down >= 0 && down < shown) dragX = e.X - all[down].R.X; again = MenuLook.JustClosed("mark" + down); }
        bool again;
        protected override void OnMouseUp(MouseEventArgs e) {
            int i = Hit(e.Location), d = down; down = -1;
            if (drag) { drag = false; Lay(); Invalidate(); store.OrderMarks(all.SelectMany(x => x.Marks).Reverse()); return; }
            if (i != d || again) return;
            if (i == 9999) { var m = MenuLook.New("mark9999"); foreach (var x in all.Skip(shown)) { if (x.Folder == null) Row(m.Items, x.Marks[0]); else { var f = MenuLook.Add(m.Items, "folder", Short(x.Folder), null, null); foreach (Item k in x.Marks) Row(f.DropDownItems, k); ((ToolStripDropDownMenu)f.DropDown).Renderer = new MenuLook(); } } m.Show(this, new Point(More.Right, Height), ToolStripDropDownDirection.BelowLeft); return; }
            if (e.Button == MouseButtons.Right) { Menu(i, e.Location); return; } if (i < 0) return; var b = all[i];
            if (b.Folder != null) { var m = MenuLook.New("mark" + i); foreach (Item k in b.Marks) Row(m.Items, k); m.Show(this, new Point(b.R.X, Height)); return; }
            Open(b.Marks[0].url, e.Button == MouseButtons.Middle || (ModifierKeys & Keys.Control) != 0 ? "back" : "here");
        }
        static string Short(string s) { return s.Length > 48 ? s.Substring(0, 46) + "…" : s; }
        void Row(ToolStripItemCollection to, Item k) { var r = MenuLook.Add(to, "star", Short(k.title == "" ? Ui.Short(Hosts.of(k.url)) : k.title).Replace("&", "&&"), null, () => Open(k.url, (ModifierKeys & Keys.Control) != 0 ? "back" : "here")); Image p = Pic(k.url); if (p != null) r.Image = p; r.ToolTipText = k.url; }
        void Menu(int i, Point at) {
            var m = MenuLook.New(); var b = i < 0 ? null : all[i];
            if (b != null && b.Folder == null) { string u = b.Marks[0].url; MenuLook.Add(m.Items, "plus", "Open in new tab", null, () => Open(u, "back")); MenuLook.Add(m.Items, "split", "Open in split view", null, () => Open(u, "split")); MenuLook.Add(m.Items, "settings", "Edit", null, () => Open(u, "edit")); MenuLook.Add(m.Items, null, b.Bare ? "Show its name" : "Show only the icon", null, () => Open(u, "bare")); MenuLook.Add(m.Items, "bin", "Remove", null, () => Open(u, "remove")); m.Items.Add(new ToolStripSeparator()); }
            else if (b != null) { MenuLook.Add(m.Items, "plus", "Open all " + b.Marks.Count, null, () => { foreach (Item k in b.Marks.Take(20).ToList()) Open(k.url, "back"); }); m.Items.Add(new ToolStripSeparator()); }
            MenuLook.Add(m.Items, "star", "Edit bookmarks", "Ctrl+Shift+O", () => Edit()); MenuLook.Add(m.Items, "hide", "Hide this bar", "Ctrl+Shift+B", () => Off()); m.Show(this, at);
        }
    }

    sealed partial class MainForm {
        MarkBar marks; bool MarksOn { get { return store.On("marksbar", true); } }
        void MakeMarks() {
            marks = new MarkBar(store, IconFile) { Edit = () => Page("bookmarks", true), Off = () => MarksShow(false) }; Controls.Add(marks);
            marks.Open = (u, how) => { MenuLook.CloseOpen(); if (how == "back") Open(u, cur != null && cur.Priv, false); else if (how == "split") SplitWith(new Tab { Url = u, Top = Hosts.of(u), Priv = cur != null && cur.Priv }); else if (how == "remove") Unmark(u); else if (how == "bare" || how == "edit") { Item i = store.Mark(u); if (i == null) return; Item seen = store.Seen(u); string name = seen != null && seen.title != "" ? seen.title : Ui.Short(Hosts.of(u)); if (how == "edit") Pop("Edit bookmark", u, name, new Point(MousePosition.X + Ui.Dp(170), marks.PointToScreen(new Point(0, marks.Height)).Y + Ui.Dp(6))); else store.SetMark(u, u, i.title == "" ? name : "", i.folder); } else if (cur != null && cur.Core != null) { cur.Web.Focus(); Load(cur, u); } };
            store.MarksChanged = () => Later(() => { marks.Fill(); top.Invalidate(); });
        }
        void MarksShow(bool on) { store.Set("marksbar", on); Arrange(); if (on) notice.Visible = false; else Tell("Bookmarks bar hidden. Ctrl+Shift+B brings it back.", "Undo", () => MarksShow(true)); }
    }
}
