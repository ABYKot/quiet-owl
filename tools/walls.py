# Draws the built-in wallpapers.
import math,random,re
from playwright.sync_api import sync_playwright
W,H=1080,2340
def hill(y,amp,n,seed,col,rough=0):
    r=random.Random(seed); ph=[r.uniform(0,6.28) for _ in range(4)]
    pts=[(x,y+amp*(math.sin(x/W*n*6.28+ph[0])*.6+math.sin(x/W*n*2.3*6.28+ph[1])*.3+math.sin(x/W*n*5*6.28+ph[2])*.1)+r.uniform(-rough,rough)) for x in range(-20,W+41,20)]
    return '<path fill="%s" d="M-20,%d L%s L%d,%d z"/>'%(col,H,' '.join('%d,%.1f'%p for p in pts),W+40,H)
def sky(*c): return '<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1">'+''.join(f'<stop offset="{i/(len(c)-1)}" stop-color="{x}"/>' for i,x in enumerate(c))+'</linearGradient></defs><rect width="1080" height="2340" fill="url(#g)"/>'
def stars(n,seed,top=1100):
    r=random.Random(seed); return ''.join(f'<circle cx="{r.uniform(0,W):.0f}" cy="{r.uniform(0,top):.0f}" r="{r.uniform(1,3):.1f}" fill="#fff" opacity="{r.uniform(.25,.8):.2f}"/>' for _ in range(n))
def pines(y,seed,col,s):
    r=random.Random(seed); o=''; x=-40
    while x<W+60:
        h=r.uniform(150,300)*s; w=h*.34; b=y+r.uniform(-25,25)
        o+=f'<path fill="{col}" d="M{x:.0f},{b+80:.0f} l0,-60 l{-w:.0f},0 l{w*.55:.0f},{-h*.33:.0f} l{-w*.3:.0f},0 l{w*.5:.0f},{-h*.33:.0f} l{-w*.18:.0f},0 l{w*.43:.0f},{-h*.34:.0f} l{w*.43:.0f},{h*.34:.0f} l{-w*.18:.0f},0 l{w*.5:.0f},{h*.33:.0f} l{-w*.3:.0f},0 l{w*.55:.0f},{h*.33:.0f} l{-w:.0f},0 l0,60 z"/>'; x+=r.uniform(50,110)*s
    return o+f'<rect y="{y-42}" width="1080" height="{H-y}" fill="{col}"/>'
train=re.sub(r'<svg[^>]*>|</svg>|<rect width="800" height="450"[^>]*/>','',open('tools/scene.svg').read()) if __import__('os').path.exists('tools/scene.svg') else ''
S={
'train':sky('#0d1a26','#16293a','#2a4a5b')+stars(90,3,1300)+'<rect y="2150" width="1080" height="190" fill="#152732"/><svg x="-330" y="1330" width="1510" height="849" viewBox="0 0 800 450">'+re.sub(r'<g fill="#dfe8e2">.*?</g>','',train,flags=re.S)+'</svg>',
'dusk':sky('#2b2440','#6b3f5c','#c96f5b','#f0b072','#f6cf95')+'<circle cx="760" cy="1330" r="120" fill="#ffe7b8"/>'+hill(1560,70,1.1,4,'#a75c62')+hill(1720,80,1.4,8,'#74425a')+hill(1900,70,1.7,12,'#472c48')+hill(2090,60,2,17,'#251a30'),
'pines':sky('#8fa9a8','#b7c7bf','#dcded0')+hill(1200,110,1.2,5,'#a3b7b0')+hill(1400,100,1.5,9,'#7f9a94')+pines(1640,2,'#58766f',.9)+pines(1830,6,'#345049',1.2)+pines(2050,11,'#172b27',1.6),
'dunes':sky('#1d2b4a','#3f4a75','#a06b7a','#e7a977')+stars(40,8,700)+'<circle cx="300" cy="560" r="62" fill="#f6ead0"/>'+hill(1500,120,.7,6,'#c9835a')+hill(1700,130,.9,14,'#a8623f')+hill(1930,110,.8,21,'#7a412c')+hill(2140,70,1.1,27,'#4a261f'),
'sea':sky('#0b2436','#14506a','#3a8a93','#a9d3c0')+'<circle cx="540" cy="1420" r="150" fill="#fff1cf"/>'+'<rect y="1500" width="1080" height="840" fill="#0f4a5e"/>'+''.join(f'<rect x="{540-w/2:.0f}" y="{1520+i*34}" width="{w:.0f}" height="9" rx="4" fill="#ffe9bd" opacity="{.75-i*.035:.2f}"/>' for i,w in enumerate([300,240,330,200,280,160,250,130,210,100,170,80,140]))+hill(2060,40,1.6,31,'#0a3141')+hill(2200,36,2.1,37,'#061f2b')}
with sync_playwright() as p:
    b=p.chromium.launch(); q=b.new_page(viewport={'width':W,'height':H})
    for n,s in S.items():
        q.set_content(f'<body style="margin:0"><svg width="{W}" height="{H}" viewBox="0 0 {W} {H}">{s}</svg>'); q.screenshot(path=f'assets/wall/{n}.jpg',type='jpeg',quality=80)
    b.close()
