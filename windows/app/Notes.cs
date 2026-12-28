using System;
using System.Drawing;
using System.Linq;
using System.Runtime.InteropServices;
using System.Windows.Forms;
using QuietOwl.Core;

namespace QuietOwl {
    /** Quick notes: a side panel that saves as you type, on this PC only. */
    sealed class NotePanel : Panel {
        readonly Store store; readonly TextBox box = new TextBox { Multiline = true, BorderStyle = BorderStyle.None, ScrollBars = ScrollBars.Vertical, AcceptsReturn = true, WordWrap = true, AccessibleName = "Note" }; readonly Flat pick, add, link, bin, close; Note at; bool setting; public Action<string, string, Action> Tell = (s, l, a) => { }; public Func<string> Here = () => null; public Action Shut = () => { };
        public NotePanel(Store s) {
            store = s; DoubleBuffered = true; BackColor = Ui.CARD; Visible = false; Padding = Padding.Empty; Controls.Add(box); box.MaxLength = 200000;
            Controls.Add(pick = new Flat(null, "Quick notes", "Choose a note", List)); Controls.Add(add = new Flat("plus", null, "New note", New)); Controls.Add(link = new Flat("link", null, "Add this page, and the time in the video", () => { string h = Here(); if (h == null) { Tell("Open a page first", null, null); return; } string b = box.Text; box.AppendText((b == "" || b.EndsWith("\n") ? "" : "\r\n") + h + "\r\n"); box.Focus(); })); Controls.Add(bin = new Flat("bin", null, "Delete this note", Drop)); Controls.Add(close = new Flat("close", null, "Close notes (Ctrl+Shift+E)", () => Shut()) { IconSize = 16 });
            box.TextChanged += (x, e) => { if (setting) return; if (at == null) { at = new Note(); store.Notes.Insert(0, at); } at.text = box.Text; at.t = Store.Now; store.Changed("notes"); Head(); };
            box.KeyDown += (x, e) => { if (e.Control && e.KeyCode == Keys.A) { box.SelectAll(); e.SuppressKeyPress = true; } };
            box.HandleCreated += (x, e) => { try { SetWindowTheme(box.Handle, Ui.Light ? "Explorer" : "DarkMode_Explorer", null); } catch (Exception) { /* plain scroll bar */ } };
            Style(); Show_(store.Notes.FirstOrDefault());
        }
        [DllImport("uxtheme.dll", CharSet = CharSet.Unicode)] static extern int SetWindowTheme(IntPtr h, string a, string b);
        public void Style() { BackColor = Ui.CARD; box.BackColor = Ui.CARD; box.ForeColor = Ui.TEXT; box.Font = Ui.Font(15, false); if (box.IsHandleCreated) SetWindowTheme(box.Handle, Ui.Light ? "Explorer" : "DarkMode_Explorer", null); Invalidate(true); PerformLayout(); }
        static string Name(Note n) { string l = (n.text ?? "").Split('\n').Select(x => x.Trim()).FirstOrDefault(x => x != "") ?? "Empty note"; return l.Length > 26 ? l.Substring(0, 25) + "…" : l; }
        void Head() { string n = at == null ? "New note" : Name(at); if (pick.Label != n) { pick.Label = n; PerformLayout(); pick.Invalidate(); } }
        void Show_(Note n) { at = n; setting = true; box.Text = n == null ? "" : n.text; box.SelectionStart = box.TextLength; setting = false; Head(); }
        void New() { Clean(); Show_(null); box.Focus(); }
        void Clean() { store.Notes.RemoveAll(x => string.IsNullOrWhiteSpace(x.text)); store.Changed("notes"); }
        void Drop() { if (at == null) { New(); return; } Note n = at; int i = store.Notes.IndexOf(n); store.Notes.Remove(n); store.Changed("notes"); Show_(store.Notes.FirstOrDefault()); if (!string.IsNullOrWhiteSpace(n.text)) Tell("Note deleted", "Undo", () => { store.Notes.Insert(Math.Max(0, Math.Min(i, store.Notes.Count)), n); store.Changed("notes"); Show_(n); }); }
        void List() { var m = MenuLook.New(); foreach (Note n in store.Notes.OrderByDescending(x => x.t).Take(30)) { Note q = n; MenuLook.Add(m.Items, null, Name(n).Replace("&", "&&"), Store.Date(n.t).ToString("d MMM"), () => Show_(q)).Checked = n == at; } if (m.Items.Count > 0) m.Items.Add(new ToolStripSeparator()); MenuLook.Add(m.Items, "plus", "New note", null, New); m.Show(pick, new Point(0, pick.Height)); }
        public void Go() { box.Focus(); }
        internal string Text_ { get { return box.Text; } set { box.Text = value; } }
        protected override void OnLayout(LayoutEventArgs e) {
            base.OnLayout(e); if (close == null) return; int s = Ui.Dp(32), y = Ui.Dp(8), x = Width - Ui.Dp(8); foreach (var f in new[] { close, bin, link, add }) { x -= s; f.SetBounds(x, y, s, s); x -= Ui.Dp(2); }
            pick.SetBounds(Ui.Dp(8), y, Math.Max(20, Math.Min(pick.Fit(), x - Ui.Dp(12))), s); box.SetBounds(Ui.Dp(20), y + s + Ui.Dp(10), Math.Max(10, Width - Ui.Dp(24)), Math.Max(10, Height - y - s - Ui.Dp(20)));
        }
        protected override void OnPaint(PaintEventArgs e) { base.OnPaint(e); using (var b = new SolidBrush(Ui.LINE)) e.Graphics.FillRectangle(b, 0, 0, 1, Height); }
    }

    sealed partial class MainForm {
        NotePanel notes;
        void Notes_() {
            if (notes == null) { Controls.Add(notes = new NotePanel(store) { Tell = Tell, Shut = Notes_, Here = () => cur == null || cur.Own || !cur.Url.StartsWith("http") ? null : cur.Name + (video.On && !video.Live && video.Pos > 1 ? " at " + Ui.Clock(video.Pos) : "") + "\r\n" + cur.Url }); }
            notes.Visible = !notes.Visible; Arrange(); if (notes.Visible) notes.Go(); else if (cur != null && cur.Web != null) cur.Web.Focus();
        }
    }
}
