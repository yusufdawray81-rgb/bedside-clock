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
    try:
        for k in range(6):
            r=json.loads(get(u))
            if 'error' not in r: break
            print('BUSY',q,str(r['error'])[:160]); time.sleep(8*(k+1))
        pages=r.get('query',{}).get('pages',{}).values()
    except Exception as e: print('ERR',q,e); return []
    return [p for p in sorted(pages,key=lambda p:p.get('index',0)) if p.get('imageinfo')]
ok=re.compile(r'^(cc0|public domain|cc by \d)',re.I)
for i,(tid,qs,_) in enumerate(T):
    if i%of!=shard: continue
    qs=qs.split(';'); seen=set(); cand=[]
    plan=[(qs[0]+' hastemplate:Unsplash',14),(qs[1]+' hastemplate:Unsplash',8),(qs[0].split()[-1]+' hastemplate:Unsplash',6),(qs[0].split()[0]+' hastemplate:Unsplash',6),(qs[0]+' hastemplate:"Quality image"',5),(qs[0],5)]
    U=' hastemplate:Unsplash'
    more={
     'quran':['Quran','Quran page','Quran manuscript folio','Holy Quran','Koran book','mushaf','reading Quran','Quran calligraphy'],
     'beads':['misbaha','tasbih','subha prayer beads','prayer beads','rosary beads Islam','tespih'],
     'rug':['prayer rug','mosque carpet','musalla','prayer mat','mosque floor','mosque interior carpet'],
     'kaaba':['Kaaba','Masjid al-Haram','Mecca mosque','Medina Prophet mosque'],
     'ramadan':['Ramadan lantern','fanous','dates fruit','Medjool dates','date palm fruit','crescent moon','iftar'],
     'city':['city'+U,'skyline'+U,'street'+U,'skyscraper'+U,'buildings'+U],
     'clock':['clock'+U,'watch'+U,'time'+U,'hourglass','sand timer','clock face'],
     'workspace':['desk'+U,'workspace'+U,'office'+U,'desk computer'+U,'working'+U],
     'money':['money'+U,'coins'+U,'cash'+U,'banknotes','coins'],
     'savings':['coins'+U,'piggy bank','jar'+U,'money'+U],
     'shop':['shop'+U,'store'+U,'market'+U,'cafe'+U],
     'tidy':['room'+U,'minimal'+U,'interior'+U,'white room'+U,'shelf'+U],
     'medicine':['hospital'+U,'medicine'+U,'stethoscope','pills','doctor'+U],
     'fail':['broken'+U,'abandoned'+U,'crumpled paper','empty road'+U,'cracked'+U],
     'football':['football'+U,'soccer'+U,'stadium'+U,'soccer ball','football pitch','goalkeeper'],
     'cricket':['cricket bat','cricket ball','cricket ground','cricket stadium','cricket match'],
     'forest':['forest'+U,'trees'+U,'woods'+U,'fog forest'+U],
     'ocean':['ocean'+U,'sea'+U,'waves'+U,'beach'+U],
     'walking':['path'+U,'walking'+U,'trail'+U,'road forest'+U],
     'running':['running'+U,'runner'+U,'sneakers'+U,'track'+U],
     'travel':['airplane'+U,'plane window'+U,'airport'+U,'suitcase'+U,'passport'],
     'love':['wedding'+U,'couple hands'+U,'rings'+U,'heart'+U],
     'family':['family'+U,'father'+U,'children'+U,'grandmother'+U],
     'team':['team'+U,'together'+U,'rowing'+U,'group'+U],
     'charity':['hands'+U,'give'+U,'holding'+U,'hand'+U],
     'school':['classroom'+U,'school'+U,'blackboard','chalkboard','pencils'+U],
     'study':['books'+U,'notes'+U,'notebook'+U,'student'+U],
     'planner':['planner'+U,'checklist'+U,'list'+U,'agenda'+U,'notebook pen'+U],
     'science':['laboratory'+U,'science'+U,'microscope','lab'+U],
     'history':['ruins'+U,'ancient'+U,'castle'+U,'column'+U],
     'shower':['shower'+U,'ice'+U,'bathroom'+U,'water splash'+U],
     'sleepy':['sleep'+U,'tired'+U,'pillow'+U,'sleeping cat'+U],
     'fruit':['fruit'+U,'apples'+U,'berries'+U,'vegetables'+U,'oranges'+U],
     'junk':['burger'+U,'pizza'+U,'fries'+U,'donuts'+U,'chocolate'+U],
     'water':['glass water'+U,'bottle'+U,'drinking glass','glass of water','water glass'],
     'stocks':['chart'+U,'graph'+U,'screen'+U,'finance'+U],
     'meeting':['meeting'+U,'handshake','suit'+U,'conference'+U,'laptop team'+U],
     'mind':['thinking'+U,'chess'+U,'alone'+U,'silhouette'+U],
     'stress':['fog'+U,'alone'+U,'dark'+U,'foggy road'+U],
     'gift':['gift'+U,'present'+U,'box ribbon'+U],
     'clothes':['clothes'+U,'shoes'+U,'jacket'+U,'shirt'+U,'fashion store'+U],
     'calendar':['calendar'+U,'calendar','planner'+U],
     'robot':['robot'+U,'robot','robotic hand'],
     'technology':['circuit'+U,'server','technology'+U,'computer chip'+U,'cables'+U],
     'friends':['friends'+U,'campfire people'+U,'people silhouette'+U],
     'phone':['iphone'+U,'smartphone'+U,'phone'+U,'phone dark'+U]}
    if tid not in more: continue
    plan=[(q,9 if len(more[tid])<5 else 7) for q in more[tid]]
    for q,cap in plan:
        n=0
        for p in cm(q,30):
            ii=p['imageinfo'][0]; m=ii.get('extmetadata',{}); lic=strip(m.get('LicenseShortName',{}).get('value'))
            if n>=cap or len(cand)>=33 or p['title'] in seen or not ok.match(lic) or 'SA' in lic or min(ii['width'],ii['height'])<700 or ii['mime']!='image/jpeg': continue
            seen.add(p['title']); n+=1
            cand.append(dict(url=ii['url'],thumb=ii['thumburl'],page=ii['descriptionurl'],author=strip(m.get('Artist',{}).get('value'))[:60],lic=lic,src='unsplash' if 'Unsplash' in q else 'commons',w=ii['width'],h=ii['height'],title=p['title'][5:65]))
        time.sleep(1.5)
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
