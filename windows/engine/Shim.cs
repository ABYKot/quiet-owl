// The few Java library behaviours the shared engine relies on.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text;
using System.Text.RegularExpressions;

namespace QuietOwl.Core.J {
    public class JSet<T> : HashSet<T> {
        public JSet() { } public JSet(int n) { } public JSet(IEnumerable<T> s) : base(s) { }
        public bool add(T x) { return Add(x); } public bool contains(T x) { return Contains(x); } public bool remove(T x) { return Remove(x); }
        public void addAll(IEnumerable<T> s) { UnionWith(s); } public bool isEmpty() { return Count == 0; } public int size() { return Count; } public void clear() { Clear(); }
    }
    public class JList<T> : List<T> {
        public JList() { } public JList(int n) : base(n) { } public JList(IEnumerable<T> s) : base(s) { }
        public bool add(T x) { Add(x); return true; } public T get(int i) { return this[i]; } public T set(int i, T x) { T o = this[i]; this[i] = x; return o; }
        public T[] toArray(T[] like) { return ToArray(); } public T remove(int i) { T o = this[i]; RemoveAt(i); return o; } public bool contains(T x) { return Contains(x); } public bool isEmpty() { return Count == 0; } public int size() { return Count; }
    }
    public class JEntry<K, V> { readonly K k; readonly V v; public JEntry(K a, V b) { k = a; v = b; } public K getKey() { return k; } public V getValue() { return v; } }
    public class JMap<K, V> : Dictionary<K, V> {
        public JMap() { } public JMap(int n) : base(n / 2) { }
        public V get(K k) { V v; return k != null && TryGetValue(k, out v) ? v : default(V); }
        public V put(K k, V v) { V o = get(k); this[k] = v; return o; } public bool containsKey(K k) { return ContainsKey(k); } public IEnumerable<V> values() { return Values; }
        public IEnumerable<JEntry<K, V>> entrySet() { foreach (var e in this) yield return new JEntry<K, V>(e.Key, e.Value); }
    }
    public class Pattern {
        public const int CASE_INSENSITIVE = 1; readonly Regex r;
        Pattern(string s, int f) { r = new Regex(s, RegexOptions.CultureInvariant | RegexOptions.ECMAScript & 0 | (f == 1 ? RegexOptions.IgnoreCase : 0)); }
        public static Pattern compile(string s) { return new Pattern(s, 0); } public static Pattern compile(string s, int f) { return new Pattern(s, f); }
        public Matcher matcher(string s) { return new Matcher(r, s); }
    }
    public class Matcher { readonly Regex r; readonly string s; public Matcher(Regex a, string b) { r = a; s = b; } public bool find() { return r.IsMatch(s); } }
    public static class Locale { public static readonly object ROOT = null; }
    public static class IDN { public static string toUnicode(string s) { return new System.Globalization.IdnMapping().GetUnicode(s); } }
    public class InputStreamReader { public readonly Stream S; public InputStreamReader(Stream s, string enc) { S = s; } }
    public class BufferedReader { readonly StreamReader r; public BufferedReader(InputStreamReader i) { r = new StreamReader(i.S, Encoding.UTF8, false, 1 << 16); } public BufferedReader(InputStreamReader i, int n) : this(i) { } public string readLine() { return r.ReadLine(); } public void close() { r.Dispose(); } }
    public class ByteArrayOutputStream { readonly MemoryStream m = new MemoryStream(); public void write(byte[] b, int s, int n) { m.Write(b, s, n); } public byte[] toByteArray() { return m.ToArray(); } }
    public static class Arrays {
        public static JList<string> asList(params string[] a) { return new JList<string>(a); }
        public static long[] copyOf(long[] a, int n) { var b = new long[n]; Array.Copy(a, b, Math.Min(n, a.Length)); return b; }
        public static void sort(long[] a) { Array.Sort(a); } public static int binarySearch(long[] a, long x) { return Array.BinarySearch(a, x); }
    }
    public static class JString {
        public static string format(string f, int c) { return f.StartsWith("\\u") ? "\\u" + c.ToString("x4") : throw new FormatException(f); }
        public static string valueOf(object o) { return o == null ? "null" : o.ToString(); }
        public static string nfd(string s) { return s.Normalize(NormalizationForm.FormD); }
    }
    public static class Ext {
        static readonly Dictionary<string, Regex> cache = new Dictionary<string, Regex>();
        // Java and .NET write "no zero-width/bidi class" the same way, but Cntrl has another name here
        static Regex Re(string p) { lock (cache) { Regex r; if (!cache.TryGetValue(p, out r)) cache[p] = r = new Regex(p.Replace("\\p{Cntrl}", "\\x00-\\x1f\\x7f"), RegexOptions.CultureInvariant); return r; } }
        public static char charAt(this string s, int i) { return s[i]; }
        public static string substring(this string s, int a) { return s.Substring(a); }
        public static string substring(this string s, int a, int b) { return s.Substring(a, b - a); }
        public static int indexOf(this string s, string x) { return s.IndexOf(x, StringComparison.Ordinal); }
        public static int indexOf(this string s, string x, int i) { return i > s.Length ? -1 : s.IndexOf(x, Math.Max(0, i), StringComparison.Ordinal); }
        public static int indexOf(this string s, char x) { return s.IndexOf(x); }
        public static int indexOf(this string s, char x, int i) { return i >= s.Length ? -1 : s.IndexOf(x, Math.Max(0, i)); }
        public static int lastIndexOf(this string s, string x) { return s.LastIndexOf(x, StringComparison.Ordinal); }
        public static int lastIndexOf(this string s, char x) { return s.LastIndexOf(x); }
        public static int lastIndexOf(this string s, char x, int i) { return i < 0 || s.Length == 0 ? -1 : s.LastIndexOf(x, Math.Min(i, s.Length - 1)); }
        public static bool startsWith(this string s, string x) { return s.StartsWith(x, StringComparison.Ordinal); }
        public static bool startsWith(this string s, string x, int i) { return string.CompareOrdinal(s, i, x, 0, x.Length) == 0; }
        public static bool endsWith(this string s, string x) { return s.EndsWith(x, StringComparison.Ordinal); }
        public static bool contains(this string s, string x) { return s.IndexOf(x, StringComparison.Ordinal) >= 0; }
        public static bool equals(this string s, object x) { return s.Equals(x as string, StringComparison.Ordinal); }
        public static bool isEmpty(this string s) { return s.Length == 0; }
        public static string trim(this string s) { int a = 0, b = s.Length; while (a < b && s[a] <= ' ') a++; while (b > a && s[b - 1] <= ' ') b--; return s.Substring(a, b - a); }
        public static string toLowerCase(this string s, object l) { return s.ToLowerInvariant(); }
        public static string replace(this string s, string a, string b) { return s.Replace(a, b); }
        public static string replace(this string s, char a, char b) { return s.Replace(a, b); }
        public static string replaceAll(this string s, string p, string r) { return Re(p).Replace(s, r); }
        public static string replaceFirst(this string s, string p, string r) { return Re(p).Replace(s, r, 1); }
        public static bool matches(this string s, string p) { return Re("\\A(?:" + p + ")\\z").IsMatch(s); }
        public static string[] split(this string s, string p) { return split(s, p, 0); }
        public static string[] split(this string s, string p, int limit) {
            string[] a = limit > 0 ? Re(p).Split(s, limit) : Re(p).Split(s);
            if (limit == 0) { int n = a.Length; while (n > 1 && a[n - 1].Length == 0) n--; if (n < a.Length) Array.Resize(ref a, n); }
            return a;
        }
        public static StringBuilder append(this StringBuilder b, string s) { return b.Append(s); }
        public static StringBuilder append(this StringBuilder b, char s) { return b.Append(s); }
        public static StringBuilder append(this StringBuilder b, StringBuilder s) { return b.Append(s); }
        public static StringBuilder append(this StringBuilder b, string s, int a, int e) { return b.Append(s, a, e - a); }
        public static string toString(this object b) { return b.ToString(); }
        public static int read(this Stream s, byte[] b) { return s.Read(b, 0, b.Length); }
        public static void close(this Stream s) { s.Dispose(); }
    }
}
