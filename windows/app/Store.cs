using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using QuietOwl.Core;

namespace QuietOwl {
    sealed class Item { public string url = "", title = "", folder = ""; public long t; public int n; public double pos, len; }

    sealed class Note { public string text = ""; public long t; }

    /** Everything the person keeps, as readable files in their own Windows profile. */
    sealed class Store {
        public readonly string Dir;
        readonly JavaScriptSerializer js = new JavaScriptSerializer { MaxJsonLength = int.MaxValue };
        readonly Dictionary<string, object> p;
        public readonly List<Item> History, Marks, Later; public readonly List<Note> Notes; public Action MarksChanged = () => { };
        readonly HashSet<string> dirty = new HashSet<string>();
        readonly System.Threading.Timer timer;
        readonly object gate = new object();

        public Store(string dir) {
            Dir = dir;
            Directory.CreateDirectory(dir);
            p = Read<Dictionary<string, object>>("settings") ?? new Dictionary<string, object>();
            History = Read<List<Item>>("history") ?? new List<Item>();
            Marks = Read<List<Item>>("bookmarks") ?? new List<Item>();
            Later = Read<List<Item>>("later") ?? new List<Item>();
            Notes = Read<List<Note>>("notes") ?? new List<Note>();
            if (!p.ContainsKey("off")) { SetList("off", new[] { "sudoku-arena.net" }); Set("first", Now); }      // our own site: ads there pay for extra hints, and the shield says so
            timer = new System.Threading.Timer(_ => Flush(), null, 2000, 2000);
        }

        public static long Now { get { return (long)(DateTime.UtcNow - new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc)).TotalMilliseconds; } }
        public static DateTime Date(long t) { return new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc).AddMilliseconds(t).ToLocalTime(); }

        T Read<T>(string n) where T : class {
            foreach (string f in new[] { File_(n), File_(n) + ".old" }) try { if (File.Exists(f)) { T v = js.Deserialize<T>(File.ReadAllText(f, Encoding.UTF8)); if (v != null) return v; } } catch (Exception) { /* try the older copy */ }
            return null;
        }
        string File_(string n) { return Path.Combine(Dir, n + ".json"); }
        public string Json(object o) { lock (gate) return js.Serialize(o); }
        public object Parse(string s) { return js.DeserializeObject(s); }

        public void Changed(string n) { lock (gate) dirty.Add(n); }
        /** Writes to a new file first, so a power cut cannot leave half a file. */
        public void Flush() { lock (writing) Write(); }      // one at a time, so an older copy can never land on top of a newer one
        readonly object writing = new object();
        void Write() {
            var todo = new List<KeyValuePair<string, string>>(); List<Item> past = null;
            lock (gate) {
                foreach (string n in dirty) if (n != "history") todo.Add(new KeyValuePair<string, string>(n, js.Serialize(n == "settings" ? (object)p : n == "bookmarks" ? Marks : n == "notes" ? (object)Notes : Later)));
                // a long history takes a while to write out: copy it here, so the window never waits for that
                if (dirty.Contains("history")) past = History.Select(x => new Item { url = x.url, title = x.title, folder = x.folder, t = x.t, n = x.n, pos = x.pos, len = x.len }).ToList();
                dirty.Clear();
            }
            if (past != null) todo.Add(new KeyValuePair<string, string>("history", new JavaScriptSerializer { MaxJsonLength = int.MaxValue }.Serialize(past)));
            foreach (var e in todo) try {
                string f = File_(e.Key), tmp = f + ".new";
                File.WriteAllText(tmp, e.Value, new UTF8Encoding(false));
                if (File.Exists(f)) File.Replace(tmp, f, f + ".old"); else File.Move(tmp, f);
            } catch (IOException) { Changed(e.Key); } catch (UnauthorizedAccessException) { Changed(e.Key); }
        }

        // settings
        public object Get(string k) { lock (gate) { object v; return p.TryGetValue(k, out v) ? v : null; } }
        public bool On(string k, bool d) { object v = Get(k); return v is bool ? (bool)v : d; }
        public int Int(string k, int d) { object v = Get(k); try { return v == null ? d : Convert.ToInt32(v); } catch (Exception) { return d; } }
        public long Long(string k, long d) { object v = Get(k); try { return v == null ? d : Convert.ToInt64(v); } catch (Exception) { return d; } }
        public string Str(string k, string d) { return Get(k) as string ?? d; }
        public void Set(string k, object v) { lock (gate) { if (v == null) p.Remove(k); else p[k] = v; dirty.Add("settings"); } }
        public List<string> List(string k) { var o = Get(k) as IEnumerable; var l = new List<string>(); if (o != null && !(o is string)) lock (gate) foreach (object x in o) if (x is string) l.Add((string)x); return l; }
        public void SetList(string k, IEnumerable<string> l) { Set(k, l.Distinct().ToArray()); }
        public void Change(string k, string v, bool add) { var l = List(k); l.Remove(v); if (add) l.Add(v); SetList(k, l); }

        // sites on the home page
        public List<Item> Sites() {
            var l = new List<Item>();
            var have = Get("sites") as IEnumerable;
            if (have == null) { foreach (string s in new[] { "Sudoku Arena\thttps://sudoku-arena.net/", "YouTube\thttps://www.youtube.com/", "Internet Archive\thttps://archive.org/" }) l.Add(new Item { title = s.Split('\t')[0], url = s.Split('\t')[1] }); return l; }
            foreach (string s in List("sites")) { string[] a = s.Split('\t'); if (a.Length == 2) l.Add(new Item { title = a[0], url = a[1] }); }
            return l;
        }
        /** Wikipedia was on the first home pages. It leaves once; anyone can add it back. */
        public void Tidy16() { if (On("v16", false)) return; var l = Sites(); if (Get("sites") != null && l.RemoveAll(x => x.title == "Wikipedia" && x.url == "https://www.wikipedia.org/") > 0) SaveSites(l); Set("v16", true); }
        public void SaveSites(IEnumerable<Item> l) { SetList("sites", l.Select(x => x.title.Replace('\t', ' ') + "\t" + x.url)); }
        public bool Keeps(string host) { string s = Hosts.site(host); return List("keep").Contains(s) || Sites().Any(x => Hosts.site(Hosts.of(x.url)) == s); }

        // history
        public void Visit(string url, string title) {
            if (!On("history", true) || !url.StartsWith("http")) return;
            lock (gate) {
                Item i = History.Find(x => x.url == url);
                if (i == null) { i = new Item { url = url }; History.Insert(0, i); } else { History.Remove(i); History.Insert(0, i); }
                if (title != null) i.title = title; else i.n++;
                i.t = Now;
                if (History.Count > 5000) History.RemoveRange(5000, History.Count - 5000);
                dirty.Add("history");
            }
        }
        public void Forget(string url) { lock (gate) { if (url == null) History.Clear(); else History.RemoveAll(x => x.url == url); dirty.Add("history"); } }
        /** Best matches first: bookmarks, then the most visited. */
        public List<Item> Find(string q, int max) {
            var w = q.ToLowerInvariant().Split(new[] { ' ' }, StringSplitOptions.RemoveEmptyEntries);
            Func<Item, bool> hit = x => w.All(y => (x.url + " " + x.title).ToLowerInvariant().Contains(y));
            Func<Item, int> rank = x => { string h = Hosts.of(x.url); if (h.StartsWith("www.")) h = h.Substring(4); return (w.Length > 0 && h.StartsWith(w[0]) ? 1000 : 0) + Math.Min(x.n, 500); };
            lock (gate) return Marks.Where(hit).Take(3).Concat(History.Where(hit).OrderByDescending(rank)).GroupBy(x => x.url).Select(g => g.First()).Take(max).ToList();
        }

        // bookmarks and watch later
        public Item Seen(string url) { lock (gate) return History.Find(x => x.url == url); }
        public Item Mark(string url) { lock (gate) return Marks.Find(x => x.url == url); }
        public void SetMark(string old, string url, string title, string folder) { lock (gate) { Item i = Marks.Find(x => x.url == (old ?? url)); if (i == null) { i = new Item { t = Now }; Marks.Insert(0, i); } i.url = url; i.title = title; i.folder = folder ?? ""; dirty.Add("bookmarks"); } MarksChanged(); }
        public void OrderMarks(IEnumerable<Item> l) { lock (gate) { var n = l.Where(Marks.Contains).Distinct().ToList(); n.AddRange(Marks.Where(x => !n.Contains(x)).ToList()); Marks.Clear(); Marks.AddRange(n); dirty.Add("bookmarks"); } MarksChanged(); }
        public void Unmark(string url) { lock (gate) { Marks.RemoveAll(x => x.url == url); dirty.Add("bookmarks"); } MarksChanged(); }
        public void AddLater(string url, string title, double pos, double len) { lock (gate) { Item i = Later.Find(x => x.url == url) ?? new Item { pos = pos, len = len }; Later.Remove(i); i.url = url; i.title = title; i.t = Now; Later.Insert(0, i); dirty.Add("later"); } }
        public void Unlater(string url) { lock (gate) { Later.RemoveAll(x => x.url == url); dirty.Add("later"); } }
        public void Watched(string url, string title, double pos, double len) { lock (gate) { Item i = Later.Find(x => x.url == url); if (i == null) return; i.pos = pos; i.len = len; if (!string.IsNullOrEmpty(title)) i.title = title; dirty.Add("later"); } }

        // blocked this week
        int hits, caught;
        public void Hit() { Interlocked.Increment(ref hits); Interlocked.Increment(ref caught); }
        /** How many were blocked since this was last asked, for the owl on the home page. */
        public int Caught() { return Interlocked.Exchange(ref caught, 0); }
        static long Day { get { return (long)(DateTime.Now.Date - new DateTime(2020, 1, 1)).TotalDays; } }
        public int Week() {
            int n = Interlocked.Exchange(ref hits, 0); long d = Day;
            if (n > 0) Count("d", n);
            int s = 0; for (int i = 0; i < 7; i++) s += Int("d:" + (d - i), 0); return s;
        }

        /** Daily counts for the weekly report: d blocked, p pop-ups and redirects, w warnings, f minutes of focus. Two weeks are kept. */
        public void Count(string kind, int n) { long d = Day; Set(kind + ":" + d, Int(kind + ":" + d, 0) + n); for (int i = 14; i < 45; i++) if (Get(kind + ":" + (d - i)) != null) Set(kind + ":" + (d - i), null); }
        public int Counted(string kind, int daysAgo) { return Int(kind + ":" + (Day - daysAgo), 0); }

        // backup: the same readable format as the phone app
        public string Backup() {
            var o = new Dictionary<string, object> { { "app", "app.quietstream" }, { "format", 1 }, { "sites", Sites().Select(x => new { name = x.title, url = x.url }).ToList() } };
            lock (gate) o["bookmarks"] = Marks.Select(x => new { name = x.title, url = x.url, folder = x.folder }).ToList();
            o["settings"] = new[] { "off", "allow", "hide" }.ToDictionary(k => k, k => (object)List(k));
            return Json(o);
        }
        public int Restore(string s) {
            var j = Parse(s) as Dictionary<string, object>;
            if (j == null || !Equals(j.ContainsKey("app") ? j["app"] : null, "app.quietstream")) throw new FormatException();
            int n = 0;
            var sites = Sites();
            foreach (var x in Rows(j, "sites")) if (Web(x, "url") != null && !sites.Any(y => y.url == Web(x, "url"))) { sites.Add(new Item { title = x["name"] + "", url = Web(x, "url") }); n++; }
            SaveSites(sites);
            foreach (var x in Rows(j, "bookmarks")) if (Web(x, "url") != null && Mark(Web(x, "url")) == null) { SetMark(null, Web(x, "url"), x["name"] + "", x.ContainsKey("folder") ? x["folder"] + "" : ""); n++; }
            return n;
        }
        static IEnumerable<Dictionary<string, object>> Rows(Dictionary<string, object> j, string k) { object v; return j.TryGetValue(k, out v) && v is object[] ? ((object[])v).OfType<Dictionary<string, object>>().Where(x => x.ContainsKey("name") && x.ContainsKey("url")) : new Dictionary<string, object>[0]; }
        static string Web(Dictionary<string, object> x, string k) { string u = x[k] as string; return u != null && (u.StartsWith("https://") || u.StartsWith("http://")) && u.Length < 4000 ? u : null; }
    }
}
