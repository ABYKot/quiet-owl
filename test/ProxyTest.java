import app.quietstream.core.*; import app.quietstream.core.Proxy;
import com.sun.net.httpserver.*;
import java.io.*; import java.net.*; import java.nio.file.*; import java.security.KeyStore; import java.util.*; import javax.net.ssl.*;
import java.util.zip.*;
public class ProxyTest {
  static void site(String ip, SSLContext c, final Map<String,String> pages, final String host) throws Exception {
    HttpsServer s=HttpsServer.create(new InetSocketAddress(ip,443),0); s.setHttpsConfigurator(new HttpsConfigurator(c));
    s.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
    s.createContext("/",new HttpHandler(){public void handle(HttpExchange x)throws IOException{
      String p=x.getRequestURI().getPath(); byte[] up=x.getRequestBody().readAllBytes(); String b=pages.get(p); byte[] d; Headers h=x.getResponseHeaders();
      if(p.equals("/echo")) d=up; else if(p.equals("/big")) { d=new byte[5000000]; Arrays.fill(d,(byte)'z'); } else if(b==null){ x.sendResponseHeaders(404,-1); return; } else d=b.getBytes("UTF-8");
      if(p.startsWith("/csp-nonce")) h.set("Content-Security-Policy","script-src 'nonce-abc123' https:; default-src 'self'");
      if(p.startsWith("/csp-hash")) h.set("Content-Security-Policy","default-src 'self' https:; object-src 'none'");
      h.set("Content-Type",p.endsWith(".js")?"text/javascript":p.equals("/big")||p.equals("/echo")?"application/octet-stream":"text/html; charset=utf-8");
      if(p.equals("/")&&String.valueOf(x.getRequestHeaders().getFirst("Accept-Encoding")).contains("gzip")){ ByteArrayOutputStream o=new ByteArrayOutputStream(); GZIPOutputStream g=new GZIPOutputStream(o); g.write(d); g.close(); d=o.toByteArray(); h.set("Content-Encoding","gzip"); x.sendResponseHeaders(200,0);} else x.sendResponseHeaders(200,d.length);
      x.getResponseBody().write(d); x.close(); }});
    s.start(); }
  public static void main(String[] a) throws Exception {
    Files.createDirectories(Paths.get("/tmp/pt")); new File("/tmp/pt/ca.p12").delete(); new File("/tmp/pt/up.p12").delete();
    final Certs up=new Certs(new File("/tmp/pt/up.p12")), mine=new Certs(new File("/tmp/pt/ca.p12")), evil=new Certs(new File("/tmp/pt/evil"+System.nanoTime()+".p12"));
    Files.write(Paths.get("/tmp/pt/ca.pem"),mine.pem().getBytes()); Files.write(Paths.get("/tmp/pt/up.pem"),up.pem().getBytes());
    Engine e=EngineTest.load();
    List<String> more=new ArrayList<String>(); more.add("stream.test##+js(set, adblockOn, false)\nplayer.test##+js(set, embedOn, false)\nstream.test##.promo-box\n"); e.load(more);
    Engine.Source src=new Engine.Source(){public InputStream open(String x)throws IOException{return new FileInputStream("assets/"+x);}};
    String html=new String(Files.readAllBytes(Paths.get("test/site.html")),"UTF-8");
    Map<String,String> pg=new HashMap<String,String>(); pg.put("/",html); pg.put("/csp-nonce",html.replace("<script","<script nonce=abc123")); pg.put("/csp-hash","<!doctype html><title>h</title><p class='promo-box'>x</p><script src=/s.js></script>"); pg.put("/s.js","document.title='S'+window.adblockOn+getComputedStyle(document.querySelector('.promo-box')).display");
    site("127.0.0.2",up.contextFor("stream.test"),pg,"stream.test");
    Map<String,String> pl=new HashMap<String,String>(); pl.put("/e","<!doctype html><script>parent.postMessage('embed:'+window.embedOn,'*')</script>"); site("127.0.0.3",up.contextFor("player.test"),pl,"player.test");
    Map<String,String> bk=new HashMap<String,String>(); bk.put("/","<title>bank</title>"); site("127.0.0.4",up.contextFor("mybank.test"),bk,"mybank.test");
    site("127.0.0.5",evil.contextFor("evil.test"),bk,"evil.test"); site("127.0.0.6",up.contextFor("other.test"),bk,"x");
    KeyStore ts=KeyStore.getInstance("PKCS12"); ts.load(null,null); ts.setCertificateEntry("u",up.ca); TrustManagerFactory tf=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tf.init(ts); SSLContext oc=SSLContext.getInstance("TLS"); oc.init(null,tf.getTrustManagers(),null);
    Page page=new Page(e,src);
    Set<String> cl=new HashSet<String>(Arrays.asList("stream.test","mybank.test","evil.test","wrongname.test"));
    Proxy.Listener l=new Proxy.Listener(){public void event(String h,String w){System.out.println("EV "+w+" "+h);}};
    Proxy on=new Proxy(e,page,oc.getSocketFactory(),l); on.configure(mine,cl); int p1=on.start();
    Proxy off=new Proxy(e,page,oc.getSocketFactory(),l); off.configure(null,cl); int p2=off.start();
    Files.write(Paths.get("/tmp/pt/browser.js"),page.browserScript("QBR").getBytes("UTF-8")); Files.write(Paths.get("/tmp/pt/cfg.json"),page.config("https://stream.test/","stream.test").getBytes("UTF-8"));
    Files.write(Paths.get("/tmp/pt/yt.json"),page.config("https://www.youtube.com/","www.youtube.com").getBytes("UTF-8"));
    // DNS packets
    byte[] q={0x12,0x34,1,0,0,1,0,0,0,0,0,0,3,'a','d','s',3,'c','o','m',0,0,1,0,1}; byte[] pk=new byte[28+q.length]; pk[0]=0x45;pk[9]=17;pk[12]=10;pk[13]=111;pk[14]=(byte)222;pk[15]=1;pk[16]=10;pk[17]=111;pk[18]=(byte)222;pk[19]=2;pk[20]=0x30;pk[21]=0x39;pk[23]=53; System.arraycopy(q,0,pk,28,q.length);
    int off2=Dns.payload(pk,pk.length); byte[] an=Dns.blocked(pk,off2,pk.length); Files.write(Paths.get("/tmp/pt/dns.bin"),Dns.reply(pk,an,an.length)); System.out.println("dnsq "+Dns.question(pk,off2,pk.length));
    System.out.println("READY "+p1+" "+p2); System.out.flush(); Thread.sleep(Long.parseLong(a[0])*1000); System.exit(0);
  }
}
