package com.pocketgrimoire.v2.nativeapp

import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import java.util.Locale
import java.util.function.Consumer

/** Shared native layout and search primitives; context-specific actions remain in the host. */
internal class NativeControls(private val h:MainActivity) {
    private fun dp(x:Int)=h.dp(x.toFloat())
    fun vertical()=LinearLayout(h).apply{orientation=LinearLayout.VERTICAL}
    fun row():LinearLayout=ControlRow(h).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    private class ControlRow(private val host:MainActivity):LinearLayout(host){
        private fun control(v:View?)=v!=null&&v.visibility!=View.GONE&&v.background!=null&&(v is EditText||v.isClickable||v is MainActivity.NativeToggle)
        override fun onMeasure(w:Int,h:Int){
            var previous:View?=null
            for(i in 0 until childCount){
                val child=getChildAt(i)
                if(child.visibility==View.GONE)continue
                val a=previous?.layoutParams as? LayoutParams
                val b=child.layoutParams as? LayoutParams
                if(control(previous)&&control(child)&&a!=null&&b!=null){
                    val gap=host.dp(4f)
                    if(a.rightMargin+b.leftMargin<gap)b.leftMargin=gap-a.rightMargin
                }
                previous=child
            }
            super.onMeasure(w,h)
        }
    }
    fun lp(w:Int,height:Int):LinearLayout.LayoutParams{
        val width=when{w<0->w;w==48->maxOf(dp(w),h.touchSize());w==144->maxOf(dp(w),h.touchSize()*3+dp(12));else->dp(w)}
        val ht=when{height<0->height;height==48->maxOf(dp(height),h.touchSize());else->dp(height)}
        return LinearLayout.LayoutParams(width,ht)
    }
    fun appendControl(l:LinearLayout,v:View,w:Int,height:Int,gap:Int){l.addView(v,lp(w,height).apply{leftMargin=dp(gap)})}
    fun add(l:LinearLayout,v:View,w:Int,height:Int,margin:Int){l.addView(v,lp(w,height).apply{bottomMargin=dp(margin)})}
    fun weighted(l:LinearLayout,v:View,margin:Int){l.addView(v,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(margin);rightMargin=dp(margin)})}
    fun space(l:LinearLayout,px:Int){add(l,View(h),-1,px,0)}
    fun image(path:String,n:Int)=ImageView(h).apply{
        val art=if(n>0)h.data.imageAt(path,dp(n))else h.data.image(path)
        setImageBitmap(art);(drawable as? BitmapDrawable)?.setFilterBitmap(true);scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription=null
    }
    fun searchHint(hint:String?):Boolean{val key=hint?.lowercase(Locale.ROOT)?:"";return key.contains("search")||key.startsWith("find ")||key=="characters"}
    fun styleEdit(e:EditText,hint:String?,value:String?):EditText=e.apply{
        setText(value);setHint(hint);typeface=AppTypography.body(h,h.data.bodyFont);setHintTextColor(MainActivity.MUTED);setTextColor(MainActivity.TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_PX,14*h.resources.displayMetrics.density*h.uiScale());setSingleLine(true);setPadding(dp(12),dp(10),dp(12),dp(10));minHeight=dp(48);background=h.bg(MainActivity.BG,MainActivity.LINE,11f)
    }
    open class SearchField(private val h:MainActivity,hint:String?):EditText(h){
        private var clearing=false
        @JvmField var onExplicitClear:Runnable?=null
        init{contentDescription=hint;compoundDrawablePadding=h.dp(8f);addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){updateClear()}
            override fun afterTextChanged(s:Editable?){}
        })}
        fun updateClear(){val clear=if(length()>0)IconGlyph.drawable(h,"x",MainActivity.MUTED,20)else null;setCompoundDrawablesRelative(null,null,clear,null)}
        fun clearHit(e:MotionEvent):Boolean=length()>0&&if(layoutDirection==LAYOUT_DIRECTION_RTL)e.x<maxOf(h.touchSize(),paddingLeft+h.dp(23f))else e.x>width-maxOf(h.touchSize(),paddingRight+h.dp(23f))
        override fun onTouchEvent(event:MotionEvent):Boolean{
            val a=event.actionMasked
            if(a==MotionEvent.ACTION_DOWN)clearing=clearHit(event)
            if(clearing){
                if(a==MotionEvent.ACTION_UP){if(clearHit(event)){setText("");h.haptic();onExplicitClear?.run()};clearing=false}
                else if(a==MotionEvent.ACTION_CANCEL)clearing=false
                return true
            }
            return super.onTouchEvent(event)
        }
        override fun onInitializeAccessibilityNodeInfo(n:AccessibilityNodeInfo){super.onInitializeAccessibilityNodeInfo(n);if(length()>0)n.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1085701,"Clear search"))}
        override fun performAccessibilityAction(a:Int,b:Bundle?):Boolean{
            if(a==0x1085701&&length()>0){setText("");onExplicitClear?.run();return true}
            return super.performAccessibilityAction(a,b)
        }
    }
    fun watch(e:EditText,f:Consumer<String>){e.addTextChangedListener(object:TextWatcher{
        override fun beforeTextChanged(s:CharSequence?,a:Int,c:Int,z:Int){}
        override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){f.accept(s.toString())}
        override fun afterTextChanged(s:Editable?){}
    })}
    fun card()=vertical().apply{setPadding(dp(12),dp(12),dp(12),dp(12));background=h.bg(MainActivity.SURFACE,MainActivity.LINE,16f)}
    fun section(l:LinearLayout,s:String){
        val heading=h.title(s,16f)
        if(CharacterTypeArtwork.applyHeader(heading,s,dp(22),dp(5)))heading.gravity=Gravity.CENTER_VERTICAL
        add(l,heading,-1,-2,8)
    }
    fun sectionLine(parent:LinearLayout,label:String,glyph:String?,gap:Int){
        val band=row().apply{gravity=Gravity.CENTER_VERTICAL}
        val hasIcon=!glyph.isNullOrEmpty()
        if(hasIcon)band.addView(ImageView(h).apply{setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,18));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},lp(23,25))
        val heading=h.title(label,15f).apply{gravity=Gravity.CENTER_VERTICAL;if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true}
        band.addView(heading,LinearLayout.LayoutParams(-2,-2).apply{if(hasIcon)leftMargin=dp(5)})
        val divider=View(h).apply{setBackgroundColor(MainActivity.blend(MainActivity.SURFACE,MainActivity.LINE,.72f))}
        band.addView(divider,LinearLayout.LayoutParams(0,maxOf(1,dp(1)),1f).apply{leftMargin=dp(9)})
        band.minimumHeight=dp(28);add(parent,band,-1,-2,gap)
    }
    fun sectionSubheading(parent:LinearLayout,label:String){
        val t=h.text(UiLabels.display(label)?:label,13f,MainActivity.GOLD,false).apply{typeface=AppTypography.bold(h,h.data.bodyFont);if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true};add(parent,t,-1,-2,5)
    }
    fun insetDivider(parent:LinearLayout,gap:Int){add(parent,View(h).apply{setBackgroundColor(MainActivity.blend(MainActivity.SURFACE,MainActivity.LINE,.65f))},-1,1,gap)}
    fun toast(s:String?,w:Window?){
        val root=h.root
        if(s.isNullOrEmpty()||root==null||h.isFinishing)return
        h.snackbar?.let{(it.parent as? ViewGroup)?.removeView(it)}
        val host=w?.decorView as? FrameLayout?:root
        val note=h.text(s,13f,MainActivity.TEXT,false).apply{
            gravity=Gravity.CENTER_VERTICAL;setPadding(dp(14),dp(10),dp(14),dp(10));background=h.bg(MainActivity.RAISED,MainActivity.GOLD,12f);elevation=dp(32).toFloat()
            accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE;maxLines=3;ellipsize=TextUtils.TruncateAt.END;isClickable=false;isFocusable=false
        }
        host.addView(note,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply{leftMargin=dp(14);rightMargin=dp(14);topMargin=dp(if(w!=null)8 else 18)})
        h.snackbar=note
        if(!h.data.reduceMotion){note.alpha=0f;note.translationY=-dp(10).toFloat();note.animate().alpha(1f).translationY(0f).setDuration(150).start()}
        note.postDelayed({if(h.snackbar===note)h.snackbar=null;if(note.parent===host)host.removeView(note)},2200)
    }
}
