import json,re,os,sys
from playwright.sync_api import sync_playwright
now=1798000000000
rows=[{'url':f'https://{h}/a{i}','title':t,'host':h,'folder':f,'t':now-i*9000000,'pos':p,'len':l} for i,(h,t,f,p,l) in enumerate([('youtube.com','How the Mumbai local runs on time','',640,1500),('archive.org','Pather Panchali, restored print','Films',0,0),('dailymotion.com','Monsoon over the Sahyadri hills <b>x</b>','',1200,1200),('wikipedia.org','Indian scops owl','Reading',0,0)])]
sites=[{'url':'https://sudoku-arena.net/','title':'Sudoku Arena','host':'sudoku-arena.net'},{'url':'https://www.youtube.com/','title':'YouTube','host':'youtube.com'},{'url':'https://www.wikipedia.org/','title':'Wikipedia','host':'wikipedia.org'},{'url':'https://archive.org/','title':'Internet Archive','host':'archive.org'}]
base={'light':False,'priv':False,'version':'1.0'}
ST={'home':{'sites':sites,'week':1284,'wall':'','cont':{**rows[0]},'later':rows[:3]},'history':{'rows':rows,'on':True},'bookmarks':{'rows':rows},'later':{'rows':rows[:3]},'support':{'mail':'ayk.dev.arena@gmail.com'},
 'settings':{'restore':True,'guard':True,'https':True,'links':True,'history':True,'passwords':True,'smartscreen':True,'forget':False,'search':0,'searches':['DuckDuckGo','Google','Bing','Brave Search'],'theme':0,'finger':1,'skip':0,'wall':'dusk','ownwall':False,'threats':143523,'updated':now,'updating':False,'rules':221000,'off':['sudoku-arena.net'],'hide':['a.com\t.promo'],'keep':[]},
 'safety':{'engine':'143.0.3650.96','updated':now,'updating':False,'old':False,'guard':True,'https':True,'links':False,'smartscreen':True,'finger':1,'forget':False,'off':[],'week':1284,'isdefault':False}}
P='/home/claude/qw/dist/data/pages/'
def go(shots):
    with sync_playwright() as p:
        b=p.chromium.launch(); err=[]
        for name,page,over,size in shots:
            c=b.new_context(viewport={'width':size[0],'height':size[1]}); q=c.new_page(); q.on('pageerror',lambda e:err.append(str(e)))
            st={**base,'page':page,**ST[page],**over}
            q.add_init_script('window.__M=[];window.__L=[];window.chrome=window.chrome||{};chrome.webview={postMessage(o){__M.push(o);if(o.do==="load"||o.do==="set")setTimeout(()=>__L.forEach(f=>f({data:'+json.dumps(st)+'})))},addEventListener(n,f){__L.push(f)}};')
            def route(r):
                u=r.request.url.split('quiet.owl/')[-1].split('?')[0]; f=P+u
                if u.startswith('icon/') or u.endswith(('.js','.css','.ttf','.jpg','.png')):
                    if os.path.exists(f): r.fulfill(path=f)
                    else: r.fulfill(status=404)
                else: r.fulfill(path=P+'app.html',headers={'Content-Type':'text/html','Content-Security-Policy':"default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'"})
            q.route('**/*',route); q.goto('https://quiet.owl/'+page); q.wait_for_selector('.home,.shell'); q.wait_for_timeout(250); q.screenshot(path=f'/tmp/pg_{name}.png')
            if name=='home':
                q.click('[data-edit]'); q.click('[data-site="https://www.youtube.com/"]'); assert q.is_visible('dialog'); q.fill('[name=name]','YT'); q.click('dialog .main'); m=q.evaluate('__M'); assert m[-1]=={'do':'site.save','url':'https://www.youtube.com/','name':'YT','address':'https://www.youtube.com/'},m
                q.click('[data-edit]'); q.click('[data-site="https://archive.org/"]'); assert q.evaluate('__M.at(-1).url')=='https://archive.org/'; q.fill('#find input','hello'); q.press('#find input','Enter'); assert q.evaluate('__M.at(-1)')=={'do':'go','url':'hello'}
            if name=='settings': q.click('[data-set=forget]'); assert q.evaluate('__M.at(-2)')=={'do':'set','key':'forget','value':True} or q.evaluate('__M.at(-1)')=={'do':'set','key':'forget','value':True}
            if name=='bookmarks': assert q.locator('main b').count()==0; q.fill('#q','owl'); q.wait_for_timeout(300); assert q.locator('.r').count()==1 and q.evaluate('document.activeElement.id')=='q'
        print('page errors',err)
if __name__=='__main__':
    go([('home','home',{},(1280,800)),('homelight','home',{'light':True,'cont':None,'later':[]},(1280,800)),('homewall','home',{'wall':'dusk'},(1280,800)),('private','home',{'priv':True},(1280,800)),('settings','settings',{},(1280,1000)),('safety','safety',{'light':True},(1280,900)),('history','history',{},(1280,800)),('bookmarks','bookmarks',{},(1280,800)),('empty','later',{'rows':[]},(1280,800)),('support','support',{'light':True},(1280,800)),('narrow','settings',{},(560,800))])
    os.system('cd /tmp && montage pg_home.png pg_homelight.png pg_homewall.png pg_settings.png -tile 2x2 -geometry 1000x+8+8 m1.png && montage pg_safety.png pg_history.png pg_bookmarks.png pg_empty.png -tile 2x2 -geometry 1000x+8+8 m2.png')
