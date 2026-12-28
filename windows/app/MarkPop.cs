using System;
using System.Drawing;
using System.Linq;
using System.Windows.Forms;
using QuietOwl.Core;

namespace QuietOwl {
    /** The small window under the star: a bookmark's name, whether the bar shows it, and its folder. Closing it any way but Escape keeps what was typed. */
    sealed class MarkPop : Form {
        internal readonly TextBox Name_ = Box("Name"), Folder = Box("Folder"); readonly Flat both, bare, done, bin; readonly string head, page; bool leaving, only; public Action<string, string> Save = (n, f) => { }; public Action Remove = () => { };
        static TextBox Box(string name) { return new TextBox { BorderStyle = BorderStyle.None, AccessibleName = name, BackColor = Ui.FIELD, ForeColor = Ui.TEXT, Font = Ui.Font(14, false), MaxLength = 300 }; }
        static Rectangle NameR { get { return new Rectangle(Ui.Dp(18), Ui.Dp(72), Ui.Dp(304), Ui.Dp(36)); } } static Rectangle FolderR { get { return new Rectangle(Ui.Dp(18), Ui.Dp(210), Ui.Dp(304), Ui.Dp(36)); } }
        /** page: what the page calls itself, offered when a name is wanted again. */
        public MarkPop(string title, string page, Item i, string[] folders) {
            head = title; this.page = page; Text = title; FormBorderStyle = FormBorderStyle.None; ShowInTaskbar = false; StartPosition = FormStartPosition.Manual; AutoScaleMode = AutoScaleMode.None; KeyPreview = true; BackColor = Ui.CARD; ClientSize = new Size(Ui.Dp(340), Ui.Dp(316));
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true);
            Name_.Text = i.title == "" ? page : i.title; Folder.Text = i.folder; Put(Name_, NameR); Put(Folder, FolderR);
            if (folders.Length > 0) { Folder.AutoCompleteCustomSource.AddRange(folders); Folder.AutoCompleteSource = AutoCompleteSource.CustomSource; Folder.AutoCompleteMode = AutoCompleteMode.SuggestAppend; }
            int w = Ui.Dp(148), y = Ui.Dp(144), h = Ui.Dp(34);
            Controls.Add(both = new Flat(null, "Icon and name", "Show the icon and the name on the bookmarks bar", () => { Choose(false); if (Name_.Text.Trim() == "") Name_.Text = this.page; Name_.Focus(); Name_.SelectAll(); })); both.SetBounds(Ui.Dp(18), y, w, h);
            Controls.Add(bare = new Flat(null, "Icon only", "Show only the icon on the bookmarks bar", () => Choose(true))); bare.SetBounds(Ui.Dp(26) + w, y, w, h);
            Controls.Add(bin = new Flat(null, "Remove", "Remove this bookmark", () => { leaving = true; Remove(); Close(); }) { Back = Ui.FIELD }); Controls.Add(done = new Flat(null, "Done", null, Close) { Main = true });
            int b = Ui.Dp(264), dw = done.Fit() + Ui.Dp(12), bw = bin.Fit(); done.SetBounds(ClientSize.Width - Ui.Dp(18) - dw, b, dw, h); bin.SetBounds(done.Left - Ui.Dp(8) - bw, b, bw, h);
            Choose(i.title == ""); Name_.TextChanged += (s, e) => Choose(Name_.Text.Trim() == "");
            KeyDown += (s, e) => { if (e.KeyCode == Keys.Escape) { e.SuppressKeyPress = true; leaving = true; Close(); } else if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; Close(); } };
            Shown += (s, e) => { Name_.Focus(); Name_.SelectAll(); }; Deactivate += (s, e) => { if (!leaving) BeginInvoke((Action)Close); };
            FormClosing += (s, e) => { if (!leaving) { leaving = true; Save(only ? "" : Name_.Text.Trim(), Folder.Text.Trim()); } };
        }
        void Put(TextBox t, Rectangle r) { Controls.Add(t); t.SetBounds(r.X + Ui.Dp(12), r.Y + (r.Height - t.PreferredHeight) / 2, r.Width - Ui.Dp(24), t.PreferredHeight); }
        internal void Choose(bool icon) { only = icon; both.Main = !icon; bare.Main = icon; both.Back = bare.Back = Ui.FIELD; Name_.ForeColor = icon ? Ui.MUTED : Ui.TEXT; both.Invalidate(); bare.Invalidate(); }
        protected override CreateParams CreateParams { get { var p = base.CreateParams; p.ExStyle |= 0x80; p.ClassStyle |= 0x20000; return p; } }      // tool window with a shadow
        protected override void OnPaint(PaintEventArgs e) {
            var g = e.Graphics; g.Clear(Ui.CARD); g.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias; using (var p = new Pen(Ui.LINE)) g.DrawRectangle(p, 0, 0, Width - 1, Height - 1);
            Action<string, int, float, bool, Color> line = (s, y, size, bold, c) => Ui.Text(g, s, Ui.Font(size, bold), c, new Rectangle(Ui.Dp(18), Ui.Dp(y), Width - Ui.Dp(36), Ui.Dp(24)), TextFormatFlags.Left | TextFormatFlags.NoPadding);
            line(head, 14, 16, true, Ui.TEXT); line("Name", 46, 13, false, Ui.MUTED); line("On the bookmarks bar", 118, 13, false, Ui.MUTED); line("Folder (optional)", 184, 13, false, Ui.MUTED);
            Ui.Fill(g, Ui.FIELD, NameR, Ui.Dp(10)); Ui.Fill(g, Ui.FIELD, FolderR, Ui.Dp(10));
        }
    }

    sealed partial class MainForm {
        MarkPop pop; int popShut;
        /** Saves the page at once, as other browsers do, and offers the name and the folder. */
        void Star() {
            if (cur == null || cur.Own || pop != null || Environment.TickCount - popShut < 250) return; string u = cur.Url, name = cur.Name; bool fresh = store.Mark(u) == null;
            if (fresh) store.SetMark(null, u, name, ""); top.Invalidate(); var r = top.StarOnScreen; Pop(fresh ? "Bookmark saved" : "Edit bookmark", u, name, new Point(r.Right, r.Bottom + Ui.Dp(8)));
        }
        void Pop(string head, string u, string name, Point right) {
            Item i = store.Mark(u); if (i == null) return; string[] folders; lock (store.Marks) folders = store.Marks.Select(x => x.folder).Where(x => !string.IsNullOrEmpty(x)).Distinct().ToArray();
            pop = new MarkPop(head, name, i, folders) { Owner = this, TopMost = TopMost }; var a = Screen.FromPoint(right).WorkingArea; pop.Location = new Point(Math.Max(a.X + 4, Math.Min(right.X - pop.Width, a.Right - pop.Width - 4)), Math.Min(right.Y, a.Bottom - pop.Height - 4));
            pop.Save = (n, f) => { if (store.Mark(u) != null) store.SetMark(u, u, n, f); };
            pop.Remove = () => Unmark(u); pop.FormClosed += (s, e) => { pop = null; popShut = Environment.TickCount; top.Invalidate(); }; pop.Show();
        }
        void Unmark(string u) { Item i = store.Mark(u); if (i == null) return; store.Unmark(u); top.Invalidate(); Tell("Bookmark removed", "Undo", () => { store.SetMark(null, i.url, i.title, i.folder); top.Invalidate(); }); }
    }
}
