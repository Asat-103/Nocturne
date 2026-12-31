package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** Portable appearance/layout document, strictly excludes private game material.
 * Decode validates and migrates before applying; apply rolls back on failure. */
internal object AppearanceBackup {
    const val FORMAT="nocturne-appearance-layout"
    const val MAX_BYTES=131072
    @JvmField val STR=arrayOf("theme","accent","cornerStyle","secondaryFont","bodyFont","pdfTheme","pdfStyle","pdfOutput","surfaceTexture","backgroundPalette","coverLook")
    @JvmField val BOOL=arrayOf("haptics","reduceMotion","showSeats","showNames","showFirst","showOther","showDeadNight","grayscaleIcons","expressiveLogo","scriptLogoShimmer","skullArtwork","townsEnabled","splitExpanded","hideOfficialTb","hideOfficialBmr","hideOfficialSnv","privacyProtection","verticalInfoTokens","infoLayoutChosen","homebrewDiscovery")
    @JvmField val NUM=arrayOf("uiScale","pickerView","exploreView","exploreSort","reminderGridSize","textureIntensity","velvetIntensity","parchmentIntensity","calfskinIntensity")
    @JvmField val ARR=arrayOf("homeTabOrder","hiddenHomeTabs","quickTools","scriptOrder","hiddenScripts")

    @JvmStatic fun strictObject(source:String?,maxChars:Int):JSONObject {
        if(source==null||source.length>maxChars)throw IllegalArgumentException("Invalid backup file")
        var depth=0;var quoted=false;var escape=false
        for(c in source){
            if(quoted){if(escape)escape=false else if(c=='\\')escape=true else if(c=='"')quoted=false}
            else if(c=='"')quoted=true
            else if(c=='{'||c=='['){if(++depth>32)throw IllegalArgumentException("Backup nesting exceeds limit")}
            else if(c=='}'||c==']'){if(--depth<0)throw IllegalArgumentException("Invalid backup file")}
        }
        try{
            val t=JSONTokener(source);val o=t.nextValue()
            if(o !is JSONObject||t.nextClean().code!=0)throw JSONException("Trailing content")
            return o
        }catch(e:JSONException){throw IllegalArgumentException("Invalid backup JSON",e)}
    }
    @JvmStatic fun scriptKey(s:String?)=UiPersonalization.validScriptKey(s)
    @JvmStatic fun preferences(data:GrimoireData):JSONObject {
        val input=data.fullJson();val o=JSONObject()
        try{
            for(k in STR)o.put(k,input.opt(k))
            for(k in BOOL)o.put(k,input.opt(k))
            for(k in NUM)o.put(k,input.opt(k))
            for(k in ARR){
                val a=input.optJSONArray(k);val safe=JSONArray()
                if(a!=null)for(i in 0 until a.length()){
                    val v=a.optString(i)
                    if((k!="scriptOrder"&&k!="hiddenScripts")||scriptKey(v))safe.put(v)
                }
                o.put(k,safe)
            }
            return o
        }catch(e:JSONException){throw IllegalStateException(e)}
    }
    @JvmStatic fun encode(data:GrimoireData,layout:UiPersonalization):String=try{
        JSONObject().put("format",FORMAT).put("version",1).put("appearance",preferences(data)).put("uiLayout",JSONObject(layout.toJson())).toString()
    }catch(e:JSONException){throw IllegalStateException(e)}

    class Decoded(@JvmField val prefs:JSONObject?,@JvmField val layout:String)
    @JvmStatic fun decode(source:String?):Decoded {
        val root=strictObject(source,MAX_BYTES)
        if(root.optString("format")=="nocturne-ui-layout"){
            UiPersonalization.validateJson(root.toString());return Decoded(null,root.toString())
        }
        if(root.optString("format")!=FORMAT||root.opt("version") !is Int||root.optInt("version")!=1||root.length()!=4)
            throw IllegalArgumentException("Unsupported appearance backup")
        val p=root.optJSONObject("appearance")?:throw IllegalArgumentException("Invalid appearance backup")
        val l=root.optJSONObject("uiLayout")?:throw IllegalArgumentException("Invalid appearance backup")
        UiPersonalization.validateJson(l.toString())
        try{
            if(!p.has("surfaceTexture")&&!p.has("textureIntensity")){
                p.put("surfaceTexture",AppearanceDesign.DEFAULT_TEXTURE);p.put("textureIntensity",AppearanceDesign.DEFAULT_INTENSITY)
            }
            if(!p.has("pdfOutput"))p.put("pdfOutput","digital")
            if(!p.has("backgroundPalette"))p.put("backgroundPalette",AppearanceDesign.DEFAULT_BACKGROUND)
            if(p.opt("surfaceTexture") is String&&AppearanceDesign.textureValid(p.optString("surfaceTexture")))
                p.put("surfaceTexture",AppearanceDesign.texture(p.optString("surfaceTexture")))
            if(!p.has("coverLook"))p.put("coverLook",GrimCoverArtwork.DEFAULT)
            if(!p.has("privacyProtection"))p.put("privacyProtection",false)
            if(!p.has("infoLayoutChosen"))p.put("infoLayoutChosen",p.has("verticalInfoTokens"))
            if(!p.has("verticalInfoTokens"))p.put("verticalInfoTokens",true)
            if(!p.has("homebrewDiscovery"))p.put("homebrewDiscovery",false)
            if(!p.has("scriptLogoShimmer"))p.put("scriptLogoShimmer",true)
            if(!p.has("velvetIntensity")&&!p.has("parchmentIntensity")&&!p.has("calfskinIntensity")){
                val type=p.optString("surfaceTexture");val n=p.optInt("textureIntensity",50)
                p.put("velvetIntensity",if(type=="grain")n else 50)
                p.put("parchmentIntensity",if(type=="paper")n else 30)
                p.put("calfskinIntensity",if(type=="leather")n else 30)
            }
        }catch(e:JSONException){throw IllegalArgumentException("Invalid appearance backup",e)}
        try{
            p.put("secondaryFont",GrimoireData.migrateFont(p.optString("secondaryFont")))
            p.put("bodyFont",GrimoireData.migrateFont(p.optString("bodyFont")))
        }catch(e:JSONException){throw IllegalArgumentException("Invalid font preference",e)}
        validatePrefs(p);return Decoded(p,l.toString())
    }
    private fun checkValid(b:Boolean){if(!b)throw IllegalArgumentException("Invalid appearance setting")}
    private fun choice(p:JSONObject,k:String,vararg values:String){checkValid(p.opt(k) is String&&values.contains(p.optString(k)))}
    private fun number(p:JSONObject,k:String,a:Int,b:Int){checkValid(p.opt(k) is Int&&p.optInt(k) in a..b)}
    private fun list(p:JSONObject,k:String,max:Int,valid:(String)->Boolean):List<String>{
        val a=p.optJSONArray(k)?:throw IllegalArgumentException("Invalid appearance setting")
        checkValid(a.length()<=max);val out=ArrayList<String>()
        for(i in 0 until a.length()){
            checkValid(a.opt(i) is String);val x=a.optString(i)
            checkValid(valid(x)&&!out.contains(x));out.add(x)
        }
        return out
    }
    @JvmStatic fun validatePrefs(p:JSONObject){
        checkValid(p.length()==STR.size+BOOL.size+NUM.size+ARR.size)
        choice(p,"theme","light","dark","midnight")
        choice(p,"accent",*AppearanceDesign.ACCENTS)
        checkValid(p.opt("coverLook") is String&&GrimCoverArtwork.valid(p.optString("coverLook")))
        choice(p,"surfaceTexture",*AppearanceDesign.TEXTURES)
        choice(p,"backgroundPalette",*AppearanceDesign.BACKGROUNDS)
        for(k in arrayOf("textureIntensity","velvetIntensity","parchmentIntensity","calfskinIntensity"))number(p,k,0,100)
        choice(p,"cornerStyle",*CornerStyles.KEYS);choice(p,"secondaryFont","Metamorphous","Vinque","Literata")
        choice(p,"bodyFont",*AppearanceDesign.BODY_FONTS);choice(p,"pdfTheme","light","dark","amoled")
        choice(p,"pdfStyle","simple","fancy");choice(p,"pdfOutput",*PdfExportOptions.OUTPUTS)
        for(k in BOOL)checkValid(p.opt(k) is Boolean)
        number(p,"uiScale",80,140);number(p,"pickerView",0,3);number(p,"exploreView",0,2);number(p,"exploreSort",0,3);number(p,"reminderGridSize",0,2)
        val tabs=list(p,"homeTabOrder",6){it in listOf("8","1","2","5","6","7")}
        checkValid(tabs.containsAll(listOf("1","2","5","6","7"))&&(tabs.size==5||tabs.size==6&&tabs.contains("8")))
        list(p,"hiddenHomeTabs",4){it in listOf("1","2","6","7")}
        val quick=list(p,"quickTools",5){it in listOf("Show","Add","Notes","Script","Undo","Cover","Night","More")}
        checkValid(quick==GrimoireData.normalizeQuickTools(quick))
        list(p,"scriptOrder",500,::scriptKey);list(p,"hiddenScripts",500,::scriptKey)
    }
    @JvmStatic fun apply(h:MainActivity,d:Decoded){
        val prior=preferences(h.data);val layoutPrior=h.uiPersonalization.toJson()
        try{
            d.prefs?.let{
                if(h.townsUi!=null&&h.townsUi.linked()&&(!it.optBoolean("townsEnabled")||GrimoireData.strings(it.optJSONArray("hiddenHomeTabs")).contains("5")))
                    throw IllegalStateException("End the town game before hiding Towns")
                assign(h.data,it)
            }
            h.uiPersonalization.importJson(d.layout)
            if(!h.data.save())throw IllegalStateException("Storage unavailable")
            h.applyPrivacyProtection()
        }catch(e:RuntimeException){
            assign(h.data,prior)
            try{h.uiPersonalization.importJson(layoutPrior);h.data.save()}catch(_:Exception){}
            throw e
        }
    }
    private fun assign(d:GrimoireData,p:JSONObject){
        d.theme=p.optString("theme");d.accent=p.optString("accent")
        d.backgroundPalette=AppearanceDesign.background(p.optString("backgroundPalette",AppearanceDesign.DEFAULT_BACKGROUND))
        d.surfaceTexture=AppearanceDesign.texture(p.optString("surfaceTexture"));d.loadMaterialIntensities(p)
        d.privacyProtection=p.optBoolean("privacyProtection",false);d.verticalInfoTokens=p.optBoolean("verticalInfoTokens",true)
        d.infoLayoutChosen=p.optBoolean("infoLayoutChosen",false);d.homebrewDiscovery=p.optBoolean("homebrewDiscovery",false)
        d.cornerStyle=p.optString("cornerStyle");d.secondaryFont=p.optString("secondaryFont");d.bodyFont=p.optString("bodyFont")
        d.pdfTheme=p.optString("pdfTheme");d.pdfStyle=p.optString("pdfStyle");d.pdfOutput=p.optString("pdfOutput","digital")
        d.haptics=p.optBoolean("haptics");d.reduceMotion=p.optBoolean("reduceMotion")
        d.coverLook=GrimCoverArtwork.normalized(p.optString("coverLook",GrimCoverArtwork.DEFAULT))
        d.showSeats=p.optBoolean("showSeats");d.showNames=p.optBoolean("showNames");d.showFirst=p.optBoolean("showFirst");d.showOther=p.optBoolean("showOther")
        d.showDeadNight=p.optBoolean("showDeadNight");d.grayscaleIcons=p.optBoolean("grayscaleIcons")
        d.expressiveLogo=p.optBoolean("expressiveLogo");d.scriptLogoShimmer=p.optBoolean("scriptLogoShimmer",true);d.skullArtwork=p.optBoolean("skullArtwork")
        d.townsEnabled=p.optBoolean("townsEnabled");d.splitExpanded=p.optBoolean("splitExpanded")
        d.hideOfficialTb=p.optBoolean("hideOfficialTb");d.hideOfficialBmr=p.optBoolean("hideOfficialBmr");d.hideOfficialSnv=p.optBoolean("hideOfficialSnv")
        d.uiScale=GrimoireData.normalizedUiScale(p.optInt("uiScale"));d.pickerView=p.optInt("pickerView");d.exploreView=p.optInt("exploreView")
        d.exploreSort=p.optInt("exploreSort");d.reminderGridSize=p.optInt("reminderGridSize")
        d.homeTabOrder=GrimoireData.normalizeHomeTabs(GrimoireData.strings(p.optJSONArray("homeTabOrder")))
        d.hiddenHomeTabs=GrimoireData.strings(p.optJSONArray("hiddenHomeTabs"));d.quickTools=GrimoireData.strings(p.optJSONArray("quickTools"))
        d.scriptOrder=GrimoireData.strings(p.optJSONArray("scriptOrder"));d.hiddenScripts=GrimoireData.strings(p.optJSONArray("hiddenScripts"))
    }
}
