import sys, os
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.transformPen import TransformPen
OUT=sys.argv[1]; FONT=sys.argv[2]
TEAL="#006A60"; MINT="#9CF2E4"; INK="#00201C"
# ---- symbol geometry (concept-b-v1, stroke 30 / r15), as filled shapes, nonzero winding ----
def shapes(small=False):
    S=[("circle",50,196,15),("rect",35,122,65,196),("arch",83,122,48,18),
       ("rect",101,122,131,196),("circle",116,196,15),("arch",149,122,48,18),
       ("rect",167,122,197,176),("ring",156,176,41,0 if small else 11)]
    return S
BX0,BY0,BX1,BY1=35,74,197,217
def geom(sc,ox,oy,small=False):
    X=lambda x:f"{(x-BX0)*sc+ox:.2f}"; Y=lambda y:f"{(y-BY0)*sc+oy:.2f}"; L=lambda r:f"{r*sc:.2f}"
    d=[]
    def circ(cx,cy,r,cw=True):
        s=1 if cw else 0
        return f"M{X(cx-r)},{Y(cy)} A{L(r)},{L(r)} 0 1 {s} {X(cx+r)},{Y(cy)} A{L(r)},{L(r)} 0 1 {s} {X(cx-r)},{Y(cy)} Z"
    for s in shapes(small):
        if s[0]=="circle": d.append(circ(*s[1:]))
        elif s[0]=="rect":
            _,x0,y0,x1,y1=s; d.append(f"M{X(x0)},{Y(y0)} H{X(x1)} V{Y(y1)} H{X(x0)} Z")
        elif s[0]=="arch":
            _,cx,cy,R,r=s
            d.append(f"M{X(cx-R)},{Y(cy)} A{L(R)},{L(R)} 0 0 1 {X(cx+R)},{Y(cy)} L{X(cx+r)},{Y(cy)} A{L(r)},{L(r)} 0 0 0 {X(cx-r)},{Y(cy)} Z")
        elif s[0]=="ring":
            _,cx,cy,R,r=s; d.append(circ(cx,cy,R))
            if r: d.append(circ(cx,cy,r,cw=False))
    return " ".join(d)
W,H=BX1-BX0,BY1-BY0
def fit(box,pad,shift=-0.015):
    sc=(box-2*pad)/max(W,H); return sc,(box-W*sc)/2,(box-H*sc)/2+shift*box
def svg(vw,vh,body,title="Myanglish Keyboard logo"):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vw:.0f} {vh:.0f}" width="{vw:.0f}" height="{vh:.0f}"><title>{title}</title>{body}</svg>\n'
P=lambda d,c="#000000":f'<path fill="{c}" d="{d}"/>'
def w(name,txt): open(os.path.join(OUT,name),"w").write(txt)
sc,ox,oy=fit(256,24)
w("myanglish-symbol.svg",svg(256,256,P(geom(sc,ox,oy))))
w("myanglish-symbol-small.svg",svg(256,256,P(geom(sc,ox,oy,True))))
w("myanglish-symbol-teal.svg",svg(256,256,P(geom(sc,ox,oy),TEAL)))
# ---- wordmark: Nunito ExtraBold (OFL), outlined ----
f=TTFont(FONT); f=instantiateVariableFont(f,{"wght":800})
gs=f.getGlyphSet(); cmap=f.getBestCmap(); upm=f["head"].unitsPerEm; hm=f["hmtx"]
def word(text,size,x0,base,track=-0.01):
    s=size/upm; x=0; parts=[]
    for ch in text:
        g=cmap[ord(ch)]; pen=SVGPathPen(gs)
        tp=TransformPen(pen,(s,0,0,-s,x0+x,base)); gs[g].draw(tp); parts.append(pen.getCommands())
        x+=hm[g][0]*s+track*size
    bp=BoundsPen(gs); 
    return " ".join(parts), x
xh=f["OS/2"].sxHeight
def lockup(text,color_sym,color_word,stack=False):
    # symbol box 256; wordmark x-height = 46% of symbol ink height
    s_ink=H*sc; size=0.46*s_ink*upm/xh
    if not stack:
        d,wd=word(text,size,0,0)
        gap=0.30*s_ink; total=256-2*24+gap+wd
        x0=24+(W*sc)+gap+ox-24  # word starts after symbol ink + gap
        base=oy+H*sc*0.83
        d,wd=word(text,size,ox+W*sc+gap,base)
        vw=ox+W*sc+gap+wd+ox
        return svg(vw,256,P(geom(sc,ox,oy),color_sym)+P(d,color_word))
    else:
        size2=size*0.78; _,wd=word(text,size2,0,0)
        vw=max(256,wd+48); sx=(vw-256)/2
        d,_=word(text,size2,(vw-wd)/2,236+size2*xh/upm)
        vh=236+size2*xh/upm+size2*0.28+24
        return svg(vw,vh,P(geom(sc,ox+sx,oy),color_sym)+P(d,color_word))
for tag,cs,cw in [("",TEAL,INK),("-black","#000000","#000000"),("-white","#FFFFFF","#FFFFFF")]:
    w(f"myanglish-horizontal{tag}.svg",lockup("myanglish",cs,cw))
    w(f"myanglish-stacked{tag}.svg",lockup("myanglish",cs,cw,True))
d,wd=word("myanglish",160,8,150); w("myanglish-wordmark.svg",svg(wd+16,200,P(d,INK)))
# ---- Android adaptive icon (108dp, mark inside 66dp safe zone) ----
asc,aox,aoy=fit(108,30,-0.012)
AND='<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp"\n    android:viewportWidth="108" android:viewportHeight="108">\n    <path android:fillColor="{c}" android:pathData="{d}" />\n</vector>\n'
os.makedirs(os.path.join(OUT,"android"),exist_ok=True)
w("android/ic_launcher_foreground.xml",AND.format(c="#FFFFFF",d=geom(asc,aox,aoy)))
w("android/ic_launcher_monochrome.xml",AND.format(c="#FFFFFF",d=geom(asc,aox,aoy,True)))
w("android/ic_launcher_background.xml",AND.format(c=TEAL,d="M0,0h108v108h-108z"))
print("ok", sc)
