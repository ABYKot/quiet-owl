using System;
using System.Collections.Generic;
using System.Linq;
using System.Windows.Forms;
using QuietOwl.Core;

namespace QuietOwl {
    /** The focus timer, and the weekly report it appears in. Nothing here leaves the PC. */
    sealed partial class MainForm {
        static readonly string[] BUSY = { "facebook.com", "instagram.com", "x.com", "reddit.com", "tiktok.com" };
        List<string> FocusSites { get { return store.Get("focus.sites") == null ? BUSY.ToList() : store.List("focus.sites"); } }
        long FocusEnd { get { return store.Long("focus.end", 0); } } bool Focusing { get { return FocusEnd > Store.Now; } }
        public string FocusLeft { get { return Focusing ? Ui.Clock((FocusEnd - Store.Now + 999) / 1000) : ""; } }
        bool Resting(string host) { if (!Focusing || host == "") return false; string s = Hosts.site(host), h = host.ToLowerInvariant(); return FocusSites.Any(x => x == s || h == x || h.EndsWith("." + x)); }
        void Rest(Tab t, string u) { t.FocusUrl = u; Nav(t, Tab.OWN + "focus"); }

        void FocusStart(int min) {
            min = Math.Max(1, Math.Min(240, min)); store.Set("focus.start", Store.Now); store.Set("focus.end", Store.Now + min * 60000L); store.Set("focus.min", min);
            foreach (Tab t in tabs.ToArray()) if (!t.Own && t.Core != null && Resting(Hosts.of(t.Url))) { if (IsFloat(t)) Dock(false); Rest(t, t.Url); }
            top.Invalidate(); FocusPages();
        }
        /** Ends the session, on time or early, and counts the minutes that were kept. */
        void FocusStop() {
            long end = FocusEnd, from = store.Long("focus.start", 0); if (end == 0) return; bool done = Store.Now >= end; int min = (int)Math.Round((Math.Min(end, Store.Now) - from) / 60000.0);
            store.Set("focus.end", null); store.Set("focus.start", null); store.Count("f", min); top.Invalidate(); FocusPages();
            if (done) { System.Media.SystemSounds.Asterisk.Play(); Tell("Well done. " + min + (min == 1 ? " minute" : " minutes") + " of focus, and your sites are open again.", "Start another", () => FocusStart(store.Int("focus.min", 25))); }
        }
        void FocusPages() { foreach (Tab t in Live) if (t.Core != null && t.Url.StartsWith(Tab.OWN + "focus")) t.Core.PostWebMessageAsJson(State("focus", t.Priv, null, t)); else if (t.Core != null && !t.Priv && t.Url.StartsWith(Tab.OWN + "home")) t.Core.PostWebMessageAsJson("{\"page\":\"owl\",\"end\":" + (Focusing ? FocusEnd : 0) + "}"); }
        void FocusTick() { if (FocusEnd != 0 && !Focusing) FocusStop(); else if (Focusing) top.Invalidate(); }
        void FocusSite(string typed, bool add) {
            string s = Hosts.site(Hosts.of(Typed(typed ?? "") ?? "")); if (!add) s = typed; if (string.IsNullOrEmpty(s) || add && s.IndexOf('.') < 0) { Tell("Enter a site, such as example.com", null, null); return; }
            var l = FocusSites; l.Remove(s); if (add) l.Add(s); store.SetList("focus.sites", l);
            if (add && Focusing) foreach (Tab t in tabs.ToArray()) if (!t.Own && t.Core != null && Resting(Hosts.of(t.Url))) Rest(t, t.Url);
        }
        /** Once a week, a word that the report is there. */
        void ReportNote() {
            if (!store.On("report", true)) return; long last = store.Long("report.at", 0); if (last == 0) { store.Set("report.at", Store.Now); return; }
            if (Store.Now - last < 7 * 86400000L || store.Week() == 0) return; store.Set("report.at", Store.Now); Tell("Your weekly owl report is ready", "View", () => Page("report", true));
        }
    }
}
