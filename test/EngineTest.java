import app.quietstream.core.*;
import java.io.*; import java.util.*;
public class EngineTest {
  static int bad=0,n=0; static void ok(String m, boolean c){n++; if(!c){bad++;System.out.println("FAIL "+m);} }
  static Engine load() throws Exception { return load(null); }
  static Engine load(String extra) throws Exception {
    Engine e=new Engine(new Engine.Source(){public InputStream open(String x)throws IOException{return new FileInputStream("assets/"+x);}});
    List<String> t=new ArrayList<String>();
    if(extra==null) for(File f:new File("assets/lists").listFiles()) t.add(Engine.text(new FileInputStream(f))); else t.add(extra);
    e.load(t); return e; }
  public static void main(String[] a) throws Exception {
    Engine s=load("||ads.com^\n||x.com/ad/*.js$script\n@@||ads.com/ok^\n/banner/*/img^\n|https://z.com/a|\nfoo.com##.bar\nfoo.com,~m.foo.com##+js(set, a.b, true)\n~q.com##.gen\n##.gen2\nq.*##.ent\n||r.com/s.js$script,redirect=noopjs\n!#if env_firefox\n||ff.com^\n!#else\n||ch.com^\n!#endif\n||t.com^$third-party\n||u.com^$domain=v.com|~w.v.com\n||bf.com^\n||bf.com^$badfilter\n||pop.com^$popup\n@@||gh.com^$generichide\n");
    ok("host",s.hostBlocked("a.ads.com")); ok("not",!s.hostBlocked("bads.com")); ok("exc",!s.check("https://ads.com/ok/1",1,"b.com").blocked);
    ok("path",s.check("https://x.com/ad/q/w.js?1",1,"b.com").blocked); ok("type",!s.check("https://x.com/ad/q/w.js",2,"b.com").blocked);
    ok("wild",s.check("https://k.com/banner/9/img?x",2,"b.com").blocked); ok("sepend",s.check("https://k.com/banner/9/img",2,"b.com").blocked); ok("wild2",!s.check("https://k.com/banner/9/imgs",2,"b.com").blocked);
    ok("anch",s.check("https://z.com/a",1,"b.com").blocked&&!s.check("https://z.com/ab",1,"b.com").blocked);
    ok("else",!s.hostBlocked("ff.com")&&s.hostBlocked("ch.com")); ok("3p",!s.check("https://t.com/a",1,"www.t.com").blocked&&s.check("https://t.com/a",1,"b.com").blocked);
    ok("dom",s.check("https://u.com/a",1,"v.com").blocked&&!s.check("https://u.com/a",1,"w.v.com").blocked&&!s.check("https://u.com/a",1,"k.com").blocked);
    ok("badfilter",!s.hostBlocked("bf.com")); ok("popup",s.popupBlocked("https://pop.com/x","b.com")&&!s.hostBlocked("pop.com"));
    ok("redir","noop.js".equals(s.check("https://r.com/s.js",1,"b.com").redirect));
    ok("css",s.cssFor("https://foo.com/","foo.com").contains(".bar{")&&s.cssFor("https://q.co.uk/","q.co.uk").contains(".ent{"));
    ok("js",s.scriptletsFor("foo.com").size()==1&&s.scriptletsFor("m.foo.com").isEmpty()); ok("args",s.scriptletsFor("foo.com").get(0).equals(Arrays.asList("set-constant.js","a.b","true")));
    ok("gen",s.cssForTokens("a.com",Arrays.asList(".gen",".gen2")).contains(".gen{")&&!s.cssForTokens("q.com",Arrays.asList(".gen",".gen2")).contains(".gen{"));
    ok("ghide",!s.genericAllowed("https://gh.com/","gh.com")&&s.genericAllowed("https://a.com/","a.com"));
    s.setUser(new HashSet<String>(Arrays.asList("ads.com")),new HashSet<String>(Arrays.asList("off.com"))); ok("allow",!s.hostBlocked("a.ads.com")); ok("off",!s.check("https://x.com/ad/q.js",1,"off.com").blocked);
    long t=System.currentTimeMillis(); Engine e=load(); System.out.println("real lists: "+e.ruleCount+" rules in "+(System.currentTimeMillis()-t)+" ms, mem "+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1048576+"MB");
    for(String h:new String[]{"pagead2.googlesyndication.com","doubleclick.net","popads.net","exoclick.com","propellerads.com","adsterra.com","highperformanceformat.com","securepubads.g.doubleclick.net","taboola.com"}) ok("adhost "+h,e.hostBlocked(h));
    for(String h:new String[]{"www.youtube.com","www.google.com","dailymotion.com","archive.org","www.onlinesbi.sbi","cdn.jsdelivr.net","github.com","i.ytimg.com","www.hotstar.com","fonts.gstatic.com","cloudflare.com","api.razorpay.com","r1---sn-abc.googlevideo.com","www.flipkart.com","akamaihd.net"}) ok("clean "+h,!e.hostBlocked(h));
    Engine.Verdict v=e.check("https://imasdk.googleapis.com/js/sdkloader/ima3.js",1,"somestream.com"); System.out.println("ima "+v.blocked+" "+v.redirect);
    ok("ima redirect","google-ima.js".equals(v.redirect)); v=e.check("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",1,"somestream.com"); System.out.println("adsby "+v.blocked+" "+v.redirect);
    v=e.check("https://securepubads.g.doubleclick.net/tag/js/gpt.js",1,"somestream.com"); System.out.println("gpt "+v.blocked+" "+v.redirect);
    ok("m3u8",!e.check("https://cdn.vid.com/hls/seg-1.ts",8,"somestream.com").blocked);
    System.out.println("yt scriptlets "+e.scriptletsFor("www.youtube.com").size()+" css "+e.cssFor("https://www.youtube.com/","www.youtube.com").length()+" generic css any "+e.cssFor("https://a.com/","a.com").length()+" lib "+e.library(null).length());
    t=System.nanoTime(); for(int i=0;i<2000;i++) e.check("https://cdn"+i+".vid.com/hls/v1/seg-"+i+".ts?token=abc"+i+"&x=9",8,"somestream.com"); System.out.println("us/check "+(System.nanoTime()-t)/2000/1000);
    System.out.println(n+" checks, "+bad+" failed"); if(bad>0)System.exit(1);
  }
}
