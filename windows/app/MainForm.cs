using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using QuietOwl.Core;

namespace QuietOwl {
    /** The browser window. */
    sealed partial class MainForm : Form, TopBar.IHost {
        public const string VERSION = "1.6"; internal string EngineArgs = "";
        public readonly Store store; public readonly Guard guard; readonly string data;
        readonly TopBar top; VideoStrip strip; OverVideo overlay; readonly VideoState video = new VideoState(); readonly Notice notice = new Notice(); readonly Suggest suggest = new Suggest(); readonly Panel blank = new Panel();
        readonly List<Tab> tabs = new List<Tab>(); readonly List<string> closed = new List<string>(); Tab cur; CoreWebView2Environment env; string script; Task ready;
        readonly Timer tick = new Timer { Interval = 250 }; readonly bool fake;      // fake: draw the window without a browser engine, for checking its look
        bool full, wasMax; Rectangle before; internal Action<string> Log = s => { };

        public MainForm(Store s, string dataDir, bool noEngine) {
            store = s; data = dataDir; fake = noEngine; guard = new Guard(dataDir, s); pics = new Pictures(s, dataDir); WallMood();
            Ui.Theme(s);
            AutoScaleMode = AutoScaleMode.None; Text = "Quiet Owl"; BackColor = Ui.CARD; KeyPreview = true; MinimumSize = new Size(480, 360); StartPosition = FormStartPosition.Manual;
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch (Exception) { /* default icon */ }
            Rectangle a = Screen.PrimaryScreen.WorkingArea; string[] b = store.Str("window", "").Split(',');
            Bounds = new Rectangle(a.X + a.Width / 12, a.Y + a.Height / 16, a.Width * 10 / 12, a.Height * 14 / 16);
            if (b.Length == 5) { var r = new Rectangle(int.Parse(b[0]), int.Parse(b[1]), int.Parse(b[2]), int.Parse(b[3])); if (r.Width > 300 && r.Height > 200 && Screen.AllScreens.Any(x => x.WorkingArea.IntersectsWith(r))) Bounds = r; if (b[4] == "1") WindowState = FormWindowState.Maximized; }
            top = new TopBar(this);
            Controls.Add(top); Controls.Add(notice); Controls.Add(blank);
            blank.BackColor = Ui.CARD;
            suggest.Open = u => { Go(u); };
            video.Refused = () => Tell("This player refuses skipping", null, null);
            MakeStrip(); MakeMarks(); MakeSplit(); upd = new Updater(s);
            tick.Tick += (x, e) => { var w = System.Diagnostics.Stopwatch.StartNew(); Tick(); Timed("clock tick", w); }; tick.Start();
            Application.ApplicationExit += (x, e) => store.Flush();
        }
        void MakeStrip() { if (strip != null) { Controls.Remove(strip); strip.Dispose(); } strip = new VideoStrip(video, false) { Visible = false, Sleep = SleepMenu, Hide_ = () => { if (cur != null) { store.Set("skip:" + Hosts.site(cur.Top), 2); Tell("Video controls are hidden on this site. The menu brings them back.", null, null); } } }; Controls.Add(strip); }

        // ------------------------------------------------------------ starting

        protected override void OnLoad(EventArgs e) {
            base.OnLoad(e);
            Ui.S = Dots / 96f; Frame(); PerformLayout();
            Start_(Environment.GetCommandLineArgs().Skip(1).Where(x => !x.StartsWith("-")).ToArray());
        }
        async void Start_(string[] open) {
            if (fake) { guard.Load(); return; }
            var w0 = Stopwatch.StartNew(); Timed("before", w0); ready = Task.Run(() => { guard.Load(); Timed("lists", w0); });
            Task<CoreWebView2Environment> make = null;
            try {
                var o = new CoreWebView2EnvironmentOptions { AdditionalBrowserArguments = "--disable-features=msEdgeSidebarV2,msHubApps" + EngineArgs };
                make = CoreWebView2Environment.CreateAsync(null, Path.Combine(store.Dir, "Engine"), o);
                env = await make; Timed("engine", w0);
            } catch (Exception x) { NoEngine(x); return; }
            // the first page is prepared while the lists are still being read; Make waits for them before any site may load
            var urls = open.Select(Typed).Where(x => x != null).ToList();
            bool again = store.On("reopen", false); store.Set("reopen", null); var old = store.On("restore", true) || again ? store.List("tabs") : new List<string>(); int at = store.Int("tab", 0);
            foreach (string s in old) { string[] p = s.Split(new[] { '\t' }, 2); if (p[0].StartsWith("http")) tabs.Add(new Tab { Url = p[0], Title = p.Length > 1 ? p[1] : "", Top = Hosts.of(p[0]) }); }
            foreach (string u in urls) tabs.Add(new Tab { Url = u, Top = Hosts.of(u) });
            if (tabs.Count == 0) tabs.Add(new Tab());
            Pick(urls.Count > 0 ? tabs.Last() : tabs[Math.Min(tabs.Count - 1, Math.Max(0, at))]);
            await ready; if (IsDisposed) return;
            if (guard.Engine == null) { MessageBox.Show(this, "The filter lists could not be loaded.\n\n" + guard.Problem + "\n\nInstall Quiet Owl again to repair it.", "Quiet Owl"); Close(); return; }
            var up = guard.Update(false);
            UpdateLoop(); Warm(2500); Started();
        }
        internal Action Started = () => { };
        void NoEngine(Exception x) {
            if (x is WebView2RuntimeNotFoundException) {
                if (MessageBox.Show(this, "Quiet Owl needs Microsoft Edge WebView2, which is missing on this PC. It is free and comes from Microsoft.\n\nOpen the download page?", "Quiet Owl", MessageBoxButtons.YesNo) == DialogResult.Yes) Process.Start("https://go.microsoft.com/fwlink/p/?LinkId=2124703");
            } else MessageBox.Show(this, "The browser engine could not start.\n\n" + x.Message, "Quiet Owl");
            Close();
        }
        /** Another copy of the app was started with an address. */
        public void OpenFromOutside(string u) { Front(); u = u == "" ? null : Typed(u); if (env != null) { if (u != null) Open(u, false, true); else NewTab(false); } }

        async Task<WebView2> Make(Tab t) {
            var w = new WebView2 { Visible = false, DefaultBackgroundColor = Ui.CARD, AllowExternalDrop = true };
            t.Web = w;
            Controls.Add(w); PerformLayout();
            var o = env.CreateCoreWebView2ControllerOptions();
            o.ProfileName = t.Priv ? "Private" : "Default"; o.IsInPrivateModeEnabled = t.Priv;
            await w.EnsureCoreWebView2Async(env, o);
            w.ZoomFactor = TextSize / 100.0; await ready; if (guard.Engine != null && script == null) script = guard.Script();
            if (t.Closed || guard.Engine == null) { if (!w.IsDisposed) w.Dispose(); return null; }
            var c = w.CoreWebView2;
            var s = c.Settings;
            s.IsPasswordAutosaveEnabled = !t.Priv && store.On("passwords", true); s.IsGeneralAutofillEnabled = !t.Priv; s.AreBrowserAcceleratorKeysEnabled = true; s.IsStatusBarEnabled = true; s.AreDevToolsEnabled = true;
            s.IsReputationCheckingRequired = store.On("smartscreen", true);
            c.Profile.PreferredTrackingPreventionLevel = guard.Finger == 2 ? CoreWebView2TrackingPreventionLevel.Strict : CoreWebView2TrackingPreventionLevel.Balanced;
            c.Profile.PreferredColorScheme = Ui.Light ? CoreWebView2PreferredColorScheme.Light : CoreWebView2PreferredColorScheme.Dark;
            c.AddHostObjectToScript(guard.Obj, RulesFor(t));
#if SELFTEST
            if (!SpeedOff("script"))
#endif
            await c.AddScriptToExecuteOnDocumentCreatedAsync(script);
#if SELFTEST
            if (SpeedOff("filter")) c.AddWebResourceRequestedFilter(Tab.OWN + "*", CoreWebView2WebResourceContext.All, CoreWebView2WebResourceRequestSourceKinds.All); else
#endif
            c.AddWebResourceRequestedFilter("*", CoreWebView2WebResourceContext.All, CoreWebView2WebResourceRequestSourceKinds.All);
#if SELFTEST
            c.WebResourceRequested += (x, e) => Clock_.Time("requests", () => { Request(t, e); return 0; });
#else
            c.WebResourceRequested += (x, e) => Request(t, e);
#endif
            c.NavigationStarting += (x, e) => NavStart(t, e);
            c.FrameNavigationStarting += (x, e) => { string h = Hosts.of(e.Uri); if (e.Uri.StartsWith(Tab.OWN) || guard.Engine.threat(h)) { e.Cancel = true; Hit(t); } };
            c.NavigationCompleted += (x, e) => NavDone(t, e);
            c.SourceChanged += (x, e) => Source(t);
            c.HistoryChanged += (x, e) => { if (t == cur) top.Invalidate(); };
            c.DocumentTitleChanged += (x, e) => { t.Title = c.DocumentTitle ?? ""; if (!t.Priv && !t.Own && t.WarnUrl == null) store.Visit(c.Source, t.Title); Titles(); };
            c.FaviconChanged += async (x, e) => { try { using (var f = await c.GetFaviconAsync(CoreWebView2FaviconImageFormat.Png)) { if (f == null || f.Length == 0) { t.Icon = null; } else { byte[] b = Engine.bytes(f); t.Icon = Image.FromStream(new MemoryStream(b)); if (!t.Priv && !t.Own && store.On("history", true) && !Sharp(t.Top)) { File.WriteAllBytes(IconFile(t.Top), b); marks.Fresh(t.Top); } } } } catch (Exception) { t.Icon = null; } top.Invalidate(); };
            c.IsDocumentPlayingAudioChanged += (x, e) => { t.Loud = c.IsDocumentPlayingAudio; top.Invalidate(); };
            c.WebMessageReceived += (x, e) => { string json = e.WebMessageAsJson; if (t.Own && e.Source.StartsWith(Tab.OWN)) { PageAsks(t, json); return; } Heard(t, json, m => c.PostWebMessageAsJson(m)); };
            c.FrameCreated += (x, e) => Frame_(t, e.Frame);
            c.NewWindowRequested += (x, e) => Popup(t, e);
            c.DownloadStarting += (x, e) => Download(t, e);
            c.ServerCertificateErrorDetected += (x, e) => { e.Action = CoreWebView2ServerCertificateErrorAction.Cancel; };
            c.LaunchingExternalUriScheme += (x, e) => External(e);
            c.ContainsFullScreenElementChanged += (x, e) => { if (IsFloat(t)) flo.PageFull(c.ContainsFullScreenElement); else if (t == cur) Full(c.ContainsFullScreenElement); else if (InSplit(t) && Paired && c.ContainsFullScreenElement) { pickedAt = 0; Side(t); Full(true); } };
            c.WindowCloseRequested += (x, e) => Later(() => Close(t));
            c.ContextMenuRequested += (x, e) => RightClick(t, e);
            c.ProcessFailed += (x, e) => { if (e.ProcessFailedKind == CoreWebView2ProcessFailedKind.RenderProcessExited || e.ProcessFailedKind == CoreWebView2ProcessFailedKind.RenderProcessUnresponsive) Tell("The page stopped working", "Reload", () => { if (t.Core != null) t.Core.Reload(); }); };
            w.KeyDown += (x, e) => { if (IsFloat(t) ? flo.Key(e.KeyData) : Shortcut(e.KeyData)) e.Handled = true; };
            w.GotFocus += (x, e) => { HideSuggest(); MenuLook.CloseOpen(); Side(t); };
            t.Set = true; return w;
        }
#if SELFTEST
        Rules RulesFor(Tab t) { return new Rules((u, h) => Clock_.Time("page rules", () => guard.Config(u, h, t.Top)), (h, k) => Clock_.Time("hiding", () => guard.Engine.cssForTokens(h.ToLowerInvariant(), new QuietOwl.Core.J.JList<string>(k.Split(' '))))); }
#else
        Rules RulesFor(Tab t) { return new Rules((u, h) => guard.Config(u, h, t.Top), (h, k) => guard.Engine.cssForTokens(h.ToLowerInvariant(), new QuietOwl.Core.J.JList<string>(k.Split(' ')))); }
#endif
        void Frame_(Tab t, CoreWebView2Frame f) {
            try {
                f.AddHostObjectToScript(guard.Obj, RulesFor(t), new[] { "*" });
                Action<string> post = m => { try { if (f.IsDestroyed() == 0) f.PostWebMessageAsJson(m); } catch (Exception) { /* the frame has gone */ } };
                t.Posts.Add(post); t.Frames.Add(f); f.Destroyed += (x, e) => { t.Posts.Remove(post); t.Frames.Remove(f); };
                f.WebMessageReceived += (x, e) => Heard(t, e.WebMessageAsJson, post);
                f.FrameCreated += (x, e) => Frame_(t, e.Frame);
            } catch (Exception) { /* an older engine without this: rules then arrive by message */ }
        }
        internal static Action<string> Note_ = x => { }; [Conditional("SELFTEST")] internal static void Trace(string s) { Note_(s); }
        [Conditional("SELFTEST")] internal static void Timed(string what, Stopwatch w) {
#if SELFTEST
            Clock_.Add(what, w.Elapsed.TotalMilliseconds);
#endif
        }
        void Later(Action a) { if (IsHandleCreated && !IsDisposed) BeginInvoke(a); }
        public string IconFile(string host) { string d = Path.Combine(store.Dir, "icons"); Directory.CreateDirectory(d); return Path.Combine(d, Regex.Replace(Hosts.site(host), "[^a-z0-9.-]", "_") + ".png"); }

        // ------------------------------------------------------------ tabs

        public IList<Tab> Tabs { get { return tabs; } } public Tab Current { get { return cur; } } public bool Maximized { get { return WindowState == FormWindowState.Maximized; } } public bool Active { get { return active; } }
        public bool Marked { get { return cur != null && !cur.Own && store.Mark(cur.Url) != null; } }
        public async void Pick(Tab t) {
            if (t == null) return; if (IsFloat(t)) { Dock(true); return; } pickedAt = Environment.TickCount;
            if (t != cur) { video.Reset(); if (full) Full(false); }
            Tab old = cur; cur = t; HideSuggest();
            top.Place(); top.Address(); Titles();
            if (fake) { PerformLayout(); return; }
            if (t.Web == null) {
                string u = t.Url;
                try { var w = await Make(t); if (w == null) return; } catch (Exception x) { Tell("This tab could not open: " + x.Message, null, null); return; }
                Load(t, Due(t, u));
            }
            if (cur != t || t.Web == null) return;
            Arrange(); t.Web.Visible = true; t.Web.BringToFront(); notice.BringToFront(); ShowPartner(); blank.Invalidate();
            foreach (Tab o in tabs) if (o != t && o != Partner && !IsFloat(o) && o.Web != null) o.Web.Visible = false;
            if (!top.Box.Focused && !t.Own) t.Web.Focus();
            else if (t.Url == Tab.OWN + "home" && t.WarnUrl == null) { top.Box.Visible = true; top.Box.Focus(); }
            if (old != null) old.Seen = Store.Now; Awake(t); if (Partner != null && Partner.Core != null) Awake(Partner);
            Remember();
        }
        public void NewTab(bool priv) { var t = (priv ? null : TakeSpare()) ?? new Tab { Priv = priv }; tabs.Insert(cur == null ? tabs.Count : tabs.Count, t); Pick(t); }
        /** Opens an address in a new tab next to this one. */
        public Tab Open(string u, bool priv, bool front) { var t = new Tab { Priv = priv, Url = u, Top = Hosts.of(u) }; tabs.Insert(cur == null ? tabs.Count : tabs.IndexOf(cur) + 1, t); if (front) Pick(t); else { top.Invalidate(); Quietly(t); } return t; }
        /** What to open first: an address asked for while the tab was being prepared, or its own. */
        static string Due(Tab t, string u) { u = t.Next ?? u; t.Next = null; return u; }
        async void Quietly(Tab t) { string u = t.Url; try { if (await Make(t) != null) Load(t, Due(t, u)); } catch (Exception) { t.Web = null; } }
        public async void Close(Tab t) {
            int i = tabs.IndexOf(t); if (i < 0) return;
            if (IsFloat(t)) { var f = flo; flo = null; sleepFloat = false; f.Dispose(); } if (InSplit(t)) { Tab p = t == sa ? sb : sa; bool both = Paired; sa = sb = null; if (both && t == cur) { cur = p; i = tabs.IndexOf(p); } }
            bool front = t == cur || i != tabs.IndexOf(t); t.Closed = true; tabs.Remove(t);
            if (!t.Priv && !t.Own) { closed.Add(t.Url); if (closed.Count > 20) closed.RemoveAt(0); }
            if (tabs.Count == 0) { Close(); return; }
            if (front) { Tab next = cur != t && tabs.Contains(cur) ? cur : tabs.Skip(Math.Min(i, tabs.Count - 1)).Concat(Enumerable.Reverse(tabs)).FirstOrDefault(x => !IsFloat(x)); if (next == null) tabs.Add(next = new Tab()); cur = null; Pick(next); } else { Arrange(); top.Invalidate(); }
            Remember();
            if (t.Core != null && !t.Priv && store.On("forget", false)) try { await Forget(t); } catch (Exception) { /* the page is going away */ }
            if (t.Web != null) { Controls.Remove(t.Web); t.Web.Dispose(); }
        }
        /** Clears cookies and stored data of the sites opened in a tab, unless they are kept or open elsewhere. */
        async Task Forget(Tab t) {
            var open = new HashSet<string>(tabs.Where(x => !x.Priv).SelectMany(x => x.Hosts_.Concat(new[] { Hosts.of(x.Url) })).Select(x => Hosts.site(x)));
            t.Core.Navigate("about:blank");
            foreach (string h in t.Hosts_.ToList()) {
                string s = Hosts.site(h); if (h == "" || h == "quiet.owl" || open.Contains(s) || store.Keeps(h)) continue;
                foreach (string o in new[] { h, s, "www." + s }.Distinct()) foreach (string p in new[] { "https://", "http://" }) {
                    foreach (var k in await t.Core.CookieManager.GetCookiesAsync(p + o + "/")) t.Core.CookieManager.DeleteCookie(k);
                    await t.Core.CallDevToolsProtocolMethodAsync("Storage.clearDataForOrigin", store.Json(new { origin = p + o, storageTypes = "all" }));
                }
            }
        }
        public void Moved(Tab t, int to) { tabs.Remove(t); tabs.Insert(Math.Max(0, Math.Min(tabs.Count, to)), t); Remember(); }
        void Remember() {
            var l = tabs.Where(x => !x.Priv && x.Url.StartsWith("http") && !x.Own).ToList();
            store.SetList("tabs", store.On("restore", true) || store.On("reopen", false) ? l.Select(x => x.Url + "\t" + x.Title.Replace('\t', ' ')) : new string[0]); store.Set("tab", Math.Max(0, l.IndexOf(cur)));
        }
        public void TabMenu(Tab t, Point at) {
            var m = MenuLook.New();
            MenuLook.Add(m.Items, "plus", "New tab", "Ctrl+T", () => NewTab(false));
            MenuLook.Add(m.Items, "reload", "Reload", "Ctrl+R", () => { if (t.Core != null) t.Core.Reload(); });
            if (!t.Own) MenuLook.Add(m.Items, "copy", "Duplicate", null, () => Open(t.Url, t.Priv, true));
            if (InSplit(t)) MenuLook.Add(m.Items, "split", "End split view", "Ctrl+Shift+D", () => { if (!Paired) Pick(t); Unsplit(); }); else if (t != cur) MenuLook.Add(m.Items, "split", "Show beside this page", null, () => SplitWith(t));
            if (t.Core != null) MenuLook.Add(m.Items, null, t.Core.IsMuted ? "Unmute tab" : "Mute tab", null, () => t.Core.IsMuted = !t.Core.IsMuted);
            m.Items.Add(new ToolStripSeparator());
            MenuLook.Add(m.Items, "close", "Close tab", "Ctrl+W", () => Close(t));
            MenuLook.Add(m.Items, null, "Close other tabs", null, () => { foreach (Tab x in tabs.ToArray()) if (x != t) Close(x); });
            if (closed.Count > 0) MenuLook.Add(m.Items, null, "Reopen closed tab", "Ctrl+Shift+T", Reopen);
            m.Show(at);
        }
        void Reopen() { if (closed.Count == 0) return; string u = closed.Last(); closed.RemoveAt(closed.Count - 1); Open(u, false, true); }
        void Titles() { Text = cur == null ? "Quiet Owl" : cur.Name + (cur.Priv ? " (Private)" : "") + " - Quiet Owl"; top.Invalidate(); }

        // ------------------------------------------------------------ address bar

        public static readonly string[][] SEARCH = { new[] { "DuckDuckGo", "https://duckduckgo.com/?q=" }, new[] { "Google", "https://www.google.com/search?q=" }, new[] { "Bing", "https://www.bing.com/search?q=" }, new[] { "Brave Search", "https://search.brave.com/search?q=" } };
        string SearchUrl(string q) { return SEARCH[Math.Max(0, Math.Min(SEARCH.Length - 1, store.Int("search", 0)))][1] + Uri.EscapeDataString(q); }
        /** An address for what was typed, or null when it reads like a search. */
        public static string Typed(string s) {
            s = s.Trim();
            if (Regex.IsMatch(s, @"^https?://\S+$", RegexOptions.IgnoreCase)) return s;
            if (Regex.IsMatch(s, @"^(localhost|\d{1,3}(\.\d{1,3}){3})(:\d+)?(/\S*)?$", RegexOptions.IgnoreCase)) return "http://" + s;
            if (Regex.IsMatch(s, @"^[^\s/@]+\.[a-zA-Z]{2,}(:\d+)?([/?#]\S*)?$")) return "https://" + s;
            return File.Exists(s) && Regex.IsMatch(s, @"\.(html?|pdf|svg|png|jpe?g|gif|webp|mp4|webm|txt)$", RegexOptions.IgnoreCase) ? new Uri(Path.GetFullPath(s)).AbsoluteUri : null;
        }
        public void Go(string s) {
            HideSuggest(); s = s.Trim(); if (s == "" || cur == null || env == null) return;
            string u = Typed(s); Tab t = cur; bool bare = u != null && u.StartsWith("https://") && !s.StartsWith("http", StringComparison.OrdinalIgnoreCase);
            u = u ?? SearchUrl(s);
            if (t.Core == null) return;
            top.SetText(Ui.Short(Hosts.of(u))); t.Web.Focus();
            Load(t, u);
            if (bare && Plain("http" + u.Substring(5)) && !guard.Engine.threat(Hosts.of(u))) Fallback(t, "http" + u.Substring(5));
        }
        public void Typing(string s) {
            if (s == null || s.Trim() == "") { HideSuggest(); return; }
            s = s.Trim(); string u = Typed(s); var l = new List<string[]>();
            l.Add(u != null ? new[] { "forward", s, "Open this address", u } : new[] { "search", s, "Search with " + SEARCH[Math.Max(0, Math.Min(3, store.Int("search", 0)))][0], SearchUrl(s) });
            foreach (Item i in store.Find(s, 6)) l.Add(new[] { store.Mark(i.url) != null ? "star" : "clock", i.title == "" ? Hosts.of(i.url) : i.title, Regex.Replace(i.url, "^https?://(www\\.)?", ""), i.url });
            suggest.Fill(l, top.RectangleToScreen(top.Pill)); if (!suggest.Visible) suggest.Show(this);
        }
        void HideSuggest() { if (suggest.Visible) suggest.Hide(); }
        public void Key(Keys k) { if (!suggest.Visible) return; string u = suggest.Move(k == Keys.Down ? 1 : -1); if (u != null) top.SetText(u); }

        // ------------------------------------------------------------ doing things

        public void Do(string w) {
            Tab t = cur; var c = t == null ? null : t.Core;
            switch (w) {
                case "cap0": WindowState = FormWindowState.Minimized; break; case "cap2": Close(); break;
                case "back": if (c != null && c.CanGoBack) c.GoBack(); break; case "forward": if (c != null && c.CanGoForward) c.GoForward(); break;
                case "reload": if (c == null) break; if (t.Loading) c.Stop(); else if (t.WarnUrl != null) Load(t, t.WarnUrl); else c.Reload(); break;
                case "home": Page("home", false); break; case "float": Float_(); break; case "translate": TranslateMenu(); break; case "timer": Page("focus", true); break; case "later": Page("later", true); break;
                case "download": if (c != null) { if (c.IsDefaultDownloadDialogOpen) c.CloseDefaultDownloadDialog(); else c.OpenDefaultDownloadDialog(); } break;
                case "star": Star(); break; case "shield": ShieldMenu(); break; case "more": MainMenu(); break; case "focus": if (t != null && t.Web != null) t.Web.Focus(); break;
            }
        }
        /** Opens one of the app's own pages, here or in a tab that already shows it. */
        void Page(string p, bool own) {
            string u = Tab.OWN + p; Tab have = tabs.FirstOrDefault(x => x.Url.StartsWith(u)); if (own && have != null) { Pick(have); return; }
            if (cur != null && cur.Core != null && (!own || cur.Own)) { Nav(cur, u); return; }
            Tab t = new Tab { Url = u, Priv = false }; tabs.Insert(cur == null ? tabs.Count : tabs.IndexOf(cur) + 1, t); Pick(t);
        }
        void AddLater(string u, string title) {
            if (!u.StartsWith("http")) return; u = Tidy(u); bool here = cur != null && u == cur.Url && video.On && !video.Live;
            store.AddLater(u, string.IsNullOrEmpty(title) ? Ui.Short(Hosts.of(u)) : title, here ? video.Pos : 0, here ? video.End : 0); Tell("Added to Watch later", "View", () => Page("later", true));
        }
        string Tidy(string u) { return store.On("links", true) ? guard.Engine.links.clean(u) : u; }
        void Tell(string s, string label, Action a) { Log("tell: " + s); notice.Tell(s, label, a); Arrange(); notice.BringToFront(); }

        void ShieldMenu() {
            Tab t = cur; if (t == null || t.Own) return; string h = t.Top; var m = MenuLook.New("shield"); bool off = guard.Engine.isOff(h);
            var head = MenuLook.Add(m.Items, "shield", (off ? "Protection is off for " : "Protection is on for ") + Ui.Short(h), null, null); head.Enabled = false; head.Font = Ui.Font(14, true);
            if (h.EndsWith("sudoku-arena.net") && off) MenuLook.Add(m.Items, null, "Made by us. Ads here pay for extra hints.", null, null).Enabled = false;
            if (!off) { MenuLook.Add(m.Items, null, t.Blocked + " blocked on this page", null, null).Enabled = false; if (t.Pops + t.Moves > 0) MenuLook.Add(m.Items, null, t.Pops + " pop-ups and " + t.Moves + " forced redirects", null, null).Enabled = false; }
            if (t.Url.StartsWith("http://") && !Hosts.local(h)) { var w = MenuLook.Add(m.Items, "alert", "Not encrypted. Do not enter passwords here.", null, null); w.Tag = "warn"; }
            m.Items.Add(new ToolStripSeparator());
            MenuLook.Add(m.Items, null, off ? "Turn protection on" : "Turn protection off for this site", null, () => { store.Change("off", off ? guard.Engine.isOff(h) && store.List("off").Contains(Hosts.site(h)) ? Hosts.site(h) : h : h, !off); if (off) foreach (string x in store.List("off")) if (h == x || h.EndsWith("." + x)) store.Change("off", x, false); guard.Apply(); if (t.Core != null) t.Core.Reload(); });
            if (!off) MenuLook.Add(m.Items, "hide", "Hide an ad", null, StartPick);
            if (store.On("forget", false) && !t.Priv) { bool home = store.Keeps(h) && !store.List("keep").Contains(Hosts.site(h)); var k = MenuLook.Add(m.Items, null, home ? "Stays signed in (a home page site)" : "Stay signed in here", null, () => { if (!home) store.Change("keep", Hosts.site(h), !store.List("keep").Contains(Hosts.site(h))); }); k.Checked = store.Keeps(h); k.Enabled = !home; }
            MenuLook.Add(m.Items, "flag", "Report an ad that got through", null, () => Mail("Ad got through on " + h, "Site: " + h + "\r\nWhat the ad looked like and where it was:\r\n\r\n\r\nQuiet Owl for Windows " + VERSION));
            var r = top.ShieldOnScreen; m.Show(new Point(r.X, r.Bottom + Ui.Dp(6)));
        }
        public const string MAIL = "ayk.dev.arena@gmail.com";
        public void Mail(string subject, string body) { try { Process.Start("mailto:" + MAIL + "?subject=" + Uri.EscapeDataString(subject) + "&body=" + Uri.EscapeDataString(body)); } catch (Exception) { Clipboard.SetText(MAIL); Tell("No email app found. The address is copied.", null, null); } }
        void StartPick() { if (cur == null || cur.Core == null) return; string m = store.Json(new { k = guard.Key, pick = true }); cur.Core.PostWebMessageAsJson(m); foreach (var f in cur.Posts.ToArray()) f(m); Tell("Click the ad you want to hide", "Cancel", () => cur.Core.PostWebMessageAsJson(store.Json(new { k = guard.Key, pick = false }))); }

        void MainMenu() {
            Tab t = cur; var c = t == null ? null : t.Core; bool on = c != null && !t.Own; var m = MenuLook.New("more");
            if (upd.Ready) { MenuLook.Add(m.Items, "download", "Update to " + upd.Version, null, () => Page("update", true)); m.Items.Add(new ToolStripSeparator()); }
            MenuLook.Add(m.Items, "plus", "New tab", "Ctrl+T", () => NewTab(false));
            MenuLook.Add(m.Items, "private", "New private tab", "Ctrl+Shift+N", () => NewTab(true));
            m.Items.Add(new ToolStripSeparator());
            MenuLook.Add(m.Items, "later", "Watch later", null, () => Page("later", true)); MenuLook.Add(m.Items, "star", "Bookmarks", "Ctrl+Shift+O", () => Page("bookmarks", true)); MenuLook.Add(m.Items, "clock", "History", "Ctrl+H", () => Page("history", true)); MenuLook.Add(m.Items, "download", "Downloads", "Ctrl+J", () => Do("download"));
            MenuLook.Add(m.Items, null, "Show bookmarks bar", "Ctrl+Shift+B", () => MarksShow(!MarksOn)).Checked = MarksOn;
            m.Items.Add(new ToolStripSeparator());
            if (on || flo != null) MenuLook.Add(m.Items, "float", flo != null ? "Bring floating window back" : "Float this video or site", "Ctrl+Shift+F", Float_);
            MenuLook.Add(m.Items, "split", Paired ? "End split view" : "Split view", "Ctrl+Shift+D", Split); MenuLook.Add(m.Items, "note", "Quick notes", "Ctrl+Shift+E", Notes_).Checked = notes != null && notes.Visible; MenuLook.Add(m.Items, "timer", "Focus timer", FocusLeft == "" ? null : FocusLeft, () => Page("focus", true));
            m.Items.Add(new ToolStripSeparator());
            if (on) {
                if (!t.Priv) MenuLook.Add(m.Items, "later", "Add to Watch later", null, () => AddLater(t.Url, t.Title));
                if (video.On || sleepAt != 0 || sleepEnd) MenuLook.Add(m.Items, "moon", "Sleep timer", SleepText, SleepMenu);
                MenuLook.Add(m.Items, "reader", "Reader view", "Ctrl+Shift+R", Read_);
                MenuLook.Add(m.Items, "translate", "Translate this page", null, () => BeginInvoke((Action)TranslateMenu));
                MenuLook.Add(m.Items, "search", "Find on page", "Ctrl+F", () => { t.Web.Focus(); SendKeys.Send("^f"); });
                var z = MenuLook.Add(m.Items, "textsize", "Zoom", Math.Round(t.Web.ZoomFactor * 100) + "%", null); foreach (int p in new[] { 75, 90, 100, 110, 125, 150, 200, TextSize }.Distinct().OrderBy(x => x)) { int q = p; MenuLook.Add(z.DropDownItems, null, p + "%", null, () => t.Web.ZoomFactor = q / 100.0).Checked = Math.Abs(t.Web.ZoomFactor * 100 - p) < 1; } ((ToolStripDropDownMenu)z.DropDown).Renderer = new MenuLook();
                MenuLook.Add(m.Items, "home", "Add to home page", null, () => { var l = store.Sites(); if (!l.Any(x => x.url == t.Url)) l.Add(new Item { title = t.Name.Length > 24 ? t.Name.Substring(0, 24) : t.Name, url = t.Url }); store.SaveSites(l); Tell("Added to your sites", null, null); });
                string site = Hosts.site(t.Top); int mode = store.Int("skip:" + site, store.Int("skip", 0)); var k = MenuLook.Add(m.Items, "skip", "Video controls", new[] { "Automatic", "Always", "Never" }[mode], null); for (int i = 0; i < 3; i++) { int q = i; MenuLook.Add(k.DropDownItems, null, new[] { "Automatic: when the site has none", "Always on this site", "Never on this site" }[i], null, () => { store.Set("skip:" + site, q); store.Change("ownskip", site, false); }).Checked = mode == i; } ((ToolStripDropDownMenu)k.DropDown).Renderer = new MenuLook();
                MenuLook.Add(m.Items, "save", "Print or save as PDF", "Ctrl+P", () => c.ShowPrintUI());
                m.Items.Add(new ToolStripSeparator());
            }
            MenuLook.Add(m.Items, "chart", "Weekly report", null, () => Page("report", true)); MenuLook.Add(m.Items, "shield", "Safety check", null, () => Page("safety", true)); MenuLook.Add(m.Items, "heart", "Support us", null, () => Page("support", true)); MenuLook.Add(m.Items, "settings", "Settings", "Ctrl+,", () => Page("settings", true));
            var r = top.MoreOnScreen; m.Show(new Point(r.Right, r.Bottom + Ui.Dp(4)), ToolStripDropDownDirection.BelowLeft);
        }

        void Step(int by) { int n = tabs.Count, i = tabs.IndexOf(cur); for (int k = 1; k < n; k++) { Tab t = tabs[((i + by * k) % n + n) % n]; if (!IsFloat(t)) { Pick(t); return; } } }
        bool Shortcut(Keys k) {
            if (MenuLook.IsOpen && k == Keys.Escape) { MenuLook.CloseOpen(); return true; }
            Tab t = cur; var c = t == null ? null : t.Core; int i = tabs.IndexOf(t), n = tabs.Count;
            switch (k) {
                case Keys.Control | Keys.T: NewTab(false); return true; case Keys.Control | Keys.Shift | Keys.N: NewTab(true); return true; case Keys.Control | Keys.W: case Keys.Control | Keys.F4: Close(t); return true; case Keys.Control | Keys.Shift | Keys.T: Reopen(); return true;
                case Keys.Control | Keys.Tab: case Keys.Control | Keys.PageDown: Step(1); return true; case Keys.Control | Keys.Shift | Keys.Tab: case Keys.Control | Keys.PageUp: Step(-1); return true;
                case Keys.Control | Keys.Shift | Keys.F: Float_(); return true; case Keys.Control | Keys.Shift | Keys.D: Split(); return true; case Keys.Control | Keys.Shift | Keys.E: Notes_(); return true; case Keys.Control | Keys.Shift | Keys.B: MarksShow(!MarksOn); return true;
                case Keys.Control | Keys.L: case Keys.Alt | Keys.D: case Keys.F6: top.Box.Visible = true; top.Box.Focus(); top.Address(); return true;
                case Keys.Alt | Keys.Left: Do("back"); return true; case Keys.Alt | Keys.Right: Do("forward"); return true; case Keys.Alt | Keys.Home: Do("home"); return true; case Keys.Control | Keys.R: case Keys.F5: Do("reload"); return true;
                case Keys.Control | Keys.D: Star(); return true; case Keys.Control | Keys.H: Page("history", true); return true; case Keys.Control | Keys.Shift | Keys.O: Page("bookmarks", true); return true; case Keys.Control | Keys.J: Do("download"); return true; case Keys.Control | Keys.Oemcomma: Page("settings", true); return true;
                case Keys.Control | Keys.Shift | Keys.R: Read_(); return true; case Keys.F11: Full(!full); return true; case Keys.Escape: if (full && (c == null || !c.ContainsFullScreenElement)) { Full(false); return true; } return false;
                case Keys.F7: if (!video.On) return false; video.Send("s-10"); return true; case Keys.F8: if (!video.On) return false; video.Send("p"); return true; case Keys.F9: if (!video.On) return false; video.Send("s10"); return true;
            }
            if ((k & Keys.Modifiers) == Keys.Control && (k & Keys.KeyCode) >= Keys.D1 && (k & Keys.KeyCode) <= Keys.D9) { int d = (int)((k & Keys.KeyCode) - Keys.D1); if (d == 8) Pick(tabs[n - 1]); else if (d < n) Pick(tabs[d]); return true; }
            return false;
        }
        protected override bool ProcessCmdKey(ref Message m, Keys k) { return !(top.Box.Focused && k == Keys.Escape) && Shortcut(k) || base.ProcessCmdKey(ref m, k); }

        // ------------------------------------------------------------ video, sleep timer, watching

        long sleepAt; bool sleepEnd; double sleptPos, sleptLen; int beat; Point lastMouse; int moved; bool sleepFloat;      // the timer watches the floating video, not the one in front
        string SleepText { get { return sleepEnd ? "End of video" : sleepAt == 0 ? "Off" : Math.Max(1, (int)Math.Round((sleepAt - Store.Now) / 60000.0)) + " min left"; } }
        void SleepMenu() { sleepFloat = false; SleepList(); }
        void SleepList() {
            var m = MenuLook.New(); int[] min = { 0, 15, 30, 45, 60, 90, -1 }; string[] w = { "Off", "15 minutes", "30 minutes", "45 minutes", "1 hour", "1 hour 30 minutes", "End of this video" };
            MenuLook.Add(m.Items, "moon", "Pause the video after", null, null).Enabled = false;
            for (int i = 0; i < min.Length; i++) { int q = i; MenuLook.Add(m.Items, null, w[i], null, () => { sleepEnd = min[q] < 0; sleepAt = min[q] > 0 ? Store.Now + min[q] * 60000L : 0; sleptPos = sleptLen = 0; if (!full) Tell(q == 0 ? "Sleep timer is off" : sleepEnd ? "The video will pause at its end" : "The video will pause in " + min[q] + " minutes", null, null); }); }
            m.Show(MousePosition);
        }
        void Sleeping() {
            if (sleepAt == 0 && !sleepEnd) return; var video = sleepFloat && flo != null ? flo.Video : this.video; bool now = sleepAt > 0 && Store.Now >= sleepAt;
            if (sleepEnd && video.Playing && !video.Live) { now = video.End - video.Pos < 1.2 || sleptLen > 0 && sleptLen - sleptPos < 8 && (video.Pos < sleptPos - 5 || Math.Abs(video.End - sleptLen) > 4); sleptPos = video.Pos; sleptLen = video.End; }
            if (!now) return; sleepAt = 0; sleepEnd = false; if (!video.Playing) return; video.Send("h"); if (!full) Tell("Paused by the sleep timer", null, null);
        }
        void Watching(Tab t, VideoState video) {
            if (t == null || t.Priv || t.Own || !video.On) return;
            if (t == cur && t.ResumeAt > 0 && Math.Abs(video.End - t.ResumeLen) < 4) { double to = t.ResumeAt; t.ResumeAt = 0; if (to - video.Pos > 15) Tell("You stopped at " + Ui.Clock(to), "Resume", () => video.Send("t" + VideoState.Num(to))); t.Noted = Store.Now; }
            if (!video.Playing || video.Live || video.End - video.Start < 180 || Store.Now - t.Noted < 5000 || !store.On("history", true) || t.ResumeAt == 0 && video.Pos < 30) return;
            t.Noted = Store.Now; bool done = video.End - video.Pos < 45;
            store.Watched(t.Url, t.Title, done ? video.End : video.Pos, video.End);
            if (done) { if (store.Str("w.url", "") == t.Url) store.Set("w.url", null); return; }
            store.Set("w.url", t.Url); store.Set("w.title", t.Name); store.Set("w.pos", video.Pos); store.Set("w.len", video.End);
        }
        bool hadVideo; public bool VideoHere { get { return video.On; } }
        bool wasLoad;
        void Tick() {
            beat++;
            bool load = cur != null && cur.Loading && !cur.Own; if (load != wasLoad) { wasLoad = load; top.Invalidate(); }
            Watching(cur, video); if (flo != null) Watching(flo.T, flo.Video); Sleeping(); if (beat % 120 == 0) Doze(); if (beat % 4 == 0) { FocusTick(); if (video.On != hadVideo) { hadVideo = video.On; top.Invalidate(); } }
            int mode = cur == null || cur.Own ? 2 : store.Int("skip:" + Hosts.site(cur.Top), store.Int("skip", 0));
            bool own = video.BuiltIn; if (mode == 0 && video.On && cur != null) { string vs = Hosts.site(cur.Top); if (store.List("ownskip").Contains(vs)) own = true; else if (video.Learned && !cur.Priv) store.Change("ownskip", vs, true); }
            bool want = video.On && (mode == 1 || mode == 0 && !own);
            bool show = want && !full; if (strip.Visible != show) { strip.Visible = show; Arrange(); } if (show) strip.Tick();
            if (MousePosition != lastMouse) { lastMouse = MousePosition; moved = beat; }
            bool on = want && full && active && (beat - moved < 12 || overlay != null && overlay.Visible && overlay.Bounds.Contains(MousePosition));
            if (on) { if (overlay == null) overlay = new OverVideo(video) { Owner = this }; overlay.Strip.Sleep = SleepMenu; if (!overlay.Visible) { overlay.Place(Screen.FromControl(this).Bounds); overlay.Show(this); } overlay.Strip.Tick(); } else if (overlay != null && overlay.Visible) overlay.Hide();
        }

        // ------------------------------------------------------------ the window itself

        void Arrange() {
            if (top == null || strip == null) return; int w = ClientSize.Width, h = ClientSize.Height, y = full ? 0 : Ui.Dp(TopBar.TABS + TopBar.BAR);
            top.Visible = !full; top.SetBounds(0, 0, w, Ui.Dp(TopBar.TABS + TopBar.BAR)); bool mb = marks != null && MarksOn && !full; if (marks != null) { marks.Visible = mb; if (mb) { marks.SetBounds(0, y, w, Ui.Dp(MarkBar.H)); y += marks.Height; } }
            if (notes != null && notes.Visible && !full) { int nw = Math.Min(Ui.Dp(340), w * 2 / 5); w -= nw; notes.SetBounds(w, y, nw, h - y); notes.BringToFront(); }
            int b = h; if (notice.Visible && !full) { b -= notice.Height; notice.SetBounds(0, b, w, notice.Height); } if (strip.Visible && !full) { b -= strip.Height; strip.SetBounds(0, b, w, strip.Height); }
            var r = new Rectangle(0, y, w, Math.Max(0, b - y)); blank.Bounds = r; foreach (Tab t in tabs) if (t.Web != null && !t.Web.IsDisposed && !IsFloat(t)) { var q = Pane(t, r); if (t.Web.Bounds != q) t.Web.Bounds = q; } if (spare != null && spare.Web != null && spare.Web.Bounds != r) spare.Web.Bounds = r;
        }
        protected override void OnLayout(LayoutEventArgs e) { base.OnLayout(e); Arrange(); }
        public void Full(bool on) {
            if (full == on) return; full = on; HideSuggest();
            if (on) { wasMax = Maximized; before = wasMax ? RestoreBounds : Bounds; var s = Screen.FromControl(this).Bounds; if (wasMax) WindowState = FormWindowState.Normal; FormBorderStyle = FormBorderStyle.None; Bounds = s; }
            else { FormBorderStyle = FormBorderStyle.Sizable; Bounds = before; if (wasMax) WindowState = FormWindowState.Maximized; if (overlay != null) overlay.Hide(); Frame(); }
            Arrange(); top.Invalidate(); Tab side = Partner; if (side != null && side.Web != null) { side.Web.Visible = !on; if (on) cur.Web.BringToFront(); }
        }
#if LOOK
        int Dots { get { return 96; } }
#else
        int Dots { get { return DeviceDpi; } }
#endif
        bool active = true;
        protected override void OnActivated(EventArgs e) { base.OnActivated(e); active = true; top.Invalidate(); } protected override void OnDeactivate(EventArgs e) { base.OnDeactivate(e); active = false; HideSuggest(); top.Invalidate(); }
        protected override void OnResize(EventArgs e) { base.OnResize(e); HideSuggest(); }
#if !LOOK
        protected override void OnDpiChanged(DpiChangedEventArgs e) { base.OnDpiChanged(e); Ui.S = e.DeviceDpiNew / 96f; notice.Height = Ui.Dp(46); if (overlay != null) { overlay.Dispose(); overlay = null; } MakeStrip(); top.Place(); marks.Fill(); if (notes != null) notes.Style(); Arrange(); top.Invalidate(); }
#endif
        protected override void OnFormClosing(FormClosingEventArgs e) {
            base.OnFormClosing(e); if (full) Full(false); var r = Maximized ? RestoreBounds : Bounds;
            if (WindowState != FormWindowState.Minimized) store.Set("window", r.X + "," + r.Y + "," + r.Width + "," + r.Height + "," + (Maximized ? 1 : 0)); Remember(); store.Week(); if (notes != null) store.Changed("notes");
            if (!installing && !e.Cancel && e.CloseReason != CloseReason.WindowsShutDown && upd.Due) installing = upd.Run(false);
            store.Flush(); if (flo != null) { var f = flo; flo = null; f.Dispose(); }
        }
        public void Restyle() {
            Ui.Theme(store); BackColor = blank.BackColor = Ui.CARD; Frame(); MakeStrip(); top.Place(); top.Invalidate(); marks.Invalidate(); if (notes != null) notes.Style(); blank.Invalidate(); Arrange();
            foreach (Tab t in Live) if (t.Core != null) { t.Web.DefaultBackgroundColor = Paper(t); t.Core.Profile.PreferredColorScheme = Ui.Light ? CoreWebView2PreferredColorScheme.Light : CoreWebView2PreferredColorScheme.Dark; }
        }

        [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr h, int a, ref int v, int n);
        [DllImport("dwmapi.dll")] static extern int DwmExtendFrameIntoClientArea(IntPtr h, ref MARGINS m);
        [DllImport("user32.dll")] static extern bool SetWindowPos(IntPtr h, IntPtr a, int x, int y, int w, int hh, int f);
        [DllImport("user32.dll")] static extern int GetSystemMetricsForDpi(int i, uint dpi);
        [StructLayout(LayoutKind.Sequential)] struct MARGINS { public int l, r, t, b; } [StructLayout(LayoutKind.Sequential)] struct RECT { public int l, t, r, b; }
        void Frame() { if (Environment.OSVersion.Platform != PlatformID.Win32NT) return; try { int d = Ui.Light ? 0 : 1; DwmSetWindowAttribute(Handle, 20, ref d, 4); var m = new MARGINS { t = 1 }; DwmExtendFrameIntoClientArea(Handle, ref m); SetWindowPos(Handle, IntPtr.Zero, 0, 0, 0, 0, 0x37); } catch (Exception) { /* plain frame */ } }
        static int Border { get { try { uint d = (uint)(96 * Ui.S); return GetSystemMetricsForDpi(33, d) + GetSystemMetricsForDpi(92, d); } catch (Exception) { return Ui.Dp(8); } } }
        /** The title bar is ours, so the space Windows keeps for one becomes part of the page. Borders and shadow stay Windows' own. */
        protected override void WndProc(ref Message m) {
            if (Environment.OSVersion.Platform == PlatformID.Win32NT && top != null) switch (m.Msg) {
                case 0x83: if (m.WParam != IntPtr.Zero && FormBorderStyle != FormBorderStyle.None) { var a = (RECT)Marshal.PtrToStructure(m.LParam, typeof(RECT)); int t = a.t; base.WndProc(ref m); a = (RECT)Marshal.PtrToStructure(m.LParam, typeof(RECT)); a.t = t + (IsZoomed(Handle) ? Border : 0); Marshal.StructureToPtr(a, m.LParam, false); m.Result = IntPtr.Zero; return; } break;
                case 0x84: {
                    base.WndProc(ref m); if (m.Result != (IntPtr)1 || full) return; long l = m.LParam.ToInt64(); var at = new Point((short)(l & 0xffff), (short)(l >> 16 & 0xffff)); bool max;
                    if (!Maximized && PointToClient(at).Y < Ui.Dp(5)) m.Result = (IntPtr)12; else if (top.WindowArea(at, out max)) m.Result = (IntPtr)(max ? 9 : 2); return; }
                case 0xA0: top.MaxHover((int)m.WParam == 9, false); break; case 0x2A2: top.MaxHover(false, false); break;
                case 0xA1: if ((int)m.WParam == 9) { m.Result = IntPtr.Zero; return; } HideSuggest(); break;
                case 0xA2: if ((int)m.WParam == 9) { WindowState = Maximized ? FormWindowState.Normal : FormWindowState.Maximized; top.MaxHover(false, false); m.Result = IntPtr.Zero; return; } break;
                case 0x1A: if (store.Int("theme", 0) == 0 && m.LParam != IntPtr.Zero && Marshal.PtrToStringUni(m.LParam) == "ImmersiveColorSet") Later(Restyle); break;
                case 0x4A: { var d = (COPY)Marshal.PtrToStructure(m.LParam, typeof(COPY)); if (d.id == (IntPtr)0x514F) { string u = Marshal.PtrToStringUni(d.data, d.len / 2).TrimEnd('\0'); Later(() => OpenFromOutside(u)); m.Result = (IntPtr)1; return; } break; }
            }
            base.WndProc(ref m);
        }
        [DllImport("user32.dll")] static extern bool IsZoomed(IntPtr h);
        [StructLayout(LayoutKind.Sequential)] internal struct COPY { public IntPtr id; public int len; public IntPtr data; }
    }
}
