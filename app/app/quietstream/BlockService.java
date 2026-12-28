package app.quietstream;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import app.quietstream.core.Certs;
import app.quietstream.core.Dns;
import app.quietstream.core.Engine;
import app.quietstream.core.Proxy;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLSocketFactory;

/** On-device filter for other browsers. Nothing is sent to a remote VPN server. */
public class BlockService extends VpnService {
    static final String[] BROWSERS = {"com.android.chrome", "com.chrome.beta", "com.brave.browser", "com.brave.browser_beta", "com.opera.browser",
            "com.opera.browser.beta", "com.opera.mini.native", "com.opera.gx", "com.microsoft.emmx", "com.sec.android.app.sbrowser", "com.vivaldi.browser"};
    static volatile BlockService running;
    static volatile String error;

    private ParcelFileDescriptor tun;
    private Proxy proxy;
    private ThreadPoolExecutor pool;
    private FileOutputStream out;
    private volatile List<InetAddress> dns;
    private volatile long dnsAt;

    static void settingsChanged() { BlockService s = running; if (s != null) s.configureLater(); }
    static void engineChanged() {
        final BlockService s = running;
        if (s != null) App.me.ui.post(new Runnable() { public void run() { s.startService(new Intent(s, BlockService.class).setAction("restart")); } });
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        if ("stop".equals(a)) { halt(); return START_NOT_STICKY; }
        if ("restart".equals(a)) close();
        try { startForeground(1, notification()); }
        catch (RuntimeException e) { stopSelf(); return START_NOT_STICKY; }   // Android refused a background restart
        if (tun == null) new Thread("qs-start") { public void run() { App.me.await(); begin(); } }.start();
        return START_STICKY;
    }

    @Override public void onRevoke() { halt(); }
    @Override public void onDestroy() { close(); super.onDestroy(); }

    private void halt() { close(); stopForeground(true); stopSelf(); }

    private synchronized void close() {
        running = null;
        if (proxy != null) proxy.stop();
        proxy = null;
        try { if (tun != null) tun.close(); } catch (Exception e) { /* closing anyway */ }
        tun = null;
        if (pool != null) pool.shutdownNow();
        pool = null;
    }

    private synchronized void begin() {
        if (tun != null) return;
        error = null;
        try {
            final App app = App.me;
            Engine e = app.engine;
            if (e == null) throw new Exception(app.problem);
            proxy = new Proxy(e, app.page, (SSLSocketFactory) SSLSocketFactory.getDefault(), new Proxy.Listener() {
                public void event(String h, String w) { app.note(h, w); }
            });
            configure();
            int port = proxy.start();
            Builder b = new Builder().setSession("Quiet Owl").addAddress("10.111.222.1", 32).addDnsServer("10.111.222.2")
                    .addRoute("10.111.222.2", 32).setBlocking(true).setMtu(1500);
            b.allowFamily(android.system.OsConstants.AF_INET).allowFamily(android.system.OsConstants.AF_INET6);
            Builder.class.getMethod("setHttpProxy", ProxyInfo.class).invoke(b, ProxyInfo.buildDirectProxy("127.0.0.1", port));
            Builder.class.getMethod("setMetered", boolean.class).invoke(b, false);
            if (app.prefs().getBoolean("whole", false)) b.addDisallowedApplication(getPackageName());
            else {
                int n = 0;
                for (String p : BROWSERS) try { b.addAllowedApplication(p); n++; } catch (PackageManager.NameNotFoundException x) { /* not installed */ }
                if (n == 0) throw new Exception("No supported browser was found on this phone.");
            }
            tun = b.establish();
            if (tun == null) throw new Exception("Android did not give permission for the local VPN.");
            pool = new ThreadPoolExecutor(2, 32, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(500));
            pool.setCorePoolSize(8);
            out = new FileOutputStream(tun.getFileDescriptor());
            running = this;
            final ParcelFileDescriptor t = tun;
            new Thread("qs-tun") { public void run() { loop(t); } }.start();
        } catch (Exception x) {
            Throwable c = x.getCause() != null ? x.getCause() : x;
            error = c.getMessage() == null ? c.toString() : c.getMessage();
            App.me.ui.post(new Runnable() { public void run() { halt(); } });
        }
    }

    private void configureLater() { new Thread() { public void run() { try { configure(); } catch (Exception e) { error = e.getMessage(); } } }.start(); }

    private void configure() throws Exception {
        App a = App.me;
        Certs c = a.prefs().getBoolean("full", false) && a.certInstalled() ? a.certs() : null;
        Proxy p = proxy;
        if (p != null) p.configure(c, a.set("clean"));
    }

    // ---------------------------------------------------------------- lookups

    private void loop(ParcelFileDescriptor t) {
        FileInputStream in = new FileInputStream(t.getFileDescriptor());
        byte[] b = new byte[32767];
        try {
            while (running == this && tun == t) {
                int n = in.read(b);
                if (n <= 0) continue;
                final int off = Dns.payload(b, n);
                if (off < 0) continue;
                final byte[] p = java.util.Arrays.copyOf(b, n);
                try { pool.execute(new Runnable() { public void run() { answer(p, off); } }); } catch (RuntimeException e) { /* busy or stopping */ }
            }
        } catch (Exception e) { /* tunnel closed */ }
    }

    private void answer(byte[] p, int off) {
        try {
            String host = Dns.question(p, off, p.length);
            if (host == null) return;
            if (!host.equals("imasdk.googleapis.com") && App.me.engine.hostBlocked(host)) {
                App.me.note(host, "blocked");
                byte[] r = Dns.blocked(p, off, p.length);
                send(Dns.reply(p, r, r.length));
                return;
            }
            byte[] r = new byte[4096];
            for (InetAddress s : servers()) {
                DatagramSocket d = new DatagramSocket();
                try {
                    d.setSoTimeout(3000);
                    d.connect(s, 53);
                    d.send(new DatagramPacket(p, off, p.length - off));
                    DatagramPacket a = new DatagramPacket(r, r.length);
                    d.receive(a);
                    if (a.getLength() < 12 || r[0] != p[off] || r[1] != p[off + 1]) continue;
                    send(Dns.reply(p, r, a.getLength()));
                    return;
                } catch (Exception e) { /* try the next server */ } finally { d.close(); }
            }
        } catch (Exception e) { /* the app asks again */ }
    }

    private void send(byte[] b) throws Exception { FileOutputStream o = out; synchronized (o) { o.write(b); } }

    /** The network's own lookup servers first, so hostel and office Wi-Fi keep working. */
    private List<InetAddress> servers() throws Exception {
        List<InetAddress> l = dns;
        if (l != null && System.currentTimeMillis() - dnsAt < 10000) return l;
        l = new ArrayList<InetAddress>();
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        Network n = cm.getActiveNetwork();
        LinkProperties lp = n == null ? null : cm.getLinkProperties(n);
        if (lp != null) for (InetAddress a : lp.getDnsServers()) if (!a.getHostAddress().startsWith("10.111.222.")) l.add(a);
        l.add(InetAddress.getByName("1.1.1.1"));
        dns = l;
        dnsAt = System.currentTimeMillis();
        return l;
    }

    // ---------------------------------------------------------------- notification

    private Notification notification() {
        int im = PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, BlockerActivity.class), im);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, BlockService.class).setAction("stop"), im);
        Notification.Builder b;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel("on", "Browser blocker", 2);
            NotificationManager.class.getMethod("createNotificationChannel", NotificationChannel.class).invoke(nm, ch);
            b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, "on");
        } catch (Exception e) { b = new Notification.Builder(this); }
        return b.setSmallIcon(R.drawable.ic_shield).setContentTitle("Browser blocker is on").setContentText("Filtering on this phone").setOngoing(true)
                .setContentIntent(open).addAction(new Notification.Action.Builder(0, "Turn off", stop).build()).build();
    }
}
