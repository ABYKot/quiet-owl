using System;
using System.Collections.Generic;
using System.Drawing;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using QuietOwl.Core;

namespace QuietOwl {
    /** One page. Web is null while a restored tab has not been opened yet. */
    sealed class Tab {
        public const string OWN = "https://quiet.owl/";
        public WebView2 Web; public CoreWebView2 Core { get { return Web == null || Web.IsDisposed ? null : Web.CoreWebView2; } }
        public string Url = OWN + "home", Title = "", Top = "";
        public bool Priv, Loading, Loud, Closed; public Image Icon; public int Blocked, Pops, Moves;
        public readonly HashSet<string> Hosts_ = new HashSet<string>();
        // opening: set when the app itself starts a navigation, so page-made redirects can be told apart
        public bool ByUs, Chain; public string LastMain = "";
        // safe opening, as in the phone app
        public string PlainUrl, Tried = "", Cleaned = ""; public long TriedAt, CleanedAt;
        public string WarnUrl, WarnReal, WarnToken; public int WarnKind;
        public string LinkUrl = ""; public long LinkAt; public int LinkButton;
        public double ResumeAt, ResumeLen; public string Reader;
        public bool Own { get { return Url.StartsWith(OWN); } }
        public bool Off, Low, Drawn, Set; public string Next; public long Seen; public string FocusUrl; public long Noted; public readonly List<CoreWebView2Frame> Frames = new List<CoreWebView2Frame>(); public readonly List<Action<string>> Posts = new List<Action<string>>();
        public string Shown { get { return WarnUrl != null ? WarnUrl : Own ? (Url.StartsWith(OWN + "home") ? "" : "Quiet Owl: " + OwnName) : Url; } }
        public string ShownHost { get { return WarnUrl != null ? Hosts.of(WarnUrl) : Own ? (Url.StartsWith(OWN + "home") ? "" : OwnName) : Url.StartsWith("http") ? Hosts.of(Url) : Url; } }
        string OwnName { get { string p = Url.Substring(OWN.Length).Split('?', '#')[0]; switch (p) { case "home": return Priv ? "New private tab" : "New tab"; case "history": return "History"; case "bookmarks": return "Bookmarks"; case "later": return "Watch later"; case "settings": return "Settings"; case "safety": return "Safety check"; case "support": return "Support us"; case "reader": return "Reader view"; case "focus": return "Focus timer"; case "report": return "Weekly report"; case "update": return "Updates"; default: return "Quiet Owl"; } } }
        public string Name { get { return WarnUrl != null ? "Warning" : Own ? OwnName : Title != "" ? Title : Ui.Short(Hosts.of(Url)); } }
        public bool CanBack { get { return Core != null && Core.CanGoBack; } } public bool CanForward { get { return Core != null && Core.CanGoForward; } }
    }
}
