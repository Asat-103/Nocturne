package com.pocketgrimoire.v2.nativeapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.text.InputFilter
import android.view.*
import android.widget.*
import com.nocturne.towns.*
import com.nocturne.towns.TownProtocol.*
import com.nocturne.towns.transport.*
import java.io.*
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.atomic.AtomicReference
import java.util.function.Consumer
import java.util.regex.Pattern

/**
 * Native nearby-session vertical slice. Owns the local transport lifecycle,
 * generation fencing, permissions/scanner, public browser asset boundary,
 * invite panels and adaptive landing. No storyteller assignments or one-shot
 * role payloads are rendered/serialized here; the legacy UI retains those
 * private paths and social routes until their own separately verified port.
 */
internal abstract class NearbyTownController(@JvmField protected val h:MainActivity) {
    @JvmField protected val friendPrefs=h.getSharedPreferences("towns-friend-connection",Context.MODE_PRIVATE)

    // Shared routing state is kept as JVM fields for the existing Java subclass.
    @JvmField protected var client:TownClient?=null
    @JvmField protected var remote:RemoteTownClient?=null
    @JvmField protected var foreground=true
    @JvmField protected var commandPending=false
    @JvmField protected var townId:UUID?=null
    @JvmField protected var selectedGame:UUID?=null
    @JvmField protected var linkedNearby=false
    @JvmField protected var linkedStage:Stage?=null
    @JvmField protected var route=0
    @JvmField protected val pages=ArrayDeque<View>()
    @JvmField protected var townList:LinearLayout?=null
    @JvmField protected var squarePage:View?=null
    @JvmField protected var secureOverlay:View?=null
    @JvmField protected var remoteDrawOverlay:FrameLayout?=null
    @JvmField protected var squareSignature=""

    private var scanner:TownQrScanner?=null
    @JvmField protected var pendingScan:Consumer<String>?=null
    @JvmField protected var pendingScanAnchor:View?=null
    @JvmField protected var pendingScanNearby=false
    @JvmField protected var pendingRadioAction:Runnable?=null
    @JvmField protected var pendingRadioDenied:Runnable?=null
    @JvmField protected var nearbyRadio:NearbyRadio?=null
    @JvmField protected var nearbyPort:NearbyTownPort?=null
    @JvmField protected var nearbyRadioLost=false
    @JvmField protected var nearby:TownClient?=null
    @JvmField protected var nativeHostFallback=false
    @JvmField protected var preferSameWifi=false
    @JvmField protected var forceTemporaryNetwork=false
    @JvmField protected var automaticLanAttempt=false
    private val nearbyWatchdog=Handler(Looper.getMainLooper())
    private var nearbyDeadline:Runnable?=null
    private var nearbyPhase=""
    @Volatile @JvmField protected var publicScriptLogo:ByteArray?=null
    @JvmField protected var nearbyLink:NearbyRadio.Link?=null
    @JvmField protected var nearbyTown:UUID?=null
    @JvmField protected var nearbySocialTown:UUID?=null
    @JvmField protected var nearbyGame:UUID?=null
    @JvmField protected var nearbyHost=false
    @JvmField protected var nearbyStarting=false
    @JvmField protected var nearbyJoining=false
    @JvmField protected var nearbyGeneration=0L
    @JvmField protected var nearbyProgress:LinearLayout?=null
    @JvmField protected var nearbyStatus=""
    private var meetupName="Nearby town"

    abstract fun linked():Boolean
    abstract fun onGrimSaved()
    protected abstract fun saveNearbyArchives(sender:TownClient?,localTown:UUID?):Boolean
    protected abstract fun closeSecure()
    protected abstract fun closeRemoteDraw(user:Boolean)
    protected abstract fun cancelDrawSecrets()
    protected abstract fun refreshSquare()
    protected abstract fun showSquare()
    protected abstract fun ownSeat(game:GameView):SeatView?
    protected abstract fun send(cmd:Command)
    protected abstract fun safely(task:Runnable)
    protected abstract fun townsFeatures(compact:Boolean):LinearLayout
    protected abstract fun showLocalHistory()
    protected abstract fun hasCompletedGames():Boolean

    protected fun label(s:String,size:Int,tone:Int):TextView=h.text(s,size.toFloat(),tone,false)
    protected fun heading(s:String,size:Int):TextView=h.title(s,size.toFloat())
    protected fun add(p:LinearLayout,v:View,height:Int,gap:Int){
        h.add(p,v,-1,height,gap)
        // UI-scale changes visual sizing, never the minimum physical target.
        if(v.isClickable && height>0){val lp=v.layoutParams as? LinearLayout.LayoutParams
            if(lp!=null && lp.height<h.touchSize()){lp.height=h.touchSize();v.layoutParams=lp}}
    }
    protected fun col():LinearLayout=h.vertical()
    protected fun action(label:String,glyph:String?,primary:Boolean,run:Runnable):TextView {
        val t=h.pill(UiLabels.titleCase(label),primary){safely(run)}
        t.setPadding(h.dp(8f),h.dp(2f),h.dp(8f),h.dp(2f));t.minimumHeight=h.touchSize();h.fitLine(t,11f,14f)
        if(glyph!=null)IconGlyph.apply(t,glyph,if(primary)MainActivity.ON_ACCENT else MainActivity.TEXT,18,true)
        t.contentDescription=label;return t
    }
    protected fun sectionCard():LinearLayout=h.card().also{it.setPadding(h.dp(11f),h.dp(10f),h.dp(11f),h.dp(10f))}
    protected fun scroll(p:LinearLayout,body:LinearLayout):ScrollView=h.scroll(body).also{it.isFillViewport=false;p.addView(it,LinearLayout.LayoutParams(-1,0,1f))}
    protected fun note(box:LinearLayout,s:String){val n=label(s,12,MainActivity.MUTED);n.gravity=Gravity.START;add(box,n,-2,7)}
    protected fun primary(p:LinearLayout,b:TextView){p.addView(b,LinearLayout.LayoutParams(-1,maxOf(h.dp(52f),h.touchSize())))}

    protected fun nearbyLinkReady():Boolean=!nearbyRadioLost && ((nearby as? BrowserGameHost)?.localConnectionReady()==true||nearbyPort?.localConnectionReady()==true)
    protected fun currentLinkReady():Boolean=client!==nearby||nearbyLinkReady()
    protected fun retryNearby(){
        val current=nearby?:return
        if(nearbyRadioLost)return
        if(current is BrowserGameHost&&!current.localConnectionReady()){
            nearbyRadioLost=true;h.refreshTownControls();squareSignature=""
            if(client===nearby&&route==2)refreshSquare();return
        }
        if(current !is RemoteTownClient){squareSignature="";if(client===nearby&&route==2)refreshSquare();return}
        current.refreshAsync().whenComplete{_,err->h.runOnUiThread{
            squareSignature="";if(route==2&&client===nearby)refreshSquare()
            if(err!=null)h.toast("Still waiting for the Storyteller. Keep your phone nearby.")
        }}
    }

    /** Handcrafted wide and short-wide layouts; no separate remote-chat dependency. */
    protected fun renderAdaptiveTownLanding():Boolean {
        val w=AdaptiveWindow.of(h)
        val available=w.contentWidthDp()
        if(available<560 && !(available>=460 && w.heightDp<480))return false // narrow phone/fold pane retains its familiar layout
        val list=townList?:return false
        (list.parent as? ScrollView)?.isFillViewport=true
        list.gravity=Gravity.CENTER
        val landscape=available>=680 && available>w.heightDp
        val short=w.heightDp<480
        val room=if(landscape||short)h.row()else col()
        room.tag="adaptive-towns-landing"
        room.gravity=if(landscape&&!short)Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.CENTER
        val inset=if(short)8f else 20f
        room.setPadding(h.dp(inset),h.dp(inset),h.dp(inset),h.dp(inset))
        val story=col();story.gravity=Gravity.CENTER
        val markHeight=if(short){if(w.heightDp<400)90 else 125} else if(landscape)minOf(300,maxOf(214,w.heightDp*45/100)) else 286
        add(story,TownMeetupMark(h,MainActivity.GOLD),markHeight,if(short)4 else 16)
        add(story,townsFeatures(short),-2,0)
        val controls=nearbyActions();controls.tag="adaptive-towns-controls"
        if(room.orientation==LinearLayout.HORIZONTAL){
            room.addView(story,LinearLayout.LayoutParams(0,-2,1.1f))
            room.addView(controls,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(if(short)10f else 32f)})
        }else{
            room.addView(story,LinearLayout.LayoutParams(-1,-2))
            room.addView(controls,LinearLayout.LayoutParams(-1,-2).apply{topMargin=h.dp(22f)})
        }
        val width=minOf(h.dp(if(room.orientation==LinearLayout.HORIZONTAL)920f else 490f),w.contentWidthPx()-h.dp(24f))
        list.addView(room,LinearLayout.LayoutParams(width,-2).apply{gravity=Gravity.CENTER})
        return true
    }
    protected fun nearbyActions():LinearLayout=nearbyActions(false)
    protected fun nearbyActions(beside:Boolean):LinearLayout {
        val w=AdaptiveWindow.of(h);val compact=w.heightDp<480&&w.contentWidthDp()>=460
        val card=if(LOCAL_ONLY)col()else sectionCard()
        if(LOCAL_ONLY)card.setPadding(h.dp(9f),h.dp(if(compact)3f else 5f),h.dp(9f),h.dp(if(compact)3f else 5f))
        if(beside)card.setPadding(h.dp(5f),h.dp(5f),h.dp(5f),h.dp(5f))
        if(!LOCAL_ONLY)add(card,heading("Play nearby",19),-2,5)
        if(nearby!=null)primary(card,action("Return to town","book-open",true,::resumeNearby))
        else {
            val shared=NearbyRadio(h).hasSharedLan()
            val start=networkGroup(action("Start town","plus",true){nativeHostFallback=false;preferSameWifi=false;forceTemporaryNetwork=false;beginNearby(true,null)},true,if(shared){if(compact)"Same Wi-Fi" else "Everyone on same Wi-Fi"}else{if(compact)"Temporary Wi-Fi" else "No shared Wi-Fi · temporary"},if(shared)"1 QR" else "2 QRs")
            val hotspot=networkGroup(action("Start using hotspot","wifi",false){nativeHostFallback=false;preferSameWifi=false;forceTemporaryNetwork=true;beginNearby(true,null)},false,if(compact)"Join your hotspot" else "Everyone joins your hotspot","2 QRs")
            if(beside){val controls=h.row();controls.gravity=Gravity.TOP;controls.addView(start,LinearLayout.LayoutParams(0,-2,1f));controls.addView(hotspot,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(6f)});add(card,controls,-2,0)}
            else{add(card,start,-2,if(compact)8 else 14);add(card,hotspot,-2,0)}
        }
        if(hasCompletedGames()){add(card,View(h),12,0);primary(card,action("Completed games","book-open",false,::showLocalHistory))}
        return card
    }
    private fun networkGroup(button:TextView,primary:Boolean,instruction:String,qrCount:String):LinearLayout{
        val group=col();val border=maxOf(1,h.dp(1f));group.setPadding(border,border,border,border);val outer=16f
        group.tag="town-network-card";group.background=h.bg(MainActivity.RAISED,MainActivity.LINE,outer)
        val w=AdaptiveWindow.of(h);val compact=w.heightDp<480&&w.contentWidthDp()>=460
        if(compact||h.layoutScale()>1.1f){h.fitTwoLines(button,11f,14f);button.setHorizontallyScrolling(false)}
        val top=if(primary)h.gradient(MainActivity.GOLD,MainActivity.GOLD2,outer,0)else h.bg(MainActivity.RAISED,0,outer)
        top.cornerRadii=h.innerCornerRadii(floatArrayOf(outer,outer,0f,0f),1f,1f,1f,0f)
        button.background=top;button.stateListAnimator=null;button.scaleX=1f;button.scaleY=1f;group.setAddStatesFromChildren(true);h.pressFeedback(group);primary(group,button)
        val row=h.row();row.gravity=Gravity.CENTER_VERTICAL;row.setPadding(h.dp(7f),h.dp(if(compact)3f else 6f),h.dp(7f),h.dp(if(compact)3f else 6f))
        val bottom=h.bg(MainActivity.SURFACE,0,outer);bottom.cornerRadii=h.innerCornerRadii(floatArrayOf(0f,0f,outer,outer),1f,0f,1f,1f);row.background=bottom
        val caption=label(instruction,12,MainActivity.TEXT);caption.gravity=Gravity.CENTER;caption.setSingleLine(false);caption.setPadding(h.dp(4f),0,h.dp(6f),0);row.addView(caption,LinearLayout.LayoutParams(0,-2,1f))
        val divider=View(h);divider.setBackgroundColor(MainActivity.LINE);row.addView(divider,LinearLayout.LayoutParams(maxOf(1,h.dp(1f)),h.dp(24f)).apply{leftMargin=h.dp(3f);rightMargin=h.dp(3f)})
        val count=label(qrCount,12,MainActivity.TEXT);count.gravity=Gravity.CENTER;count.includeFontPadding=true;count.setPadding(h.dp(3f),h.dp(3f),h.dp(3f),h.dp(3f));count.minHeight=h.dp(if(compact)24f else 30f);count.setSingleLine(false);count.maxLines=1;count.ellipsize=null
        row.addView(count,LinearLayout.LayoutParams(maxOf(h.dp(72f),h.touchSize()),-2));group.addView(row,LinearLayout.LayoutParams(-1,-2));return group
    }
    private fun validName(s:String)=s.isNotEmpty()&&s.length<=48&&!s.codePoints().anyMatch{Character.isISOControl(it)}
    private fun nearbyDisplayName():String=(friendPrefs.getString("name","")?:"").trim{it.code<=32}.let{if(it.length>48||it.codePoints().anyMatch{cp->Character.isISOControl(cp)})"" else it}
    protected fun beginNearby(hostGame:Boolean,social:UUID?){
        if(nearbyStarting)return
        if(nearby!=null){resumeNearby();return}
        if(linked()){h.toast("Finish the current Grimoire before starting another nearby game.");return}
        nearbySocialTown=social;nearbyHost=hostGame;nearbyStatus=""
        val title=if(hostGame){if(forceTemporaryNetwork)"Start using hotspot" else if(LOCAL_ONLY)"Start town" else "Start nearby game"}else if(LOCAL_ONLY)"Join town" else "Join nearby game"
        h.openBottom(title,440){l->
            val body=col();nearbyProgress=body;scroll(l,body)
            body.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View){}
                override fun onViewDetachedFromWindow(v:View){if(nearbyProgress===body&&(nearbyStarting||nearbyJoining))closeNearbySession(false)}
            })
            if(!hostGame&&LOCAL_ONLY){
                note(body,"Scan the Storyteller’s game QR. If they opened a private Wi-Fi network, join it with your phone camera first.");primary(body,action("Scan game QR","scan-qr",true){scanNearbyGame(body)})
                body.post{if(body.isAttachedToWindow&&pendingScan==null&&scanner==null)scanNearbyGame(body)};return@openBottom
            }
            var name=nearbyDisplayName();if(LOCAL_ONLY&&hostGame&&name.isEmpty()){friendPrefs.edit().putString("name","Storyteller").apply();name="Storyteller"}
            val proceed=Runnable{
                if(hostGame){
                    if(!nativeHostFallback&&!friendPrefs.getBoolean("trustedLocalGameAccepted",false)){
                        body.removeAllViews();add(body,heading("Private local game",19),-2,7);note(body,"Browser connections are not encrypted. Use a trusted local network.")
                        primary(body,action("Continue","check",true){friendPrefs.edit().putBoolean("trustedLocalGameAccepted",true).apply();startNearbyHost()});h.refitActiveSheet(body)
                    } else startNearbyHost()
                } else scanNearbyGame(body)
            }
            if(name.isEmpty()||(LOCAL_ONLY&&!hostGame)){
                val display=h.edit(if(LOCAL_ONLY)"Player name" else "Your name",if(LOCAL_ONLY&&name!="Storyteller")name else "")
                display.filters=arrayOf(InputFilter.LengthFilter(48));add(body,display,54,10)
                primary(body,action(if(hostGame)"Start game" else "Continue","check",true){val n=display.text.toString().trim{it.code<=32};if(!validName(n))h.toast("Enter a player name (up to 48 characters)")else{friendPrefs.edit().putString("name",n).apply();proceed.run()}})
            }else if(hostGame){
                val town=h.edit("Town name",friendPrefs.getString("meetupName","").orEmpty());town.filters=arrayOf(InputFilter.LengthFilter(80));add(body,town,54,10)
                primary(body,action(if(forceTemporaryNetwork)"Start using hotspot" else "Start town","check",true){val nameValue=town.text.toString().trim{it.code<=32};if(nameValue.isEmpty())h.toast("Enter a town name")else{meetupName=nameValue;friendPrefs.edit().putString("meetupName",nameValue).apply();proceed.run()}});h.refitActiveSheet(body)
            }else{note(body,"Scan the Storyteller’s nearby game QR.");primary(body,action("Scan game QR","scan-qr",true,proceed));body.post{if(body.isAttachedToWindow)proceed.run()}}
        }
    }
    private fun acceptNearbyScan(link:String,anchor:View){
        val browser=canonicalBrowserInvite(link)
        if(browser.isNotEmpty()){
            if(!anchor.isAttachedToWindow)return
            try{val open=Intent(Intent.ACTION_VIEW,Uri.parse(browser));h.closeSheet();h.startActivity(open)}catch(_:ActivityNotFoundException){h.toast("No browser available. Scan with another phone camera.")};return
        }
        val native=canonicalNearbyInvite(link);val body=anchor as? LinearLayout?:return
        if(native.isEmpty()||!body.isAttachedToWindow)return
        body.removeAllViews();note(body,"Join the native town with your player name.")
        val name=nearbyDisplayName();val display=h.edit("Player name",if(name=="Storyteller")"" else name);display.filters=arrayOf(InputFilter.LengthFilter(48));add(body,display,54,10)
        primary(body,action("Join town","check",true){val n=display.text.toString().trim{it.code<=32};if(!validName(n))h.toast("Enter a player name (up to 48 characters)")else{friendPrefs.edit().putString("name",n).apply();joinNearbyGame(native)}})
    }
    private fun stopNearbyWatchdog(){nearbyDeadline?.let{nearbyWatchdog.removeCallbacks(it)};nearbyDeadline=null;nearbyPhase=""}
    private fun watchNearby(generation:Long,stage:String,timeoutMs:Long){
        stopNearbyWatchdog();nearbyPhase=stage
        val deadline=Runnable{
            if(generation==nearbyGeneration&&(nearbyStarting||nearbyJoining))nearbyFailure(if(nearbyHost)"Could not finish $stage. Try the same Wi-Fi option or start a new private network." else "Could not finish $stage. Confirm you are on the Storyteller’s network and scan a fresh game QR.","SETUP_TIMEOUT")
        };nearbyDeadline=deadline;nearbyWatchdog.postDelayed(deadline,timeoutMs)
    }
    protected fun scanNearbyGame(anchor:View){
        if(nearbyStarting||!anchor.isAttachedToWindow)return
        if(!h.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)){h.toast("No camera available. Ask the Storyteller to deal in person.");return}
        pendingScan=Consumer{link->acceptNearbyScan(link,anchor)};pendingScanAnchor=anchor;pendingScanNearby=true
        if(h.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){h.requestPermissions(arrayOf(Manifest.permission.CAMERA),SCAN_PERMISSION);return};openScanner()
    }
    private fun requestRadio(mode:NearbyRadio.Mode,granted:Runnable,denied:Runnable){
        if(NearbyRadio.hasPermissions(h,mode)){granted.run();return}
        val permissions=NearbyRadio.requiredPermissions(mode);if(permissions.isEmpty()){granted.run();return}
        pendingRadioAction=granted;pendingRadioDenied=denied;h.requestPermissions(permissions,RADIO_PERMISSION)
    }
    private fun nearbyProgress(message:String){
        nearbyStatus=message;val body=nearbyProgress?:return;if(!body.isAttachedToWindow)return
        body.removeAllViews();val title=heading(message,19);title.gravity=Gravity.CENTER;add(body,title,-2,12)
        val spin=ProgressBar(h);val sp=h.lp(38,38);sp.gravity=Gravity.CENTER_HORIZONTAL;body.addView(spin,sp)
        primary(body,action("Cancel","x",false){closeNearbySession(false);h.closeSheet()});h.refitActiveSheet(body)
    }
    private fun nearbyFailure(message:String,code:String=""){
        val hostGame=nearbyHost;val social=nearbySocialTown;val body=nearbyProgress
        closeNearbySession(false);nearbyStarting=false;nearbyJoining=false;nearbySocialTown=social;nearbyHost=hostGame;nearbyProgress=body
        if(body==null||!body.isAttachedToWindow){h.toast(message);return}
        body.removeAllViews();add(body,heading(if(hostGame&&forceTemporaryNetwork)"Hotspot unavailable" else "Nearby game unavailable",20),-2,8);note(body,message)
        if(code.isNotEmpty())add(body,label(code,12,MainActivity.MUTED),-2,7)
        primary(body,action("Try again","rotate-cw",true){if(hostGame)startNearbyHost()else scanNearbyGame(body)})
        if(hostGame&&!preferSameWifi){add(body,View(h),7,0);primary(body,action("Use same Wi-Fi","wifi",false){preferSameWifi=true;forceTemporaryNetwork=false;startNearbyHost()})}
        add(body,View(h),7,0);primary(body,action("Play in person","book-open",false){h.closeSheet();if(hostGame)h.startSetup()else h.toast("Ask the Storyteller to deal your physical token.")});h.refitActiveSheet(body)
    }
    private fun radioCallback(generation:Long,scanned:String?):NearbyRadio.Callback=object:NearbyRadio.Callback{
        override fun onStatus(status:String){
            if(generation!=nearbyGeneration)return
            nearbyProgress(if(status.isEmpty())"Connecting to nearby game…" else status)
            if(status.startsWith("Trying an alternative temporary network"))watchNearby(generation,"the alternative temporary network",22000)
        }
        override fun onReady(link:NearbyRadio.Link){if(generation==nearbyGeneration){automaticLanAttempt=false;openNearbyModel(generation,link,scanned)}}
        override fun onFailure(code:String,message:String){
            if(generation!=nearbyGeneration)return
            if(nearbyHost&&automaticLanAttempt){automaticLanAttempt=false;nearbyStarting=false;val old=nearbyRadio;nearbyRadio=null;old?.close();forceTemporaryNetwork=true;startNearbyHost();return}
            nearbyFailure(if(nearbyHost){if(message.isEmpty())"Could not start the local network." else message}else "Could not connect. Scan a fresh game QR.",code)
        }
        override fun onLost(reason:String){
            if(generation!=nearbyGeneration)return
            automaticLanAttempt=false;nearbyStatus="Nearby connection lost";nearbyRadioLost=true;h.refreshTownControls()
            if(nearbyStarting||nearbyJoining){nearbyFailure("The nearby connection ended during setup. Try another local network.","LINK_LOST");return}
            if(client===nearby){cancelDrawSecrets();if(secureOverlay!=null)closeSecure();if(remoteDrawOverlay!=null)closeRemoteDraw(false);squareSignature="";if(route==2)refreshSquare()}
            h.toast(if(nearbyHost)"Host network ended. The old QR cannot reconnect. Your Grimoire is still here." else "Connection ended. Ask the Storyteller for the current game QR.")
        }
    }
    private fun startNearbyHost(){
        if(nearbyStarting)return
        nearbyStarting=true;nearbyHost=true;nearbyRadioLost=false;automaticLanAttempt=false;nearbyProgress("Getting the table ready…")
        val generation=++nearbyGeneration;val radio=NearbyRadio(h);nearbyRadio=radio;watchNearby(generation,"the nearby network setup",42000)
        if(preferSameWifi||(!forceTemporaryNetwork&&radio.hasSharedLan())){
            automaticLanAttempt=!preferSameWifi&&!forceTemporaryNetwork;watchNearby(generation,"the same Wi-Fi connection",8000);radio.host(NearbyRadio.Mode.LAN,radioCallback(generation,null));return
        }
        requestRadio(NearbyRadio.Mode.HOTSPOT,{if(generation==nearbyGeneration&&nearbyRadio!=null){watchNearby(generation,"the nearby network setup",42000);nearbyRadio?.host(NearbyRadio.Mode.HOTSPOT,radioCallback(generation,null))}},{if(generation==nearbyGeneration&&nearbyRadio!=null)nearbyFailure("Nearby Wi-Fi permission is required to create a hotspot.","PERMISSION_REQUIRED")})
    }
    private fun joinNearbyGame(raw:String){
        if(nearbyStarting)return
        val canonical=canonicalNearbyInvite(raw);if(canonical.isEmpty()){h.toast("Not a nearby game QR");return}
        try{NearbyLink.Invite.decode(canonical).use{invite->
            val kind=invite.radioHint().kind();if(kind!="HOTSPOT"&&kind!="LAN")throw IllegalArgumentException("unsupported nearby link")
            val mode=if(kind=="HOTSPOT")NearbyRadio.Mode.HOTSPOT else NearbyRadio.Mode.LAN
            val hint=NearbyRadio.Hint(mode,invite.endpoint().address().hostAddress,invite.radioHint().ssid(),invite.radioHint().passphrase(),invite.radioHint().wpa3())
            nearbyStarting=true;nearbyHost=false;nearbyRadioLost=false;nearbyProgress("Connecting to the Storyteller…");val generation=++nearbyGeneration;nearbyRadio=NearbyRadio(h)
            watchNearby(generation,"the nearby network connection",55000);requestRadio(mode,{if(generation==nearbyGeneration&&nearbyRadio!=null){watchNearby(generation,"the nearby network connection",55000);nearbyRadio?.join(hint,radioCallback(generation,canonical))}},{if(generation==nearbyGeneration)nearbyFailure("Allow the nearby connection permission, or ask the Storyteller to deal in person.")})
        }}catch(_:Exception){nearbyFailure("This nearby game QR is no longer valid. Ask the Storyteller to show a new one.")}
    }
    /** Deliberately closed list of public player assets. No raw asset path, saved game,
     * private assignment, token claim or Storyteller state is reachable here. */
    private fun browserAsset(path:String):ByteArray?{
        if(path=="assets/script-logo.png")return publicScriptLogo?.clone()
        val asset=when{
            path in PLAYER_PAGES->"towns-player/$path"
            path=="assets/community/ccc-parchment.png"||CHARACTER_ART.matcher(path).matches()||TOKEN_ART.matcher(path).matches()||EDITION_ART.matcher(path).matches()||path=="assets/fonts/Metamorphous.woff2"->path.substring(7)
            else->return null
        }
        val opened=try{h.assets.open(asset)}catch(e:IOException){
            if(CHARACTER_ART.matcher(path).matches())return OfficialContentUpdates.readArt(h,asset)
            throw e
        }
        opened.use{input->ByteArrayOutputStream().use{out->
            val buffer=ByteArray(4096)
            while(true){val n=input.read(buffer);if(n<0)break;out.write(buffer,0,n);if(out.size()>2_000_000)throw IOException("Player asset too large")}
            return out.toByteArray()
        }}
    }
    private fun openNearbyModel(generation:Long,link:NearbyRadio.Link,scanned:String?){
        nearbyProgress("Preparing the nearby game…");watchNearby(generation,"the local game setup",25000)
        val hostGame=scanned==null;val name=nearbyDisplayName();val browserGame=hostGame&&!nativeHostFallback;nearbyLink=link
        val capturedPort=AtomicReference<NearbyTownPort>()
        CompletableFuture.supplyAsync<TownClient>{
            var port:NearbyTownPort?=null
            try{
                if(browserGame){
                    val bound=try{link.openServerSocket(0)}catch(bind:Exception){throw IllegalStateException("BROWSER_BIND_FAILED",bind)}
                    try{return@supplyAsync BrowserGameHost.open(File(h.filesDir,"nearby-games/${UUID.randomUUID()}"),name,bound,link.prefixLength,::browserAsset)}
                    catch(setup:Exception){try{bound.close()}catch(_:Exception){};throw IllegalStateException("BROWSER_START_FAILED",setup)}
                }
                port=if(hostGame){
                    val hint=if(link.hint.mode==NearbyRadio.Mode.HOTSPOT)NearbyLink.RadioHint.wifi("HOTSPOT",link.hint.ssid,link.hint.passphrase,link.hint.wpa3)else NearbyLink.RadioHint.lan()
                    NearbyTownPort.host(NearbyLink.Endpoint.of(link.localAddress,link.prefixLength),link.openServerSocket(0),AndroidNearbyTlsIdentity.create(),hint)
                }else NearbyTownPort.guest(link::openSocket)
                capturedPort.set(port);RemoteTownClient.open(File(h.filesDir,"nearby-games/${UUID.randomUUID()}"),name,port)
            }catch(e:Exception){port?.close();throw CompletionException(e)}
        }.whenComplete{candidate,error->h.runOnUiThread outer@{
            if(generation!=nearbyGeneration||h.isFinishing||h.isDestroyed){if(candidate!=null)try{candidate.close()}catch(_:Exception){};return@outer}
            if(error!=null){
                var cause:Throwable=error;while(cause is CompletionException&&cause.cause!=null)cause=cause.cause!!
                val code=if(cause.message=="BROWSER_BIND_FAILED")"BROWSER_BIND_FAILED" else "BROWSER_START_FAILED"
                nearbyFailure(if(code=="BROWSER_BIND_FAILED")"The network started but the game could not attach to its local address. Try again or use shared Wi-Fi." else "The network started but the local game could not be created. Try again or play in person.",code);return@outer
            }
            nearby=candidate;nearbyPort=capturedPort.get();candidate.onChanged{h.runOnUiThread{onNearbyChanged(generation,candidate)}}
            (if(candidate is RemoteTownClient)candidate.connectAsync(true)else CompletableFuture.completedFuture<Void>(null)).thenCompose<UUID?>{
                if(hostGame){var title=meetupName;val social=nearbySocialTown;val socialClient=remote;if(social!=null&&socialClient!=null)try{title=socialClient.snapshot(social).name()}catch(_:Exception){};candidate.createTownAsync(title).thenApply{it.townId()}}
                else candidate.joinInviteAsync(scanned).thenApply{null}
            }.whenComplete{localTown,failed->h.runOnUiThread inner@{
                if(generation!=nearbyGeneration||candidate!==nearby)return@inner
                if(failed!=null){nearbyFailure("The local game server started but the table could not be established. Try again.","TABLE_CREATE_FAILED");return@inner}
                nearbyStarting=false;if(hostGame)stopNearbyWatchdog()else watchNearby(generation,"the Storyteller’s game",30000)
                if(hostGame){nearbyTown=localTown;client=nearby;townId=localTown;selectedGame=null;h.closeSheet();showSquare()}
                else{nearbyJoining=true;nearbyProgress("Waiting for players…");onNearbyChanged(generation,candidate)}
            }}
        }}
    }
    private fun onNearbyChanged(generation:Long,candidate:TownClient){
        if(generation!=nearbyGeneration||nearby!==candidate||h.isDestroyed||h.isFinishing)return
        if(candidate is BrowserGameHost&&!candidate.localConnectionReady())nearbyRadioLost=true
        nearbyTown?.let{saveNearbyArchives(candidate,it)}
        if(nearbyJoining){
            val groups=candidate.listTowns();if(groups.isEmpty())return;val target=groups[0].townId();nearbyTown=target
            val games=candidate.liveGames(target);if(games.isEmpty())return;val discovered=games[0].gameId()
            if(nearbyGame!=discovered){nearbyGame=discovered;candidate.selectGame(target,discovered)}
            val found=candidate.game(target,discovered);if(found.isEmpty||!candidate.isGameSynchronized(target,discovered))return
            val g=found.get();nearbyJoining=false;stopNearbyWatchdog();client=candidate;townId=nearbyTown;selectedGame=nearbyGame;h.closeSheet();showSquare()
            if(g.stage()==Stage.JOINING&&ownSeat(g)==null)send(JoinGame(g.gameId()));return
        }
        if(client===nearby&&route==2&&h.screen=="home"){
            if(!nearbyLinkReady()){cancelDrawSecrets();if(secureOverlay!=null)closeSecure();if(remoteDrawOverlay!=null)closeRemoteDraw(false)}
            squareSignature="";safely(::refreshSquare)
        }
        if(linked()&&linkedNearby&&linkedStage==Stage.PLAYING){h.refreshTownControls();onGrimSaved()}
    }
    protected fun resumeNearby(){
        val current=nearby
        if(current==null){h.toast("No nearby game is open.");return}
        client=current;townId=nearbyTown;selectedGame=nearbyGame
        val target=townId?:run{h.toast("Getting the nearby table ready…");return}
        if(selectedGame==null){val games=current.liveGames(target);if(games.isNotEmpty()){nearbyGame=games[0].gameId();selectedGame=nearbyGame}}
        if(selectedGame==null){
            if(nearbyHost){if(route!=2||pages.peekLast()!==squarePage)showSquare()else refreshSquare()}else h.toast("Waiting for the Storyteller’s game.");return
        }
        val game=selectedGame?:return;if(current.liveGames(target).any{it.gameId()==game})current.selectGame(target,game)
        if(route==2&&squarePage!=null&&pages.peekLast()===squarePage)refreshSquare()else showSquare()
    }
    protected fun closeNearbySession(returnToSocial:Boolean){
        nearbyGeneration++;stopNearbyWatchdog();pendingRadioAction=null;pendingRadioDenied=null;pendingScan=null;pendingScanAnchor=null;nearbyStarting=false;nearbyJoining=false
        val old=nearby;if(old!=null&&nearbyTown!=null&&!saveNearbyArchives(old,nearbyTown))h.toast("Completed game still saved in the nearby session; local history could not be updated.")
        nearby=null;nearbyPort=null;nearbyLink=null;publicScriptLogo=null;nearbyRadioLost=false;val radio=nearbyRadio;nearbyRadio=null
        if(old!=null){old.clearVolatileReveal();CompletableFuture.runAsync{try{old.close()}catch(_:Exception){}}};radio?.close()
        if(client===old){client=remote;townId=nearbySocialTown;selectedGame=null}
        nearbyTown=null;nearbyGame=null;nearbyProgress=null;nearbyStatus=""
        if(returnToSocial){route=if(client!=null&&townId!=null)1 else 0;h.currentHomeTab=TAB;h.showHome()}
    }
    protected fun showBrowserQr(browser:BrowserGameHost){
        val link=nearbyLink?:return;if(browser!==nearby||!nearbyLinkReady())return
        val hint=link.hint;val hotspot=hint.mode==NearbyRadio.Mode.HOTSPOT
        h.openBottom("Invite players",580){l->
            h.sheet?.window?.let{h.applyWindowPrivacy(it)};val body=col();scroll(l,body)
            var networkStep=hotspot
            val render=object:Runnable{
                override fun run(){
                    body.removeAllViews()
                    try{
                        val window=AdaptiveWindow.of(h)
                        val sheetWidth=h.sheetWidthEstimateDp()
                        val wide=sheetWidth>=500 && window.contentWidthDp()>=560
                        val qrSize=maxOf(h.dp(120f),minOf(h.dp(if(wide)230f else 270f),h.dp((sheetWidth-32).toFloat()),h.dp(window.heightDp*(if(wide).58f else .42f))))
                        val instructions=col();val joinRow=if(wide)h.row()else body
                        if(wide){joinRow.gravity=Gravity.CENTER_VERTICAL;body.addView(joinRow,LinearLayout.LayoutParams(-1,-2))}
                        val instruction=label(if(networkStep)"1 / 2 · Scan this QR with the phone camera, then join the hotspot." else if(hotspot)"2 / 2 · Scan this QR to open the game. Keep the same browser and hotspot to reconnect." else "Scan this QR with the phone camera to join. Stay on the same Wi-Fi. Reopening the same browser reconnects while this table is open.",16,MainActivity.TEXT)
                        instruction.text=instruction.text.toString()+" Tap the code to switch contrast.";instruction.gravity=Gravity.CENTER;instruction.setPadding(h.dp(6f),h.dp(4f),h.dp(6f),h.dp(4f));add(instructions,instruction,-2,8)
                        if(networkStep){
                            val wifi="WIFI:T:"+(if(hint.wpa3)"SAE" else "WPA")+";S:"+wifiQrEscape(hint.ssid)+";P:"+wifiQrEscape(hint.passphrase)+";;"
                            val qr=ThemedQr.image(h,wifi,512,"Join temporary private Wi-Fi");joinRow.addView(qr,LinearLayout.LayoutParams(qrSize,qrSize).apply{gravity=Gravity.CENTER})
                            primary(instructions,action("Next · Game QR","chevron-right",true){networkStep=false;run()})
                        }else{
                            val qr=ThemedQr.image(h,browser.url(),512,"Browser player game QR");joinRow.addView(qr,LinearLayout.LayoutParams(qrSize,qrSize).apply{gravity=Gravity.CENTER})
                            if(hotspot&&wide){
                                val actions=h.row();val target=maxOf(h.dp(52f),h.touchSize());val back=action("Wi-Fi QR","chevron-left",false){networkStep=true;run()};back.contentDescription="Back · Wi-Fi QR";actions.addView(back,LinearLayout.LayoutParams(0,target,1f))
                                actions.addView(action("Done","check",true,h::dismissUserSheet),LinearLayout.LayoutParams(0,target,1f).apply{leftMargin=h.dp(6f)});instructions.addView(actions,LinearLayout.LayoutParams(-1,-2))
                            }else{
                                if(hotspot){primary(instructions,action("Back · Wi-Fi QR","chevron-left",false){networkStep=true;run()});add(instructions,View(h),7,0)}
                                primary(instructions,action("Done","check",true,h::dismissUserSheet))
                            }
                        }
                        joinRow.addView(instructions,LinearLayout.LayoutParams(if(wide)0 else -1,-2,if(wide)1f else 0f).apply{if(wide)leftMargin=h.dp(10f)else topMargin=h.dp(8f)})
                    }catch(_:Exception){note(body,"Could not show the join QR. Check the local connection and try again.")}
                    h.refitActiveSheet(body)
                }
            };render.run()
        }
    }
    protected fun showNearbyQr(){
        val current=nearby?:return;if(client!==current||!nearbyHost||townId==null||commandPending)return
        if(current is BrowserGameHost){showBrowserQr(current);return}
        val target=townId?:return
        h.openBottom("Join nearby game",530){l->
            val body=col();scroll(l,body);body.post{
                if(!body.isAttachedToWindow||current!==nearby||commandPending)return@post
                commandPending=true;note(body,"Preparing a one-time game QR…");h.sheet?.window?.let{h.applyWindowPrivacy(it)}
                current.inviteAsync(target).whenComplete{link,error->h.runOnUiThread done@{
                    commandPending=false;if(!body.isAttachedToWindow||current!==nearby)return@done;body.removeAllViews()
                    if(error!=null||canonicalNearbyInvite(link).isEmpty()){note(body,"Could not prepare the game QR. Close this panel and try again.");return@done}
                    try{val qr=ThemedQr.image(h,link,512,"Nearby game QR code");add(body,qr,270,12);note(body,"Ask one friend to tap Join town and scan this code. Show a fresh QR for the next player.");primary(body,action("Done","check",true,h::dismissUserSheet))}
                    catch(_:Exception){note(body,"Could not display the QR. Close this panel and try again.")}
                }}
            }
        }
    }
    protected fun closeScanner(){scanner?.close();scanner=null}
    protected fun scanInvite(anchor:View,accepted:Consumer<String>){
        if(commandPending)return
        // Remains social-only, not an activation of the disabled release route.
        if(remote==null||!friendPrefs.getBoolean("consent",false)){h.toast("Connect to Town first.");return}
        if(!h.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)){h.toast("No camera available. Paste an invitation instead.");return}
        pendingScan=accepted;pendingScanAnchor=anchor;pendingScanNearby=false
        if(h.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){h.requestPermissions(arrayOf(Manifest.permission.CAMERA),SCAN_PERMISSION);return};openScanner()
    }
    fun permissionResult(request:Int,results:IntArray):Boolean{
        if(request==RADIO_PERMISSION){
            val launch=pendingRadioAction;val denied=pendingRadioDenied;pendingRadioAction=null;pendingRadioDenied=null
            val granted=results.isNotEmpty()&&results.all{it==PackageManager.PERMISSION_GRANTED}
            if(granted&&launch!=null)launch.run()else denied?.run();return true
        }
        if(request!=SCAN_PERMISSION)return false
        if(results.isNotEmpty()&&results[0]==PackageManager.PERMISSION_GRANTED&&pendingScan!=null)openScanner()
        else{val local=pendingScanNearby;pendingScan=null;pendingScanAnchor=null;pendingScanNearby=false;h.toast(if(local)"Camera permission was not granted. Ask the Storyteller to deal in person." else "Camera permission was not granted. You can paste an invitation.")}
        return true
    }
    protected fun openScanner(){
        if(!foreground)return
        val accepted=pendingScan;val anchor=pendingScanAnchor;val local=pendingScanNearby;pendingScan=null;pendingScanAnchor=null;pendingScanNearby=false
        if(accepted==null||anchor==null||!anchor.isAttachedToWindow||(!local&&remote==null)||h.isFinishing||h.isDestroyed||h.currentHomeTab!=TAB)return
        closeScanner();val callback=Consumer<String>{link->closeScanner();if((local||remote!=null)&&h.currentHomeTab==TAB&&!h.isFinishing&&!h.isDestroyed&&anchor.isAttachedToWindow)accepted.accept(link)}
        scanner=if(local)TownQrScanner(h,callback,::canonicalGameInvite,true)else TownQrScanner(h,callback);scanner?.show()
    }

    companion object {
        const val TAB=5
        const val LOCAL_ONLY=true
        private const val SCAN_PERMISSION=8074
        private const val RADIO_PERMISSION=8075
        private val BROWSER_INVITE=Pattern.compile("^http://([0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}):([1-9][0-9]{0,4})/#join=([A-Za-z0-9_-]{43})$")
        private val PLAYER_PAGES=setOf("index.html","app.js","night-audio.js","style.css")
        private val CHARACTER_ART=Pattern.compile("assets/characters/[A-Za-z0-9_-]{1,128}\\.webp")
        private val TOKEN_ART=Pattern.compile("assets/token/(background-img|character-token-noise|clockface|shroud)\\.webp")
        private val EDITION_ART=Pattern.compile("assets/editions/(tb|bmr|snv|taf)_logo\\.webp")
        @JvmStatic protected fun canonicalNearbyInvite(raw:String?):String{
            if(raw==null||!raw.startsWith("nocturne-local:v1:")||raw.length>4096)return ""
            return try{NearbyLink.Invite.decode(raw).use{raw}}catch(_:Exception){""}
        }
        @JvmStatic fun canonicalBrowserInvite(raw:String?):String{
            if(raw==null||raw.length>170)return ""
            val m=BROWSER_INVITE.matcher(raw);if(!m.matches())return ""
            return try{
                val port=m.group(2).toInt();if(port>65535)return ""
                val a=m.group(1).split('.');val n=IntArray(4)
                for(i in 0..3){n[i]=a[i].toInt();if(n[i]>255||a[i]!=n[i].toString())return ""}
                val local=n[0]==10||(n[0]==172&&n[1] in 16..31)||(n[0]==192&&n[1]==168)||(n[0]==169&&n[1]==254)||(n[0]==100&&n[1] in 64..127)
                if(local)raw else ""
            }catch(_:RuntimeException){""}
        }
        private fun canonicalGameInvite(raw:String?):String=canonicalBrowserInvite(raw).ifEmpty{canonicalNearbyInvite(raw)}
        private fun wifiQrEscape(raw:String):String=raw.replace("\\","\\\\").replace(";","\\;").replace(",","\\,").replace(":","\\:").replace("\"","\\\"")
    }
}
