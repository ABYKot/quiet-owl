import http.server,threading,json
from playwright.sync_api import sync_playwright
K,O=open('/tmp/w.names').read().split(); JS=open('/tmp/w.js').read(); CFG=open('/tmp/w.cfg').read()
class H(http.server.SimpleHTTPRequestHandler):
    def log_message(s,*a):pass
    def do_GET(s):
        if s.path=='/v.webm': b=open('/home/claude/qs/test/v.webm','rb').read(); t='video/webm'
        else: b=b"<title>t</title><script>var early=[typeof (window.chrome&&chrome.webview),navigator.hardwareConcurrency,navigator.globalPrivacyControl]</script><div class=promo>ad</div><div class='adsbox ad-banner'>bait</div><a id=l href=/x>link</a><video id=v src=/v.webm width=600 height=340 muted></video>"; t='text/html'
        r=s.headers.get('Range')
        if r and t=='video/webm':
            a=int(r.split('=')[1].split('-')[0]); n=len(b); b=b[a:]; s.send_response(206); s.send_header('Content-Range',f'bytes {a}-{n-1}/{n}')
        else: s.send_response(200)
        s.send_header('Content-Type',t); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b)
sv=http.server.ThreadingHTTPServer(('127.0.0.1',8155),H); threading.Thread(target=sv.serve_forever,daemon=True).start()
bad=0
def ok(n,c,x=''):
    global bad; bad+=not c; print('ok  ' if c else 'FAIL',n,x if not c else '')
def fake(late): return '''window.__P=[];window.__L=[];window.chrome=window.chrome||{};chrome.webview={postMessage(o){__P.push(JSON.parse(JSON.stringify(o)))},addEventListener(n,f){__L.push(f)},hostObjects:{sync:{%s:{cfg(u,h){%s}}},%s:{hide:async(h,t)=>''}}};'''%(O,"throw 1" if late else "return "+json.dumps(CFG),O)
with sync_playwright() as p:
    b=p.chromium.launch(args=['--autoplay-policy=no-user-gesture-required'])
    for late in (False,True):
        q=b.new_page(); er=[]; q.on('pageerror',lambda e:er.append(str(e))); q.add_init_script(fake(late)+JS); q.goto('http://127.0.0.1:8155/')
        if late:
            m=q.evaluate("__P.find(x=>x.t==='c')"); ok('late: asks',m and m['k']==K,m); q.evaluate("c=>__L.forEach(f=>f({data:c}))",{'k':K,'cfg':CFG}); q.wait_for_timeout(300)
        ok('link to app gone',q.evaluate('typeof (window.chrome&&chrome.webview)')=='undefined'); 
        if not late: ok('gone before page scripts',q.evaluate('early')==['undefined',8,True],q.evaluate('early'))
        q.wait_for_timeout(400); ok('hidden',q.evaluate("getComputedStyle(document.querySelector('.promo')).display")=='none'); ok('bait seen',q.evaluate("document.querySelector('.adsbox').offsetHeight>0"))
        q.click('#l',modifiers=['Alt']) if 0 else q.evaluate("document.querySelector('#l').addEventListener('click',e=>e.preventDefault())"); q.click('#l'); m=q.evaluate("__P.find(x=>x.t==='l')"); ok('link told',m and m['h'].endswith('/x') and m['b']==0,m); q.evaluate("document.querySelector('#l').click()"); ok('scripted click not told',q.evaluate("__P.filter(x=>x.t==='l').length")==1)
        q.evaluate('v.play()'); q.wait_for_timeout(1200); m=q.evaluate("__P.filter(x=>x.t==='v').at(-1)"); ok('video told',m and len(m['s'].split(' '))==13,m)
        t=q.evaluate('v.currentTime'); q.evaluate("c=>__L.forEach(f=>f({data:c}))",{'k':K,'c':'s10'}); q.wait_for_timeout(900); ok('+10',q.evaluate('v.currentTime')>t+9); q.evaluate("c=>__L.forEach(f=>f({data:c}))",{'k':'wrong','c':'h'}); q.wait_for_timeout(500); ok('wrong key ignored',not q.evaluate('v.paused')); q.evaluate("c=>__L.forEach(f=>f({data:c}))",{'k':K,'c':'h'}); q.wait_for_timeout(500); ok('pause',q.evaluate('v.paused'))
        ok('no errors',not er,er)
print('bridge failed',bad)
