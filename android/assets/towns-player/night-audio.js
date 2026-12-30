/* Nocturne original experimental night ambience.
 * A local deterministic 24-second synthesized tonal bed, no external audio.
 * This file intentionally consumes only public phase state, not roles or seats.
 */
(function() {
"use strict";
const PERIOD=24, RATE=24000, LENGTH=PERIOD*RATE, MAX_VOLUME=.34;
const TAU=Math.PI*2, mod=(x,n)=>((x%n)+n)%n;
function tones(){
 // Original static chord voicing; integer cycle counts keep the loop periodic.
 const bed=[
  [82.417,.105,0.3,.85,.17,1],[123.458,.076,1.7,.72,.23,1],
  [164.833,.052,2.2,.70,.22,2],[185.0,.032,2.7,.51,.37,1],
  [246.958,.023,3.0,.55,.34,3],[277.167,.016,0.4,.54,.36,2],
  [329.667,.013,1.6,.55,.38,2],[415.292,.009,2.8,.68,.22,4],
  [493.917,.006,1.3,.38,.46,3],[587.167,.004,0.6,.58,.35,5]
 ].map(([hz,a,p,floor,breath,rate])=>({cycles:Math.round(hz*PERIOD),a,p,floor,breath,rate}));
 // Quiet inharmonic airy layers; deterministic, no sample library.
 const air=[337.29,398.125,471.46,553.25,614.875,719.375,857.917,967.50]
   .map((hz,i)=>({cycles:Math.round(hz*PERIOD),a:.0018/(1+i*.15),p:mod(i*2.399963,TAU),floor:.42,breath:.36,rate:2+(i%4)}));
 return [...bed,...air];
}
function addTone(out,o){
 // Phase recurrence avoids millions of expensive trigonometric calls on phones.
 const step=TAU*o.cycles/LENGTH, cs=Math.cos(step), ss=Math.sin(step);
 const es=TAU*o.rate/LENGTH, ce=Math.cos(es), se=Math.sin(es);
 let sine=Math.sin(o.p),cosine=Math.cos(o.p),envelopeCos=Math.cos(o.p),envelopeSin=Math.sin(o.p);
 for(let i=0;i<LENGTH;i++){
  out[i]+=o.a*(o.floor+o.breath*envelopeCos)*sine;
  const a=sine*cs+cosine*ss,b=cosine*cs-sine*ss;sine=a;cosine=b;
  const ec=envelopeCos*ce-envelopeSin*se,en=envelopeSin*ce+envelopeCos*se;envelopeCos=ec;envelopeSin=en;
 }
}
function normalize(out){
 let peak=0,swC=Math.cos(-.7),swS=Math.sin(-.7),swStep=TAU/LENGTH,swCos=Math.cos(swStep),swSin=Math.sin(swStep);
 for(let i=0;i<LENGTH;i++){
  out[i]*=.84+.16*swC;peak=Math.max(peak,Math.abs(out[i]));
  const c=swC*swCos-swS*swSin,s=swS*swCos+swC*swSin;swC=c;swS=s;
 }
 // Conservative peak and user output cap. No clicks or percussive peaks.
 const scale=peak>0?Math.min(2.5,.46/peak):1;
 for(let i=0;i<out.length;i++)out[i]*=scale;
 return out;
}
function synthesize(){const out=new Float32Array(LENGTH);for(const o of tones())addTone(out,o);return normalize(out);}
async function synthesizeAsync(){
 const out=new Float32Array(LENGTH);
 for(const o of tones()){
  addTone(out,o);
  // Yield between harmonic layers so the first tap never blocks role/phase UI for long.
  await new Promise(resolve=>setTimeout(resolve,0));
 }
 return normalize(out);
}
if(typeof window==="undefined"){
 if(typeof module!=="undefined")module.exports={synthesize,PERIOD,RATE,MAX_VOLUME};
 return;
}

let samples=[], state=null, lastResponse=-Infinity, currentGame=null, requested=false, muted=false, volume=.40, ctx=null, buffer=null, bufferPromise=null, graph=null, lastRestart=-Infinity, watchdog=0;
const AudioCtor=window.AudioContext||window.webkitAudioContext;
let controls=null, toggle=null, level=null, volumeInput=null, privateObserver=null;
function canDisplay(){return !!state&&state.status==="approved"&&state.game?.stage==="PLAYING"&&String(state.game?.phase).toUpperCase()==="NIGHT"&&state.game?.nightSound===true;}
function privateVisible(){const role=document.getElementById("role-overlay");return role&&!role.hidden;}
function validClock(){return samples.length>0&&performance.now()-lastResponse<2300;}
function clockOffset(){
 const now=performance.now(),recent=samples.filter(s=>now-s.at<6500).sort((a,b)=>a.rtt-b.rtt);
 if(!recent.length)return null;
 // Prefer lowest latency samples, median among up to three near-minimal samples.
 const best=recent[0],usable=recent.filter(s=>s.rtt<=best.rtt+15).slice(0,3).map(s=>s.offset).sort((a,b)=>a-b);
 return usable[Math.floor(usable.length/2)];
}
function updateControls(){
 if(!controls)return;
 controls.hidden=!canDisplay()||privateVisible()||!AudioCtor;
 const ready=ctx?.state==="running";
 toggle.textContent=!requested?"Enable night sound":!ready?"Resume night sound":muted?"Unmute night sound":"Mute night sound";
 toggle.setAttribute("aria-pressed",String(requested&&ready&&!muted));
 level.hidden=!requested||!ready;
}
function stop(fade=.15){
 const old=graph; graph=null;if(!old||!ctx)return;
 const at=ctx.currentTime;
 try{
  old.gain.gain.cancelScheduledValues(at);
  old.gain.gain.setTargetAtTime(0,at,Math.max(.006,fade/4));
  old.source.stop(at+fade+.03);
 }catch(_){try{old.source.stop();}catch(__){}}
}
function targetVolume(){return muted?0:Math.max(0,Math.min(1,volume))*MAX_VOLUME;}
function setVolume(){if(graph&&ctx){let at=ctx.currentTime;graph.gain.gain.cancelScheduledValues(at);graph.gain.gain.setTargetAtTime(targetVolume(),at,.045);}}
async function prepareBuffer(){
 if(buffer||!ctx)return;
 if(!bufferPromise)bufferPromise=(async()=>{const data=await synthesizeAsync();buffer=ctx.createBuffer(1,LENGTH,RATE);buffer.copyToChannel(data,0);})();
 try{await bufferPromise;}finally{bufferPromise=null;}
}
function play(key, offset, anchor){
 if(!ctx||ctx.state!=="running"||!buffer)return;
 stop(.12);
 const local=performance.now(), hostNow=local+offset;
 // Schedule on a public 400ms phase grid after at least 150ms lead time.
 // Clients receiving the phase inside the same window start together; late
 // clients join the already-running loop at its corresponding phase offset.
 const target=anchor+Math.max(0,Math.ceil((hostNow-anchor+150)/400))*400;
 const delay=Math.max(.05,(target-hostNow)/1000),at=ctx.currentTime+delay;
 const seconds=mod(hostNow+delay*1000-anchor,PERIOD*1000)/1000;
 const source=ctx.createBufferSource(), gain=ctx.createGain();
 source.buffer=buffer;source.loop=true;source.loopStart=0;source.loopEnd=PERIOD;
 source.connect(gain);gain.connect(ctx.destination);
 gain.gain.setValueAtTime(0,ctx.currentTime);
 gain.gain.setValueAtTime(0,at);gain.gain.linearRampToValueAtTime(targetVolume(),at+.30);
 source.start(at,seconds);
 graph={source,gain,key,at,seconds};lastRestart=local;
 source.onended=()=>{try{source.disconnect();gain.disconnect();}catch(_){}};
}
function reconcile(){
 updateControls();
 if(!requested||!canDisplay()||privateVisible()||document.visibilityState!=="visible"||!ctx||ctx.state!=="running"||!validClock()){stop(privateVisible() ? .05 : .15);return;}
 const offset=clockOffset(),g=state.game,anchor=g.phaseStartAt;
 if(offset===null||!Number.isFinite(anchor)){stop();return;}
 const key=String(g.id)+"|"+String(g.cycle)+"|"+anchor;
 if(!buffer){stop();return;}
 if(!graph||graph.key!==key){try{play(key,offset,anchor);}catch(_){stop();}return;}
 // Account for clock estimates changing after jitter/connection changes.
 const expected=mod(performance.now()+offset-anchor,PERIOD*1000);
 const actual=mod((graph.seconds+ctx.currentTime-graph.at)*1000,PERIOD*1000);
 const error=mod(expected-actual+PERIOD*500,PERIOD*1000)-PERIOD*500;
 if(Math.abs(error)>120&&performance.now()-lastRestart>1800){try{play(key,offset,anchor);}catch(_){stop();}}
}
function clearClock(){samples=[];lastResponse=-Infinity;stop();}
function observe(next,t0,t1){
 // Store only the approved phase metadata; never retain player/role payloads.
 const phase={status:next?.status,game:next?.game?{id:next.game.id,stage:next.game.stage,phase:next.game.phase,cycle:next.game.cycle,phaseStartAt:next.game.phaseStartAt,nightSound:next.game.nightSound}:null};
 if(!Number.isFinite(t0)||!Number.isFinite(t1)||t1<t0||t1-t0>2200){state=phase;clearClock();updateControls();return;}
 const id=next?.game?.id??null;const changedRound=id!==currentGame,leavingNight=state?.game?.phase==="NIGHT"&&(phase.game?.phase!=="NIGHT"||phase.game?.stage!=="PLAYING"||phase.game?.nightSound!==true);if(changedRound||leavingNight||next?.status!=="approved"){requested=false;muted=false;clearClock();}if(changedRound)currentGame=id;
 state=phase;
 if(next?.status==="approved"&&typeof next.hostNow==="number"&&Number.isFinite(next.hostNow)){
  lastResponse=t1;
  const midpoint=(t0+t1)*.5;samples.push({rtt:t1-t0,offset:next.hostNow-midpoint,at:t1});
  samples=samples.filter(s=>t1-s.at<6500).slice(-18);
 }
 else{clearClock();}
 clearTimeout(watchdog);watchdog=setTimeout(()=>{if(!validClock())stop();updateControls();},2400);
 reconcile();
}
function disconnected(){clearClock();clearTimeout(watchdog);updateControls();}
async function enableOrMute(){
 if(!AudioCtor)return;
 if(requested&&ctx?.state==="running"){muted=!muted;setVolume();updateControls();return;}
 requested=true;muted=false;
 try{
  if(!ctx){ctx=new AudioCtor({latencyHint:"interactive"});ctx.onstatechange=()=>{if(ctx?.state!=="running")stop();updateControls();};}
  // Browser user activation is consumed by resume(), invoked synchronously by the tap.
  await ctx.resume();
  if(ctx.state!=="running"){updateControls();return;}
  updateControls();await prepareBuffer();reconcile();
 }catch(_){stop();updateControls();}
}
function mount(){
 if(controls)return;
 const parent=document.querySelector("#night-overlay .night-content");if(!parent)return;
 controls=document.createElement("div");controls.className="night-sound-controls";controls.hidden=true;controls.setAttribute("role","group");controls.setAttribute("aria-label","Optional night ambience");
 toggle=document.createElement("button");toggle.id="night-sound-toggle";toggle.type="button";toggle.textContent="Enable night sound";toggle.addEventListener("click",()=>{void enableOrMute();});
 level=document.createElement("label");level.className="night-sound-level";level.hidden=true;level.textContent="Volume";
 volumeInput=document.createElement("input");volumeInput.id="night-sound-volume";volumeInput.type="range";volumeInput.min="0";volumeInput.max="100";volumeInput.step="5";volumeInput.value=String(Math.round(volume*100));volumeInput.setAttribute("aria-label","Night sound volume");volumeInput.addEventListener("input",()=>{volume=Math.max(0,Math.min(100,Number(volumeInput.value)||0))*.01;setVolume();});
 level.append(volumeInput);controls.append(toggle,level);parent.append(controls);
 const role=document.getElementById("role-overlay");if(role){privateObserver=new MutationObserver(reconcile);privateObserver.observe(role,{attributes:true,attributeFilter:["hidden"]});}
 updateControls();
}
if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",mount,{once:true});else mount();
document.addEventListener("visibilitychange",()=>{clearClock();updateControls();});
window.addEventListener("pagehide",()=>{clearClock();clearTimeout(watchdog);});
window.addEventListener("pageshow",()=>{clearClock();updateControls();});
// Public, non-secret diagnostics for actual test harness and connection health.
function snapshot(){let phase=null,error=null;const offset=clockOffset();if(graph&&ctx){phase=mod((graph.seconds+ctx.currentTime-graph.at)*1000,PERIOD*1000);if(offset!==null&&Number.isFinite(state?.game?.phaseStartAt)){const expected=mod(performance.now()+offset-state.game.phaseStartAt,PERIOD*1000);error=mod(expected-phase+PERIOD*500,PERIOD*1000)-PERIOD*500;}}
 return {requested,muted,volume,playing:!!graph,context:ctx?.state??"not-created",phase,error,samples:samples.length};
}
window.NocturneNightAudio=Object.freeze({observe,disconnected,snapshot});
})();

