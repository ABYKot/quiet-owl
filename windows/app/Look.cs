using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.IO;
using System.Linq;
using System.Net;
using System.Security.Cryptography;
using System.Threading.Tasks;

namespace QuietOwl {
    /**
     * Colours taken from the wallpaper. Every colour keeps the brightness of the one it replaces and only its hue changes,
     * so text stays exactly as readable as in the standard theme. Look.java in the Android app does the same sums.
     */
    static class Look {
        /** What a picture is like: hue in degrees, or -1 when it has no clear colour, and brightness from 0 to 1. */
        public struct Mood { public int Hue; public double Light; }

        public static Mood Read(int[] px) {
            var h = new double[36]; double light = 0, all = 0;
            foreach (int c in px) {
                double r = (c >> 16 & 255) / 255.0, g = (c >> 8 & 255) / 255.0, b = (c & 255) / 255.0, hi = Math.Max(r, Math.Max(g, b)), lo = Math.Min(r, Math.Min(g, b)), d = hi - lo;
                light += .299 * r + .587 * g + .114 * b; if (d < .04) continue;
                double w = d * d / hi * (.3 + hi), a = hi == r ? (g - b) / d : hi == g ? 2 + (b - r) / d : 4 + (r - g) / d; h[((int)Math.Floor(a * 6) % 36 + 36) % 36] += w; all += w;
            }
            var m = new Mood { Hue = -1, Light = px.Length == 0 ? 0 : light / px.Length }; if (px.Length == 0 || all / px.Length < .012) return m;
            int best = 0; double top = -1; for (int i = 0; i < 36; i++) { double s = h[i] * 2 + h[(i + 1) % 36] + h[(i + 35) % 36]; if (s > top) { top = s; best = i; } }
            double p = h[(best + 35) % 36], q = h[best], n = h[(best + 1) % 36]; m.Hue = ((int)Math.Round(best * 10 + 5 + 10 * (n - p) / Math.Max(1e-9, p + q + n)) + 360) % 360; return m;
        }
        public static Mood Read(string file) {
            using (var i = Image.FromFile(file)) using (var b = new Bitmap(48, 48, PixelFormat.Format32bppRgb)) {
                using (var g = Graphics.FromImage(b)) { g.InterpolationMode = System.Drawing.Drawing2D.InterpolationMode.HighQualityBilinear; g.DrawImage(i, 0, 0, 48, 48); }
                var px = new int[48 * 48]; for (int y = 0; y < 48; y++) for (int x = 0; x < 48; x++) px[y * 48 + x] = b.GetPixel(x, y).ToArgb(); return Read(px);
            }
        }

        static double Lin(double v) { return v <= .04045 ? v / 12.92 : Math.Pow((v + .055) / 1.055, 2.4); }
        public static double Lum(int c) { return .2126 * Lin((c >> 16 & 255) / 255.0) + .7152 * Lin((c >> 8 & 255) / 255.0) + .0722 * Lin((c & 255) / 255.0); }
        static int Hsl(double h, double s, double l) {
            double a = s * Math.Min(l, 1 - l); Func<double, int> f = n => { double k = (n + h / 30) % 12; return (int)Math.Round(255 * (l - a * Math.Max(-1, Math.Min(k - 3, Math.Min(9 - k, 1))))); };
            return f(0) << 16 | f(8) << 8 | f(4);
        }
        /** The colour with this hue and strength that is as bright as the given one. */
        public static int Tone(int hue, double s, int like) {
            if (hue < 0) return like; double want = Lum(like), lo = 0, hi = 1; for (int i = 0; i < 20; i++) { double l = (lo + hi) / 2; if (Lum(Hsl(hue, s, l)) < want) lo = l; else hi = l; }
            return Hsl(hue, s, hi);
        }
    }

    /** Free pictures in 4K. Small previews come with the app; the full picture is fetched only when someone picks it. */
    sealed class Pictures {
        public sealed class Pic { public string id, name, by, from, sum; public int size; public bool have; }
        public string Base = "https://ayk-arena.github.io/quiet-owl/wall/";
        public readonly List<Pic> All = new List<Pic>(); public string Busy; readonly string dir, pages; readonly Store store;
        public Pictures(Store s, string data) {
            store = s; pages = Path.Combine(data, "pages", "wall"); dir = Path.Combine(s.Dir, "walls");
            try { foreach (Dictionary<string, object> x in (object[])s.Parse(File.ReadAllText(Path.Combine(pages, "hd.json")))) All.Add(new Pic { id = (string)x["id"], name = (string)x["name"], by = (string)x["by"], from = (string)x["from"], sum = (string)x["pc"], size = Convert.ToInt32(x["pcsize"]) }); } catch (Exception) { /* only the drawn ones */ }
        }
        /** The file behind a wallpaper, or null. */
        public string Find(string id) {
            if (string.IsNullOrEmpty(id) || !System.Text.RegularExpressions.Regex.IsMatch(id, "^[a-z]+$")) return null;
            string f = id == "own" ? Path.Combine(store.Dir, "wall.jpg") : All.Any(x => x.id == id) ? Path.Combine(dir, id + ".jpg") : Path.Combine(pages, id + ".jpg"); return File.Exists(f) ? f : null;
        }
        public List<Pic> List() { foreach (var p in All) p.have = Find(p.id) != null; return All; }
        /** Null when it worked, otherwise a sentence for the person. */
        public Task<string> Fetch(Pic p) {
            Busy = p.id; return Task.Run(() => {
                try {
                    var r = (HttpWebRequest)WebRequest.Create(Base + p.id + "-pc.jpg"); r.UserAgent = "QuietOwl"; r.Timeout = r.ReadWriteTimeout = 30000; byte[] b;
                    using (var a = r.GetResponse()) using (var s = a.GetResponseStream()) using (var m = new MemoryStream()) { var k = new byte[65536]; int n; while ((n = s.Read(k, 0, k.Length)) > 0) { m.Write(k, 0, n); if (m.Length > 12000000) throw new IOException("too large"); } b = m.ToArray(); }
                    using (var h = SHA256.Create()) if (BitConverter.ToString(h.ComputeHash(b)).Replace("-", "").ToLowerInvariant() != p.sum) return "The picture was damaged on the way. Please try again.";
                    Directory.CreateDirectory(dir); string f = Path.Combine(dir, p.id + ".jpg"); File.WriteAllBytes(f + ".new", b); if (File.Exists(f)) File.Delete(f); File.Move(f + ".new", f); return null;
                } catch (WebException) { return "Could not get the picture. Check your connection."; } catch (Exception) { return "Could not save the picture"; } finally { Busy = null; }
            });
        }
    }

    sealed partial class MainForm {
        internal Pictures pics;
        /** Reads the chosen wallpaper's colours once and remembers them. */
        void WallMood() {
            string w = store.Str("wall", ""), f = pics.Find(w); if (f == null) { if (w != "") store.Set("wall", null); store.Set("wall.mood", null); return; }
            string key = w + " " + File.GetLastWriteTimeUtc(f).Ticks; if (store.Str("wall.mood", "").StartsWith(key + " ")) return;
            try { var m = Look.Read(f); store.Set("wall.mood", key + " " + m.Hue + " " + (int)Math.Round(m.Light * 100)); } catch (Exception) { store.Set("wall.mood", null); }
        }
        /** Applies a wallpaper everywhere: colours, window and every open page of our own. */
        void Wall(string id) { store.Set("wall", id); WallMood(); Restyle(); Own_(); }
        /** Keeps a copy of the person's own photo: upright, no larger than a 4K screen, and without the place and time stored in it. */
        internal void OwnPhoto(string file) {
            string to = Path.Combine(store.Dir, "wall.jpg");
            using (var i = Image.FromFile(file)) {
                if (i.PropertyIdList.Contains(0x112)) { int e = i.GetPropertyItem(0x112).Value[0]; if (e == 3) i.RotateFlip(RotateFlipType.Rotate180FlipNone); else if (e == 6) i.RotateFlip(RotateFlipType.Rotate90FlipNone); else if (e == 8) i.RotateFlip(RotateFlipType.Rotate270FlipNone); }
                double k = Math.Min(1, 3840.0 / Math.Max(i.Width, i.Height)); int w = Math.Max(1, (int)(i.Width * k)), h = Math.Max(1, (int)(i.Height * k));
                using (var b = new Bitmap(w, h, PixelFormat.Format24bppRgb)) {
                    using (var g = Graphics.FromImage(b)) { g.Clear(Color.White); g.InterpolationMode = System.Drawing.Drawing2D.InterpolationMode.HighQualityBicubic; g.PixelOffsetMode = System.Drawing.Drawing2D.PixelOffsetMode.HighQuality; g.DrawImage(i, 0, 0, w, h); }
                    using (var q = new EncoderParameters(1)) { q.Param[0] = new EncoderParameter(System.Drawing.Imaging.Encoder.Quality, 90L); b.Save(to + ".new", ImageCodecInfo.GetImageEncoders().First(x => x.FormatID == ImageFormat.Jpeg.Guid), q); }
                }
            }
            if (File.Exists(to)) File.Delete(to); File.Move(to + ".new", to); Wall("own");
        }
        /** Changes when the own photo does, so an open page never keeps showing the old one. */
        long OwnStamp() { string f = Path.Combine(store.Dir, "wall.jpg"); return File.Exists(f) ? File.GetLastWriteTimeUtc(f).Ticks / 10000 : 0; }
        void Own_() { foreach (Tab t in tabs) if (t != null && t.Core != null && t.Own) t.Core.PostWebMessageAsJson("{\"page\":\"again\"}"); }
        async void PickWall(string id, Action again) {
            var p = pics.All.Find(x => x.id == id); if (id != "" && p == null && pics.Find(id) == null) return;
            if (p != null && pics.Find(id) == null) { if (pics.Busy != null) return; var f = pics.Fetch(p); again(); string e = await f; if (IsDisposed) return; if (e != null) { again(); Tell(e, null, null); return; } }
            Wall(id == "" ? null : id);
        }
        internal static string Css(Color c) { return "#" + (c.ToArgb() & 0xffffff).ToString("x6"); }
    }
}
