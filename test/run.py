import subprocess,json,os,sys,time
from playwright.sync_api import sync_playwright
os.makedirs('/tmp/pt',exist_ok=True)
hosts=open('/etc/hosts').read()+"\n127.0.0.2 stream.test\n127.0.0.3 player.test\n127.0.0.4 mybank.test\n127.0.0.5 evil.test\n127.0.0.6 wrongname.test\n"
open('/tmp/pt/hosts','w').write(hosts)
log=open('/tmp/pt/log','w')
srv=subprocess.Popen(['java','-Djdk.net.hosts.file=/tmp/pt/hosts','-cp','out','ProxyTest','90'],stdout=log,stderr=subprocess.STDOUT)
for i in range(60):
    time.sleep(.5); t=open('/tmp/pt/log').read()
    if 'READY' in t: break
p1,p2=t.split('READY ')[1].split()[:2]
home='/tmp/pt/home'; subprocess.run(['rm','-rf',home]); db=home+'/.pki/nssdb'; os.makedirs(db)
subprocess.run(['certutil','-N','-d','sql:'+db,'--empty-password'],check=True)
for n in('ca','up'): subprocess.run(['certutil','-A','-d','sql:'+db,'-t','C,,','-n',n,'-i','/tmp/pt/%s.pem'%n],check=True)
bad=0
def ck(n,c,x=''):
    global bad
    if not c: bad+=1
    print('ok  ' if c else 'FAIL',n,x)
with sync_playwright() as p:
    def go(port,url):
        b=p.chromium.launch(proxy={'server':'http://127.0.0.1:'+port,'bypass':'<-loopback>'},env={**os.environ,'HOME':home})
        pg=b.new_context().new_page(); pops=[]; pg.context.on('page',lambda q:pops.append(q.url))
        r=pg.goto(url); 
        try: pg.wait_for_function("document.title=='DONE'||!window.R",timeout=15000)
        except Exception as e: print(e)
        res=pg.evaluate('window.R||document.title'); b.close(); return res,len(pops),r
    r,n,_=go(p1,'https://stream.test/'); print(r,n)
    ck('full: ad script loads',r['ads']=='loaded'); ck('full: bait visible',r['bait']=='block'); ck('full: promo hidden',r['promo']=='none'); ck('full: scriptlet',r['flag'] is False)
    ck('full: probe ok',r['fetch']==200); ck('full: ima finishes',r['ima'] in ('content plays','ad error'),r['ima']); ck('full: popup faked',r['pop']=='looks open' and n==0 and r['native']); ck('full: embed cleaned',r.get('embed')=='embed:false',r.get('embed'))
    ck('upload/download intact',r['echo']==300000 and r['big']==5000000,(r['echo'],r['big'])); ck('utf8',r['utf']=='नमस्ते')
    r,n,_=go(p1,'https://stream.test/csp-nonce'); ck('csp nonce: script runs',r['flag'] is False,r['flag'])
    r,n,_=go(p1,'https://stream.test/csp-hash'); ck('csp hash: script + css',r=='Sfalsenone',r)
    r,n,x=go(p1,'https://mybank.test/'); ck('bank page works',r=='bank')
    ck('bank never opened','EV passed mybank.test' in open('/tmp/pt/log').read() and 'cleaned mybank' not in open('/tmp/pt/log').read())
    r,n,x=go(p1,'https://evil.test/'); ck('bad upstream certificate refused',x.status==502)
    r,n,x=go(p1,'https://wrongname.test/'); ck('wrong-name certificate refused',x.status==502)
    r,n,_=go(p2,'https://stream.test/'); print('no certificate:',r,n); ck('basic: page intact and ads refused',r['ads']=='BLOCKED' and r['flag'] is True)
    # built-in browser script, with a stand-in for the Android bridge
    b=p.chromium.launch(proxy={'server':'http://127.0.0.1:'+p2,'bypass':'<-loopback>'},env={**os.environ,'HOME':home}); c=b.new_context(); pg=c.new_page()
    pg.add_init_script("window.QBR={cfg:()=>%s,hide:(h,t)=>t.includes('.ad-slot-wrap-zz')?'.ad-slot-wrap-zz{display:none!important}':''};\n"%json.dumps(open('/tmp/pt/cfg.json').read())+open('/tmp/pt/browser.js').read())
    pg.goto('https://stream.test/'); pg.wait_for_function("document.title=='DONE'"); r=pg.evaluate('R')
    ck('browser: scriptlet, css, no trace',r['flag'] is False and r['promo']=='none' and r['leak']=='undefined',r); ck('browser: dynamic hide',pg.evaluate("getComputedStyle(document.querySelector('.ad-slot-wrap-zz')).display")=='none')
    errs=[]; pg2=c.new_page(); pg2.on('pageerror',lambda e:errs.append(str(e))); pg2.add_init_script("window.QBR={cfg:()=>%s,hide:()=>''};\n"%json.dumps(open('/tmp/pt/yt.json').read())+open('/tmp/pt/browser.js').read()); pg2.goto('https://mybank.test/'); ck('all YouTube scriptlets start cleanly',not errs,errs[:2]); b.close()
srv.kill(); print(open('/tmp/pt/log').read().split('READY')[0][-200:]); print('failed',bad); sys.exit(bad>0)
