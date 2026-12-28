import app.quietstream.core.*; import com.google.zxing.*; import com.google.zxing.common.*; import com.google.zxing.qrcode.*; import java.util.*;
public class V4Test { public static void main(String[] a) throws Exception {
  Engine e=EngineTest.load(); String ad="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js";
  Set<String> off=new HashSet<String>(Arrays.asList("sudoku-arena.net")); e.setUser(new HashSet<String>(),off);
  EngineTest.ok("arena ads allowed",!e.check(ad,1,"sudoku-arena.net").blocked&&!e.check(ad,1,"www.sudoku-arena.net").blocked); EngineTest.ok("ads blocked elsewhere",e.check(ad,1,"example.com").blocked); EngineTest.ok("lookalike not exempt",e.check(ad,1,"notsudoku-arena.net").blocked);
  e.setHidden(Arrays.asList("foo.com\t.x","bar.com\t#y{}")); EngineTest.ok("hidden item",e.cssFor("https://foo.com/","foo.com").contains(".x{")&&!e.cssFor("https://bar.com/","bar.com").contains("#y"));
  BitMatrix m=new QRCodeWriter().encode("https://sudoku-arena.net/?x=1",BarcodeFormat.QR_CODE,300,300); int w=1280,h=720; byte[] y=new byte[w*h*3/2]; Arrays.fill(y,(byte)200); for(int i=0;i<300;i++)for(int j=0;j<300;j++) if(m.get(i,j)) y[(j+200)*w+i+480]=30;
  String s=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new PlanarYUVLuminanceSource(y,w,h,0,0,w,h,false))),Collections.singletonMap(DecodeHintType.TRY_HARDER,Boolean.TRUE)).getText(); EngineTest.ok("qr",s.equals("https://sudoku-arena.net/?x=1"));
  String[][] nv={{"5.1","5.0","y"},{"5.10","5.9","y"},{"5.0","5.0","n"},{"4.9","5.0","n"},{"5","5.0","n"},{"6-beta","5.0","n"},{"","5.0","n"},{"5.0.1","5.0","y"}}; for(String[] v:nv) EngineTest.ok("version "+v[0]+" "+v[1],Versions.newer(v[0],v[1])==v[2].equals("y"));
  System.out.println("v4: "+EngineTest.n+" checks, "+EngineTest.bad+" failed"); } }
