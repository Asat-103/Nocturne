import concurrent.futures, gzip, hashlib, json, os, pathlib, re, threading,time,unicodedata,urllib.parse,urllib.request,zipfile
ROOT=pathlib.Path('offline-almanac')
OUT=ROOT/'assets'/'official-almanacs-v1'
OUT.mkdir(parents=True, exist_ok=True)
roles=json.loads(zipfile.ZipFile('Nocturne-9.0.0-Alpha01.apk').read('assets/data/roles.json'))
assert len(roles)==181 and len({r['id'] for r in roles})==181
def normalize(s): return ''.join(c.lower() for c in s if c.isalnum())
def key(title): return hashlib.sha256(title.replace('_',' ').strip().lower().encode()).hexdigest()
def validated(raw, role):
 p=json.loads(raw)['parse']
 assert normalize(p['title'])==normalize(role['name']), (role['name'],p['title'])
 assert type(p['revid']) is int and p['revid']>0
 assert isinstance(p['text'],str) and len(p['text'])>1000 and len(p['text'])<1500000
 assert not any(k in p for k in ['error','errors'])
 sections=[s['line'] for s in p['sections']]
 return {'id':role['id'],'name':role['name'],'revision':p['revid'],'sections':sections,'sha256':hashlib.sha256(raw).hexdigest(),'raw_bytes':len(raw)}
def fetch(role):
 title=role['name']
 file=OUT/(key(title)+'.json.gz')
 if file.exists():
  with gzip.open(file,'rb') as f: raw=f.read()
  return validated(raw,role)|{'gzip_bytes':file.stat().st_size}
 q=urllib.parse.urlencode(dict(action='parse',page=title,prop='text|sections|revid|displaytitle',redirects=1,format='json',formatversion=2),quote_via=urllib.parse.quote)
 req=urllib.request.Request('https://wiki.bloodontheclocktower.com/api.php?'+q,headers={'User-Agent':'Nocturne private personal offline almanac / 1.0','Accept':'application/json'})
 for attempt in range(3):
  try:
   with urllib.request.urlopen(req,timeout=35) as r:
    assert r.status==200 and r.headers.get_content_type()=='application/json'
    wire=r.read(1500001); assert len(wire)<1500001
   raw=json.dumps(json.loads(wire),ensure_ascii=False,separators=(',',':')).encode()
   item=validated(raw,role); payload=gzip.compress(raw,compresslevel=9,mtime=0)
   tmp=file.with_suffix('.tmp');tmp.write_bytes(payload);tmp.replace(file)
   return item|{'gzip_bytes':len(payload)}
  except Exception as e:
   if attempt==2: raise
   time.sleep(2**attempt)
  finally: time.sleep(.45)
good=[]; bad=[]
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as ex:
 for future,role in [(ex.submit(fetch,r),r) for r in roles]:
  try:
   item=future.result();good.append(item)
   print('OK',len(good),item['id'],item['revision'],flush=True)
  except Exception as e:
   bad.append((role['name'],str(e)));print('ERR',role['name'],type(e).__name__,str(e),flush=True)
manifest={'origin':'https://wiki.bloodontheclocktower.com','attribution':'Blood on the Clocktower Wiki / The Pandemonium Institute','scope':'private personal offline app only; not public release','fetched_utc':time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime()),'roles':good}
(ROOT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2))
print('GOOD',len(good),'BAD',len(bad),'raw',sum(x['raw_bytes'] for x in good),'gzip',sum(x['gzip_bytes'] for x in good),flush=True);print(bad,flush=True)
assert not bad and len(good)==len(roles)

