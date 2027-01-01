"use strict";
const $=id=>document.getElementById(id);
let capability=new URLSearchParams(location.hash.slice(1)).get("join");
if(location.hash)history.replaceState(null,"",location.pathname);
let scriptMode="fit",fitFrame=0,nightActive=false,fitPending=false,fitLayoutWidth=0,fitLayoutHeight=0;
let current=null,connected=false,view="town",joining=false,busy=false,gen=0,controller=null,timer=0,ticker=0,deadline=0,noticeTimer=0,scriptKey="",townKey="",drawKey="",iconKeyset="",archiveKey="";
let icons=new Map(),loading=new Set(),unavailable=new Set(),iconRetry=new Map(),iconGeneration=0;
let joinAttempt=null,pollTimer=0,pollRunning=false,pollAgain=false,pollAbort=null,pollEpoch=0,pollFailures=0,pageActive=true;
// Authority publishes one bag per game ID. Retain only public identities.
let autoDrawGame="",localClaimGame="";
function hasClaim(g){return ownSeat(g)?.claimed===true||!!g&&localClaimGame===g.id;}
function nextDrawView(g){if(g?.stage==="DRAWING"&&ownSeat(g)&&!hasClaim(g)&&autoDrawGame!==g.id){autoDrawGame=g.id;changeView("draw");}else if(view==="draw"&&g?.stage==="PLAYING")changeView("town");}

const teams=["TOWNSFOLK","OUTSIDER","MINION","DEMON","TRAVELLER","FABLED","LORIC"], names=["Townsfolk","Outsiders","Minions","Demons","Travellers","Fabled","Loric"];
const errors={TOKEN_UNAVAILABLE:"Already drawn. Choose another token.",TOKEN_ALREADY_CLAIMED:"You have already drawn a token.",ALREADY_CLAIMED:"You have already drawn a token.",WRONG_STAGE:"The draw is closed.",INVITE_INVALID:"This invitation has expired. Ask the Storyteller for a new game QR code.",JOIN_RETRY_INVALID:"This join request has ended. Scan a new game QR code.",TABLE_FULL:"The table is full.",STALE_GAME:"That round has ended. Wait for the Storyteller.",PLAYER_LIMIT:"The current game is full.",NOT_AUTHENTICATED:"Scan the game QR code."};
function node(tag,text,cls){let n=document.createElement(tag);n.textContent=String(text??"");if(cls)n.className=cls;return n;}
function show(id){for(const x of ["join","pending","denied","scan","table"])$(x+"-panel").hidden=x!==id;$("tabs").hidden=id!=="table";}
function notice(t){$("notice").textContent=t;clearTimeout(noticeTimer);noticeTimer=setTimeout(()=>$("notice").textContent="",3500);}
async function api(path,body,signal){let opts={cache:"no-store",credentials:"same-origin",signal};if(body!==undefined){opts.method="POST";opts.headers={"Content-Type":"application/json","X-Nocturne-Request":"1"};opts.body=JSON.stringify(body);}const r=await fetch(path,opts),d=await r.json();if(!r.ok||d.status==="error"){let e=new Error(errors[d.code]||"Couldn't complete that action");e.code=d.code;e.status=r.status;throw e;}return d;}
function uuid(){const b=new Uint8Array(16);crypto.getRandomValues(b);b[6]=(b[6]&15)|64;b[8]=(b[8]&63)|128;const h=Array.from(b,x=>x.toString(16).padStart(2,"0")).join("");return h.slice(0,8)+"-"+h.slice(8,12)+"-"+h.slice(12,16)+"-"+h.slice(16,20)+"-"+h.slice(20);}
const teamCode=team=>String(team??"").toUpperCase(),key=(id,team)=>id+"|"+teamCode(team),publicScript=()=>current?.game?.script||current?.archive?.script;
function icon(img,id,team){let src=icons.get(key(id,team));img.removeAttribute("src");img.hidden=!src;if(src)img.src=src;}
function dropIcons(){iconGeneration++;for(const src of icons.values())URL.revokeObjectURL(src);icons.clear();loading.clear();unavailable.clear();iconRetry.clear();}
function publicCharacters(){const script=publicScript();if(!script)return null;
 const travellers=(current?.game?.seats||current?.archive?.seats||[]).filter(s=>s.traveller).map(s=>({...s.traveller,team:"TRAVELLER"}));
 const byKey=new Map([...script.roster,...travellers].map(c=>[key(c.id,c.team),c]));
 return {id:script.id,roster:[...byKey.values()]};}
async function preload(s){
 if(!s)return;const k=s.id+"|"+s.roster.map(c=>key(c.id,c.team)+(c.localArt?":local":"")).join(",");if(k!==iconKeyset){dropIcons();iconKeyset=k;}
 const version=iconGeneration;
 const pending=s.roster.filter(c=>/^[a-zA-Z0-9_:-]{1,120}$/.test(c.id)&&!icons.has(key(c.id,c.team))&&!loading.has(key(c.id,c.team))&&!unavailable.has(key(c.id,c.team))&&(!iconRetry.has(key(c.id,c.team))||iconRetry.get(key(c.id,c.team)).at<=performance.now()));
 for(const c of pending)loading.add(key(c.id,c.team));
 async function fetchIcon(c){const ck=key(c.id,c.team),suffix=["MINION","DEMON"].includes(teamCode(c.team))?"_e":"_g",abort=new AbortController(),timeout=setTimeout(()=>abort.abort(),4500);
  let found=false,temporary=false;try{for(const path of (c.localArt?["/assets/characters/public/"+c.id+".webp"]:(teamCode(c.team)==="TRAVELLER"?["/assets/characters/"+c.id+".webp","/assets/characters/"+c.id+suffix+".webp"]:["/assets/characters/"+c.id+suffix+".webp","/assets/characters/"+c.id+".webp"]))){let r=await fetch(path,{cache:"no-store",signal:abort.signal});if(r.ok&&(r.headers.get("Content-Type")||"").startsWith("image/")){let blob=await r.blob();if(version===iconGeneration){let src=URL.createObjectURL(blob);icons.set(ck,src);for(const img of document.querySelectorAll("img[data-icon]"))if(img.dataset.icon===ck){img.src=src;img.hidden=false;}scheduleFit();found=true;}break;}else if(r.status!==404)temporary=true;}}catch(_){temporary=true;}finally{clearTimeout(timeout);if(version===iconGeneration){loading.delete(ck);if(found)iconRetry.delete(ck);else if(temporary){const attempts=(iconRetry.get(ck)?.attempts||0)+1;if(attempts>=3){iconRetry.delete(ck);unavailable.add(ck);}else iconRetry.set(ck,{attempts,at:performance.now()+attempts*2500});}else unavailable.add(ck);}}}
 for(let i=0;i<pending.length&&version===iconGeneration;i+=5)await Promise.all(pending.slice(i,i+5).map(fetchIcon));
}
function retryPublicArt(){unavailable.clear();iconRetry.clear();const logo=$("script-logo"),round=current?.game?.id||current?.archive?.id;
 if(logo.hidden&&round&&logo.getAttribute("src"))logo.src="/assets/script-logo/"+round+".png";
}
function changeView(v){const changed=view!==v;view=v;for(const x of ["town","script","draw"])$(x+"-view").hidden=x!==v;for(const b of document.querySelectorAll("#tabs button"))b.setAttribute("aria-pressed",String(b.dataset.view===v));if(v==="town")requestAnimationFrame(layout);if(v==="script"&&changed&&scriptMode==="fit")window.scrollTo(0,0);if(v==="script"&&(changed||!$("script-sheet-shell").style.height))scheduleFit();}
function renderScript(s){if(!s){scriptKey="";$("script-title").textContent="Waiting for the next script";$("script-title").hidden=false;$("script-logo").hidden=true;$("script-logo").removeAttribute("src");$("script-roles").replaceChildren();return;}const round=current?.game?.id||current?.archive?.id||"";const k=round+"|"+s.id+"|"+s.title+"|"+s.roster.map(c=>[key(c.id,c.team),c.name,c.ability].join("|")).join(",");if(k===scriptKey)return;scriptKey=k;$("script-title").textContent=s.title;$("script-title").hidden=false;const logo=$("script-logo");logo.hidden=true;logo.alt=s.title;let official={"trouble brewing":"tb","bad moon rising":"bmr","sects & violets":"snv","sects and violets":"snv"}[s.title.toLowerCase()];logo.onload=()=>{logo.hidden=false;$("script-title").hidden=true;scheduleFit();};logo.onerror=()=>{if(official&&logo.getAttribute("src")!=="/assets/editions/"+official+"_logo.webp")logo.src="/assets/editions/"+official+"_logo.webp";else{logo.hidden=true;$("script-title").hidden=false;scheduleFit();}};logo.removeAttribute("src");logo.src=round?"/assets/script-logo/"+round+".png":"/assets/script-logo.png";
let rows=[];for(const t of [...new Set([...teams,...s.roster.map(c=>teamCode(c.team))])]){const group=s.roster.filter(c=>teamCode(c.team)===t);if(!group.length)continue;const section=node("section","","role-group"),grid=node("div","","role-grid");section.append(node("h2",names[teams.indexOf(t)]||t));for(const c of group){let btn=node("button","","role-item "+(["MINION","DEMON"].includes(t)?"evil":"good")),img=document.createElement("img");img.alt="";img.dataset.icon=key(c.id,c.team);icon(img,c.id,c.team);const copy=node("span","","role-copy");copy.append(node("strong",c.name,"role-name"));if(c.ability)copy.append(node("span",c.ability,"role-description"));btn.append(img,copy);btn.onclick=()=>{$("ability-name").textContent=c.name;$("ability-text").textContent=c.ability||"";$("ability-icon").dataset.icon=key(c.id,c.team);icon($("ability-icon"),c.id,c.team);$("ability-overlay").hidden=false;};grid.append(btn);}section.append(grid);rows.push(section);}$("script-roles").replaceChildren(...rows);scheduleFit();}
function nativeZoomed(){return window.visualViewport&&window.visualViewport.scale>1.01;}
function scheduleFit(){if(view!=="script"||scriptMode!=="fit")return;if(nativeZoomed()){fitPending=true;return;}if(fitFrame)return;fitPending=false;fitFrame=requestAnimationFrame(()=>{fitFrame=0;fitScript();});}
function fitScript(){
 const shell=$("script-sheet-shell"),sheet=$("script-sheet");if(view!=="script"||scriptMode!=="fit"||$("script-view").hidden||!shell.clientWidth)return;if(nativeZoomed()){fitPending=true;return;}
 const width=shell.clientWidth,top=shell.getBoundingClientRect().top,nav=$("tabs").getBoundingClientRect().top;
 const layoutHeight=document.documentElement.clientHeight||window.innerHeight,available=Math.max(120,Math.min(nav,layoutHeight)-top-6);fitLayoutWidth=document.documentElement.clientWidth;fitLayoutHeight=layoutHeight;
 sheet.style.transform="none";let best=null;
 // Try multiple virtual sheet widths and measure actual text wrapping/roles,
 // selecting the largest scale that fits both axes. No hidden/clipped text.
 for(const ratio of [1,1.18,1.36,1.55,1.75,2,2.25]){
  const w=Math.round(width*ratio);sheet.style.width=w+"px";const h=sheet.scrollHeight;if(h<1)continue;
  const scale=Math.min(1,width/w,available/h),coverage=w*scale/width;
  if(!best||scale>best.scale+.003||(Math.abs(scale-best.scale)<=.003&&coverage>best.coverage))best={w,h,scale,coverage};
 }
 if(!best)return;
 // Extremely long homebrew rosters remain scrollable rather than being shrunk
 // to unreadability; standard full/teensy scripts always fit the whole screen.
 if((publicScript()?.roster?.length||0)>35&&best.scale<.42)best.scale=Math.min(width/best.w,.42);
 sheet.style.width=best.w+"px";sheet.style.transform="translateX("+Math.max(0,(width-best.w*best.scale)/2)+"px) scale("+best.scale+")";
 shell.style.height=Math.ceil(best.h*best.scale)+"px";
}
function selectScriptMode(mode){
 if(!["fit","columns","list"].includes(mode))return;scriptMode=mode;
 const shell=$("script-sheet-shell"),sheet=$("script-sheet");shell.className="script-"+mode;sheet.style.width="";sheet.style.transform="";shell.style.height="";
 $("script-mode-toggle").style.setProperty("--selected-index",String(["fit","columns","list"].indexOf(mode)));
 for(const b of document.querySelectorAll("[data-script-mode]"))b.setAttribute("aria-pressed",String(b.dataset.scriptMode===mode));
 if(view==="script"){window.scrollTo({top:0,behavior:"instant"});scheduleFit();}
}
for(const b of document.querySelectorAll("[data-script-mode]"))b.addEventListener("click",()=>selectScriptMode(b.dataset.scriptMode));
function layoutSizeChanged(){return document.documentElement.clientWidth!==fitLayoutWidth||document.documentElement.clientHeight!==fitLayoutHeight;}
window.addEventListener("resize",()=>{if(layoutSizeChanged())scheduleFit();});
window.visualViewport?.addEventListener("resize",()=>{if(!nativeZoomed()&&(fitPending||layoutSizeChanged()))scheduleFit();});
if(document.fonts?.ready)document.fonts.ready.then(scheduleFit);
function closeAbility(){$("ability-overlay").hidden=true;delete $("ability-icon").dataset.icon;$("ability-name").textContent="";$("ability-text").textContent="";$("ability-icon").removeAttribute("src");}
function layout(){let board=$("town-board"),seats=[...$("seats").children],n=seats.length;if(!n||!board.clientWidth)return;const maxSeat=board.clientWidth>=560?88:board.clientWidth>=420?76:66;const sz=Math.max(30,Math.min(maxSeat,2*Math.PI*board.clientWidth*.36/n-9));seats.forEach((s,i)=>{let a=-Math.PI/2+2*Math.PI*i/n;s.style.setProperty("--seat-size",sz+"px");s.style.left=50+36*Math.cos(a)+"%";s.style.top=50+36*Math.sin(a)+"%";});}
function renderTown(g,a,own){let seats=g?.seats||a?.seats||[],title=g?.title||a?.title||"Town square",k=title+"|"+JSON.stringify(seats)+"|"+a?.winner+"|"+own;if(k!==townKey){townKey=k;$("game-title").textContent=title;$("waiting-game").hidden=!!g||!!a;$("waiting-game").textContent=current?.round>0?"Waiting for the next game":"Waiting for the game";$("town-board").hidden=!seats.length;$("town-view").classList.toggle("no-board",!seats.length);$("seats").replaceChildren(...seats.map(s=>{let d=node("div","","seat"+(s.peer===own?" me":"")+(s.alive===false?" dead":""));const face=node("span","","seat-token"),label=node("b",s.name,"seat-name");label.title=s.name;d.setAttribute("aria-label",s.name+(s.alive===false?(s.vote?", dead, ghost vote available":", dead, ghost vote spent"):", alive")+(s.peer===own?", you":""));if(s.traveller){const art=document.createElement("img");art.className="traveller-mark";art.alt="";art.dataset.icon=key(s.traveller.id,"TRAVELLER");icon(art,s.traveller.id,"TRAVELLER");face.append(art);d.classList.add("traveller");d.setAttribute("aria-label",d.getAttribute("aria-label")+", Traveller: "+s.traveller.name);}if(s.alive===false&&s.vote){const badge=node("span","","vote vote-available");badge.setAttribute("aria-hidden","true");face.append(badge);}d.append(face,label);return d;}));const travellers=seats.filter(s=>s.traveller);$("counts").replaceChildren(node("span",seats.filter(s=>s.alive!==false&&!s.traveller).length+" alive"),node("span",seats.filter(s=>s.alive!==false||s.vote).length+" votes"),node("span",(seats.length-travellers.length)+" players"+(travellers.length?" + "+travellers.length+" T":"")));const list=$("public-travellers");list.hidden=!travellers.length;list.replaceChildren(...travellers.map(s=>{const b=node("button","","traveller-entry"),im=document.createElement("img");im.alt="";im.dataset.icon=key(s.traveller.id,"TRAVELLER");icon(im,s.traveller.id,"TRAVELLER");const txt=node("span","","traveller-copy");txt.append(node("strong",s.name+" · "+s.traveller.name),node("span",s.traveller.ability||""));b.append(im,txt);b.onclick=()=>{$("ability-name").textContent=s.traveller.name;$("ability-text").textContent=s.traveller.ability||"";$("ability-icon").dataset.icon=key(s.traveller.id,"TRAVELLER");icon($("ability-icon"),s.traveller.id,"TRAVELLER");$("ability-overlay").hidden=false;};return b;}));requestAnimationFrame(layout);}
$("archive").hidden=!a;const ak=a?JSON.stringify(a):"";if(ak!==archiveKey){archiveKey=ak;if(!a){$("archive").replaceChildren();return;}let rows=[node("h2",a.winner==="EVIL"?"Evil wins":a.winner==="GOOD"?"Good wins":"Game ended")];if(Array.isArray(a.published)){rows.push(node("strong","Final grimoire"));for(const r of a.published)rows.push(node("div",(seats.find(s=>s.peer===r.peer)?.name||"Player")+" · "+r.name+(r.alignment?" · "+r.alignment:"")));}$("archive").replaceChildren(...rows);}}
function ownSeat(g){return g?.seats?.find(s=>s.peer===current?.ownPeer);}
function renderDraw(g,force=false){let claimed=hasClaim(g),draw=g?.stage==="DRAWING"&&!!ownSeat(g),slots=g?.slots||[],k=g?.id+"|"+g?.stage+"|"+JSON.stringify(slots)+"|"+claimed+"|"+busy+"|"+connected;if(k===drawKey&&!force)return;drawKey=k;$("draw-status").hidden=draw;$("draw-status").textContent=g?(ownSeat(g)?"Waiting for the draw":"You’re not seated in this game. Ask the Storyteller."):"Waiting for game";$("slots").replaceChildren(...slots.map(s=>{let b=node("button",s.number,"slot");b.dataset.slot=s.id;b.dataset.number=s.number;b.disabled=!connected||!draw||s.claimed||claimed||busy;b.setAttribute("aria-label",(s.claimed?"Claimed":"Draw")+" slot "+s.number);b.onclick=()=>claim(s);return b;}));$("claim-status").hidden=!claimed;if(claimed)$("claim-status").textContent="Token drawn. Ask the Storyteller privately if you missed the reveal.";}
const THEME_KEY="nocturne.theme";
function closeTheme(){$("theme-panel").hidden=true;$("theme-button").setAttribute("aria-expanded","false");}
function applyTheme(choice,remember=false){
 if(!["light","dark","amoled"].includes(choice))choice="dark";
 document.documentElement.dataset.theme=choice;
 document.querySelector('meta[name="theme-color"]')?.setAttribute("content",choice==="light"?"#eee7db":choice==="amoled"?"#000000":"#1b0f29");
 for(const b of document.querySelectorAll("[data-theme-choice]"))b.setAttribute("aria-pressed",String(b.dataset.themeChoice===choice));
 if(remember)try{localStorage.setItem(THEME_KEY,choice);}catch(_){}
}
let preference="dark";try{preference=localStorage.getItem(THEME_KEY)||"dark";}catch(_){}applyTheme(preference);
$("theme-button").addEventListener("click",()=>{const opening=$("theme-panel").hidden;$("theme-panel").hidden=!opening;$("theme-button").setAttribute("aria-expanded",String(opening));});
for(const b of document.querySelectorAll("[data-theme-choice]"))b.addEventListener("click",()=>{applyTheme(b.dataset.themeChoice,true);closeTheme();$("theme-button").focus({preventScroll:true});});
document.addEventListener("pointerdown",e=>{if(!$("theme-panel").hidden&&!$("theme-panel").contains(e.target)&&!$("theme-button").contains(e.target))closeTheme();});
document.addEventListener("keydown",e=>{if(e.key==="Escape"&&!$("theme-panel").hidden){closeTheme();$("theme-button").focus({preventScroll:true});}});
function syncNightViewport(){
 if(!nightActive||!window.visualViewport)return;
 const v=window.visualViewport,overlay=$("night-overlay");
 // Keep the public night announcement centered in the visible area even if
 // a player was using native pinch zoom on the script. Never reset that zoom.
 overlay.style.left=v.offsetLeft+"px";overlay.style.top=v.offsetTop+"px";
 overlay.style.width=v.width+"px";overlay.style.height=v.height+"px";
 overlay.style.right="auto";overlay.style.bottom="auto";
 overlay.style.setProperty("--night-viewport-width",v.width+"px");
}
window.visualViewport?.addEventListener("resize",syncNightViewport);
window.visualViewport?.addEventListener("scroll",syncNightViewport);
function setNight(active){
 if(nightActive===active)return;nightActive=active;
 const overlay=$("night-overlay");overlay.hidden=!active;
 // Avoid background controls receiving touch, keyboard or assistive focus.
 // Private reveal is a sibling with higher z-index and retains its own timer.
 for(const el of [document.querySelector("header"),document.querySelector("main"),$("tabs")]){if(el){el.inert=active;if(active)el.setAttribute("aria-hidden","true");else el.removeAttribute("aria-hidden");}}
 if(active){closeTheme();closeAbility();syncNightViewport();}else{overlay.removeAttribute("style");}
}
function render(next){const prev=current;
// Public revisions guard against stale response rollbacks.
if(prev?.town&&prev.town===next.town&&Number.isFinite(prev.sequence)&&Number.isFinite(next.sequence)&&next.sequence<prev.sequence)return;
if(prev?.game?.id&&prev.game.id===next.game?.id&&Number.isFinite(prev.game.revision)&&Number.isFinite(next.game.revision)&&next.game.revision<prev.game.revision)return;
const resumed=!connected;current=next;connected=true;connectionBanner(false);const phase=next.game?.phase,prompt=next.game?.prompt||(phase==="NIGHT"?"CLOSE_EYES":"NONE"),playing=next.status==="approved"&&next.game?.stage==="PLAYING";setNight(playing&&prompt==="CLOSE_EYES");const promptText=playing?({OPEN_EYES:"Open your eyes",NOMINATIONS:"Nominations",VOTING:"Voting"}[prompt]||""):"";if($("public-prompt").textContent!==promptText)$("public-prompt").textContent=promptText;$("public-prompt").hidden=!promptText;if(prev?.status==="approved"&&next.status!=="approved"){cancel();closeAbility();autoDrawGame="";localClaimGame="";dropIcons();townKey="";drawKey="";scriptKey="";archiveKey="";}if(next.status==="unjoined"){show(capability?"join":"scan");return;}if(next.status==="pending"){show("pending");$("pair").textContent=next.pair||"";$("pair-note").hidden=!next.pair;return;}if(next.status==="denied"){cancel();show(capability?"join":"denied");return;}if(next.status!=="approved")return;if(prev?.game?.id!==next.game?.id){cancel();closeAbility();autoDrawGame="";localClaimGame="";townKey="";drawKey="";scriptKey="";archiveKey="";changeView("town");}show("table");let g=next.game,a=next.archive;$("phase").textContent=g?.phase?g.phase[0]+g.phase.slice(1).toLowerCase()+" "+g.cycle:a?"Game ended":"Nearby table";renderTown(g,a,next.ownPeer);renderScript(g?.script||a?.script);renderDraw(g);nextDrawView(g);changeView(view);if(resumed)retryPublicArt();void preload(publicCharacters());}
function cancel(){const endedReveal=!$("private-token").hidden;gen++;controller?.abort();controller=null;clearTimeout(timer);clearInterval(ticker);deadline=0;busy=false;$("role-overlay").hidden=true;$("private-token").hidden=true;$("draw-waiting").hidden=false;$("role-name").textContent="";$("role-team").textContent="";$("role-ability").textContent="";$("role-countdown").textContent="";$("role-icon").removeAttribute("src");delete $("role-icon").dataset.icon;$("role-icon").hidden=true;renderDraw(current?.game,true);if(endedReveal&&view==="draw"&&hasClaim(current?.game))changeView("town");}
async function claim(s){const g=current?.game;if(!connected||busy||!g||g.stage!=="DRAWING"||s.claimed||hasClaim(g)||!ownSeat(g)||document.visibilityState!=="visible")return;deadline=performance.now()+7000;const id=++gen;busy=true;controller=new AbortController();$("role-overlay").hidden=false;$("draw-waiting").hidden=false;$("private-token").hidden=true;renderDraw(g,true);timer=setTimeout(()=>{if(id===gen){cancel();notice("Ask the Storyteller if your token was drawn.");}},7000);let response=null,role=null;try{response=await api("/api/claim",{game:g.id,slot:s.id,requestId:uuid()},controller.signal);if(id!==gen||current?.game?.id!==g.id||document.visibilityState!=="visible"||performance.now()>=deadline)return;localClaimGame=g.id;role=response.role;const left=Math.min(response.remainingMs||0,deadline-performance.now());if(!role||left<=0){cancel();notice("Token drawn. Ask the Storyteller if you missed the reveal.");return;}$("draw-waiting").hidden=true;$("private-token").hidden=false;$("role-icon").dataset.icon=key(role.id,role.team);icon($("role-icon"),role.id,role.team);$("role-name").textContent=role.name;$("role-team").textContent=role.team.toLowerCase();const publicRole=publicScript()?.roster?.find(c=>c.id===role.id&&teamCode(c.team)===teamCode(role.team));$("role-ability").textContent=publicRole?.ability||"";const end=performance.now()+left;const tick=()=>{$("role-countdown").textContent=Math.max(0,Math.ceil((end-performance.now())/1000))+" s";if(performance.now()>=end)cancel();};tick();ticker=setInterval(tick,150);clearTimeout(timer);timer=setTimeout(cancel,left);}catch(e){if(id===gen){cancel();if(e.name!=="AbortError"){if(!e.status){markDisconnected();notice("Connection interrupted. Your draw may be recorded; ask the Storyteller.");requestPoll(true);}else notice(e.message);}}}finally{response=null;role=null;}}
function connectionBanner(lost){
 for(const id of ["connection","night-connection"]){const el=$(id);if(el)el.hidden=!lost;}
 if(lost&&$("connection-text"))$("connection-text").textContent=current?.status==="approved"?"Reconnect to the Storyteller’s Wi-Fi or hotspot. Your seat is kept while the Town stays open."+(pollFailures>3?" If the table ended, ask for the current QR.":""):"Connect to the Storyteller’s Wi-Fi or hotspot, then try again.";
}
function markDisconnected(){
 if(connected||!$("role-overlay").hidden){connected=false;cancel();closeAbility();}
 connected=false;window.NocturneNightAudio?.disconnected();connectionBanner(true);renderDraw(current?.game,true);
}
function requestPoll(immediate=false){
 if(!pageActive)return;
 clearTimeout(pollTimer);
 if(pollRunning){pollAgain=pollAgain||immediate;return;}
 const stage=current?.game?.stage,delay=immediate?0:pollFailures?Math.min(5000,450*Math.pow(2,Math.min(4,pollFailures-1))):document.hidden?2200:stage==="DRAWING"?300:current?.status==="pending"?600:current?.status==="approved"?750:1200;
 pollTimer=setTimeout(poll,delay);
}
function invalidatePoll(){pollEpoch++;pollAbort?.abort();clearTimeout(pollTimer);}
function kickPoll(){if(!joining&&pollRunning&&!connected)invalidatePoll();requestPoll(true);}
$("join-form").onsubmit=async e=>{
 e.preventDefault();if(joining||!capability)return;joining=true;invalidatePoll();let b=e.currentTarget.querySelector("button");b.disabled=true;
 const name=$("name").value.trim(),cap=capability;if(!joinAttempt||joinAttempt.name!==name||joinAttempt.cap!==cap)joinAttempt={name,cap,id:uuid()};
 const abort=new AbortController(),timeout=setTimeout(()=>abort.abort(),8000);
 try{let next=await api("/api/join",{name,capability:cap,attempt:joinAttempt.id},abort.signal);
  if(capability!==cap)return;capability=null;joinAttempt=null;pollFailures=0;render(next);
 }catch(e){if(e.status){notice(e.message);if(e.code==="JOIN_RETRY_INVALID"||e.code==="INVITE_INVALID"){joinAttempt=null;capability=null;show("scan");}}else{markDisconnected();notice("Join request interrupted. Reconnect and request to join again.");}}
 finally{clearTimeout(timeout);joining=false;b.disabled=false;requestPoll(true);}
};
for(const b of document.querySelectorAll("#tabs button"))b.onclick=()=>changeView(b.dataset.view);$("ability-close").onclick=closeAbility;$("role-close").onclick=cancel;
for(const id of ["reconnect-button","night-reconnect-button"]){$(id)?.addEventListener("click",kickPoll);}
document.addEventListener("visibilitychange",()=>{if(document.visibilityState!=="visible"){cancel();closeAbility();}else requestPoll(true);});
window.addEventListener("pagehide",()=>{pageActive=false;invalidatePoll();cancel();closeAbility();dropIcons();});
window.addEventListener("pageshow",()=>{pageActive=true;if(publicScript())void preload(publicCharacters());requestPoll(true);});
window.addEventListener("online",kickPoll);window.addEventListener("offline",()=>requestPoll(true));
window.addEventListener("focus",()=>requestPoll(true));
window.addEventListener("blur",()=>{if(!$("role-overlay").hidden)cancel();});
window.addEventListener("resize",layout);window.addEventListener("hashchange",()=>{const fresh=new URLSearchParams(location.hash.slice(1)).get("join");if(location.hash)history.replaceState(null,"",location.pathname);if(fresh){capability=fresh;joinAttempt=null;if(current?.status!=="approved"&&current?.status!=="pending")show("join");requestPoll(true);}});
async function poll(){
 if(!pageActive)return;if(joining||pollRunning){pollAgain=true;return;}pollRunning=true;pollAgain=false;const epoch=pollEpoch,t0=performance.now();pollAbort=new AbortController();const timeout=setTimeout(()=>pollAbort?.abort(),4500);
 try{const next=await api("/api/state",undefined,pollAbort.signal);if(epoch!==pollEpoch||!pageActive)return;const t1=performance.now();pollFailures=0;window.NocturneNightAudio?.observe(next,t0,t1);render(next);
 }catch(e){if(epoch!==pollEpoch||!pageActive)return;pollFailures++;markDisconnected();if(e.status===403||e.status===401){cancel();closeAbility();setNight(false);$("public-prompt").hidden=true;$("public-prompt").textContent="";current=null;autoDrawGame="";localClaimGame="";dropIcons();show(capability?"join":"scan");}}
 finally{clearTimeout(timeout);pollAbort=null;pollRunning=false;if(pageActive&&!joining){const again=pollAgain;pollAgain=false;requestPoll(again);}}
}
requestPoll(true);
