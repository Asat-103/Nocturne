package com.pocketgrimoire.v2.nativeapp

import org.json.JSONObject

/** Per-material adjustable intensity with stable v1 names and legacy migration. */
data class MaterialSettings(val type:String,val velvet:Int,val parchment:Int,val calfskin:Int) {
    val current get() = intensity(type)
    fun intensity(type:String?) = when(AppearanceDesign.texture(type)) {
        "paper" -> parchment
        "leather" -> calfskin
        "none" -> 0
        else -> velvet
    }
    fun select(type:String?) = copy(type=AppearanceDesign.texture(type))
    fun adjust(type:String?,value:Int):MaterialSettings {
        val n=AppearanceDesign.intensity(value)
        return when(AppearanceDesign.texture(type)) {
            "paper" -> copy(parchment=n)
            "leather" -> copy(calfskin=n)
            "grain" -> copy(velvet=n)
            else -> this
        }
    }
    fun apply(d:GrimoireData) {
        d.surfaceTexture=type;d.velvetIntensity=velvet;d.parchmentIntensity=parchment
        d.calfskinIntensity=calfskin;d.textureIntensity=current
    }
    companion object {
        @JvmStatic fun capture(d:GrimoireData)=MaterialSettings(d.surfaceTexture,d.velvetIntensity,d.parchmentIntensity,d.calfskinIntensity)
        @JvmStatic fun defaults()=MaterialSettings(AppearanceDesign.DEFAULT_TEXTURE,50,30,30)
        @JvmStatic fun read(o:JSONObject)=read(o,AppearanceDesign.texture(o.optString("surfaceTexture",AppearanceDesign.DEFAULT_TEXTURE)))
        @JvmStatic fun read(o:JSONObject,type:String):MaterialSettings {
            val state=MaterialSettings(type,
                AppearanceDesign.intensity(o.optInt("velvetIntensity",50)),
                AppearanceDesign.intensity(o.optInt("parchmentIntensity",30)),
                AppearanceDesign.intensity(o.optInt("calfskinIntensity",30)))
            return if(!o.has("velvetIntensity")&&!o.has("parchmentIntensity")&&!o.has("calfskinIntensity")&&o.has("textureIntensity"))
                state.adjust(type,o.optInt("textureIntensity",state.current)) else state
        }
    }
}
