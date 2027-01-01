package com.pocketgrimoire.v2.nativeapp

import android.content.*
import android.graphics.*
import android.os.*
import android.text.InputFilter
import android.view.*
import android.widget.*
import com.nocturne.towns.*
import com.nocturne.towns.TownProtocol.*
import com.nocturne.towns.transport.SimplexTownPort
import com.nocturne.towns.transport.SimplexTransport
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT
import java.io.File
import java.io.IOException
import java.util.*
import java.util.concurrent.*
import java.util.function.Consumer
import java.util.function.Function

/** Native Town landing, private social chat and completed public archives. Draw state is isolated in the game controller. */
internal class TownUi(h:MainActivity):TownGameController(h){
    private var connectingClient:RemoteTownClient?=null;private var connecting=false;private var connectionFailed=friendPrefs.getBoolean("startupFailed",false)
    private var connectionStage=friendPrefs.getString("startupStage","").orEmpty();private var connectionDetails=friendPrefs.getString("startupDiagnostics","").orEmpty();private var pendingInvite=""
    private val chatStore=TownChatStore(h);private var chatInput:EditText?=null;private var newMessagesButton:TextView?=null;private var chatViewport:FrameLayout?=null
    private var chatSignature="";private var pinSignature="";private val chatAnchors=HashMap<UUID,ChatAnchor>();private data class ChatAnchor(val tag:String,val offset:Int,val bottom:Boolean)
    private var restoringScroll=false;private var waitingJoinCount=-1;private var completedGames=try{CompletedGameStore(File(h.filesDir,"nearby-completed"))}catch(_:IOException){null}
    private val archiveQueueing=HashSet<UUID>();private val archiveRetryAt=HashMap<UUID,Long>();private lateinit var host:FrameLayout;private var townInfoPopup:PopupWindow?=null
    private var chatMessages:LinearLayout?=null;private var pinnedArea:LinearLayout?=null;private var chatScroll:ScrollView?=null;private var chatTitle:TextView?=null;private var chatSub:TextView?=null;private var chatPage:View?=null
    override fun connectionCard(){val wait=sectionCard();add(wait,heading(if(nearbyRadioLost)"Nearby connection ended" else "Connection interrupted",17),-2,6)
        note(wait,if(nearbyRadioLost){if(nearbyHost)"The host network ended. This QR cannot reconnect. Your current Grimoire is still saved here; continue in person or close this table and start a new one." else "This table connection ended. Ask the Storyteller for the current game QR."}else "Showing the last public state. Reconnect to the Storyteller's Wi-Fi or hotspot, then retry.")
        if(!nearbyRadioLost){primary(wait,action("Reconnect","rotate-cw",true,::retryNearby));add(wait,View(h),7,0)}
        primary(wait,action(if(nearbyHost&&linked()){if(linkedStage==Stage.DRAWING)"End interrupted draw" else "Continue in person"}else if(nearbyHost)"Close table" else "Leave town","x",false,::leaveInterruptedGame));squareBody?.let{add(it,wait,-2,9)}
    }
    private fun platformDiagnostics():String{var version="unknown";try{val info=h.packageManager.getPackageInfo(h.packageName,0);version="${info.versionName} (${if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()})"}catch(_:Exception){};return "Nocturne Town $version\nAndroid API ${Build.VERSION.SDK_INT}\nABI ${Build.SUPPORTED_ABIS.joinToString(", ")}"}
    private fun actionCause(error:Throwable?):Throwable?{var cause=error;while((cause is CompletionException||cause is ExecutionException)&&cause.cause!=null)cause=cause.cause;return cause}
    private fun safeFailureClass(error:Throwable?)=actionCause(error)?.javaClass?.simpleName?.replace(Regex("[^A-Za-z0-9_$]"),"")?:"Unknown"
    private fun startupMessage(diagnostics:String?,error:Throwable?):String{val text=diagnostics.orEmpty().lowercase(Locale.ROOT);val type=safeFailureClass(error);return when{(text.contains("abi")&&text.contains("unsupported"))||type.contains("UnsatisfiedLink")||text.contains("native_load")||text.contains("engine_load")->"The messaging engine could not start on this phone.";text.contains("keystore")||text.contains("database")||text.contains("storage")->"The private message store could not open.";text.contains("relay")||text.contains("network")||type.contains("Timeout")||type.contains("UnknownHost")->"The private messaging connection could not be established.";else->"Private messaging could not start."}}
    private fun copyDiagnostics(){copyDiagnostic("Nocturne diagnostic",connectionDetails.ifEmpty{platformDiagnostics()+"\nStartup stage: $connectionStage"})}
    private fun copyDiagnostic(title:String,text:String){(h.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(title,text));h.toast("Diagnostics copied")}
    private fun connectionFailed(candidate:RemoteTownClient?,error:Throwable){connecting=false;connectingClient=null;connectionFailed=true;val diagnostic=try{candidate?.diagnostics().orEmpty()}catch(_:RuntimeException){""};connectionStage=startupMessage(diagnostic,error);connectionDetails=platformDiagnostics()+"\n$connectionStage\nFailure type: ${safeFailureClass(error)}"+if(diagnostic.isEmpty())"" else "\n$diagnostic";friendPrefs.edit().putBoolean("startupFailed",true).putString("startupStage",connectionStage).putString("startupDiagnostics",connectionDetails).apply();try{candidate?.close()}catch(_:Exception){};refreshList()}
    private fun connect(name:String,consent:Boolean){
        if(LOCAL_ONLY||connecting||remote!=null)return;connecting=true;connectionFailed=false;connectionStage="Opening private messaging.";connectionDetails="";friendPrefs.edit().putString("name",name).putBoolean("consent",consent).putBoolean("startupFailed",false).remove("startupStage").remove("startupDiagnostics").commit();refreshList()
        var candidate:RemoteTownClient?=null
        try{
            val created=RemoteTownClient.open(File(h.filesDir,"towns-friends"),name,transportFactory.apply(h));candidate=created;connectingClient=created
            created.onChanged{h.runOnUiThread changed@{
                if(connectingClient===created){connectionStage=created.status();if(route==0&&h.currentHomeTab==TAB)refreshList();return@changed};if(remote!==created)return@changed
                flushCompletedGames();if(h.screen=="home"&&h.currentHomeTab==TAB)safely{if(route==0)refreshList()else{refreshChat(false);if(route==2&&secureOverlay==null)refreshSquare()}}
                if(linked()&&!linkedNearby&&linkedStage==Stage.PLAYING)onGrimSaved()
            }}
            created.connectAsync(consent).whenComplete{_,error->h.runOnUiThread completed@{
                if(h.isDestroyed||h.isFinishing){try{created.close()}catch(_:Exception){};return@completed};if(error!=null){connectionFailed(created,error);return@completed}
                connecting=false;connectingClient=null;remote=created;if(client!==nearby||nearby==null)client=created;connectionFailed=false;flushCompletedGames();friendPrefs.edit().putBoolean("startupFailed",false).remove("startupDiagnostics").remove("startupStage").apply()
                if(linked()&&!linkedNearby&&linkedTown!=null){townId=linkedTown;selectedGame=linkedGame};refreshList();if(pendingInvite.isNotEmpty()){val link=pendingInvite;pendingInvite="";joinTown(link)}
            }}
        }catch(e:Exception){connectionFailed(candidate,e)}catch(e:LinkageError){connectionFailed(candidate,e)}
    }
    private fun status()=remote?.status()?:if(connecting)"Connecting." else "Not connected"
    override fun savedSelection(town:UUID?)=chatStore.selection(town)
    override fun rememberSelection(town:UUID?,game:UUID?){chatStore.selection(town,game)}
    override fun safely(task:Runnable){try{task.run()}catch(e:Failure){h.toast(failureMessage(e.code()))}catch(_:Exception){h.toast("Town could not complete that action. Local data retained.")}}
    override fun failureMessage(code:Code)=when(code){Code.TOKEN_UNAVAILABLE->"That token was already taken. Pick another.";Code.ALREADY_CLAIMED,Code.REVEAL_CONSUMED->"Your token has already been drawn.";Code.COUNT_MISMATCH,Code.PLAYER_LIMIT->"The player count does not match this script.";Code.UNCLAIMED->"Wait for every player to draw.";Code.GAME_PINNED->"This town already has a pinned game.";Code.BAG_INVALID->"Choose a complete bag and explain any changed split.";Code.WRONG_STAGE,Code.STALE_GAME,Code.STALE_REVISION->"The game changed. Refresh and try again.";Code.NOT_AUTHORIZED->"Only the Storyteller can do that.";else->"Action unavailable in this local state."}
    private fun shortAction(visible:String,spoken:String,glyph:String,primary:Boolean,run:Runnable)=action(visible,glyph,primary,run).apply{contentDescription=spoken}
    private fun pair(p:LinearLayout,a:TextView,b:TextView){val r=h.row();val height=maxOf(h.dp(50f),h.touchSize());r.addView(a,LinearLayout.LayoutParams(0,height,1f));r.addView(b,LinearLayout.LayoutParams(0,height,1f).apply{leftMargin=h.dp(7f)});p.addView(r,LinearLayout.LayoutParams(-1,height))}
    private fun image(glyph:String,color:Int,size:Int)=ImageView(h).apply{setImageDrawable(IconGlyph.drawable(h,glyph,color,size));scaleType=ImageView.ScaleType.CENTER_INSIDE;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
    private fun tinyBadge(text:String,tone:Int)=label(text,11,tone).apply{setPadding(h.dp(8f),h.dp(4f),h.dp(8f),h.dp(4f));gravity=Gravity.CENTER;background=h.bg(SURFACE,LINE,8f)}
    override fun page()=col().apply{background=h.gradFelt();setPadding(h.dp(2f),h.dp(1f),h.dp(2f),h.dp(4f))}
    override fun top(page:LinearLayout,title:String,subtitle:String,back:Boolean,secondary:Runnable?,glyph:String,spoken:String){
        val r=h.row();r.tag="adaptive-town-header";r.gravity=Gravity.CENTER_VERTICAL;if(back)r.addView(h.vectorButton("chevron-left","Back",::goBack),h.lp(48,48))
        val info=col();val t=heading(title,22)
        if(!back&&title=="Town"&&LOCAL_ONLY){val titleRow=h.row();titleRow.gravity=Gravity.CENTER_VERTICAL;t.setSingleLine(true);t.ellipsize=null;t.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);val titleWidth=kotlin.math.ceil(t.paint.measureText(title)).toInt()+h.dp(4f);titleRow.addView(t,LinearLayout.LayoutParams(titleWidth,-2));val details=h.bareIcon("info","About Town",Runnable{});IconGlyph.apply(details,"info",GOLD,17,false);details.setPadding(0,0,0,0);details.tag="towns-info";details.setOnClickListener(::showTownsInfo);titleRow.addView(details,LinearLayout.LayoutParams(h.touchSize(),h.touchSize()));add(info,titleRow,-2,0)}else{h.fitLine(t,13f,22f);add(info,t,29,0)}
        if(subtitle.isNotEmpty()){val sub=label(subtitle,11,MUTED);h.fitLine(sub,10f,11f);add(info,sub,19,0)}
        r.addView(info,LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(h.dp(if(back)9f else 0f),0,h.dp(7f),0)});if(secondary!=null)r.addView(if(!back&&spoken=="Settings")h.sharedSettingsButton()else h.vectorButton(glyph,spoken,secondary),h.lp(48,48));add(page,r,55,9)
    }
    override fun townsFeatures(compact:Boolean):LinearLayout{
        val features=col().apply{
            tag="towns-features";gravity=Gravity.CENTER_HORIZONTAL
            setPadding(h.dp(8f),h.dp(4f),h.dp(8f),h.dp(4f))
        }
        val labels=arrayOf("Draw Roles Simultaneously","Share Game Script","Live Town Square Info","No App Needed")
        val glyphs=arrayOf("dice-5","file-text","users","scan-qr")
        val block=object:LinearLayout(h){
            init{orientation=VERTICAL;tag="town-feature-grid"}
            override fun onMeasure(widthSpec:Int,heightSpec:Int){
                val maxWidth=if(MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED)h.dp(410f) else minOf(MeasureSpec.getSize(widthSpec),h.dp(410f))
                super.onMeasure(MeasureSpec.makeMeasureSpec(maxWidth,MeasureSpec.EXACTLY),heightSpec)
            }
        }
        for(i in labels.indices step 2){
            val row=h.row().apply{gravity=Gravity.CENTER_VERTICAL;tag="town-feature-row-${i/2}"}
            for(j in i..i+1){
                val cell=h.row().apply{gravity=Gravity.CENTER;tag="town-feature-$j";minimumHeight=h.dp(if(compact)32f else 38f);setPadding(h.dp(4f),h.dp(4f),h.dp(4f),h.dp(4f))}
                val word=label(labels[j],if(compact)12 else 14,TEXT).apply{
                    gravity=Gravity.CENTER;typeface=AppTypography.body(h,h.data.bodyFont)
                    IconGlyph.apply(this,glyphs[j],GOLD,if(compact)17 else 20,true)
                    // The icon and first word are one inline run; line wrapping
                    // cannot strand the icon at the left edge of a centered cell.
                    val inline=android.text.SpannableStringBuilder(text);if(inline.length>=3&&inline[0]=='\uFFFC')inline.replace(1,3,"\u00a0");text=inline
                    contentDescription=labels[j]
                }
                cell.addView(word,LinearLayout.LayoutParams(-2,-2))
                row.addView(cell,LinearLayout.LayoutParams(0,-2,1f).apply{if(j>i)leftMargin=h.dp(7f)})
            }
            block.addView(row,LinearLayout.LayoutParams(-1,-2).apply{if(i>0)topMargin=h.dp(3f)})
        }
        features.addView(block,LinearLayout.LayoutParams(-2,-2).apply{gravity=Gravity.CENTER_HORIZONTAL})
        return features
    }
    private fun showTownsInfo(anchor:View){
        closeTownsInfo();val body=sectionCard();body.tag="towns-info-popup";body.setPadding(h.dp(14f),h.dp(12f),h.dp(14f),h.dp(12f));add(body,heading("Town",18),-2,0);add(body,label("Host a local game over shared WiFi or a Hotspot; Players scan a QR in their browsers to draw roles, read the script, and follow the live town square. Grimoire stays private.",14,TEXT),-2,8)
        val frame=Rect();anchor.getWindowVisibleDisplayFrame(frame);val width=minOf(maxOf(h.dp(180f),frame.width()-h.dp(24f)),h.dp(330f));val popup=PopupWindow(body,width,-2,true);townInfoPopup=popup;popup.setOnDismissListener{if(townInfoPopup===popup)townInfoPopup=null};popup.setBackgroundDrawable(h.bg(SURFACE,LINE,16f));popup.elevation=h.dp(8f).toFloat();popup.isOutsideTouchable=true;popup.isClippingEnabled=true;popup.showAsDropDown(anchor,-h.dp(20f),h.dp(2f),Gravity.START)
    }
    private fun closeTownsInfo(){val popup=townInfoPopup;townInfoPopup=null;popup?.dismiss()}
    override fun section(p:LinearLayout,title:String){add(p,heading(title,16),-2,7)}
    fun mount(base:LinearLayout){
        beforeRootReset();host=FrameLayout(h);base.addView(host,LinearLayout.LayoutParams(-1,0,1f));pages.clear();chatPage=null;squarePage=null
        val oldRoute=route;val oldTown=townId;val oldClient=client
        try{renderList()}catch(_:RuntimeException){val failed=page();top(failed,"Town","Local storage unavailable",false,Runnable{h.currentHomeTab=4;h.showHome()},"material:settings","Settings");note(failed,"Unable to open saved towns. No data was erased.");push(failed);return}
        if(oldRoute==2&&oldClient===nearby&&nearby!=null&&oldTown!=null)safely{if(nearbySocialTown!=null&&remote!=null){client=remote;townId=nearbySocialTown;selectedGame=null;showChat()};client=nearby;townId=nearbyTown;selectedGame=nearbyGame;showSquare()}
        else if(oldRoute>0&&oldTown!=null&&oldClient===remote&&remote!=null)safely{client=remote;townId=oldTown;selectedGame=null;showChat()}
        else maybeConnect()
    }
    private fun maybeConnect(){if(!LOCAL_ONLY&&remote==null&&!connecting&&!connectionFailed&&friendPrefs.getBoolean("consent",false)){val name=friendPrefs.getString("name","").orEmpty();if(name.isNotEmpty())connect(name,true)}}
    fun hasBack()=secureOverlay!=null||remoteDrawOverlay!=null||pages.size>1
    fun backTarget():View?=secureOverlay?:remoteDrawOverlay?:pages.peekLast()
    override fun goBack(){
        if(secureOverlay!=null){closeSecure();return};if(remoteDrawOverlay!=null){closeRemoteDraw(true);return};if(pages.size<=1)return
        if(route==1)rememberChatAnchor();if(route==2)cancelDrawSecrets();val leaving=pages.removeLast();leaving.animate().cancel();val container=host
        if(h.data.reduceMotion||h.isCompletingPredictiveBack())container.removeView(leaving)else{
            leaving.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;leaving.isClickable=false
            leaving.animate().translationX(maxOf(leaving.width,h.dp(80f)).toFloat()).alpha(0f).setDuration(190).withEndAction{if(leaving.parent===container)container.removeView(leaving)}.start()
        };pages.peekLast()?.apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;translationX=0f;translationY=0f;alpha=1f}
        if(client===nearby){nearbyGame=selectedGame;client=remote;townId=nearbySocialTown;selectedGame=null};if(pages.size==1){route=0;refreshList()}else{route=1;refreshChat(false)};h.mountStationarySettingsAction()
    }
    fun onPause(){closeTownsInfo();foreground=false;closeScanner();cancelDrawSecrets();if(secureOverlay!=null)closeSecure()}
    fun onResume(){foreground=true;if(pendingScan!=null&&h.checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)openScanner();remote?.let{it.refreshAsync().exceptionally{null};flushCompletedGames()};val local=nearby;if(local!=null&&!nearbyRadioLost){if(local is BrowserGameHost&&!local.localConnectionReady()){nearbyRadioLost=true;h.refreshTownControls()}else{retryNearby();if(linked()&&linkedStage==Stage.PLAYING)onGrimSaved()}};if(client!=null&&route==2&&h.screen=="home"&&h.currentHomeTab==TAB){squareSignature="";safely(::refreshSquare)};maybeConnect()}
    fun close(){pendingScan=null;pendingScanAnchor=null;pendingRadioAction=null;pendingRadioDenied=null;onPause();closeNearbySession(false);try{completedGames?.close()}catch(_:IOException){};completedGames=null;cancelPendingGrimSync();try{remote?.close();connectingClient?.close()}catch(_:IOException){};remote=null;connectingClient=null;client=null}
    fun beforeRootReset(){closeTownsInfo();pendingScan=null;pendingScanAnchor=null;closeScanner();rememberChatAnchor();if(secureOverlay!=null)closeSecure();if(remoteDrawOverlay!=null)closeRemoteDraw(false);if(route==2)cancelDrawSecrets()}
    override fun push(page:View){val prev=pages.peekLast();prev?.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;pages.addLast(page);host.addView(page,FrameLayout.LayoutParams(-1,-1));if(!h.data.reduceMotion&&prev!=null){page.translationX=h.dp(22f).toFloat();page.alpha=1f;page.animate().translationX(0f).setDuration(180).start()};if(prev!=null)h.mountStationarySettingsAction()}
    private fun renderList(){route=0;val p=page();top(p,"Town",if(LOCAL_ONLY)"" else "Private groups",false,Runnable{h.navigateHomeTab(4)},"material:settings","Settings");val body=col();townList=body;scroll(p,body);push(p);refreshList()}
    private fun refreshList(){
        val list=townList?:return;list.removeAllViews()
        if(LOCAL_ONLY){
            if(renderAdaptiveTownLanding())return;(list.parent as? ScrollView)?.isFillViewport=true;list.gravity=Gravity.CENTER
            val mark=TownMeetupMark(h,GOLD);val cfg=h.resources.configuration;val tight=cfg.screenHeightDp<690||h.data.uiScale>=120
            add(list,mark,if(cfg.screenHeightDp<500)92 else if(tight)132 else 186,if(tight)3 else 6);add(list,townsFeatures(tight),-2,if(tight)4 else 8);add(list,nearbyActions(),-2,if(tight)6 else 12);return
        }
        val connected=remote;(list.parent as? ScrollView)?.isFillViewport=connected==null;list.gravity=if(connected==null)Gravity.CENTER_VERTICAL else Gravity.TOP
        if(connected==null){
            add(list,nearbyActions(),-2,12);val intro=sectionCard();add(intro,heading("Your towns",19).apply{gravity=Gravity.CENTER},-2,7)
            if(connecting){add(intro,label(connectionStage.ifEmpty{"Connecting to private messaging."},14,GOLD),-2,5);intro.addView(ProgressBar(h),h.lp(34,34).apply{gravity=Gravity.CENTER_HORIZONTAL});add(list,intro,-2,10);return}
            if(connectionFailed){add(intro,heading(connectionStage.ifEmpty{"Connection failed"},16),-2,8);note(intro,"Your name and consent have been saved. Retry without entering any relay settings. If it fails again, copy the diagnostic and send it to the developer.");primary(intro,action("Retry connection","rotate-cw",true){connect(friendPrefs.getString("name","").orEmpty(),true)});add(intro,View(h),7,0);primary(intro,action("Copy diagnostics","copy",false,::copyDiagnostics));add(list,intro,-2,10);return}
            val name=h.edit("Your name",friendPrefs.getString("name","").orEmpty());name.filters=arrayOf(InputFilter.LengthFilter(60));add(intro,name,54,8);note(intro,"Town uses independent Taurix IT public SimpleX relays, provided as-is. No Nocturne account or server.");add(intro,action("Relay information","external-link",false){h.openSite(SimplexTransport.OPERATOR_PAGE)},48,8)
            primary(intro,action("Agree & connect","check",true){val n=name.text.toString().trim{it<=' '};if(n.isEmpty())h.toast("Enter your name")else connect(n,true)});add(list,intro,-2,10);return
        }
        add(list,nearbyActions(),-2,10);val panel=sectionCard();add(panel,heading("Your towns",20),-2,3);add(panel,label(status(),12,MUTED),-2,8)
        val s=status().lowercase(Locale.ROOT);if(s.contains("error")||s.contains("offline")||s.contains("stopped"))add(panel,action("Reconnect","rotate-cw",false){connected.refreshAsync().whenComplete{_,e->h.runOnUiThread{if(e!=null)h.toast("Connection not ready. Try again shortly.");refreshList()}}},48,7)
        pair(panel,shortAction("Create","Create town","plus",true,::createTown),action("Join town","users",false){joinTown("")});add(list,panel,-2,12)
        val groups=connected.listTowns();if(waitingJoinCount>=0&&groups.size>waitingJoinCount){waitingJoinCount=-1;h.toast("Town joined")};if(waitingJoinCount>=0){val waiting=sectionCard();add(waiting,label("Invitation accepted",14,GOLD),-2,4);note(waiting,"Waiting for the town membership to synchronize. You can leave this screen.");add(list,waiting,-2,8)}
        if(groups.isEmpty()){val empty=sectionCard();add(empty,label("No towns yet",16,TEXT).apply{gravity=Gravity.CENTER},35,0);add(list,empty,-2,12)}else for(item in groups)add(list,townCard(connected,item),78,7)
    }
    private fun avatar(name:String?,id:UUID?,size:Int):TextView{
        val text=name?.trim{it<=' '}.orEmpty().ifEmpty{"?"};val initial=String(Character.toChars(text.codePointAt(0))).uppercase(Locale.ROOT);val dark=intArrayOf(0xff473345.toInt(),0xff264b48.toInt(),0xff483c28.toInt(),0xff3c3956.toInt(),0xff573541.toInt());val light=intArrayOf(0xffead7e4.toInt(),0xffcfe8e1.toInt(),0xffeee2c8.toInt(),0xffdedcf0.toInt(),0xffefd6da.toInt());val idx=Math.floorMod(id?.hashCode()?:text.hashCode(),dark.size)
        return heading(initial,maxOf(16,size/2)).apply{setTextColor(if(h.data.theme=="light")0xff3b2f3c.toInt()else 0xfff4e4cf.toInt());gravity=Gravity.CENTER;background=h.bg(if(h.data.theme=="light")light[idx]else dark[idx],LINE,99f);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
    }
    private fun townCard(c:TownClient,summary:TownSummary):LinearLayout{
        val view=c.snapshot(summary.townId());val history=c.chatHistory(summary.townId());val unread=chatStore.unread(summary.townId(),history)
        val row=h.row();row.setPadding(h.dp(10f),h.dp(8f),h.dp(10f),h.dp(8f));row.background=h.bg(SURFACE,LINE,14f);row.addView(avatar(summary.name(),summary.townId(),52),h.lp(52,52));val words=col();val name=heading(summary.name(),17);h.fitLine(name,12f,17f);add(words,name,25,2)
        val preview=history.lastOrNull()?.let{(if(it.mine())"You" else it.author())+": "+it.text().replace(Regex("[\\n\\r]+")," ")}?:"${view.members().size} member${if(view.members().size==1)"" else "s"}";val sub=label(preview,12,MUTED);h.fitLine(sub,10f,12f);add(words,sub,21,0);row.addView(words,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(10f)})
        if(unread>0){val badge=label(if(unread>99)"99+" else unread.toString(),12,ON_ACCENT);badge.gravity=Gravity.CENTER;badge.typeface=Typeface.DEFAULT_BOLD;badge.background=h.bg(GOLD,0,99f);row.addView(badge,h.lp(38,32).apply{leftMargin=h.dp(5f)})}else row.addView(image("chevron-right",GOLD,19),h.lp(25,36))
        row.contentDescription="Open ${summary.name()}"+if(unread>0)", $unread unread messages" else "";row.isFocusable=true;row.setOnClickListener{safely{client=c;townId=summary.townId();selectedGame=null;showChat()}};h.pressFeedback(row);return row
    }
    private fun createTown(){h.openBottom("Create town",270){l->val name=h.edit("Town name","");name.filters=arrayOf(InputFilter.LengthFilter(80));add(l,name,54,12);primary(l,action("Create town","plus",true) create@{val value=name.text.toString().trim{it<=' '};if(value.isEmpty()){h.toast("Enter a town name");return@create};if(commandPending)return@create;val sender=remote?:return@create;commandPending=true;complete(sender.createTownAsync(value),Consumer{created->commandPending=false;h.closeSheet();client=remote;townId=created.townId();selectedGame=null;refreshList();showChat()},Runnable{commandPending=false})})}}
    private fun socialArchiveHistory(social:UUID?):List<ArchiveView>{val result=LinkedHashMap<UUID,ArchiveView>();if(social!=null)try{remote?.gameHistory(social)?.forEach{result[it.gameId()]=it}}catch(_:RuntimeException){};try{completedGames?.archives(social)?.forEach{result.putIfAbsent(it.gameId(),it)}}catch(_:RuntimeException){};return ArrayList(result.values)}
    override fun saveNearbyArchives(sender:TownClient?,localTown:UUID?):Boolean{if(sender==null||localTown==null)return true;return try{val archives=sender.gameHistory(localTown);if(archives.isEmpty())return true;val store=completedGames?:return false;for(archive in archives)store.save(nearbySocialTown,archive,nearbyHost&&nearbySocialTown!=null);flushCompletedGames();true}catch(_:Exception){false}}
    private fun flushCompletedGames(){
        if(LOCAL_ONLY)return;val store=completedGames?:return;val sender=remote?:return
        for(saved in store.all()){
            val game=saved.archive.gameId();val social=saved.socialTown;if(!saved.publicationPending||social==null||SystemClock.elapsedRealtime()<(archiveRetryAt[game]?:0L)||!archiveQueueing.add(game))continue
            sender.queueCompletedArchive(social,saved.archive).whenComplete{_,error->h.runOnUiThread done@{archiveQueueing.remove(game);val current=completedGames?:return@done;if(h.isDestroyed)return@done;if(error==null){archiveRetryAt.remove(game);try{current.markQueued(game,social)}catch(_:IOException){}}else archiveRetryAt[game]=SystemClock.elapsedRealtime()+15000;if(remote===sender&&client===remote&&townId==social){pinSignature="";chatSignature="";refreshChat(false)}}}
        }
    }
    override fun hasCompletedGames()=completedGames?.all()?.isNotEmpty()==true
    override fun showLocalHistory(){h.openBottom("Completed nearby games",660){l->val content=col();val all=completedGames?.all().orEmpty();if(all.isEmpty())note(content,"No completed nearby games saved on this phone.")else for(item in all.asReversed())add(content,archiveCard(item.archive),-2,8);scroll(l,content)}}
    private fun joinTown(prefill:String){
        val captured=remote?:run{pendingInvite=prefill;refreshList();return}
        h.openBottom("Join a town",460){l->val content=col();scroll(l,content);val invite=h.edit("Paste invitation link",prefill);invite.setSingleLine(false);add(content,invite,88,10);val feedback=col()
            val submit=Consumer<String> submit@{raw->
                if(!l.isAttachedToWindow||captured!==remote||commandPending)return@submit
                val link=extractInvite(raw);if(link.isEmpty()){h.toast("Paste or scan a private Town invitation");return@submit};invite.setText(link);commandPending=true;val before=captured.listTowns().size;feedback.removeAllViews();note(feedback,"Checking the invitation and messaging relay.")
                captured.joinInviteAsync(link).whenComplete{_,error->h.runOnUiThread done@{commandPending=false;if(h.isFinishing||h.isDestroyed||captured!==remote||!l.isAttachedToWindow)return@done
                    if(error==null){waitingJoinCount=before;h.closeSheet();refreshList();return@done};val detail=try{captured.diagnostics().orEmpty()}catch(_:RuntimeException){""};feedback.removeAllViews();note(feedback,if(detail.contains("Action stage: relay-ready-retry")||detail.contains("Action category: retry_prepared"))"The invitation's relay passed the connection check. Tap Join town again or scan again." else "Could not join yet. No successful invitation route was confirmed. Check with your friend and try again.");val diagnostic=platformDiagnostics()+"\nAction: Join invitation\nFailure type: ${safeFailureClass(error)}"+if(detail.isEmpty())"" else "\n$detail";primary(feedback,action("Copy diagnostics","copy",false){copyActionDiagnostics(diagnostic)})
                }}
            }
            primary(content,action("Scan invitation QR","scan-qr",true){scanInvite(l,submit)});add(content,View(h),7,0);primary(content,action("Join town","users",false){submit.accept(invite.text.toString())});note(content,"Scan a friend's private invitation or paste the link.");add(content,feedback,-2,0)
        }
    }
    private fun extractInvite(raw:String?)=SimplexTransport.extractInvite(raw)
    fun receiveInvite(intent:Intent?){if(LOCAL_ONLY||intent==null)return;val raw=if(intent.action==Intent.ACTION_SEND)intent.getStringExtra(Intent.EXTRA_TEXT)else intent.dataString;val invite=extractInvite(raw);if(invite.isEmpty())return;h.intent=Intent(h,MainActivity::class.java).setAction(Intent.ACTION_MAIN);h.currentHomeTab=TAB;route=0;pendingInvite=invite;h.showHome();if(remote!=null){pendingInvite="";joinTown(invite)}}
    private var inviteInFlight=false
    private fun inviteSurfaceCurrent(content:View,captured:TownClient,target:UUID)=!h.isFinishing&&!h.isDestroyed&&content.isAttachedToWindow&&h.currentHomeTab==TAB&&client===captured&&townId==target
    private fun copyActionDiagnostics(diagnostic:String){copyDiagnostic("Nocturne action diagnostic",diagnostic)}
    private fun inviteFailureMessage(error:Throwable?,detail:String):String{val c=actionCause(error);return when{
        c is Failure&&c.code()==Code.NOT_AUTHORIZED->"Only this Town's owner can create an invitation."
        detail.contains("Action stage: relay-ready-retry")||detail.contains("Action category: retry_prepared")->"A relay passed the connection check. Tap Retry invitation to create a new one-time invitation. Nothing has been shared."
        c is TimeoutException||detail.contains("Action category: timeout")->"The messaging relay did not answer in time. Your Town is saved locally, but no invitation route has been confirmed. Retry later; an unused invitation may expire on its own."
        detail.contains("Action stage: limit")->"There are already too many unused invitations. Wait for them to expire or ask a friend to use an existing one."
        detail.contains("Action stage: persist")||detail.contains("Action category: storage_io")->"The private invitation could not be saved safely. Try again; nothing has been shared."
        detail.contains("Action stage: schema")||detail.contains("Action stage: relay-link")->"The messaging engine returned an invitation this app could not verify. Nothing has been shared. Copy the diagnostic."
        else->"No invitation route has been confirmed with the private messaging relay. Your Town is saved locally. Retry or copy the diagnostic if it keeps failing."
    }}
    private fun inviteFailure(content:LinearLayout,captured:TownClient,target:UUID,error:Throwable){
        if(!inviteSurfaceCurrent(content,captured,target))return;val detail=try{(captured as? RemoteTownClient)?.diagnostics().orEmpty()}catch(_:RuntimeException){""};content.removeAllViews();add(content,heading("Invitation not ready",20),-2,8);note(content,inviteFailureMessage(error,detail));for(line in detail.split(Regex("\\r?\\n")))if(line.startsWith("Action code: ")){val code=line.substring(13).trim{it<=' '};if(code.matches(Regex("[A-Za-z0-9_.-]{1,80}"))&&code!="none"){add(content,label("Code: $code",12,MUTED),-2,7);break}}
        val diagnostic=platformDiagnostics()+"\nAction: Create invitation\nFailure type: ${safeFailureClass(error)}"+if(detail.isEmpty())"" else "\n$detail";primary(content,action("Retry invitation","rotate-cw",true){requestInvite(content,captured,target)});add(content,View(h),7,0);primary(content,action("Copy diagnostics","copy",false){copyActionDiagnostics(diagnostic)});note(content,"No invitation has been shared. Retry creates a new one-time invitation.")
    }
    private fun inviteReady(content:LinearLayout,link:String){
        content.removeAllViews();val shareLink=android.net.Uri.Builder().scheme("nocturne").authority("join").appendQueryParameter("invite",link).build().toString()
        try{add(content,ThemedQr.image(h,shareLink,512,"Private Town invitation QR code"),260,10)}catch(_:Exception){note(content,"QR could not be rendered. You can still share or copy the invitation.")}
        note(content,"One friend per invitation · expires in 1 hour. Tap QR to switch contrast. Let your friend scan this QR in Town › Join town, or share the private link.");primary(content,action("Share invite","share-2",true){val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"Join my Nocturne town:\n$shareLink");h.startActivity(Intent.createChooser(send,"Share Town invitation"))});add(content,View(h),7,0)
        primary(content,action("Copy invite","copy",false){val cb=h.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;val clip=ClipData.newPlainText("Private Town invitation",shareLink);if(Build.VERSION.SDK_INT>=33)clip.description.extras=PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)};cb.setPrimaryClip(clip);h.toast("Invitation copied")})
    }
    private fun requestInvite(content:LinearLayout,captured:TownClient,target:UUID){
        if(!inviteSurfaceCurrent(content,captured,target)||inviteInFlight||commandPending)return;if(!captured.canInvite(target)){inviteFailure(content,captured,target,Failure(Code.NOT_AUTHORIZED));return}
        inviteInFlight=true;commandPending=true;content.removeAllViews();add(content,heading("Creating private invitation.",19).apply{gravity=Gravity.CENTER},-2,12);content.addView(ProgressBar(h),h.lp(38,38).apply{gravity=Gravity.CENTER_HORIZONTAL});note(content,"Waiting for the messaging relay. Each invitation is valid for one friend.")
        try{captured.inviteAsync(target).whenComplete{link,error->h.runOnUiThread done@{inviteInFlight=false;commandPending=false;if(!inviteSurfaceCurrent(content,captured,target))return@done;if(error!=null){inviteFailure(content,captured,target,error);return@done};if(link==null||extractInvite(link).isEmpty()){inviteFailure(content,captured,target,IllegalStateException("Invalid invitation response"));return@done};inviteReady(content,link)}}}catch(error:RuntimeException){inviteInFlight=false;commandPending=false;inviteFailure(content,captured,target,error)}
    }
    private fun inviteFriends(){val captured=client?:return;val target=townId?:return;if(commandPending||inviteInFlight)return;h.openBottom("Invite friends · QR",620){l->val content=col();scroll(l,content);content.post{requestInvite(content,captured,target)}}}
    private fun showChat(){
        route=1;val view=town();val p=page();chatPage=p;chatSignature="";pinSignature=""
        val bar=h.row();bar.gravity=Gravity.CENTER_VERTICAL;bar.addView(h.vectorButton("chevron-left","Back to towns",::goBack),h.lp(48,48));val titles=col();chatTitle=heading(view.name(),20).also{h.fitLine(it,12f,20f);add(titles,it,27,0)};chatSub=label("",11,MUTED).also{h.fitLine(it,10f,11f);add(titles,it,20,0)};bar.addView(titles,LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(h.dp(8f),0,h.dp(5f),0)});bar.addView(h.vectorButton("users","Town members",::members),h.lp(48,48));add(p,bar,56,6)
        pinnedArea=col().also{add(p,it,-2,6)};val viewport=FrameLayout(h);chatViewport=viewport;val messages=col().apply{setPadding(h.dp(3f),h.dp(6f),h.dp(3f),h.dp(8f))};chatMessages=messages;val scroll=h.scroll(messages);chatScroll=scroll;scroll.isFillViewport=false;viewport.addView(scroll,FrameLayout.LayoutParams(-1,-1))
        val jump=action("New messages ↓",null,true){scrollChatBottom(true)};newMessagesButton=jump;jump.textSize=12f;jump.visibility=View.GONE;viewport.addView(jump,FrameLayout.LayoutParams(h.dp(154f),maxOf(h.dp(48f),h.touchSize()),Gravity.END or Gravity.BOTTOM).apply{setMargins(0,0,h.dp(8f),h.dp(10f))});p.addView(viewport,LinearLayout.LayoutParams(-1,0,1f));scroll.setOnScrollChangeListener{_,_,_,_,_->if(!restoringScroll&&visibleChat()){if(atBottom())markChatSeen();updateUnreadButton()}}
        val composer=h.row();composer.gravity=Gravity.BOTTOM;composer.setPadding(0,h.dp(6f),0,0);val draftTown=townId?:return;val message=h.edit("Message",chatStore.draft(draftTown));chatInput=message;message.filters=arrayOf(InputFilter.LengthFilter(1000));message.setSingleLine(false);message.minLines=1;message.maxLines=4;message.gravity=Gravity.TOP or Gravity.START;message.inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;message.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEND;message.setOnEditorActionListener{_,id,_->if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEND){sendMessage(message,draftTown);true}else false};h.watch(message){text->chatStore.draft(draftTown,text)}
        composer.addView(message,LinearLayout.LayoutParams(0,-2,1f).apply{bottomMargin=h.dp(1f)});val send=h.vectorButton("arrow-right","Send message"){sendMessage(message,draftTown)};send.background=h.tactileButton();IconGlyph.apply(send,"arrow-right",ON_ACCENT,20,false);composer.addView(send,h.lp(48,48).apply{leftMargin=h.dp(7f);bottomMargin=h.dp(1f)});add(p,composer,-2,0)
        if(!chatStore.encryptedPersistenceAvailable())add(p,label("Drafts are kept in memory on this device.",10,MUTED).apply{gravity=Gravity.CENTER},20,0);push(p);refreshChat(!chatAnchors.containsKey(draftTown))
    }
    private fun visibleChat()=foreground&&route==1&&h.screen=="home"&&h.currentHomeTab==TAB&&chatPage===pages.peekLast()
    private fun atBottom():Boolean{val s=chatScroll?:return true;val m=chatMessages?:return true;return m.height-s.height-s.scrollY<=h.dp(56f)}
    private fun captureChatAnchor():ChatAnchor{val s=chatScroll?:return ChatAnchor("",0,true);val m=chatMessages?:return ChatAnchor("",0,true);val y=s.scrollY;for(i in 0 until m.childCount){val child=m.getChildAt(i);val tag=child.tag;if(child.bottom>y&&tag is String)return ChatAnchor(tag,child.top-y,atBottom())};return ChatAnchor("",-y,atBottom())}
    private fun rememberChatAnchor(){val target=townId;if(client===remote&&chatPage!=null&&target!=null&&chatScroll!=null)chatAnchors[target]=captureChatAnchor()}
    private fun restoreChatAnchor(anchor:ChatAnchor,forceBottom:Boolean){val sc=chatScroll?:return;val messages=chatMessages?:return;val captured=townId;restoringScroll=true;sc.post{
        if(sc!==chatScroll||captured!=townId){restoringScroll=false;return@post};var y=maxOf(0,-anchor.offset);if(forceBottom||(anchor.bottom&&visibleChat()))y=maxOf(0,messages.height-sc.height)else if(anchor.tag.isNotEmpty())for(i in 0 until messages.childCount){val child=messages.getChildAt(i);if(anchor.tag==child.tag){y=child.top-anchor.offset;break}};sc.scrollTo(0,maxOf(0,y));restoringScroll=false;if(visibleChat()&&atBottom())markChatSeen();updateUnreadButton()
    }}
    private fun scrollChatBottom(user:Boolean){val sc=chatScroll?:return;val messages=chatMessages?:return;val y=maxOf(0,messages.height-sc.height);if(user&&!h.data.reduceMotion)sc.smoothScrollTo(0,y)else sc.scrollTo(0,y);if(user)sc.postDelayed({if(visibleChat()&&atBottom())markChatSeen();updateUnreadButton()},if(h.data.reduceMotion)0 else 220)}
    private fun markChatSeen(){val sender=client?:return;val target=townId?:return;if(visibleChat())chatStore.markSeen(target,sender.chatHistory(target))}
    private fun updateUnreadButton(){val b=newMessagesButton?:return;val sender=client?:return;val target=townId?:return;val unread=chatStore.unread(target,sender.chatHistory(target));val show=visibleChat()&&!atBottom()&&unread>0;b.text=if(unread==1)"1 new message ↓" else "$unread new messages ↓";b.contentDescription="$unread new messages, scroll to latest";b.visibility=if(show)View.VISIBLE else View.GONE}
    private fun sendMessage(input:EditText,requestTown:UUID){val msg=input.text.toString().trim{it<=' '};val sender=client?:return;if(msg.isEmpty()||requestTown!=townId)return;try{val row=chatStore.begin(requestTown,msg,chatStore.maxItem(sender.chatHistory(requestTown)));input.setText("");chatStore.draft(requestTown,"");refreshChat(true);dispatchChat(sender,requestTown,row)}catch(_:Exception){h.toast("Message could not be queued. Your draft is retained.")}}
    private fun definiteSendFailure(error:Throwable):Boolean{var cause=error;while(cause is CompletionException&&cause.cause!=null)cause=cause.cause!!;return cause is Failure&&cause.code() in listOf(Code.INVALID_INPUT,Code.NOT_AUTHORIZED,Code.NOT_AUTHENTICATED)}
    private fun dispatchChat(sender:TownClient,target:UUID,row:TownChatStore.Outgoing){sender.sendChatTrackedAsync(target,row.text()).whenComplete{item,error->h.runOnUiThread{
        if(error!=null){val definite=definiteSendFailure(error);if(definite&&chatStore.draft(target).isEmpty()){chatStore.draft(target,row.text());chatStore.remove(target,row.localId());val input=chatInput;if(!h.isDestroyed&&townId==target&&input!=null&&input.text.isEmpty()){input.setText(row.text());input.setSelection(input.length());h.toast("Message not sent. Draft restored.")}}else chatStore.update(target,row.localId(),if(definite)TownChatStore.SendState.FAILED else TownChatStore.SendState.UNCERTAIN,0)}
        else{val accepted=item?:0L;chatStore.update(target,row.localId(),TownChatStore.SendState.ACCEPTED,accepted);if(accepted<=0)try{val matching=sender.chatHistory(target).filter{it.mine()&&it.itemId()>row.baseline()&&it.text()==row.text()};if(matching.size==1)chatStore.update(target,row.localId(),TownChatStore.SendState.ACCEPTED,matching[0].itemId())}catch(_:RuntimeException){}}
        if(!h.isDestroyed&&townId==target&&chatPage!=null)refreshChat(false)
    }}}
    private fun retryChat(target:UUID,old:TownChatStore.Outgoing){val retry=Runnable{val sender=client?:return@Runnable;if(townId!=target)return@Runnable;try{val history=sender.chatHistory(target);if(old.state()==TownChatStore.SendState.UNCERTAIN&&history.any{it.mine()&&it.itemId()>old.baseline()&&it.text()==old.text()}){chatStore.remove(target,old.localId());refreshChat(false);h.toast("Message already appears in chat");return@Runnable};val row=chatStore.begin(target,old.text(),chatStore.maxItem(history));chatStore.remove(target,old.localId());refreshChat(true);dispatchChat(sender,target,row)}catch(_:Exception){h.toast("Retry unavailable. Message retained.")}};if(old.state()==TownChatStore.SendState.FAILED)retry.run()else h.confirm("Try sending this message again? The previous send could not be confirmed. Check the chat to avoid a duplicate.",retry)}
    private fun members(){val t=town();val target=townId ?: return;h.openBottom("Town members",660){l->val body=col();add(body,label("${t.name()} · ${t.members().size} member${if(t.members().size==1)"" else "s"}",13,MUTED),-2,10);for(m in t.members()){val row=h.row();row.setPadding(h.dp(7f),h.dp(5f),h.dp(7f),h.dp(5f));row.background=h.bg(SURFACE,0,12f);row.addView(avatar(m.displayName(),m.peerId(),42),h.lp(42,42));val words=col();val name=label(m.displayName()+if(m.peerId()==me())" (you)" else "",15,TEXT);h.fitLine(name,11f,15f);add(words,name,25,0);if(m.owner())add(words,label("Town owner",11,GOLD),18,0);row.addView(words,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(10f)});add(body,row,58,5)};scroll(l,body);if(client?.canInvite(target)==true)primary(l,action("Invite friends","users",true,::inviteFriends))}}
    override fun refreshChat(bottom:Boolean){
        val messages=chatMessages?:return;val target=townId?:return;val sender=client?:return;if(chatPage==null||sender===nearby)return
        val t=town();chatTitle?.text=t.name();chatSub?.text="${t.members().size} member${if(t.members().size==1)"" else "s"}";refreshPinned(t)
        val history=sender.chatHistory(target);val pending=chatStore.reconcile(target,history);val archives=socialArchiveHistory(target);val signature="$target:${history.hashCode()}:${pending.hashCode()}:${archives.hashCode()}";if(signature==chatSignature){if(bottom)scrollChatBottom(false);updateUnreadButton();return}
        val anchor=if(messages.childCount==0)chatAnchors[target]?:ChatAnchor("",0,true)else captureChatAnchor();chatSignature=signature;restoringScroll=true;messages.removeAllViews();var day="";var priorAuthor="";var priorMine=false;var priorTime=0L
        for(line in history){val nextDay=dayKey(line.timestampMillis());if(nextDay!=day&&nextDay.isNotEmpty()){day=nextDay;systemMessage(dayLabel(line.timestampMillis()));priorAuthor=""};val continuation=priorAuthor==line.author()&&priorMine==line.mine()&&line.timestampMillis()>0&&priorTime>0&&line.timestampMillis()-priorTime in 0 until 120000;chatBubble("message:${line.itemId()}",line.author(),line.text(),line.mine(),line.timestampMillis(),line.deliveryState(),!continuation,null);priorAuthor=line.author();priorMine=line.mine();priorTime=line.timestampMillis()}
        for(row in pending)chatBubble("pending:${row.localId()}","You",row.text(),true,row.created(),when(row.state()){TownChatStore.SendState.SENDING->"sending";TownChatStore.SendState.ACCEPTED->"accepted";TownChatStore.SendState.FAILED->"failed";else->"unconfirmed"},false,row)
        archives.lastOrNull()?.let{val past=archiveCard(it);past.tag="archive:${it.gameId()}";add(messages,past,-2,7)}
        if(messages.childCount==0){val empty=col();empty.gravity=Gravity.CENTER;empty.addView(image("users",MUTED,28),h.lp(48,48));add(empty,label("No messages yet",14,MUTED).apply{gravity=Gravity.CENTER},28,0);add(messages,empty,100,4)};restoreChatAnchor(anchor,bottom)
    }
    private fun dayKey(millis:Long)=if(millis<=0)"" else java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
    private fun dayLabel(millis:Long):String{if(millis<=0)return "";val date=java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate();val today=java.time.LocalDate.now();return when(date){today->"Today";today.minusDays(1)->"Yesterday";else->java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(date)}}
    private fun messageTime(millis:Long)=if(millis<=0)"" else java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(Date(millis))
    private fun systemMessage(text:String){val v=tinyBadge(text,MUTED);chatMessages?.addView(v,LinearLayout.LayoutParams(-2,-2).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=h.dp(5f);bottomMargin=h.dp(7f)})}
    private fun deliveryLabel(state:String?)=when(state?.lowercase(Locale.ROOT)){"sending"->"Sending";"pending","queued"->"Queued";"accepted","sent"->"Sent";"delivered"->"Delivered";"read"->"Read";"failed","error"->"Failed";"unconfirmed"->"Not confirmed";else->""}
    private fun chatBubble(tag:String,authorName:String,text:String,own:Boolean,time:Long,delivery:String,showAuthor:Boolean,pending:TownChatStore.Outgoing?){
        val bubble=col();val max=maxOf(h.dp(145f),(h.resources.displayMetrics.widthPixels*.77f).toInt());bubble.setPadding(h.dp(11f),h.dp(7f),h.dp(11f),h.dp(5f));bubble.background=h.bg(if(own)RAISED else SURFACE,LINE,12f)
        if(!own&&showAuthor){val author=label(authorName,11,GOLD);author.maxWidth=max-h.dp(22f);author.setSingleLine(true);author.ellipsize=android.text.TextUtils.TruncateAt.END;author.typeface=Typeface.DEFAULT_BOLD;add(bubble,author,-2,3)}
        val msg=label(text,15,TEXT);msg.maxWidth=max-h.dp(22f);msg.setTextIsSelectable(true);add(bubble,msg,-2,2);val stamp=messageTime(time);val state=if(own)deliveryLabel(delivery)else "";if(stamp.isNotEmpty()||state.isNotEmpty()){val meta=label(stamp+(if(stamp.isEmpty()||state.isEmpty())"" else " · ")+state,10,if(state=="Not confirmed"||state=="Failed")RED else MUTED);meta.gravity=Gravity.END;meta.maxWidth=max-h.dp(22f);add(bubble,meta,-2,0)}
        val target=townId;if(target!=null&&pending!=null&&pending.state() in listOf(TownChatStore.SendState.UNCERTAIN,TownChatStore.SendState.FAILED)){val retry=action("Retry","rotate-cw",false){retryChat(target,pending)};retry.minWidth=h.dp(88f);add(bubble,retry,48,0)};bubble.tag=tag;chatMessages?.addView(bubble,LinearLayout.LayoutParams(-2,-2).apply{gravity=if(own)Gravity.RIGHT else Gravity.LEFT;bottomMargin=h.dp(if(showAuthor)7f else 3f)})
    }
    private fun refreshPinned(town:TownView){
        val sender=remote?:return;if(client!==sender)return;val target=townId?:return;val pinned=pinnedArea?:return;val archives=socialArchiveHistory(target);val invite=sender.canInvite(target);val signature="$target:${archives.hashCode()}:$invite:${nearby!=null}:${nearbySocialTown==target}:$nearbyStarting";if(signature==pinSignature)return;pinSignature=signature;pinned.removeAllViews()
        val card=sectionCard();add(card,heading("Play nearby",16),-2,5);note(card,"Play in the same room. The Town chat stays available afterwards.")
        if(nearby!=null&&nearbySocialTown==target)primary(card,action("Return to town","book-open",true,::resumeNearby))else pair(card,shortAction("Start","Start nearby game","plus",true){beginNearby(true,target)},shortAction("Join game","Join nearby game","scan-qr",false){beginNearby(false,target)})
        if(completedGames!=null&&(completedGames!!.pending(target).isNotEmpty()||sender.pendingCompletedArchives(target)>0))note(card,"Completed game saved. Sharing to Town when messaging is available.")
        val tools=h.row();if(invite)tools.addView(shortAction("Invite QR","Invite friends · QR","scan-qr",false,::inviteFriends),LinearLayout.LayoutParams(0,h.dp(48f),1f));if(archives.isNotEmpty())tools.addView(shortAction("History · ${archives.size}","Game history","book-open",false,::showGameHistory),LinearLayout.LayoutParams(0,h.dp(48f),1f).apply{if(invite)leftMargin=h.dp(7f)});if(tools.childCount>0){add(card,View(h),7,0);add(card,tools,48,0)};add(pinned,card,-2,0)
    }
    private fun showGameHistory(){val target=townId;h.openBottom("Game history",640){l->val content=col();val all=socialArchiveHistory(target);if(all.isEmpty())note(content,"No completed games yet");for(a in all.asReversed())add(content,archiveCard(a),-2,8);scroll(l,content)}}
    private fun winnerText(a:ArchiveView)=when(a.winner()){Winner.GOOD->"Good wins";Winner.EVIL->"Evil wins";else->"Game ended"}
    override fun archiveCard(archive:ArchiveView):LinearLayout{val a=archive;val c=sectionCard();add(c,heading(winnerText(a),17),-2,4);add(c,label("${a.title()} · ${a.playerCount()} players · ${a.finalCycle()} night${if(a.finalCycle()==1)"" else "s"}",12,MUTED),-2,4);add(c,label(if(a.publishedGrim().isPresent)"Grimoire revealed" else "Grimoire kept private",12,GOLD),-2,3);c.isFocusable=true;c.contentDescription="Archived game ${a.title()}";c.setOnClickListener{showArchive(a)};h.pressFeedback(c);return c}
    private fun showArchive(a:ArchiveView){h.openBottom(a.title(),650){l->val b=col();add(b,heading(winnerText(a),20),-2,8);add(b,label("${a.playerCount()} players · ${a.finalCycle()} night${if(a.finalCycle()==1)"" else "s"}",13,MUTED),-2,8)
        if(a.publishedGrim().isPresent){val rows=a.publishedGrim().get().associateBy{it.peerId()};for(s in a.seats()){val role=rows[s.peerId()]?:continue;val row=h.row();row.addView(roleArt(role.roleId(),role.roleLabel(),role.team(),52),h.lp(52,52));val t=col();add(t,label(s.displayName(),15,TEXT),26,0);add(t,label(role.roleLabel(),12,GOLD),23,0);row.addView(t,LinearLayout.LayoutParams(0,-2,1f));add(b,row,56,4)}}else note(b,"The Storyteller kept the Grimoire private.")
        scroll(l,b);if(LOCAL_ONLY){primary(l,action("Share results","share-2",false){shareArchive(a)});add(l,View(h),7,0)};primary(l,action("Done","check",true,h::dismissUserSheet))
    }}
    /** Only explicit completed public archive. Never export the private saved Grimoire here. */
    private fun shareArchive(archive:ArchiveView){val copy=StringBuilder(archive.title()).append("\n").append(winnerText(archive)).append(" · ").append(archive.playerCount()).append(" players · ").append(archive.finalCycle()).append(" nights");if(archive.publishedGrim().isPresent){val roles=archive.publishedGrim().get().associateBy{it.peerId()};for(seat in archive.seats())roles[seat.peerId()]?.let{copy.append("\n").append(seat.displayName()).append(" - ").append(it.roleLabel())}}else copy.append("\nGrimoire kept private");val share=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,copy.toString());h.startActivity(Intent.createChooser(share,"Share game results"))}
    companion object {@JvmField var transportFactory:Function<Context,TownNetworkPort> = Function{SimplexTownPort(it)}}
}
