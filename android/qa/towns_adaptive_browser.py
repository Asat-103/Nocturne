"""Run a network-isolated browser style fixture against the shipped player markup.
Usage: python qa/towns_adaptive_browser.py <isolated Chromium CDP port>
Start a separate headless browser profile with --remote-debugging-port and --remote-allow-origins=*.
"""
from pathlib import Path
import re, sys, subprocess, tempfile, json, html
ROOT=Path(__file__).resolve().parents[1]
CSS=(ROOT/'assets/towns-player/style.css').read_text(encoding='utf-8-sig')
JS=(ROOT/'assets/towns-player/app.js').read_text(encoding='utf-8-sig')
TOWN_JS=JS[JS.index('function layout(){'):JS.index('function ownSeat(')]
NODE_JS=JS[JS.index('function node('):JS.index('function show(')]
HTML=(ROOT/'assets/towns-player/index.html').read_text(encoding='utf-8')
HTML=re.sub(r'<script.*?</script>', '', HTML)
HTML=re.sub(r'<link rel="stylesheet"[^>]*>', '<style>'+CSS+'</style>', HTML)
# No authority or browser requests: stub images, no app.js or network, public UI fixture only.
HTML=re.sub(r'\bsrc="/assets/[^"]+"','src="data:image/gif;base64,R0lGODlhAQABAAAAACw="',HTML)
HTML=HTML.replace('</body>', '''<script>
'''+NODE_JS+TOWN_JS+'''
let current={round:1},townKey='',archiveKey='';const key=(id,team)=>id+'|'+team;const icon=()=>{};
const $=id=>document.getElementById(id); const show=(id,v=true)=>$(id).hidden=!v;
const rect=id=>{const r=$(id).getBoundingClientRect();return {x:r.x,y:r.y,w:r.width,h:r.height,right:r.right,bottom:r.bottom}}
document.documentElement.style.setProperty("scroll-behavior","auto"); const data={viewport:[innerWidth,innerHeight],hinge:matchMedia("(horizontal-viewport-segments:2)").matches,issues:[]}
show('table-panel');show('tabs');show('counts');
const seats=Array.from({length:20},(_,i)=>({peer:String(i),name:'Seat '+(i+1),alive:i!==2&&i!==3,vote:i===2,traveller:i===1?{id:'traveller',name:'Traveller',ability:'Public ability'}:undefined}));
renderTown({title:'Public Fixture',seats},null,'0');layout();
const marker=$('seats').children,n=marker.length;
if(n!==20||marker[1].classList.contains('traveller')!==true||marker[2].classList.contains('dead')!==true||marker[2].querySelectorAll('.vote-available').length!==1||marker[3].querySelector('.vote')!==null)data.issues.push('public life/ghost vote markers')
if(document.querySelectorAll('.seat .traveller-mark').length!==1||marker[0].querySelector('img')!==null)data.issues.push('ordinary seats must not reveal character art')
const appearance={};for(const theme of ['dark','light','amoled']){
 document.documentElement.dataset.theme=theme;
 const face=i=>getComputedStyle(marker[i].querySelector('.seat-token'));
 appearance[theme]={alive:face(0).backgroundImage,traveller:face(1).borderTopColor,dead:face(2).backgroundImage,mat:getComputedStyle($('town-board')).backgroundImage};
 if(!appearance[theme].alive.includes('rgb(255, 255, 255)')||appearance[theme].traveller!=='rgb(213, 172, 94)'||!appearance[theme].dead.includes('rgb(148, 119, 178)')||!appearance[theme].mat.includes('background-img.webp'))data.issues.push('physical token color '+theme)
}
data.appearance=appearance;
document.documentElement.dataset.theme='dark';
const board=rect('town-board'),counts=rect('counts');data.board=board;data.counts=counts;
if(board.w<160||board.right>innerWidth+1||counts.right>innerWidth+1)data.issues.push('town horizontal bounds')
if(!data.hinge&&innerWidth>=700&&innerWidth>innerHeight&&counts.x<board.right)data.issues.push('landscape lanes overlap')
if((data.hinge||innerHeight>innerWidth)&&counts.y<board.bottom)data.issues.push('portrait board overlap')
show('town-view',false);show('draw-view');$('slots').innerHTML=Array.from({length:20},(_,i)=>'<button class="slot">'+(i+1)+'</button>').join(''); data.slots=rect('slots');if(data.slots.right>innerWidth+1)data.issues.push('slots overflow')
show('role-overlay');show('private-token');show('draw-waiting',false);$('role-name').textContent='Example Traveller';$('role-team').textContent='Traveller';$('role-ability').textContent='Long ability '.repeat(26);$('private-token').style.animation='none';data.reveal=rect('private-token');if(data.reveal.w<160||data.reveal.right>(data.hinge?470:innerWidth)+1)data.issues.push('reveal overflow');
if(!data.hinge&&innerWidth>=700&&innerWidth>innerHeight){data.close=rect('role-close');if(data.close.w<48||data.close.h<48||data.close.y<innerHeight/2||data.close.right>innerWidth+1)data.issues.push('private close not reachable')}
const output=document.createElement('pre');output.id='result';output.textContent=JSON.stringify(data);document.body.appendChild(output);
</script></body>''')
import urllib.request, websocket, time
endpoint='http://127.0.0.1:'+sys.argv[1]
targets=json.load(urllib.request.urlopen(endpoint+'/json/list'))
target=next(t for t in targets if t['type']=='page')
ws=websocket.create_connection(target['webSocketDebuggerUrl'],timeout=10)
seq=0
def call(method, params=None):
    global seq
    seq+=1;ident=seq
    ws.send(json.dumps({'id':ident,'method':method,'params':params or {}}))
    while True:
        msg=json.loads(ws.recv())
        if msg.get('id')==ident:
            if 'error' in msg:raise RuntimeError(msg['error'])
            return msg.get('result')
with tempfile.TemporaryDirectory(prefix='nocturne-browser-qa-') as tmp:
  p=Path(tmp); fixture=p/'fixture.html';fixture.write_text(HTML,encoding='utf-8')
  for w,h,hinge in [(411,820,False),(960,600,False),(800,1200,False),(1280,800,False),(820,390,False),(960,600,True)]:
    call('Emulation.setDeviceMetricsOverride',{'width':w,'height':h,'deviceScaleFactor':1,'mobile':False})
    if hinge:
        try:
            call('Emulation.setDisplayFeaturesOverride',{'features':[{'orientation':'vertical','offset':470,'maskLength':20}]})
            call('Emulation.setDevicePostureOverride',{'posture':{'type':'folded'}})
        except RuntimeError as ex:
            print('Hinge emulation unavailable:',ex);continue
    call('Page.navigate',{'url':fixture.as_uri()+'?'+str(w)+'-'+str(hinge)})
    result=None
    for _ in range(60):
        result=call('Runtime.evaluate',{'expression':'document.querySelector("#result")?.textContent','returnByValue':True}).get('result',{}).get('value')
        if result:
            result=json.loads(result)
            if result['viewport']==[w,h] and result['hinge']==hinge: break
        time.sleep(.1)
    if hinge and not result['hinge']:
        print('Browser does not expose CSS viewport segments in this emulation');continue
    assert result and result['viewport']==[w,h],result
    print(json.dumps(result),flush=True)
    assert not result['issues'],result['issues']
try:call('Emulation.clearDisplayFeaturesOverride');call('Emulation.clearDevicePostureOverride')
except RuntimeError:pass
ws.close()
