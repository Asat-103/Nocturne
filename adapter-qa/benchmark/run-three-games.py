#!/usr/bin/env python3
"""Actual official desktop JNI + production Java adapter/model, seven isolated profiles, local SMP only.
Private QR capabilities and role digests travel only over in-memory IPC; never written to logs/checkpoints.
"""
import os,sys,pathlib,subprocess,threading,queue,time,json,socket,uuid,secrets,hmac,hashlib,base64,concurrent.futures
q=pathlib.Path(__file__).resolve().parent;root=q.parent.parent
sdk=root/'android-native-sdk/jdk/bin/java';resources=root/'simplex-native-startup/desktop/opt/simplex/lib/app/resources'
env=dict(os.environ,LD_PRELOAD=str(root/'simplex-native-startup/loopback_only.so'),LD_LIBRARY_PATH=str(resources))
classes=pathlib.Path(os.environ.get('QA_CLASSES',str(q/'classes')))
cp=':'.join([str(classes),str(q.parent/'json.jar'),str(root/'nocturne-towns/libs/zxing-core-3.5.3.jar')])
fixture=pathlib.Path(os.environ.get('QA_GAME_FIXTURES',str(q/('fixture-'+uuid.uuid4().hex[:8]))))
fixture.mkdir(parents=True,exist_ok=False)
logs=pathlib.Path(os.environ.get('QA_GAME_LOGS',str(q/('evidence-'+fixture.name))))
logs.mkdir(parents=True,exist_ok=False)
roles=root/'nocturne-towns/assets/data/roles.json'
workers={};checks=0;done=[];counter=0;guard_records=[];started=0
class RpcError(Exception):
 def __init__(self,r):self.category=r.get('category','Unknown');self.code=r.get('code','');self.at=r.get('at','');self.diag=r.get('diagnostics','');super().__init__(self.category+' '+self.code+' '+self.at)
def ck(x,tag):
 global checks
 if not x:raise AssertionError(tag)
 checks+=1
def say(s):print(s,flush=True)
class Worker:
 def __init__(self,i):
  self.i=i;self.home=fixture/('profile'+str(i));self.home.mkdir(exist_ok=True)
  self.p=subprocess.Popen([str(sdk),'-Xmx150m','-Djava.library.path='+str(resources),'-cp',cp,'com.nocturne.towns.transport.NativeGameWorker',str(self.home),'Fixture Member '+str(i),str(roles)],env=env,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,bufsize=1)
  self.events=queue.Queue();self.guard=None;self.nonrpc=0;self.lock=threading.Lock();self.reader=threading.Thread(target=self.pull,daemon=True);self.reader.start()
 def pull(self):
  for line in self.p.stdout:
   line=line.strip()
   if line.startswith('RPC:'):
    try:self.events.put(json.loads(line[4:]))
    except Exception:self.events.put({'exit':'invalid RPC frame'})
   elif line.startswith('NON_LOOPBACK_ATTEMPTS_DENIED='):self.guard=line
   else:self.nonrpc+=1 # deliberately discard raw engine output
  self.events.put({'exit':'worker closed'})
 def send(self,op,**kw):
  global counter
  with self.lock:
   counter+=1;rid=counter
   self.p.stdin.write(json.dumps(dict(id=rid,op=op,**kw),separators=(',',':'))+'\n');self.p.stdin.flush()
   return rid
 def wait(self,rid,timeout=150):
  response=self.events.get(timeout=timeout)
  if response.get('id')!=rid:raise RuntimeError('RPC interrupted peer '+str(self.i))
  if not response.get('ok'):raise RpcError(response)
  return response.get('value')
 def call(self,op,timeout=150,**kw):return self.wait(self.send(op,**kw),timeout)
 def close(self):
  if self.p.poll() is not None:return
  try:self.call('close',timeout=15)
  except Exception:pass
  try:self.p.wait(timeout=20)
  except subprocess.TimeoutExpired:self.p.terminate();self.p.wait(timeout=10)
  self.reader.join(timeout=3)
  guard_records.append(dict(peer=self.i,code=self.p.returncode,guard=self.guard));ck(self.p.returncode==0 and self.guard=='NON_LOOPBACK_ATTEMPTS_DENIED=0','actual worker exited clean, loopback guard zero');say('peer'+str(self.i)+' '+self.guard)
def start(i):
 global started
 w=Worker(i);workers[i]=w;started+=1;w.call('connect');say('PASS actual native core profile '+str(i)+' initialized');return w
def close(i):
 w=workers.pop(i);w.close()
def batch(indices,op,params):
 ids={i:workers[i].send(op,**params(i)) for i in indices}
 # responses are immediately consumed in each worker; retrieve results after all were issued
 return {i:workers[i].wait(ids[i]) for i in indices}
def until(fn,label,timeout=240):
 end=time.monotonic()+timeout;last=None
 while time.monotonic()<end:
  try:
   value=fn()
   if value:ck(True,label);return value
  except (RpcError,KeyError,IndexError,queue.Empty) as e:last=e
  time.sleep(.4)
 raise AssertionError('timeout '+label+((' '+str(last)) if isinstance(last,RpcError) else ''))
def town_lookup(i,name):
 return next((a['alias'] for a in workers[i].call('towns') if a['name']==name),None)
def topology(indices,name,expected):
 replies=batch(indices,'topology',lambda i:{})
 groups={i:next((g for g in reply if g['name']==name),None) for i,reply in replies.items()}
 if any(g is None for g in groups.values()):return None
 mesh={i:{m['member'] for m in g['members'] if m['active']} for i,g in groups.items()}
 own={g['own'] for g in groups.values()}
 if len(own)!=len(indices) or any(len(x)!=expected for x in mesh.values()):return None
 if len({frozenset(x) for x in mesh.values()})!=1:return None
 return groups
def invite_with_explicit_retry(owner,town):
 for attempt in range(3):
  try:return workers[owner].call('invite',town=town)
  except RpcError as e:
   if 'relay-ready-retry' not in e.diag and 'retry_prepared' not in e.diag:raise
   say('SAFE explicit invite retry (provider prepared alternative, no implicit resend)')
   time.sleep(1)
 raise AssertionError('invite retries exhausted')
def add_member(owner,i,name,aliases):
 if i not in workers:start(i)
 encoded=invite_with_explicit_retry(owner,aliases[owner])
 try:
  for attempt in range(2):
   try:workers[i].call('join',invite=encoded);break
   except RpcError as e:
    if attempt or ('relay-ready-retry' not in e.diag and 'retry_prepared' not in e.diag):raise
    say('SAFE explicit join retry of same fixture invitation')
 finally:encoded=None
 alias=until(lambda:town_lookup(i,name),'actual join alias peer'+str(i),300);aliases[i]=alias
 until(lambda:workers[i].call('state',town=alias)['synced'],'authenticated guest sync',300)
 say('PASS actual one-use QR invitation joined peer'+str(i))
def create_town(owner,guests,name):
 aliases={owner:workers[owner].call('createTown',name=name)}
 say('PASS actual private provider town created '+name)
 for i in guests:add_member(owner,i,name,aliases)
 groups=until(lambda:topology(list(aliases),name,len(aliases)),'complete authenticated group mesh every profile',360)
 say('PASS actual provider member mesh '+str(len(aliases))+' peers fully active before owner-offline eligibility')
 return aliases,groups
def states(indices,aliases,gid):
 return batch(indices,'state',lambda i:dict(town=aliases[i],game=gid))
def public(v):
 game=v.get('game');return {k:game[k] for k in ['id','st','revision','stage','phase','cycle','locked','script','roster','seats','slots']} if game else None
def converge(indices,aliases,gid,condition,label,timeout=240):
 def probe():
  st=states(indices,aliases,gid);views=[public(x) for x in st.values()]
  if any(v is None for v in views) or any(v!=views[0] for v in views[1:]) or not condition(views[0],st):return None
  return st
 return until(probe,label,timeout)
def archives(indices,aliases,gid,published,winner):
 def probe():
  st=states(indices,aliases,gid)
  for v in st.values():
   a=next((x for x in v['archives'] if x['game']==gid),None)
   if v.get('game') is not None or a is None or a['published']!=published or a['publishedCount']!=(5 if published else 0) or a['winner']!=winner or a['count']!=5 or a['cycle']!=2:return None
  return st
 return until(probe,'archived complete round on every participant',300)
def hmac_digest(nonce,data):return hmac.new(base64.b64decode(nonce),data.encode(),hashlib.sha256).hexdigest()
def run_game(number,aliases,groups,st,players,observers,publish,winner):
 indices=[st]+players+observers;t=aliases[st];nonce=base64.b64encode(secrets.token_bytes(32)).decode()
 marker='__PRIVATE_ASSIGNMENT_FIXTURE_GAME_'+str(number)+'__';title='Benchmark Game '+str(number)
 baseline=checks
 gid=workers[st].call('createGame',town=t,title=title)
 ck(gid not in [x['game'] for x in done],'distinct game UUID')
 converge(indices,aliases,gid,lambda v,s:v['stage']=='JOINING' and v['script']=='Trouble Brewing' and v['roster']>=20,'actual public roster and pinned game')
 say('PASS game '+str(number)+' actual full public TB roster pinned')
 for i in players:workers[i].call('joinGame',town=aliases[i],game=gid)
 host_state=converge(indices,aliases,gid,lambda v,s:len(v['seats'])==5,'all five joined exact public seats')[st]
 pv=states(players,aliases,gid);ck(set(x['peer'] for x in host_state['game']['seats'])==set(pv[i]['ownPeer'] for i in players),'correct actual player identities')
 say('PASS game '+str(number)+' five actual players joined')
 workers[st].call('lock',town=t,game=gid)
 converge(indices,aliases,gid,lambda v,s:v['stage']=='LOCKED' and v['locked']==5 and all(s[i]['game']['ready'] for i in [st]+players),'locked and private direct routes ready',360)
 workers[st].call('bag',town=t,game=gid,marker=marker)
 draw=converge(indices,aliases,gid,lambda v,s:v['stage']=='DRAWING' and len(v['slots'])==5 and not any(x['claimed'] for x in v['slots']),'five numbered face-down slots') 
 ck([x['number'] for x in draw[st]['game']['slots']]==[1,2,3,4,5],'slot numbering stable')
 say('PASS game '+str(number)+' all five routes ready, exact bag, public numbered slots')
 batch(players,'prewarm',lambda i:{})
 role_hashes=[];role_by_player={};timings=[];receipts={}
 time.sleep(3.0);contested=draw[st]['game']['slots'][0]['id'];race=players if number==3 else players[:2]
 targets={i:contested if index<2 else draw[st]['game']['slots'][index-1]['id'] for index,i in enumerate(race)}
 pending={i:workers[i].send('claim',town=aliases[i],game=gid,token=targets[i],nonce=nonce) for i in race}
 won=[];lost=[]
 for i,rid in pending.items():
  try:
   x=workers[i].wait(rid);ck(not x.get('noReveal') and 'roleDigest'in x and x['elapsedMs']<=7000,'actual contested role received <=7 seconds');won.append(i);role_hashes.append(x['roleDigest']);role_by_player[i]=x['roleDigest'];timings.append(x['elapsedMs']);receipts[i]=x['receipt']
  except RpcError as e:
   if e.code!='TOKEN_UNAVAILABLE':raise
   lost.append(i)
 ck(len(won)==(4 if number==3 else 1) and len(lost)==1,'actual contested slot exactly one winner, all other requested distinct slots win, loser eligible')
 converge(indices,aliases,gid,lambda v,s:v['slots'][0]['claimed'] and sum(x['claimed'] for x in v['slots'])==len(won),'all peers grey actual burst slots')
 say('PASS game '+str(number)+' actual simultaneous '+str(len(race))+' requests, '+str(len(won))+' timely distinct private roles max '+str(max(timings))+'ms; contested loser rejected')
 workers[lost[0]].call('prewarm')
 for i in players:
  if i in won:continue
  view=converge(indices,aliases,gid,lambda v,s:any(not x['claimed'] for x in v['slots']),'current slot projection before draw')[st]['game']
  slot=next(x['id'] for x in view['slots'] if not x['claimed'])
  time.sleep(3.0) # human-realistic spacing after all actual public slot updates converge
  x=workers[i].call('claim',town=aliases[i],game=gid,token=slot,nonce=nonce)
  ck(not x.get('noReveal') and 'roleDigest'in x and x['elapsedMs']<=7000,'actual timed role received <=7 seconds')
  receipts[i]=x['receipt'];role_hashes.append(x['roleDigest']);role_by_player[i]=x['roleDigest'];timings.append(x['elapsedMs'])
  converge(indices,aliases,gid,lambda v,s:sum(x['claimed'] for x in v['slots'])==len(receipts),'all peers grey claimed slots');say('PASS game '+str(number)+' timed role '+str(len(receipts))+'/5, '+str(x['elapsedMs'])+'ms')
 expected=['chef','empath','washerwoman','poisoner','imp']
 ck(sorted(role_hashes)==sorted(hmac_digest(nonce,r) for r in expected),'five distinct shown roles exact bag')
 check=workers[st].call('privateCheck',town=t,game=gid,nonce=nonce)
 ck(check['count']==5 and check['actualDigest']==hmac_digest(nonce,'\n'.join(sorted(expected))),'ST-only actual role assignment exact bag')
 for i in players:ck(check['shownByPeer'][workers[i].call('state',town=aliases[i],game=gid)['ownPeer']]==role_by_player[i],'each actual shown role matches that guest assignment')
 say('PASS game '+str(number)+' actual five timed draws; max '+str(max(timings))+'ms; contested role and retry verified')
 # Guest restart after role seen, not retrying any reveal. Confirm private receipt cannot return again.
 restart=players[-1];close(restart);start(restart)
 until(lambda:workers[restart].call('state',town=aliases[restart],game=gid).get('game',{}).get('stage')=='DRAWING','guest encrypted store restart catches draw',300)
 ck(workers[restart].call('replay',town=aliases[restart],game=gid,token=receipts[restart]),'restarted player cannot re-view consumed role')
 for i in players+observers:
  ck(workers[i].call('denyPrivate',town=aliases[i],game=gid),'non-storyteller cannot get private map')
  ck(workers[i].call('scan',marker=marker),'no private assignment marker persisted on player')
 workers[st].call('start',town=t,game=gid)
 converge(indices,aliases,gid,lambda v,s:v['stage']=='PLAYING' and v['phase']=='NIGHT' and v['cycle']==1,'actual game started night one')
 for step,phase,cycle in [('day1','DAY',1),('night2','NIGHT',2),('day2','DAY',2)]:
  workers[st].call('grim',town=t,game=gid,step=step)
  v=converge(indices,aliases,gid,lambda v,s:v['phase']==phase and v['cycle']==cycle,'normal Grim public projection '+step)[st]['game']
  ck([x['name'] for x in v['seats']]==['Seat 1','Seat 2','Seat 3','Seat 4','Seat 5'],'named seat order from normal Grim')
  ck(not v['seats'][0]['alive'] and v['seats'][0]['vote']==(step=='day1'),'shroud and dead vote exact')
  if step=='day2':ck(not v['seats'][1]['alive'] and v['seats'][1]['vote'],'second shroud public')
 final_digest=workers[st].call('swap',town=t,game=gid,nonce=nonce)
 for i in players+observers:ck(workers[i].call('scan',marker=marker),'private swapped map not published')
 workers[players[0]].call('chat',town=aliases[players[0]],text='Fixture table message game '+str(number))
 until(lambda:all(workers[i].call('hasChat',town=aliases[i],text='Fixture table message game '+str(number)) for i in indices),'actual game chat received',300)
 audit=batch(indices,'historyAudit',lambda i:dict(game=gid,marker=marker));ck(all(x>0 for x in audit.values()),'actual provider group history decoded; no private lane/marker before explicit finish')
 workers[st].call('finish',town=t,game=gid,publish=publish,winner=winner)
 archives(indices,aliases,gid,publish,winner)
 for i in indices:
  digest=workers[i].call('archiveDigest',town=aliases[i],game=gid,nonce=nonce)
  ck(digest==(final_digest if publish else None),'final archive reveal matches explicit decision')
 proof=dict(game=gid,number=number,actualTownName=groups[st]['name'],storytellerLocalProviderGroup=groups[st]['group'],ownerHost=groups[st]['owner'],players=5,completed=True,result=winner,explicitGrimReveal=publish,roleViews=5,maximumTapToReceiptMs=max(timings),timingsSortedMs=sorted(timings),contestedSlotOneWinner=True,simultaneousInitialRequests=len(race),simultaneousTimedRoleViews=len(won),restartedGuestNoReplay=True,normalGrimProjection=['named/reorder','day1/shroud/ghost vote','night2/spent vote','day2/second shroud','private role swap'],archivePeers=len(indices),checks=checks-baseline)
 done.append(proof)
 path=logs/('game'+str(number)+'.json');path.write_text(json.dumps(proof,indent=2)+'\n')
 (logs/'progress.json').write_text(json.dumps(dict(completed=done,checks=checks),indent=2)+'\n')
 say('COMPLETED '+str(number)+' / 3 full actual game '+gid+' in '+groups[st]['name']+'; proof '+str(path))
 return gid
relaylog=open(logs/'relay.log','w')
relay=subprocess.Popen([str(root/'simplex-native-startup/relay.sh'),'start'],stdout=relaylog,stderr=relaylog)
exitcode=1
try:
 for attempt in range(100):
  try:
   with socket.create_connection(('127.0.0.1',15223),timeout=.5):pass
   say('PASS isolated local official SMP reachable');break
  except OSError:time.sleep(.3)
 else:raise RuntimeError('local relay not ready')
 say('BENCHMARK evidence directory '+str(logs))
 start(0)
 townA='Fixture Town A';a,ag=create_town(0,list(range(1,6)),townA)
 game1=run_game(1,a,ag,0,[1,2,3,4,5],[],False,'GOOD')
 add_member(0,6,townA,a)
 ag=until(lambda:topology(list(a),townA,len(a)),'all seven actual group members present before owner exits',360)
 say('PASS added sixth guest after first game; full seven-peer actual group mesh')
 close(0);start(0)
 until(lambda:workers[0].call('state',town=a[0],game=game1)['archives'] and workers[0].call('hasChat',town=a[0],text='Fixture table message game 1'),'owner restart archive/chat persisted',300)
 close(0);say('PASS original social owner process offline before non-owner game')
 game2=run_game(2,a,ag,1,[2,3,4,5,6],[],True,'EVIL')
 close(6)
 ck(not ag[1]['owner'],'actual nonowner ST in established town')
 start(0)
 until(lambda:any(x['game']==game2 and x['published'] for x in workers[0].call('state',town=a[0],game=game2)['archives']),'offline owner reconnect catches explicit archive',300)
 townB='Fixture Town B';b,bg=create_town(1,[0,2,3,4,5],townB)
 ck(ag[1]['group']!=bg[1]['group'],'two distinct native provider group IDs on same actual profile')
 ck(a[1]!=b[1],'two distinct local town aliases')
 game3=run_game(3,b,bg,1,[0,2,3,4,5],[],False,'GOOD')
 for i in [0,1,2,3,4,5]:
  av=workers[i].call('state',town=a[i],game=game1)['archives'];bv=workers[i].call('state',town=b[i],game=game3)['archives']
  ck(set(x['game'] for x in av)=={game1,game2} and set(x['game'] for x in bv)=={game3},'no cross-town archive contamination')
 start(6);ck(town_lookup(6,townB) is None and workers[6].call('scan',marker='__PRIVATE_ASSIGNMENT_FIXTURE_GAME_3__'),'nonmember excluded from Town B')
 ck(len(done)==3 and len({x['game']for x in done})==3 and len({x['actualTownName']for x in done})==2,'hard benchmark 3 complete distinct games 2 actual private groups')
 for i in list(workers):close(i)
 ck(len(guard_records)==started and all(x['guard']=='NON_LOOPBACK_ATTEMPTS_DENIED=0' for x in guard_records),'all actual native processes loopback guard verified')
 result=dict(passed=True,checks=checks,games=done,guardProcesses=len(guard_records),scope='actual official desktop native JNI, production Java transport/model, isolated local SMP; not human, Android handset, public Internet or cellular')
 (logs/'FINAL.json').write_text(json.dumps(result,indent=2)+'\n')
 say('HARD BENCHMARK PASS '+str(checks)+' checks: 3 complete games, 2 native provider towns, 15 actual private timed role views. Not handset/Internet proof.')
 exitcode=0
except Exception as e:
 if isinstance(e,RpcError):say('FAIL actual benchmark '+str(e)+' '+e.diag.replace('\n',' '))
 else:say('FAIL actual benchmark '+type(e).__name__+' '+str(e))
 (logs/'FINAL.json').write_text(json.dumps(dict(passed=False,completed=done,checks=checks,error=type(e).__name__),indent=2)+'\n')
finally:
 for i in list(workers):
  try:close(i)
  except Exception:pass
 if relay.poll() is None:relay.terminate()
 try:relay.wait(timeout=10)
 except subprocess.TimeoutExpired:relay.kill();relay.wait()
 relaylog.close()
sys.exit(exitcode)
