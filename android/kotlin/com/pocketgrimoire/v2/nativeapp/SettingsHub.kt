package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import android.view.animation.PathInterpolator
import java.util.function.Consumer

/** The native settings scene: one page model, independently mounted in phone or adaptive split views. */
internal class SettingsHub(@JvmField val h: MainActivity, @JvmField val host: LinearLayout) {
    companion object {
        @JvmField val NAMES = arrayOf("Appearance", "Navigation & Touch", "Grimoire", "Library & Export", "Data & Privacy", "About & Help")
        @JvmField val ICONS = arrayOf("palette", "layout-grid", "book-open", "file-text", "folder-open", "info")
        @JvmField val DETAILS = arrayOf("Themes, materials and type", "Home, motion and hints", "Table, panels and gestures", "Characters, scripts and PDF", "Backups, privacy and reset", "Version, credits and guide")
        @JvmField val ROUTES = arrayOf("appearance", "personalization", "grimoire", "scripts", "data", "about")
        @JvmField val GROUPS = arrayOf("Customize", "Storytelling", "System & Support")
        @JvmStatic fun touchDp(h: MainActivity): Int = maxOf(48, Math.ceil((h.touchSize() / (h.resources.displayMetrics.density * h.layoutScale())).toDouble()).toInt())
        @JvmStatic fun tactileToggle(h: MainActivity, host: LinearLayout, label: String, value: Boolean, on: Consumer<Boolean>) {
            h.switchRow(host, label, value, on)
            val control = host.getChildAt(host.childCount - 1)
            control.minimumHeight = maxOf(h.touchSize(), h.dp(52f))
            control.layoutParams = control.layoutParams.apply { height = -2 }
        }
        @JvmStatic fun readableAction(h: MainActivity, glyph: String, label: String, action: Runnable): LinearLayout {
            val row = h.actionRow(glyph, label, action)
            val title = row.getChildAt(1) as TextView
            title.setSingleLine(false)
            title.setHorizontallyScrolling(false)
            h.fitTwoLines(title, 10.5f, 15f)
            row.minimumHeight = maxOf(h.touchSize(), h.dp(52f))
            return row
        }
        @JvmStatic fun readablePill(h: MainActivity, label: String, primary: Boolean, run: Runnable): TextView =
            h.pill(label, primary, run).apply { h.fitTwoLines(this, 11f, 14f); minHeight = maxOf(h.touchSize(), h.dp(48f)) }
        @JvmStatic fun split(h: MainActivity): Boolean {
            val w = AdaptiveWindow.of(h)
            return w.workspace() && if (w.separatingHinge() == null) w.widthDp >= 720
                else w.leftPanePx() >= Math.round(220 * w.density) && w.rightPanePx() >= Math.round(320 * w.density)
        }
    }

    @JvmField val splitMode = split(h)
    @JvmField var page: LinearLayout? = null
    @JvmField var splitHost: LinearLayout? = null
    @JvmField var splitNav: LinearLayout? = null
    @JvmField var detailScroll: ScrollView? = null
    @JvmField var categoryScroll: ScrollView? = null
    @JvmField var detailTitle: TextView? = null
    @JvmField var fittedHeader: TextView? = null
    @JvmField var fittedListener: View.OnLayoutChangeListener? = null
    @JvmField var detailTitleListener: View.OnLayoutChangeListener? = null
    @JvmField var detailWidth = 0
    @JvmField var customThemeAnimator: ValueAnimator? = null
    private val body get() = requireNotNull(page)
    private fun dp(n: Int) = h.dp(n.toFloat())
    private val density get() = h.resources.displayMetrics.density
    private fun size(w: Int, height: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, height, weight)
    private fun add(target: LinearLayout, view: View, height: Int = -2, gap: Int = 0) = h.add(target, view, -1, height, gap)
    private fun card() = h.card()
    private fun headingText(target: LinearLayout, title: String) = h.sectionSubheading(target, title)
    private fun toggle(target: LinearLayout, label: String, value: Boolean, action: Consumer<Boolean>) = tactileToggle(h,target,label,value,action)
    init { draw(false, 1) }

    fun visibleRoute(): String = if (splitMode && h.settingsRoute.isEmpty()) "appearance" else h.settingsRoute
    fun selectedCategory(): String = visibleRoute().substringBefore("/")
    fun child(): Boolean = if (splitMode) h.settingsRoute.contains("/") || h.settingsRoute=="archives" else h.settingsRoute.isNotEmpty()
    fun scroller(): ScrollView? {
        if (splitMode) return detailScroll
        var v: View = host
        while (v.parent is View) { v = v.parent as View; if (v is ScrollView) return v }
        return null
    }
    private fun standaloneWidth():Int {
        val available=maxOf(1,AdaptiveWindow.of(h).widthPx-host.paddingLeft-host.paddingRight)
        return minOf(available,Math.round(680*density))
    }
    fun usableWidthDp(): Int = Math.round((if(splitMode&&detailWidth>0)detailWidth else standaloneWidth())/density)
    fun remember() { scroller()?.let { h.settingsOffsets[visibleRoute()] = it.scrollY } }
    fun parent(route: String): String = when { route=="archives" -> h.settingsArchivesParent; route.contains("/") -> route.substringBeforeLast("/"); else -> "" }
    /** Recreate a real predecessor viewport even after a theme refresh or
     * a resize cleared transient views. Never leave predictive Back sliding
     * the current viewport over an empty background. */
    fun previousPage(): View? {
        if(!child())return null
        val route=parent(h.settingsRoute)
        val old=page
        val previewPage=h.vertical()
        try { page=previewPage;populate(route) } finally { page=old }
        val previousHost=h.vertical().apply {
            if(!splitMode){
                setPadding(host.paddingLeft,host.paddingTop,host.paddingRight,host.paddingBottom)
                gravity=Gravity.CENTER_VERTICAL
            }
        }
        previousHost.addView(previewPage,size(if(splitMode&&detailWidth>0)detailWidth else standaloneWidth(),-2).apply{gravity=Gravity.CENTER_HORIZONTAL})
        return h.scroll(previousHost).apply{
            isFillViewport=!splitMode
            tag=h.settingsOffsets.getOrDefault(route,0)
        }
    }
    fun back(): Boolean = back(true)
    fun back(animate:Boolean):Boolean { if (!child()) return false; go(parent(h.settingsRoute),-1,animate);return true }
    fun gotoPage(route:String,dir:Int)=go(route,dir,true)
    private fun go(route:String,dir:Int,animate:Boolean) {
        if(splitMode&&route==visibleRoute())return
        remember()
        if(route=="archives"&&h.settingsRoute!="archives")h.settingsArchivesParent=h.settingsRoute.takeUnless{it.endsWith("archives")}?:""
        h.settingsRoute=route;draw(animate,dir)
    }
    fun findDescription(v: View, desc: String): View? {
        if (desc.contentEquals(v.contentDescription ?: "")) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findDescription(v.getChildAt(i), desc)?.let { return it }
        return null
    }
    fun repaint() {
        remember()
        val desc = page?.findFocus()?.contentDescription?.toString()
        draw(false, 1)
        if (desc != null) findDescription(body, desc)?.requestFocus()
    }
    fun draw(animate: Boolean, dir: Int) {
        val oldMotion=customThemeAnimator;customThemeAnimator=null;oldMotion?.cancel()
        val route = visibleRoute()
        if (splitMode) mountSplit(route) else {
            host.removeAllViews(); host.gravity = Gravity.CENTER_VERTICAL
            page = h.vertical(); host.addView(body,size(standaloneWidth(),-2).apply{gravity=Gravity.CENTER_HORIZONTAL})
        }
        body.tag = "settings-page:$route"
        if (!syncHeader() && child() && !splitMode) heading(caption(route))
        populate(route)
        val shown = body
        val y = h.settingsOffsets.getOrDefault(route, 0)
        scroller()?.let { sc -> if (animate) sc.scrollTo(0, 0); sc.post { if (page === shown && route == visibleRoute()) sc.scrollTo(0, y) } }
        if (animate && !h.data.reduceMotion) { shown.translationX = (dir * dp(22)).toFloat(); shown.alpha = 0f; shown.animate().translationX(0f).alpha(1f).setDuration(200).start() }
        h.updateBackRegistration()
    }

    private fun populate(route:String){
        when(route){
            "appearance" -> appearance()
            "appearance/colours" -> colours()
            "appearance/surface" -> material()
            "appearance/typography" -> typography()
            "personalization" -> personalization()
            "grimoire" -> grimoire()
            "scripts" -> scriptPreferences()
            "data" -> data()
            "archives", "data/archives" -> h.renderGames(body)
            "about" -> about()
            else -> root()
        }
    }

    fun mountSplit(route: String) {
        val w = AdaptiveWindow.of(h)
        val width = maxOf(1, w.widthPx - host.paddingLeft - host.paddingRight)
        // Tall tablets are held at the sides. Keep short preference groups
        // near the middle, while overflowing groups still use the full viewport.
        val handReach=w.heightDp>=850&&w.heightDp>w.widthDp
        val left = if (w.separatingHinge() != null) maxOf(dp(180), w.leftPanePx()-host.paddingLeft-dp(6))
            else minOf(Math.round(248*density),maxOf(Math.round(180*density),Math.round(width*.27f)))
        val gutter = if (w.separatingHinge() != null) w.hingeGapPx()+dp(12) else dp(12)
        detailWidth = maxOf(1, minOf(width-left-gutter, Math.round(760*w.density)))
        if (splitHost?.parent !== host) {
            host.removeAllViews(); host.gravity=Gravity.TOP
            val split=h.row().apply { tag="settings-adaptive-split";gravity=Gravity.TOP }
            splitHost=split;host.addView(split,size(-1,-1))
            val nav=h.vertical().apply { setPadding(dp(6),dp(6),dp(6),dp(6));gravity=Gravity.CENTER_HORIZONTAL }
            splitNav=nav
            val categories=h.scroll(nav).apply { isFillViewport=false;tag="settings-category-scroll";background=h.bg(MainActivity.SURFACE,MainActivity.LINE,14f) }
            // The navigation occupies a reserved pane, not a full-height empty card.
            val navSlot=FrameLayout(h)
            val navWidth=minOf(left, maxOf(Math.round(280*density),dp(236)))
            categoryScroll=categories
            navSlot.addView(categories,FrameLayout.LayoutParams(navWidth,-2,(if(handReach)Gravity.CENTER_VERTICAL else Gravity.TOP) or Gravity.CENTER_HORIZONTAL))
            split.addView(navSlot,size(left,-1))
            val right=h.vertical();split.addView(right,size(0,-1,1f).apply { leftMargin=gutter })
            detailTitle=h.title("",21f).apply { gravity=Gravity.CENTER_VERTICAL }
            add(right,requireNotNull(detailTitle),44,5)
            detailScroll=PanelScrollbars.create(h).apply { isFillViewport=false;tag="settings-detail-scroll" }
            right.addView(detailScroll,size(-1,0,1f))
        }
        val title=requireNotNull(detailTitle)
        title.layoutParams=(title.layoutParams as LinearLayout.LayoutParams).apply { this.width=detailWidth;gravity=Gravity.CENTER_HORIZONTAL }
        title.text=UiLabels.titleCase(caption(route));title.contentDescription=caption(route)+" settings";title.typeface=h.titleFont
        detailTitleListener?.let(title::removeOnLayoutChangeListener);detailTitleListener=h.fitMeasuredHeading(title,21f)
        val categories=requireNotNull(categoryScroll)
        val nav=requireNotNull(splitNav)
        val y=categories.scrollY;nav.removeAllViews()
        val saved=compactTile("folder-open","Saved Games & Archives",archiveSubtitle(),Runnable{gotoPage("archives",1)},route=="archives")
        saved.tag="settings-archives";saved.isSelected=route=="archives";nav.addView(saved,size(-1,-2).apply{topMargin=dp(3);gravity=Gravity.CENTER_HORIZONTAL})
        for(i in ROUTES.indices){
            if(i%2==0)groupHeading(nav,GROUPS[i/2],true)
            val chosen=ROUTES[i]==selectedCategory()
            val row=h.row().apply { gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),dp(9),dp(7),dp(9));background=h.innerBg(if(chosen)MainActivity.RAISED else MainActivity.SURFACE,if(chosen)MainActivity.GOLD else 0,14f,5f);isSelected=chosen }
            row.addView(ImageView(h).apply { setImageDrawable(IconGlyph.drawable(h,ICONS[i],if(chosen)MainActivity.GOLD else MainActivity.MUTED,22));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO },h.lp(34,34))
            val words=h.vertical()
            add(words,h.text(NAMES[i],14f,if(chosen)MainActivity.GOLD else MainActivity.TEXT,false).apply { typeface=AppTypography.bold(h,h.data.bodyFont);maxLines=2 },gap=3)
            add(words,h.text(DETAILS[i],11f,MainActivity.MUTED,false).apply { maxLines=3 })
            row.addView(words,size(0,-2,1f).apply { leftMargin=dp(7) })
            if(chosen) row.addView(ImageView(h).apply { setImageDrawable(IconGlyph.drawable(h,"check",MainActivity.GOLD,18));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO },h.lp(22,22))
            row.contentDescription=NAMES[i]+" · "+DETAILS[i]+if(chosen)", selected" else ""
            row.minimumHeight=maxOf(h.touchSize(),dp(58));row.tag="settings-category:${ROUTES[i]}";row.isFocusable=true;row.setOnClickListener{h.haptic();gotoPage(ROUTES[i],1)};h.pressFeedback(row)
            nav.addView(row,size(-1,-2).apply{topMargin=dp(3);gravity=Gravity.CENTER_HORIZONTAL})
        }
        categories.post{categories.scrollTo(0,y)}
        val details=requireNotNull(detailScroll)
        val column=details.parent as LinearLayout
        val center=handReach&&!route.startsWith("appearance")
        column.gravity=if(center)Gravity.CENTER_VERTICAL else Gravity.TOP
        details.layoutParams=if(center)size(-1,-2) else size(-1,0,1f)
        details.removeAllViews();page=h.vertical().apply{setPadding(0,0,0,dp(8))}
        details.addView(body,FrameLayout.LayoutParams(detailWidth,-2,Gravity.CENTER_HORIZONTAL))
    }

    fun caption(route: String): String = when(route) {
        "appearance" -> "Appearance";"appearance/colours"->"Theme & colour";"appearance/surface"->"Material";"appearance/typography"->"Typography & scale"
        "archives","data/archives"->"Saved Games";in ROUTES->NAMES[ROUTES.indexOf(route)];else->"Settings"
    }
    fun syncHeader(): Boolean {
        val anchor=if(splitMode)host else scroller()?:return false
        val shell=anchor.parent as? LinearLayout ?: return false
        var bar:LinearLayout?=null
        for(i in 0 until shell.childCount){val sibling=shell.getChildAt(i);if(sibling===anchor)break;if(sibling is LinearLayout)bar=sibling}
        val header=bar?:return false
        header.findViewWithTag<View>("settings-header-back")?.let{if(it.parent===header)header.removeView(it)}
        var label=header.findViewWithTag<View>("settings-header-title") as? TextView
        if(label==null)for(i in 0 until header.childCount){val c=header.getChildAt(i);if(c is TextView && "Settings".contentEquals(c.text)){label=c;break}}
        val text=label?:return false;text.tag="settings-header-title"
        var display=if(splitMode)"Settings" else caption(h.settingsRoute)
        if(child()&&!splitMode){
            display=when(h.settingsRoute){"appearance/colours"->"Colours";"appearance/typography"->"Typography";"personalization"->"Navigation & Touch";"data"->"Data & Privacy";else->display}
            val back=h.vectorButton("chevron-left","Back to "+caption(parent(h.settingsRoute)),Runnable{back()}).apply{tag="settings-header-back";background=h.bg(MainActivity.SURFACE,MainActivity.LINE,15f)}
            val target=maxOf(dp(48),h.touchSize());header.addView(back,0,size(target,target).apply{rightMargin=dp(8)})
        }
        text.typeface=h.titleFont;text.text=UiLabels.titleCase(display);text.contentDescription=display
        fittedListener?.let{fittedHeader?.removeOnLayoutChangeListener(it)}
        fittedHeader=text;fittedListener=h.fitMeasuredHeading(text,if(child())22f else 23f)
        return true
    }
    fun heading(label:String){
        val row=h.row();row.addView(h.vectorButton("chevron-left","Back to "+caption(parent(h.settingsRoute)),Runnable{back()}).apply{background=h.bg(MainActivity.SURFACE,MainActivity.LINE,15f)},h.lp(48,48))
        val title=h.title(label,21f).apply{h.fitLine(this,15f,21f);gravity=Gravity.CENTER_VERTICAL}
        row.addView(title,size(0,dp(48),1f).apply{leftMargin=dp(12)});add(body,row,48,12)
    }
    fun readableActionGroup(target:LinearLayout,caption:String,icons:Array<String>,labels:Array<String>,actions:Array<Runnable>){
        h.sectionLine(target,caption,null,7);val group=h.vertical().apply{background=h.bg(MainActivity.SURFACE,MainActivity.LINE,12f);clipToOutline=true}
        for(i in labels.indices){if(i>0)h.actionDivider(group);val row=readableAction(h,icons[i],labels[i],actions[i]);row.background=h.actionSurface(Color.TRANSPARENT,0,0f,MainActivity.TEXT);add(group,row)}
        add(target,group,gap=10)
    }

    private fun archiveSubtitle():String = when(val count=h.data.archives.length()){0->"No archived games";1->"1 saved game";else->"$count saved games"}
    private fun groupHeading(target:LinearLayout,title:String,compact:Boolean=false){
        val label=h.text(UiLabels.titleCase(title),if(compact)11f else 13f,MainActivity.MUTED,false).apply{
            tag="settings-group:$title";setPadding(dp(if(compact)8 else 3),0,0,0)
            if(android.os.Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
        }
        add(target,label,gap=3)
        label.layoutParams=(label.layoutParams as LinearLayout.LayoutParams).apply{topMargin=dp(if(compact)9 else 12)}
    }
    fun root(){
        val saved=compactTile("folder-open","Saved Games & Archives",archiveSubtitle(),Runnable{gotoPage("archives",1)},false)
        saved.tag="settings-archives";saved.minimumHeight=maxOf(h.touchSize(),dp(64));add(body,saved,gap=6)
        val usable=usableWidthDp()/maxOf(1f,h.uiScale())
        val pair=usable>=520
        for(group in GROUPS.indices){
            groupHeading(body,GROUPS[group])
            val row=if(pair)h.row() else null
            for(i in group*2..group*2+1){
                val cell=compactTile(ICONS[i],NAMES[i],DETAILS[i],Runnable{gotoPage(ROUTES[i],1)},false)
                cell.tag="settings-category:${ROUTES[i]}"
                cell.minimumHeight=maxOf(h.touchSize(),dp(62))
                if(row!=null)row.addView(cell,size(0,-1,1f).apply{if(i%2==1)leftMargin=dp(8)})
                else add(body,cell,gap=5)
            }
            if(row!=null)add(body,row,gap=5)
        }
        add(body,h.text(h.appVersionLabel(),12f,MainActivity.MUTED,false).apply { gravity=Gravity.CENTER;contentDescription=h.appVersionLabel() },30,8)
    }
    private fun activate(view:View,name:String,details:String,action:Runnable){
        view.contentDescription="$name · $details";view.isFocusable=true;view.setOnClickListener{h.haptic();action.run()};h.pressFeedback(view)
    }
    fun compactTile(glyph:String,name:String,details:String,action:Runnable,hero:Boolean):LinearLayout{
        val tile=h.row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(9),dp(6),dp(9),dp(6));background=h.bg(if(hero)MainActivity.PANEL else MainActivity.SURFACE,if(hero)MainActivity.GOLD else MainActivity.LINE,16f)}
        tile.addView(ImageView(h).apply{setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,22));background=h.bg(MainActivity.RAISED,0,10f);setPadding(dp(5),dp(5),dp(5),dp(5))},h.lp(34,36))
        val words=h.vertical()
        add(words,h.text(UiLabels.titleCase(name),14f,MainActivity.GOLD,false).apply{typeface=AppTypography.bold(h,h.data.bodyFont);setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(13).toFloat());maxLines=2;h.fitTwoLines(this,10f,13f)},gap=3)
        add(words,h.text(details,11f,MainActivity.MUTED,false).apply{h.fitTwoLines(this,9f,11f)})
        tile.addView(words,size(0,-2,1f).apply{leftMargin=dp(7)});activate(tile,name,details,action);return tile
    }
    fun rowTile(glyph:String,title:String,description:String,action:Runnable)=rowTile(body,glyph,title,description,action,false)
    fun rowTile(target:LinearLayout,glyph:String,title:String,description:String,action:Runnable,grouped:Boolean){
        val row=h.row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),dp(8),dp(9),dp(8));background=if(grouped)h.innerBg(MainActivity.SURFACE,0,16f,12f)else h.bg(MainActivity.SURFACE,MainActivity.LINE,13f)}
        row.addView(ImageView(h).apply{setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,22));setPadding(dp(6),dp(6),dp(6),dp(6));background=h.bg(MainActivity.RAISED,0,10f)},h.lp(38,38))
        val words=h.vertical();add(words,h.text(UiLabels.titleCase(title),15f,MainActivity.TEXT,false).apply{typeface=AppTypography.bold(h,h.data.bodyFont);h.fitTwoLines(this,11f,15f)},gap=2)
        add(words,h.text(description,12f,MainActivity.MUTED,false).apply{h.fitTwoLines(this,10f,12f)})
        row.addView(words,size(0,-2,1f).apply{leftMargin=dp(9)})
        row.addView(ImageView(h).apply{setImageDrawable(IconGlyph.drawable(h,"chevron-right",MainActivity.MUTED,18))},h.lp(22,30))
        row.minimumHeight=maxOf(h.touchSize(),dp(68));activate(row,title,description,action);add(target,row,gap=if(grouped)3 else 8)
    }
    private fun roomy()=usableWidthDp()/maxOf(1f,h.uiScale())>=560
    fun pairCards(left:LinearLayout,right:LinearLayout,equalHeight:Boolean=false,tagName:String?=null){
        if(roomy()){
            val pair=h.row().apply{gravity=Gravity.TOP;tag=tagName}
            val height=if(equalHeight)-1 else -2
            pair.addView(left,size(0,height,1f));pair.addView(right,size(0,height,1f).apply{leftMargin=dp(10)});add(body,pair,gap=10)
        }else{add(body,left,gap=10);add(body,right,gap=8)}
    }
    fun appearance(){
        if(!roomy()){colours();material();typography();return}
        // Presets and materials get equal emphasis, without stretched slider tracks.
        val half=(usableWidthDp()-12)/2
        pairCards(presetsCard(minOf(half,324)),textureCard(half,true),true,"appearance-overview-pair")
        val custom=card();customSection(custom,false);add(body,custom,gap=10)
        pairCards(shapeCard(),scaleCard(),true,"appearance-detail-pair")
        add(body,fontsCard(),gap=10)
    }
    fun label(keys:Array<String>,labels:Array<String>,key:String)=labels[maxOf(0,keys.indexOf(key))]
    private fun presetsCard(width:Int):LinearLayout {
        val theme=card();headingText(theme,"Theme")
        val modes=ThemePresets.modeControl(h,h.data.theme){mode->h.data.theme=mode;h.data.save();h.applyTheme();h.refreshSettingsPage()}
        add(theme,modes,touchDp(h),5)
        add(theme,View(h),4,0)
        ThemePresets.mount(h,theme,width,{ThemePresets.index(h.data.theme,h.data.accent,h.data.backgroundPalette)}){preset->
            if(ThemePresets.customExpanded(h)||ThemePresets.index(h.data.theme,h.data.accent,h.data.backgroundPalette)!=ThemePresets.VALUES.indexOf(preset)){
                h.data.accent=preset.accent;h.data.backgroundPalette=preset.background
                ThemePresets.setCustomExpanded(h,false)
                h.data.save();h.applyTheme();h.refreshSettingsPage()
            }
        }
        return theme
    }
    fun colours(){
        val theme=presetsCard(usableWidthDp())
        customSection(theme,true)
        add(body,theme,gap=10)
    }
    private fun customSection(theme:LinearLayout,divider:Boolean){
        if(divider)h.actionDivider(theme)
        val custom=FrameLayout(h).apply{tag="theme-custom-controls";clipChildren=true}
        val controls=h.vertical()
        custom.addView(controls,FrameLayout.LayoutParams(-1,-2))
        val toggle=h.pill("Custom theme",false,Runnable{}).apply{tag="theme-custom-toggle"}
        fun paintToggle(open:Boolean){
            toggle.contentDescription="Custom theme, "+if(open)"expanded" else "collapsed"
            IconGlyph.apply(toggle,if(open)"chevron-up" else "chevron-down",MainActivity.TEXT,17,true)
        }
        fun setHeight(height:Int){
            if(custom.layoutParams.height!=height)custom.layoutParams=custom.layoutParams.apply{this.height=height}
        }
        fun bringIntoView(){
            if(divider)return
            custom.post {
                if(!ThemePresets.customExpanded(h)||!custom.isAttachedToWindow)return@post
                val scroll=scroller()?:return@post
                val vp=IntArray(2);val start=IntArray(2);val end=IntArray(2)
                scroll.getLocationInWindow(vp);toggle.getLocationInWindow(start);custom.getLocationInWindow(end)
                if(end[1]+custom.height>vp[1]+scroll.height-dp(8)){
                    val y=maxOf(0,scroll.scrollY+start[1]-vp[1]-dp(8))
                    if(h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled())scroll.scrollTo(0,y)
                    else scroll.smoothScrollTo(0,y)
                }
            }
        }
        fun finish(open:Boolean){
            custom.visibility=if(open)View.VISIBLE else View.GONE
            setHeight(-2);controls.layoutParams=controls.layoutParams.apply{height=-2}
            custom.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            if(open)bringIntoView()
        }
        toggle.setOnClickListener{
            // Retarget from the live height, not the previous expansion endpoint.
            // A height animation naturally reflows every following card, including
            // siblings outside the Theme card, while clipping unrevealed controls.
            val open=!ThemePresets.customExpanded(h)
            ThemePresets.setCustomExpanded(h,open)
            paintToggle(open)
            val prior=customThemeAnimator
            val current=if(custom.visibility==View.GONE)0 else custom.layoutParams.height.takeIf{it>=0}?:custom.height
            customThemeAnimator=null;prior?.cancel()
            val width=theme.width-theme.paddingLeft-theme.paddingRight
            if(h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()||width<=0){
                if(open&&!divider)custom.addOnLayoutChangeListener(object:View.OnLayoutChangeListener{
                    override fun onLayoutChange(v:View,l:Int,t:Int,r:Int,b:Int,ol:Int,ot:Int,or:Int,ob:Int){
                        if(b<=t)return
                        custom.removeOnLayoutChangeListener(this);bringIntoView()
                    }
                })
                finish(open)
                return@setOnClickListener
            }
            custom.visibility=View.VISIBLE
            controls.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
            val expandedHeight=controls.measuredHeight
            val destination=if(open)expandedHeight else 0
            controls.layoutParams=controls.layoutParams.apply{height=expandedHeight}
            if(current==destination){finish(open);return@setOnClickListener}
            setHeight(current)
            custom.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val animator=ValueAnimator.ofInt(current,destination).apply{
                duration=240L;interpolator=PathInterpolator(.2f,0f,0f,1f)
                addUpdateListener{if(customThemeAnimator===it)setHeight(it.animatedValue as Int)}
                addListener(object:AnimatorListenerAdapter(){
                    override fun onAnimationEnd(a:Animator){
                        if(customThemeAnimator!==a)return
                        customThemeAnimator=null;finish(open)
                    }
                })
            }
            customThemeAnimator=animator;animator.start()
        }
        add(theme,toggle,touchDp(h),0)
        toggle.layoutParams=(toggle.layoutParams as LinearLayout.LayoutParams).apply{topMargin=dp(12)}
        AppearanceSettings.colours(h,controls,usableWidthDp()-24)
        if(h.data.theme=="midnight")add(controls,h.text("AMOLED uses a pure black background with tinted surfaces.",11f,MainActivity.MUTED,false),gap=1)
        add(theme,custom)
        val open=ThemePresets.customExpanded(h)
        custom.visibility=if(open)View.VISIBLE else View.GONE
        paintToggle(open)
    }
    private fun textureCard(width:Int=usableWidthDp(),paired:Boolean=false):LinearLayout=card().also{texture->
        headingText(texture,"Surface texture");AppearanceSettings.surface(h,texture,width-24,paired)
    }
    private fun shapeCard():LinearLayout=card().also{shape->
        headingText(shape,"Corner shape");AppearanceSettings.corners(h,shape)
    }
    fun material(){add(body,textureCard(),gap=10);add(body,shapeCard(),gap=8)}
    fun headingCycle(target:LinearLayout){
        val fonts=arrayOf("Metamorphous","Vinque","Literata");headingText(target,"Heading font")
        val faces=Array<Typeface?>(fonts.size){AppTypography.secondary(h,fonts[it])}
        val control=AnimatedSegments(h,fonts,null,maxOf(0,fonts.indexOf(h.data.secondaryFont))){i->h.data.secondaryFont=fonts[i];h.applyTheme();h.data.save();h.refreshSettingsContent()}.setOptionTypefaces(faces).setSelectionActionAfterAnimation(true)
        for(j in 0 until control.childCount){val sample=control.getChildAt(j) as TextView;sample.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);sample.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->
            val avail=maxOf(1,sample.width-sample.compoundPaddingLeft-sample.compoundPaddingRight-2).toFloat()
            val max=13*density*h.uiScale();val measure=Paint(sample.paint).apply{textSize=max};val ink=measure.measureText(sample.text.toString())
            val fit=if(ink>avail)max*avail/ink else max;if(kotlin.math.abs(sample.textSize-fit)>.25f)sample.setTextSize(TypedValue.COMPLEX_UNIT_PX,fit)
        }}
        add(target,control,touchDp(h),5)
    }
    private fun fontsCard():LinearLayout {
        val fonts=card();headingText(fonts,"Typography");headingCycle(fonts);h.actionDivider(fonts)
        rowTile(fonts,"book-open","Interface & text font",h.data.bodyFont,Runnable{h.fontOptions(false)},true);return fonts
    }
    private fun scaleCard():LinearLayout {
        val scale=card();headingText(scale,"Interface & text size");val label=h.title("${h.data.uiScale}%",19f);add(scale,label,gap=1)
        val ui=h.expressiveSlider().apply{contentDescription="Interface and text scale";max=6;progress=(GrimoireData.normalizedUiScale(h.data.uiScale)-80)/10}
        SettingSliderCommit.bind(ui,h.data.uiScale,{b,n,user->
            if(user){h.data.uiScale=80+10*n;label.text="${h.data.uiScale}%";b.contentDescription="Interface and text scale · ${h.data.uiScale}%"}
        },{_->h.data.save();h.refreshSettingsContent()},{80+10*it})
        add(scale,ui,touchDp(h))
        add(scale,h.text("Scale interface controls and text without changing your device settings.",12f,MainActivity.MUTED,false),gap=5)
        return scale
    }
    fun typography(){add(body,fontsCard(),gap=10);add(body,scaleCard(),gap=10)}
    fun personalization(){
        val home=card();headingText(home,"Home");rowTile(home,"layout-grid","Home Navigation","Choose visible tabs and their order",Runnable(h::customizeHomeTabs),true)
        if(!h.data.homeTabVisible(7)&&!h.getSharedPreferences("nocturne_ui_hints",android.content.Context.MODE_PRIVATE).getBoolean("wiki_pin_seen",false))add(home,h.text("Add the Wiki tab to Home navigation.",12f,MainActivity.MUTED,false),gap=5)
        h.actionDivider(home)
        rowTile(home,"columns-2","Home script columns",HomeGridEditor.columnsLabel(h.uiPersonalization.homeColumns()),Runnable{HomeGridEditor.chooseColumns(h,h.uiPersonalization.homeColumns()){n->h.uiPersonalization.setHomeColumns(n);h.refreshSettingsContent()}},true)
        h.actionDivider(home)
        val confirm=h.vertical().apply{visibility=View.GONE}
        val expand=Runnable{if(!h.data.reduceMotion)TransitionManager.beginDelayedTransition(home,AutoTransition().setDuration(180));confirm.visibility=if(confirm.visibility==View.VISIBLE)View.GONE else View.VISIBLE}
        rowTile(home,"rotate-cw","Reset Tile Sizes","Saved scripts and their order stay unchanged",expand,true)
        add(confirm,h.text("Reset all Home tiles to 1 × 1?",14f,MainActivity.TEXT,false),gap=8)
        val actions=h.row();val target=maxOf(dp(48),h.touchSize())
        actions.addView(h.pill("Cancel",false,expand),size(0,target,1f));actions.addView(h.pill("Reset",true){h.uiPersonalization.resetScriptSizes();expand.run();h.toast("Home script sizes reset")},size(0,target,1f).apply{leftMargin=dp(8)})
        add(confirm,actions,touchDp(h),6);add(home,confirm)
        add(body,home,gap=10)
        val interaction=card();headingText(interaction,"Touch & Motion")
        if(roomy()){
            val pair=h.row().apply{gravity=Gravity.CENTER_VERTICAL}
            val left=h.vertical();toggle(left,"Haptic feedback",h.data.haptics){h.data.haptics=it}
            val right=h.vertical();toggle(right,"Reduce motion",h.data.reduceMotion){h.data.reduceMotion=it}
            pair.addView(left,size(0,-2,1f));pair.addView(right,size(0,-2,1f).apply{leftMargin=dp(12)})
            add(interaction,pair,gap=3)
        }else{
            toggle(interaction,"Haptic feedback",h.data.haptics){h.data.haptics=it};h.actionDivider(interaction)
            toggle(interaction,"Reduce motion",h.data.reduceMotion){h.data.reduceMotion=it}
        }
        add(body,interaction,gap=10)
        val hints=card();headingText(hints,"Guidance")
        toggle(hints,"Contextual hints",FirstRunHelp.hintsEnabled(h)){FirstRunHelp.setHintsEnabled(h,it)};h.actionDivider(hints)
        rowTile(hints,"rotate-cw","Reset Hints","Show first-use hints again",Runnable{FirstRunHelp.reset(h)},true);add(body,hints,gap=10)
        if(h.uiPersonalization.needsBackup()){val backup=card();headingText(backup,"Backup");rowTile(backup,"file-down","Back Up Layout","Layout changes haven't been backed up",Runnable(h::backupRestorePage),true);add(body,backup,gap=10)}
    }
    fun scriptPreferences(){
        val homebrew=card();headingText(homebrew,"Community content")
        toggle(homebrew,"Homebrew discovery",h.data.homebrewDiscovery){h.data.homebrewDiscovery=it}
        add(homebrew,h.text("Show homebrew catalogues and suggestions. Imported scripts remain available when disabled.",12f,MainActivity.MUTED,false))
        val references=card();headingText(references,"Official content")
        rowTile(references,"rotate-cw","Update official content","Check for new characters and editions",Runnable{OfficialContentUpdates.show(h)},true)
        h.actionDivider(references)
        rowTile(references,"book-open-text","Update almanacs","Check for newer official reference pages",Runnable{OfficialAlmanacs.showDownload(h)},true);pairCards(homebrew,references)
        h.renderPdfSettings(body)
    }
    fun grimoire(){
        val players=card();headingText(players,"Player Display")
        toggle(players,"Grayscale character icons",h.data.grayscaleIcons){h.data.grayscaleIcons=it};h.actionDivider(players)
        toggle(players,"Show seat numbers",h.data.showSeats){h.data.showSeats=it};h.actionDivider(players)
        toggle(players,"Show player names",h.data.showNames){h.data.showNames=it}
        val night=card();headingText(night,"Night Order Markers")
        toggle(night,"First-night markers",h.data.showFirst){h.data.showFirst=it};h.actionDivider(night)
        toggle(night,"Other-night markers",h.data.showOther){h.data.showOther=it}
        pairCards(players,night,true,"grimoire-display-pair")

        val panels=card();headingText(panels,"Tabs & Panels");panels.tag="settings-grimoire-panels"
        rowTile(panels,"grip-vertical","Grimoire Tabs","Choose pull tabs and bottom tabs",Runnable(h::editPullTabs),true);h.actionDivider(panels)
        rowTile(panels,"sliders-horizontal","Player Controls","Arrange and resize controls",Runnable{PersonalizationEditor.show(h,null)},true);h.actionDivider(panels)
        rowTile(panels,"sliders-horizontal","Information Controls","Reorder sections and actions",Runnable{InfoLayoutEditor.show(h,null)},true)
        add(body,panels,gap=10)

        val info=card();headingText(info,"Information Tokens")
        val layout=AnimatedSegments(h,arrayOf("Horizontal","Vertical"),null,if(h.data.verticalInfoTokens)1 else 0){i->h.data.verticalInfoTokens=i==1;h.data.infoLayoutChosen=true;h.data.save()}.setContentDescriptions(arrayOf("Information tokens Horizontal","Information tokens Vertical"))
        add(info,layout,touchDp(h))
        if(usableWidthDp()/maxOf(1f,h.uiScale())>=500)
            layout.layoutParams=(layout.layoutParams as LinearLayout.LayoutParams).apply{width=dp(340);gravity=Gravity.START}
        add(body,info,gap=10)
        add(body,ReminderGutterSettings.card(h),gap=10)

        val nightPreferences=card();headingText(nightPreferences,"Night Order Panel")
        NightOrderPreferences.mount(h,nightPreferences,Runnable{})
        add(body,nightPreferences,gap=10)
        // Gesture actions and timing stay together at the end of Grimoire.
        add(body,PlayerRadialMenu.settingsCard(h),gap=10)
        InteractionPreferences.mount(h,body)
    }
    fun data(){
        if(h.data.recoveryPending()||h.data.damagedSave()!=null){
            val recovery=card();headingText(recovery,if(h.data.recoveryPending())"Saved Game Couldn't Be Restored" else "Damaged Save Retained")
            add(recovery,h.text(if(h.data.recoveryBlocked())"Your original data is kept, but saving is paused. Restore a backup before starting a game." else "The original data is preserved. Restore a previous backup if needed.",12f,MainActivity.MUTED,false),gap=8)
            rowTile(recovery,"file-down","Export Recovery File","Private recovery file, not a playable backup",Runnable{h.confirm("This recovery file may contain player roles and private notes. Save it somewhere private.",Runnable(h::exportDamagedSave))},true)
            if(h.data.recoveryPending()){h.actionDivider(recovery);rowTile(recovery,"file-up","Restore Full Backup","Choose a backup file",Runnable{h.pick(MainActivity.IMPORT_BACKUP)},true)}
            add(body,recovery,gap=10)
        }
        val backups=card();headingText(backups,"Saved Data")
        rowTile(backups,"folder-open","Saved Games & Archives",archiveSubtitle()+" · View and restore saved games",Runnable{gotoPage("data/archives",1)},true);h.actionDivider(backups)
        rowTile(backups,"file-down","Backup & Restore","Export appearance, layout or full game data",Runnable(h::backupRestorePage),true);add(body,backups,gap=10)
        val privacy=card();headingText(privacy,"Privacy");toggle(privacy,"Protect screenshots & Recents",h.data.privacyProtection){h.data.privacyProtection=it;h.applyPrivacyProtection()}
        add(privacy,h.text("Hide Nocturne from screenshots and recent-app previews.",12f,MainActivity.MUTED,false));add(body,privacy,gap=10)
        val reset=card();headingText(reset,"Reset");rowTile(reset,"rotate-cw","Reset Options","Choose which settings or saved data to clear",Runnable(h::resetOptions),true);add(body,reset,gap=10)
    }
    fun about(){
        val help=card();headingText(help,"Help");rowTile(help,"book-open","Personalize Nocturne","Theme, community content and navigation",Runnable{FirstRunHelp.replay(h)},true);add(body,help,gap=10)
        add(body,h.title(h.appVersionLabel(),17f).apply{h.fitTwoLines(this,12f,17f)},50,10)
        readableActionGroup(body,"Acknowledgements",Array(6){"external-link"},arrayOf("Pocket Grimoire","BotC Scripts","The Pandemonium Institute","Logo artwork · Micaela Dawn","Texture · John Forster (MIT)","Devil mask · Delapouite (CC BY 3.0)"),arrayOf(
            Runnable{h.openSite("https://www.pocketgrimoire.co.uk/")},Runnable{h.openSite("https://www.botcscripts.com/")},Runnable{h.openSite("https://bloodontheclocktower.com/")},Runnable{h.openSite("https://www.micaeladawn.com/")},Runnable{h.openSite("https://github.com/JohnForster/botc-icon-generator")},Runnable{h.openSite("https://game-icons.net/1x1/delapouite/devil-mask.html")}))
        rowTile("file-text","Town · source & licenses","View Source Notice",Runnable(h::townLicenses))
    }
}
