package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.ClipData
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer
import java.util.WeakHashMap
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import kotlin.math.abs

/** Shared navigation order policy; Home and Grimoire are physical anchors. */
internal object HomeNavigationPolicy {
    @JvmStatic fun anchored(input:List<String>?):MutableList<String>{
        val movable=listOf("1","2","6","5","7")
        return (((input?:emptyList()).filter{it in movable}+movable).distinct()+"8").toMutableList()
    }
    @JvmStatic fun mergeVisible(input:List<String>?,visible:List<Int>):MutableList<String>{
        val normalized=anchored(input)
        val moved=visible.filter{it in listOf(1,5,6,7)}.map(Int::toString)
        if(moved.toSet().size!=moved.size)return normalized
        val set=moved.toSet();var i=0
        return anchored(normalized.map{if(it in set)moved[i++]else it})
    }
}

/** Native hold-and-drag reordering across phone, rail and folded navigation.
 * Only movable tabs own drag actions; the current ordering commits once on
 * successful drop, and cancellation restores every animated position. */
internal class HomeNavigationDrag(private val h:MainActivity,private val root:View,private val routes:List<Int>){
    companion object{
        @JvmStatic fun bind(h:MainActivity,root:View,routes:List<Int>){HomeNavigationDrag(h,root,routes).bind()}
        private const val EARLIER=0x1021040
        private const val LATER=0x1021041
    }
    private data class Slot(val x:Float,val y:Float)
    private data class Session(val dragged:Int,val order:MutableList<Int>,val slots:Map<Int,Slot>,val markerX:Float,val markerY:Float)
    private var active:Session?=null
    private val movable=routes.filter{it!=0&&it!=8}
    private val cells=routes.mapNotNull{id->root.findViewWithTag<View>("route-$id")?.let{id to it}}.toMap()
    private val origin=IntArray(2)
    private val marker=root.findViewWithTag<View>("home-nav-indicator")
    private fun slot(v:View):Slot{v.getLocationOnScreen(origin);return Slot(origin[0]+v.width*.5f,origin[1]+v.height*.5f)}
    fun bind(){
        if(movable.size<2)return
        for(id in movable){
            val v=cells[id]?:continue
            v.setOnLongClickListener{
                marker?.let{HomeNavigationUi.finishMarkerMotion(it)}
                val slots=cells.mapValues{slot(it.value)}
                val session=Session(id,routes.toMutableList(),slots,marker?.translationX?:0f,marker?.translationY?:0f);active=session
                h.haptic();v.isPressed=false
                val ok=v.startDragAndDrop(ClipData.newPlainText("Home tab",""),View.DragShadowBuilder(v),session,0)
                if(!ok){active=null;restore(session)}
                ok
            }
            v.accessibilityDelegate=object:View.AccessibilityDelegate(){
                override fun onInitializeAccessibilityNodeInfo(view:View,info:AccessibilityNodeInfo){
                    super.onInitializeAccessibilityNodeInfo(view,info)
                    val index=movable.indexOf(id)
                    if(index>0)info.addAction(AccessibilityNodeInfo.AccessibilityAction(EARLIER,"Move tab earlier"))
                    if(index<movable.lastIndex)info.addAction(AccessibilityNodeInfo.AccessibilityAction(LATER,"Move tab later"))
                }
                override fun performAccessibilityAction(view:View,action:Int,args:android.os.Bundle?):Boolean{
                    if(action==EARLIER||action==LATER){
                        val index=movable.indexOf(id);val at=index+if(action==EARLIER)-1 else 1
                        if(at !in movable.indices)return false
                        val order=routes.toMutableList();val from=order.indexOf(id);val to=order.indexOf(movable[at])
                        order.removeAt(from);order.add(to,id);h.commitHomeNavigationOrder(order);return true
                    }
                    return super.performAccessibilityAction(view,action,args)
                }
            }
        }
        root.setOnDragListener{_,e->
            val s=e.localState as? Session
            if(s==null||s!==active)return@setOnDragListener false
            when(e.action){
                DragEvent.ACTION_DRAG_STARTED->{cells[s.dragged]?.alpha=.30f;true}
                DragEvent.ACTION_DRAG_LOCATION->{update(s,e);true}
                DragEvent.ACTION_DROP->{
                    update(s,e);val changed=s.order!=routes;active=null;restore(s)
                    if(changed){h.commitHomeNavigationOrder(s.order);h.haptic()};true
                }
                DragEvent.ACTION_DRAG_ENDED->{active=null;restore(s);true}
                else->true
            }
        }
    }
    private fun update(s:Session,e:DragEvent){
        root.getLocationOnScreen(origin);val x=origin[0]+e.x;val y=origin[1]+e.y
        val targetId=movable.minByOrNull{id->val p=s.slots[id]?:return@minByOrNull Float.MAX_VALUE;val dx=x-p.x;val dy=y-p.y;dx*dx+dy*dy}?:return
        val target=routes.indexOf(targetId);val from=s.order.indexOf(s.dragged)
        if(target==from||target<1||target>=routes.lastIndex)return
        s.order.removeAt(from);s.order.add(target,s.dragged)
        for((index,id) in s.order.withIndex()){
            val v=cells[id]?:continue
            val old=s.slots[id]?:continue;val next=s.slots[routes[index]]?:continue
            v.animate().cancel()
            if(h.data.reduceMotion){v.translationX=next.x-old.x;v.translationY=next.y-old.y}
            else v.animate().translationX(next.x-old.x).translationY(next.y-old.y).setDuration(150).start()
        }
        marker?.let{m->
            val selected=h.currentHomeTab
            val index=s.order.indexOf(selected)
            val old=s.slots[selected]
            val next=if(index>=0)s.slots[routes[index]]else null
            if(old!=null&&next!=null){m.animate().cancel();if(h.data.reduceMotion){m.translationX=s.markerX+next.x-old.x;m.translationY=s.markerY+next.y-old.y}
                else m.animate().translationX(s.markerX+next.x-old.x).translationY(s.markerY+next.y-old.y).setDuration(150).start()}
        }
        h.haptic()
    }
    private fun restore(s:Session){
        for(v in cells.values){v.animate().cancel();v.translationX=0f;v.translationY=0f;v.alpha=1f}
        marker?.let{it.animate().cancel();it.translationX=s.markerX;it.translationY=s.markerY}
    }
}

/** Compact native nav plate, using the exact existing width/overflow policy.
 * Rail/fold reuse the shared drag binder too. */
internal object HomeNavigationUi {
    // The retained marker, not the route's outgoing page, owns its motion.
    // Retarget from its current rendered position; never post a snap to either
    // route. No layout pass may overwrite an in-flight visual position.
    private data class MarkerMotion(val target:Float,val animator:ValueAnimator)
    private val markerMotion=WeakHashMap<View,MarkerMotion>()
    fun isMovingIndicator(marker:View)=markerMotion.containsKey(marker)
    fun finishMarkerMotion(marker:View){
        val old=markerMotion.remove(marker)?:return
        old.animator.cancel();marker.x=old.target;marker.scaleX=1f
    }
    fun freezeMarkerMotion(marker:View){
        markerMotion.remove(marker)?.animator?.cancel();marker.scaleX=1f
    }
    fun restoreMarkerMotion(h:MainActivity,marker:View,nav:View?){
        val cell=nav?.findViewWithTag<View>("route-"+selectedRoute(h))?:return
        if(cell.width>0)moveMarker(h,marker,cell.left.toFloat())
    }
    /** Rail/fold cells sit in separate physical surfaces. Their selection ink
     * crossfades from current opacity, never drawing a travelling pill across
     * a separating hinge or outside a scrollable rail. Keep the game outline
     * independent of selection so it is always visible. */
    private class SelectionSurface(
        private val fill:Drawable,private val outline:Drawable,selected:Boolean
    ):Drawable(){
        private var motion:ValueAnimator?=null
        var fraction=if(selected)1f else 0f;private set
        private var target=fraction
        private var opacity=255
        fun select(selected:Boolean,reduced:Boolean){
            val next=if(selected)1f else 0f
            if(target==next&&!reduced)return
            val prior=motion;motion=null;prior?.cancel();target=next
            if(reduced||abs(fraction-next)<.001f){fraction=next;invalidateSelf();return}
            val animator=ValueAnimator.ofFloat(fraction,next);motion=animator
            animator.duration=170;animator.interpolator=PathInterpolator(.22f,.08f,.18f,1f)
            animator.addUpdateListener{a->if(motion===a){fraction=a.animatedValue as Float;invalidateSelf()}}
            animator.addListener(object:AnimatorListenerAdapter(){
                override fun onAnimationEnd(animation:Animator){if(motion===animation){motion=null;fraction=next;invalidateSelf()}}
            });animator.start()
        }
        override fun onBoundsChange(b:android.graphics.Rect){fill.bounds=b;outline.bounds=b}
        override fun draw(c:Canvas){
            if(fraction>.001f){fill.alpha=Math.round(opacity*fraction);fill.draw(c)}
            outline.draw(c)
        }
        override fun setAlpha(alpha:Int){opacity=alpha;outline.alpha=alpha;invalidateSelf()}
        override fun setColorFilter(filter:ColorFilter?){fill.colorFilter=filter;outline.colorFilter=filter;invalidateSelf()}
        @Suppress("DEPRECATION") override fun getOpacity()=PixelFormat.TRANSLUCENT
    }
    private fun selectionSurface(h:MainActivity,selected:Boolean,active:Boolean,rail:Boolean):SelectionSurface{
        val outer=if(rail)13f else 15f;val inset=if(rail)4f else 5f
        return SelectionSurface(h.innerBg(RAISED,0,outer,inset),h.innerBg(Color.TRANSPARENT,if(active)GOLD else 0,outer,inset),selected)
    }
    @JvmStatic fun adaptiveSelectionProgress(cell:View)=(cell.background as? SelectionSurface)?.fraction?:-1f

    private fun moveMarker(h:MainActivity,marker:View,target:Float){
        if(h.isSlidingHomeIndicator(marker))return
        val existing=markerMotion[marker]
        if(existing?.target==target&&!h.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled())return
        markerMotion.remove(marker)?.animator?.cancel()
        val from=marker.x;val startingFlex=marker.scaleX-1f
        if(h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()||marker.width<=0||abs(target-from)<.5f){
            marker.x=target;marker.scaleX=1f;return
        }
        val animator=ValueAnimator.ofFloat(0f,1f)
        markerMotion[marker]=MarkerMotion(target,animator)
        animator.duration=220;animator.interpolator=PathInterpolator(.22f,.08f,.18f,1f)
        animator.addUpdateListener{a->
            if(markerMotion[marker]?.animator!==a)return@addUpdateListener
            val t=a.animatedValue as Float
            marker.x=from+(target-from)*t
            // Slight spatial flex while travelling, settled at exact bounds.
            marker.scaleX=1f+startingFlex*(1f-t)+.035f*kotlin.math.sin(Math.PI*t).toFloat()*(1f-(startingFlex/.035f).coerceIn(0f,1f))
        }
        animator.addListener(object:AnimatorListenerAdapter(){
            override fun onAnimationEnd(animation:Animator){
                if(markerMotion[marker]?.animator===animation){
                    markerMotion.remove(marker);marker.x=target;marker.scaleX=1f
                }
            }
        });animator.start()
    }
    fun selectedRoute(h:MainActivity)=when(h.currentHomeTab){4->h.settingsReturnTab;3->h.gamesReturnTab;else->h.currentHomeTab}
    fun refreshSelection(h:MainActivity,nav:View,routes:List<Int>,inGame:Boolean,w:AdaptiveWindow){
        val selectedRoute=selectedRoute(h)
        for(n in routes){
            val cell=nav.findViewWithTag<ViewGroup>("route-$n")?:continue
            val selected=n==selectedRoute;val active=n==8&&inGame;val ink=if(selected)GOLD else MUTED
            if(cell.isSelected==selected)continue
            cell.isSelected=selected
            val glyph=if(w.rail()&&railCellHeightPx(w,routes.size)==Math.round(52*w.density))20 else if(w.separatingHinge()!=null&&!w.rail())23 else 24
            (cell.getChildAt(0) as? ImageView)?.setImageDrawable(IconGlyph.drawable(h,h.homeTabIcon(n),ink,glyph))
            (cell.getChildAt(1) as? TextView)?.setTextColor(ink)
            if(w.rail()||w.separatingHinge()!=null) {
                val surface=cell.background as? SelectionSurface
                if(surface!=null)surface.select(selected,h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled())
                else cell.background=selectionSurface(h,selected,active,w.rail())
            }
        }
        val marker=nav.findViewWithTag<View>("home-nav-indicator")
        val selected=nav.findViewWithTag<View>("route-$selectedRoute")?:nav.findViewWithTag<View>("route-0")
        if(marker!=null&&selected!=null&&selected.width>0){
            val lp=marker.layoutParams as FrameLayout.LayoutParams
            if(lp.width!=selected.width){lp.width=selected.width;marker.layoutParams=lp}
            moveMarker(h,marker,selected.left.toFloat())
        }
        nav.requestLayout()
    }
    /** Open-bottom inked chip: the independently outlined grimoire cell titles
     * the lower seam. Draw behind that cell rather than connecting two outlines
     * into one pill or adding a visible gap. */
    @JvmStatic fun attachedChipTopRadius(style:String?,nominal:Float,width:Float,exposedHeight:Float):Float {
        // A top-only capsule has no lower corner: it can round up to its full
        // exposed height, while keeping a straight open join behind the tab.
        val desired=if(style=="pill")exposedHeight else CornerStyles.cardRadius(style,nominal)
        return minOf(desired,width*.5f,exposedHeight).coerceAtLeast(0f)
    }
    private class AttachedChipBackground(private val h:MainActivity):Drawable(){
        var exposedTopPx=0f
            set(value){if(field!=value){field=value;invalidateSelf()}}
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val path=Path()
        private var opacity=255
        override fun draw(c:Canvas){
            val w=bounds.width().toFloat();val height=bounds.height().toFloat()
            if(w<=0f||height<=0f)return
            val line=maxOf(1f,h.dp(1f).toFloat());val x=line*.5f
            val visible=(if(exposedTopPx>0f)exposedTopPx else height)-x
            val radius=attachedChipTopRadius(h.data.cornerStyle,h.dp(9f).toFloat(),w-2*x,visible)
            c.save();c.translate(bounds.left.toFloat(),bounds.top.toFloat())
            path.reset();path.moveTo(x,height);path.lineTo(x,x+radius)
            if(radius>0f)path.arcTo(x,x,x+2*radius,x+2*radius,180f,90f,false)
            path.lineTo(w-x-radius,x)
            if(radius>0f)path.arcTo(w-x-2*radius,x,w-x,x+2*radius,270f,90f,false)
            path.lineTo(w-x,height)
            paint.style=Paint.Style.FILL;paint.color=PANEL;paint.alpha=opacity;c.drawPath(path,paint)
            paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.BUTT;paint.strokeWidth=line;paint.color=GOLD;paint.alpha=opacity
            c.drawPath(path,paint);c.restore()
        }
        override fun setAlpha(alpha:Int){opacity=alpha.coerceIn(0,255);invalidateSelf()}
        override fun setColorFilter(filter:ColorFilter?){paint.colorFilter=filter;invalidateSelf()}
        @Suppress("DEPRECATION") override fun getOpacity()=PixelFormat.TRANSLUCENT
    }

    private fun statusChip(h:MainActivity)=h.text("In Game",9f,GOLD,false).apply{
        tag="grimoire-in-game-chip";gravity=Gravity.CENTER;includeFontPadding=false;setSingleLine(true)
        typeface=AppTypography.body(h,h.data.bodyFont)
        background=object:Drawable(){
            private val stroke=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=GOLD;strokeWidth=maxOf(1f,h.resources.displayMetrics.density)}
            override fun draw(c:Canvas){c.drawLine(bounds.left.toFloat(),bounds.top+stroke.strokeWidth/2,bounds.right.toFloat(),bounds.top+stroke.strokeWidth/2,stroke)}
            override fun setAlpha(alpha:Int){stroke.alpha=alpha;invalidateSelf()}
            override fun setColorFilter(filter:ColorFilter?){stroke.colorFilter=filter;invalidateSelf()}
            override fun getOpacity()=PixelFormat.TRANSLUCENT
        };setPadding(h.dp(5f),h.dp(1f),h.dp(5f),h.dp(1f))
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    /** Physical rail geometry is shared with the grimoire's last Home action so
     * the same reachable position can be tapped twice to enter and leave. */
    @JvmStatic fun railCellHeightPx(w:AdaptiveWindow,count:Int):Int =
        Math.round((if(w.heightDp<480||w.heightDp<count*63+76)52 else 60)*w.density)
    @JvmStatic fun railGapPx(w:AdaptiveWindow):Int = Math.round(4*w.density)
    @JvmStatic fun railLastCenterPx(w:AdaptiveWindow,count:Int):Int {
        val cell=railCellHeightPx(w,count);val gap=railGapPx(w)
        val inset=Math.round(4*w.density)+Math.round(3*w.density)
        val last=Math.round(w.heightPx*.5f+maxOf(0,count-1)*(cell+gap)*.5f)
        return last.coerceIn(cell/2,maxOf(cell/2,w.heightPx-inset-cell/2))
    }
    @JvmStatic fun mountRail(h:MainActivity,routes:ArrayList<Int>,inGame:Boolean){
        val aw=AdaptiveWindow.of(h);val d=aw.density;val side=Math.round(4*d);val pad=Math.round(3*d)
        val width=maxOf(Math.round(56*d),aw.railWidthPx()-2*side)
        val cellHeight=railCellHeightPx(aw,routes.size);val gap=railGapPx(aw)
        val short=cellHeight==Math.round(52*d)
        val logoReserve=Math.round(52*d)
        val stackHeight=routes.size*cellHeight+maxOf(0,routes.size-1)*gap
        val hasMark=!short&&aw.heightPx>=stackHeight+2*(logoReserve+side+pad)
        val plate=FrameLayout(h).apply{tag="home-nav-tabs";background=h.bg(PANEL,LINE,15f);clipChildren=false;setPadding(pad,pad,pad,pad)}
        val column=h.vertical().apply{tag="home-nav-stack";gravity=Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL}
        val sc=PanelScrollbars.create(h).apply{
            isFillViewport=true;isVerticalScrollBarEnabled=false
            if(hasMark)setPadding(0,logoReserve,0,logoReserve)
        }
        sc.addView(column,FrameLayout.LayoutParams(-1,-2));plate.addView(sc,FrameLayout.LayoutParams(-1,-1))
        // The wordmark is ornamental, not a navigation cell. Reserve equal space
        // above/below the route stack to retain its physical vertical center.
        if(hasMark){
            val mark=ImageView(h);val icon=h.resources.getIdentifier("icon_foreground","mipmap",h.packageName)
            if(icon!=0)mark.setImageResource(icon);mark.scaleType=ImageView.ScaleType.FIT_CENTER;mark.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            plate.addView(mark,FrameLayout.LayoutParams(-1,Math.round(44*d),Gravity.TOP))
        }
        for(n in routes){
            val name=h.homeTabLabel(n);val selected=n==selectedRoute(h);val active=n==8&&inGame
            val cell=h.vertical().apply{gravity=Gravity.CENTER;tag="route-$n";contentDescription=if(active)"Grimoire, in game" else name;isSelected=selected;isFocusable=true}
            val color=if(selected)GOLD else MUTED;cell.background=selectionSurface(h,selected,active,true)
            val icon=ImageView(h);val glyph=if(short)20 else 24;icon.setImageDrawable(IconGlyph.drawable(h,h.homeTabIcon(n),color,glyph))
            val size=Math.round(glyph*d);cell.addView(icon,LinearLayout.LayoutParams(size,size))
            val label=h.text(name,10.5f,color,false);label.setSingleLine(true);label.ellipsize=null;label.gravity=Gravity.CENTER;label.includeFontPadding=false
            label.setAutoSizeTextTypeUniformWithConfiguration(Math.round(8*d),Math.round(12*d),1,TypedValue.COMPLEX_UNIT_PX)
            cell.addView(label,LinearLayout.LayoutParams(-1,-2))
            if(active){
                val chip=statusChip(h).apply{
                    setPadding(Math.round(2*d),0,Math.round(2*d),0)
                    setAutoSizeTextTypeUniformWithConfiguration(Math.round(7*d),Math.round(10*d),1,TypedValue.COMPLEX_UNIT_PX)
                }
                cell.addView(chip,LinearLayout.LayoutParams(-1,Math.round(13*d)).apply{
                    topMargin=Math.round(d)
                })
            }
            cell.setOnClickListener{h.haptic();h.navigateHomeTab(n)};h.pressFeedback(cell)
            column.addView(cell,LinearLayout.LayoutParams(-1,cellHeight).apply{topMargin=if(n==routes.first())0 else gap})
        }
        (h.root ?: return).addView(plate,FrameLayout.LayoutParams(width,-1,Gravity.LEFT or Gravity.TOP).apply{setMargins(side,side,0,side)})
        HomeNavigationDrag.bind(h,plate,routes)
        plate.post{val selected=plate.findViewWithTag<View>("route-${h.currentHomeTab}");if(selected!=null&&selected.bottom>sc.scrollY+sc.height-sc.paddingTop-sc.paddingBottom)sc.scrollTo(0,selected.bottom-sc.height+sc.paddingTop+sc.paddingBottom)}
    }
    @JvmStatic fun mountFold(h:MainActivity,routes:ArrayList<Int>,inGame:Boolean,w:AdaptiveWindow){
        val margin=Math.round(8*w.density);val cellMin=Math.round(48*w.density)
        val leftW=maxOf(1,w.leftPanePx()-2*margin);val rightW=maxOf(1,w.rightPanePx()-2*margin)
        val count=routes.size
        var split=Math.round(count*leftW.toFloat()/maxOf(1,leftW+rightW)).coerceIn(1,count-1)
        while(split*cellMin>leftW&&split>1)split--
        while((count-split)*cellMin>rightW&&split<count-1)split++
        val nav=h.row().apply{tag="home-nav-tabs";gravity=Gravity.BOTTOM;clipChildren=false;clipToPadding=false;setPadding(margin,0,margin,0)}
        for(group in 0..1){
            if(group==1)nav.addView(View(h),LinearLayout.LayoutParams(w.hingeGapPx()+margin*2,1))
            val plate=h.row().apply{gravity=Gravity.CENTER_VERTICAL;background=h.bg(PANEL,LINE,15f);setPadding(Math.round(4*w.density),h.dp(3f),Math.round(4*w.density),h.dp(3f))}
            val begin=if(group==0)0 else split;val end=if(group==0)split else count
            for(i in begin until end){
                val n=routes[i];val selected=n==selectedRoute(h);val active=n==8&&inGame
                val cell=h.vertical().apply{gravity=Gravity.CENTER;tag="route-$n";isSelected=selected;isFocusable=true;contentDescription=if(active)"Grimoire, in game" else h.homeTabLabel(n)}
                cell.background=selectionSurface(h,selected,active,false)
                val art=ImageView(h);art.setImageDrawable(IconGlyph.drawable(h,h.homeTabIcon(n),if(selected)GOLD else MUTED,23));cell.addView(art,h.lp(23,23))
                val label=h.text(h.homeTabLabel(n),12f,if(selected)GOLD else MUTED,false)
                label.gravity=Gravity.CENTER;label.setSingleLine(true);label.includeFontPadding=false
                label.setAutoSizeTextTypeUniformWithConfiguration(maxOf(1,Math.round(8*w.density)),maxOf(2,Math.round(12*w.density)),1,TypedValue.COMPLEX_UNIT_PX)
                cell.addView(label,LinearLayout.LayoutParams(-1,-2))
                if(active)cell.addView(statusChip(h),LinearLayout.LayoutParams(-1,-2).apply{topMargin=h.dp(2f)})
                cell.setOnClickListener{h.haptic();h.navigateHomeTab(n)};h.pressFeedback(cell)
                plate.addView(cell,LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=Math.round(w.density);rightMargin=Math.round(w.density)})
            }
            nav.addView(plate,LinearLayout.LayoutParams(if(group==0)leftW else rightW,h.dp(70f)))
        }
        (h.root ?: return).addView(nav,FrameLayout.LayoutParams(-1,h.dp(70f),Gravity.BOTTOM).apply{bottomMargin=h.dp(9f)})
        HomeNavigationDrag.bind(h,nav,routes)
    }
    @JvmStatic fun mountPhone(h:MainActivity,routes:ArrayList<Int>,inGame:Boolean,window:AdaptiveWindow){
        fun dp(n:Int)=h.dp(n.toFloat())
        val density=h.resources.displayMetrics.density;val physicalWidth=window.widthDp
        val compact=physicalWidth/maxOf(1f,h.uiScale())<365&&routes.size>=5
        val six=routes.size>=6;val dense=six&&physicalWidth<430
        val side=if(dense)Math.round(4*density)else dp(14)
        val inner=if(dense)Math.round(2*density)else dp(5)
        val gap=if(dense)maxOf(0,Math.round(density))else dp(if(compact)1 else 2)
        val overflow=physicalWidth*density-2*side-2*inner-2*gap*routes.size<routes.size*Math.round(48*density)
        val tabs=h.row().apply{setPadding(inner,dp(4),inner,dp(4));clipChildren=false;clipToPadding=false;background=null}
        for(n in routes){
            val name=h.homeTabLabel(n);val selected=n==selectedRoute(h);val activeGrim=n==8&&inGame
            val cell=h.vertical().apply{gravity=Gravity.CENTER;minimumHeight=maxOf(dp(60),Math.round(48*density));background=null;tag="route-$n"}
            val icon=ImageView(h);icon.setImageDrawable(IconGlyph.drawable(h,if(n==2&&selected)"material:bookmark" else h.homeTabIcon(n),if(selected)GOLD else MUTED,24))
            cell.addView(icon,h.lp(24,24))
            val label=h.text(name,if(compact||six)12f else 13f,if(selected)GOLD else MUTED,false)
            label.gravity=Gravity.CENTER;label.setSingleLine(true);label.ellipsize=null
            val labelPx=label.textSize
            label.addOnLayoutChangeListener{_,l,_,r,_,_,_,_,_->
                val width=r-l-label.paddingLeft-label.paddingRight
                if(width>0){val measure=TextPaint(label.paint);measure.textSize=labelPx;val ink=measure.measureText(name)
                    val wanted=minOf(labelPx,labelPx*maxOf(1,width-2)/maxOf(1f,ink));if(abs(label.textSize-wanted)>.1f)label.setTextSize(TypedValue.COMPLEX_UNIT_PX,wanted)}
            }
            h.add(cell,label,-1,-2,0)
            cell.contentDescription=if(activeGrim)"Grimoire, in game" else name;cell.isSelected=selected;cell.isFocusable=true
            cell.setOnClickListener{h.haptic();h.navigateHomeTab(n)};h.pressFeedback(cell)
            tabs.addView(cell,LinearLayout.LayoutParams(if(overflow)Math.round(48*density)else 0,-1,if(overflow)0f else 1f).apply{leftMargin=gap;rightMargin=gap})
        }
        val frame=FrameLayout(h).apply{clipChildren=false;clipToPadding=false}
        val chipSpace=dp(16)
        val plate=FrameLayout(h).apply{background=h.bg(PANEL,LINE,15f)}
        frame.addView(plate,FrameLayout.LayoutParams(-1,dp(70),Gravity.BOTTOM))
        val indicator=View(h).apply{tag="home-nav-indicator";background=h.innerBg(RAISED,0,15f,5f);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        frame.addView(indicator,FrameLayout.LayoutParams(0,0))
        val outline=if(inGame)View(h).apply{tag="grimoire-tab-outline";background=h.innerBg(Color.TRANSPARENT,GOLD,15f,5f);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}else null
        outline?.let{frame.addView(it,FrameLayout.LayoutParams(0,0,Gravity.TOP or Gravity.LEFT))}
        frame.addView(tabs,FrameLayout.LayoutParams(-1,dp(70),Gravity.BOTTOM))
        val chip=if(inGame)h.text("In Game",10f,GOLD,false).apply{
            tag="grimoire-in-game-chip";gravity=Gravity.CENTER;includeFontPadding=false;setPadding(0,0,0,0)
            typeface=AppTypography.body(h,h.data.bodyFont);background=AttachedChipBackground(h);setSingleLine(true);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }else null
        chip?.let{frame.addView(it,1,FrameLayout.LayoutParams(dp(58),dp(20),Gravity.TOP or Gravity.LEFT));tabs.bringToFront()}
        val update=Runnable{
            val n=routes.indexOf(selectedRoute(h)).coerceAtLeast(0);val v=tabs.getChildAt(n)?:return@Runnable
            if(v.width<=0)return@Runnable
            if(!h.isSlidingHomeIndicator(indicator)&&!isMovingIndicator(indicator)){
                val mark=indicator.layoutParams as FrameLayout.LayoutParams
                val mw=v.width;val mh=maxOf(1,tabs.height-dp(8))
                if(mark.width!=mw||mark.height!=mh){mark.width=mw;mark.height=mh;indicator.layoutParams=mark}
                indicator.x=v.left.toFloat();indicator.y=(chipSpace+dp(4)).toFloat()
            }
            if(chip!=null&&outline!=null){
                val grim=tabs.getChildAt(routes.indexOf(8));if(grim!=null&&grim.width>0){
                    val width=grim.width;val tabTop=chipSpace+grim.top
                    fun place(view:View,top:Int,hgt:Int){
                        val p=view.layoutParams as FrameLayout.LayoutParams
                        if(p.width!=width||p.height!=hgt||p.leftMargin!=grim.left||p.topMargin!=top){
                            p.width=width;p.height=hgt;p.leftMargin=grim.left;p.topMargin=top;view.layoutParams=p
                        }
                        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(hgt,View.MeasureSpec.EXACTLY))
                        view.layout(grim.left,top,grim.right,top+hgt)
                    }
                    place(outline,tabTop,grim.height)
                    // Extend the open chip edges down behind the cell's true
                    // rounded top so each edge meets the vertical tab outline.
                    val shape=outline.background as? android.graphics.drawable.GradientDrawable
                    val radius=shape?.cornerRadii?.getOrNull(0)?:shape?.cornerRadius?:dp(8).toFloat()
                    val seam=(kotlin.math.ceil(radius).toInt()+dp(1)).coerceIn(dp(2),maxOf(dp(2),grim.height/2))
                    place(chip,0,tabTop+seam)
                    (chip.background as? AttachedChipBackground)?.exposedTopPx=tabTop.toFloat()
                    chip.setPadding(0,0,0,seam)
                    val max=dp(10).toFloat();val font=TextPaint(chip.paint);font.textSize=max
                    val needed=font.measureText("In Game");chip.setTextSize(TypedValue.COMPLEX_UNIT_PX,minOf(max,max*maxOf(1,width-dp(6))/maxOf(1f,needed)))
                }
            }
        }
        tabs.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->update.run()};tabs.post(update)
        val navigation:View=if(overflow){
            val strip=HorizontalScrollView(h).apply{isHorizontalScrollBarEnabled=false;isFillViewport=true;clipChildren=false;clipToPadding=false}
            frame.minimumWidth=routes.size*(Math.round(48*density)+gap*2)+inner*2;strip.addView(frame,FrameLayout.LayoutParams(-2,-1))
            val reveal=Runnable{
                val index=routes.indexOf(h.currentHomeTab);if(index<0)return@Runnable
                val selected=tabs.getChildAt(index)?:return@Runnable;if(selected.width==0||strip.width==0)return@Runnable
                var x=strip.scrollX;if(selected.left<x)x=selected.left-gap else if(selected.right>x+strip.width)x=selected.right+gap-strip.width
                x=x.coerceIn(0,maxOf(0,tabs.width-strip.width));if(h.data.reduceMotion)strip.scrollTo(x,0)else strip.smoothScrollTo(x,0)
            }
            strip.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->reveal.run()};strip.post(reveal);strip
        }else frame
        navigation.tag="home-nav-tabs"
        (h.root ?: return).addView(navigation,FrameLayout.LayoutParams(-1,dp(70)+chipSpace,Gravity.BOTTOM).apply{setMargins(side,0,side,dp(9))})
        HomeNavigationDrag.bind(h,navigation,routes)
    }
}

internal object HomeTabSettings {
    @JvmStatic fun fixed(h:MainActivity,id:Int):LinearLayout{
        val row=h.row();row.gravity=Gravity.CENTER_VERTICAL
        val icon=ImageView(h);icon.setImageDrawable(IconGlyph.drawable(h,h.homeTabIcon(id),GOLD,24));row.addView(icon,h.lp(40,48))
        val label=h.text(h.homeTabLabel(id),15f,TEXT,false);label.gravity=Gravity.CENTER_VERTICAL
        row.addView(label,LinearLayout.LayoutParams(0,h.dp(48f),1f));h.add(row,h.text("Always visible",12f,MUTED,false),-2,-2,0);return row
    }
}
