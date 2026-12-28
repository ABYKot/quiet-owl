"""Draws the owl logo: in-app mark, resting owl for empty screens, launcher icon. Needs shapely and rsvg-convert."""
import math, os, subprocess
from shapely.geometry import LineString, Point, Polygon
os.chdir(os.path.dirname(os.path.abspath(__file__)) + '/..')
BODY = 'M27,30C34,31 39,34 42,38H66C69,34 74,31 81,30C83,38 83,44 81,49V60C81,76 69,85 54,85C39,85 27,76 27,60V49C25,44 25,38 27,30z'
poly = lambda g: 'M' + 'L'.join('%.2f,%.2f' % p for p in list(g.exterior.coords)[:-1]) + 'z'
disc = lambda x, y, r: f'M{x-r},{y}A{r},{r} 0 1,1 {x+r},{y}A{r},{r} 0 1,1 {x-r},{y}z'
tri = lambda *p: poly(Polygon(p).buffer(1, quad_segs=6))
SOCKETS = poly(Point(42, 54).buffer(12.5, quad_segs=24).union(Point(66, 54).buffer(12.5, quad_segs=24)))   # joined, so the overlap stays dark
BEAK = tri((50.5, 66), (57.5, 66), (54, 73))
PLAY = tri((62.5, 47.5), (62.5, 60.5), (73, 54))
lid = lambda x: poly(LineString([(x + 9.5 * math.cos(a), 50 + 7 * math.sin(a)) for a in [math.pi * i / 24 for i in range(25)]]).buffer(2.1, quad_segs=6))
AWAKE = BODY + SOCKETS + disc(42, 54, 5.5) + PLAY + BEAK
REST = BODY + lid(42) + lid(66) + BEAK
def vec(name, d, dp, view, sx, tx, ty, color):
    open(f'res/drawable/{name}.xml', 'w').write(f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{dp}dp" android:height="{dp}dp" android:viewportWidth="{view}" android:viewportHeight="{view}"><group android:scaleX="{sx}" android:scaleY="{sx}" android:translateX="{tx}" android:translateY="{ty}"><path android:fillColor="{color}" android:fillType="evenOdd" android:pathData="{d}"/></group></vector>')
vec('ic_mark', AWAKE, 28, 62, 1, -23, -26.5, '#FFFFFFFF')
vec('ic_rest', REST, 96, 62, 1, -23, -26.5, '#FFFFFFFF')
S = .84
vec('ic_front', AWAKE, 108, 108, S, round(54 - 54 * S, 2), round(54 - 57 * S, 2), '#FFF4B544')
svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"><rect x="18" y="18" width="72" height="72" rx="36" fill="#22282B"/><g transform="translate({54-54*S} {54-57*S}) scale({S})"><path fill="#F4B544" fill-rule="evenodd" d="{AWAKE}"/></g></svg>'
for d, px in (('xhdpi', 96), ('xxxhdpi', 192)):
    subprocess.run(['rsvg-convert', '-w', str(px), '-o', f'res/mipmap-{d}/ic_launcher.png'], input=svg.encode(), check=True)
