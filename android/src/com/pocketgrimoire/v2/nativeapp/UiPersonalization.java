package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Portable control layout only. Never includes roles, player names, game state or device identifiers. */
public final class UiPersonalization {
    private static final List<String> PLAYER=Collections.unmodifiableList(Arrays.asList("hero","name","status","show","reminders","role_actions","placement","notes","remove"));
    private static final List<String> PULL=Collections.unmodifiableList(Arrays.asList("Cover","Night","Notes"));
    private static final List<String> PULL_ALLOWED=Collections.unmodifiableList(Arrays.asList("Cover","Night","Notes","Show","Add","Script","Undo","More"));
    private static final List<String> SCALABLE=Collections.unmodifiableList(Arrays.asList("status","show","reminders","role_actions","placement"));
    private static final List<String> CONTROLS=Collections.unmodifiableList(Arrays.asList("name","shroud","ghost","alignment","show","reminders","change","swap","shown","rotate","front","back","notes"));
    private static final List<String> DEFAULT_CONTROLS=Collections.unmodifiableList(Arrays.asList("name","shroud","ghost","alignment","show","divider:1","reminders","divider:2","change","swap","shown","rotate","front","back","divider:3","notes"));
    private static final List<String> INFO_BROWSE=Collections.unmodifiableList(Arrays.asList("bluffs","tokens")),INFO_ACTIONS=Collections.unmodifiableList(Arrays.asList("attach","custom","character","show"));
    private List<String> infoOrder=new ArrayList<>(defaultInfoOrder());
    private Map<String,Integer> infoSizes=new LinkedHashMap<>();
    public static List<String> defaultInfoOrder(){List<String> a=new ArrayList<>(INFO_BROWSE);a.addAll(INFO_ACTIONS);return a;}
    public static boolean infoBrowse(String id){return INFO_BROWSE.contains(id);}
    public static int defaultInfoSize(String id){return INFO_BROWSE.contains(id)||"attach".equals(id)?4:1;}
    public static int legalInfoSize(String id,int candidate){if(infoBrowse(id))return HomeGridPacking.spanHeight(candidate)>1?6:4;if("attach".equals(id))return 4;return HomeGridPacking.spanWidth(candidate)==3?4:HomeGridPacking.spanWidth(candidate)==2?2:1;}
    public List<String> infoOrder(){return Collections.unmodifiableList(new ArrayList<>(infoOrder));}
    public int infoSize(String id){return infoSizes.getOrDefault(id,defaultInfoSize(id));}
    public static boolean infoLayoutFits(List<String> order,Map<String,Integer> sizes){try{List<String> ids=validatedInfoOrder(order);Map<String,Integer> spans=new LinkedHashMap<>();for(String id:ids.subList(2,6))spans.put(id,sizes.getOrDefault(id,defaultInfoSize(id)));return HomeGridPacking.pack(ids.subList(2,6),spans,3).rows<=3;}catch(Exception e){return false;}}
    public void applyInfoLayout(List<String> order,Map<String,Integer> sizes){Config c=current();c.infoOrder=validatedInfoOrder(order);c.infoSizes=validatedInfoSizes(sizes);if(!infoLayoutFits(c.infoOrder,c.infoSizes))throw new IllegalArgumentException("Information actions need at most three rows");commit(c,true);}
    private static List<String> validatedInfoOrder(List<String> order){if(order==null||order.size()!=6||!new HashSet<>(order.subList(0,2)).equals(new HashSet<>(INFO_BROWSE))||!new HashSet<>(order.subList(2,6)).equals(new HashSet<>(INFO_ACTIONS)))throw new IllegalArgumentException("Invalid information layout");return new ArrayList<>(order);}
    private static Map<String,Integer> validatedInfoSizes(Map<String,Integer> sizes){if(sizes==null||!defaultInfoOrder().containsAll(sizes.keySet()))throw new IllegalArgumentException("Invalid information sizes");Map<String,Integer> out=new LinkedHashMap<>();for(Map.Entry<String,Integer> e:sizes.entrySet()){Integer n=e.getValue();if(n==null||n<1||n>6||legalInfoSize(e.getKey(),n)!=n)throw new IllegalArgumentException("Invalid information span");if(n!=defaultInfoSize(e.getKey()))out.put(e.getKey(),n);}return out;}
    private List<String> controls=new ArrayList<>(DEFAULT_CONTROLS);
    private Map<String,Integer> controlSizes=new LinkedHashMap<>();
    static List<String> defaultControls(){return DEFAULT_CONTROLS;}
    static boolean divider(String id){return id!=null&&id.matches("divider:[1-6]");}
    static boolean fixedWidthControl(String id){return divider(id)||Arrays.asList("name","reminders","notes").contains(id);}
    static int defaultControlSize(String id){return fixedWidthControl(id)||"show".equals(id)?4:1;}
    public List<String> controlOrder(){return Collections.unmodifiableList(new ArrayList<>(controls));}
    public int controlSize(String id){return controlSizes.getOrDefault(id,defaultControlSize(id));}
    public void applyControls(List<String> order,Map<String,Integer> sizes){Config c=current();c.controls=validatedControlOrder(order);c.controlSizes=validatedControlSizes(sizes);commit(c,true);}
    private static Map<String,Integer> validatedControlSizes(Map<String,Integer> value){Map<String,Integer> result=new LinkedHashMap<>();if(value==null||!CONTROLS.containsAll(value.keySet()))throw new IllegalArgumentException("Invalid individual controls");for(Map.Entry<String,Integer> e:value.entrySet()){int n=e.getValue();if(n<1||n>6||fixedWidthControl(e.getKey())&&n!=4)throw new IllegalArgumentException("Invalid individual span");if(n!=defaultControlSize(e.getKey()))result.put(e.getKey(),n);}return result;}
    private static List<String> validatedControlOrder(List<String> order){if(order==null||order.size()<CONTROLS.size()||order.size()>CONTROLS.size()+6||new HashSet<>(order).size()!=order.size()||!order.containsAll(CONTROLS))throw new IllegalArgumentException("Invalid player layout");for(String id:order)if(!CONTROLS.contains(id)&&!divider(id))throw new IllegalArgumentException("Invalid player control");return new ArrayList<>(order);}
    /** Only the old, untouched player configuration acquires the new default separators. Existing custom positions/sizes and deliberate v6 removals survive. */
    private static void migrateDefaultSpacing(Config c){if(c.controls.equals(CONTROLS)&&c.controlSizes.isEmpty()&&c.player.equals(PLAYER)&&c.scale.values().stream().allMatch(n->n==2))c.controls=new ArrayList<>(DEFAULT_CONTROLS);}
    private static void migrateControls(Config c){c.controls.clear();c.controlSizes.clear();for(String id:c.player){switch(id){case "status":c.controls.addAll(Arrays.asList("shroud","ghost","alignment"));break;case "role_actions":c.controls.addAll(Arrays.asList("change","swap","shown"));break;case "placement":c.controls.addAll(Arrays.asList("rotate","front","back"));break;case "hero":case "remove":break;default:c.controls.add(id);}}for(String group:SCALABLE){if(c.scale.getOrDefault(group,2)!=3)continue;for(String id:group.equals("status")?Arrays.asList("shroud","ghost","alignment"):group.equals("role_actions")?Arrays.asList("change","swap","shown"):group.equals("placement")?Arrays.asList("rotate","front","back"):group.equals("show")?Arrays.asList("show"):Collections.<String>emptyList())c.controlSizes.put(id,"show".equals(id)?6:5);}}
    private static final String FORMAT="nocturne-ui-layout", KEY="configuration";
    private final SharedPreferences prefs;
    private List<String> player=new ArrayList<>(PLAYER),pull=new ArrayList<>(PULL);
    private Map<String,Integer> scale=new LinkedHashMap<>(),scriptSizes=new LinkedHashMap<>(),pullPositions=new LinkedHashMap<>();
    private boolean pullExplicit;
    private boolean dirty;
    private UiPersonalization(SharedPreferences prefs) {
        this.prefs=prefs;
        for(String s:SCALABLE)scale.put(s,2);
        try {String stored=prefs.getString(KEY,""); if(!stored.isEmpty()) {Config c=parse(stored); assign(c);dirty=prefs.getBoolean("backup_needed",false);}}
        catch(Exception ignored){} // old/corrupt preferences use safe defaults; never rewrite other app data
    }
    public static UiPersonalization open(Context c){return new UiPersonalization(c.getSharedPreferences("nocturne_ui_personalization",Context.MODE_PRIVATE));}
    public static List<String> scalableIds(){return SCALABLE;}
    public List<String> playerOrder(){return Collections.unmodifiableList(new ArrayList<>(player));}
    public List<String> pullOrder(){return Collections.unmodifiableList(new ArrayList<>(pull));}
    public Map<String,Integer> pullPositions(){return Collections.unmodifiableMap(new LinkedHashMap<>(pullPositions));}
    public static List<String> allowedPullIds(){return PULL_ALLOWED;}
    public static List<String> defaultPullOrder(){return PULL;}
    public boolean hasCustomizedPullMembership(){return pullExplicit;}
    public void setPullEnabled(String id,boolean enabled){
        if(!PULL_ALLOWED.contains(id))throw new IllegalArgumentException("Invalid pull control");
        Config c=current();if(enabled&&!c.pull.contains(id))c.pull.add(id);else if(!enabled){c.pull.remove(id);c.pullPositions.remove(id);}c.pullExplicit=true;commit(c,true);
    }
    public void applyPullLayout(List<String> order,Map<String,Integer> positions){applyPullLayout(order,positions,false);}
    public void applyPullLayout(List<String> order,Map<String,Integer> positions,boolean explicit){
        Config c=current();c.pull=validatedPull(order);c.pullPositions=validatedPositions(positions,c.pull);
        if(explicit||!new HashSet<>(c.pull).equals(new HashSet<>(pull)))c.pullExplicit=true;
        commit(c,true);
    }
    public void resetPullLayout(){Config c=current();c.pull=new ArrayList<>(PULL);c.pullPositions.clear();c.pullExplicit=false;commit(c,true);}
    public int playerScale(String id){Integer s=scale.get(id);return s==null?2:s;}
    /** Span presets: 1=1x1, 2=2x1, 3=2x2, 4=3x1, 5=1x2, 6=3x2. Existing 1–3 identities preserved. */
    public int scriptSize(String scriptKey){Integer n=scriptSizes.get(scriptKey);return n==null?1:n;}
    public void setScriptSize(String scriptKey,int size){
        if(!validScriptKey(scriptKey)||size<1||size>6)throw new IllegalArgumentException("Invalid script size");
        Config c=current();if(size==1)c.scriptSizes.remove(scriptKey);else c.scriptSizes.put(scriptKey,size);
        if(c.scriptSizes.size()>250)throw new IllegalArgumentException("Too many customized scripts");commit(c,true);
    }
    public Map<String,Integer> scriptSizes(){return Collections.unmodifiableMap(new LinkedHashMap<>(scriptSizes));}
    public void applyScriptSizes(Map<String,Integer> sizes){
        Config c=current();c.scriptSizes=validatedSizes(sizes);commit(c,true);
    }
    public void resetScriptSizes(){Config c=current();c.scriptSizes.clear();commit(c,true);}
    public static boolean validScriptKey(String k){return k!=null&&(Arrays.asList("tb","bmr","snv").contains(k)||k.matches("saved:local:[a-f0-9]{64}")||k.matches("saved:catalogue:[1-9][0-9]{0,9}:[A-Za-z0-9._-]{1,64}"));}
    public boolean needsBackup(){return dirty;}
    public void markExported(){if(!prefs.edit().putBoolean("backup_needed",false).commit())throw new IllegalStateException("Cannot save backup status");dirty=false;}
    /** A layout import/change is transactional; invalid input leaves the existing layout and reminder unchanged. */
    public void setPlayerOrder(List<String> values){Config c=current();c.player=validated(values,PLAYER,true);migrateControls(c);migrateDefaultSpacing(c);commit(c,true);}
    public void setPullOrder(List<String> values){Config c=current();c.pull=validated(values,pull,false);c.pullPositions.clear();commit(c,true);}
    public void setPlayerScale(String id,int size){if(!SCALABLE.contains(id)||size<1||size>3)throw new IllegalArgumentException("Invalid control size");Config c=current();c.scale.put(id,size);commit(c,true);}
    /** Commit the entire editor draft once; leaving without Done cannot partially change the layout. */
    public void applyPlayerLayout(List<String> order,Map<String,Integer> sizes){
        Config c=current();c.player=validated(order,PLAYER,true);
        if(sizes==null||!sizes.keySet().equals(new LinkedHashSet<>(SCALABLE)))throw new IllegalArgumentException("Missing scale settings");
        for(String id:SCALABLE){Integer n=sizes.get(id);if(n==null||n<1||n>3)throw new IllegalArgumentException("Invalid control size");c.scale.put(id,n);}
        migrateControls(c);migrateDefaultSpacing(c);commit(c,true);
    }
    public static List<String> defaultPlayerOrder(){return PLAYER;}
    public void reset(){commit(new Config(),true);}
    public String toJson(){return encode(current());}
    public static void validateJson(String json){parse(json);}
    public void importJson(String json){commit(parse(json),false);}
    private Config current(){Config c=new Config();c.player=new ArrayList<>(player);c.pull=new ArrayList<>(pull);c.scale=new LinkedHashMap<>(scale);c.scriptSizes=new LinkedHashMap<>(scriptSizes);c.pullPositions=new LinkedHashMap<>(pullPositions);c.pullExplicit=pullExplicit;c.controls=new ArrayList<>(controls);c.controlSizes=new LinkedHashMap<>(controlSizes);c.infoOrder=new ArrayList<>(infoOrder);c.infoSizes=new LinkedHashMap<>(infoSizes);return c;}
    private void assign(Config c){player=new ArrayList<>(c.player);pull=new ArrayList<>(c.pull);scale=new LinkedHashMap<>(c.scale);scriptSizes=new LinkedHashMap<>(c.scriptSizes);pullPositions=new LinkedHashMap<>(c.pullPositions);pullExplicit=c.pullExplicit;controls=new ArrayList<>(c.controls);controlSizes=new LinkedHashMap<>(c.controlSizes);infoOrder=new ArrayList<>(c.infoOrder);infoSizes=new LinkedHashMap<>(c.infoSizes); }
    private void commit(Config c,boolean edited){String json=encode(c); if(json.equals(toJson())&&edited)return; if(!prefs.edit().putString(KEY,json).putBoolean("backup_needed",edited).commit())throw new IllegalStateException("Cannot save layout");assign(c);dirty=edited;}
    private static class Config {
        List<String> controls=new ArrayList<>(DEFAULT_CONTROLS);Map<String,Integer> controlSizes=new LinkedHashMap<>();List<String> infoOrder=new ArrayList<>(defaultInfoOrder());Map<String,Integer> infoSizes=new LinkedHashMap<>();
        List<String> player=new ArrayList<>(PLAYER),pull=new ArrayList<>(PULL);
        Map<String,Integer> scale=new LinkedHashMap<>(),scriptSizes=new LinkedHashMap<>(),pullPositions=new LinkedHashMap<>();boolean pullExplicit;
        Config(){for(String id:SCALABLE)scale.put(id,2);}
    }
    private static List<String> validated(List<String> xs,List<String> defaults,boolean fixed){
        if(xs==null||xs.size()!=defaults.size()||!new HashSet<>(xs).equals(new HashSet<>(defaults)))throw new IllegalArgumentException("Layout must include each control exactly once");
        if(fixed&&(!"hero".equals(xs.get(0))||!"remove".equals(xs.get(xs.size()-1))))throw new IllegalArgumentException("Character header and remove action remain at safe edges");
        return new ArrayList<>(xs);
    }
    private static List<String> validatedPull(List<String> ids){
        if(ids==null||ids.size()>PULL_ALLOWED.size()||new HashSet<>(ids).size()!=ids.size()||!PULL_ALLOWED.containsAll(ids))throw new IllegalArgumentException("Invalid pull controls");
        return new ArrayList<>(ids);
    }
    private static Map<String,Integer> validatedPositions(Map<String,Integer> positions,List<String> ids){
        if(positions==null||positions.size()>PULL_ALLOWED.size()||!ids.containsAll(positions.keySet()))throw new IllegalArgumentException("Invalid pull positions");
        Map<String,Integer> next=new LinkedHashMap<>();
        for(Map.Entry<String,Integer> e:positions.entrySet()){Integer n=e.getValue();if(n==null||n<0||n>4003)throw new IllegalArgumentException("Invalid pull position");next.put(e.getKey(),n);}return next;
    }
    private static Map<String,Integer> validatedSizes(Map<String,Integer> values){
        if(values==null||values.size()>250)throw new IllegalArgumentException("Invalid script sizes");
        Map<String,Integer> next=new LinkedHashMap<>();
        for(Map.Entry<String,Integer> e:values.entrySet()){String k=e.getKey();Integer n=e.getValue();if(!validScriptKey(k)||n==null||n<1||n>6)throw new IllegalArgumentException("Invalid script size");if(n>1)next.put(k,n);}return next;
    }
    private static List<String> strings(JSONArray a)throws JSONException{
        List<String> out=new ArrayList<>();for(int i=0;i<a.length();i++){Object value=a.get(i);if(!(value instanceof String))throw new JSONException("Invalid control ID");out.add((String)value);}return out;
    }
    private static Config parse(String src){
        if(src==null||src.length()>32768)throw new IllegalArgumentException("Invalid layout file");
        try{
            // Bound parser nesting independently of size: a malformed imported file must not overflow its stack.
            int depth=0;boolean inString=false,escape=false;for(int i=0;i<src.length();i++){char ch=src.charAt(i);if(inString){if(escape)escape=false;else if(ch=='\\')escape=true;else if(ch=='"')inString=false;}else if(ch=='"')inString=true;else if(ch=='{'||ch=='['){if(++depth>4)throw new JSONException("Layout is too deeply nested");}else if(ch=='}'||ch==']')depth--;}
            JSONTokener t=new JSONTokener(src);Object raw=t.nextValue();if(!(raw instanceof JSONObject)||t.nextClean()!=0)throw new JSONException("Invalid layout file");
            JSONObject o=(JSONObject)raw;
            if(!FORMAT.equals(o.get("format"))||!(o.get("version") instanceof Integer))throw new JSONException("Unsupported layout format");
            int version=o.getInt("version");if((version<1||version>7)||o.length()!=(version==1?5:version==2?6:version==3?8:version<7?10:12))throw new JSONException("Unsupported layout format");
            Config c=new Config();c.player=validated(strings(o.getJSONArray("playerOrder")),PLAYER,true);c.pull=version<3?validated(strings(o.getJSONArray("pullOrder")),PULL,false):validatedPull(strings(o.getJSONArray("pullOrder")));
            JSONObject sizes=o.getJSONObject("playerScale");if(sizes.length()!=SCALABLE.size())throw new JSONException("Missing scale settings");
            for(String s:SCALABLE){Object v=sizes.get(s);if(!(v instanceof Integer)||((Integer)v)<1||((Integer)v)>3)throw new JSONException("Invalid control size");c.scale.put(s,(Integer)v);}
            if(version>=2){JSONObject scripts=o.getJSONObject("scriptSizes");if(scripts.length()>250)throw new JSONException("Too many customized scripts");
                Iterator<String> keys=scripts.keys();while(keys.hasNext()){String key=keys.next();Object v=scripts.get(key);if(!validScriptKey(key)||!(v instanceof Integer)||((Integer)v)<1||((Integer)v)>6)throw new JSONException("Invalid script size");if(((Integer)v)>1)c.scriptSizes.put(key,(Integer)v);}}
            if(version>=3){
                JSONObject anchors=o.getJSONObject("pullPositions");
                if(!(o.get("pullExplicit") instanceof Boolean))throw new JSONException("Invalid pull membership");
                c.pullExplicit=o.getBoolean("pullExplicit");
                if(!c.pullExplicit&&!new HashSet<>(c.pull).equals(new HashSet<>(PULL)))throw new JSONException("Invalid default pull membership");
                Map<String,Integer> p=new LinkedHashMap<>();Iterator<String> keys=anchors.keys();
                while(keys.hasNext()){String k=keys.next();Object n=anchors.get(k);if(!(n instanceof Integer))throw new JSONException("Invalid pull position");if(version<4&&((Integer)n)>1000)throw new JSONException("Invalid legacy pull position");p.put(k,(Integer)n);}
                c.pullPositions=validatedPositions(p,c.pull);
            }
            if(version>=4){c.controls=version>=5?validatedControlOrder(strings(o.getJSONArray("controlOrder"))):validated(strings(o.getJSONArray("controlOrder")),CONTROLS,false);JSONObject individual=o.getJSONObject("controlSizes");Map<String,Integer> spans=new LinkedHashMap<>();Iterator<String> keys=individual.keys();while(keys.hasNext()){String key=keys.next();Object value=individual.get(key);if(!(value instanceof Integer))throw new JSONException("Invalid individual span");spans.put(key,(Integer)value);}c.controlSizes=validatedControlSizes(spans);}else migrateControls(c);
            if(version<6)migrateDefaultSpacing(c);
            if(version>=7){c.infoOrder=validatedInfoOrder(strings(o.getJSONArray("infoOrder")));JSONObject rawInfo=o.getJSONObject("infoSizes");Map<String,Integer> info=new LinkedHashMap<>();Iterator<String> ids=rawInfo.keys();while(ids.hasNext()){String k=ids.next();Object n=rawInfo.get(k);if(!(n instanceof Integer))throw new JSONException("Invalid information size");info.put(k,(Integer)n);}c.infoSizes=validatedInfoSizes(info);if(!infoLayoutFits(c.infoOrder,c.infoSizes))throw new JSONException("Information actions need at most three rows");}
            return c;
        }catch(Exception e){throw new IllegalArgumentException("Invalid Nocturne UI layout",e);}
    }
    private static String encode(Config c){try{JSONObject o=new JSONObject();o.put("format",FORMAT);o.put("version",7);o.put("playerOrder",new JSONArray(c.player));o.put("pullOrder",new JSONArray(c.pull));JSONObject s=new JSONObject();for(String id:SCALABLE)s.put(id,c.scale.get(id));o.put("playerScale",s);JSONObject scripts=new JSONObject();ArrayList<String> keys=new ArrayList<>(c.scriptSizes.keySet());Collections.sort(keys);for(String key:keys)scripts.put(key,c.scriptSizes.get(key));o.put("scriptSizes",scripts);JSONObject positions=new JSONObject();for(String id:PULL_ALLOWED)if(c.pullPositions.containsKey(id))positions.put(id,c.pullPositions.get(id));o.put("pullPositions",positions);o.put("pullExplicit",c.pullExplicit);o.put("controlOrder",new JSONArray(c.controls));JSONObject cs=new JSONObject();for(String id:CONTROLS)if(c.controlSizes.containsKey(id))cs.put(id,c.controlSizes.get(id));o.put("controlSizes",cs);o.put("infoOrder",new JSONArray(c.infoOrder));JSONObject is=new JSONObject();for(String id:defaultInfoOrder())if(c.infoSizes.containsKey(id))is.put(id,c.infoSizes.get(id));o.put("infoSizes",is);return o.toString();}catch(JSONException e){throw new AssertionError(e);}}
}
