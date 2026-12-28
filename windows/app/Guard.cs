using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using QuietOwl.Core;
using QuietOwl.Core.J;

namespace QuietOwl {
    /** Loads the filter and danger lists, keeps them fresh, and answers the page script. */
    sealed class Guard : Engine.Source {
        readonly string data, own;
        readonly Store store;
        public volatile Engine Engine;
        Threats threats;
        volatile Page page;
        string js, bridge;
        public readonly string Key = Word(), Obj = "o" + Word();
        readonly int session = BitConverter.ToInt32(Guid.NewGuid().ToByteArray(), 0);
        public string Problem;

        public Guard(string dataDir, Store s) { data = dataDir; store = s; own = Path.Combine(s.Dir, "lists"); Engine.mobile = false; }
        static string Word() { byte[] b = new byte[12]; using (var r = System.Security.Cryptography.RandomNumberGenerator.Create()) r.GetBytes(b); return BitConverter.ToString(b).Replace("-", "").ToLowerInvariant(); }

        public Stream open(string n) { return File.OpenRead(Path.Combine(data, n.Replace('/', Path.DirectorySeparatorChar))); }
        string Own(string n) { return Path.Combine(own, n); }
        Stream Best(string folder, string n) { string f = Own(n); return File.Exists(f) ? File.OpenRead(f) : open(folder + "/" + n); }
        List<string[]> Lists(string index) { return Engine.text(open(index)).Split('\n').Where(x => x.Contains("\t")).Select(x => x.TrimEnd('\r').Split('\t')).Where(x => x[0] != "ub_filters-mobile.txt").ToList(); }

        public void Load() {
            try {
                var e = new Engine(this);
                var t = new JList<string>();
                foreach (var m in Lists("lists.txt")) t.Add(Engine.text(Best("lists", m[0])));
                e.load(t);
                if (js == null) { js = Engine.text(open("page.js")); bridge = Engine.text(open("bridge.js")).Replace("@K@", Key).Replace("@O@", Obj); }
                page = new Page(e, this);
                Engine = e;
                if (threats == null) LoadThreats(); else Apply();
                Problem = null;
            } catch (Exception x) { Problem = x.Message; }
        }
        void LoadThreats() {
            var t = new Threats();
            foreach (var m in Lists("threats.txt")) t.read(Best("threats", m[0]));
            t.done();
            threats = t;
            Apply();
        }
        public int ThreatCount { get { return threats == null ? 0 : threats.size(); } }
        public void Apply() {
            Engine e = Engine;
            if (e == null) return;
            e.threats = store.On("guard", true) ? threats : null;
            e.setUser(new JSet<string>(store.List("allow")), new JSet<string>(store.List("off")));
            e.setHidden(new JList<string>(store.List("hide")));
        }

        /** The script every page gets before its own. */
        public string Script() {
            return "(function(){\n" + bridge + "\n" + Engine.library(null) + js
                + "\nconst go=(X)=>qsRun(X,F,X.g?(t)=>soon['" + Obj + "'].hide(h,t):null,V);\nif(X)go(X);else{late=go;send({t:'c',u,h});}\n})();";
        }

        public int Finger { get { return Math.Max(0, Math.Min(2, store.Int("finger", 1))); } }
        public string Config(string url, string host, string top) {
            host = host.ToLowerInvariant();
            Engine e = Engine;
            bool on = !e.isOff(top) && !e.isOff(host);
            int seed; unchecked { int h = 17; foreach (char c in Hosts.site(top)) h = h * 31 + c; seed = (h ^ session) & 0x7fffffff; }
            string s = page.config(url, host, on, Finger, seed);
            return s.Contains("\"f\":") ? s.Substring(0, s.Length - 1) + ",\"w\":1}" : s;
        }

        /** The well-known site this one seems to copy, unless the person said it is fine. */
        public string Fake(string h) { return !store.On("guard", true) || Engine.isOff(h) || store.List("lookok").Contains(Hosts.site(h)) ? null : Lookalike.of(h); }
        public bool Risky(string h) { return Engine.threat(h) || Fake(h) != null; }

        // ------------------------------------------------------------ updates

        int busy;
        public bool Updating { get { return busy != 0; } }
        /** Fetches lists that changed. A list that looks wrong is ignored and the older copy stays. Returns a sentence for the person. */
        public Task<string> Update(bool all) { return Task.Run(() => Fetch(all)); }
        string Fetch(bool all) {
            if (Interlocked.Exchange(ref busy, 1) != 0) return "Already updating";
            try {
                Directory.CreateDirectory(own);
                int bad = 0, fresh = 0, freshT = 0;
                foreach (string index in new[] { "threats.txt", "lists.txt" }) {
                    bool danger = index == "threats.txt";
                    string when = danger ? "threats" : "updated";
                    if (!all && Store.Now - store.Long(when, 0) < (danger ? 1 : 4) * 86400000L) continue;
                    int fail = 0;
                    foreach (var m in Lists(index)) {
                        if (m.Length < 2 || m[1] == "") continue;
                        try { if (Get(m[0], m[1], danger ? "threats" : "lists")) { if (danger) freshT++; else fresh++; } }
                        catch (Exception) { fail++; }
                    }
                    if (fail == 0) store.Set(when, Store.Now);
                    bad += fail;
                }
                if (freshT > 0) LoadThreats();
                if (fresh > 0) Load();
                return bad == 0 ? "Lists are up to date" : fresh + freshT == 0 ? "Could not update the lists. Check your connection." : bad + " lists could not be updated. The older copies are still in use.";
            } catch (Exception) { return "Could not update the lists"; }
            finally { busy = 0; }
        }
        bool Get(string name, string url, string folder) {
            var r = (HttpWebRequest)WebRequest.Create(url);
            r.AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate;
            r.Timeout = r.ReadWriteTimeout = 30000;
            r.UserAgent = "QuietOwl";
            string f = Own(name), tag = store.Str("etag:" + name, null);
            if (tag != null && File.Exists(f)) r.Headers["If-None-Match"] = tag;
            try {
                using (var a = (HttpWebResponse)r.GetResponse()) {
                    byte[] b = Engine.bytes(a.GetResponseStream());
                    long old = new FileInfo(Path.Combine(data, folder, name)).Length;
                    if (b.Length < old / 3 || b.Length > 40000000 || b.Length == 0 || b[0] == '<') throw new IOException("unexpected content");
                    File.WriteAllBytes(f + ".new", b);
                    if (File.Exists(f)) File.Delete(f);
                    File.Move(f + ".new", f);
                    if (a.Headers["ETag"] != null) store.Set("etag:" + name, a.Headers["ETag"]);
                    return true;
                }
            } catch (WebException e) { var a = e.Response as HttpWebResponse; if (a != null && a.StatusCode == HttpStatusCode.NotModified) return false; throw; }
        }
    }

    /** What a page's frames may ask for: filter rules, nothing else. */
    [ComVisible(true), ClassInterface(ClassInterfaceType.AutoDual)]
    public sealed class Rules {
        readonly Func<string, string, string> cfgFn, hideFn;
        internal Rules(Func<string, string, string> c, Func<string, string, string> h) { cfgFn = c; hideFn = h; }
        public string cfg(string url, string host) { try { return cfgFn(url ?? "", host ?? ""); } catch (Exception) { return "{\"on\":false,\"g\":false,\"s\":[],\"c\":\"\"}"; } }
        public string hide(string host, string tokens) { try { return hideFn(host ?? "", tokens ?? ""); } catch (Exception) { return ""; } }
    }
}
