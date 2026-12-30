package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.*;

/** One independent editable public script draft. Never reads or modifies a running Grim,
 * selected bag, private role assignments, notes, or global PDF/theme preferences. */
public final class ScriptBuilderModel {
    private static final String PREFS="nocturne_script_builder", KEY="draft_v1";
    private static final int MAX_ROSTER=249, MAX_META=160, MAX_DRAFT_HOME=2_000_000;
    private static final Pattern SETUP=Pattern.compile("\\[[^\\]]+\\]");
    private final GrimoireData data;
    private final SharedPreferences prefs;private final HomebrewCatalog homebrew;
    private final List<String> roster=new ArrayList<>();private final LinkedHashMap<String,JSONObject> selectedHomebrew=new LinkedHashMap<>();
    private final LinkedHashMap<String,GrimoireData.Role> catalogue=new LinkedHashMap<>();
    private final List<Jinx> jinxes=new ArrayList<>();
    private record Jinx(String first,String second,String reason){}
    private String title="",author="",kind="Full";

    public ScriptBuilderModel(GrimoireData data){
        this.data=Objects.requireNonNull(data);homebrew=new HomebrewCatalog(data);prefs=data.context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        // Official bundled public roles only. Current game's homebrew overrides are private-context
        // input, not the source of a new public draft. IDs are exact catalogue identifiers.
        for(GrimoireData.Role role:data.official.values())if(validId(role.id))catalogue.put(role.id,role);
        Set<String> pairs=new HashSet<>();
        for(int i=0;i<data.jinxes.length();i++){
            JSONObject row=data.jinxes.optJSONObject(i);if(row==null)continue;String a=row.optString("id");JSONArray entries=row.optJSONArray("jinx");if(entries==null||!catalogue.containsKey(a))continue;
            for(int n=0;n<entries.length();n++){JSONObject j=entries.optJSONObject(n);if(j==null)continue;String b=j.optString("id"),reason=j.optString("reason");if(!catalogue.containsKey(b)||a.equals(b)||reason.isEmpty())continue;String pair=a.compareTo(b)<0?a+"|"+b:b+"|"+a;if(pairs.add(pair))jinxes.add(new Jinx(a,b,reason));}
        }
        refreshCatalogue();restore();refreshCatalogue();
    }
    private void refreshCatalogue(){Set<String> current=new HashSet<>();try{for(HomebrewCatalog.Entry e:homebrew.entries())if(e.playable()&&!collidesOfficial(e.id())){catalogue.put(e.id(),e.role());current.add(e.id());}}catch(IllegalStateException ignored){/* Keep official and saved draft snapshots if local imports cannot be read. */}catalogue.keySet().removeIf(id->!data.official.containsKey(id)&&!selectedHomebrew.containsKey(id)&&!current.contains(id));for(JSONObject def:selectedHomebrew.values()){String id=def.optString("id");if(!collidesOfficial(id))catalogue.put(id,new GrimoireData.Role(GrimoireData.cloneObj(def)));}}
    private boolean collidesOfficial(String id){for(String known:data.official.keySet())if(known.equalsIgnoreCase(id))return true;return false;}
    private static boolean validId(String id){return id!=null&&!id.equals("_meta")&&id.matches("[A-Za-z0-9_:-]{1,120}");}
    private static String text(String value){if(value==null)return "";String v=value.replace('\n',' ').replace('\r',' ');int end=Math.min(v.length(),MAX_META);if(end>0&&end<v.length()&&Character.isHighSurrogate(v.charAt(end-1)))end--;return v.substring(0,end);}
    private static String validKind(String kind){if(!"Full".equals(kind)&&!"Teensyville".equals(kind))throw new IllegalArgumentException("Unknown script type");return kind;}
    private void restore(){try{String stored=prefs.getString(KEY,"{}");if(stored.length()>MAX_DRAFT_HOME+200_000)throw new IllegalStateException("Draft exceeds storage limit");JSONObject o=new JSONObject(stored);title=text(o.optString("title"));author=text(o.optString("author"));kind="Teensyville".equals(o.optString("kind"))?"Teensyville":"Full";JSONArray defs=o.optJSONArray("homebrew");if(defs!=null)for(int i=0;i<defs.length()&&selectedHomebrew.size()<MAX_ROSTER;i++){JSONObject raw=defs.optJSONObject(i);if(raw==null)continue;try{JSONObject clean=HomebrewCatalog.sanitize(raw);String id=clean.optString("id");if(collidesOfficial(id)||!Arrays.asList(GrimoireData.TEAMS).contains(clean.optString("team")))continue;for(String key:new String[]{"creator","source_url","icon_credit"})if(raw.opt(key) instanceof String)GrimoireData.put(clean,key,raw.optString(key));selectedHomebrew.put(id,clean);}catch(Exception ignored){}}refreshCatalogue();JSONArray ids=o.optJSONArray("roster");if(ids!=null)for(int i=0;i<ids.length()&&roster.size()<MAX_ROSTER;i++){String id=ids.optString(i);if(catalogue.containsKey(id)&&!roster.contains(id)){roster.add(id);if(!data.official.containsKey(id)&&!selectedHomebrew.containsKey(id)){HomebrewCatalog.Entry entry=homebrew.byId(id);if(entry!=null&&entry.playable())selectedHomebrew.put(id,entry.definition());}}}selectedHomebrew.keySet().retainAll(roster);}catch(Exception ignored){title=author="";kind="Full";roster.clear();selectedHomebrew.clear();}}
    private void persist(){JSONObject o=new JSONObject();GrimoireData.put(o,"title",title);GrimoireData.put(o,"author",author);GrimoireData.put(o,"kind",kind);GrimoireData.put(o,"roster",GrimoireData.arr(roster));JSONArray defs=new JSONArray();for(JSONObject def:selectedHomebrew.values())defs.put(def);GrimoireData.put(o,"homebrew",defs);prefs.edit().putString(KEY,o.toString()).apply();}
    public void reset(){title=author="";kind="Full";roster.clear();selectedHomebrew.clear();prefs.edit().remove(KEY).apply();}
    public List<GrimoireData.Role> available(){refreshCatalogue();return Collections.unmodifiableList(new ArrayList<>(catalogue.values()));}
    public List<String> selected(){return Collections.unmodifiableList(new ArrayList<>(roster));}
    public boolean contains(String id){return roster.contains(id);}
    public boolean add(String id){refreshCatalogue();if(!catalogue.containsKey(id)||roster.size()>=MAX_ROSTER||roster.contains(id))return false;if(!data.official.containsKey(id)){HomebrewCatalog.Entry entry=homebrew.byId(id);if(entry==null||!entry.playable())return false;JSONObject definition=entry.definition();long bytes=definition.toString().length();for(JSONObject old:selectedHomebrew.values())bytes+=old.toString().length();if(bytes>MAX_DRAFT_HOME)return false;selectedHomebrew.put(id,definition);}roster.add(id);persist();return true;}
    public boolean remove(String id){if(!roster.remove(id))return false;selectedHomebrew.remove(id);persist();return true;}
    public boolean move(int from,int to){if(from<0||to<0||from>=roster.size()||to>=roster.size()||from==to)return false;String id=roster.remove(from);roster.add(to,id);persist();return true;}
    public String title(){return title;}public String author(){return author;}public String kind(){return kind;}
    public void setTitle(String value){String v=text(value);if(!v.equals(title)){title=v;persist();}}
    public void setAuthor(String value){String v=text(value);if(!v.equals(author)){author=v;persist();}}
    public void setKind(String value){String v=validKind(value);if(!kind.equals(v)){kind=v;persist();}}
    public boolean canExport(){return !title.trim().isEmpty()&&!roster.isEmpty();}
    public int count(String team){int n=0;for(String id:roster){GrimoireData.Role r=catalogue.get(id);if(r.team.equals(team))n++;}return n;}
    /** Advisory only. Uncommon legal scripts may intentionally differ from conventional sizes. */
    public List<String> warnings(){
        ArrayList<String> out=new ArrayList<>();boolean teensy="Teensyville".equals(kind);int[] actual={count("townsfolk"),count("outsider"),count("minion"),count("demon")};int[] typical=teensy?new int[]{6,2,2,2}:new int[]{13,4,4,4};
        if(!Arrays.equals(actual,typical))out.add((teensy?"Typical Teensyville":"Typical full script")+": "+typical[0]+" Townsfolk, "+typical[1]+" Outsiders, "+typical[2]+" Minions, "+typical[3]+" Demons. Other legal compositions may be intentional.");
        if(actual[3]==0)out.add("No Demon selected. Check whether a special setup explains this.");
        if(actual[2]==0)out.add("No Minion selected. Check the intended setup.");
        if(actual[0]==0)out.add("No Townsfolk selected. Check the intended setup.");
        Set<String> chosen=new HashSet<>(roster);
        for(String id:roster){GrimoireData.Role r=catalogue.get(id);Matcher m=SETUP.matcher(r.ability);List<String> setup=new ArrayList<>();while(m.find())setup.add(m.group());if(!setup.isEmpty())out.add("Setup · "+r.name+": "+String.join(" ",setup));else if(r.setup)out.add("Setup · "+r.name+": review this character's setup instructions.");}
        Set<String> pairs=new HashSet<>();for(Jinx j:jinxes)if(chosen.contains(j.first)&&chosen.contains(j.second)){pairs.add(j.first.compareTo(j.second)<0?j.first+"|"+j.second:j.second+"|"+j.first);out.add("Jinx · "+catalogue.get(j.first).name+" + "+catalogue.get(j.second).name+": "+j.reason);}if(!selectedHomebrew.isEmpty())out.add("Homebrew: review the original character rules and custom night order. Exported numeric order and reminders are preserved; the Grimoire lists unscheduled roles as Storyteller discretion.");for(JSONObject def:selectedHomebrew.values()){String id=def.optString("id");JSONArray rows=def.optJSONArray("jinxes");if(rows==null)continue;for(int i=0;i<rows.length();i++){JSONObject j=rows.optJSONObject(i);if(j==null)continue;String other=j.optString("id"),pair=id.compareTo(other)<0?id+"|"+other:other+"|"+id;if(chosen.contains(other)&&pairs.add(pair))out.add("Jinx · "+catalogue.get(id).name+" + "+catalogue.get(other).name+": "+j.optString("reason"));}}
        return Collections.unmodifiableList(out);
    }
    /** Official import compatible metadata followed by exact role-ID strings, in draft order. */
    public JSONArray script(){
        if(!canExport())throw new IllegalStateException("Add a script title and at least one character");
        JSONObject meta=new JSONObject();GrimoireData.put(meta,"id","_meta");GrimoireData.put(meta,"name",title.trim());if(!author.trim().isEmpty())GrimoireData.put(meta,"author",author.trim());GrimoireData.put(meta,"script_type",kind);
        JSONArray result=new JSONArray();result.put(meta);for(String id:roster){JSONObject home=selectedHomebrew.get(id);result.put(home==null?id:GrimoireData.cloneObj(home));}
        return data.normalizePublic(result);
    }
    public String json(){try{return ScriptTools.exportScript(script()).toString(2);}catch(JSONException e){throw new IllegalStateException("Could not format script",e);}}
    /** Save only a new identity. Existing saved metadata/order remains untouched; duplicate
     * drafts and equivalent imports are not silently replaced by GrimoireData.savePublic. */
    public boolean save(){
        JSONArray src=script();synchronized(data){
            for(int i=0;i<data.library.length();i++){JSONArray prior=data.library.optJSONArray(i);if(prior!=null&&GrimoireData.sameScript(prior,src))return false;}
            for(String edition:new String[]{"tb","bmr","snv"})if(GrimoireData.sameScript(ScriptTools.officialScript(data,edition),src)){
                if(ScriptTools.officialSaved(data,edition))return false;
                boolean tb=data.hideOfficialTb,bmr=data.hideOfficialBmr,snv=data.hideOfficialSnv;
                if("tb".equals(edition))data.hideOfficialTb=false;else if("bmr".equals(edition))data.hideOfficialBmr=false;else data.hideOfficialSnv=false;
                try{if(!data.save())throw new IllegalStateException("Could not save script");return true;}catch(RuntimeException e){data.hideOfficialTb=tb;data.hideOfficialBmr=bmr;data.hideOfficialSnv=snv;throw e;}
            }
            JSONArray original=data.library,next=new JSONArray();next.put(src);for(int i=0;i<original.length();i++)next.put(original.opt(i));data.library=next;
            try{if(!data.save())throw new IllegalStateException("Could not save script");return true;}catch(RuntimeException e){data.library=original;throw e;}
        }
    }
    public void copyJson(Activity activity){ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);if(clipboard==null)throw new IllegalStateException("Clipboard unavailable");clipboard.setPrimaryClip(ClipData.newPlainText(title.trim()+" · public script",json()));Toast.makeText(activity,"Public JSON copied",Toast.LENGTH_SHORT).show();}
    public void shareJson(Activity activity){ShareProvider.share(activity,"application/json",ScriptTools.safe(title.trim())+".json",json().getBytes(StandardCharsets.UTF_8));}
    private static String pdfMode(String theme,String style){String canonical="midnight".equals(theme)?"amoled":theme;if(!Arrays.asList("dark","light","amoled").contains(canonical)||!Arrays.asList("simple","fancy").contains(style))throw new IllegalArgumentException("Unknown PDF appearance");return canonical;}
    /** Exact existing PDF renderer, independently selected per output. Useful for native regression. */
    public byte[] pdfBytes(Activity activity,String theme,String style)throws IOException{return pdfBytes(activity,theme,style,false);}
    public byte[] pdfBytes(Activity activity,String theme,String style,boolean print)throws IOException{
        String chosenTheme=pdfMode(theme,style);JSONArray snapshot=ScriptTools.exportScript(script());return ScriptTools.pdfDocument(activity,ScriptTools.roleLines(data,snapshot),ScriptTools.meta(snapshot),chosenTheme,style,print);
    }
    /** Capture public-only data before scheduling native PDF rendering. Future succeeds after
     * launching the user's Android share chooser, not after an external recipient accepts it. */
    public CompletableFuture<Boolean> sharePdf(Activity activity,String theme,String style){return sharePdf(activity,theme,style,false);}
    public CompletableFuture<Boolean> sharePdf(Activity activity,String theme,String style,boolean print){
        String chosenTheme=pdfMode(theme,style);JSONArray snapshot=ScriptTools.exportScript(script());List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(data,snapshot);JSONObject metadata=ScriptTools.meta(snapshot);String filename=ScriptTools.safe(metadata.optString("name","Script"))+(print?"-print":"")+".pdf";CompletableFuture<Boolean> result=new CompletableFuture<>();
        ScriptTools.IO.execute(()->{try{byte[] bytes=ScriptTools.pdfDocument(activity,roles,metadata,chosenTheme,style,print);Uri uri=ShareProvider.create(activity,"application/pdf",filename,bytes);activity.runOnUiThread(()->{try{if(activity.isFinishing()||activity.isDestroyed())throw new IllegalStateException("Screen closed");Intent send=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);send.setClipData(ClipData.newUri(activity.getContentResolver(),filename,uri));activity.startActivity(Intent.createChooser(send,"Share script"));result.complete(true);}catch(RuntimeException e){result.completeExceptionally(e);}});}catch(Exception e){activity.runOnUiThread(()->result.completeExceptionally(e));}});
        return result;
    }
}
