package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import java.util.function.IntConsumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** One themed floating and modal selection system, with complete selection descriptions
 * and physical 48dp touch targets. */
internal object ExpressiveChoices {
    @JvmStatic fun next(selected:Int,count:Int)=if(count<=0)0 else (maxOf(0,selected)+1)%count
    @JvmStatic fun touch(a:Activity)=maxOf(1,Math.round(48*a.resources.displayMetrics.density))
    @JvmStatic fun open(a:Activity,title:String,heightDp:Int):ScriptTools.Window{
        val w=ScriptTools.Window(a,title,true,heightDp)
        w.scroll.isFillViewport=false
        w.body.setPadding(ScriptTools.dp(a,12f),ScriptTools.dp(a,7f),ScriptTools.dp(a,12f),ScriptTools.dp(a,12f))
        if((a.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)!=0)
            w.d?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        return w
    }

    /** Centre on the anchor unless a safe edge forces a correction. */
    @JvmStatic fun centeredX(center:Int,width:Int,safe:Rect,margin:Int):Int{
        val left=safe.left+margin;val right=maxOf(left,safe.right-margin-width)
        return (center-width/2).coerceIn(left,right)
    }
    /** Floating selector positions next to its anchor, within the visible window. */
    internal class Floating(@JvmField val a:Activity,@JvmField val anchor:View,
                            @JvmField val desiredWidth:Int,title:String){
        @JvmField val body=ScriptTools.column(a)
        @JvmField val dialog=Dialog(a)
        init{
            body.setPadding(dp(10f),dp(8f),dp(10f),dp(8f))
            body.background=ScriptTools.shape(a,PANEL,LINE,15)
            if(Build.VERSION.SDK_INT>=28)body.accessibilityPaneTitle=title
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            dialog.setCancelable(true);dialog.setCanceledOnTouchOutside(true);dialog.setContentView(body)
            dialog.window?.let{ w->
                w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                val root=anchor.rootView.layoutParams as? WindowManager.LayoutParams
                val secure=(a.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)!=0||
                    ((root?.flags?:0) and WindowManager.LayoutParams.FLAG_SECURE)!=0
                if(secure)w.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
                w.setGravity(Gravity.TOP or Gravity.LEFT);w.setWindowAnimations(0)
                val detach=object:View.OnAttachStateChangeListener{
                    override fun onViewAttachedToWindow(v:View){}
                    override fun onViewDetachedFromWindow(v:View){if(dialog.isShowing)dialog.dismiss()}
                }
                anchor.addOnAttachStateChangeListener(detach)
                dialog.setOnDismissListener{anchor.removeOnAttachStateChangeListener(detach);if(anchor.isAttachedToWindow)anchor.requestFocus()}
            }
        }
        fun dp(n:Float)=if(a is MainActivity)a.dp(n)else Math.round(n*a.resources.displayMetrics.density)
        fun divider(){
            body.addView(ScriptTools.sectionRule(a),LinearLayout.LayoutParams(-1,maxOf(1,dp(1f))).apply{topMargin=dp(5f);bottomMargin=dp(3f)})
        }
        fun place(){
            val w=dialog.window?:return
            if(!anchor.isAttachedToWindow&&dialog.isShowing){dialog.dismiss();return}
            val safe=Rect();anchor.getWindowVisibleDisplayFrame(safe)
            if(safe.width()<=0||safe.height()<=0)safe.set(0,0,a.resources.displayMetrics.widthPixels,a.resources.displayMetrics.heightPixels)
            val at=IntArray(2);anchor.getLocationOnScreen(at)
            // A separating hinge splits the available space. Stay on the pane containing
            // the anchor rather than centering a popup over the physical gap.
            if(a is MainActivity){
                val hinge=a.adaptiveSeparatingHinge
                val nav=a.navigationHost
                if(hinge!=null&&nav!=null){
                    val origin=IntArray(2);nav.getLocationOnScreen(origin)
                    val fold=Rect(hinge).apply{if(width()==0&&height()>0)right++;if(height()==0&&width()>0)bottom++;offset(origin[0],origin[1])}
                    if(Rect.intersects(fold,safe)){
                        val cx=at[0]+anchor.width/2;val cy=at[1]+anchor.height/2
                        if(fold.height()>fold.width()){
                            if(cx<fold.left)safe.right=minOf(safe.right,fold.left)else if(cx>=fold.right)safe.left=maxOf(safe.left,fold.right)
                        }else{
                            if(cy<fold.top)safe.bottom=minOf(safe.bottom,fold.top)else if(cy>=fold.bottom)safe.top=maxOf(safe.top,fold.bottom)
                        }
                    }
                }
            }
            val margin=dp(6f);val gap=dp(5f);val width=maxOf(1,minOf(desiredWidth,safe.width()-2*margin))
            body.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxOf(1,safe.height()-2*margin),View.MeasureSpec.AT_MOST))
            val height=maxOf(1,minOf(safe.height()-2*margin,body.measuredHeight))
            val top=at[1];val bottom=top+anchor.height
            var y=bottom+gap
            if(y+height>safe.bottom-margin&&(top-gap-height>=safe.top+margin||top-safe.top>safe.bottom-bottom))y=top-gap-height
            val x=centeredX(at[0]+anchor.width/2,width,safe,margin)
            y=maxOf(safe.top+margin,minOf(y,safe.bottom-margin-height))
            w.attributes=w.attributes.apply{gravity=Gravity.TOP or Gravity.LEFT;this.width=width;this.height=height;this.x=x;this.y=y}
        }
        fun show(){
            place();dialog.show()
            if(a is MainActivity)a.registerBack(dialog.window,{body},{false},dialog::dismiss)
            place();body.post(::place)
            if((a !is MainActivity||!a.data.reduceMotion)&&ValueAnimator.areAnimatorsEnabled()){
                body.alpha=0f;body.scaleX=.96f;body.scaleY=.96f
                body.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(145).start()
            }
        }
    }

    @JvmStatic fun floatingOptions(f:Floating,labels:Array<String>,glyphs:Array<out String?>?,selected:Int,changed:IntConsumer?){
        for(i in labels.indices step 2){
            val row=ScriptTools.row(f.a)
            for(k in i until minOf(i+2,labels.size)){
                val active=k==selected
                val option=ScriptTools.t(f.a,labels[k],13,if(active)ON_ACCENT else TEXT,true).apply{
                    gravity=Gravity.CENTER;maxLines=2;setPadding(f.dp(3f),0,f.dp(3f),0)
                    background=CornerSurface.concentric(ScriptTools.shape(f.a,if(active)GOLD else SURFACE,if(active)0 else LINE,9))
                    if(glyphs!=null&&glyphs.size==labels.size)IconGlyph.apply(this,glyphs[k],if(active)ON_ACCENT else TEXT,16,true)
                    isSelected=active;contentDescription=labels[k]+if(active)", selected" else "";isFocusable=true
                    setOnClickListener{f.dialog.dismiss();if(k!=selected)changed?.accept(k)}
                }
                ScriptTools.press(f.a,option)
                row.addView(option,LinearLayout.LayoutParams(0,touch(f.a),1f).apply{if(k>i)leftMargin=f.dp(4f)})
            }
            if(i+1==labels.size)row.addView(View(f.a),LinearLayout.LayoutParams(0,1,1f))
            f.body.addView(row,LinearLayout.LayoutParams(-1,touch(f.a)).apply{if(i>0)topMargin=f.dp(4f)})
        }
    }
    @JvmStatic fun chooseFloating(a:Activity,anchor:View,title:String,labels:Array<String>?,glyphs:Array<out String?>?,selected:Int,changed:IntConsumer?){
        if(labels.isNullOrEmpty())return
        val f=Floating(a,anchor,ScriptTools.dp(a,250f),title)
        f.body.addView(ScriptTools.t(a,title,13,MUTED,false).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(-1,-2))
        f.divider();floatingOptions(f,labels,glyphs,selected,changed);f.show()
    }
    @JvmStatic fun iconGroup(a:Activity,labels:Array<String>,glyphs:Array<out String?>,selected:Int,changed:IntConsumer?):AnimatedSegments=
        AnimatedSegments(a,Array(labels.size){""},Array(glyphs.size){glyphs[it]},selected,changed).setContentDescriptions(labels)

    @JvmStatic fun choose(a:Activity,title:String,labels:Array<String>?,glyphs:Array<out String?>?,selected:Int,iconsOnly:Boolean,changed:IntConsumer?){
        if(labels.isNullOrEmpty())return
        if(iconsOnly&&glyphs!=null&&labels.size>1){
            val w=open(a,title,210)
            val group=iconGroup(a,labels,glyphs,selected,IntConsumer{i->w.dismiss();changed?.accept(i)}).setSelectionActionAfterAnimation(true)
            ScriptTools.add(w.body,group,4)
            group.layoutParams=LinearLayout.LayoutParams(-1,touch(a))
            ScriptTools.add(w.body,ScriptTools.t(a,labels[selected.coerceIn(0,labels.lastIndex)],13,MUTED,false).apply{gravity=Gravity.CENTER},7)
            return
        }
        val cols=if(labels.size<3)labels.size else 2
        val rows=(labels.size+cols-1)/cols
        val w=open(a,title,minOf(530,125+rows*58))
        for(i in labels.indices step cols){
            val row=ScriptTools.row(a).apply{gravity=Gravity.CENTER_VERTICAL}
            for(j in 0 until cols){
                val k=i+j
                if(k>=labels.size){row.addView(View(a),LinearLayout.LayoutParams(0,touch(a),1f));continue}
                val active=k==selected
                val option=ScriptTools.t(a,labels[k],14,if(active)ON_ACCENT else TEXT,true).apply{
                    gravity=Gravity.CENTER;minHeight=touch(a);setPadding(ScriptTools.dp(a,6f),0,ScriptTools.dp(a,6f),0);maxLines=2
                    background=ScriptTools.shape(a,if(active)GOLD else PANEL,if(active)0 else LINE,if(active)8 else 15)
                    if(glyphs!=null&&glyphs.size==labels.size&&glyphs[k]!=null)IconGlyph.apply(this,glyphs[k],if(active)ON_ACCENT else TEXT,18,true)
                    isSelected=active;contentDescription=labels[k]+if(active)", selected" else "";isFocusable=true
                    setOnClickListener{w.dismiss();if(k!=selected)changed?.accept(k)}
                }
                ScriptTools.press(a,option)
                row.addView(option,LinearLayout.LayoutParams(0,touch(a),1f).apply{if(j>0)leftMargin=ScriptTools.space(a,5f)})
            }
            ScriptTools.add(w.body,row,5)
        }
    }
}
