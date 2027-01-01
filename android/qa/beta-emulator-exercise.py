"""Exercise installed beta through actual Android touch input, never a native host renderer.
Run only on a disposable emulator with a synthetic or explicitly authorized test game.
The driver repeats screen workflows for a minimum of 20 minutes; review logs and visual evidence.
"""
import subprocess,sys,re,time,xml.etree.ElementTree as ET,json,argparse
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument("--adb",required=True)
p.add_argument("--output",required=True,type=Path)
p.add_argument("--seconds",type=int,default=1200)
p.add_argument("--skip-homebrew-enable",action="store_true")
p.add_argument("--only",choices=["more","scripts","glossary","setup","keyboard"])
p.add_argument("--viewport",default="411x820",help="Size in dp for a focused follow-up")
a=p.parse_args()
out=a.output;out.mkdir(parents=True,exist_ok=True)
pkg="com.pocketgrimoire.nativegrimoire"
comp=pkg+"/com.pocketgrimoire.v2.nativeapp.MainActivity"
start=time.monotonic()
checks={"pass":0,"fail":0,"actions":0,"layouts":{}}
logf=(out/"exercise.log").open("w",encoding="utf-8",buffering=1)
seq=0
def log(msg):
 line=f"[{time.monotonic()-start:07.1f}s] {msg}"
 print(line,flush=True);logf.write(line+"\n")
def adb(*args,timeout=40):
 return subprocess.check_output([a.adb,*map(str,args)],stderr=subprocess.STDOUT,timeout=timeout)
def shell(*args,timeout=40):return adb("shell",*args,timeout=timeout).decode("utf-8","replace")
def bounds(n):
 return list(map(int,re.findall(r"-?\d+",n.get("bounds",""))))
def dump():
 for k in range(2):
  try:
   r=shell("uiautomator","dump","/sdcard/nocturne-beta-qa.xml",timeout=28)
   if "dumped" not in r.lower():raise RuntimeError(r.strip())
   return ET.fromstring(adb("exec-out","cat","/sdcard/nocturne-beta-qa.xml"))
  except Exception as e:
   log(f"UI dump retry: {type(e).__name__}")
 raise RuntimeError("UI hierarchy unavailable")
def nodes(tree):
 return [n for n in tree.iter("node") if len(bounds(n))==4 and bounds(n)[2]>bounds(n)[0] and bounds(n)[3]>bounds(n)[1]]
def find(tree,regex,clickable=None):
 candidates=[]
 for n in nodes(tree):
  if clickable is not None and (n.get("clickable")=="true")!=clickable:continue
  if any(re.search(regex,n.get(attr,""),re.I) for attr in ("text","content-desc")):candidates.append(n)
 return next(iter(sorted(candidates,key=lambda n:n.get("clickable")!="true")),None)
def tapnode(n):
 b=bounds(n);shell("input","tap",(b[0]+b[2])//2,(b[1]+b[3])//2);checks["actions"]+=1;time.sleep(.7)
def swipe(x1,y1,x2,y2,ms=350):
 shell("input","swipe",x1,y1,x2,y2,ms);checks["actions"]+=1;time.sleep(.4)
def tap(regex,optional=False):
 t=dump();n=find(t,regex)
 if n is None:
  if optional:return False
  raise RuntimeError("Missing control: "+regex)
 tapnode(n);return True
def back():
 shell("input","keyevent","4");checks["actions"]+=1;time.sleep(.55)
def require(regex,msg):
 t=dump()
 if find(t,regex) is None:raise RuntimeError(msg)
 return t
def shot(label):
 global seq
 seq+=1
 try:(out/f"{seq:03d}-{label}.png").write_bytes(adb("exec-out","screencap","-p",timeout=20))
 except Exception:pass
def check(name,fn):
 try:
  fn();checks["pass"]+=1;log("PASS "+name)
 except Exception as e:
  checks["fail"]+=1;log(f"REVIEW {name}: {type(e).__name__}: {e}");shot("review-"+re.sub(r"[^a-z0-9]+","-",name.lower()))
def home():
 # Force-stop/relaunch also stresses save recovery without clearing any data.
 shell("am","force-stop",pkg);shell("am","start","-W","-n",comp,timeout=35);time.sleep(.65)
 require("^Home$","Home navigation missing after restart")
def grim():
 home();tap("^Grimoire(?:, in game)?$");require("Storyteller grimoire board","Grimoire board not visible")
def close_panel(regex):
 if not tap(regex,True):back()
def reveal():
 grim()
 tap("^Info$");tap("^Show character$")
 require("^Close Characters$","Character picker not mounted")
 tap("^Chef$")
 require("Return to characters","Private reveal not visible")
 shot("role-reveal")
 back();require("^Close Characters$","Back did not restore character picker")
 tap("^Investigator$")
 tap("Return to characters")
 require("^Close Characters$","Close did not restore character picker")
 close_panel("^Close Characters$")
 require("Info(?:rmation)? Tokens","Picker close did not restore Info")
 close_panel("^Close Info$")
def more():
 grim();tap("^More$")
 t=dump()
 if find(t,"Token size, 20 to 160 percent") is None:
  time.sleep(.8);t=dump()
  if find(t,"Token size, 20 to 160 percent") is None and find(t,"Close Grimoire tools") is None:
   tap("^More$");t=dump()
 # On short displays the first screenful ends at the table reference.
 # Scroll the mounted More panel, not the Grimoire board.
 t=dump()
 for _ in range(3):
  if find(t,"Token size, 20 to 160 percent") is not None:break
  close=find(t,"Close Grimoire tools")
  if close is None:break
  screens=[n for n in nodes(t) if n.get("class")=="android.widget.ScrollView"]
  if not screens:break
  cx=bounds(close)[0]
  candidates=[n for n in screens if bounds(n)[0]<cx+150 and bounds(n)[2]>=cx]
  scroll=max(candidates or screens,key=lambda n:(bounds(n)[2]-bounds(n)[0])*(bounds(n)[3]-bounds(n)[1]))
  x0,y0,x1,y1=bounds(scroll);x=(x0+x1)//2;swipe(x,y1-18,x,y0+(y1-y0)//4,450);t=dump()
 t=require("Token size, 20 to 160 percent","Scale slider missing")
 n=find(t,"Token size, 20 to 160 percent")
 b=bounds(n);y=(b[1]+b[3])//2;x0=b[0]+int((b[2]-b[0])*.09);x1=b[2]-int((b[2]-b[0])*.09);xm=(b[0]+b[2])//2
 swipe(xm,y,x0,y,400);swipe(x0,y,x1,y,400);swipe(x1,y,xm,y,400)
 shot("stepped-slider")
 tap("Expand Arrange",True);shot("arrangement")
 close_panel("Close Grimoire tools")
 require("^More$","Closing More lost navigation")
 tap("^More$");tap("^More$");require("Storyteller grimoire board","More double open/close lost board")
def pull():
 grim()
 if tap("Open Cover drawer",True):
  time.sleep(.7);shot("covered-grimoire")
  t=dump()
  n=find(t,"Close Cover drawer|Uncover|Close Grimoire Cover|Open Grimoire")
  if n:tapnode(n)
  else:back()
 if tap("Open Night Order drawer|^Night Order$",True):
  require(r"First Night|First\s+Night|Night Order","Night Order did not mount");shot("night-order");back()
 if tap("Open Notes drawer|^Notes$",True):
  require("Storyteller Notes|Private Notes","Notes did not mount");shot("notes");back()
 require("Storyteller grimoire board","Grimoire lost after pull panels")
def grimoire_gestures():
 grim(); t=dump();n=find(t,r"^Seat [0-9]+,",True)
 if n is None:raise RuntimeError("No active seats")
 b=bounds(n);x=(b[0]+b[2])//2;y=b[1]+(b[3]-b[1])//3
 # Long stationary press and release must not open an ordinary player panel.
 swipe(x,y,x,y,350)
 t=dump()
 if find(t,"^Close Player$"):raise RuntimeError("Stationary radial hold opened player panel")
 tapnode(n);shot("player-panel");back()
 t=dump();n=find(t,"^Add$",True)
 if n is not None:
  b=bounds(n);x=(b[0]+b[2])//2;y=(b[1]+b[3])//2
  swipe(x,y,x,y,320)
  require("^Add$","Add hold did not return to normal")
  shell("input","tap",x,y);checks["actions"]+=1;time.sleep(.7);shot("add-menu");back()
def glossary():
 home();tap("^Glossary$");t=require("Character view:","Glossary view control missing")
 shot("glossary-before")
 for mode in ("Two Columns","Icons","Single Column","Tiles"):
  tap("Character view:")
  tap("^"+mode+"$",True);back()
  require("Character view:","View toggle lost glossary")
 shot("glossary-after")
 if tap("^Acrobat$",True):
  shot("character-overview")
  if tap("^Almanac$",True):shot("character-almanac")
  if tap("^Token$",True):shot("character-token")
  back()
def enable_homebrew():
 home();tap("^Settings$")
 tap("^Content & PDF")
 t=dump();n=find(t,"^Homebrew discovery$")
 if n is None:raise RuntimeError("Homebrew discovery toggle missing")
 if n.get("checked")!="true":tapnode(n)
 t=dump();n=find(t,"^Homebrew discovery$")
 if n is None or n.get("checked")!="true":raise RuntimeError("Homebrew discovery did not enable")
 home();tap("^Scripts$");require("^Homebrew$","Homebrew source is not enabled")
def scripts():
 home();tap("^Scripts$");tap("^Discover$",True)
 for _ in range(3):
  if not tap("Script view:",True):break
  shot("discover-view")
 tap("^Saved$")
 for _ in range(3):
  tap("Saved script view:");shot("saved-density")
 if tap("^Open Trouble Brewing",True):
  shot("saved-script-reference");back()
 require("Saved script view:","Saved script close failed")
 if tap("^Homebrew$",True):
  for _ in range(3):
   if not tap("Script view:",True):break
   shot("homebrew-view")
  # A live directory may return no records; distinguish network from UI controls.
  t=dump()
  if find(t,"Script view:") is None:raise RuntimeError("Homebrew view control missing")
  row=find(t,"^Open .+,.+")
  if row is None:
   log("Homebrew network: no live results visible; fixture parity tested separately")
  else:
   tapnode(row);deadline=time.monotonic()+20
   while time.monotonic()<deadline:
    t=dump()
    if find(t,"Use Script|Close Script") is not None:break
    if find(t,"export unavailable") is not None:break
   shot("homebrew-detail")
   back();t=dump()
   if find(t,"Loading export") is not None:raise RuntimeError("Obsolete Homebrew loading panel returned")
   require("Script view:","Homebrew close did not return to the directory")
def settings():
 home();tap("^Settings$");shot("settings")
 if tap("^Appearance$",True):
  shot("appearance")
  back()
 back()
 require("^Home$","Settings Back lost Home")
def town():
 home();tap("^Town$");shot("town")
 if tap("Town information|About Town|Town info|^Information$",True):shot("town-info");back()
 require("^Town$","Town navigation lost")
def setup():
 home();tap("Start New")
 shot("new-game-confirm")
 # Only continue through explicitly named safe buttons in this disposable test.
 if tap("^Continue$|^Start New Game$|^Archive & Start New$|^Archive and Start New$",True):shot("setup")
 else:back()
def keyboard():
 grim()
 if not tap("Open Notes drawer|^Notes$",True):raise RuntimeError("Notes affordance missing")
 t=dump();n=next((n for n in nodes(t) if n.get("class")=="android.widget.EditText"),None)
 if n is None:raise RuntimeError("Notes editor missing")
 tapnode(n);shell("input","text","Beta%stest%snote");checks["actions"]+=1;time.sleep(.8);shot("notes-keyboard")
 back();shot("notes-keyboard-dismissed");back()
def viewport(w,h):
 shell("wm","size",f"{w*2}x{h*2}")
 shell("wm","density","320")
 shell("settings","put","system","accelerometer_rotation","0")
 shell("settings","put","system","user_rotation","0")
 time.sleep(1)
 log(f"Viewport {w}x{h} dp")
 checks["layouts"].setdefault(f"{w}x{h}",0)

layouts=[(1280,720),(740,600),(820,411),(411,820),(960,600),(800,1200)]
rounds=0
# Every layout gets targeted reveal and scale plus two rotating workflow groups.
# Operations are real UI actions, not a timer loop.
groups=[("reveal",reveal),("scale and More",more),("cover/night/notes",pull),("hold and player",grimoire_gestures),
        ("glossary",glossary),("script views",scripts),("settings and Back",settings),("Town",town)]
log("BEGIN actual installed APK exercise")
log(shell("dumpsys","package",pkg).split("versionName=")[1].splitlines()[0])
if a.only:
 w,h=map(int,a.viewport.lower().split("x"));viewport(w,h)
 f={"more":more,"scripts":scripts,"glossary":glossary,"setup":setup,"keyboard":keyboard}[a.only]
 check(f"{w}x{h} focused {a.only}",f)
 log(f"END focused exercise after {time.monotonic()-start:.1f}s; {checks}")
 (out/"progress.json").write_text(json.dumps({**checks,"elapsed":round(time.monotonic()-start,1),"finished":True},indent=2));sys.exit(0 if checks["fail"]==0 else 1)
if not a.skip_homebrew_enable:viewport(411,820);check("enable Homebrew discovery",enable_homebrew)
while time.monotonic()-start<a.seconds or rounds<len(layouts):
 w,h=layouts[rounds%len(layouts)];viewport(w,h);lab=f"{w}x{h}"
 # Rotate the order so targeted modes are tested at every size before less relevant repeated screens.
 for name,fun in (groups[0],groups[1],groups[2+(rounds*2)%6],groups[2+(rounds*2+1)%6]):
  check(lab+" "+name,fun);checks["layouts"][lab]+=1
  (out/"progress.json").write_text(json.dumps({**checks,"elapsed":round(time.monotonic()-start,1)},indent=2))
 rounds+=1
 if (out/"stop-after-layout").exists():break
log(f"END active exercise after {time.monotonic()-start:.1f}s; {checks}")
(out/"progress.json").write_text(json.dumps({**checks,"elapsed":round(time.monotonic()-start,1),"finished":True},indent=2))
