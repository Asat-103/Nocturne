package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Version-one persisted preferences, distinct from the active game.
 * Immutable user settings plus detached mutable JSON collections captured by value.
 * The Java facade keeps its exposed fields while read/write/migration live here.
 */
class PreferencesSnapshot private constructor(
    val layout: Layout,
    val appearance: Appearance,
    val navigation: Navigation,
    val exports: Exports,
    val collections: Collections
) {
    data class Layout(
        val pickerView: Int,
        val splitExpanded: Boolean,
        val scriptOrder: List<String>,
        val hiddenScripts: List<String>,
        val quickTools: List<String>,
        val arrangeMode: String,
        val showSeats: Boolean,
        val showDeadNight: Boolean,
        val showNames: Boolean,
        val showFirst: Boolean,
        val showOther: Boolean,
        val verticalInfoTokens: Boolean,
        val infoLayoutChosen: Boolean,
        val reminderGridSize: Int
    )

    data class Appearance(
        val haptics: Boolean,
        val reduceMotion: Boolean,
        val coverLook: String,
        val theme: String,
        val accent: String,
        val backgroundPalette: String,
        val surfaceTexture: String,
        val textureIntensity: Int,
        val velvetIntensity: Int,
        val parchmentIntensity: Int,
        val calfskinIntensity: Int,
        val cornerStyle: String,
        val uiScale: Int,
        val secondaryFont: String,
        val bodyFont: String,
        val expressiveLogo: Boolean,
        val scriptLogoShimmer: Boolean,
        val skullArtwork: Boolean,
        val grayscaleIcons: Boolean
    )

    data class Navigation(
        val homebrewDiscovery: Boolean,
        val exploreView: Int,
        val exploreSort: Int,
        val townsEnabled: Boolean,
        val homeTabOrder: List<String>,
        val hiddenHomeTabs: List<String>,
        val hideOfficialTb: Boolean,
        val hideOfficialBmr: Boolean,
        val hideOfficialSnv: Boolean
    )

    data class Exports(
        val privacyProtection: Boolean,
        val pdfTheme: String,
        val pdfStyle: String,
        val pdfOutput: String
    )

    data class Collections(
        val library: JSONArray,
        val archives: JSONArray,
        val customInfo: JSONArray,
        val customReminders: JSONArray,
        val infoTokenOrder:List<String>
    )

    fun writeInto(o: JSONObject): JSONObject {
        GrimoireData.put(o,"version",1)
        GrimoireData.put(o,"pickerView",layout.pickerView)
        GrimoireData.put(o,"splitExpanded",layout.splitExpanded)
        GrimoireData.put(o,"scriptOrder",array(layout.scriptOrder))
        GrimoireData.put(o,"hiddenScripts",array(layout.hiddenScripts))
        GrimoireData.put(o,"quickTools",array(layout.quickTools))
        GrimoireData.put(o,"library",copy(collections.library))
        GrimoireData.put(o,"archives",copy(collections.archives))
        GrimoireData.put(o,"customInfo",copy(collections.customInfo))
        GrimoireData.put(o,"customReminders",copy(collections.customReminders))
        if(collections.infoTokenOrder.isNotEmpty())GrimoireData.put(o,"infoTokenOrder",array(collections.infoTokenOrder))
        GrimoireData.put(o,"arrangeMode",layout.arrangeMode)
        GrimoireData.put(o,"haptics",appearance.haptics)
        GrimoireData.put(o,"reduceMotion",appearance.reduceMotion)
        GrimoireData.put(o,"coverLook",appearance.coverLook)
        GrimoireData.put(o,"showSeats",layout.showSeats)
        GrimoireData.put(o,"showDeadNight",layout.showDeadNight)
        GrimoireData.put(o,"showNames",layout.showNames)
        GrimoireData.put(o,"showFirst",layout.showFirst)
        GrimoireData.put(o,"showOther",layout.showOther)
        GrimoireData.put(o,"theme",appearance.theme)
        GrimoireData.put(o,"accent",appearance.accent)
        GrimoireData.put(o,"backgroundPalette",appearance.backgroundPalette)
        GrimoireData.put(o,"surfaceTexture",appearance.surfaceTexture)
        GrimoireData.put(o,"textureIntensity",appearance.textureIntensity)
        GrimoireData.put(o,"velvetIntensity",appearance.velvetIntensity)
        GrimoireData.put(o,"parchmentIntensity",appearance.parchmentIntensity)
        GrimoireData.put(o,"calfskinIntensity",appearance.calfskinIntensity)
        GrimoireData.put(o,"privacyProtection",exports.privacyProtection)
        GrimoireData.put(o,"verticalInfoTokens",layout.verticalInfoTokens)
        GrimoireData.put(o,"infoLayoutChosen",layout.infoLayoutChosen)
        GrimoireData.put(o,"homebrewDiscovery",navigation.homebrewDiscovery)
        GrimoireData.put(o,"pdfTheme",exports.pdfTheme)
        GrimoireData.put(o,"pdfStyle",exports.pdfStyle)
        GrimoireData.put(o,"pdfOutput",exports.pdfOutput)
        GrimoireData.put(o,"cornerStyle",appearance.cornerStyle)
        GrimoireData.put(o,"uiScale",appearance.uiScale)
        GrimoireData.put(o,"exploreView",navigation.exploreView)
        GrimoireData.put(o,"exploreSort",navigation.exploreSort)
        GrimoireData.put(o,"townsEnabled",navigation.townsEnabled)
        GrimoireData.put(o,"homeTabOrder",array(navigation.homeTabOrder))
        GrimoireData.put(o,"homeTabOrderV2",true)
        GrimoireData.put(o,"hiddenHomeTabs",array(navigation.hiddenHomeTabs))
        GrimoireData.put(o,"wikiDefaultMigrated",true)
        GrimoireData.put(o,"secondaryFont",appearance.secondaryFont)
        GrimoireData.put(o,"bodyFont",appearance.bodyFont)
        GrimoireData.put(o,"expressiveLogo",appearance.expressiveLogo)
        GrimoireData.put(o,"scriptLogoShimmer",appearance.scriptLogoShimmer)
        GrimoireData.put(o,"skullArtwork",appearance.skullArtwork)
        GrimoireData.put(o,"grayscaleIcons",appearance.grayscaleIcons)
        GrimoireData.put(o,"reminderGridSize",layout.reminderGridSize)
        GrimoireData.put(o,"hideOfficialTb",navigation.hideOfficialTb)
        GrimoireData.put(o,"hideOfficialBmr",navigation.hideOfficialBmr)
        GrimoireData.put(o,"hideOfficialSnv",navigation.hideOfficialSnv)
        return o
    }

    fun restoreInto(d: GrimoireData) {
        d.pickerView = layout.pickerView
        d.splitExpanded = layout.splitExpanded
        d.scriptOrder = layout.scriptOrder.toMutableList()
        d.hiddenScripts = layout.hiddenScripts.toMutableList()
        d.quickTools = layout.quickTools.toMutableList()
        d.arrangeMode = layout.arrangeMode
        d.showSeats = layout.showSeats
        d.showDeadNight = layout.showDeadNight
        d.showNames = layout.showNames
        d.showFirst = layout.showFirst
        d.showOther = layout.showOther
        d.verticalInfoTokens = layout.verticalInfoTokens
        d.infoLayoutChosen = layout.infoLayoutChosen
        d.reminderGridSize = layout.reminderGridSize
        d.haptics = appearance.haptics
        d.reduceMotion = appearance.reduceMotion
        d.coverLook = appearance.coverLook
        d.theme = appearance.theme
        d.accent = appearance.accent
        d.backgroundPalette = appearance.backgroundPalette
        d.surfaceTexture = appearance.surfaceTexture
        d.textureIntensity = appearance.textureIntensity
        d.velvetIntensity = appearance.velvetIntensity
        d.parchmentIntensity = appearance.parchmentIntensity
        d.calfskinIntensity = appearance.calfskinIntensity
        d.cornerStyle = appearance.cornerStyle
        d.uiScale = appearance.uiScale
        d.secondaryFont = appearance.secondaryFont
        d.bodyFont = appearance.bodyFont
        d.expressiveLogo = appearance.expressiveLogo
        d.scriptLogoShimmer = appearance.scriptLogoShimmer
        d.skullArtwork = appearance.skullArtwork
        d.grayscaleIcons = appearance.grayscaleIcons
        d.homebrewDiscovery = navigation.homebrewDiscovery
        d.exploreView = navigation.exploreView
        d.exploreSort = navigation.exploreSort
        d.townsEnabled = navigation.townsEnabled
        d.homeTabOrder = navigation.homeTabOrder.toMutableList()
        d.hiddenHomeTabs = navigation.hiddenHomeTabs.toMutableList()
        d.hideOfficialTb = navigation.hideOfficialTb
        d.hideOfficialBmr = navigation.hideOfficialBmr
        d.hideOfficialSnv = navigation.hideOfficialSnv
        d.privacyProtection = exports.privacyProtection
        d.pdfTheme = exports.pdfTheme
        d.pdfStyle = exports.pdfStyle
        d.pdfOutput = exports.pdfOutput
        d.library = copy(collections.library)
        d.archives = copy(collections.archives)
        d.customInfo = copy(collections.customInfo)
        d.customReminders = copy(collections.customReminders)
        d.infoTokenOrder=collections.infoTokenOrder.toMutableList()
    }

    companion object {
        private fun copy(a: JSONArray?): JSONArray = if(a==null) JSONArray() else GrimoireData.cloneArray(a)
        private fun array(a: List<String>) = JSONArray(a)
        private fun strings(a: JSONArray?) = GrimoireData.strings(a).toList()
        private fun choose(value:String, fallback:String, vararg others:String):String =
            if(value==fallback || value in others) value else fallback
        private fun normalizeTheme(theme:String) = when(theme) {
            "dim" -> "midnight"
            "light","dark","midnight" -> theme
            else -> "dark"
        }
        @JvmStatic fun normalizedUiScale(n:Int):Int = Math.round(n/10f).times(10).coerceIn(80,140)
        @JvmStatic fun migrateFont(font:String?):String? = if(font=="Goudy") "Literata" else font
        @JvmStatic fun normalizeHomeTabs(input:List<String>?):MutableList<String> {
            return HomeNavigationPolicy.anchored(input)
        }
        @JvmStatic fun migrateHomeTabs(o:JSONObject):MutableList<String> {
            val old=strings(o.optJSONArray("homeTabOrder"))
            val hidden=strings(o.optJSONArray("hiddenHomeTabs"))
            val priorDefault=old==listOf("8","1","2","5","6","7") || old==listOf("1","2","5","6","7")
            val untouchedVisibility=o.optBoolean("townsEnabled",true) &&
                (hidden==listOf("7") || hidden.isEmpty() && !o.optBoolean("wikiDefaultMigrated",false))
            return normalizeHomeTabs(if(!o.optBoolean("homeTabOrderV2",false) && priorDefault && untouchedVisibility) emptyList() else old)
        }
        @JvmStatic fun normalizeTools(raw:List<String>?):MutableList<String> =
            ((raw ?: emptyList()).map { if(it=="Info") "Show" else it }
                .filter { it in listOf("Show","Add","Notes","Script","Undo","Cover","Night") }
                .distinct().take(4) + "More").toMutableList()

        @JvmStatic fun capture(d: GrimoireData) = PreferencesSnapshot(
            Layout(
                pickerView=d.pickerView,
                splitExpanded=d.splitExpanded,
                scriptOrder=d.scriptOrder.toList(),
                hiddenScripts=d.hiddenScripts.toList(),
                quickTools=d.quickTools.toList(),
                arrangeMode=d.arrangeMode,
                showSeats=d.showSeats,
                showDeadNight=d.showDeadNight,
                showNames=d.showNames,
                showFirst=d.showFirst,
                showOther=d.showOther,
                verticalInfoTokens=d.verticalInfoTokens,
                infoLayoutChosen=d.infoLayoutChosen,
                reminderGridSize=d.reminderGridSize
            ),
            Appearance(
                haptics=d.haptics,
                reduceMotion=d.reduceMotion,
                coverLook=d.coverLook,
                theme=d.theme,
                accent=d.accent,
                backgroundPalette=d.backgroundPalette,
                surfaceTexture=d.surfaceTexture,
                textureIntensity=d.textureIntensity,
                velvetIntensity=d.velvetIntensity,
                parchmentIntensity=d.parchmentIntensity,
                calfskinIntensity=d.calfskinIntensity,
                cornerStyle=d.cornerStyle,
                uiScale=d.uiScale,
                secondaryFont=d.secondaryFont,
                bodyFont=d.bodyFont,
                expressiveLogo=d.expressiveLogo,
                scriptLogoShimmer=d.scriptLogoShimmer,
                skullArtwork=d.skullArtwork,
                grayscaleIcons=d.grayscaleIcons
            ),
            Navigation(
                homebrewDiscovery=d.homebrewDiscovery,
                exploreView=d.exploreView,
                exploreSort=d.exploreSort,
                townsEnabled=d.townsEnabled,
                homeTabOrder=d.homeTabOrder.toList(),
                hiddenHomeTabs=d.hiddenHomeTabs.toList(),
                hideOfficialTb=d.hideOfficialTb,
                hideOfficialBmr=d.hideOfficialBmr,
                hideOfficialSnv=d.hideOfficialSnv
            ),
            Exports(
                privacyProtection=d.privacyProtection,
                pdfTheme=d.pdfTheme,
                pdfStyle=d.pdfStyle,
                pdfOutput=d.pdfOutput
            ),
            Collections(
                library=copy(d.library),
                archives=copy(d.archives),
                customInfo=copy(d.customInfo),
                customReminders=copy(d.customReminders),
                infoTokenOrder=d.infoTokenOrder.toList()
            ),
        )

        @JvmStatic fun read(o:JSONObject, previousTools:List<String>) : PreferencesSnapshot {
            val material=MaterialSettings.read(o)
            return PreferencesSnapshot(
                Layout(
                    pickerView=o.optInt("pickerView",0).coerceIn(0,3),
                    splitExpanded=o.optBoolean("splitExpanded",true),
                    scriptOrder=strings(o.optJSONArray("scriptOrder")),
                    hiddenScripts=strings(o.optJSONArray("hiddenScripts")),
                    quickTools=normalizeTools(if(o.has("quickTools")) strings(o.optJSONArray("quickTools")) else previousTools),
                    arrangeMode=o.optString("arrangeMode","circle"),
                    showSeats=o.optBoolean("showSeats",false),
                    showDeadNight=o.optBoolean("showDeadNight",true),
                    showNames=o.optBoolean("showNames",true),
                    showFirst=o.optBoolean("showFirst",true),
                    showOther=o.optBoolean("showOther",true),
                    verticalInfoTokens=if(o.optBoolean("infoLayoutChosen",false)) o.optBoolean("verticalInfoTokens",true) else true,
                    infoLayoutChosen=o.optBoolean("infoLayoutChosen",false),
                    reminderGridSize=o.optInt("reminderGridSize",1).coerceIn(0,2)
                ),
                Appearance(
                    haptics=o.optBoolean("haptics",true),
                    reduceMotion=o.optBoolean("reduceMotion",false),
                    coverLook=GrimCoverArtwork.normalized(o.optString("coverLook",GrimCoverArtwork.DEFAULT)),
                    theme=normalizeTheme(o.optString("theme","dark")),
                    accent=o.optString("accent","gold").takeIf(AppearanceDesign::accentValid) ?: "gold",
                    backgroundPalette=AppearanceDesign.background(o.optString("backgroundPalette",AppearanceDesign.DEFAULT_BACKGROUND)),
                    surfaceTexture=material.type,
                    textureIntensity=material.current,
                    velvetIntensity=material.velvet,
                    parchmentIntensity=material.parchment,
                    calfskinIntensity=material.calfskin,
                    cornerStyle=CornerStyles.normalized(o.optString("cornerStyle","rounded")),
                    uiScale=normalizedUiScale(o.optInt("uiScale",100)),
                    secondaryFont=migrateFont(o.optString("secondaryFont","Metamorphous"))!!,
                    bodyFont=migrateFont(o.optString("bodyFont","Lora"))?.takeIf { it in AppearanceDesign.VALID_BODY_FONTS } ?: "Lora",
                    expressiveLogo=o.optBoolean("expressiveLogo",true),
                    scriptLogoShimmer=o.optBoolean("scriptLogoShimmer",true),
                    skullArtwork=o.optBoolean("skullArtwork",true),
                    grayscaleIcons=o.optBoolean("grayscaleIcons",false)
                ),
                Navigation(
                    homebrewDiscovery=o.optBoolean("homebrewDiscovery",false),
                    exploreView=o.optInt("exploreView",0).coerceIn(0,2),
                    exploreSort=o.optInt("exploreSort",0).coerceIn(0,3),
                    townsEnabled=o.optBoolean("townsEnabled",true),
                    homeTabOrder=migrateHomeTabs(o),
                    hiddenHomeTabs=strings(o.optJSONArray("hiddenHomeTabs")).filter { it in listOf("1","2","6","7") }.distinct(),
                    hideOfficialTb=o.optBoolean("hideOfficialTb",false),
                    hideOfficialBmr=o.optBoolean("hideOfficialBmr",false),
                    hideOfficialSnv=o.optBoolean("hideOfficialSnv",false)
                ),
                Exports(
                    privacyProtection=o.optBoolean("privacyProtection",false),
                    pdfTheme=choose(o.optString("pdfTheme","light"),"light","dark","amoled"),
                    pdfStyle=choose(o.optString("pdfStyle","simple"),"simple","fancy"),
                    pdfOutput=choose(o.optString("pdfOutput"),"digital","print")
                ),
                Collections(
                    library=copy(o.optJSONArray("library")),
                    archives=copy(o.optJSONArray("archives")),
                    customInfo=copy(o.optJSONArray("customInfo")),
                    customReminders=copy(o.optJSONArray("customReminders")),
                    infoTokenOrder=strings(o.optJSONArray("infoTokenOrder"))
                ),
            )
        }
    }
}
