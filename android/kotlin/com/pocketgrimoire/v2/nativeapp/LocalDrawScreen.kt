package com.pocketgrimoire.v2.nativeapp

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT
import java.util.function.IntPredicate
import java.util.function.BiConsumer

/** Shared pass-and-play and Town draw surfaces. All role assignment remains in the game model. */
internal class LocalDrawScreen(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    private fun MainActivity.title(value:String,size:Int)=title(value,size.toFloat())
    fun velvet():Drawable {
        if(h.data.theme=="midnight") return ColorDrawable(0xff000000.toInt())
        if(h.data.surfaceTexture!="grain" || h.data.textureIntensity==0) return h.gradient(BG,SURFACE,0f,0)
        val bitmap=h.data.image("token/background-img2.webp") ?: return ColorDrawable(0xff151515.toInt())
        val overlay=if(AppearanceDesign.DEFAULT_BACKGROUND==h.data.backgroundPalette) null else GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf((BG and 0xffffff) or 0x99000000.toInt(),(SURFACE and 0xffffff) or 0xcc000000.toInt()))
        return h.softenedFabric(bitmap,overlay)
    }
    fun width():Int {
        val w=AdaptiveWindow.forScene(h,"draw")
        return minOf(w.safeBounds().width(),dp(if(w.widthDp>=600 && w.heightDp<760) 820 else 640))
    }
    fun scene(frame:FrameLayout):LinearLayout {
        frame.background=velvet();val c=h.vertical();c.gravity=Gravity.CENTER;c.setPadding(dp(8),dp(14),dp(8),dp(16))
        val sc=h.scroll(c);sc.isFillViewport=true;frame.addView(sc,FrameLayout.LayoutParams(width(),-1,Gravity.CENTER_HORIZONTAL));return c
    }
    fun tray(count:Int,available:IntPredicate,enabled:IntPredicate,picked:BiConsumer<View,Int>,views:MutableMap<Int,MainActivity.ConcealedToken>?,keepTakenNumber:Boolean):LinearLayout {
        val tray=h.vertical();var cols=maxOf(1,minOf(count,if(h.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE) 5 else 3))
        val drawWidth=width()-dp(16);cols=maxOf(1,minOf(cols,drawWidth/(h.touchSize()+dp(6))))
        var side=minOf(dp(148),maxOf(h.touchSize(),(drawWidth-dp(6)*cols)/cols))
        if(cols==1) side=minOf(drawWidth-dp(6),dp(240))
        val window=AdaptiveWindow.forScene(h,"draw")
        if(window.widthDp>=600) { val plan=AdaptiveTransient.drawGrid(Math.round(drawWidth/window.density),window.heightDp,count);cols=plan[0];side=minOf(dp(plan[1]),maxOf(1,(drawWidth-dp(6)*cols)/cols)) }
        for(row in 0 until (count+cols-1)/cols) {
            val rr=h.row();rr.gravity=Gravity.CENTER
            for(col in 0 until cols) {
                val slot=row*cols+col+1;if(slot>count) continue
                val open=available.test(slot);val interactive=enabled.test(slot);val token=h.ConcealedToken(h,slot,open)
                token.keepTakenNumber=keepTakenNumber;token.contentDescription=if(open) "Draw concealed token "+slot else "Token "+slot+" already drawn"
                token.isEnabled=interactive;token.isFocusable=interactive;token.setOnClickListener { if(it.isEnabled) picked.accept(it,slot) }
                val size=LinearLayout.LayoutParams(side,side);size.setMargins(dp(3),dp(3),dp(3),dp(3));rr.addView(token,size);views?.put(slot,token)
            }
            h.add(tray,rr,-1,-2,4)
        }
        return tray
    }
    fun mountBW(frame:FrameLayout,changed:Runnable):TextView {
        val bw=h.grayscaleButton(changed);val target=maxOf(h.touchSize(),dp(48));val p=FrameLayout.LayoutParams(target,target,Gravity.BOTTOM or Gravity.RIGHT)
        p.setMargins(0,0,dp(14),dp(24));frame.addView(bw,p);return bw
    }
    fun handover() {
        val d=h.data;d.drawRevealed=false;d.covered=true;d.save();h.resetRoot("draw")
        val root=h.root?:return;val c=scene(root)
        if(d.drawIndex>=d.hiddenDrawCount()) { completion(c);return }
        c.setPadding(dp(8),dp(14),dp(8),dp(72));mountBW(root){}
        val seat=if(d.seats.size>d.drawIndex) d.seats[d.drawIndex] else "Player "+(d.drawIndex+1)
        h.add(c,h.text("Pass to "+seat,24,0xfff5e8ce.toInt(),true),-2,-2,14)
        val subtitle=h.text(d.drawIndex.toString()+" / "+d.hiddenDrawCount()+" drawn",13,0xffcfc7ba.toInt(),false);subtitle.gravity=Gravity.CENTER;h.add(c,subtitle,-1,-2,22)
        if(d.drawChosen) {
            val slot=d.drawSlots[d.drawIndex];val pending=h.ConcealedToken(h,slot,true);val pendingSize=minOf(dp(240),width()-dp(24))
            c.addView(pending,LinearLayout.LayoutParams(pendingSize,pendingSize));pending.setOnClickListener { h.animateDrawPick(it,slot,true) };pending.contentDescription="Reveal selected token "+slot
            h.add(c,h.pill("Reveal",true) { h.animateDrawPick(pending,slot,true) },-1,52,10)
        } else {
            val open=IntPredicate { d.drawSlots.indexOf(it)>=d.drawIndex }
            h.add(c,tray(d.hiddenDrawCount(),open,open,BiConsumer { v,slot->h.animateDrawPick(v,slot,false) },null,false),-1,-2,12)
        }
        h.add(c,h.pill("Cancel draw",false) { h.confirm("Cancel distribution? No roles have been committed.") {
            d.drawActive=false;d.manualDraw=false;d.drawOrder.clear();d.drawSlots.clear();d.drawChosen=false;d.covered=false;d.save();h.showBoard();h.showSetup(2)
        } },-1,48,0)
    }
    fun completion(scene:LinearLayout) {
        h.root?.background=h.gradFelt();scene.setPadding(dp(16),dp(12),dp(16),dp(12))
        val card=h.vertical();card.tag="draw-complete-card";card.gravity=Gravity.CENTER_HORIZONTAL;card.setPadding(dp(20),dp(18),dp(20),dp(18));card.background=h.bg(PANEL,LINE,20f)
        val width=maxOf(h.touchSize(),minOf(width()-dp(32),Math.round(372*h.resources.displayMetrics.density)));scene.addView(card,LinearLayout.LayoutParams(width,-2))
        val mark=ImageView(h);mark.setImageDrawable(IconGlyph.drawable(h,"grimoire-book",GOLD,46));mark.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;h.add(card,mark,52,52,8)
        val heading=h.title("Draw complete",24);heading.gravity=Gravity.CENTER;h.fitMeasuredHeading(heading,24f);heading.setHorizontallyScrolling(false);h.add(card,heading,-1,34,6)
        val count=h.data.hiddenDrawCount();val summary=h.text(count.toString()+" "+(if(count==1) "token" else "tokens")+" drawn",14,MUTED,false);summary.gravity=Gravity.CENTER;h.add(card,summary,-1,-2,18)
        val open=h.pill("Open grimoire",true) { h.data.dealAll();h.showBoard() };open.contentDescription="Open grimoire";IconGlyph.apply(open,"book-open",ON_ACCENT,18,true);h.fitLine(open,11f,14f)
        val actionWidth=maxOf(h.touchSize(),minOf(width-dp(40),dp(240)));card.addView(open,LinearLayout.LayoutParams(actionWidth,maxOf(h.touchSize(),dp(52))))
    }
}
