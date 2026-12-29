package com.nocturne.towns.transport;
import android.content.Context;import chat.simplex.common.platform.CoreKt;import org.json.*;import java.util.concurrent.*;import java.util.function.Consumer;import java.util.regex.Pattern;
/** Pinned SimpleX JNI bridge. All commands run on the owning transport IO executor. */
final class SimplexCore {
 private static boolean hs=false;
 private static final Semaphore STORE_LEASE=new Semaphore(1,true);
 private boolean leased;
 private volatile String stage="native",detailCode="";
 private Consumer<String> stages=x->{};
 private void step(String code){stage=code;detailCode="";stages.accept(code);}
 String diagnosticStage(){return stage;}
 String diagnosticCode(){return detailCode;}
 void onStage(Consumer<String> cb){stages=cb;}
 private static String safeTag(String v){return v!=null&&v.matches("[A-Za-z][A-Za-z0-9]{0,31}")?v:"unknown";}
 private static String nestedErrorTag(JSONObject obj,int depth){if(obj==null||depth>3)return "unknown";String result=safeTag(obj.optString("type"));for(String field:new String[]{"errorType","agentError","agentErr","brokerErr","smpErr","xftpErr","connErr","cmdErr","proxyErr","transportError"}){Object child=obj.opt(field);if(child instanceof JSONObject){String nested=nestedErrorTag((JSONObject)child,depth+1);if(!"unknown".equals(nested)&&!nested.equals(result))return result+"-"+nested;}else if(child instanceof String){String tag=safeTag((String)child);if(!"unknown".equals(tag)&&!tag.equals(result))return result+"-"+tag;}}return result;}
 private static String errorTag(JSONObject result){JSONObject error=result.optJSONObject("chatError");if(error!=null){JSONObject type=error.optJSONObject("errorType");if(type!=null)return nestedErrorTag(type,0);return nestedErrorTag(error,0);}return safeTag(result.optString("type"));}
 private long ctrl,user;private String inviteSmp,selectedSmp,selectedXftp;
 private volatile boolean listening=false;
 private Thread receiver;
 private java.net.ServerSocket bootstrapGuard;
 private boolean guardedEngineStarted;
 private static final Pattern FINGERPRINT=Pattern.compile("[A-Za-z0-9=_+-]{20,128}(?::[A-Za-z0-9_.~!$&()*+;=-]{1,128})?");
 private static synchronized void initHs(){if(!hs){CoreKt.initHS();hs=true;}}
 JSONObject open(Context c,String display)throws Exception{
  step("abi");if(!android.os.Process.is64Bit()||!java.util.Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("arm64-v8a"))throw new UnsupportedOperationException("Towns needs an ARM64 Android device");
  step("native");if(!STORE_LEASE.tryAcquire(10,TimeUnit.SECONDS))throw new TimeoutException("Previous private messaging session is still closing");leased=true;initHs();if(ctrl!=0)throw new IllegalStateException("Already open");
  step("key");String key=EncryptedKey.get(c);
  step("migration");Object[] result=CoreKt.chatMigrateInit(c.getFileStreamPath("towns").getAbsolutePath(),key,"yesUp");key=null;
  JSONObject migration=new JSONObject((String)result[0]);if(!"ok".equals(migration.optString("type"))){detailCode=safeTag(migration.optString("type"));throw new IllegalStateException("Encrypted store migration refused");}
  ctrl=(Long)result[1];if(ctrl==0)throw new IllegalStateException("Missing controller");
  step("storage-paths");java.io.File home=new java.io.File(c.getFilesDir(),"towns-core");
  JSONObject paths=new JSONObject();for(String[] f:new String[][]{{"appFilesFolder","files"},{"appTempFolder","temp"},{"appAssetsFolder","assets"},{"appRemoteHostsFolder","remote"}}){java.io.File dir=new java.io.File(home,f[1]);if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Could not create private core directory");paths.put(f[0],dir.getAbsolutePath());}
  expect("/set file paths "+paths,"cmdOk");
  step("profile");JSONObject active=raw("/user");if(!"activeUser".equals(active.optString("type"))){
    detailCode=errorTag(active);if(!"noActiveUser".equals(detailCode))throw new IllegalStateException("Active profile unavailable");
    String canonical=CoreKt.chatValidName(display);if(canonical==null||canonical.isEmpty())canonical="Storyteller";
    JSONObject profile=new JSONObject().put("displayName",canonical).put("fullName","");
    active=expect("/_create user "+new JSONObject().put("profile",profile).put("pastTimestamp",false) .put("userChatRelay",false),"activeUser");
  }
  user=active.getJSONObject("user").getLong("userId");step("storage-encryption");expect("/_files_encrypt on","cmdOk");return new JSONObject().put("encryptedStore",true).put("userId",user);
 }
 /** Android JNI uses {result:CR} / {error:ChatError}; CLI WebSocket historically wraps CR in resp.
  * Normalize both, never interpret an error or non-local response as command success. */
 static JSONObject parseResponse(String data)throws JSONException{
  JSONObject obj=new JSONObject(data);JSONObject cli=obj.optJSONObject("resp");if(cli!=null)obj=cli;
  if(obj.has("remoteHostId")&&!obj.isNull("remoteHostId"))return new JSONObject().put("type","chatCmdError").put("chatError",new JSONObject().put("type","unexpectedRemoteHost"));
  JSONObject result=obj.optJSONObject("result"),error=obj.optJSONObject("error");
  if(error!=null)return new JSONObject().put("type","chatCmdError").put("chatError",error);
  if(result!=null)return result;
  if(obj.has("result")||obj.has("error"))return new JSONObject().put("type","chatCmdError").put("chatError",new JSONObject().put("type","invalidEnvelope"));
  return obj;
 }
 JSONObject raw(String command)throws Exception{if(ctrl==0)throw new IllegalStateException("Controller closed");return parseResponse(CoreKt.chatSendCmdRetry(ctrl,command,0));}
 JSONObject expect(String command,String...types)throws Exception{detailCode="";JSONObject result=raw(command);for(String t:types)if(t.equals(result.optString("type")))return result;detailCode=errorTag(result);throw new IllegalStateException("Core command refused");}
 private static java.net.URI validate(String s,String protocol)throws Exception{
   java.net.URI u=java.net.URI.create(s);
   if(!protocol.equals(u.getScheme())||u.getHost()==null||u.getRawUserInfo()==null||!FINGERPRINT.matcher(u.getRawUserInfo()).matches()||u.getPort()<1||u.getPort()>65535||u.getRawPath()!=null&&!u.getRawPath().isEmpty()||u.getRawQuery()!=null||u.getRawFragment()!=null)throw new IllegalArgumentException("Enter an explicitly fingerprinted "+protocol+" relay including host and port");
   return u;
 }
 private static boolean sameDomain(String host,String domain){host=host.toLowerCase(java.util.Locale.ROOT);domain=domain.toLowerCase(java.util.Locale.ROOT);return host.equals(domain)||host.endsWith("."+domain);}
 private static void rejectPreset(java.net.URI addr,JSONArray operators)throws Exception{
   String host=addr.getHost();for(String domain:new String[]{"simplex.im","simplex.chat"})if(sameDomain(host,domain))throw new IllegalArgumentException("Preset SimpleX relay is not permitted in this diagnostic");
   for(int i=0;i<operators.length();i++){JSONObject operator=operators.getJSONObject(i).optJSONObject("operator");if(operator==null)continue;JSONArray domains=operator.optJSONArray("serverDomains");if(domains!=null)for(int j=0;j<domains.length();j++)if(sameDomain(host,domains.getString(j)))throw new IllegalArgumentException("Preset operator relay is not permitted");}
 }
 private static JSONObject server(String s)throws JSONException{return new JSONObject().put("server",s).put("preset",false).put("enabled",true).put("deleted",false).put("roles",new JSONObject());}
 private static void activateServer(JSONObject local,String field,String address)throws JSONException {
   JSONArray entries=local.optJSONArray(field);if(entries==null){entries=new JSONArray();local.put(field,entries);}
   for(int i=0;i<entries.length();i++){JSONObject record=entries.getJSONObject(i);if(address.equals(record.optString("server"))){record.put("enabled",true).put("deleted",false);return;}}
   entries.put(server(address));
 }
 // Server APIs require chatStarted. Bootstrap behind an explicit, non-forwarding local SOCKS
 // socket; offline user-network info is supplemental only (upstream retries after a delay).
 private JSONObject networkConfig()throws Exception{JSONObject config=expect("/network","networkConfig").optJSONObject("networkConfig");if(config==null)throw new IllegalStateException("Network config unavailable");return config;}
 private void setNetwork(JSONObject config)throws Exception{expect("/_network "+config,"cmdOk");}
 private void networkInfo(boolean online)throws Exception{expect("/_network info "+new JSONObject().put("networkType",online?"other":"none").put("online",online),"cmdOk");}
 private void releaseGuard(){if(bootstrapGuard!=null){try{bootstrapGuard.close();}catch(java.io.IOException ignored){}bootstrapGuard=null;}}
 private void verifyRelays(JSONArray check,String smp,String xftp)throws Exception{
  int smps=0,xftps=0;for(int i=0;i<check.length();i++){JSONObject op=check.getJSONObject(i),owner=op.optJSONObject("operator");if(owner!=null&&owner.optBoolean("enabled",true))throw new IllegalStateException("Unexpected enabled relay operator");for(String field:new String[]{"smpServers","xftpServers"}){JSONArray entries=op.optJSONArray(field);if(entries!=null)for(int j=0;j<entries.length();j++){JSONObject x=entries.getJSONObject(j);if(!x.optBoolean("enabled")||x.optBoolean("deleted"))continue;String value=x.optString("server");if(owner!=null||x.optBoolean("preset"))throw new IllegalStateException("Unexpected enabled preset relay");if(field.equals("smpServers")&&smp.equals(value))smps++;else if(field.equals("xftpServers")&&xftp.equals(value))xftps++;else throw new IllegalStateException("Unexpected enabled relay");}}JSONArray relays=op.optJSONArray("chatRelays");if(relays!=null)for(int j=0;j<relays.length();j++){JSONObject r=relays.optJSONObject(j);if(r!=null&&!r.optBoolean("deleted")&&r.optBoolean("enabled"))throw new IllegalStateException("Unexpected enabled chat relay");}}
  if(smps!=1||xftps!=1)throw new IllegalStateException("Custom relay confirmation failed");
 }
 void configureAndStart(String smp,String xftp,boolean approved,Consumer<JSONObject> events)throws Exception{
  step("network-guard");if(listening||bootstrapGuard!=null)throw new IllegalStateException("Already started");if(!approved)throw new IllegalArgumentException("Confirm independent relay permission");java.net.URI smpUri=validate(smp,"smp"),xftpUri=validate(xftp,"xftp");
  // Dedicated app-local IPv4 listening socket. No accept/forward operation exists; even a
  // timed offline wait or preset connection attempt cannot make an external connection.
  bootstrapGuard=new java.net.ServerSocket(0,8,java.net.InetAddress.getByAddress(new byte[]{127,0,0,1}));String guard="127.0.0.1:"+bootstrapGuard.getLocalPort();
  networkInfo(false);JSONObject config=networkConfig();
  JSONObject blocked=new JSONObject(config.toString()).put("socksProxy",guard).put("socksMode","always").put("smpProxyMode","never").put("smpProxyFallback","prohibit").put("smpWebPortServers","off");
  setNetwork(blocked);JSONObject blockedRead=networkConfig();if(!guard.equals(blockedRead.optString("socksProxy"))||!"always".equals(blockedRead.optString("socksMode"))||!"never".equals(blockedRead.optString("smpProxyMode"))||!"prohibit".equals(blockedRead.optString("smpProxyFallback"))||!"off".equals(blockedRead.optString("smpWebPortServers")))throw new IllegalStateException("Local network guard not confirmed");
  // Start as foreground from the outset under the verified nonforwarding SOCKS guard.
  // Pinned upstream Commands.hs: startChatController main=off permanently sets
  // SMOnlyCreate for this controller; stop/main=on does not reset it. New invite
  // queues would then be created without inbound subscriptions.
  step("engine-bootstrap");guardedEngineStarted=true;expect("/_start main=on service_requests=off","chatStarted","chatRunning");
  step("relay-read");JSONArray operators=expect("/_servers "+user,"userServers").getJSONArray("userServers");rejectPreset(smpUri,operators);rejectPreset(xftpUri,operators);JSONObject local=null;
  for(int i=0;i<operators.length();i++){JSONObject op=operators.getJSONObject(i),owner=op.optJSONObject("operator");if(owner!=null)owner.put("enabled",false);else local=op;for(String field:new String[]{"smpServers","xftpServers"}){JSONArray servers=op.optJSONArray(field);if(servers!=null)for(int j=0;j<servers.length();j++){JSONObject record=servers.getJSONObject(j);if(owner==null&&record.optBoolean("enabled")&&!record.optBoolean("deleted")){String existing=record.optString("server");if(field.equals("smpServers")&&SimplexTransport.approvedSmp(existing))smp=existing;else if(!existing.equals(field.equals("smpServers")?smp:xftp))throw new IllegalStateException("Existing profile uses a different relay; this diagnostic does not migrate connections");}record.put("enabled",false);}}JSONArray relays=op.optJSONArray("chatRelays");if(relays!=null)for(int j=0;j<relays.length();j++){JSONObject r=relays.optJSONObject(j);if(r!=null)r.put("enabled",false);}}
  if(local==null){local=new JSONObject().put("chatRelays",new JSONArray());operators.put(local);}
  activateServer(local,"smpServers",smp);activateServer(local,"xftpServers",xftp);if(!local.has("chatRelays"))local.put("chatRelays",new JSONArray());
  step("relay-write");expect("/_servers "+user+" "+operators,"cmdOk");
  step("relay-readback");verifyRelays(expect("/_servers "+user,"userServers").getJSONArray("userServers"),smp,xftp);
  // Keep this foreground controller alive. The guard still prevents all external
  // connections until the approved relay set is read back; network reconfiguration
  // reconnects the workers without resetting the subscription mode.
  step("relay-final-readback");verifyRelays(expect("/_servers "+user,"userServers").getJSONArray("userServers"),smp,xftp);
  step("network-config");config.put("socksProxy",JSONObject.NULL).put("socksMode","always").put("smpProxyMode","never").put("smpProxyFallback","prohibit").put("smpWebPortServers","off");setNetwork(config);JSONObject finalRead=networkConfig();if(!finalRead.isNull("socksProxy")||!"never".equals(finalRead.optString("smpProxyMode"))||!"prohibit".equals(finalRead.optString("smpProxyFallback"))||!"off".equals(finalRead.optString("smpWebPortServers")))throw new IllegalStateException("Final network setup not confirmed");
  step("network-release");networkInfo(true);guardedEngineStarted=false;releaseGuard();selectedSmp=smp;selectedXftp=xftp;inviteSmp=smp;
  listening=true;receiver=new Thread(()->{while(listening){try{String msg=CoreKt.chatRecvMsgWait(ctrl,500000);if(msg!=null&&!msg.isEmpty())events.accept(parseResponse(msg));}catch(Throwable e){listening=false;events.accept(new JSONObject(java.util.Collections.singletonMap("type","nocturneReceiverStopped")));}}},"SimpleX-Receiver");receiver.start();
 }
 String selectedRelay(){return selectedSmp;}
 // User-initiated official protocol test. It creates and removes an ordinary test queue
 // and reports the actual typed protocol failure rather than claiming local startup is online.
 String testRelay(String address)throws Exception{requireNetwork();if(!SimplexTransport.approvedSmp(address))throw new IllegalArgumentException("Relay is not approved");JSONObject r=expect("/_server test "+user+" "+address,"serverTestResult");if(!r.has("testServer")||!r.has("user"))throw new JSONException("Incomplete server test result");Object failure=r.opt("testFailure");if(failure==null||failure==JSONObject.NULL)return "";if(!(failure instanceof JSONObject))return "unknown";JSONObject f=(JSONObject)failure;String step=f.optString("testStep","unknown");JSONObject error=f.optJSONObject("testError");String kind=error==null?"unknown":nestedErrorTag(error,0);return safeTag(step)+"-"+kind;}
 // Only change the enabled server for future queue creation. Existing queue addresses
 // and contact identities are never rewritten. Approved route retained in native store.
 void selectRelay(String address)throws Exception{requireNetwork();if(!SimplexTransport.approvedSmp(address))throw new IllegalArgumentException("Relay is not approved");if(address.equals(selectedSmp))return;
  JSONArray operators=expect("/_servers "+user,"userServers").getJSONArray("userServers");rejectPreset(validate(address,"smp"),operators);JSONObject local=null;
  for(int i=0;i<operators.length();i++){JSONObject op=operators.getJSONObject(i),owner=op.optJSONObject("operator");if(owner!=null)owner.put("enabled",false);else local=op;JSONArray list=op.optJSONArray("smpServers");if(list!=null)for(int j=0;j<list.length();j++){JSONObject rec=list.getJSONObject(j);if(owner==null&&rec.optBoolean("enabled")&&!rec.optBoolean("deleted")&&!SimplexTransport.approvedSmp(rec.optString("server")))throw new IllegalStateException("Unexpected enabled relay");rec.put("enabled",false);}}
  if(local==null)throw new IllegalStateException("Missing independent relay configuration");activateServer(local,"smpServers",address);expect("/_servers "+user+" "+operators,"cmdOk");verifyRelays(expect("/_servers "+user,"userServers").getJSONArray("userServers"),address,selectedXftp);selectedSmp=address;inviteSmp=address;
 }
 private void requireNetwork(){if(!listening)throw new IllegalStateException("Explicit relay setup not completed");}
 JSONObject createGroup(String title)throws Exception{requireNetwork();return expect("/_group "+user+" incognito=off "+new JSONObject().put("displayName",title).put("fullName",""),"groupCreated");}
 JSONObject privateInvite()throws Exception{requireNetwork();return expect("/_connect "+user+" incognito=off","invitation");}
 JSONObject acceptInvite(String link)throws Exception{requireNetwork();if(link.length()>4096||link.matches(".*\\s.*"))throw new IllegalArgumentException("Invalid invite");String decoded=link;for(int i=0;i<4;i++){String next=android.net.Uri.decode(decoded);if(next.equals(decoded))break;decoded=next;}int pos=decoded.indexOf("smp://");if(pos<0||pos!=decoded.lastIndexOf("smp://")||!SimplexTransport.sameApprovedRelay(decoded,pos,inviteSmp))throw new IllegalArgumentException("Only a Nocturne private invite on the selected relay is allowed");return expect("/_connect "+user+" incognito=off "+link,"sentConfirmation","sentInvitation");}
 JSONObject inviteMember(long group,long contact)throws Exception{requireNetwork();return expect("/_add #"+group+" "+contact+" member","sentGroupInvitation");}
 JSONObject join(long group)throws Exception{requireNetwork();return expect("/_join #"+group,"userAcceptedGroupSent");}
 JSONObject listMembers(long group)throws Exception{return expect("/_members #"+group,"groupMembers");}
 JSONObject history(long group)throws Exception{return expect("/_get chat #"+group+" count=500","apiChat");}
 JSONObject createMemberContact(long gid,long mid)throws Exception{requireNetwork();return expect("/_create member contact #"+gid+" "+mid,"newMemberContact");}
 JSONObject inviteMemberContact(long cid)throws Exception{requireNetwork();return expect("/_invite member contact @"+cid+" json "+new JSONObject().put("type","text").put("text","Nocturne private game connection"),"newMemberContactSentInv");}
 JSONObject acceptMemberContact(long cid)throws Exception{requireNetwork();return expect("/_accept member contact @"+cid,"memberContactAccepted");}
 void enableDirectMessages(long gid,JSONObject profile)throws Exception{JSONObject prefs=profile.optJSONObject("groupPreferences");if(prefs==null){prefs=new JSONObject();profile.put("groupPreferences",prefs);}prefs.put("directMessages",new JSONObject().put("enable","on"));expect("/_group_profile #"+gid+" "+profile,"groupUpdated");}
 void reconnect()throws Exception{requireNetwork();raw("/reconnect");}
 JSONObject chats()throws Exception{JSONObject r=raw("/_get chats "+user+" pcc=on");if("apiChats".equals(r.optString("type")))return r;return expect("/_get chats "+user+" "+new JSONObject().put("type","filters").put("favorite",false).put("unread",false),"apiChats");}
 JSONObject contacts()throws Exception{return expect("/_contacts "+user,"contactsList");}
 JSONObject sendPublicText(long group,String text)throws Exception{return sendText("#"+group,text);}
 JSONObject sendDirect(long contact,String text)throws Exception{return sendText("@"+contact,text);}
 private JSONObject sendText(String dest,String text)throws Exception{requireNetwork();if(text.length()>4096)throw new IllegalArgumentException("Message too long");JSONObject item=new JSONObject().put("msgContent",new JSONObject().put("type","text").put("text",text)).put("mentions",new JSONObject());return expect("/_send "+dest+" json "+new JSONArray().put(item),"newChatItems");}
 boolean running(){return listening;}
 void close(){listening=false;if(receiver!=null)try{receiver.join(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}if(receiver!=null&&receiver.isAlive())return;if(ctrl!=0){try{JSONObject stopped=raw("/_stop");if(bootstrapGuard!=null&&guardedEngineStarted&&!"chatStopped".equals(stopped.optString("type"))&&!"chatNotStarted".equals(errorTag(stopped)))return;guardedEngineStarted=false;}catch(Exception ignored){if(bootstrapGuard!=null&&guardedEngineStarted)return;}CoreKt.chatCloseStore(ctrl);ctrl=0;}releaseGuard();if(leased){leased=false;STORE_LEASE.release();}}
}
