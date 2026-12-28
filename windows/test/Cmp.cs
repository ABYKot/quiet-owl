using System; using System.IO; using System.Collections.Generic; using System.Linq; using QuietOwl.Core; using QuietOwl.Core.J;
class Src:Engine.Source{ public Stream open(string x){return File.OpenRead("/home/claude/qs/assets/"+x);} }
class Cmp { static int H(string s){ unchecked{int h=0; foreach(char c in s) h=h*31+c; return h;} } static string B(bool b){return b?"true":"false";} static string L(IEnumerable<string> l){return "["+string.Join(", ",l)+"]";}
 static void Main(string[] a){ string R="/home/claude/qs/assets/"; var sw=System.Diagnostics.Stopwatch.StartNew(); var e=new Engine(new Src()); var t=new JList<string>(); foreach(var l in Engine.text(File.OpenRead(R+"lists.txt")).Split('\n')) if(l!="") t.Add(Engine.text(File.OpenRead(R+"lists/"+l.Split('\t')[0]))); e.load(t);
  var th=new Threats(); foreach(var f in new[]{"tif","fake","badware"}) th.read(File.OpenRead(R+"threats/"+f+".txt")); th.done(); e.threats=th; var pg=new Page(e,new Src()); Console.WriteLine("load "+sw.ElapsedMilliseconds+" ms");
  var o=new StreamWriter(a[1],false,new System.Text.UTF8Encoding(false)); o.Write("rules "+e.ruleCount+" threats "+th.size()+"\n"); sw.Restart();
  foreach(var s in File.ReadLines(a[0])){ var p=s.Split('\t');
   if(p[0]=="U"){ var v=e.check(p[1],int.Parse(p[2]),p[3]); o.Write("U "+B(v.blocked)+" "+(v.redirect??"null")+" "+B(e.popupBlocked(p[1],p[3]))+" "+Engine.typeOf(p[1],null,null)+"\n"); }
   else if(p[0]=="H"){ var u="https://"+p[1]+"/"; var c=e.cssFor(u,p[1]).split("\n").Distinct().OrderBy(x=>x,StringComparer.Ordinal).ToList(); var sc=e.scriptletsFor(p[1]).Select(x=>string.Join("|",x)).OrderBy(x=>x,StringComparer.Ordinal).ToList(); o.Write("H "+c.Count+" "+H(L(c))+" "+sc.Count+" "+H(L(sc))+" "+B(e.genericAllowed(u,p[1]))+" "+B(e.threat(p[1]))+" "+(Lookalike.of(p[1])??"null")+" "+Hosts.site(p[1])+" "+B(Hosts.local(p[1]))+"\n"); }
   else if(p[0]=="L") o.Write("L "+e.links.clean(p[1])+"\n");
   else if(p[0]=="D"){ var k=Downloads.check(p[1],p[2],p[3],p[4]); o.Write("D "+Downloads.name(p[1])+" "+k.level+" "+H(L(k.why))+"\n"); }
   else if(p[0]=="G") o.Write("G "+H(e.cssForTokens(p[1],new JList<string>(p[2].Split(' '))))+"\n"); }
  o.Write("W "+H(Warning.html(2,"a\"<b.com","x.com","t",true))+" "+Engine.quote("a\"\\é<\n")+" "+H(pg.browserScript("x"))+" "+pg.config("https://www.youtube.com/","www.youtube.com",true,2,5)+pg.config("https://a.com/","a.com",true,2,5)+"\n"); o.Close(); Console.WriteLine("c# "+sw.ElapsedMilliseconds+" ms"); } }
