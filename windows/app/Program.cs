using System;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

[assembly: System.Runtime.Versioning.TargetFramework(".NETFramework,Version=v4.7.2")]      // without it Windows Forms ignores the scaling setting in app.config
[assembly: System.Reflection.AssemblyTitle("Quiet Owl")]
[assembly: System.Reflection.AssemblyProduct("Quiet Owl")]
[assembly: System.Reflection.AssemblyCompany("AYK Dev Arena")]
[assembly: System.Reflection.AssemblyDescription("A quiet browser that blocks ads, trackers and scams")]
[assembly: System.Reflection.AssemblyVersion("1.6.0.0")]
[assembly: System.Reflection.AssemblyFileVersion("1.6.0.0")]
[assembly: System.Reflection.AssemblyCopyright("GPL-3.0")]

namespace QuietOwl {
    static class Program {
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern IntPtr SendMessage(IntPtr h, int m, IntPtr w, ref MainForm.COPY l);
        [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr h);

        [STAThread] static void Main(string[] a) {
            if (a.Contains("--unregister")) { Unregister(); return; }
            // Files are being replaced right now: step aside at once, and the installer opens Quiet Owl when it is done.
            Mutex setup; if (Mutex.TryOpenExisting("QuietOwlSetup", out setup)) { setup.Dispose(); using (var r = Registry.CurrentUser.CreateSubKey(@"Software\Quiet Owl")) r.SetValue("Reopen", 1); return; }
            string at = AppDomain.CurrentDomain.BaseDirectory; if (new[] { "Microsoft.Web.WebView2.Core.dll", "Microsoft.Web.WebView2.WinForms.dll", "WebView2Loader.dll", @"data\lists.txt", @"data\pages\app.html" }.Any(x => !File.Exists(Path.Combine(at, x)))) { MessageBox.Show("Some of Quiet Owl's files are missing. Please install it again. Your bookmarks and settings are kept.", "Quiet Owl", MessageBoxButtons.OK, MessageBoxIcon.Warning); return; }
            Start(a);
        }
        /** Apart from Main, so nothing of the browser is loaded before the checks above. */
        [System.Runtime.CompilerServices.MethodImpl(System.Runtime.CompilerServices.MethodImplOptions.NoInlining)] static void Start(string[] a) {
            bool test = false, look = false;
#if SELFTEST
            test = a.Contains("--selftest"); look = a.Contains("--look");
#endif
            string home = AppDomain.CurrentDomain.BaseDirectory, data = Path.Combine(home, "data"), mine = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Quiet Owl");
            if (test) mine = Path.Combine(Path.GetTempPath(), "QuietOwlTest" + Process.GetCurrentProcess().Id); if (look) mine = a[a.Length - 1];
            try { Directory.CreateDirectory(mine); System.Runtime.ProfileOptimization.SetProfileRoot(mine); System.Runtime.ProfileOptimization.StartProfile("start.profile"); } catch (Exception) { /* only makes starting quicker */ }
            bool first; using (var one = new Mutex(true, test || look ? "QuietOwlTest" + Process.GetCurrentProcess().Id : "QuietOwlBrowser", out first)) {
                if (!first) { Hand(a.FirstOrDefault(x => !x.StartsWith("-")) ?? ""); return; }
                Application.EnableVisualStyles(); Application.SetCompatibleTextRenderingDefault(false);
                Application.ThreadException += (s, e) => Note(mine, e.Exception); AppDomain.CurrentDomain.UnhandledException += (s, e) => Note(mine, e.ExceptionObject as Exception);
                System.Net.ServicePointManager.SecurityProtocol = System.Net.SecurityProtocolType.Tls12 | (System.Net.SecurityProtocolType)12288;
                var st = new Store(mine); st.Tidy16(); var f = new MainForm(st, data, look);
#if SELFTEST
                if (test) SelfTest.Run(f, a.Length > 1 ? a[a.Length - 1] : home);
                if (look) SelfTest.Look(f, mine);
#endif
                Application.Run(f);
            }
        }
        /** Problems are written to a file on this PC and never sent anywhere. */
        static void Note(string dir, Exception e) { try { File.AppendAllText(Path.Combine(dir, "problems.txt"), DateTime.Now + "  " + MainForm.VERSION + "\r\n" + e + "\r\n\r\n"); } catch (Exception) { } }
        static void Hand(string u) {
            foreach (var p in Process.GetProcessesByName(Process.GetCurrentProcess().ProcessName)) if (p.MainWindowHandle != IntPtr.Zero && p.Id != Process.GetCurrentProcess().Id) {
                IntPtr s = Marshal.StringToHGlobalUni(u); var c = new MainForm.COPY { id = (IntPtr)0x514F, len = (u.Length + 1) * 2, data = s }; SetForegroundWindow(p.MainWindowHandle); SendMessage(p.MainWindowHandle, 0x4A, IntPtr.Zero, ref c); Marshal.FreeHGlobal(s); return;
            }
        }

        const string ROOT = @"Software\Clients\StartMenuInternet\QuietOwl";
        /** Lets Windows offer Quiet Owl as the default browser. For this Windows user only, and only when they ask for it in Settings. */
        public static void Register(string exe) {
            string run = "\"" + exe + "\" \"%1\"", icon = exe + ",0"; Action<string, string, string> set = (k, n, v) => { using (var r = Registry.CurrentUser.CreateSubKey(k)) r.SetValue(n, v); };
            set(@"Software\Classes\QuietOwlURL", "", "Quiet Owl"); set(@"Software\Classes\QuietOwlURL", "URL Protocol", ""); set(@"Software\Classes\QuietOwlURL\DefaultIcon", "", icon); set(@"Software\Classes\QuietOwlURL\shell\open\command", "", run);
            set(ROOT, "", "Quiet Owl"); set(ROOT + @"\DefaultIcon", "", icon); set(ROOT + @"\shell\open\command", "", "\"" + exe + "\"");
            string c = ROOT + @"\Capabilities"; set(c, "ApplicationName", "Quiet Owl"); set(c, "ApplicationIcon", icon); set(c, "ApplicationDescription", "A quiet browser that blocks ads, trackers and scams"); foreach (string s in new[] { "http", "https" }) set(c + @"\URLAssociations", s, "QuietOwlURL"); foreach (string s in new[] { ".htm", ".html" }) set(c + @"\FileAssociations", s, "QuietOwlURL");
            set(@"Software\RegisteredApplications", "Quiet Owl", c);
        }
        public static void Unregister() {
            Registry.CurrentUser.DeleteSubKeyTree(@"Software\Classes\QuietOwlURL", false); Registry.CurrentUser.DeleteSubKeyTree(ROOT, false); using (var r = Registry.CurrentUser.OpenSubKey(@"Software\RegisteredApplications", true)) if (r != null) r.DeleteValue("Quiet Owl", false);
        }
    }
}
