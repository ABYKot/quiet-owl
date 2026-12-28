using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Windows.Forms;
using QuietOwl.Core;

namespace QuietOwl {
    /** Page translation by Google Translate, which shows a translated copy of a page. Nothing is sent before the person says yes. */
    sealed partial class MainForm {
        /** The first group is in the menu itself, the rest under "More languages". The order is stored nowhere. */
        internal static readonly string[][] LANGS = new[] {
            "en English", "hi Hindi", "mr Marathi", "gu Gujarati", "ta Tamil", "te Telugu", "kn Kannada", "ml Malayalam", "bn Bengali", "pa Punjabi", "ur Urdu", "es Spanish", "fr French", "de German",
            "af Afrikaans", "ar Arabic", "as Assamese", "bg Bulgarian", "zh-CN Chinese (Simplified)", "zh-TW Chinese (Traditional)", "hr Croatian", "cs Czech", "da Danish", "nl Dutch", "fil Filipino", "fi Finnish", "el Greek", "iw Hebrew", "hu Hungarian", "id Indonesian", "it Italian", "ja Japanese", "ko Korean", "ms Malay", "ne Nepali", "no Norwegian", "or Odia", "fa Persian", "pl Polish", "pt Portuguese", "ro Romanian", "ru Russian", "sa Sanskrit", "sr Serbian", "sd Sindhi", "si Sinhala", "sw Swahili", "sv Swedish", "th Thai", "tr Turkish", "uk Ukrainian", "vi Vietnamese", "zu Zulu"
        }.Select(x => x.Split(new[] { ' ' }, 2)).ToArray();
        const int COMMON = 14; const string GOOG = ".translate.goog";

        static string LangName(string code) { var l = LANGS.FirstOrDefault(x => x[0] == code); return l == null ? "English" : l[1]; }
        /** What the person chose last, else the language Windows is in. */
        string Lang {
            get {
                string s = store.Str("tl", null); if (s != null && LANGS.Any(x => x[0] == s)) return s;
                var c = CultureInfo.CurrentUICulture; string n = c.Name.StartsWith("zh") ? c.Name.Contains("TW") || c.Name.Contains("HK") || c.Name.Contains("Hant") ? "zh-TW" : "zh-CN" : c.TwoLetterISOLanguageName == "he" ? "iw" : c.TwoLetterISOLanguageName == "nb" ? "no" : c.TwoLetterISOLanguageName;
                return LANGS.Any(x => x[0] == n) ? n : "en";
            }
        }
        /** The page behind a translated copy, or null: en-m-site--name-org.translate.goog/a?b=c&_x_tr_sl=auto is en.m.site-name.org/a?b=c. */
        internal static string Original(string url) {
            Uri u; if (url == null || !url.StartsWith("https://") || !Uri.TryCreate(url, UriKind.Absolute, out u) || !u.Host.EndsWith(GOOG)) return null;
            string h = u.Host.Substring(0, u.Host.Length - GOOG.Length), scheme = "https"; var q = new List<string>(); bool marked = false;
            foreach (string p in u.Query.TrimStart('?').Split('&')) { if (p.StartsWith("_x_tr_sch=http") && !p.EndsWith("https")) scheme = "http"; if (p.StartsWith("_x_tr_enc=")) marked = true; else if (p != "" && !p.StartsWith("_x_tr_")) q.Add(p); }
            if (marked && h.Length > 2 && h[1] == '-' && (h[0] == '0' || h[0] == '1')) h = h.Substring(2);
            h = h.Replace("--", "\n").Replace('-', '.').Replace('\n', '-');
            return scheme + "://" + h + u.AbsolutePath + (q.Count == 0 ? "" : "?" + string.Join("&", q)) + u.Fragment;
        }
        public bool Translated { get { return cur != null && !cur.Own && Original(cur.Url) != null; } }

        void TranslateMenu() {
            Tab t = cur; if (t == null || t.Own || !t.Url.StartsWith("http")) { Tell("Open a page first, then choose a language for it", null, null); return; }
            string from = Original(t.Url), last = Lang; var m = MenuLook.New("translate");
            if (from != null) { MenuLook.Add(m.Items, "back", "Show the original page", null, () => Load(t, from)); m.Items.Add(new ToolStripSeparator()); }
            var head = MenuLook.Add(m.Items, "translate", from != null ? "Change the language" : "Translate this page to", null, null); head.Enabled = false; head.Font = Ui.Font(14, true);
            MenuLook.Add(m.Items, null, LangName(last), null, () => TranslateTo(last)).Font = Ui.Font(13.5f, true);
            m.Items.Add(new ToolStripSeparator());
            foreach (var x in LANGS.Take(COMMON)) if (x[0] != last) { string code = x[0]; MenuLook.Add(m.Items, null, x[1], null, () => TranslateTo(code)); }
            var more = MenuLook.Add(m.Items, null, "More languages", null, null); foreach (var x in LANGS.Skip(COMMON)) if (x[0] != last) { string code = x[0]; MenuLook.Add(more.DropDownItems, null, x[1], null, () => TranslateTo(code)); }
            ((ToolStripDropDownMenu)more.DropDown).Renderer = new MenuLook(); more.DropDown.MaximumSize = new System.Drawing.Size(0, Ui.Dp(520));
            var r = top.TranslateOnScreen; m.Show(new System.Drawing.Point(r.X, r.Bottom + Ui.Dp(4)));
        }
        void TranslateTo(string code) {
            Tab t = cur; if (t == null || t.Own) return; string u = Original(t.Url) ?? t.Url;
            if (!u.StartsWith("http") || Hosts.local(Hosts.of(u))) { Tell("Only pages on the internet can be translated", null, null); return; }
            if (t.Priv || !store.On("tlok", false)) {
                if (MessageBox.Show(this, "This page's address is sent to Google Translate, which shows a translated copy. Pages that need you to sign in will not work." + (t.Priv ? "\n\nGoogle will see this address even though the tab is private." : ""), "Translate with Google?", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
                if (!t.Priv) store.Set("tlok", true);
            }
            if (!t.Priv) store.Set("tl", code); Log("translate to " + code);
            Load(t, "https://translate.google.com/translate?sl=auto&tl=" + code + "&u=" + Uri.EscapeDataString(u));
        }

        // ------------------------------------------------------------ text size

        /** Page and text size in percent, for every tab. A tab's own zoom is on top until the page size is changed here. */
        int TextSize { get { return Math.Max(50, Math.Min(200, store.Int("textsize", 100))); } }
        void Resize_(int percent) { store.Set("textsize", Math.Max(50, Math.Min(200, percent))); foreach (Tab t in tabs) if (t.Core != null) t.Web.ZoomFactor = TextSize / 100.0; if (spare != null && spare.Core != null) spare.Web.ZoomFactor = TextSize / 100.0; }
    }
}
