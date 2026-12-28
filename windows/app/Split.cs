using System;
using System.Drawing;
using System.Linq;
using System.Windows.Forms;

namespace QuietOwl {
    /** Split view: two tabs side by side in one window. The pair stays together when another tab is opened. */
    sealed partial class MainForm {
        Tab sa, sb; double splitAt = .5; bool splitDrag; long pickedAt;
        bool Paired { get { return sa != null && (cur == sa || cur == sb); } }
        public bool InSplit(Tab t) { return sa != null && (t == sa || t == sb); }
        Tab Partner { get { return !Paired ? null : cur == sa ? sb : sa; } }
        int Gap { get { return Ui.Dp(8); } } int Cap { get { return Ui.Dp(3); } }

        void MakeSplit() {
            blank.Paint += (s, e) => { if (!Paired || full) return; var r = Pane(cur, blank.ClientRectangle); using (var b = new SolidBrush(Ui.ACCENT)) e.Graphics.FillRectangle(b, r.X, 0, r.Width, Cap); int x = Pane(sa, blank.ClientRectangle).Right + Gap / 2, d = Ui.Dp(4); Ui.Fill(e.Graphics, Ui.MUTED, new RectangleF(x - d / 2f, blank.Height / 2 - Ui.Dp(16), d, Ui.Dp(32)), d / 2f); };
            blank.MouseMove += (s, e) => { blank.Cursor = Paired ? Cursors.SizeWE : Cursors.Default; if (!splitDrag) return; splitAt = Math.Max(.2, Math.Min(.8, e.X / (double)Math.Max(1, blank.Width))); Arrange(); blank.Refresh(); };
            blank.MouseDown += (s, e) => { splitDrag = Paired && e.Button == MouseButtons.Left; if (e.Clicks == 2) { splitAt = .5; Arrange(); blank.Invalidate(); } }; blank.MouseUp += (s, e) => { splitDrag = false; };
        }
        /** Where a tab's page goes inside the page area. */
        Rectangle Pane(Tab t, Rectangle r) { if (full || !Paired || !InSplit(t)) return r; int l = (int)((r.Width - Gap) * splitAt); return t == sa ? new Rectangle(r.X, r.Y + Cap, l, Math.Max(0, r.Height - Cap)) : new Rectangle(r.X + l + Gap, r.Y + Cap, Math.Max(0, r.Width - l - Gap), Math.Max(0, r.Height - Cap)); }

        /** Shows a tab to the right of the one in front. A tab that is not in the list yet is added. */
        void SplitWith(Tab t) {
            Tab a = cur; if (a == null || t == a || env == null) return; if (IsFloat(t)) { Tell("That tab is in the floating window", null, null); return; }
            if (!tabs.Contains(t)) tabs.Insert(tabs.IndexOf(a) + 1, t); Tab old = Partner; sa = a; sb = t; splitAt = .5; if (old != null && old != t && old.Web != null) old.Web.Visible = false; Pick(t);
        }
        void Split() { if (Paired) Unsplit(); else SplitWith(new Tab { Priv = cur != null && cur.Priv }); }
        void Unsplit() { Tab p = Partner; sa = sb = null; if (p != null && p.Web != null) p.Web.Visible = false; Arrange(); blank.Invalidate(); top.Invalidate(); }
        /** A click in the other half makes it the one the address bar speaks about. */
        void Side(Tab t) { if (t == cur || !Paired || !InSplit(t) || Environment.TickCount - pickedAt < 400) return; cur = t; video.Reset(); top.Place(); top.Address(); Titles(); blank.Invalidate(); Remember(); }
        async void ShowPartner() {
            Tab p = Partner; if (p == null) return;
            if (p.Web == null) { string u = p.Url; try { if (await Make(p) == null) return; } catch (Exception) { p.Web = null; Unsplit(); return; } Load(p, Due(p, u)); }
            if (Partner != p || full) return; Arrange(); p.Web.Visible = true; p.Web.BringToFront(); notice.BringToFront(); blank.Invalidate();
        }
    }
}
