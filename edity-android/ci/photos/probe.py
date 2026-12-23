import sys,json,time,urllib.parse,urllib.request,io,base64
from concurrent.futures import ThreadPoolExecutor
from PIL import Image,ImageDraw,ImageOps
shard,of=int(sys.argv[1]),int(sys.argv[2])
UA={'User-Agent':'Edity/0.9 (Android video editor; https://github.com/yusufdawray81-rgb/bedside-clock)'}
def get(u,t=25): return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=t)
T=[l.rstrip('\n').split('|') for l in open(sys.argv[3]) if l.strip()]
def ov(q,extra,first=[True]):
    u='https://api.openverse.org/v1/images/?q='+urllib.parse.quote(q)+'&license=cc0,pdm,by&mature=false&page_size=20'+extra
    for k in range(3):
        try:
            r=get(u)
            if first[0]: first[0]=False; print('HEADERS',{k:v for k,v in r.headers.items() if 'imit' in k.lower() or 'retry' in k.lower()})
            return json.load(r)['results']
        except urllib.error.HTTPError as e:
            print('HTTP',e.code,q,{k:v for k,v in e.headers.items() if 'imit' in k.lower() or 'retry' in k.lower()})
            if e.code!=429: return []
            time.sleep(20)
        except Exception as e: print('ERR',q,e)
    return []
def thumb(c):
    for u in (c['thumb'],c['url']):
        try: return ImageOps.fit(Image.open(io.BytesIO(get(u,20).read())).convert('RGB'),(118,162))
        except Exception as e: pass
    return None
for i,(tid,qs,_) in enumerate(T):
    if i%of!=shard: continue
    seen=set(); cand=[]
    qs=qs.split(';')
    lists=[ov(qs[0],'&source=stocksnap'),ov(qs[0],'&category=photograph&aspect_ratio=tall'),ov(qs[1],'&category=photograph'),ov(qs[1],'&source=stocksnap'),ov(qs[2],'&category=photograph&aspect_ratio=tall')]
    caps=[8,8,7,4,6]
    for l,cap in zip(lists,caps):
        n=0
        for p in l:
            if n>=cap or p['url'] in seen or min(p.get('width') or 999,p.get('height') or 999)<500: continue
            seen.add(p['url']); n+=1
            cand.append(dict(url=p['url'],thumb=p.get('thumbnail') or p['url'],page=p.get('foreign_landing_url'),author=p.get('creator') or '',lic=p['license'],ver=p.get('license_version'),src=p.get('source'),w=p.get('width'),h=p.get('height'),title=(p.get('title') or '')[:60]))
        time.sleep(1.2)
    with ThreadPoolExecutor(8) as ex: th=list(ex.map(thumb,cand))
    W=11; rows=-(-len(cand)//W) or 1
    s=Image.new('RGB',(W*122,rows*178),'#222'); d=ImageDraw.Draw(s)
    for k,(c,im) in enumerate(zip(cand,th)):
        x,y=k%W*122,k//W*178
        if im: s.paste(im,(x,y+14))
        d.text((x+2,y+1),f"{k} {c['src'][:9]} {c['lic']}",fill='white')
    b=io.BytesIO(); s.save(b,'JPEG',quality=72)
    print('DATA',tid,json.dumps(cand,separators=(',',':')))
    print('PICTURE',tid,base64.b64encode(b.getvalue()).decode(),flush=True)
