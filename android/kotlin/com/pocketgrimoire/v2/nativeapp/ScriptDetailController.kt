package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.IO
import com.pocketgrimoire.v2.nativeapp.ScriptTools.TEAMS
import com.pocketgrimoire.v2.nativeapp.ScriptTools.LABELS
import com.pocketgrimoire.v2.nativeapp.ScriptTools.definitelyOffline
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dp
import com.pocketgrimoire.v2.nativeapp.ScriptTools.touch
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shortLandscape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.space
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.t
import com.pocketgrimoire.v2.nativeapp.ScriptTools.button
import com.pocketgrimoire.v2.nativeapp.ScriptTools.iconAction
import com.pocketgrimoire.v2.nativeapp.ScriptTools.compactText
import com.pocketgrimoire.v2.nativeapp.ScriptTools.authorLink
import com.pocketgrimoire.v2.nativeapp.ScriptTools.cleanNote
import com.pocketgrimoire.v2.nativeapp.ScriptTools.tagLabels
import com.pocketgrimoire.v2.nativeapp.ScriptTools.canonicalSource
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saveIcon
import com.pocketgrimoire.v2.nativeapp.ScriptTools.inferType
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sampledRoleArt
import com.pocketgrimoire.v2.nativeapp.ScriptTools.detailRole
import com.pocketgrimoire.v2.nativeapp.ScriptTools.column
import com.pocketgrimoire.v2.nativeapp.ScriptTools.row
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sectionHeading
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sectionRule
import com.pocketgrimoire.v2.nativeapp.ScriptTools.add
import com.pocketgrimoire.v2.nativeapp.ScriptTools.open
import com.pocketgrimoire.v2.nativeapp.ScriptTools.Window
import com.pocketgrimoire.v2.nativeapp.ScriptTools.Explorer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.scriptLogo
import com.pocketgrimoire.v2.nativeapp.ScriptTools.detailHeroHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.TagWrap
import com.pocketgrimoire.v2.nativeapp.ScriptTools.DescriptionBlock
import com.pocketgrimoire.v2.nativeapp.ScriptTools.renderViewerRoles
import com.pocketgrimoire.v2.nativeapp.ScriptTools.showCharacterReference
import com.pocketgrimoire.v2.nativeapp.ScriptTools.RosterOverview
import com.pocketgrimoire.v2.nativeapp.ScriptTools.overviewRole
import com.pocketgrimoire.v2.nativeapp.ScriptTools.detail
import com.pocketgrimoire.v2.nativeapp.ScriptTools.showComments
import com.pocketgrimoire.v2.nativeapp.ScriptTools.openScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.meta
import com.pocketgrimoire.v2.nativeapp.ScriptTools.share
import com.pocketgrimoire.v2.nativeapp.ScriptTools.RoleLine
import com.pocketgrimoire.v2.nativeapp.ScriptTools.publicRole
import com.pocketgrimoire.v2.nativeapp.ScriptTools.roleLines

/** Native script description, roster, source comments, and contextual actions.
 * The public source data remains independent from private game state.
 */
internal object ScriptDetailController {
    @JvmStatic fun authorLink(label:TextView,raw:String,a:Activity,data:GrimoireData,use:Consumer<JSONArray>,save:Consumer<JSONArray>){
        val name=raw.trim();val enabled=name.isNotEmpty()&&!name.equals("Unknown author",true)
        label.setOnClickListener(if(enabled)View.OnClickListener{Explorer(a,data,use,save,null,null).apply{authorPage=name;start()}}else null)
        label.isClickable=enabled;label.isFocusable=enabled;label.contentDescription=if(enabled)"Scripts by $name" else null
        label.setTextColor(if(enabled)MainActivity.GOLD else MainActivity.MUTED)
    }
    @JvmStatic fun renderViewerRoles(h:MainActivity,parent:LinearLayout,lines:List<RoleLine>,viewer:CharacterViewer){
        for(k in TEAMS.indices){
            val group=ArrayList<GrimoireData.Role>();for(line in lines)if(line.team==TEAMS[k])group.add(publicRole(h.data,line))
            if(group.isEmpty())continue
            add(parent,sectionHeading(h,LABELS[k],if(k>=5)"sparkles" else "users",group.size.toString(),MainActivity.GOLD),if(shortLandscape(h))3 else 12)
            viewer.rows(parent,group,true,viewer.abilities,{r->CharacterPanel.show(h,r)},null,null)
        }
    }
    @JvmStatic fun showCharacterReference(a:Activity,lines:List<RoleLine>){
        val win=Window(a,"Character reference")
        if(a is MainActivity){
            val viewer=CharacterViewer(a,"reference",CharacterViewer.SINGLE,false);val roster=column(a)
            val redraw=Runnable{roster.removeAllViews();renderViewerRoles(a,roster,lines,viewer);viewer.animate(roster)}
            add(win.body,viewer.controls(redraw),0);add(win.body,roster,5);redraw.run();return
        }
        for(k in TEAMS.indices){
            val group=lines.filter{it.team==TEAMS[k]};if(group.isEmpty())continue
            add(win.body,sectionHeading(a,LABELS[k],if(k>=5)"sparkles" else "users",group.size.toString(),MainActivity.GOLD),16)
            for(role in group)add(win.body,detailRole(a,role),10)
        }
    }
    @JvmStatic fun overviewRole(a:Activity,role:RoleLine,abilities:Boolean):View{
        val row=row(a);row.gravity=Gravity.TOP
        val bitmap=sampledRoleArt(a,role,dp(a,36f),dp(a,36f))
        val icon=ImageView(a).apply{scaleType=ImageView.ScaleType.FIT_CENTER;if(bitmap!=null)setImageBitmap(bitmap)}
        if(bitmap==null&&a is MainActivity)RoleArtwork.bind(icon,a.data,role.raw)
        icon.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;row.addView(icon,LinearLayout.LayoutParams(dp(a,36f),dp(a,38f)))
        val text=column(a);text.setPadding(dp(a,4f),0,0,0);val light=Color.red(MainActivity.BG)>160
        val color=when(role.team){
            "minion","demon"->if(light)0xff972b35.toInt() else 0xffffa1aa.toInt()
            "fabled"->if(light)0xff87602b.toInt() else 0xffe8c27a.toInt()
            "loric"->if(light)0xff477044.toInt() else 0xffacd498.toInt()
            "traveller"->if(light)0xff76528b.toInt() else 0xffc9a5eb.toInt()
            else->if(light)0xff245b85.toInt() else 0xffa7caff.toInt()
        }
        val name=t(a,role.name,12,color,true).apply{includeFontPadding=false;setLineSpacing(0f,1f);setText(TravellerInk.text(role.name,role.team,light))};add(text,name,0)
        val ability=t(a,role.ability,11,MainActivity.TEXT,false).apply{includeFontPadding=false;setLineSpacing(0f,1f)}
        if(abilities)add(text,ability,0);row.addView(text,LinearLayout.LayoutParams(0,-2,1f))
        if(a is MainActivity){row.isFocusable=true;row.isClickable=true;row.contentDescription="Read ${role.name} character";row.setOnClickListener{CharacterPanel.show(a,publicRole(a.data,role))}}
        return row
    }

    /** Same MainActivity sheet used by glossary references; the body owns its real scroll and footer. */
    private class DetailSurface(val root:LinearLayout,val body:LinearLayout,val scroll:ScrollView,val native:Boolean,
                                private val visible:()->Boolean,private val close:()->Unit,private val dismissed:(Runnable)->Unit){
        fun showing()=visible()
        fun dismiss()=close()
        fun onDismiss(action:Runnable)=dismissed(action)
    }
    private fun nativeSurface(host:MainActivity,container:LinearLayout):DetailSurface{
        val body=host.vertical()
        val scroll=host.scroll(body).apply{isFillViewport=false}
        container.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        var detached=false
        container.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){}
            override fun onViewDetachedFromWindow(v:View){detached=true;container.removeOnAttachStateChangeListener(this)}
        })
        return DetailSurface(container,body,scroll,true,{!detached},{host.dismissUserSheet()},{action->
            container.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View){}
                override fun onViewDetachedFromWindow(v:View){container.removeOnAttachStateChangeListener(this);action.run()}
            })
        })
    }
    private fun windowSurface(win:Window)=DetailSurface(win.root,win.body,win.scroll,false,win::showing,win::dismiss,win::onDismiss)
    @JvmStatic fun detail(a:Activity,data:GrimoireData,item:JSONObject,result:JSONArray,edition:String?,use:Consumer<JSONArray>,save:Consumer<JSONArray>,refresh:Runnable?,onUse:Runnable?,pane:AdaptiveCataloguePane?,paneKey:String){
        if(pane==null&&a is MainActivity){
            a.openBottom("Script",836){container->renderDetail(a,data,item,result,edition,use,save,refresh,onUse,null,paneKey,nativeSurface(a,container))}
        }else{
            val win=if(pane!=null&&a is MainActivity)Window(a,"Script reference",pane,paneKey)else Window(a,"Script")
            renderDetail(a,data,item,result,edition,use,save,refresh,onUse,pane,paneKey,windowSurface(win))
        }
    }
    private fun renderDetail(a:Activity,data:GrimoireData,item:JSONObject,result:JSONArray,edition:String?,use:Consumer<JSONArray>,save:Consumer<JSONArray>,refresh:Runnable?,onUse:Runnable?,pane:AdaptiveCataloguePane?,paneKey:String,p:DetailSurface){
        val metadata=meta(result);val name=metadata.optString("name",item.optString("name","Script"))
        if(pane==null&&a is MainActivity){
            val channel=if(a.scriptsSaved)"scripts:saved" else if(a.scriptsHomebrew)"scripts:homebrew" else "scripts:discover"
            val ticket=AdaptiveCataloguePane.compactTicket(a,channel,paneKey)
            if(ticket>0)p.onDismiss{AdaptiveCataloguePane.closeCompact(a,channel,paneKey,ticket)}
        }
        val lines=roleLines(data,result)
        val primaryLogo=scriptLogo(a,name,edition);primaryLogo.contentDescription=name
        var heroH=Math.min(detailHeroHeight(a,primaryLogo,p.body),dp(a,if(pane!=null)92f else Math.min(175f,Math.max(128f,a.resources.configuration.screenHeightDp*.20f))))
        if(shortLandscape(a))heroH=Math.min(heroH,Math.round(64*a.resources.displayMetrics.density))
        if(!shortLandscape(a)&&pane==null)p.body.addView(primaryLogo,LinearLayout.LayoutParams(-1,heroH))
        var author=item.optString("author",metadata.optString("author",""))
        if(author.trim().isEmpty()&&!edition.isNullOrEmpty())author="The Pandemonium Institute"
        val version=metadata.optString("catalogue_version")
        val info=(if(author.isEmpty())"" else "$author  ·  ")+inferType(data,result)+(if(version.isEmpty())"" else " · v$version")
        val details=compactText(a,info,12,MainActivity.MUTED,false);details.setSingleLine(false);details.maxLines=3;details.gravity=Gravity.CENTER
        authorLink(details,author,a,data,use,save)
        val initialCap=Math.max(dp(a,170f),a.resources.displayMetrics.heightPixels-dp(a,180f)-heroH)
        val viewerHeader=row(a);val viewerBody=column(a);viewerHeader.gravity=Gravity.CENTER_VERTICAL
        viewerHeader.addView(details,LinearLayout.LayoutParams(0,-2,1f))
        var redrawRoster:Runnable?=null
        if(a is MainActivity){
            val viewer=CharacterViewer(a,if(shortLandscape(a))"script-short-landscape" else if(pane!=null)"script-tablet" else "script",if(pane!=null||shortLandscape(a))CharacterViewer.DOUBLE else CharacterViewer.FITTED,true)
            val redraw=Runnable{viewerBody.removeAllViews()
                if(viewer.mode==CharacterViewer.FITTED){val overview=RosterOverview(a,lines,initialCap,viewer.abilities);add(viewerBody,overview,0)}
                else renderViewerRoles(a,viewerBody,lines,viewer)
                viewer.animate(viewerBody)}
            redrawRoster=redraw
            val controls=viewer.controls(redraw)
            viewerHeader.addView(controls,LinearLayout.LayoutParams(CharacterViewer.compactWidth(a),touch(a)).apply{leftMargin=dp(a,6f)})
            redraw.run()
        }else{val overview=RosterOverview(a,lines,initialCap);add(viewerBody,overview,0)}
        if(shortLandscape(a)||pane!=null){
            val heroStrip=row(a);heroStrip.gravity=Gravity.CENTER_VERTICAL
            heroStrip.addView(primaryLogo,LinearLayout.LayoutParams(0,heroH,1.05f))
            if(pane!=null){
                // Separate metadata and compact controls from artwork on a short inspector.
                val metadataColumn=column(a);metadataColumn.gravity=Gravity.CENTER_VERTICAL
                (details.parent as? LinearLayout)?.removeView(details);metadataColumn.addView(details,LinearLayout.LayoutParams(-1,-2))
                viewerHeader.gravity=Gravity.CENTER;metadataColumn.addView(viewerHeader,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(a,4f)})
                heroStrip.addView(metadataColumn,LinearLayout.LayoutParams(0,-2,1.3f).apply{leftMargin=dp(a,8f)})
            }else heroStrip.addView(viewerHeader,LinearLayout.LayoutParams(0,-2,1.6f).apply{leftMargin=dp(a,6f)})
            add(p.body,heroStrip,0)
        }else add(p.body,viewerHeader,2)
        add(p.body,viewerBody,if(shortLandscape(a))3 else 7)
        // The cap is based on the opened window, not the live height of the
        // draggable panel. Moving the sheet no longer resizes its characters.
        if(a is MainActivity&&saved(data,result)){
            val localArt=HomebrewCatalog(data);val missing=localArt.missingScriptArt(result)
            if(missing>0){
                lateinit var retry:TextView
                retry=button(a,"Retain $missing character icons offline",false){
                    retry.isEnabled=false;retry.text="Retaining artwork…"
                    localArt.retainScriptArt(result).whenComplete{_,_->a.runOnUiThread{
                        if(p.showing()){redrawRoster?.run();val left=localArt.missingScriptArt(result);retry.text=if(left==0)"Artwork saved offline" else "$left icons unavailable · Retry";retry.isEnabled=left>0}
                    }}
                }
                IconGlyph.apply(retry,"download",MainActivity.TEXT,18,true);add(p.body,retry,7)
            }
        }
        val source=canonicalSource(metadata);val notes=metadata.optString("notes");val noteSection=DescriptionBlock(a)
        if(notes.isEmpty()&&source.isEmpty())noteSection.visibility=View.GONE
        else if(notes.isEmpty())noteSection.setStatus(if(definitelyOffline(a))"No saved notes" else "Loading script notes…",null)
        else noteSection.setNotes(notes)
        val tags=tagLabels(metadata.opt("tags"))
        if(tags.length()>0){
            add(p.body,sectionHeading(a,"Tags","bookmark","",MainActivity.GOLD),14);val chips=TagWrap(a)
            for(i in 0 until tags.length()){val tag=tags.optString(i);if(tag.isNotEmpty())chips.append(tag)}
            add(p.body,chips,7)
        }
        var remote:BotcPublicDetails?=null
        val rules=metadata.optJSONArray("bootlegger")
        if(rules!=null&&rules.length()>0){
            add(p.body,sectionHeading(a,"Custom setup","triangle-alert","",MainActivity.GOLD),14)
            val ruleGroup=column(a);ruleGroup.setPadding(dp(a,10f),dp(a,7f),dp(a,10f),dp(a,8f));ruleGroup.background=shape(a,MainActivity.SURFACE,MainActivity.LINE,10)
            for(i in 0 until rules.length()){
                if(i>0)ruleGroup.addView(sectionRule(a))
                val rule=t(a,"• "+rules.optString(i),13,MainActivity.TEXT,false);rule.setPadding(0,dp(a,6f),0,dp(a,6f));add(ruleGroup,rule,0)
            };add(p.body,ruleGroup,7)
        }
        add(p.body,noteSection,20)
        if(a is MainActivity)try{
            val homebrew=HomebrewCatalog.exportUri(metadata.optString("catalogue_url"))
            if(homebrew.path.startsWith("/s/")){
                val credit=button(a,"botchomebrew.wiki · Source",false){a.openSite(homebrew.toString())}
                IconGlyph.apply(credit,"external-link",MainActivity.TEXT,18,true);add(p.body,credit,8)
            }
        }catch(_:RuntimeException){}
        val wikiEdition=WikiUi.editionTitle(edition)
        if(a is MainActivity&&wikiEdition!=null){val wiki=button(a,"Open in Wiki",false){WikiUi.open(a,wikiEdition)};IconGlyph.apply(wiki,"book-open",MainActivity.TEXT,18,true);add(p.body,wiki,12)}
        if(source.isNotEmpty()||item.optJSONArray("comments")!=null){
            val comments=compactText(a,"View Comments",12,MainActivity.MUTED,false);comments.gravity=Gravity.CENTER
            IconGlyph.apply(comments,"material:chat",MainActivity.MUTED,16,true);comments.contentDescription="View public script comments";comments.setPadding(dp(a,6f),dp(a,6f),dp(a,6f),dp(a,6f))
            comments.background=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.PANEL,MainActivity.LINE,8),null)
            comments.isFocusable=true;comments.setOnClickListener{showComments(a,source,metadata.optString("catalogue_version"),remote,item.optJSONArray("comments"))}
            p.body.addView(comments,LinearLayout.LayoutParams(-1,touch(a)).apply{topMargin=dp(a,18f)})
            if(source.isNotEmpty()&&!definitelyOffline(a)){
                lateinit var loadNotes:Runnable
                loadNotes=Runnable{
                    if(metadata.optString("notes").isEmpty())noteSection.setStatus("Loading script notes…",null)
                    val versionWanted=metadata.optString("catalogue_version")
                    IO.execute{
                        try{
                            val page=BotcPublicDetails.fetch(source,versionWanted)
                            a.runOnUiThread{
                                if(p.showing()){
                                    remote=page
                                    if(page.notes.isNotEmpty()){noteSection.setNotes(page.notes);GrimoireData.put(metadata,"notes",page.notes)}
                                    else if(metadata.optString("notes").isEmpty())noteSection.setStatus("No notes for this version.",null)
                                    noteSection.visibility=View.VISIBLE;comments.text="View Comments (${page.comments.size})";IconGlyph.apply(comments,"material:chat",MainActivity.MUTED,16,true)
                                }
                            }
                        }catch(_:Exception){
                            a.runOnUiThread{if(p.showing()&&metadata.optString("notes").isEmpty())noteSection.setStatus("Notes unavailable · Retry",loadNotes)}
                        }
                    }
                };loadNotes.run()
            }
        }
        val narrowDetail=pane!=null&&pane.detailWidth<maxOf(dp(a,290f),3*touch(a)+dp(a,130f))
        val footer=if(narrowDetail)column(a)else row(a);footer.setPadding(dp(a,8f),dp(a,if(pane!=null)4f else 7f),dp(a,8f),dp(a,if(pane!=null)4f else 7f));footer.background=shape(a,MainActivity.SURFACE,MainActivity.LINE,16);footer.elevation=dp(a,8f).toFloat();if(pane!=null)footer.gravity=Gravity.CENTER
        val useScript=button(a,"Use script",true){
            if(a !is MainActivity){p.dismiss();onUse?.run()}
            if(!edition.isNullOrEmpty()&&a is MainActivity)a.useOfficialEdition(edition)else use.accept(result)
        };useScript.setPadding(space(a,4f),0,space(a,4f),0)
        footer.addView(useScript,if(narrowDetail)LinearLayout.LayoutParams(-1,touch(a))else if(pane!=null)LinearLayout.LayoutParams(minOf(dp(a,220f),maxOf(dp(a,120f),pane.detailWidth-3*touch(a)-dp(a,60f))),touch(a))else LinearLayout.LayoutParams(0,touch(a),2f))
        val actions=if(narrowDetail)row(a)else footer
        if(narrowDetail){actions.gravity=Gravity.END;footer.addView(actions,LinearLayout.LayoutParams(-1,touch(a)).apply{topMargin=dp(a,4f)})}
        for(action in listOf(saveIcon(a,data,result,save,refresh),iconAction(a,"material:share","Share script"){share(a,data,result)},iconAction(a,"material:open_in_new","Open script"){openScript(a,data,result)})){
            actions.addView(action,(if(pane!=null)LinearLayout.LayoutParams(touch(a),touch(a))else LinearLayout.LayoutParams(0,touch(a),1f)).apply{leftMargin=space(a,if(pane!=null)5f else 8f)})
        }
        p.root.addView(footer,LinearLayout.LayoutParams(-1,-2).apply{setMargins(if(p.native)0 else dp(a,12f),if(shortLandscape(a))dp(a,2f) else dp(a,5f),if(p.native)0 else dp(a,12f),if(shortLandscape(a))dp(a,3f) else dp(a,9f))})
    }

    @JvmStatic fun showComments(a:Activity,source:String,version:String,cached:BotcPublicDetails?,inline:JSONArray?){
        if(a is MainActivity)a.openBottom("Comments",620){container->renderComments(a,source,version,cached,inline,nativeSurface(a,container))}
        else renderComments(a,source,version,cached,inline,windowSurface(Window(a,"Comments",true)))
    }
    private fun renderComments(a:Activity,source:String,version:String,cached:BotcPublicDetails?,inline:JSONArray?,w:DetailSurface){
        val status=t(a,"Loading public comments…",13,MainActivity.MUTED,false);add(w.body,status,2)
        val show=Consumer<List<BotcPublicDetails.Comment>>{messages->
            if(w.showing()){
                w.body.removeAllViews()
                if(messages.isEmpty())add(w.body,t(a,"No public comments for this version.",15,MainActivity.MUTED,false),6)
                else for(message in messages){
                    val card=column(a);card.setPadding(dp(a,12f),dp(a,10f),dp(a,12f),dp(a,10f));card.background=shape(a,MainActivity.SURFACE,MainActivity.LINE,12)
                    val hasAuthor=message.author.trim().isNotEmpty()
                    if(hasAuthor)add(card,t(a,message.author,13,MainActivity.GOLD,true),0)
                    val text=t(a,message.body,15,MainActivity.TEXT,false);text.setTextIsSelectable(true);add(card,text,if(hasAuthor)5 else 0)
                    w.body.addView(card,LinearLayout.LayoutParams(-1,-2).apply{topMargin=space(a,8f);leftMargin=space(a,8f)*message.depth})
                }
            }
        }
        val localComments=ArrayList<BotcPublicDetails.Comment>()
        if(inline!=null)for(i in 0 until Math.min(inline.length(),200)){
            val obj=inline.opt(i)
            val message=when(obj){is JSONObject->obj.optString("text",obj.optString("body"));is String->obj;else->""}
            var author="";var depth=0
            if(obj is JSONObject){author=obj.optString("username");when(val user=obj.opt("author")){is JSONObject->author=user.optString("username",user.optString("name",author));is String->author=user};depth=obj.optInt("depth")}
            if(message.isNotEmpty())localComments.add(BotcPublicDetails.Comment(author,cleanNote(message),depth))
        }
        if(cached!=null){show.accept(cached.entries);return}
        if(source.isEmpty()){show.accept(localComments);return}
        lateinit var task:Runnable
        task=Runnable{
            status.text="Loading public comments…"
            IO.execute{
                try{val page=BotcPublicDetails.fetch(source,version);a.runOnUiThread{show.accept(page.entries)}}
                catch(_:Exception){a.runOnUiThread{
                    if(w.showing()){
                        if(localComments.isNotEmpty()){show.accept(localComments);add(w.body,t(a,"Showing available comments · Live refresh unavailable",12,MainActivity.MUTED,false),6)}
                        else{w.body.removeAllViews();add(w.body,t(a,"Comments unavailable. Check your connection and try again.",14,MainActivity.MUTED,false),6);add(w.body,button(a,"Retry",false){w.body.removeAllViews();add(w.body,status,2);task.run()},10)}
                    }
                }}
            }
        };task.run()
    }
}
