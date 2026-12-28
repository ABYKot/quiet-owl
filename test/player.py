import sys,os,json,http.server,threading,functools
from playwright.sync_api import sync_playwright
os.chdir('/home/claude/qs/test')
class H(http.server.SimpleHTTPRequestHandler):
    def log_message(s,*a):pass
    def do_GET(s):
        if s.path=='/v.webm':
            d=open('v.webm','rb').read(); r=s.headers.get('Range'); a=0;e=len(d)-1
            if r: x=r.split('=')[1].split('-'); a=int(x[0]); e=int(x[1]) if x[1] else e
            s.send_response(206 if r else 200); s.send_header('Accept-Ranges','bytes'); s.send_header('Content-Type','video/webm'); s.send_header('Content-Length',str(e-a+1))
            if r: s.send_header('Content-Range',f'bytes {a}-{e}/{len(d)}')
            s.end_headers()
            try: s.wfile.write(d[a:e+1])
            except OSError: pass
        else: super().do_GET()
srv=http.server.ThreadingHTTPServer(('127.0.0.1',8099),H); threading.Thread(target=srv.serve_forever,daemon=True).start()
src=open('../assets/page.js').read(); bad=0
def ck(n,c,x=''):
    global bad; bad+=not c; print('ok  ' if c else 'FAIL',n,x)
init="window.__S='';window.__C=[];window.__P=false;window.__H=null;(function(){"+src+"\nqsRun({on:true,s:[],c:''},{},null,{video:(i,s)=>{__S=s;return __C.splice(0).join(';')},picking:()=>__P,picked:(h,s)=>{__P=false;__H=s}});})();"
with sync_playwright() as p:
    b=p.chromium.launch(args=['--autoplay-policy=no-user-gesture-required'])
    def page():
        q=b.new_page(viewport={'width':700,'height':600}); q.errs=[]; q.on('pageerror',lambda e:q.errs.append(str(e))); q.add_init_script(init); q.goto('http://127.0.0.1:8099/player.html'); return q
    st=lambda q:q.evaluate('__S').split(' ')
    q=page(); q.evaluate('v.play()'); q.wait_for_timeout(900); s=st(q); ck('no buttons: reported, ours wanted',len(s)==13 and s[7]=='0',s)
    q.evaluate("__C.push('s10')"); q.wait_for_timeout(500); t=q.evaluate('v.currentTime'); ck('+10s',10<t<13,t); q.evaluate("__C.push('s10');__C.push('s10')"); q.wait_for_timeout(700); t=q.evaluate('v.currentTime'); ck('+20 with two taps',30<t<34,t); q.evaluate("__C.push('s-10')"); q.wait_for_timeout(500); t=q.evaluate('v.currentTime'); ck('-10s',20<t<25,t)
    q.evaluate("__C.push('r1.5');__C.push('p')"); q.wait_for_timeout(500); ck('speed and pause',q.evaluate('v.playbackRate==1.5&&v.paused')); q.evaluate("__C.push('s-10')"); q.wait_for_timeout(1000); ck('skip while paused',10<q.evaluate('v.currentTime')<15); ck('no fails',st(q)[8]=='0')
    q=page(); q.evaluate('v.play()'); q.wait_for_timeout(600); q.evaluate("__C.push('h')"); q.wait_for_timeout(500); x=q.evaluate('v.paused'); q.evaluate("__C.push('h')"); q.wait_for_timeout(900); ck('sleep timer pauses and never restarts',x and q.evaluate('v.paused'))
    q=page(); q.evaluate('v.play()'); q.wait_for_timeout(500); q.evaluate("__C.push('t75.5')"); q.wait_for_timeout(500); ck('progress bar seek',75<q.evaluate('v.currentTime')<78); ck('video place reported',abs(float(st(q)[11])-640/700)<.01,st(q)[9:])
    for name,h in {'aria':'<button aria-label="Forward 10 seconds">x</button>','jw':'<div class="jw-icon jw-icon-rewind">x</div>','plyr':'<button data-plyr="fast-forward">x</button>','vjs':'<button class="vjs-skip-backward-10">x</button>','title':'<div title="Rewind 10s">x</div>'}.items():
        q=page(); q.evaluate('(h)=>{ctl.innerHTML=h;v.play()}',h); q.wait_for_timeout(700); ck('detects built-in '+name,st(q)[7]=='1')
    for name,h in {'settings':'<button aria-label="Settings">x</button><button aria-label="Full screen">y</button><button class="btn-back" title="Back to list">z</button><button title="Skip ad">z</button>','hidden':'<div style="display:none"><button aria-label="Forward 10 seconds">x</button></div>'}.items():
        q=page(); q.evaluate('(h)=>{ctl.innerHTML=h;v.play()}',h); q.wait_for_timeout(700); ck('not fooled by '+name,st(q)[7]=='0')
    q=page(); q.evaluate("ctl.innerHTML='<button id=f aria-label=\"Forward 10 seconds\">dead</button>';v.play()"); q.evaluate('v.currentTime=30'); q.wait_for_timeout(800); q.click('#f'); q.wait_for_timeout(1800); ck('dead built-in button: ours takes over',st(q)[7]=='0')
    q=page(); q.evaluate("ctl.innerHTML='<button id=f aria-label=\"Forward 10 seconds\" onclick=\"v.currentTime+=10\">ok</button>';v.play()"); q.evaluate('v.currentTime=30'); q.wait_for_timeout(800); q.click('#f'); q.wait_for_timeout(1800); ck('working built-in button: stays',st(q)[7]=='1')
    q=page(); q.evaluate("Object.defineProperty(v,'currentTime',{get(){return 0},set(){}});v.play()"); q.wait_for_timeout(500); q.evaluate("__C.push('s10')"); q.wait_for_timeout(600); t=float(st(q)[2]); ck('site that blocks seeking by script',10<t<13,t)
    q=page(); q.evaluate("v.addEventListener('timeupdate',()=>{if(v.currentTime>8)v.currentTime=1});v.play()"); q.wait_for_timeout(500); q.evaluate("__C.push('s10')"); q.wait_for_timeout(2300); ck('refused skip is reported',int(st(q)[8])>0,st(q)[8])
    # in-player ads
    q=page(); q.evaluate("""()=>{const a=document.createElement('a');a.href='https://ads.example/x';a.id='A';a.className='lay';pl.append(a);const f=document.createElement('iframe');f.src='https://banner.example/';f.id='F';f.style.cssText='position:absolute;left:100px;top:100px;width:400px;height:200px';pl.append(f);const d=document.createElement('div');d.id='T';d.style.cssText='position:fixed;inset:0;z-index:2147483647';document.body.append(d);const o=document.createElement('div');o.id='O';o.className='lay';pl.append(o);const l=document.createElement('a');l.id='L';l.href='/next';l.className='lay';pl.append(l);
      const k=document.createElement('button');k.id='K';k.textContent='Skip Ad';k.style.cssText='position:absolute;right:0;bottom:0';k.onclick=()=>{window.sk=1;k.remove()};pl.append(k);v.play()}"""); q.wait_for_timeout(2800)
    g=lambda i:q.evaluate("(i)=>getComputedStyle(document.getElementById(i)).display",i)
    ck('ad link, ad frame and click trap removed',g('A')==g('F')==g('T')=='none',(g('A'),g('F'),g('T'))); ck('player own layer and same-site link kept',g('O')=='block' and g('L')=='block'); ck('Skip Ad pressed',q.evaluate('window.sk===1'))
    r=q.evaluate("""()=>{const x=new DOMParser().parseFromString('<?xml version="1.0"?><VAST version="3.0"><Ad id="1"><InLine/></Ad></VAST>','text/xml');const y=new DOMParser().parseFromString('<rss><Ad/></rss>','text/xml');window.jwplayer=function(){return{setup(c){window.cfg=c;return this}}};jwplayer('x').setup({file:'a.mp4',advertising:{tag:'x'}});return [x.querySelectorAll('Ad').length,y.querySelectorAll('Ad').length,'advertising' in cfg,cfg.file]}"""); ck('video ad list emptied, other XML intact, JW ads stripped',r==[0,1,False,'a.mp4'],r)
    q.evaluate('__P=true'); q.click('#junk'); q.wait_for_timeout(200); ck('tap to hide',g('junk')=='none' and q.evaluate('__H') in('#junk',),q.evaluate('__H')); ck('hide mode ends',not q.evaluate('__P'))
    q=page(); q.evaluate('__P=true'); q.click('#v'); ck('will not hide the video',q.evaluate("__H===''&&getComputedStyle(v).display!='none'")); ck('no script errors',not q.errs,q.errs); b.close()
print('player failed',bad); sys.exit(bad>0)
