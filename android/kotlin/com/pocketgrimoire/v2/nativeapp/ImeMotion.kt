package com.pocketgrimoire.v2.nativeapp

import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import java.util.function.Supplier
import kotlin.math.abs

/**
 * Synchronize bottom-anchored chrome with the platform IME fraction.
 * adjustResize still owns the actual measured geometry, focus and caret;
 * this is only a transient visual compensation for the pre/post-layout jump.
 */
internal object ImeMotion {
    @JvmStatic fun install(host:View,h:MainActivity,targets:Supplier<Array<View?>>){
        if(Build.VERSION.SDK_INT>=30) Api30.install(host,h,targets)
    }
    @android.annotation.TargetApi(30)
    private object Api30{
        private class Motion(val view:View,val before:Int){
            var distance=0f
            var applied=0f
        }
        private fun bottom(v:View):Int{
            val p=IntArray(2);v.getLocationOnScreen(p);return p[1]+v.height
        }
        fun install(host:View,h:MainActivity,targets:Supplier<Array<View?>>){
            host.setWindowInsetsAnimationCallback(object:WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE){
                private val motions=ArrayList<Motion>()
                private var active:WindowInsetsAnimation?=null
                private fun restore(){
                    for(m in motions) if(abs(m.view.translationY-m.applied)<.5f)m.view.translationY=0f
                    motions.clear()
                }
                override fun onPrepare(animation:WindowInsetsAnimation){
                    if(animation.typeMask and WindowInsets.Type.ime()==0)return
                    restore()
                    active=animation
                    if(h.data.reduceMotion)return
                    for(v in targets.get().filterNotNull().distinct()){
                        // An active sheet gesture or transition already owns its transform.
                        if(v.isAttachedToWindow&&v.isShown&&abs(v.translationY)<.5f)motions.add(Motion(v,bottom(v)))
                    }
                }
                override fun onStart(animation:WindowInsetsAnimation,bounds:WindowInsetsAnimation.Bounds):WindowInsetsAnimation.Bounds{
                    if(animation!==active)return bounds
                    for(m in motions){
                        if(!m.view.isAttachedToWindow)continue
                        m.distance=(m.before-bottom(m.view)).toFloat()
                        m.applied=m.distance
                        if(abs(m.view.translationY)<.5f)m.view.translationY=m.applied
                    }
                    return bounds
                }
                override fun onProgress(insets:WindowInsets,runningAnimations:MutableList<WindowInsetsAnimation>):WindowInsets{
                    val animation=active?:return insets
                    if(animation !in runningAnimations)return insets
                    for(m in motions){
                        // Do not fight page transitions or persist a translated retained surface.
                        if(!m.view.isAttachedToWindow||abs(m.view.translationY-m.applied)>.5f)continue
                        m.applied=if(h.data.reduceMotion)0f else m.distance*(1f-animation.interpolatedFraction)
                        m.view.translationY=m.applied
                    }
                    return insets
                }
                override fun onEnd(animation:WindowInsetsAnimation){
                    if(animation!==active)return
                    restore();active=null
                }
            })
        }
    }
}
