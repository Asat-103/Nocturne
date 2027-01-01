package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import kotlin.math.min

/** Small, noninteractive demonstrations of native gestures. No actual game is created. */
internal object GestureTour {
    const val CAPTION = "App tour"
    private data class Page(val title:String,val instruction:String,val hint:String)
    private val pages=listOf(
        Page("Hold, slide, release","Hold Add to open its quick choices. Slide your finger to a choice, then lift.","Add a reminder, character or support token with one gesture."),
        Page("Double tap Add","Tap Add twice to go straight to the reminder tray.","Adjust Add double-tap timing in Settings if you prefer."),
        Page("Pull tabs","Tap a tab to open its panel. Hold and drag the tab to move it to another edge.","Close the panel using its own arrow and icon."),
        Page("Make it yours","Hold a Home script tile to rearrange or resize it. Drag tokens and reminders around your Grimoire.","Drag a reminder toward a player to attach it.")
    )

    @JvmStatic fun show(h:MainActivity){
        val draft=Draft()
        h.openBottom(CAPTION,520){parent->Tour(h,parent,draft).mount()}
    }
    private class Draft(var step:Int=0)
    private class Tour(val h:MainActivity,val parent:LinearLayout,val draft:Draft){
        private val progress=h.row().apply{gravity=Gravity.CENTER_VERTICAL;tag="app-tour-progress"}
        private val body=h.vertical()
        private val scroll=h.scroll(body).apply{isVerticalScrollBarEnabled=false;isFillViewport=false}
        private val footer=h.row().apply{gravity=Gravity.CENTER_VERTICAL;tag="app-tour-actions"}
        fun mount(){
            h.add(parent,progress,-1,28,8)
            parent.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            h.add(parent,footer,-1,SettingsHub.touchDp(h),0)
            render(draft.step,false)
        }
        private fun finish(){
            FirstRunHelp.prefs(h).edit().putBoolean("tour_seen",true).apply()
            h.dismissUserSheet()
        }
        private fun render(request:Int,animate:Boolean=true){
            val direction=if(request>=draft.step)1 else -1
            draft.step=request.coerceIn(pages.indices)
            val step=draft.step;val page=pages[step]
            progress.removeAllViews()
            val count=h.text("${step+1} of ${pages.size}",12f,MainActivity.MUTED,false).apply{
                contentDescription="App tour, step ${step+1} of ${pages.size}";gravity=Gravity.CENTER_VERTICAL
            }
            progress.addView(count,LinearLayout.LayoutParams(0,-1,1f))
            for(i in pages.indices)progress.addView(View(h).apply{
                background=h.bg(if(i<=step)MainActivity.GOLD else MainActivity.LINE,0,4f)
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },LinearLayout.LayoutParams(h.dp(if(i==step)28f else 18f),h.dp(5f)).apply{leftMargin=h.dp(5f)})
            body.animate().cancel();body.translationX=0f;body.alpha=1f;body.removeAllViews()
            body.tag="app-tour-step-$step"
            h.add(body,h.title(page.title,22f),-1,-2,8)
            h.add(body,h.text(page.instruction,15f,MainActivity.TEXT,false),-1,-2,10)
            val wide=AdaptiveWindow.of(h).heightDp<470
            h.add(body,GestureDiagram(h,step),-1,if(wide)154 else 190,10)
            h.add(body,h.text(page.hint,13f,MainActivity.MUTED,false),-1,-2,8)
            scroll.scrollTo(0,0)
            footer.removeAllViews()
            val target=maxOf(h.touchSize(),h.dp(48f))
            fun button(label:String,filled:Boolean,weight:Float,action:Runnable){
                val b=h.pill(label,filled,action);h.fitLine(b,10f,13f)
                footer.addView(b,LinearLayout.LayoutParams(0,target,weight).apply{if(footer.childCount>0)leftMargin=h.dp(6f)})
            }
            button("Skip",false,1f,Runnable{finish()})
            if(step>0)button("Back",false,1f,Runnable{render(step-1)})
            button(if(step==pages.lastIndex)"Done" else "Next",true,1.5f,Runnable{
                if(step==pages.lastIndex) finish() else render(step+1)
            })
            if(animate&&motion(h)){
                body.translationX=direction*h.dp(24f).toFloat();body.alpha=.72f
                body.animate().translationX(0f).alpha(1f).setDuration(180L).start()
            }
        }
    }

    private fun motion(h:MainActivity)=!h.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled()

    /** Diagram keeps one aspect ratio across window sizes. Screen readers receive the adjacent instructions. */
    private class GestureDiagram(val h:MainActivity,val page:Int):View(h){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private var epoch=SystemClock.uptimeMillis()
        private val glyphs=HashMap<String,android.graphics.drawable.Drawable?>()
        init{
            tag="app-tour-diagram-$page"
            importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
            background=h.bg(MainActivity.SURFACE,MainActivity.LINE,14f)
        }
        override fun onAttachedToWindow(){super.onAttachedToWindow();epoch=SystemClock.uptimeMillis();invalidate()}
        override fun onWindowVisibilityChanged(visibility:Int){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)invalidate()}
        override fun onVisibilityAggregated(isVisible:Boolean){super.onVisibilityAggregated(isVisible);if(isVisible)invalidate()}
        override fun onDraw(c:Canvas){
            super.onDraw(c);if(width==0||height==0)return
            val size=min((width-h.dp(12f))/300f,(height-h.dp(12f))/180f)
            if(size<=0f)return
            c.save();c.translate((width-300*size)/2f,(height-180*size)/2f);c.scale(size,size)
            val animated=motion(h) && isShown && windowVisibility==VISIBLE
            val t=if(animated)((SystemClock.uptimeMillis()-epoch)%2800L)/2800f else 0.60f
            when(page){0->hold(c,t,animated);1->double(c,t,animated);2->pull(c,t,animated);else->drag(c,t,animated)}
            c.restore()
            if(animated)postInvalidateDelayed(33L)
        }
        private fun card(c:Canvas,l:Float,t:Float,r:Float,b:Float,selected:Boolean=false){
            p.style=Paint.Style.FILL;p.color=if(selected)MainActivity.GOLD else MainActivity.RAISED
            c.drawRoundRect(l,t,r,b,9f,9f,p)
            if(!selected){p.style=Paint.Style.STROKE;p.strokeWidth=1f;p.color=MainActivity.LINE;c.drawRoundRect(l,t,r,b,9f,9f,p);p.style=Paint.Style.FILL}
        }
        private fun label(c:Canvas,s:String,x:Float,y:Float,selected:Boolean=false,small:Boolean=false){
            p.style=Paint.Style.FILL;p.typeface=AppTypography.body(h,h.data.bodyFont);p.textSize=if(small)11f else 14f
            p.color=if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT;p.textAlign=Paint.Align.CENTER
            c.drawText(s,x,y-(p.ascent()+p.descent())/2f,p)
        }
        private fun icon(c:Canvas,key:String,x:Float,y:Float,selected:Boolean=false){
            val cacheKey="$key:$selected"
            if(!glyphs.containsKey(cacheKey))glyphs[cacheKey]=IconGlyph.drawable(h,key,if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT,21)
            glyphs[cacheKey]?.let{d->d.setBounds((x-10).toInt(),(y-10).toInt(),(x+10).toInt(),(y+10).toInt());d.draw(c)}
        }
        private fun arrow(c:Canvas,x:Float,y:Float,endX:Float,endY:Float){
            p.color=MainActivity.GOLD;p.style=Paint.Style.STROKE;p.strokeWidth=2f;p.strokeCap=Paint.Cap.ROUND
            c.drawLine(x,y,endX,endY,p)
            val a=kotlin.math.atan2(endY-y,endX-x)
            for(sign in listOf(-1,1)){val angle=a+sign*.52f;c.drawLine(endX,endY,endX-kotlin.math.cos(angle)*9f,endY-kotlin.math.sin(angle)*9f,p)}
            p.style=Paint.Style.FILL
        }
        private fun touch(c:Canvas,x:Float,y:Float,f:Float){
            val alpha=(255*(1f-f*.45f)).toInt().coerceIn(0,255)
            p.style=Paint.Style.FILL;p.color=MainActivity.GOLD;p.alpha=alpha/3;c.drawCircle(x,y,13+f*6,p)
            p.style=Paint.Style.STROKE;p.strokeWidth=2f;p.alpha=alpha;c.drawCircle(x,y,9+f*2,p)
            p.style=Paint.Style.FILL;p.alpha=alpha;c.drawCircle(x,y,3.5f,p);p.alpha=255
        }
        private fun ease(t:Float)=t.coerceIn(0f,1f).let{it*it*(3f-2f*it)}
        private fun hold(c:Canvas,t:Float,animated:Boolean){
            val revealed=!animated||t>.24f
            card(c,99f,140f,201f,174f,true);icon(c,"plus",123f,157f,true);label(c,"Add",163f,157f,true)
            if(revealed){
                val rows=listOf("Reminder","Character","Support")
                val keys=listOf("plus","user-round","sparkles")
                for(i in rows.indices){val y=10f+i*42f;val selected=i==0&&(!animated||t>.64f);card(c,99f,y,201f,y+36f,selected);icon(c,keys[i],114f,y+18f,selected);label(c,rows[i],158f,y+18f,selected,true)}
                arrow(c,211f,151f,211f,28f)
            }
            val f=if(animated)ease((t-.34f)/.34f) else 1f
            touch(c,150f,157f+(28f-157f)*f,if(animated)t*2%1f else .25f)
        }
        private fun double(c:Canvas,t:Float,animated:Boolean){
            card(c,90f,126f,210f,168f,true);icon(c,"plus",113f,147f,true);label(c,"Add",167f,147f,true)
            if(!animated||t>.36f){
                card(c,65f,12f,235f,108f);label(c,"Reminder tray",150f,28f)
                repeat(3){i->val x=105f+i*45f;p.color=MainActivity.PANEL;c.drawCircle(x,68f,17f,p);icon(c,"bookmark",x,68f)}
            }else{
                label(c,"1    2",150f,49f)
                arrow(c,150f,68f,150f,114f)
            }
            val f=if(animated)(t*7f)%1f else .4f
            if(!animated||t<.34f)touch(c,150f,147f,f)
            else{label(c,"Two quick taps",150f,93f,false,true)}
        }
        private fun pull(c:Canvas,t:Float,animated:Boolean){
            card(c,30f,16f,250f,164f)
            val f=if(animated)ease((t-.24f)/.34f) else 1f
            val left=202f-110f*f
            card(c,left,24f,272f-20f*f,72f);icon(c,"book-open",left+20f,48f);label(c,"Script",left+56f,48f,false,true)
            if(!animated||t>.56f){
                card(c,121f,74f,260f,138f);icon(c,"notebook-pen",145f,92f);label(c,"Notes",181f,92f)
                icon(c,"chevron-right",244f,92f)
            }
            val sx=250f+(left-202f)*.3f
            arrow(c,278f,150f,278f,24f)
            touch(c,sx,48f,.4f)
        }
        private fun drag(c:Canvas,t:Float,animated:Boolean){
            card(c,27f,12f,273f,168f)
            val xy=listOf(83f to 60f,150f to 40f,218f to 68f,150f to 122f)
            for((x,y) in xy){p.color=MainActivity.PANEL;c.drawCircle(x,y,22f,p);p.color=MainActivity.LINE;p.style=Paint.Style.STROKE;p.strokeWidth=1f;c.drawCircle(x,y,22f,p);p.style=Paint.Style.FILL;icon(c,"user-round",x,y)}
            val f=if(animated)ease((t-.12f)/.60f) else 1f
            val x=48f+(108f-48f)*f;val y=132f+(76f-132f)*f
            arrow(c,48f,132f,108f,76f)
            p.color=MainActivity.GOLD;c.drawCircle(x,y,12f,p);icon(c,"bookmark",x,y,true)
            touch(c,x,y,.25f)
        }
    }
}
