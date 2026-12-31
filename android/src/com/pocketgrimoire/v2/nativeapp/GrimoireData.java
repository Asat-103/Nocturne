package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

public final class GrimoireData {
 public static final String[] TEAMS={"townsfolk","outsider","minion","demon","traveller","fabled","loric"};
 public static final Map<String,String> EDITIONS=new LinkedHashMap<>(); static{EDITIONS.put("tb","Trouble Brewing");EDITIONS.put("bmr","Bad Moon Rising");EDITIONS.put("snv","Sects & Violets");EDITIONS.put("custom","Custom Script");EDITIONS.put("taf","Experimental");}
 public static final class Role {
  public final String id,name,team,edition,ability,first,other;
  public final List<String> reminders=new ArrayList<>();
  public final boolean setup;
  public final JSONObject raw;
  Role(JSONObject a){raw=a;id=a.optString("id");name=a.optString("name",id);team=a.optString("team");edition=a.optString("edition","custom");ability=a.optString("ability");first=a.isNull("firstNightReminder")?"":a.optString("firstNightReminder");other=a.isNull("otherNightReminder")?"":a.optString("otherNightReminder");setup=a.optBoolean("setup");reminders.addAll(strings(a.optJSONArray("reminders")));reminders.addAll(strings(a.optJSONArray("remindersGlobal")));}
  public boolean evil(){return team.equals("demon")||team.equals("minion");}
 }
 public static final class Reminder {
  public String uid,text,roleId; public int color; public boolean autoDisguise=false; public float x=Float.NaN,y=Float.NaN;
  public Reminder(String t,String r,int c){uid=UUID.randomUUID().toString();text=t;roleId=r;color=c;}
  public Reminder(JSONObject o){GameSnapshot.readReminderInto(this,o);}
  JSONObject json(){return GameSnapshot.writeReminder(this);}
 }
 public static final class Player {
  public String uid,name,roleId,perceived,alignment,notes;
  public boolean dead,ghost; public float x=Float.NaN,y=Float.NaN; public int rotation=0,z=0;
  public List<Reminder> reminders=new ArrayList<>();
  public List<String> history=new ArrayList<>();
  Player(String n,String r,String p,boolean evil){uid=UUID.randomUUID().toString();name=n;roleId=r;perceived=p;alignment=evil?"evil":"good";notes="";ghost=false;}
  Player(JSONObject o){GameSnapshot.readPlayerInto(this,o);}
  JSONObject json(){return GameSnapshot.writePlayer(this);}
 }
 public final Context context;
 public final Map<String,Role> roles=new LinkedHashMap<>();
 public final Map<String,Role> official=new LinkedHashMap<>();
 public final List<String> firstNight,otherNight;
 public final JSONArray jinxes;
 private final StatePersistence stateStore; private boolean initializing; Runnable onSaved;
 private GameDuration duration=GameDuration.draft();
 private GameDuration.Clock durationClock(){return GameDuration.system(context);}
 public long activeDurationMillis(){return duration.millis(durationClock());}
 public static long savedDurationMillis(JSONObject game){return GameDuration.savedMillis(game);}
 public static boolean savedGameEnded(JSONObject game){return GameDuration.savedEnded(game);}
 public static String durationLabel(long ms){return GameDuration.label(ms);}
 private JSONObject frozenGame(boolean ended){JSONObject snapshot=cloneObj(gameJson());put(snapshot,GameDuration.KEY,duration.frozen(durationClock(),ended));return snapshot;}
 public String edition="tb",scriptName="Trouble Brewing",phase="night",notes="";
 public String arrangeMode="circle"; public int pickerView=0; public boolean splitExpanded=true;public List<String> scriptOrder=new ArrayList<>(),hiddenScripts=new ArrayList<>(),quickTools=new ArrayList<>(Arrays.asList("Show","Add","More")); public int tokenSize=100, reminderSize=100; public Map<String,List<String>> bluffGroups=new LinkedHashMap<>(); private Map<String,String> bluffIds=new LinkedHashMap<>(); public Map<String,float[]> supportPositions=new LinkedHashMap<>(); private final BoardHistory boardHistory=new BoardHistory();
 public int count=7,day=1,drawIndex=0,outsiderAdjust=0; public List<Integer> drawSlots=new ArrayList<>(); public boolean drawChosen=false;
 public String coverLook=GrimCoverArtwork.DEFAULT;
 public boolean covered=false,drawActive=false,drawRevealed=false,manualDraw=false,haptics=true,reduceMotion=false,showSeats=false,showDeadNight=true,showNames=true,showFirst=true,showOther=true,allowDuplicates=false;
 public String theme="dark",accent="gold",surfaceTexture=AppearanceDesign.DEFAULT_TEXTURE,backgroundPalette=AppearanceDesign.DEFAULT_BACKGROUND; public int textureIntensity=AppearanceDesign.DEFAULT_INTENSITY,velvetIntensity=50,parchmentIntensity=30,calfskinIntensity=30; public boolean privacyProtection=false,verticalInfoTokens=true,infoLayoutChosen=false,homebrewDiscovery=false; public String pdfTheme="light",pdfStyle="simple",pdfOutput="digital",cornerStyle="rounded"; public int exploreView=0,exploreSort=0; public boolean townsEnabled=true; public List<String> homeTabOrder=normalizeHomeTabs(Collections.emptyList()),hiddenHomeTabs=new ArrayList<>(Collections.singletonList("7")); public int uiScale=100; public String secondaryFont="Metamorphous",bodyFont="Lora"; public boolean skullArtwork=true,grayscaleIcons=false; public int reminderGridSize=1; public boolean expressiveLogo=true,scriptLogoShimmer=true,hideOfficialTb=false,hideOfficialBmr=false,hideOfficialSnv=false;
 public JSONArray publicScript=new JSONArray(),library=new JSONArray(),archives=new JSONArray(),customInfo=new JSONArray(),customReminders=new JSONArray();
 public List<String> scriptIds=new ArrayList<>(),bag=new ArrayList<>(),drawOrder=new ArrayList<>(),seats=new ArrayList<>(),bluffs=new ArrayList<>(),fabled=new ArrayList<>();
 public List<Player> players=new ArrayList<>(); public List<Reminder> orphan=new ArrayList<>();
 public Map<String,String> disguises=new LinkedHashMap<>();
 public JSONObject nightDone=new JSONObject();
 private final AssetBitmapCache assetBitmaps;
 public boolean recoveryBlocked(){return stateStore.recoveryBlocked();}
 public boolean recoveryPending(){return stateStore.recoveryPending();}
 public boolean needsRecoveryNotice(){return stateStore.needsRecoveryNotice();}
 public void markRecoveryNoticeSeen(){stateStore.markRecoveryNoticeSeen();}
 public String damagedSave(){return stateStore.damagedSave();}
 private boolean quarantineSavedState(String raw){return stateStore.quarantine(raw);}
 public GrimoireData(Context c){context=c;assetBitmaps=new AssetBitmapCache(c.getAssets());stateStore=new StatePersistence(c.getSharedPreferences("pg_native_v2",Context.MODE_PRIVATE));try{JSONArray a=new JSONArray(read("data/roles.json"));for(int i=0;i<a.length();i++){Role r=new Role(a.getJSONObject(i));official.put(r.id,r);}roles.putAll(official);JSONObject n=new JSONObject(read("data/nightsheet.json"));firstNight=strings(n.getJSONArray("firstNight"));otherNight=strings(n.getJSONArray("otherNight"));jinxes=new JSONArray(read("data/jinxes.json"));}catch(Exception e){throw new IllegalStateException("Bundled role data unavailable",e);}String saved=stateStore.state();initializing=true;selectEdition("tb",false);boolean migratedWikiDefault=false,quarantined=false;JSONObject defaults=fullJson();try{if(saved!=null){JSONObject previous=new JSONObject(saved);GameBackupValidator.validateStoredShape(previous);load(previous);if(!previous.optBoolean("wikiDefaultMigrated",false)){if(townsEnabled&&hiddenHomeTabs.isEmpty()&&(homeTabOrder.equals(normalizeHomeTabs(Collections.emptyList()))||homeTabOrder.equals(Arrays.asList("8","1","2","5","6","7"))))hiddenHomeTabs.add("7");migratedWikiDefault=true;}if(!previous.optBoolean("homeTabOrderV2",false))migratedWikiDefault=true;}}catch(Exception malformed){if(saved!=null){quarantined=quarantineSavedState(saved);roles.clear();roles.putAll(official);publicScript=null;load(defaults);}}initializing=false;if(saved==null||migratedWikiDefault||quarantined)save();if(drawActive)drawRevealed=false;RoleArtwork.prewarmActive(this,publicScript);}
 public String read(String asset)throws IOException{try(InputStream in=context.getAssets().open(asset);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString(StandardCharsets.UTF_8.name());}}
 public Bitmap image(String path){return assetBitmaps.original(path);}
 public Bitmap imageAt(String path,int targetPx){return assetBitmaps.display(path,targetPx);}
 private final android.util.LruCache<String,Bitmap> sampledRoleArt=new android.util.LruCache<String,Bitmap>(12*1024*1024){@Override protected int sizeOf(String key,Bitmap image){return image.getByteCount();}};
 public Bitmap roleArtAt(Role role,String alignment,int targetPx){if(role==null)return null;String key="role|"+role.id+"|"+alignment+"|"+targetPx+"|"+(official.containsKey(role.id)?"":HomebrewCatalog.artSampleKey(role.raw));Bitmap cached=sampledRoleArt.get(key);if(cached!=null)return cached;Bitmap original=roleArt(role,alignment);if(original==null)return null;int cap=Math.max(original.getWidth(),original.getHeight());if(targetPx>=cap)return original;int edge=Math.max(16,Math.min(cap,((Math.max(1,targetPx)+7)/8)*8));Bitmap sample=RoleArtSampler.fit(original,edge,edge,false);if(sample!=null)sampledRoleArt.put(key,sample);return sample;}
 public Bitmap scriptRoleArtAt(String id,boolean evil,int width,int height){return scriptRoleArtAt(id,evil,width,height,new JSONObject());}
 public Bitmap scriptRoleArtAt(String id,boolean evil,int width,int height,JSONObject definition){String key="script|"+id+"|"+evil+"|"+width+"|"+height+"|"+(official.containsKey(id)?"":HomebrewCatalog.artSampleKey(definition));Bitmap cached=sampledRoleArt.get(key);if(cached!=null)return cached;Bitmap original=official.containsKey(id)?null:HomebrewCatalog.cachedArt(context,definition);if(original==null)for(String suffix:new String[]{evil?"_e.webp":"_g.webp",evil?"_g.webp":"_e.webp",".webp",".png"}){original=image("characters/"+id+suffix);if(original!=null)break;}if(original==null)return null;Bitmap sample=RoleArtSampler.fit(original,width,height,true);if(sample!=null)sampledRoleArt.put(key,sample);return sample;}
 public Bitmap roleArt(Role r,String alignment){if(r==null)return null;if(!official.containsKey(r.id)){Bitmap imported=HomebrewCatalog.cachedArt(context,r.raw);if(imported!=null)return imported;}String suffix=alignment.equals("evil")?"_e":"_g";Bitmap b=image("characters/"+r.id+suffix+".webp");if(b==null)b=image("characters/"+r.id+".webp");if(b==null)b=image("characters/"+r.id+(suffix.equals("_e")?"_g":"_e")+".webp");return b;}
 public Role role(String id){return roles.get(id);}
 public Role displayRole(Player p){Role r=role(p.perceived);return r!=null?r:role(p.roleId);}
 public void renameBluffGroup(String oldName,String newName){if(oldName==null||oldName.equals(newName))return;Map<String,List<String>> next=new LinkedHashMap<>();for(Map.Entry<String,List<String>> e:bluffGroups.entrySet())next.put(e.getKey().equals(oldName)?newName:e.getKey(),e.getValue());bluffGroups=next;String uid=bluffIds.remove(oldName);if(uid!=null)bluffIds.put(newName,uid);}
 public void deleteBluffGroup(String name){bluffGroups.remove(name);bluffIds.remove(name);}
 public int raise(Player p){int max=0;for(Player v:players)max=Math.max(max,v.z);return p.z=max+1;}
 public static float clamp(float n){return Math.max(0,Math.min(1,n));}
 public static void position(JSONObject o,float x,float y){if(Float.isFinite(x)&&Float.isFinite(y)){put(o,"x",clamp(x));put(o,"y",clamp(y));}}
 public void clearBoardHistory(){boardHistory.clear();}
 public void checkpoint(){boardHistory.checkpoint(captureGame());}
 public boolean canUndoBoard(){return boardHistory.canUndo();}
 public boolean canRedoBoard(){return boardHistory.canRedo();}
 public boolean undoBoard(){if(!boardHistory.canUndo())return false;GameSnapshot prior=boardHistory.undo(captureGame());GameDuration running=duration;loadGame(prior.toJson());duration=running;save();return true;}
 public boolean redoBoard(){if(!boardHistory.canRedo())return false;GameSnapshot next=boardHistory.redo(captureGame());GameDuration running=duration;loadGame(next.toJson());duration=running;save();return true;}
 public void resetPositions(){checkpoint();for(Player p:players){p.x=p.y=Float.NaN;for(Reminder r:p.reminders)r.x=r.y=Float.NaN;}for(Reminder r:orphan)r.x=r.y=Float.NaN;supportPositions.clear();save();}
 public static void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException e){throw new IllegalArgumentException(e);}}
 public static List<String> normalizeHomeTabs(List<String> in){return PreferencesSnapshot.normalizeHomeTabs(in);}
 static List<String> migrateHomeTabs(JSONObject state){return PreferencesSnapshot.migrateHomeTabs(state);}
 public boolean homeTabVisible(int id){return id==0||id==3||id==4||id==8||(id==5?townsEnabled:!hiddenHomeTabs.contains(String.valueOf(id)));}
 public static List<String> strings(JSONArray a){List<String> out=new ArrayList<>();if(a!=null)for(int i=0;i<a.length();i++)if(a.opt(i) instanceof String)out.add(a.optString(i));return out;}
 public static JSONArray arr(Collection<?> a){JSONArray out=new JSONArray();for(Object v:a)out.put(v);return out;}
 public static JSONArray cloneArray(JSONArray a){try{return new JSONArray(a.toString());}catch(Exception e){throw new IllegalArgumentException(e);}}
 public static JSONObject cloneObj(JSONObject a){try{return new JSONObject(a.toString());}catch(Exception e){throw new IllegalArgumentException(e);}}
 public static JSONObject meta(JSONArray a){for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&"_meta".equals(o.optString("id")))return o;}return new JSONObject();}
 public static String idOf(Object o){return o instanceof String?(String)o:o instanceof JSONObject?((JSONObject)o).optString("id"):"";}
 public void selectEdition(String id,boolean archive){if(archive&&!archiveCurrent())throw new IllegalStateException("Saved games full. Delete a snapshot first.");roles.clear();roles.putAll(official);edition=id;scriptName=EDITIONS.getOrDefault(id,"Custom Script");scriptIds.clear();publicScript=new JSONArray();JSONObject m=new JSONObject();put(m,"id","_meta");put(m,"name",scriptName);publicScript.put(m);for(Role r:official.values())if(r.edition.equals(id)&&!r.team.equals("traveller")){scriptIds.add(r.id);publicScript.put(r.id);}resetGame();save();}
 public JSONArray normalizePublic(JSONArray src){if(src==null||src.length()<2||src.length()>250)throw new IllegalArgumentException("Invalid script");JSONArray out=new JSONArray();JSONObject m=meta(src);JSONObject clean=new JSONObject();put(clean,"id","_meta");String name=m.optString("name","Custom Script");if(name.isEmpty())name="Custom Script";put(clean,"name",name);for(String k:new String[]{"author","logo","hideTitle","background","almanac","bootlegger","firstNight","otherNight","notes","tags","catalogue_id","catalogue_version","catalogue_url","score"})if(m.has(k))put(clean,k,m.opt(k));String scriptType=m.optString("script_type");if(Arrays.asList("Full","Teensyville").contains(scriptType))put(clean,"script_type",scriptType);out.put(clean);Set<String> seen=new HashSet<>();HomebrewCatalog localCatalog=null;for(int i=0;i<src.length();i++){Object entry=src.opt(i);String id=idOf(entry);if(id.equals("_meta"))continue;if(!id.matches("[A-Za-z0-9_:-]{1,120}")||!seen.add(id))continue;if(!official.containsKey(id)&&(entry instanceof String||entry instanceof JSONObject&&((JSONObject)entry).length()==1)){Role known=roles.get(id);JSONObject local=known!=null?cloneObj(known.raw):null;if(local==null){if(localCatalog==null)localCatalog=new HomebrewCatalog(this);HomebrewCatalog.Entry imported=localCatalog.byId(id);if(imported!=null)local=imported.definition();}if(local==null)throw new IllegalArgumentException("Unknown character "+id+"; import its definition first");entry=local;}
  if(entry instanceof String){out.put(id);}else if(entry instanceof JSONObject){JSONObject o=(JSONObject)entry,co=new JSONObject();for(String k:new String[]{"id","name","team","edition","ability","image","art","flavor","reminders","remindersGlobal","globalReminders","firstNight","otherNight","firstNightReminder","otherNightReminder","setup","special","jinxes","creator","source_url","icon_credit"})if(o.has(k))put(co,k,o.opt(k));if(co.has("team")&&!Arrays.asList(TEAMS).contains(co.optString("team")))throw new IllegalArgumentException("Invalid team: "+id);if(!official.containsKey(id)&&(!(co.opt("name") instanceof String)||!co.has("team")||!(co.opt("ability") instanceof String)))throw new IllegalArgumentException("Incomplete homebrew: "+id);out.put(co);}}if(out.length()<2)throw new IllegalArgumentException("Script has no usable characters");return out;}
 public void applyScript(JSONArray src,boolean archive){JSONArray clean=normalizePublic(src);if(archive&&!archiveCurrent())throw new IllegalStateException("Saved games full. Delete a snapshot first.");roles.clear();roles.putAll(official);publicScript=clean;edition="custom";scriptName=meta(clean).optString("name","Custom Script");scriptIds=new ArrayList<>();for(int i=1;i<clean.length();i++){Object o=clean.opt(i);String id=idOf(o);scriptIds.add(id);if(o instanceof JSONObject){JSONObject base=official.containsKey(id)?cloneObj(official.get(id).raw):new JSONObject();Iterator<String> keys=((JSONObject)o).keys();while(keys.hasNext()){String k=keys.next();put(base,k,((JSONObject)o).opt(k));}Role r=new Role(base);roles.put(id,r);}}resetGame();count=Math.min(count,maxSetupPlayers());save();if(!initializing)RoleArtwork.prewarmActive(this,publicScript);}
 static String normalizedScriptText(String input){return java.text.Normalizer.normalize(input==null?"":input,java.text.Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
 static String canonicalScriptJson(Object x){
  if(x==null||x==JSONObject.NULL)return "null";
  if(x instanceof JSONObject){JSONObject o=(JSONObject)x;ArrayList<String> keys=new ArrayList<>();Iterator<String> it=o.keys();while(it.hasNext())keys.add(it.next());Collections.sort(keys);StringJoiner out=new StringJoiner(",","{","}");for(String key:keys)out.add(JSONObject.quote(key)+":"+canonicalScriptJson(o.opt(key)));return out.toString();}
  if(x instanceof JSONArray){JSONArray a=(JSONArray)x;StringJoiner out=new StringJoiner(",","[","]");for(int i=0;i<a.length();i++)out.add(canonicalScriptJson(a.opt(i)));return out.toString();}
  return x instanceof String?JSONObject.quote((String)x):String.valueOf(x);
 }
 static String scriptSource(JSONArray script){JSONObject m=meta(script);int id=m.optInt("catalogue_id",0);String v=m.optString("catalogue_version");return id>0&&v.matches("[A-Za-z0-9._-]{1,64}")?id+":"+v:"";}
 static String scriptFingerprint(JSONArray script){
  JSONObject m=meta(script);ArrayList<String> roles=new ArrayList<>();
  for(int i=0;i<script.length();i++){Object entry=script.opt(i);String id=idOf(entry);if(id.isEmpty()||"_meta".equals(id))continue;if(entry instanceof JSONObject&&((JSONObject)entry).length()>1)roles.add(canonicalScriptJson(entry));else roles.add(JSONObject.quote(id));}
  Collections.sort(roles);String body=normalizedScriptText(m.optString("name"))+"|"+normalizedScriptText(m.optString("author"))+"|"+String.join(",",roles)+"|"+canonicalScriptJson(m.opt("bootlegger"))+"|"+canonicalScriptJson(m.opt("firstNight"))+"|"+canonicalScriptJson(m.opt("otherNight"));
  try{byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder hex=new StringBuilder();for(byte b:digest)hex.append(String.format(Locale.ROOT,"%02x",b&255));return hex.toString();}catch(Exception e){throw new IllegalStateException(e);}
 }
 static String scriptIdentity(JSONArray script){String source=scriptSource(script);return source.isEmpty()?"local:"+scriptFingerprint(script):"catalogue:"+source;}
 static boolean sameScript(JSONArray a,JSONArray b){if(a==null||b==null)return false;String x=scriptSource(a),y=scriptSource(b);if(!x.isEmpty()&&!y.isEmpty())return x.equals(y);return scriptFingerprint(a).equals(scriptFingerprint(b));}
 public void savePublic(JSONArray src){JSONArray p=normalizePublic(src);JSONArray a=new JSONArray();a.put(p);String newKey="saved:"+scriptIdentity(p);for(int i=0;i<library.length();i++){JSONArray x=library.optJSONArray(i);if(x==null)continue;if(sameScript(x,p)){String oldKey="saved:"+scriptIdentity(x);int order=scriptOrder.indexOf(oldKey);if(order>=0)scriptOrder.set(order,newKey);int hidden=hiddenScripts.indexOf(oldKey);if(hidden>=0)hiddenScripts.set(hidden,newKey);}else a.put(x);}library=a;save();}
 public void resetGame(){duration=GameDuration.draft();boardHistory.clear();players.clear();bag.clear();drawOrder.clear();seats.clear();bluffs.clear();bluffGroups.clear();bluffIds.clear();supportPositions.clear();fabled.clear();orphan.clear();disguises.clear();phase="night";day=1;nightDone=new JSONObject();notes="";covered=false;drawActive=false;drawRevealed=false;drawChosen=false;drawSlots.clear();manualDraw=false;drawIndex=0;allowDuplicates=false;outsiderAdjust=0;}
 public List<Role> scriptRoles(){List<Role> a=new ArrayList<>();for(String id:scriptIds)if(role(id)!=null)a.add(role(id));return a;}
 public static boolean playerRole(Role r){return r!=null&&Arrays.asList(TEAMS).indexOf(r.team)>=0&&Arrays.asList(TEAMS).indexOf(r.team)<5;}
 public boolean validDisguise(String actual,String shown){Role r=role(shown);if(r==null||!scriptIds.contains(shown))return false;if(actual.equals("lunatic"))return r.team.equals("demon");if(bag.contains(shown))return false;return actual.equals("drunk")?r.team.equals("townsfolk"):actual.equals("marionette")&&Arrays.asList("townsfolk","outsider").contains(r.team);}
 public int regularPlayers(){int n=0;for(Player p:players){Role r=role(p.roleId);if(r!=null&&!r.team.equals("traveller"))n++;}return players.isEmpty()?Math.min(count,15):n;}
 public List<Role> playable(){List<Role> a=new ArrayList<>();for(Role r:scriptRoles())if(Arrays.asList(TEAMS).indexOf(r.team)>=0&&Arrays.asList(TEAMS).indexOf(r.team)<5)a.add(r);if(count>15&&!a.stream().anyMatch(r->r.team.equals("traveller")))for(Role r:official.values())if(r.team.equals("traveller"))a.add(r);return a;}
 public void ensureSeats(){while(seats.size()<count)seats.add("Player "+(seats.size()+1));while(seats.size()>count)seats.remove(seats.size()-1);}
 public static int[] split(int n){int x=Math.min(n,15);int[] a=x<=6?new int[]{3,x-5,1,1}:x<=9?new int[]{5,x-7,1,1}:x<=12?new int[]{7,x-10,2,1}:new int[]{9,x-13,3,1};return new int[]{a[0],a[1],a[2],a[3],Math.max(0,n-15)};}
 /** A Teensyville script may seat at most seven players. Explicit catalogue type wins;
  * a hand-imported custom script uses the same small-roster convention as Explore. */
 public boolean isTeensy(){if(!"custom".equals(edition))return false;String type=meta(publicScript).optString("script_type");if("Teensyville".equalsIgnoreCase(type))return true;if("Full".equalsIgnoreCase(type))return false;int n=0;for(String id:scriptIds){Role r=role(id);if(r!=null&&Arrays.asList("townsfolk","outsider","minion","demon").contains(r.team))n++;}return n>0&&n<=13;}
 public int maxSetupPlayers(){return isTeensy()?7:20;}
 public int[] actual(){int[] a=new int[5];for(String id:bag){Role r=role(id);if(r!=null){int n=Arrays.asList(TEAMS).indexOf(r.team);if(n>=0&&n<5)a[n]++;}}return a;}
 public int[] target(){int[] a=split(count);for(String id:bag){Role role=role(id);Integer fixed=SetupBagPlanner.fixedModifier(role==null?null:role.ability);int m=fixed==null?0:fixed;a[1]+=m;a[0]-=m;if(id.equals("summoner")&&a[3]>0){a[0]+=a[3];a[3]=0;}if(id.equals("lilmonsta")&&a[3]>0){a[2]+=a[3];a[3]=0;}if(id.equals("lordoftyphon")&&a[0]>0){a[2]++;a[0]--;}}if(bag.contains("atheist")){a[0]+=a[2]+a[3];a[2]=a[3]=0;}a[1]+=outsiderAdjust;a[0]-=outsiderAdjust;if(a[1]<0){a[0]+=a[1];a[1]=0;}if(a[0]<0){a[1]+=a[0];a[0]=0;}return a;}
 public boolean addBag(String id){if(bag.size()>=count||(!allowDuplicates&&bag.contains(id)))return false;Role r=role(id);if(r==null||Arrays.asList(TEAMS).indexOf(r.team)<0||Arrays.asList(TEAMS).indexOf(r.team)>4)return false;bag.add(id);save();return true;}
 public boolean autoBag(){List<SetupBagPlanner.Option> roles=new ArrayList<>();for(Role r:playable())roles.add(new SetupBagPlanner.Option(r.id,r.team,r.ability,r.setup));List<String> planned=SetupBagPlanner.plan(roles,split(count),outsiderAdjust,bag,new SecureRandom());if(planned==null||planned.size()!=count)return false;List<String> previous=bag;bag=new ArrayList<>(planned);if(!Arrays.equals(actual(),target())){bag=previous;return false;}disguises.keySet().retainAll(bag);save();return true;}
 public void beginDraw(boolean random){ensureSeats();drawOrder=new ArrayList<>(bag);if(random){List<String> standard=new ArrayList<>(),travellers=new ArrayList<>();for(String id:drawOrder){Role r=role(id);if(r!=null&&r.team.equals("traveller"))travellers.add(id);else standard.add(id);}Collections.shuffle(standard,new SecureRandom());drawOrder=standard;drawOrder.addAll(travellers);}drawSlots.clear();for(int i=0;i<hiddenDrawCount();i++)drawSlots.add(i+1);drawChosen=false;drawIndex=0;drawActive=true;drawRevealed=false;manualDraw=!random;covered=true;save();}
 public boolean chooseDrawSlot(int number){if(!drawActive||manualDraw||drawChosen||drawIndex>=hiddenDrawCount())return false;int i=drawSlots.indexOf(number);if(i<drawIndex||i>=hiddenDrawCount())return false;Collections.swap(drawSlots,i,drawIndex);Collections.swap(drawOrder,i,drawIndex);drawChosen=true;save();return true;}
 public int hiddenDrawCount(){int n=0;for(String id:drawOrder){Role r=role(id);if(r==null||!r.team.equals("traveller"))n++;}return n;}
 public int addSelectedToBoard(){if(bag.isEmpty()||players.size()+bag.size()>20)return 0;checkpoint();int added=bag.size();int original=players.size();for(int i=0;i<bag.size();i++){String actual=bag.get(i),shown=disguises.getOrDefault(actual,actual);Role r=role(actual);if(!playerRole(r))continue;String name=original+i<seats.size()?seats.get(original+i):"Player "+(original+i+1);Player p=new Player(name,actual,shown,r.evil());if(!actual.equals(shown)){Reminder marker=new Reminder("Is the "+r.name,actual,0xffd9c89b);marker.autoDisguise=true;p.reminders.add(marker);}players.add(p);}bag.clear();drawOrder.clear();drawSlots.clear();drawIndex=0;drawActive=false;drawChosen=false;drawRevealed=false;manualDraw=false;covered=false;save();return added;}
 public void dealAll(){ensureSeats();players.clear();for(int i=0;i<drawOrder.size();i++){String r=drawOrder.get(i),shown=disguises.getOrDefault(r,r);Role role=role(r);Player p=new Player(seats.get(i),r,shown,role!=null&&role.evil());if(!r.equals(shown)){Reminder marker=new Reminder("Is the "+role.name,r,0xffd9c89b);marker.autoDisguise=true;p.reminders.add(marker);}players.add(p);}drawActive=false;drawRevealed=false;drawChosen=false;manualDraw=false;covered=false;save();}
 public void swap(int i,int j){Collections.swap(players,i,j);save();}
 public int alive(){int n=0;for(Player p:players)if(!p.dead)n++;return n;}
 private GameSnapshot captureGame(){return GameSnapshot.capture(this,duration.json(durationClock()),bluffIds);}
 public JSONObject gameJson(){return captureGame().toJson();}
 public static int normalizedUiScale(int n){return PreferencesSnapshot.normalizedUiScale(n);}
 public int materialIntensity(String type){return MaterialSettings.capture(this).intensity(type);}
 public void selectMaterial(String type){MaterialSettings.capture(this).select(type).apply(this);}
 public void setMaterialIntensity(String type,int n){MaterialSettings.capture(this).adjust(type,n).apply(this);}
 public void resetMaterials(){MaterialSettings.defaults().apply(this);}
 public void loadMaterialIntensities(JSONObject o){MaterialSettings.read(o,surfaceTexture).apply(this);}
 public JSONObject fullJson(){return PreferencesSnapshot.capture(this).writeInto(gameJson());}
 public boolean save(){if(initializing)return true;if(recoveryBlocked())return false;if(!players.isEmpty())duration=duration.start(durationClock());boolean ok=stateStore.save(fullJson().toString());if(ok&&onSaved!=null)onSaved.run();return ok;}
 /** End only the active session. Never silently evict a saved game to make room. */
 public boolean hasActiveSession(){return !players.isEmpty()||drawActive||!bag.isEmpty()||!fabled.isEmpty()||!orphan.isEmpty()||!notes.isEmpty();}
 public boolean canArchiveCurrent(){return !hasActiveSession()||GameArchives.hasCapacity(archives);}
 public boolean canSaveAndEnd(){return hasActiveSession()&&canArchiveCurrent();}
 public boolean endActiveGame(boolean saveSnapshot){if(!hasActiveSession())return false;if(saveSnapshot){if(!canSaveAndEnd()||!archiveCurrent())return false;}resetGame();save();return true;}
 public boolean archiveCurrent(){return archiveCurrent(true);}
 public boolean archiveCurrent(boolean ended){if(!hasActiveSession())return true;if(!canArchiveCurrent())return false;JSONArray next=GameArchives.prepend(archives,frozenGame(ended));if(next==null)return false;archives=next;return true;}
 public void loadGame(JSONObject o){JSONObject timing=GameSnapshot.restoreInto(this,o,bluffIds);duration=GameDuration.restore(timing,!players.isEmpty(),durationClock(),false);if(!initializing)RoleArtwork.prewarmActive(this,publicScript);}
 static String migrateFont(String font){return PreferencesSnapshot.migrateFont(font);}
 public void load(JSONObject o){loadGame(o);PreferencesSnapshot.read(o,quickTools).restoreInto(this);}
 public static List<String> normalizeQuickTools(List<String> raw){return PreferencesSnapshot.normalizeTools(raw);}
 public void validateBackup(JSONObject o){GameBackupValidator.validateBackup(this,o);}
 public void restoreBackup(JSONObject o){validateBackup(o);JSONObject copy=cloneObj(o);if(copy.has("verticalInfoTokens")&&!copy.has("infoLayoutChosen"))put(copy,"infoLayoutChosen",true);put(copy,"wikiDefaultMigrated",true);if(hasActiveSession()){JSONArray old=copy.optJSONArray("archives");if(!GameArchives.hasCapacity(old))throw new IllegalStateException("Backup has 12 saved games. End the current game before restoring.");JSONArray a=GameArchives.prepend(old,frozenGame(true));if(a==null)throw new IllegalStateException("Backup has 12 saved games. End the current game before restoring.");put(copy,"archives",a);}if(copy.has(GameDuration.KEY)){GameDuration restored=GameDuration.restore(copy.optJSONObject(GameDuration.KEY),copy.optJSONArray("players").length()>0,durationClock(),true);put(copy,GameDuration.KEY,restored.json(durationClock()));}if(!stateStore.restore(copy.toString()))throw new IllegalStateException("Storage unavailable");load(copy);clearBoardHistory();if(drawActive)drawRevealed=false;}
}
