package com.nocturne.towns.transport;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Nocturne private-friend test transport using official SimpleX native core.
 * One-time contact invites only, no directory or public group address.
 * Group IDs and contact IDs are local to the core; memberId is the authenticated group member identifier.
 * The app domain layer must bind its stable Town UUID/authority separately.
 */
public final class SimplexTransport implements AutoCloseable {
 public static final String OPERATOR="Taurix IT";
 public static final String OPERATOR_PAGE="https://docs.taurix.net/hc/taurix-it/articles/1755865136-taurix-it-simple_x-chat-servers";
 public static final String SMP="smp://JBPzhoYceX_5Whpk5udGO8arTdXNDF2vi0SD0yQQWfI=@smpproxy.taurix.net:443";
 public static final String SMP_DIRECT="smp://JBPzhoYceX_5Whpk5udGO8arTdXNDF2vi0SD0yQQWfI=@smp2.taurix.net:5223";
 public static final String SMP_ONE="smp://KO7hwMqeal3RmpOmt_1xGRwWh723vbDMmuyYxC6tfKM=@smp1.taurix.net:5223";
 public static final String XFTP="xftp://seO_TPX3VDMsJiY81ksribA1RViIWh5YFTxzf29ZSxA=@xftp1.taurix.net:1443";
 public record Group(long id,String name,String ownMemberId,boolean owner){}
 public record Member(long groupId,long localMemberId,String memberId,long contactId,String name,String role,String status){}
 public record Inbound(long localGroupId,String memberId,long localContactId,String peerName,String text,long itemId,boolean group,boolean incoming,long timestampMillis,String deliveryState){}
 public record Status(String state,String detail){}
 private final Context context;
 private final SharedPreferences prefs;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor(r->new Thread(r,"Nocturne-Towns-IO"));
 // All native calls remain on one IO thread. Direct packets may pass only queued
 // ordinary public sends/history, never a pending membership/auth/state barrier
 // or an already running native command. A bounded FIFO drain prevents starvation.
 static final class OrderedIo {
  private final ScheduledExecutorService executor;
  private final Object lock=new Object();
  private final ArrayDeque<Runnable> waitingDirect=new ArrayDeque<>();
  private int pendingBarriers;
  OrderedIo(ScheduledExecutorService executor){this.executor=executor;}
  private Runnable barrierJob(Runnable job){synchronized(lock){pendingBarriers++;}return ()->{try{job.run();}finally{barrierDone();}};}
  private void barrierDone(){synchronized(lock){pendingBarriers--;}}
  void barrier(Runnable job){Runnable wrapped=barrierJob(job);try{executor.execute(wrapped);}catch(RejectedExecutionException e){barrierDone();throw e;}}
  void scheduleBarrier(Runnable job,long delay,TimeUnit unit){Runnable wrapped=barrierJob(job);try{executor.schedule(wrapped,delay,unit);}catch(RejectedExecutionException e){barrierDone();throw e;}}
  void direct(Runnable job){synchronized(lock){waitingDirect.addLast(job);}try{executor.execute(()->{boolean stillWaiting;synchronized(lock){stillWaiting=waitingDirect.remove(job);}if(stillWaiting)job.run();});}catch(RejectedExecutionException e){synchronized(lock){waitingDirect.remove(job);}throw e;}}
  void publicWork(Runnable job){executor.execute(()->{for(int n=0;n<4;n++){Runnable direct;synchronized(lock){if(pendingBarriers!=0)break;direct=waitingDirect.pollFirst();}if(direct==null)break;direct.run();}job.run();});}
 }
 private final OrderedIo ordered=new OrderedIo(io);
 private final SimplexCore core=new SimplexCore();
 private volatile Status status=new Status("idle","Not connected");
 private volatile String startupStage="consent",startupCode="",startupKind="";
 private volatile long startupDuration;
 private volatile String actionName="",actionStage="",actionCode="",actionKind="",relayHealth="";

 private volatile long actionDuration;
 private long actionBegan;
 private void beginAction(String name){actionName=name;actionStage="validate";actionCode="";actionKind="";actionDuration=0;relayHealth="";actionBegan=System.nanoTime();}
 private void actionStep(String value){actionStage=value;actionDuration=Math.max(0,(System.nanoTime()-actionBegan)/1_000_000L);}
 private void finishAction(){actionStep("ready");}
 private void failAction(Throwable e){actionDuration=Math.max(0,(System.nanoTime()-actionBegan)/1_000_000L);actionKind="relay-ready-retry".equals(actionStage)?"retry_prepared":e instanceof IllegalArgumentException?"validation":failureKind(e);String tag=("core".equals(actionStage)||"relay-probe".equals(actionStage)||"relay-select".equals(actionStage))?core.diagnosticCode():"";actionCode="A-"+actionName+"-"+actionStage+(tag.isEmpty()?"":"-"+tag);}

 private long startupBegan;
 public String diagnostics(){return "Towns startup: "+startupStage+"\nCode: "+(startupCode.isEmpty()?"none":startupCode)+"\nCategory: "+(startupKind.isEmpty()?"none":startupKind)+"\nElapsed: "+startupDuration+" ms\nABI: "+(android.os.Process.is64Bit()?"64-bit":"32-bit")+"\nAndroid API: "+android.os.Build.VERSION.SDK_INT+(actionName.isEmpty()?"":"\nTown action: "+actionName+"\nAction stage: "+actionStage+"\nAction code: "+(actionCode.isEmpty()?"none":actionCode)+"\nAction category: "+(actionKind.isEmpty()?"none":actionKind)+"\nAction elapsed: "+actionDuration+" ms"+(relayHealth.isEmpty()?"":"\nRelay check: "+relayHealth));}
 private void stage(String value){startupStage=value;startupDuration=Math.max(0,(System.nanoTime()-startupBegan)/1_000_000L);emit("connecting",stageText(value));}
 private static String stageText(String value){switch(value){case "abi":return "Checking device compatibility";case "native":return "Starting private message engine";case "key":return "Opening device-protected encryption key";case "migration":return "Opening encrypted message storage";case "profile":return "Preparing private profile";case "storage-paths":return "Preparing encrypted message directories";case "storage-encryption":return "Verifying encrypted local files";case "relay-config":case "relay-read":case "relay-write":return "Configuring independent relay";case "relay-readback":case "relay-final-readback":return "Checking approved relay settings";case "network-guard":return "Preparing private network safely";case "engine-bootstrap":return "Preparing encrypted chat engine offline";case "engine-bootstrap-stop":return "Finalizing safe network setup";case "network-release":return "Enabling approved private relay";case "network-config":return "Configuring network";case "engine-start":return "Starting encrypted chat";case "history":return "Loading saved towns";default:return "Preparing private messaging";}}
 private static String failureKind(Throwable e){Throwable x=e;for(int i=0;i<5&&x.getCause()!=null;i++)x=x.getCause();if(x instanceof UnsupportedOperationException)return "unsupported_device";if(x instanceof UnsatisfiedLinkError||x instanceof NoClassDefFoundError||x instanceof ExceptionInInitializerError)return "native_load";if(x instanceof NoSuchMethodError||x instanceof NoSuchFieldError)return "android_api";if(x instanceof java.security.GeneralSecurityException||x instanceof SecurityException)return "device_security";if(x instanceof org.json.JSONException)return "core_schema";if(x instanceof java.io.IOException)return "storage_io";if(x instanceof TimeoutException)return "timeout";if(x instanceof IllegalStateException)return "core_refused";return "startup_failure";}
 private Consumer<Status> statusListener=s->{};
 private Consumer<Inbound> listener=m->{};
 private Runnable change=()->{};
 private final Map<Long,Group> known=new HashMap<>();
 private final Map<Long,Map<String,Member>> roster=new HashMap<>();
 private final Set<Long> readyContacts=new HashSet<>(), enabledTownRoutes=new HashSet<>();
 private final Map<Long,String> contactStates=new HashMap<>();
 private final Map<String,CompletableFuture<Void>> directWaiters=new HashMap<>();
 private boolean opened=false,closed=false;
 private static final long INVITE_TTL=60*60_000L;
 private static final int MAX_PENDING=16;
 public SimplexTransport(Context ctx){context=ctx.getApplicationContext();prefs=context.getSharedPreferences("towns-transport-bindings",Context.MODE_PRIVATE);}
 public void onStatus(Consumer<Status> callback){statusListener=callback;ui.post(()->callback.accept(status));}
 public void onMessage(Consumer<Inbound> callback){listener=Objects.requireNonNull(callback);}
 public void onGroupChanged(Runnable callback){change=Objects.requireNonNull(callback);}
 public Status status(){return status;}
 private void emit(String state,String detail){status=new Status(state,detail);Status snapshot=status;ui.post(()->statusListener.accept(snapshot));}
 private void changed(){ui.post(change);}
 private interface Work<T>{T run()throws Exception;}
 private <T> CompletableFuture<T> call(Work<T> task){return callOrdered(task,0);}
 private <T> CompletableFuture<T> publicCall(Work<T> task){return callOrdered(task,1);}
 private <T> CompletableFuture<T> directCall(Work<T> task){return callOrdered(task,2);}
 private <T> CompletableFuture<T> callOrdered(Work<T> task,int kind){
  CompletableFuture<T> f=new CompletableFuture<>();
  Runnable run=()->{if(closed){f.completeExceptionally(new IllegalStateException("Transport closed"));return;}try{f.complete(task.run());}catch(Throwable e){f.completeExceptionally(e);}};
  try{if(kind==2)ordered.direct(run);else if(kind==1)ordered.publicWork(run);else ordered.barrier(run);}catch(RejectedExecutionException e){f.completeExceptionally(e);}return f;
 }
 public CompletableFuture<Void> connect(String displayName,boolean consent){return call(()->{
  startupBegan=System.nanoTime();startupCode="";startupKind="";startupDuration=0;startupStage="consent";core.onStage(this::stage);
  if(!consent&&!prefs.getBoolean("acceptedTaurix",false))throw new IllegalStateException("Relay consent is required");
  if(consent&&!prefs.edit().putBoolean("acceptedTaurix",true).commit())throw new IllegalStateException("Could not persist consent");
  if(core.running()){refreshGroups();reconcilePending();changed();return null;}emit("connecting","Starting encrypted Town chat");try{
  if(opened){core.close();opened=false;}
  if(!opened){String name=displayName==null?"Storyteller":trimUnicode(displayName).replaceAll("\\s+","_");if(name.isEmpty())name="Storyteller";if(name.length()>40)name=name.substring(0,40);core.open(context,name);opened=true;}
  core.configureAndStart(SMP,XFTP,true,event->{try{ordered.barrier(()->handle(event));}catch(RejectedExecutionException ignored){}});
  stage("history");refreshGroups();reconcilePending();startupStage="ready";startupDuration=(System.nanoTime()-startupBegan)/1_000_000L;emit("ready","Private messaging ready; invitations require relay access");changed();return null;
  }catch(Throwable e){startupDuration=Math.max(0,(System.nanoTime()-startupBegan)/1_000_000L);startupKind=failureKind(e);String tag=core.diagnosticCode();startupCode="T-"+startupStage+(tag.isEmpty()?"":"-"+tag);try{core.close();}catch(Throwable ignored){}opened=false;emit("error",startupKind.equals("unsupported_device")?"Private Towns needs ARM64 Android":"Could not finish: "+stageText(startupStage)+" ("+startupCode+")");throw new IllegalStateException("Private messaging startup failed ("+startupCode+")");}
 });}
 public CompletableFuture<Void> resume(){if(!core.running())return connect("Storyteller",false);return call(()->{checkReady();refreshGroups();reconcilePending();changed();return null;});}
 public CompletableFuture<Group> createTown(String displayName){return call(()->{
  checkReady();String original=displayName==null?"":trimUnicode(displayName);if(original.isEmpty()||original.length()>80)throw new IllegalArgumentException("Choose a Town name");
  // SimpleX display names are command identifiers; preserve the user's title in fullName.
  String safe="Town"+UUID.randomUUID().toString().replace("-","").substring(0,10);
  JSONObject r=core.expect("/_group "+userId()+" incognito=off "+new JSONObject().put("displayName",safe).put("fullName",original).put("groupPreferences",new JSONObject().put("directMessages",new JSONObject().put("enable","on"))),"groupCreated");
  Group g=parseGroup(r.getJSONObject("groupInfo"));bindTown(g.id());known.put(g.id(),g);enabledTownRoutes.add(g.id());refreshMembers(g.id());changed();return g;
 });}
 // Read only actual core active user ID (not a user login).
 private long userId()throws Exception{return core.expect("/user","activeUser").getJSONObject("user").getLong("userId");}
 public CompletableFuture<String> createJoinInvite(long groupId){return call(()->{
  beginAction("invite");try{
  checkReady();Group town=requireTown(groupId);if(!town.owner())throw new IllegalStateException("Only the host can invite");
  actionStep("limit");purgeExpired();if(countPending("host.")>=MAX_PENDING)throw new IllegalStateException("Too many outstanding invites; wait or create a new invitation later");
  actionStep("core");JSONObject r;
  try{r=core.privateInvite();}catch(Exception refused){prepareAfterCoreRefusal(null);throw refused;}actionStep("schema");JSONObject connection=r.getJSONObject("connection");long conn=connection.getLong("pccConnId");String agent=connection.getString("pccAgentConnId");
  String link=r.getJSONObject("connLinkInvitation").getString("connFullLink");actionStep("relay-link");if(!allowedInvite(link))throw new IllegalStateException("Unexpected relay invitation");
  actionStep("persist");persist("host."+conn,new JSONObject().put("group",groupId).put("agent",agent).put("expires",System.currentTimeMillis()+INVITE_TTL));
  finishAction();emit("ready","Private invitation created");return "nocturne-town:"+link;
  }catch(Exception e){failAction(e);throw new IllegalStateException("Private invitation failed ("+actionCode+")");}
 });}
 public CompletableFuture<Void> joinInvite(String content){return call(()->{
  beginAction("join");try{
  checkReady();String invite=extractInvite(content);String link=invite.isEmpty()?"":invite.substring(14);
  if(!allowedInvite(link))throw new IllegalArgumentException("Paste a one-time Nocturne Town invitation");
  actionStep("limit");purgeExpired();if(countPending("guest.")>=MAX_PENDING)throw new IllegalStateException("Too many pending invitations");
  String route=inviteEndpoint(link);if(route==null)throw new IllegalArgumentException("Unknown invitation relay");
  // Guest creates its own new queue on the sender's already-approved endpoint.
  // Preserve previous peer queues and never modify the received invitation.
  actionStep("relay-select");core.selectRelay(route);
  actionStep("core");JSONObject r;
  try{r=core.acceptInvite(link);}catch(Exception refused){prepareAfterCoreRefusal(route);throw refused;}actionStep("schema");if(!"sentConfirmation".equals(r.optString("type")))throw new IllegalStateException("Only a private one-time invitation is accepted");
  JSONObject p=r.getJSONObject("connection");actionStep("persist");persist("guest."+p.getLong("pccConnId"),new JSONObject().put("agent",p.getString("pccAgentConnId")).put("expires",System.currentTimeMillis()+INVITE_TTL));
  finishAction();emit("joining","Waiting for the host");return null;
  }catch(Exception e){failAction(e);throw new IllegalStateException("Private join failed ("+actionCode+")");}
 });}
 public CompletableFuture<List<Group>> groups(){return call(()->{checkReady();refreshGroups();return Collections.unmodifiableList(new ArrayList<>(known.values()));});}
 public CompletableFuture<List<Member>> members(long groupId){return call(()->{checkReady();requireTown(groupId);refreshContacts();return availableMembers(refreshMembers(groupId));});}
 public CompletableFuture<List<Inbound>> history(long groupId){return publicCall(()->{
  checkReady();requireTown(groupId);JSONObject r=core.history(groupId);JSONObject chat=r.getJSONObject("chat");JSONObject info=chat.getJSONObject("chatInfo");JSONArray items=chat.getJSONArray("chatItems");ArrayList<Inbound> out=new ArrayList<>();
  for(int i=0;i<items.length();i++){Inbound in=parseItem(info,items.optJSONObject(i));if(in!=null&&in.group()&&in.localGroupId()==groupId)out.add(in);}
  return Collections.unmodifiableList(new ArrayList<>(out));
 });}
 public CompletableFuture<Void> sendGroup(long groupId,String text){return publicCall(()->{checkReady();requireTown(groupId);validateText(text);core.sendPublicText(groupId,text);return null;});}
 public CompletableFuture<Long> sendGroupTracked(long gid,String text){return publicCall(()->{checkReady();requireTown(gid);validateText(text);JSONObject r=core.sendPublicText(gid,text);JSONArray items=r.optJSONArray("chatItems");if(items!=null)for(int i=0;i<items.length();i++){JSONObject a=items.optJSONObject(i);if(a==null)continue;Inbound in=parseItem(a.optJSONObject("chatInfo"),a.optJSONObject("chatItem"));if(in!=null&&in.group()&&!in.incoming()&&in.localGroupId()==gid&&text.equals(in.text()))return in.itemId();}return -1L;});}
 public CompletableFuture<Void> sendDirect(long contactId,String text){return directCall(()->{checkReady();validateText(text);if(contactId<=0||!knownContact(contactId))throw new IllegalArgumentException("Unknown Town member");core.sendDirect(contactId,text);return null;});}
 private void checkReady(){if(!core.running())throw new IllegalStateException("Connect first");}
 private Group requireTown(long id)throws Exception{Group g=known.get(id);if(g==null){refreshGroups();g=known.get(id);}if(g==null)throw new IllegalArgumentException("Unknown Town");return g;}
 private boolean knownContact(long contactId){if(!readyContacts.contains(contactId))return false;for(Map<String,Member> m:roster.values())for(Member v:m.values())if(v.contactId()==contactId&&active(v.status()))return true;return false;}
 private List<Member> availableMembers(List<Member> xs){ArrayList<Member> result=new ArrayList<>();for(Member m:xs)result.add(readyContacts.contains(m.contactId())?m:new Member(m.groupId(),m.localMemberId(),m.memberId(),-1,m.name(),m.role(),m.status()));return Collections.unmodifiableList(new ArrayList<>(result));}
 private void refreshContacts()throws Exception{JSONArray cs=core.contacts().getJSONArray("contacts");readyContacts.clear();contactStates.clear();for(int i=0;i<cs.length();i++){JSONObject c=cs.optJSONObject(i),conn=c==null?null:c.optJSONObject("activeConn");JSONObject state=conn==null?null:conn.optJSONObject("connStatus");if(state==null)continue;long cid=c.optLong("contactId",-1);if(cid<=0)continue;String kind=state.optString("type");contactStates.put(cid,kind);if("ready".equals(kind))readyContacts.add(cid);}}
 public CompletableFuture<Void> ensureDirect(long gid,String stable){CompletableFuture<Void> out=new CompletableFuture<>();try{ordered.barrier(()->{String key=gid+":"+stable;CompletableFuture<Void> existing=directWaiters.get(key);if(existing!=null){existing.whenComplete((x,e)->{if(e==null)out.complete(null);else out.completeExceptionally(e);});return;}directWaiters.put(key,out);out.whenComplete((x,e)->{try{ordered.barrier(()->directWaiters.remove(key,out));}catch(RejectedExecutionException ignored){}});prepareDirect(gid,stable,out,System.nanoTime()+TimeUnit.SECONDS.toNanos(35),true);});}catch(RejectedExecutionException e){out.completeExceptionally(e);}return out;}
 private void prepareDirect(long gid,String stable,CompletableFuture<Void> out,long until,boolean initiate){
  if(out.isDone())return;
  try{checkReady();Group town=requireTown(gid);if(stable==null||stable.equals(town.ownMemberId()))throw new IllegalArgumentException("Private connection needs another member");refreshMembers(gid);refreshContacts();Member m=roster.get(gid).get(stable);if(m==null||!active(m.status()))throw new IllegalStateException("Member is no longer active");if(m.contactId()>0&&readyContacts.contains(m.contactId())){out.complete(null);changed();return;}if(System.nanoTime()>=until)throw new TimeoutException("Private connection not ready; ask this player to open Towns and retry");
   if(initiate){long cid=m.contactId();if(cid<=0){try{JSONObject r=core.createMemberContact(gid,m.localMemberId());Member created=parseMember(r.optJSONObject("member"));cid=r.getJSONObject("contact").getLong("contactId");if(created==null||created.groupId()!=gid||!stable.equals(created.memberId())||!active(created.status()))throw new IllegalStateException("Unexpected member connection");refreshMembers(gid);Member verified=roster.get(gid).get(stable);if(verified==null||verified.contactId()!=cid||!active(verified.status()))throw new IllegalStateException("Unverified private route");core.inviteMemberContact(cid);}catch(IllegalStateException e){refreshMembers(gid);Member now=roster.get(gid).get(stable);if(now==null||now.contactId()<=0||!active(now.status()))throw e;}}
    else if("new".equals(contactStates.get(cid)))core.inviteMemberContact(cid);else if("prepared".equals(contactStates.get(cid)))core.acceptMemberContact(cid);
   }
   ordered.scheduleBarrier(()->prepareDirect(gid,stable,out,until,false),1400,TimeUnit.MILLISECONDS);
  }catch(Throwable e){out.completeExceptionally(e);}
 }
 private void acceptMemberInvitation(JSONObject event)throws Exception{JSONObject gi=event.optJSONObject("groupInfo"),contact=event.optJSONObject("contact");Member supplied=parseMember(event.optJSONObject("member"));if(gi==null||contact==null||supplied==null)return;long gid=gi.optLong("groupId",-1),cid=contact.optLong("contactId",-1);if(!bound(gid)||!known.containsKey(gid)||gid!=supplied.groupId()||cid<=0||!active(supplied.status()))return;refreshMembers(gid);Member m=roster.get(gid).get(supplied.memberId());if(m==null||m.localMemberId()!=supplied.localMemberId()||m.contactId()!=cid||!active(m.status()))return;refreshContacts();if("prepared".equals(contactStates.get(cid)))core.acceptMemberContact(cid);refreshContacts();changed();}
 private static String trimUnicode(String text){int start=0,end=text.length();while(start<end){int cp=text.codePointAt(start);if(!Character.isWhitespace(cp))break;start+=Character.charCount(cp);}while(end>start){int cp=text.codePointBefore(end);if(!Character.isWhitespace(cp))break;end-=Character.charCount(cp);}return text.substring(start,end);}
 private static boolean active(String status){return Arrays.asList("creator","complete","connected").contains(status);}
 private static void validateText(String text){if(text==null||trimUnicode(text).isEmpty()||text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>4096)throw new IllegalArgumentException("Message too long or empty");}
 public static String extractInvite(String raw){if(raw==null||raw.length()>16384)return "";String found="";for(String token:raw.trim().split("\\s+")){try{String candidate=token;while(candidate.startsWith("<")||candidate.startsWith("("))candidate=candidate.substring(1);while(candidate.endsWith(">")||candidate.endsWith(")")||candidate.endsWith("."))candidate=candidate.substring(0,candidate.length()-1);if(candidate.startsWith("nocturne://join?")){android.net.Uri uri=android.net.Uri.parse(candidate);if(!"nocturne".equals(uri.getScheme())||!"join".equals(uri.getHost()))continue;candidate=uri.getQueryParameter("invite");}if(candidate==null)continue;if(candidate.startsWith("nocturne-town:"))candidate=candidate.substring(14);if(!allowedInvite(candidate))continue;String next="nocturne-town:"+candidate;if(!found.isEmpty()&&!found.equals(next))return "";found=next;}catch(Exception ignored){}}return found;}
 public static boolean allowedInvite(String link){
  if(link==null||link.length()>4096||link.matches(".*\\s.*"))return false;
  // Official short link may require unrelated resolution, so only accept full invitation links.
  if(!link.startsWith("simplex:/")&&!link.startsWith("https://smpproxy.taurix.net/")&&!link.startsWith("https://smp2.taurix.net/")&&!link.startsWith("https://simplex.chat/"))return false;
  if(!link.contains("invitation")&&!link.contains("/i#"))return false;
  String decoded=link;for(int i=0;i<4;i++){String next=android.net.Uri.decode(decoded);if(next.equals(decoded))break;decoded=next;}
  int pos=decoded.indexOf("smp://");return pos>=0&&pos==decoded.lastIndexOf("smp://")&&sameApprovedRelay(decoded,pos,SMP);
 }
 // Taurix publishes these two URLs as the same SMP2 identity. They are allowed in incoming
 // invitations, never configured as duplicate relays; established queue endpoints are not rewritten.
 static boolean approvedSmp(String address){return SMP.equals(address)||SMP_DIRECT.equals(address)||SMP_ONE.equals(address);}
 static boolean sameApprovedRelay(String decoded,int pos,String configured){return approvedSmp(configured)&&(decoded.startsWith(SMP+"/",pos)||decoded.startsWith(SMP_DIRECT+"/",pos)||decoded.startsWith(SMP_ONE+"/",pos));}
 private static String relayLabel(String address){return SMP.equals(address)?"smp2-443":SMP_DIRECT.equals(address)?"smp2-5223":"smp1-5223";}
 private static String inviteEndpoint(String link){String decoded=link;for(int i=0;i<4;i++){String next=android.net.Uri.decode(decoded);if(next.equals(decoded))break;decoded=next;}int pos=decoded.indexOf("smp://");if(pos>=0&&pos==decoded.lastIndexOf("smp://"))for(String route:Arrays.asList(SMP,SMP_DIRECT,SMP_ONE))if(decoded.startsWith(route+"/",pos))return route;return null;}
 // Normal successful invitations never perform a server probe, because the
 // official queue test closes its temporary transport and can interfere with
 // immediately following operations. Only a typed native network refusal triggers
 // fallback preparation; one user action always creates at most one invitation.
 private void prepareAfterCoreRefusal(String inviteRoute)throws Exception{
  String first=core.diagnosticCode();if(first.isEmpty()||!(first.contains("BROKER")||first.contains("SMP")))return;
  String current=core.selectedRelay();
  StringBuilder report=new StringBuilder(relayLabel(current)+":"+first);relayHealth=report.toString();
  actionStep("relay-probe");
  LinkedHashSet<String> routes=new LinkedHashSet<>();
  if(inviteRoute!=null)routes.add(inviteRoute);
  else{for(String route:Arrays.asList(SMP,SMP_DIRECT,SMP_ONE))if(!route.equals(current))routes.add(route);routes.add(current);}
  for(String route:routes){
   if(System.nanoTime()-actionBegan>TimeUnit.SECONDS.toNanos(70))break;
   if(!approvedSmp(route))continue;String result;
   try{result=core.testRelay(route);}catch(Exception e){String safe=core.diagnosticCode();result=safe.isEmpty()?failureKind(e):safe;}
   report.append("; ").append(relayLabel(route)).append(":").append(result.isEmpty()?"ok":result);relayHealth=report.toString();
   if(result.isEmpty()){
    actionStep("relay-select");core.selectRelay(route);
    actionStep("relay-ready-retry");
    // Explicit user retry only. Do not repeat an invite command whose delivery
    // might have been uncertain; do not create a second hidden invitation.
    throw new IllegalStateException("Relay prepared; retry invitation");
   }
  }
  throw new IllegalStateException("No approved relay passed the connection test");
 }
 private void bindTown(long g)throws Exception{if(!prefs.edit().putBoolean("town."+g,true).commit())throw new IllegalStateException("Town binding failed");}
 private boolean bound(long g){return prefs.getBoolean("town."+g,false);}
 private void persist(String key,JSONObject value)throws Exception{if(!prefs.edit().putString(key,value.toString()).commit())throw new IllegalStateException("Could not save invitation");}
 private JSONObject pending(String key){try{String raw=prefs.getString(key,null);if(raw==null)return null;JSONObject p=new JSONObject(raw);return p.optLong("expires")>=System.currentTimeMillis()?p:null;}catch(Exception e){return null;}}
 private void remove(String key){prefs.edit().remove(key).commit();}
 private int countPending(String prefix){int n=0;for(String key:prefs.getAll().keySet())if(key.startsWith(prefix)&&pending(key)!=null)n++;return n;}
 private void purgeExpired(){for(String key:prefs.getAll().keySet())if((key.startsWith("host.")||key.startsWith("guest.")||key.startsWith("waiting.")||key.startsWith("join."))&&pending(key)==null)remove(key);}
 private void refreshGroups()throws Exception{
  JSONArray chats=core.chats().getJSONArray("chats");HashMap<Long,Group> found=new HashMap<>();
  for(int i=0;i<chats.length();i++){JSONObject chat=chats.optJSONObject(i),info=chat==null?null:chat.optJSONObject("chatInfo");if(info==null||!"group".equals(info.optString("type")))continue;
   JSONObject gi=info.optJSONObject("groupInfo");if(gi==null)continue;long gid=gi.optLong("groupId",-1);
   JSONObject membership=gi.optJSONObject("membership");if(membership==null)continue;
   if(!bound(gid)){JSONObject pending=pending("join."+gid);if(pending!=null&&active(membership.optString("memberStatus"))){bindTown(gid);remove("join."+gid);remove("waiting."+pending.optLong("contact",-1));}else continue;}
   if(!active(membership.optString("memberStatus")))continue;
   Group group=parseGroup(gi);if(group.id()>0){found.put(group.id(),group);if(group.owner()&&!enabledTownRoutes.contains(gid)){JSONObject full=gi.optJSONObject("fullGroupPreferences"),profile=gi.optJSONObject("groupProfile");JSONObject dm=full==null?null:full.optJSONObject("directMessages");if(dm==null&&profile!=null){JSONObject prefs=profile.optJSONObject("groupPreferences");dm=prefs==null?null:prefs.optJSONObject("directMessages");}if(profile!=null&&(dm==null||!"on".equals(dm.optString("enable"))))core.enableDirectMessages(group.id(),profile);enabledTownRoutes.add(gid);}}
  }
  known.clear();known.putAll(found);roster.keySet().retainAll(known.keySet());
  for(long id:known.keySet())refreshMembers(id);refreshContacts();
 }
 static Group parseGroup(JSONObject gi)throws JSONException{
  JSONObject membership=gi.getJSONObject("membership"),profile=gi.getJSONObject("groupProfile");String title=profile.optString("fullName",profile.optString("displayName","Town"));if(trimUnicode(title).isEmpty())title=profile.optString("displayName","Town");
  return new Group(gi.getLong("groupId"),title,membership.getString("memberId"),"owner".equals(membership.optString("memberRole")));
 }
 private List<Member> refreshMembers(long gid)throws Exception{
  JSONObject r=core.listMembers(gid),group=r.getJSONObject("group");JSONObject gi=group.getJSONObject("groupInfo");ArrayList<Member> list=new ArrayList<>();
  Member self=parseMember(gi.getJSONObject("membership"));if(self!=null)list.add(self);
  JSONArray ms=group.getJSONArray("members");for(int i=0;i<ms.length();i++){Member member=parseMember(ms.optJSONObject(i));if(member!=null&&list.stream().noneMatch(x->x.memberId().equals(member.memberId())))list.add(member);}
  HashMap<String,Member> map=new HashMap<>();for(Member m:list)map.put(m.memberId(),m);roster.put(gid,map);return Collections.unmodifiableList(new ArrayList<>(list));
 }
 static Member parseMember(JSONObject m){if(m==null)return null;long g=m.optLong("groupId",-1),id=m.optLong("groupMemberId",-1);String stable=m.optString("memberId");if(g<=0||id<=0||stable.isEmpty())return null;return new Member(g,id,stable,m.optLong("memberContactId",-1),m.optString("localDisplayName","Player"),m.optString("memberRole"),m.optBoolean("blockedByAdmin")?"blocked":m.optString("memberStatus"));}
 private void reconcilePending()throws Exception{
  purgeExpired();JSONArray chats=core.chats().getJSONArray("chats");
  // A prepared member contact can survive process death before the native invitation callback.
  // It is accepted only if the core still maps it to an active member of a bound Town.
  refreshContacts();for(Map<String,Member> members:roster.values())for(Member m:members.values())if(active(m.status())&&m.contactId()>0&&"prepared".equals(contactStates.get(m.contactId()))){core.acceptMemberContact(m.contactId());contactStates.put(m.contactId(),"accepting");}

  for(int i=0;i<chats.length();i++){JSONObject info=chats.getJSONObject(i).optJSONObject("chatInfo");if(info!=null&&"direct".equals(info.optString("type"))){JSONObject c=info.optJSONObject("contact");if(c!=null)matchContact(c);}}
  // Recover an invitation received while this process was stopped: verify the inviter against the
  // already-approved private contact using actual group member records, never body contents.
  for(int i=0;i<chats.length();i++){JSONObject info=chats.getJSONObject(i).optJSONObject("chatInfo");if(info==null||!"group".equals(info.optString("type")))continue;JSONObject gi=info.optJSONObject("groupInfo");if(gi==null)continue;long gid=gi.optLong("groupId",-1);JSONObject member=gi.optJSONObject("membership");if(gid<=0||bound(gid)||member==null||!"invited".equals(member.optString("memberStatus"))||!"member".equals(member.optString("memberRole")))continue;
   try{JSONObject group=core.listMembers(gid).getJSONObject("group");JSONArray members=group.getJSONArray("members");for(int j=0;j<members.length();j++){Member m=parseMember(members.optJSONObject(j));if(m!=null&&m.role().equals("owner")&&pending("waiting."+m.contactId())!=null){requestJoin(gid,m.contactId());break;}}}catch(Exception ignored){}
  }
 }
 private void matchContact(JSONObject c)throws Exception{
  JSONObject conn=c.optJSONObject("activeConn");if(conn==null)return;long id=conn.optLong("connId",-1),contact=c.optLong("contactId",-1);if(id<=0||contact<=0)return;
  JSONObject connStatus=conn.optJSONObject("connStatus");if(connStatus==null||!"ready".equals(connStatus.optString("type")))return;
  String agent=conn.optString("agentConnId");if(agent.isEmpty())return;
  JSONObject host=pending("host."+id);
  if(host!=null&&agent.equals(host.optString("agent"))){long group=host.getLong("group");Group knownTown=known.get(group);if(knownTown!=null&&knownTown.owner()){
    boolean already=refreshMembers(group).stream().anyMatch(m->m.contactId()==contact&&Arrays.asList("invited","accepted","announced","connected","complete").contains(m.status()));if(!already)core.inviteMember(group,contact);remove("host."+id);emit("ready","Invitation accepted; joining Town");changed();
  }}
  JSONObject guest=pending("guest."+id);
  if(guest!=null&&agent.equals(guest.optString("agent"))){persist("waiting."+contact,new JSONObject().put("expires",guest.getLong("expires")));remove("guest."+id);}
 }
 private void requestJoin(long gid,long contact)throws Exception{
  JSONObject wait=pending("waiting."+contact);if(wait==null)return;
  persist("join."+gid,new JSONObject().put("contact",contact).put("expires",wait.getLong("expires")));
  core.join(gid);emit("joining","Joining Town");changed();
 }
 private void handle(JSONObject event){
  try{
   String type=event.optString("type");
   if(type.equals("contactConnected")||type.equals("contactSndReady")){JSONObject c=event.optJSONObject("contact");if(c!=null)matchContact(c);refreshGroups();changed();return;}
   if(type.equals("newMemberContactReceivedInv")){acceptMemberInvitation(event);return;}
   if(type.equals("newMemberContactSentInv")||type.equals("memberContactAccepted")||type.equals("contactDisabled")||type.equals("contactDeleted")){refreshGroups();changed();return;}
   if(type.equals("nocturneReceiverStopped")){emit("error","Chat connection stopped. Reopen or retry.");changed();return;}
   if(type.equals("chatItemsStatusesUpdated")){JSONArray items=event.optJSONArray("chatItems");if(items!=null)for(int i=0;i<items.length();i++){JSONObject a=items.optJSONObject(i);if(a==null)continue;Inbound item=parseItem(a.optJSONObject("chatInfo"),a.optJSONObject("chatItem"));if(item!=null&&item.group()&&!item.incoming()&&bound(item.localGroupId())&&!item.text().startsWith("NOCTURNE1:")){changed();break;}}return;}
   if(type.equals("receivedGroupInvitation")){
    JSONObject c=event.optJSONObject("contact"),gi=event.optJSONObject("groupInfo");if(c==null||gi==null)return;long contact=c.optLong("contactId",-1);
    if(pending("waiting."+contact)==null){matchContact(c);if(pending("waiting."+contact)==null)return;}
    if(!"owner".equals(event.optString("fromMemberRole"))||!"member".equals(event.optString("memberRole")))return;
    long gid=gi.getLong("groupId");requestJoin(gid,contact);return;
   }
   if(Arrays.asList("userJoinedGroup","joinedGroupMember","connectedToGroupMember","groupUpdated","memberRole","deletedMember","leftMember","deletedMemberUser","groupDeleted").contains(type)){refreshGroups();if(type.equals("userJoinedGroup"))emit("ready","Joined Town");changed();return;}
   if(type.equals("hostDisconnected")){emit("reconnecting","Relay connection lost; messages may arrive later");return;}
   if(type.equals("hostConnected")){emit("ready","Relay connected");return;}
   if(type.equals("newChatItems")){
    JSONArray items=event.optJSONArray("chatItems");if(items==null)return;for(int i=0;i<items.length();i++){JSONObject a=items.optJSONObject(i);if(a==null)continue;Inbound in=parseItem(a.optJSONObject("chatInfo"),a.optJSONObject("chatItem"));if(in==null||!in.incoming())continue;
     if(in.group()){
      if(!bound(in.localGroupId()))continue;
      // Check current trusted membership, never use claimed sender from payload.
      Map<String,Member> m=roster.get(in.localGroupId());if(m==null||!m.containsKey(in.memberId())){try{refreshMembers(in.localGroupId());}catch(Exception ignored){}m=roster.get(in.localGroupId());}
      Member member=m==null?null:m.get(in.memberId());if(member==null||!active(member.status()))continue;
     }else if(!knownContact(in.localContactId()))continue;
     Inbound message=in;ui.post(()->listener.accept(message));
    }
   }
  }catch(Exception e){emit("error","Town update unavailable");}
 }
 /** Parse only genuine text message content; system messages, malformed metadata and non-text never become app events. */
 public static Inbound parseItem(JSONObject info,JSONObject item){
  if(info==null||item==null)return null;JSONObject d=item.optJSONObject("chatDir"),meta=item.optJSONObject("meta"),content=item.optJSONObject("content");
  if(d==null||meta==null||content==null)return null;String direction=d.optString("type"),kind=content.optString("type");
  boolean incoming=direction.equals("groupRcv")||direction.equals("directRcv"),outgoing=direction.equals("groupSnd")||direction.equals("directSnd");if(!incoming&&!outgoing)return null;
  if(!kind.equals(incoming?"rcvMsgContent":"sndMsgContent"))return null;
  JSONObject msg=content.optJSONObject("msgContent");if(msg==null||!"text".equals(msg.optString("type")))return null;
  String text=msg.optString("text");if(trimUnicode(text).isEmpty()||text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>4096)return null;long itemId=meta.optLong("itemId",-1);if(itemId<=0)return null;
  if("group".equals(info.optString("type"))&&direction.startsWith("group")){
   JSONObject group=info.optJSONObject("groupInfo");if(group==null)return null;long gid=group.optLong("groupId",-1);
   Member member=parseMember(incoming?d.optJSONObject("groupMember"):group.optJSONObject("membership"));if(gid<=0||member==null||member.groupId()!=gid)return null;
   return new Inbound(gid,member.memberId(),member.contactId(),member.name(),text,itemId,true,incoming,timestamp(meta),delivery(meta,incoming));
  }
  if("direct".equals(info.optString("type"))&&direction.startsWith("direct")){
   JSONObject c=info.optJSONObject("contact");if(c==null)return null;long id=c.optLong("contactId",-1);if(id<=0)return null;
   return new Inbound(-1,"",id,c.optString("localDisplayName","Player"),text,itemId,false,incoming,timestamp(meta),delivery(meta,incoming));
  }
  return null;
 }
 private static long timestamp(JSONObject meta){for(String field:new String[]{"itemTs","createdAt"})try{return java.time.Instant.parse(meta.optString(field)).toEpochMilli();}catch(Exception ignored){}return 0L;}
 private static String delivery(JSONObject meta,boolean incoming){if(incoming)return "received";JSONObject state=meta.optJSONObject("itemStatus");String kind=state==null?meta.optString("itemStatus"):state.optString("type");if(kind.toLowerCase(Locale.ROOT).contains("error"))return "failed";if(kind.equals("sndNew"))return "pending";return "sent";}
 public void close(){try{ordered.barrier(()->{closed=true;for(CompletableFuture<Void> f:directWaiters.values())f.completeExceptionally(new IllegalStateException("Transport closed"));directWaiters.clear();core.close();emit("idle","Disconnected");});}catch(RejectedExecutionException ignored){}io.shutdown();}
}
