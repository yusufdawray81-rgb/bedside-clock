# Temporary: contact sheets of free photos from Wikimedia Commons, to pick good ones by eye.
import sys,json,time,urllib.parse,urllib.request,urllib.error,io,base64,re,html
from PIL import Image,ImageDraw,ImageOps
shard,of=int(sys.argv[1]),int(sys.argv[2])
UA={'User-Agent':'EdityVideoEditor/1.0 (Android)'}
def get(u,t=30):
    for k in range(5):
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=t).read()
        except urllib.error.HTTPError as e:
            if e.code not in (429,503): raise
            time.sleep(min(60,int(e.headers.get('retry-after') or 5)+1))
    raise IOError('busy '+u)
T=[l.rstrip('\n').split('|') for l in open(sys.argv[3]) if l.strip()]
have=set(sys.argv[4].split(',')) if len(sys.argv)>4 else set()
T=[t for t in T if t[0] not in have]
strip=lambda s: html.unescape(re.sub('<[^>]+>','',s or '')).strip()
def cm(q,limit):
    u='https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode(dict(action='query',format='json',generator='search',gsrsearch=q+' filetype:bitmap',gsrnamespace=6,gsrlimit=limit,prop='imageinfo',iiprop='url|size|extmetadata|mime',iiurlwidth=330,iiextmetadatafilter='LicenseShortName|Artist|ObjectName'))
    try: pages=json.loads(get(u)).get('query',{}).get('pages',{}).values()
    except Exception as e: print('ERR',q,e); return []
    return [p for p in sorted(pages,key=lambda p:p.get('index',0)) if p.get('imageinfo')]
ok=re.compile(r'^(cc0|public domain|cc by \d)',re.I)
for i,(tid,qs,_) in enumerate(T):
    if i%of!=shard: continue
    qs=qs.split(';'); seen=set(); cand=[]
    plan=[(qs[0]+' hastemplate:Unsplash',14),(qs[1]+' hastemplate:Unsplash',8),(qs[0].split()[-1]+' hastemplate:Unsplash',6),(qs[0].split()[0]+' hastemplate:Unsplash',6),(qs[0]+' hastemplate:"Quality image"',5),(qs[0],5)]
    faith={'quran':['Quran open book','Quran rehal stand','mushaf reading','Quran manuscript page'],'beads':['misbaha','tasbih prayer beads Islam','subha beads mosque'],'rug':['prayer rug mosque','mosque carpet interior','sajjada','musalla prayer hall carpet'],'islam':['minaret sunset','mosque night','crescent minaret','Islamic geometric pattern'],'kaaba':['Kaaba','Masjid al-Haram night','Masjid an-Nabawi'],'ramadan':['Ramadan lantern','fanous lantern','dates iftar','Ramadan'],'dua':['mosque window light','mosque silhouette sunset','mihrab','mosque dome interior'],'mosque':['mosque interior','Sheikh Zayed mosque','Sultan Ahmed mosque interior','Nasir ol Molk mosque']}
    if tid in faith: plan=[(q+' hastemplate:"Quality image"',5) for q in faith[tid]]+[(q,6) for q in faith[tid]]+[(q+' hastemplate:Unsplash',4) for q in faith[tid]]
    for q,cap in plan:
        n=0
        for p in cm(q,30):
            ii=p['imageinfo'][0]; m=ii.get('extmetadata',{}); lic=strip(m.get('LicenseShortName',{}).get('value'))
            if n>=cap or len(cand)>=33 or p['title'] in seen or not ok.match(lic) or 'SA' in lic or min(ii['width'],ii['height'])<700 or ii['mime']!='image/jpeg': continue
            seen.add(p['title']); n+=1
            cand.append(dict(url=ii['url'],thumb=ii['thumburl'],page=ii['descriptionurl'],author=strip(m.get('Artist',{}).get('value'))[:60],lic=lic,src='unsplash' if 'Unsplash' in q else 'commons',w=ii['width'],h=ii['height'],title=p['title'][5:65]))
        time.sleep(1)
    W=11; rows=-(-len(cand)//W) or 1
    s=Image.new('RGB',(W*122,rows*178),'#222'); d=ImageDraw.Draw(s)
    for k,c in enumerate(cand):
        x,y=k%W*122,k//W*178
        try: s.paste(ImageOps.fit(Image.open(io.BytesIO(get(c['thumb']))).convert('RGB'),(118,162)),(x,y+14))
        except Exception as e: print('ERR',c['thumb'],e)
        d.text((x+2,y+1),f"{k} {c['src'][:9]} {c['lic']}",fill='white'); time.sleep(.15)
    b=io.BytesIO(); s.save(b,'JPEG',quality=74)
    print('DATA',tid,json.dumps(cand,separators=(',',':')))
    print('PICTURE',tid,base64.b64encode(b.getvalue()).decode(),flush=True)
