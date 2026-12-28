package app.quietstream.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Proxy that listens on this device only. Traffic is passed through untouched (still encrypted) except for
 * ad servers, which get a stand-in answer, and sites the user picked, whose pages are cleaned.
 */
public final class Proxy {
    public interface Listener { void event(String host, String what); }   // what: blocked, cleaned, passed

    private static final int MAX_HTML = 6 * 1024 * 1024;
    /** Ad script hosts that need an answer rather than a refusal. */
    private static final Set<String> STAND_IN = Collections.singleton("imasdk.googleapis.com");

    private final Engine engine;
    private final Page page;
    private final Listener listener;
    private volatile Certs certs;                 // null = encrypted traffic is never opened
    private volatile Set<String> clean = Collections.emptySet();
    private final Set<String> frames = Collections.synchronizedSet(new HashSet<String>());
    private final SSLSocketFactory out;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(4, 400, 30, TimeUnit.SECONDS, new SynchronousQueue<Runnable>());
    private ServerSocket server;
    private final Set<Socket> open = Collections.synchronizedSet(new HashSet<Socket>());

    public Proxy(Engine e, Page p, SSLSocketFactory upstream, Listener l) { engine = e; page = p; out = upstream; listener = l; }

    public void configure(Certs c, Set<String> cleanSites) { certs = c; clean = new HashSet<String>(cleanSites); frames.clear(); }

    public int start() throws IOException {
        server = new ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread("qs-accept") {
            public void run() {
                while (!server.isClosed()) {
                    try {
                        final Socket s = server.accept();
                        try { pool.execute(new Runnable() { public void run() { serve(s); } }); }
                        catch (RuntimeException e) { shut(s); }
                    } catch (IOException e) { if (server.isClosed()) return; }
                }
            }
        };
        t.setDaemon(true);
        t.start();
        return server.getLocalPort();
    }

    public void stop() {
        try { server.close(); } catch (IOException e) { /* closing anyway */ }
        for (Socket s : open.toArray(new Socket[0])) shut(s);
        pool.shutdownNow();
    }

    private void shut(Socket s) { if (s == null) return; open.remove(s); try { s.close(); } catch (IOException e) { /* closing anyway */ } }

    // ---------------------------------------------------------------- message parts

    static final class Msg {
        String line;
        final List<String[]> h = new ArrayList<String[]>();
        String get(String n) { for (String[] x : h) if (x[0].equalsIgnoreCase(n)) return x[1]; return null; }
        List<String> all(String n) { List<String> l = new ArrayList<String>(); for (String[] x : h) if (x[0].equalsIgnoreCase(n)) l.add(x[1]); return l; }
        void del(String n) { for (int i = h.size() - 1; i >= 0; i--) if (h.get(i)[0].equalsIgnoreCase(n)) h.remove(i); }
        void set(String n, String v) { del(n); h.add(new String[]{n, v}); }
        boolean has(String n, String v) { String x = get(n); return x != null && x.toLowerCase(Locale.ROOT).contains(v); }
        void write(OutputStream o) throws IOException {
            StringBuilder b = new StringBuilder(line).append("\r\n");
            for (String[] x : h) b.append(x[0]).append(": ").append(x[1]).append("\r\n");
            o.write(b.append("\r\n").toString().getBytes("ISO-8859-1"));
        }
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(80);
        for (int c; (c = in.read()) >= 0; ) {
            if (c == '\n') { String s = b.toString("ISO-8859-1"); return s.endsWith("\r") ? s.substring(0, s.length() - 1) : s; }
            b.write(c);
            if (b.size() > 131072) throw new IOException("line too long");
        }
        if (b.size() > 0) throw new EOFException();
        return null;
    }

    private static Msg read(InputStream in) throws IOException {
        Msg m = new Msg();
        m.line = line(in);
        if (m.line != null && m.line.isEmpty()) m.line = line(in);
        if (m.line == null) return null;
        for (String s; (s = line(in)) != null && !s.isEmpty(); ) {
            int c = s.indexOf(':');
            if (c <= 0 || s.charAt(c - 1) == ' ') throw new IOException("bad header");
            if (m.h.size() > 300) throw new IOException("too many headers");
            m.h.add(new String[]{s.substring(0, c), s.substring(c + 1).trim()});
        }
        return m;
    }

    private static void copy(InputStream in, OutputStream o, long n) throws IOException {
        byte[] b = new byte[16384];
        while (n > 0) {
            int r = in.read(b, 0, (int) Math.min(b.length, n));
            if (r < 0) throw new EOFException();
            o.write(b, 0, r);
            n -= r;
            if (in.available() == 0) o.flush();
        }
    }

    private static void copyChunks(InputStream in, OutputStream o, boolean raw) throws IOException {
        while (true) {
            String s = line(in);
            if (s == null) throw new EOFException();
            int c = s.indexOf(';');
            long n;
            try { n = Long.parseLong((c < 0 ? s : s.substring(0, c)).trim(), 16); } catch (NumberFormatException e) { throw new IOException("bad chunk"); }
            if (n < 0) throw new IOException("bad chunk");
            if (raw) o.write((s + "\r\n").getBytes("ISO-8859-1"));
            if (n == 0) break;
            copy(in, o, n);
            line(in);
            if (raw) o.write(new byte[]{13, 10});
        }
        for (String t; (t = line(in)) != null; ) { if (raw) o.write((t + "\r\n").getBytes("ISO-8859-1")); if (t.isEmpty()) break; }
    }

    // ---------------------------------------------------------------- connections

    private Socket dial(String host, int port, boolean tls) throws IOException {
        IOException last = null;
        for (InetAddress a : InetAddress.getAllByName(host.startsWith("[") ? host.substring(1, host.length() - 1) : host)) {
            Socket s = new Socket();
            open.add(s);
            try {
                s.connect(new InetSocketAddress(a, port), 8000);
                s.setTcpNoDelay(true);
                if (!tls) return s;
                s.setSoTimeout(20000);
                SSLSocket x = (SSLSocket) out.createSocket(s, host, port, true);
                open.add(x);
                SSLParameters p = x.getSSLParameters();
                // the real site's certificate is fully checked, name included; if that cannot be switched on, do not connect
                try { SSLParameters.class.getMethod("setEndpointIdentificationAlgorithm", String.class).invoke(p, "HTTPS"); }
                catch (Exception e) { throw new IOException("name check unavailable"); }
                x.setSSLParameters(p);
                x.startHandshake();
                s.setSoTimeout(0);
                open.remove(s);
                return x;
            } catch (IOException e) { last = e; shut(s); }
        }
        throw last != null ? last : new IOException("no address");
    }

    private boolean cleaned(String host) {
        return !engine.isOff(host) && !Hosts.sensitive(host) && (Hosts.inSet(host, clean) || frames.contains(host));
    }

    private void serve(Socket c) {
        open.add(c);
        Socket up = null;
        try {
            c.setTcpNoDelay(true);
            c.setSoTimeout(120000);
            InputStream in = new BufferedInputStream(c.getInputStream(), 16384);
            Msg m = read(in);
            if (m == null) return;
            String[] p = m.line.split(" ");
            if (p.length != 3) return;
            if (!p[0].equals("CONNECT")) { exchange(c, in, m, null, 0); return; }
            int k = p[1].lastIndexOf(':');
            String host = p[1].substring(0, k).toLowerCase(Locale.ROOT);
            int port = Integer.parseInt(p[1].substring(k + 1));
            Certs cs = certs;
            boolean bad = port == 443 && engine.hostBlocked(host), stand = STAND_IN.contains(host);
            if (bad && cs == null && !stand || engine.threat(host)) {
                listener.event(host, "blocked");
                c.getOutputStream().write("HTTP/1.1 403 Blocked\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes());
                return;
            }
            boolean look = cs != null && port == 443 && (bad || stand || cleaned(host));
            if (!look) {
                up = dial(host, port, false);
                c.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes());
                listener.event(host, "passed");
                tunnel(c, in, up, up.getInputStream());
                return;
            }
            c.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes());
            // nothing may have been read past the CONNECT head yet: clients wait for the 200
            SSLSocket t = (SSLSocket) cs.contextFor(host).getSocketFactory().createSocket(c, host, port, true);
            open.add(t);
            try {
                t.setUseClientMode(false);
                t.startHandshake();
                InputStream tin = new BufferedInputStream(t.getInputStream(), 16384);
                Msg r = read(tin);
                if (r != null) exchange(t, tin, r, host, port);
            } finally { shut(t); }
        } catch (Exception e) {
            // a dropped connection is normal here; the browser retries
        } finally { shut(up); shut(c); }
    }

    private void tunnel(final Socket a, final InputStream ain, final Socket b, final InputStream bin) throws IOException {
        a.setSoTimeout(0);
        b.setSoTimeout(0);
        pool.execute(new Runnable() { public void run() { pump(ain, b); shut(b); shut(a); } });
        pump(bin, a);
    }

    private static void pump(InputStream in, Socket to) {
        try {
            OutputStream o = to.getOutputStream();
            byte[] b = new byte[32768];
            for (int n; (n = in.read(b)) >= 0; ) { o.write(b, 0, n); o.flush(); }
        } catch (IOException e) { /* other side closed */ }
    }

    /** Handles requests on one connection. tlsHost is null for plain http. */
    private void exchange(Socket c, InputStream in, Msg q, String tlsHost, int tlsPort) throws Exception {
        OutputStream o = new BufferedOutputStream(c.getOutputStream(), 32768);
        Socket up = null;
        InputStream uin = null;
        OutputStream uout = null;
        String upKey = null;
        try {
            for (; q != null; q = read(in)) {
                String[] p = q.line.split(" ");
                if (p.length != 3) return;
                String url, path, host;
                int port;
                if (tlsHost != null) {
                    host = tlsHost; port = tlsPort; path = p[1];
                    url = "https://" + host + path;
                } else {
                    url = p[1];
                    if (!url.toLowerCase(Locale.ROOT).startsWith("http://")) return;
                    int s = url.indexOf('/', 7);
                    String auth = s < 0 ? url.substring(7) : url.substring(7, s);
                    path = s < 0 ? "/" : url.substring(s);
                    host = Hosts.of(url);
                    int k = auth.lastIndexOf(':');
                    port = k > auth.lastIndexOf(']') ? Integer.parseInt(auth.substring(k + 1)) : 80;
                }
                String origin = q.get("Origin"), ref = q.get("Referer");
                String src = Hosts.of(ref != null ? ref : origin);
                String dest = q.get("Sec-Fetch-Dest");
                int type = Engine.typeOf(url, dest, q.get("Accept"));
                boolean ws = q.has("Upgrade", "websocket"), doc = type == Rule.DOC || dest == null && q.has("Accept", "text/html") && src.isEmpty();
                boolean off = engine.isOff(host);
                Engine.Verdict v = (doc || off) && !engine.threat(host) ? Engine.Verdict.ALLOW : engine.check(url, ws ? Rule.WS : type, src.isEmpty() ? null : src);
                boolean last = q.has("Connection", "close") || q.has("Proxy-Connection", "close");
                boolean chunked = q.has("Transfer-Encoding", "chunked");
                String cl = q.get("Content-Length");
                long len = cl == null || chunked ? 0 : Long.parseLong(cl.trim());

                if (v.blocked) {
                    OutputStream sink = new ByteArrayOutputStream() { public void write(byte[] b, int s, int n) { } public void write(int b) { } };
                    if (chunked) copyChunks(in, sink, false); else copy(in, sink, len);
                    listener.event(host, "blocked");
                    boolean pre = p[0].equals("OPTIONS");
                    Engine.StandIn s = engine.standIn(v.redirect, url, type);
                    Msg r = new Msg();
                    r.line = pre ? "HTTP/1.1 204 No Content" : "HTTP/1.1 200 OK";
                    if (!pre) { r.set("Content-Type", s.mime); r.set("Content-Length", "" + s.body.length); }
                    r.set("Access-Control-Allow-Origin", origin != null ? origin : "*");
                    if (origin != null) { r.set("Access-Control-Allow-Credentials", "true"); r.set("Vary", "Origin"); }
                    if (pre) {
                        r.set("Access-Control-Allow-Methods", "GET, POST, PUT, OPTIONS");
                        String rh = q.get("Access-Control-Request-Headers");
                        if (rh != null) r.set("Access-Control-Allow-Headers", rh);
                    }
                    r.set("Cross-Origin-Resource-Policy", "cross-origin");
                    r.set("Cache-Control", "no-store");
                    r.write(o);
                    if (!pre && !p[0].equals("HEAD")) o.write(s.body);
                    o.flush();
                    if (last) return;
                    continue;
                }

                boolean rewrite = (doc || type == Rule.FRAME) && !off && p[0].equals("GET") && (tlsHost != null ? cleaned(host) : cleaned(host));
                q.line = p[0] + " " + path + " HTTP/1.1";
                q.del("Proxy-Connection");
                q.del("Proxy-Authorization");
                q.del("Expect");
                if (rewrite) { q.set("Accept-Encoding", "gzip"); q.del("If-None-Match"); q.del("If-Modified-Since"); }
                if (!ws) q.set("Connection", "keep-alive");

                String key = host + ":" + port;
                boolean reused = up != null && key.equals(upKey);
                Msg r = null;
                for (int attempt = 0; r == null; attempt++) {
                    if (!reused || attempt > 0) {
                        shut(up);
                        try { up = dial(host, port, tlsHost != null); }
                        catch (IOException e) { fail(o, host, e); return; }
                        uin = new BufferedInputStream(up.getInputStream(), 32768);
                        uout = new BufferedOutputStream(up.getOutputStream(), 16384);
                        upKey = key;
                    }
                    try {
                        q.write(uout);
                        if (chunked) copyChunks(in, uout, true); else copy(in, uout, len);
                        uout.flush();
                        up.setSoTimeout(60000);
                        do { r = read(uin); } while (r != null && r.line.startsWith("HTTP/1.") && r.line.length() > 11 && r.line.charAt(9) == '1' && !r.line.startsWith("101", 9));
                        if (r == null) throw new EOFException();
                    } catch (IOException e) {
                        // a kept-alive connection the server had already closed: one fresh try, only when nothing was uploaded
                        if (!(reused && attempt == 0 && !chunked && len == 0)) throw e;
                    }
                }
                int code = Integer.parseInt(r.line.split(" ")[1]);
                r.del("Alt-Svc");
                if (code == 101) {
                    r.write(o);
                    o.flush();
                    tunnel(c, in, up, uin);
                    return;
                }
                boolean rchunk = r.has("Transfer-Encoding", "chunked"), empty = p[0].equals("HEAD") || code == 204 || code == 304;
                String rl = r.get("Content-Length");
                long n = rl == null ? -1 : Long.parseLong(rl.trim());
                boolean toEnd = !empty && !rchunk && n < 0, upClose = toEnd || r.has("Connection", "close") || r.line.startsWith("HTTP/1.0");
                r.line = "HTTP/1.1" + r.line.substring(8);
                r.del("Connection");
                r.del("Keep-Alive");

                String enc = r.get("Content-Encoding");
                if (rewrite && !empty && r.has("Content-Type", "text/html") && n <= MAX_HTML && !r.has("Content-Disposition", "attachment")
                        && (enc == null || enc.equalsIgnoreCase("gzip") || enc.equalsIgnoreCase("identity"))) {
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    if (rchunk) copyChunks(uin, b, false); else if (n >= 0) copy(uin, b, n); else drain(uin, b);
                    byte[] raw = b.toByteArray();
                    byte[] plain = enc != null && enc.equalsIgnoreCase("gzip") && raw.length > 0 ? Engine.bytes(new GZIPInputStream(new ByteArrayInputStream(raw))) : raw;
                    Page.Out w = page.inject(url, host, new String(plain, "ISO-8859-1"), r.all("Content-Security-Policy"));
                    for (String f : Page.frameHosts(w.html)) if (!Hosts.sensitive(f) && !engine.hostBlocked(f) && frames.size() < 500) frames.add(f);
                    r.del("Content-Security-Policy");
                    for (String x : w.csp) r.h.add(new String[]{"Content-Security-Policy", x});
                    byte[] body = w.html.getBytes("ISO-8859-1");
                    r.del("Transfer-Encoding");
                    r.del("Content-Encoding");
                    r.del("ETag");
                    r.set("Content-Length", "" + body.length);
                    listener.event(host, "cleaned");
                    r.write(o);
                    o.write(body);
                } else {
                    if (toEnd) r.set("Connection", "close");
                    r.write(o);
                    if (!empty) { if (rchunk) copyChunks(uin, o, true); else if (n >= 0) copy(uin, o, n); else drain(uin, o); }
                    if (toEnd) { o.flush(); return; }
                }
                o.flush();
                if (upClose) { shut(up); up = null; upKey = null; }
                if (last) return;
            }
        } finally { shut(up); }
    }

    private static void drain(InputStream in, OutputStream o) throws IOException {
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) >= 0; ) { o.write(b, 0, n); if (in.available() == 0) o.flush(); }
    }

    private static void fail(OutputStream o, String host, IOException e) throws IOException {
        String why = e instanceof javax.net.ssl.SSLException ? "This site's certificate could not be verified, so the page was not opened." : "The site could not be reached.";
        byte[] b = ("<!doctype html><meta name=viewport content='width=device-width'><body style='font:16px sans-serif;padding:32px'><h3>" + why + "</h3><p>" + host.replaceAll("[^a-z0-9.\\-]", "") + "</p>").getBytes("UTF-8");
        o.write(("HTTP/1.1 502 Bad Gateway\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes());
        o.write(b);
        o.flush();
    }
}
