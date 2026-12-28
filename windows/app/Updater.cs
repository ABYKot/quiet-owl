using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Net;
using System.Security.Cryptography;
using System.Text;
using System.Threading.Tasks;
using System.Windows.Forms;
using QuietOwl.Core;

namespace QuietOwl {
    /** Finds new versions of the app. The announcement carries a signature that only our own key can make, and it names the exact installer. */
    sealed class Updater {
        public string Feed = "https://github.com/ayk-arena/quiet-owl/releases/latest/download/windows-update.txt", Allowed = "https://github.com/ayk-arena/quiet-owl/releases/";
        // the public half of the key that also signs the Android app
        public string Key = "B9758E97C264EBA41BEC8FB8704DACAEB0471D0FAEE282CCCB8EF09886759FE7D5468D3B85BB29B42059FFFF440436A3AA180EB62073D4F291C6077E85E465454A303EE6C6F96857739E0EA78BB9B91FF5074CFABDD0566B5E63E965F2A0314BD8DD732CFB0DF3286F85E1DEEBA02C17A526BA37C6A53A4658C7E68CD80F83FEADFAD2238781FC749AFCACFBBB30A6D9D1D3452DA42C368AEC78E3B6250D43D09F9D3B9A681F30B51F19E385DDE42B0EAC0ECA1C4D6C14B291DFFFE6B477F3E1479E33ECB223739DBA06FB1896D524C05A78C680EED60E79E5213E9B920762D3F841F35DA3B9A4C346347B63A662EDAFB582DE3FA71D682DFEBBBDA0B1BFE5FB";
        readonly Store store; readonly string dir; public string Version, Date, File_, Sum; public List<string> Notes = new List<string>(); public bool Busy;
        public Updater(Store s) { store = s; dir = Path.Combine(s.Dir, "update"); }
        public bool Ready { get { return Version != null && File_ != null; } }

        static byte[] Hex(string s) { return Enumerable.Range(0, s.Length / 2).Select(i => Convert.ToByte(s.Substring(i * 2, 2), 16)).ToArray(); }
        /** First line: the signature. The rest: the announcement it covers. Null when they do not belong together. */
        public string Open(byte[] all) {
            int n = Array.IndexOf(all, (byte)'\n'); if (n < 300 || n > 1000) return null; byte[] body = all.Skip(n + 1).ToArray();
            try { using (var r = new RSACng()) { r.ImportParameters(new RSAParameters { Modulus = Hex(Key), Exponent = new byte[] { 1, 0, 1 } }); return r.VerifyData(body, Convert.FromBase64String(Encoding.ASCII.GetString(all, 0, n).Trim()), HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1) ? Encoding.UTF8.GetString(body) : null; } } catch (Exception) { return null; }
        }
        static byte[] Get(string url, int max) {
            var r = (HttpWebRequest)WebRequest.Create(url); r.UserAgent = "QuietOwl"; r.Timeout = r.ReadWriteTimeout = 30000;
            using (var a = r.GetResponse()) using (var s = a.GetResponseStream()) using (var m = new MemoryStream()) { var b = new byte[65536]; int n; while ((n = s.Read(b, 0, b.Length)) > 0) { m.Write(b, 0, n); if (m.Length > max) throw new IOException("too large"); } return m.ToArray(); }
        }
        static string Hash(byte[] b) { using (var h = SHA256.Create()) return BitConverter.ToString(h.ComputeHash(b)).Replace("-", "").ToLowerInvariant(); }

        /** Looks for a newer version and fetches its installer. Returns a sentence for the person. */
        public Task<string> Check() { if (Busy) return Task.FromResult("Already checking"); Busy = true; return Task.Run(() => { try { return Look(); } finally { Busy = false; } }); }
        string Look() {
            byte[] all; try { all = Get(Feed, 200000); } catch (WebException e) { var a = e.Response as HttpWebResponse; if (a != null && a.StatusCode == HttpStatusCode.NotFound) { store.Set("upd.checked", Store.Now); return "Quiet Owl is up to date"; } return "Could not check for updates. Check your connection."; } catch (Exception) { return "Could not check for updates"; }
            string s = Open(all); if (s == null) return "The update was refused because it is not signed by us";
            try {
                var j = (Dictionary<string, object>)store.Parse(s); string v = (string)j["version"], url = (string)j["url"], sum = ((string)j["sha256"]).ToLowerInvariant(); store.Set("upd.checked", Store.Now);
                if (!Versions.newer(v, MainForm.VERSION)) { Version = null; return "Quiet Owl is up to date"; }
                if (!url.StartsWith(Allowed)) return "The update was refused because it comes from another address";
                Directory.CreateDirectory(dir); string f = Path.Combine(dir, "Quiet-Owl-Setup-" + v + ".exe");
                if (!System.IO.File.Exists(f) || Hash(System.IO.File.ReadAllBytes(f)) != sum) { byte[] b = Get(url, 200000000); if (Hash(b) != sum) return "The update was damaged on the way and was thrown away"; foreach (string x in Directory.GetFiles(dir, "Quiet-Owl-Setup-*.exe")) try { System.IO.File.Delete(x); } catch (IOException) { } System.IO.File.WriteAllBytes(f, b); }
                Notes = ((object[])j["notes"]).Select(x => x + "").ToList(); Date = j.ContainsKey("date") ? j["date"] + "" : ""; Sum = sum; File_ = f; Version = v;
                if (store.Str("upd.version", "") != v) { store.Set("upd.version", v); store.Set("upd.since", Store.Now); store.Set("upd.asked", null); }
                return "Quiet Owl " + v + " is ready";
            } catch (WebException) { return "Could not download the update. Check your connection."; } catch (Exception) { return "The update could not be read"; }
        }
        public const long WAIT = 3 * 86400000L;
        /** No answer for three days: install when the browser is closed. */
        public bool Due { get { return Ready && store.On("autoupdate", true) && Store.Now - store.Long("upd.since", Store.Now) >= WAIT; } }
        /** Starts the installer, which waits for the browser to close. The file is checked again first. */
        public bool Run(bool reopen) { try { if (!Ready || Hash(System.IO.File.ReadAllBytes(File_)) != Sum) return false; Start(File_, "/S /UPDATE" + (reopen ? " /REOPEN" : "")); return true; } catch (Exception) { return false; } }
        public Action<string, string> Start = (f, a) => Process.Start(new ProcessStartInfo(f, a) { UseShellExecute = false });
    }

    sealed partial class MainForm {
        internal readonly Updater upd; internal bool installing;
        /** After start, then every six hours. */
        async void UpdateLoop() {
            string was = store.Str("ran", null); store.Set("ran", VERSION); if (was != null && was != VERSION && Versions.newer(VERSION, was)) Tell("Quiet Owl was updated to " + VERSION, "What's new", () => Page("update", true)); else ReportNote();
            await Task.Delay(20000); while (!IsDisposed) { if (Store.Now - store.Long("upd.checked", 0) > 6 * 3600000L || store.Str("upd.version", "") != "" && !upd.Ready && Versions.newer(store.Str("upd.version", ""), VERSION)) await upd.Check(); Offer(); await Task.Delay(30 * 60000); }
        }
        /** Asks once a day while an update waits. */
        void Offer() { if (!upd.Ready || Store.Now - store.Long("upd.asked", 0) < 86400000L) return; store.Set("upd.asked", Store.Now); notice.Ask("Quiet Owl " + upd.Version + " is ready to install", "Update now", UpdateNow, "What's new", () => Page("update", true)); Arrange(); notice.BringToFront(); }
        void UpdateNow() { store.Set("reopen", true); if (!upd.Run(true)) { store.Set("reopen", null); Tell("The update could not start. It will be downloaded again.", null, null); upd.Version = null; store.Set("upd.checked", 0); return; } installing = true; Close(); }
        void UpdateLater() { store.Set("upd.since", Store.Now); store.Set("upd.asked", Store.Now); notice.Visible = false; }
    }
}
