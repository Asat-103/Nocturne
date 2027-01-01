#!/usr/bin/env python3
"""Resolve the pinned Robolectric/JUnit runtime directly from Maven POMs.
AARs supply classes.jar for the pure JVM test classpath.
No Gradle build or application classes are touched."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import collections,subprocess,os,re,sys,zipfile,threading,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parent
DEPS=ROOT/'deps';POMS=ROOT/'poms';POMS.mkdir(exist_ok=True);DEPS.mkdir(exist_ok=True)
CENTRAL='https://repo.maven.apache.org/maven2'
GOOGLE='https://dl.google.com/dl/android/maven2'
CENTRAL_MIRRORS=[CENTRAL,'https://maven-central.storage-download.googleapis.com/maven2','https://repo1.maven.org/maven2']
N={'m':'http://maven.apache.org/POM/4.0.0'}
def txt(node,name,default=''):
 if node is None:return default
 e=node.find('m:'+name,N)
 return (e.text or '').strip() if e is not None else default
def path(g,a,v,ext):
 return f'{g.replace(".","/")}/{a}/{v}/{a}-{v}.{ext}'
def fetch(g,a,v,ext,dst):
 if dst.exists() and dst.stat().st_size>100:return dst
 temp=dst.with_suffix(dst.suffix+'.'+str(threading.get_ident())+'.tmp')
 for repo in ([GOOGLE]+CENTRAL_MIRRORS if g.startswith('androidx.') else CENTRAL_MIRRORS+[GOOGLE]):
  p=subprocess.run(['curl','-fsSL','--connect-timeout','12','--max-time','60','--speed-time','20','--speed-limit','1024',repo+'/'+path(g,a,v,ext),'-o',str(temp)],stdout=subprocess.DEVNULL,stderr=subprocess.PIPE,text=True)
  if p.returncode==0:
   try:temp.replace(dst)
   except FileExistsError:
    if not dst.is_file():raise
    temp.unlink(missing_ok=True)
   return dst
 raise RuntimeError(f'could not fetch {g}:{a}:{v}:{ext}: {p.stderr.strip()}')
def sub(s,props):
 for _ in range(10):
  nxt=re.sub(r'\$\{([^}]+)\}',lambda m:props.get(m.group(1),m.group(0)),s)
  if nxt==s:break
  s=nxt
 return s
CACHE={}
def model(g,a,v):
 k=(g,a,v)
 if k in CACHE:return CACHE[k]
 file=fetch(g,a,v,'pom',POMS/f'{g}.{a}-{v}.pom')
 node=ET.parse(file).getroot()
 parent=node.find('m:parent',N)
 props={};managed={};deps=[]
 if parent is not None:
  pg,pa,pv=txt(parent,'groupId'),txt(parent,'artifactId'),txt(parent,'version')
  if pg and pa and pv and '${' not in pv:
   parprops,parmanaged,pardeps=model(pg,pa,pv);props.update(parprops);managed.update(parmanaged)
 props.update({'project.groupId':g,'pom.groupId':g,'project.artifactId':a,'pom.artifactId':a,'project.version':v,'pom.version':v,'version':v})
 if parent is not None:
  props.update({'project.parent.version':txt(parent,'version'),'parent.version':txt(parent,'version')})
 p=node.find('m:properties',N)
 if p is not None:
  for ch in p:props[ch.tag.split('}')[-1]]=(ch.text or '').strip()
 for key,val in list(props.items()):props[key]=sub(val,props)
 dman=node.find('m:dependencyManagement/m:dependencies',N)
 if dman is not None:
  for d in dman.findall('m:dependency',N):
   dg,da,dv=(sub(txt(d,x),props) for x in ('groupId','artifactId','version'))
   typ=sub(txt(d,'type','jar'),props);scope=txt(d,'scope')
   if typ=='pom' and scope=='import' and dv and '${' not in dv:
    _,bom,_=model(dg,da,dv);managed.update(bom)
   elif dv:managed[(dg,da)]=dv
 for d in node.findall('m:dependencies/m:dependency',N):
  dg,da,dv=(sub(txt(d,x),props) for x in ('groupId','artifactId','version'))
  scope=txt(d,'scope','compile');optional=txt(d,'optional')=='true'
  if scope not in ('compile','runtime') or optional:continue
  if not dv:dv=managed.get((dg,da),'')
  dv=sub(dv,props)
  typ=txt(d,'type','jar')
  if not dv or '${' in dv:
   raise RuntimeError(f'Unresolved {dg}:{da}:{dv} from {g}:{a}:{v}')
  if dv.startswith('[') or dv.startswith('('):
   dv=dv.strip('[]()').split(',')[0]
  deps.append((dg,da,dv,typ))
 CACHE[k]=(props,managed,deps)
 return CACHE[k]
def expand(coords):
 g,a,v,typ=coords
 _,_,children=model(g,a,v)
 # Robolectric excludes all transitive dependencies of AndroidX test AARs;
 # its APIs see the supplied classes.jar, not Android test's own environment.
 if g in ('androidx.test','androidx.test.espresso') or (g,a)==('com.google.testparameterinjector','test-parameter-injector'):
  children=[]
 return coords,children
def install(coords):
 g,a,v,typ=coords
 if typ not in ('jar','aar'):return
 dst=DEPS/f'{g}.{a}-{v}.{typ}'
 if typ=='aar' and dst.with_suffix('.jar').is_file():return
 f=fetch(g,a,v,typ,dst)
 if typ=='aar':
  jar=f.with_suffix('.jar')
  if not jar.exists():
   with zipfile.ZipFile(f)as z:jar.write_bytes(z.read('classes.jar'))
  f.unlink()
 print(f'{g}:{a}:{v} ({(f.with_suffix(".jar") if typ=="aar" else f).stat().st_size:,} bytes)',flush=True)
roots=[('org.robolectric','robolectric','4.14.1','jar'),('junit','junit','4.13.2','jar')]
seen=set();queue=roots;ordered=[]
with ThreadPoolExecutor(max_workers=12) as ex:
 while queue:
  batch=[]
  for coord in queue:
   if coord[:2] in seen:continue
   seen.add(coord[:2]);batch.append(coord);ordered.append(coord)
  queue=[]
  for coord,children in ex.map(expand,batch):queue+=children
 print(f'Resolved {len(ordered)} artifacts',flush=True)
 list(ex.map(install,ordered))
(ROOT/'classpath.txt').write_text(os.pathsep.join(str(DEPS/f'{g}.{a}-{v}.jar') for g,a,v,typ in ordered if typ in ('jar','aar')))
print('READY',flush=True)
