package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.os.*;
import android.text.InputFilter;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.content.Context;
import com.nocturne.towns.*;
import com.nocturne.towns.transport.SimplexTownPort;
import com.nocturne.towns.transport.NearbyRadio;
import com.nocturne.towns.transport.NearbyLink;
import com.nocturne.towns.transport.AndroidNearbyTlsIdentity;
import com.nocturne.towns.transport.NearbyTownPort;
import java.util.concurrent.CompletableFuture;
import com.nocturne.towns.TownProtocol.*;
import static com.nocturne.towns.TownProtocol.standardSplit;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.*;
import java.util.function.Consumer;

/**
 * Native friend-facing Towns. Messaging runs through an authenticated independent transport;
 * authoritative game state is separate from chat, and only the Storyteller holds private assignments.
 * No secret role enters a public page or saved UI state.
 */
final class TownsUi extends TownGameController {
    static java.util.function.Function<Context,TownNetworkPort> transportFactory=SimplexTownPort::new;
    private RemoteTownClient connectingClient;private boolean connecting,connectionFailed;private String connectionStage="",connectionDetails="";private String pendingInvite="";
    private final TownChatStore chatStore;private EditText chatInput;private TextView newMessagesButton;private FrameLayout chatViewport;private String chatSignature="",pinSignature="";private final Map<UUID,ChatAnchor> chatAnchors=new HashMap<>();private record ChatAnchor(String tag,int offset,boolean bottom){}private boolean restoringScroll;private int waitingJoinCount=-1;
    private CompletedGameStore completedGames;private final Set<UUID> archiveQueueing=new HashSet<>();private final Map<UUID,Long> archiveRetryAt=new HashMap<>();
    private FrameLayout host;
    private PopupWindow townInfoPopup;
    private LinearLayout chatMessages, pinnedArea;
    private ScrollView chatScroll;
    private TextView chatTitle, chatSub;
    private View chatPage;


    TownsUi(MainActivity h){super(h);chatStore=new TownChatStore(h);try{completedGames=new CompletedGameStore(new File(h.getFilesDir(),"nearby-completed"));}catch(IOException unavailable){completedGames=null;}connectionFailed=friendPrefs.getBoolean("startupFailed",false);connectionStage=friendPrefs.getString("startupStage","");connectionDetails=friendPrefs.getString("startupDiagnostics","");}
    @Override protected void connectionCard(){LinearLayout wait=sectionCard();add(wait,heading(nearbyRadioLost?"Nearby connection ended":"Connection interrupted",17),-2,6);note(wait,nearbyRadioLost?(nearbyHost?"The host network ended. This QR cannot reconnect. Your current Grimoire is still saved here; continue in person or close this table and start a new one.":"This table connection ended. Ask the Storyteller for the current game QR."):"Showing the last public state. Reconnect to the Storyteller’s Wi-Fi or hotspot, then retry.");if(!nearbyRadioLost){primary(wait,action("Reconnect","rotate-cw",true,this::retryNearby));add(wait,new View(h),7,0);}primary(wait,action(nearbyHost&&linked()?(linkedStage==Stage.DRAWING?"End interrupted draw":"Continue in person"):nearbyHost?"Close table":"Leave town","x",false,this::leaveInterruptedGame));add(squareBody,wait,-2,9);}
    
    private String platformDiagnostics(){String version="unknown";try{android.content.pm.PackageInfo info=h.getPackageManager().getPackageInfo(h.getPackageName(),0);version=info.versionName+" ("+(Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode)+")";}catch(Exception ignored){}return "Nocturne Towns "+version+"\nAndroid API "+Build.VERSION.SDK_INT+"\nABI "+String.join(", ",Build.SUPPORTED_ABIS);}
    private String safeFailureClass(Throwable error){Throwable cause=error;while(cause!=null&&(cause instanceof java.util.concurrent.CompletionException||cause instanceof java.util.concurrent.ExecutionException)&&cause.getCause()!=null)cause=cause.getCause();return cause==null?"Unknown":cause.getClass().getSimpleName().replaceAll("[^A-Za-z0-9_$]","");}
    private String startupMessage(String diagnostics,Throwable error){String text=(diagnostics==null?"":diagnostics).toLowerCase(Locale.ROOT),type=safeFailureClass(error);if(text.contains("abi")&&text.contains("unsupported")||type.contains("UnsatisfiedLink")||text.contains("native_load")||text.contains("engine_load"))return "The messaging engine could not start on this phone.";if(text.contains("keystore")||text.contains("database")||text.contains("storage"))return "The private message store could not open.";if(text.contains("relay")||text.contains("network")||type.contains("Timeout")||type.contains("UnknownHost"))return "The private messaging connection could not be established.";return "Private messaging could not start.";}
    private void copyDiagnostics(){String text=connectionDetails.isEmpty()?platformDiagnostics()+"\nStartup stage: "+connectionStage:connectionDetails;android.content.ClipboardManager cb=(android.content.ClipboardManager)h.getSystemService(Context.CLIPBOARD_SERVICE);cb.setPrimaryClip(android.content.ClipData.newPlainText("Nocturne diagnostic",text));h.toast("Diagnostics copied");}
    private void connectionFailed(RemoteTownClient candidate,Throwable error){connecting=false;connectingClient=null;connectionFailed=true;String diagnostic="";try{if(candidate!=null)diagnostic=candidate.diagnostics();}catch(RuntimeException ignored){}connectionStage=startupMessage(diagnostic,error);connectionDetails=platformDiagnostics()+"\n"+connectionStage+"\nFailure type: "+safeFailureClass(error)+(diagnostic==null||diagnostic.isEmpty()?"":"\n"+diagnostic);friendPrefs.edit().putBoolean("startupFailed",true).putString("startupStage",connectionStage).putString("startupDiagnostics",connectionDetails).apply();try{if(candidate!=null)candidate.close();}catch(Exception ignored){}refreshList();}
    private void connect(String name,boolean consent){if(LOCAL_ONLY||connecting||remote!=null)return;connecting=true;connectionFailed=false;connectionStage="Opening private messaging…";connectionDetails="";friendPrefs.edit().putString("name",name).putBoolean("consent",consent).putBoolean("startupFailed",false).remove("startupStage").remove("startupDiagnostics").commit();refreshList();RemoteTownClient candidate=null;try{candidate=RemoteTownClient.open(new File(h.getFilesDir(),"towns-friends"),name,transportFactory.apply(h));final RemoteTownClient created=candidate;connectingClient=created;created.onChanged(()->h.runOnUiThread(()->{if(connectingClient==created){connectionStage=created.status();if(route==0&&h.currentHomeTab==TAB)refreshList();return;}if(remote!=created)return;flushCompletedGames();if("home".equals(h.screen)&&h.currentHomeTab==TAB){safely(()->{if(route==0)refreshList();else{refreshChat(false);if(route==2&&secureOverlay==null)refreshSquare();}});}if(linked()&&!linkedNearby&&linkedStage==Stage.PLAYING)onGrimSaved();}));created.connectAsync(consent).whenComplete((ignored,error)->h.runOnUiThread(()->{if(h.isDestroyed()||h.isFinishing()){try{created.close();}catch(Exception e){}return;}if(error!=null){connectionFailed(created,error);return;}connecting=false;connectingClient=null;remote=created;if(client!=nearby||nearby==null)client=created;connectionFailed=false;flushCompletedGames();friendPrefs.edit().putBoolean("startupFailed",false).remove("startupDiagnostics").remove("startupStage").apply();if(linked()&&!linkedNearby&&linkedTown!=null){townId=linkedTown;selectedGame=linkedGame;}refreshList();if(!pendingInvite.isEmpty()){String link=pendingInvite;pendingInvite="";joinTown(link);}}));}catch(Exception|LinkageError e){connectionFailed(candidate,e);}}
    private String status(){return remote==null?(connecting?"Connecting…":"Not connected"):remote.status();}
    @Override protected UUID savedSelection(UUID town){return chatStore.selection(town);}
    @Override protected void rememberSelection(UUID town,UUID game){chatStore.selection(town,game);}
    @Override protected void safely(Runnable task){
        try{task.run();}
        catch(Failure e){h.toast(failureMessage(e.code()));}
        catch(Exception e){h.toast("Towns could not complete that action. Local data retained.");}
    }
    @Override protected String failureMessage(Code c){
        switch(c){
            case TOKEN_UNAVAILABLE:return "That token was already taken. Pick another.";
            case ALREADY_CLAIMED:case REVEAL_CONSUMED:return "Your token has already been drawn.";
            case COUNT_MISMATCH:case PLAYER_LIMIT:return "The player count does not match this script.";
            case UNCLAIMED:return "Wait for every player to draw.";
            case GAME_PINNED:return "This town already has a pinned game.";
            case BAG_INVALID:return "Choose a complete bag and explain any changed split.";
            case WRONG_STAGE:case STALE_GAME:case STALE_REVISION:return "The game changed. Refresh and try again.";
            case NOT_AUTHORIZED:return "Only the Storyteller can do that.";
            default:return "Action unavailable in this local state.";
        }
    }
    private int colors(int day,int night){return "light".equals(h.data.theme)?day:night;}
    private TextView shortAction(String visible,String spoken,String glyph,boolean primary,Runnable run){TextView t=action(visible,glyph,primary,run);t.setContentDescription(spoken);return t;}
    private void pair(LinearLayout p,TextView a,TextView b){
        LinearLayout r=h.row();int height=Math.max(h.dp(50),h.touchSize());
        r.addView(a,new LinearLayout.LayoutParams(0,height,1));
        LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,height,1);q.leftMargin=h.dp(7);r.addView(b,q);
        p.addView(r,new LinearLayout.LayoutParams(-1,height));
    }
    private View image(String glyph,int color,int size){
        ImageView i=new ImageView(h);i.setImageDrawable(IconGlyph.drawable(h,glyph,color,size));i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return i;
    }
    private TextView tinyBadge(String text,int tone){
        TextView b=label(text,11,tone);b.setPadding(h.dp(8),h.dp(4),h.dp(8),h.dp(4));b.setGravity(Gravity.CENTER);b.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,8));return b;
    }
    @Override protected LinearLayout page(){LinearLayout p=col();p.setBackground(h.gradFelt());p.setPadding(h.dp(2),h.dp(1),h.dp(2),h.dp(4));return p;}
    @Override protected void top(LinearLayout page,String title,String subtitle,boolean back, Runnable secondary,String secondaryGlyph,String secondaryLabel){
        LinearLayout r=h.row();r.setGravity(Gravity.CENTER_VERTICAL);
        if(back){TextView b=h.vectorButton("chevron-left","Back",this::goBack);r.addView(b,h.lp(48,48));}
        LinearLayout info=col();TextView t=heading(title,22);
        if(!back&&"Towns".equals(title)&&LOCAL_ONLY){LinearLayout titleRow=h.row();titleRow.setGravity(Gravity.CENTER_VERTICAL);t.setSingleLine(true);t.setEllipsize(null);t.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);int titleWidth=(int)Math.ceil(t.getPaint().measureText(title))+h.dp(4);titleRow.addView(t,new LinearLayout.LayoutParams(titleWidth,-2));TextView details=h.bareIcon("info","About Towns",()->{});IconGlyph.apply(details,"info",MainActivity.GOLD,17,false);details.setPadding(0,0,0,0);details.setTag("towns-info");details.setOnClickListener(v->showTownsInfo(v));titleRow.addView(details,new LinearLayout.LayoutParams(h.touchSize(),h.touchSize()));add(info,titleRow,-2,0);}else{h.fitLine(t,13,22);add(info,t,29,0);}
        if(!subtitle.isEmpty()){TextView sub=label(subtitle,11,MainActivity.MUTED);h.fitLine(sub,10,11);add(info,sub,19,0);}
        LinearLayout.LayoutParams titleSize=new LinearLayout.LayoutParams(0,-2,1);titleSize.setMargins(h.dp(back?9:0),0,h.dp(7),0);r.addView(info,titleSize);
        if(secondary!=null)r.addView(h.vectorButton(secondaryGlyph,secondaryLabel,secondary),h.lp(48,48));
        add(page,r,55,9);
    }
    @Override protected LinearLayout townsFeatures(boolean compact){
        LinearLayout features=col();features.setTag("towns-features");features.setGravity(Gravity.CENTER_HORIZONTAL);features.setPadding(h.dp(12),h.dp(2),h.dp(12),h.dp(2));
        String[] labels={"Draw roles simultaneously","Share game script","Live town square info","No app needed"};
        String[] glyphs={"dice-5","file-text","users","scan-qr"};
        // Align all icon/label pairs as one column even when the view is centered.
        LinearLayout block=col();
        for(int i=0;i<labels.length;i++){LinearLayout line=h.row();line.setGravity(Gravity.CENTER_VERTICAL);line.setTag("town-feature-"+i);line.setMinimumHeight(h.dp(compact?30:36));
            View icon=image(glyphs[i],MainActivity.GOLD,compact?18:22);line.addView(icon,h.lp(compact?26:32,compact?26:32));
            TextView word=label(labels[i],compact?12:14,MainActivity.TEXT);word.setMaxLines(2);word.setGravity(Gravity.CENTER_VERTICAL);word.setTypeface(AppTypography.body(h,h.data.bodyFont));LinearLayout.LayoutParams words=new LinearLayout.LayoutParams(-2,-2);words.leftMargin=h.dp(7);line.addView(word,words);block.addView(line,new LinearLayout.LayoutParams(-1,-2));}
        features.addView(block,new LinearLayout.LayoutParams(-2,-2));return features;
    }
    private void showTownsInfo(View anchor){
        closeTownsInfo();LinearLayout body=sectionCard();body.setTag("towns-info-popup");body.setPadding(h.dp(14),h.dp(12),h.dp(14),h.dp(12));add(body,heading("Towns",18),-2,0);
        add(body,label("A local game for players around your table. Host over shared Wi-Fi or a hotspot; players scan a QR in their browsers to draw roles, read the script and follow the live town square.",14,MainActivity.TEXT),-2,8);
        note(body,"Your Storyteller grimoire stays private.");
        android.graphics.Rect frame=new android.graphics.Rect();anchor.getWindowVisibleDisplayFrame(frame);int max=Math.max(h.dp(180),frame.width()-h.dp(24));int width=Math.min(max,h.dp(330));
        PopupWindow popup=new PopupWindow(body,width,-2,true);townInfoPopup=popup;popup.setOnDismissListener(()->{if(townInfoPopup==popup)townInfoPopup=null;});popup.setBackgroundDrawable(h.bg(MainActivity.SURFACE,MainActivity.LINE,16));popup.setElevation(h.dp(8));popup.setOutsideTouchable(true);popup.setClippingEnabled(true);popup.showAsDropDown(anchor,-h.dp(20),h.dp(2),Gravity.START);
    }
    private void closeTownsInfo(){if(townInfoPopup!=null){PopupWindow popup=townInfoPopup;townInfoPopup=null;popup.dismiss();}}
    @Override protected void section(LinearLayout p,String title){add(p,heading(title,16),-2,7);}
    /** Root is mounted inside the existing four-tab home layout, not a WebView. */
    void mount(LinearLayout base){
        beforeRootReset();host=new FrameLayout(h);base.addView(host,new LinearLayout.LayoutParams(-1,0,1));pages.clear();chatPage=null;squarePage=null;
        final int oldRoute=route;final UUID oldTown=townId;final TownClient oldClient=client;
        try{renderList();}catch(RuntimeException e){LinearLayout failed=page();top(failed,"Towns","Local storage unavailable",false,()->{h.currentHomeTab=4;h.showHome();},"material:settings","Settings");note(failed,"Unable to open saved towns. No data was erased.");push(failed);return;}if(oldRoute==2&&oldClient==nearby&&nearby!=null&&oldTown!=null){safely(()->{if(nearbySocialTown!=null&&remote!=null){client=remote;townId=nearbySocialTown;selectedGame=null;showChat();}client=nearby;townId=nearbyTown;selectedGame=nearbyGame;showSquare();});}else if(oldRoute>0&&oldTown!=null&&oldClient==remote&&remote!=null){safely(()->{client=remote;townId=oldTown;selectedGame=null;showChat();});}else if(!LOCAL_ONLY&&remote==null&&!connecting&&!connectionFailed&&friendPrefs.getBoolean("consent",false)){String name=friendPrefs.getString("name", "");if(!name.isEmpty())connect(name,true);}
    }
    boolean hasBack(){return secureOverlay!=null||remoteDrawOverlay!=null||pages.size()>1;}
    View backTarget(){return secureOverlay!=null?secureOverlay:remoteDrawOverlay!=null?remoteDrawOverlay:pages.peekLast();}
    @Override protected void goBack(){
        if(secureOverlay!=null){closeSecure();return;}if(remoteDrawOverlay!=null){closeRemoteDraw(true);return;}if(pages.size()<=1)return;
        if(route==1)rememberChatAnchor();if(route==2)cancelDrawSecrets();View leaving=pages.removeLast();leaving.animate().cancel();host.removeView(leaving);
        View prev=pages.peekLast();prev.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);prev.setTranslationX(0);prev.setTranslationY(0);prev.setAlpha(1);
        if(client==nearby){nearbyGame=selectedGame;client=remote;townId=nearbySocialTown;selectedGame=null;}
        if(pages.size()==1){route=0;refreshList();}
        else{route=1;refreshChat(false);}
    }
    void onPause(){closeTownsInfo();foreground=false;closeScanner();cancelDrawSecrets();if(secureOverlay!=null)closeSecure();}
    void onResume(){foreground=true;if(pendingScan!=null&&h.checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)openScanner();if(remote!=null){remote.refreshAsync().exceptionally(error->null);flushCompletedGames();}if(nearby!=null&&!nearbyRadioLost){if(nearby instanceof BrowserGameHost browser&&!browser.localConnectionReady()){nearbyRadioLost=true;h.refreshTownControls();}else {retryNearby();if(linked()&&linkedStage==Stage.PLAYING)onGrimSaved();}}if(client!=null&&route==2&&"home".equals(h.screen)&&h.currentHomeTab==TAB){squareSignature="";safely(this::refreshSquare);}if(!LOCAL_ONLY&&remote==null&&!connecting&&!connectionFailed&&friendPrefs.getBoolean("consent",false)){String name=friendPrefs.getString("name", "");if(!name.isEmpty())connect(name,true);}}
    void close(){pendingScan=null;pendingScanAnchor=null;pendingRadioAction=null;pendingRadioDenied=null;onPause();closeNearbySession(false);if(completedGames!=null)try{completedGames.close();}catch(IOException ignored){}completedGames=null;cancelPendingGrimSync();try{if(remote!=null)remote.close();if(connectingClient!=null)connectingClient.close();}catch(IOException ignored){}remote=null;connectingClient=null;client=null;}
    void beforeRootReset(){closeTownsInfo();pendingScan=null;pendingScanAnchor=null;closeScanner();rememberChatAnchor();if(secureOverlay!=null)closeSecure();if(remoteDrawOverlay!=null)closeRemoteDraw(false);if(route==2)cancelDrawSecrets();}
    @Override protected void push(View p){
        View prev=pages.peekLast();if(prev!=null)prev.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        pages.addLast(p);host.addView(p,new FrameLayout.LayoutParams(-1,-1));
        if(!h.data.reduceMotion&&prev!=null){p.setTranslationX(h.dp(22));p.setAlpha(1);p.animate().translationX(0).setDuration(180).start();}
    }
    private void renderList(){
        route=0;LinearLayout p=page();top(p,"Towns",LOCAL_ONLY?"":"Private groups",false,()->h.navigateHomeTab(4),"material:settings","Settings");
        townList=col();scroll(p,townList);push(p);refreshList();
    }
    private void refreshList(){if(townList==null)return;townList.removeAllViews();if(LOCAL_ONLY){if(renderAdaptiveTownLanding())return;if(townList.getParent() instanceof ScrollView sv)sv.setFillViewport(true);townList.setGravity(Gravity.CENTER);TownMeetupMark mark=new TownMeetupMark(h,MainActivity.GOLD);android.content.res.Configuration cfg=h.getResources().getConfiguration();boolean tight=cfg.screenHeightDp<690||h.data.uiScale>=120;add(townList,mark,cfg.screenHeightDp<500?50:tight?70:108,tight?3:6);add(townList,townsFeatures(tight),-2,tight?4:8);add(townList,nearbyActions(),-2,tight?6:12);return;}if(townList.getParent() instanceof ScrollView)((ScrollView)townList.getParent()).setFillViewport(remote==null);townList.setGravity(remote==null?Gravity.CENTER_VERTICAL:Gravity.TOP);if(remote==null){add(townList,nearbyActions(),-2,12);LinearLayout intro=sectionCard();TextView introHeading=heading("Your towns",19);introHeading.setGravity(Gravity.CENTER);add(intro,introHeading,-2,7);if(connecting){add(intro,label(connectionStage.isEmpty()?"Connecting to private messaging…":connectionStage,14,MainActivity.GOLD),-2,5);ProgressBar wait=new ProgressBar(h);LinearLayout.LayoutParams spin=h.lp(34,34);spin.gravity=Gravity.CENTER_HORIZONTAL;intro.addView(wait,spin);add(townList,intro,-2,10);return;}if(connectionFailed){add(intro,heading(connectionStage.isEmpty()?"Connection failed":connectionStage,16),-2,8);note(intro,"Your name and consent have been saved. Retry without entering any relay settings. If it fails again, copy the diagnostic and send it to the developer.");primary(intro,action("Retry connection","rotate-cw",true,()->connect(friendPrefs.getString("name",""),true)));add(intro,new View(h),7,0);primary(intro,action("Copy diagnostics","copy",false,this::copyDiagnostics));add(townList,intro,-2,10);return;}EditText name=h.edit("Your name",friendPrefs.getString("name",""));name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});add(intro,name,54,8);note(intro,"Towns uses independent Taurix IT public SimpleX relays, provided as-is. No Nocturne account or server.");TextView info=action("Relay information","external-link",false,()->h.openSite("https://docs.taurix.net/hc/taurix-it/articles/1755865136-taurix-it-simple_x-chat-servers"));add(intro,info,48,8);primary(intro,action("Agree & connect","check",true,()->{String n=name.getText().toString().trim();if(n.isEmpty()){h.toast("Enter your name");return;}connect(n,true);}));add(townList,intro,-2,10);return;}add(townList,nearbyActions(),-2,10);LinearLayout panel=sectionCard();add(panel,heading("Your towns",20),-2,3);add(panel,label(status(),12,MainActivity.MUTED),-2,8);if(status().toLowerCase(Locale.ROOT).contains("error")||status().toLowerCase(Locale.ROOT).contains("offline")||status().toLowerCase(Locale.ROOT).contains("stopped")){add(panel,action("Reconnect","rotate-cw",false,()->{remote.refreshAsync().whenComplete((v,e)->h.runOnUiThread(()->{if(e!=null)h.toast("Connection not ready. Try again shortly.");refreshList();}));}),48,7);}pair(panel,shortAction("Create","Create town","plus",true,this::createTown),action("Join town","users",false,()->joinTown("")));add(townList,panel,-2,12);List<TownSummary> groups=remote.listTowns();if(waitingJoinCount>=0&&groups.size()>waitingJoinCount){waitingJoinCount=-1;h.toast("Town joined");}if(waitingJoinCount>=0){LinearLayout waiting=sectionCard();add(waiting,label("Invitation accepted",14,MainActivity.GOLD),-2,4);note(waiting,"Waiting for the town membership to synchronize. You can leave this screen.");add(townList,waiting,-2,8);}if(groups.isEmpty()){LinearLayout empty=sectionCard();TextView n=label("No towns yet",16,MainActivity.TEXT);n.setGravity(Gravity.CENTER);add(empty,n,35,0);add(townList,empty,-2,12);}else for(TownSummary item:groups)add(townList,townCard(remote,item),78,7);}
    private TextView avatar(String name,UUID id,int size){String text=name==null||name.trim().isEmpty()?"?":name.trim();int cp=text.codePointAt(0);String initial=new String(Character.toChars(cp)).toUpperCase(Locale.ROOT);int[] dark={0xff473345,0xff264b48,0xff483c28,0xff3c3956,0xff573541};int[] light={0xffead7e4,0xffcfe8e1,0xffeee2c8,0xffdedcf0,0xffefd6da};int idx=Math.floorMod(id==null?text.hashCode():id.hashCode(),dark.length);TextView circle=heading(initial,Math.max(16,size/2));circle.setTextColor("light".equals(h.data.theme)?0xff3b2f3c:0xfff4e4cf);circle.setGravity(Gravity.CENTER);circle.setBackground(h.bg("light".equals(h.data.theme)?light[idx]:dark[idx],MainActivity.LINE,99));circle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return circle;}
    private LinearLayout townCard(TownClient c,TownSummary summary){TownView view=c.snapshot(summary.townId());List<TownClient.ChatLine> history=c.chatHistory(summary.townId());int unread=chatStore.unread(summary.townId(),history);List<TownClient.GameSummary> games=Collections.emptyList();LinearLayout row=h.row();row.setPadding(h.dp(10),h.dp(8),h.dp(10),h.dp(8));row.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,14));row.addView(avatar(summary.name(),summary.townId(),52),h.lp(52,52));LinearLayout words=col();TextView name=heading(summary.name(),17);h.fitLine(name,12,17);add(words,name,25,2);String preview=view.members().size()+" member"+(view.members().size()==1?"":"s")+(games.isEmpty()?"":" · "+games.size()+" live");if(!history.isEmpty()){TownClient.ChatLine last=history.get(history.size()-1);preview=(last.mine()?"You":last.author())+": "+last.text().replaceAll("[\\n\\r]+"," ");}TextView sub=label(preview,12,MainActivity.MUTED);h.fitLine(sub,10,12);add(words,sub,21,0);LinearLayout.LayoutParams w=new LinearLayout.LayoutParams(0,-2,1);w.leftMargin=h.dp(10);row.addView(words,w);if(unread>0){TextView badge=label(unread>99?"99+":String.valueOf(unread),12,MainActivity.ON_ACCENT);badge.setGravity(Gravity.CENTER);badge.setTypeface(Typeface.DEFAULT_BOLD);badge.setBackground(h.bg(MainActivity.GOLD,0,99));LinearLayout.LayoutParams bp=h.lp(38,32);bp.leftMargin=h.dp(5);row.addView(badge,bp);}else row.addView(image("chevron-right",MainActivity.GOLD,19),h.lp(25,36));row.setContentDescription("Open "+summary.name()+(unread>0?", "+unread+" unread messages":""));row.setFocusable(true);row.setOnClickListener(v->safely(()->{client=c;townId=summary.townId();selectedGame=null;showChat();}));h.pressFeedback(row);return row;}
    private void createTown(){h.openBottom("Create town",270,l->{EditText name=h.edit("Town name","");name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});add(l,name,54,12);primary(l,action("Create town","plus",true,()->{String val=name.getText().toString().trim();if(val.isEmpty()){h.toast("Enter a town name");return;}if(commandPending)return;commandPending=true;complete(remote.createTownAsync(val),created->{commandPending=false;h.closeSheet();client=remote;townId=created.townId();selectedGame=null;refreshList();showChat();},()->commandPending=false);}));});}
    private List<ArchiveView> socialArchiveHistory(UUID social){
        LinkedHashMap<UUID,ArchiveView> result=new LinkedHashMap<>();if(social!=null&&remote!=null)try{for(ArchiveView a:remote.gameHistory(social))result.put(a.gameId(),a);}catch(RuntimeException ignored){}
        if(completedGames!=null)try{for(ArchiveView a:completedGames.archives(social))result.putIfAbsent(a.gameId(),a);}catch(RuntimeException ignored){}
        return new ArrayList<>(result.values());
    }
    @Override protected boolean saveNearbyArchives(TownClient sender,UUID localTown){
        if(sender==null||localTown==null)return true;
        try{List<ArchiveView> archives=sender.gameHistory(localTown);if(archives.isEmpty())return true;if(completedGames==null)return false;for(ArchiveView archive:archives)completedGames.save(nearbySocialTown,archive,nearbyHost&&nearbySocialTown!=null);flushCompletedGames();return true;}catch(Exception unavailable){return false;}
    }
    private void flushCompletedGames(){
        if(LOCAL_ONLY||completedGames==null||remote==null)return;
        for(CompletedGameStore.Saved saved:completedGames.all()){
            if(!saved.publicationPending()||saved.socialTown()==null||SystemClock.elapsedRealtime()<archiveRetryAt.getOrDefault(saved.archive().gameId(),0L)||!archiveQueueing.add(saved.archive().gameId()))continue;
            RemoteTownClient sender=remote;UUID game=saved.archive().gameId(),social=saved.socialTown();
            sender.queueCompletedArchive(social,saved.archive()).whenComplete((v,error)->h.runOnUiThread(()->{
                archiveQueueing.remove(game);if(h.isDestroyed()||completedGames==null)return;
                if(error==null){archiveRetryAt.remove(game);try{completedGames.markQueued(game,social);}catch(IOException ignored){}}else archiveRetryAt.put(game,SystemClock.elapsedRealtime()+15000);
                if(remote==sender&&client==remote&&Objects.equals(townId,social)){pinSignature="";chatSignature="";refreshChat(false);}
            }));
        }
    }
    @Override protected boolean hasCompletedGames(){return completedGames!=null&&!completedGames.all().isEmpty();}
    @Override protected void showLocalHistory(){
        h.openBottom("Completed nearby games",660,l->{LinearLayout content=col();if(completedGames==null||completedGames.all().isEmpty())note(content,"No completed nearby games saved on this phone.");else{List<CompletedGameStore.Saved> all=completedGames.all();for(int i=all.size()-1;i>=0;i--)add(content,archiveCard(all.get(i).archive()),-2,8);}scroll(l,content);});
    }
    private void joinTown(String prefill){
        if(remote==null){pendingInvite=prefill;refreshList();return;}
        RemoteTownClient captured=remote;
        h.openBottom("Join a town",460,l->{
            LinearLayout content=col();scroll(l,content);
            EditText invite=h.edit("Paste invitation link",prefill);invite.setSingleLine(false);add(content,invite,88,10);
            LinearLayout feedback=col();
            Consumer<String> submit=raw->{
                if(!l.isAttachedToWindow()||captured!=remote||commandPending)return;
                String link=extractInvite(raw);if(link.isEmpty()){h.toast("Paste or scan a private Town invitation");return;}
                invite.setText(link);commandPending=true;int before=captured.listTowns().size();feedback.removeAllViews();
                note(feedback,"Checking the invitation and messaging relay…");
                captured.joinInviteAsync(link).whenComplete((ignored,error)->h.runOnUiThread(()->{
                    commandPending=false;if(h.isFinishing()||h.isDestroyed()||captured!=remote||!l.isAttachedToWindow())return;
                    if(error==null){waitingJoinCount=before;h.closeSheet();refreshList();return;}
                    String detail="";try{detail=captured.diagnostics();}catch(RuntimeException ignoredError){}if(detail==null)detail="";
                    feedback.removeAllViews();note(feedback,detail.contains("Action stage: relay-ready-retry")||detail.contains("Action category: retry_prepared")?"The invitation’s relay passed the connection check. Tap Join town again or scan again.":"Could not join yet. No successful invitation route was confirmed. Check with your friend and try again.");
                    String diagnostic=platformDiagnostics()+"\nAction: Join invitation\nFailure type: "+safeFailureClass(error)+(detail==null||detail.isEmpty()?"":"\n"+detail);
                    primary(feedback,action("Copy diagnostics","copy",false,()->copyActionDiagnostics(diagnostic)));
                }));
            };
            primary(content,action("Scan invitation QR","scan-qr",true,()->scanInvite(l,submit)));
            add(content,new View(h),7,0);
            primary(content,action("Join town","users",false,()->submit.accept(invite.getText().toString())));
            note(content,"Scan a friend's private invitation or paste the link.");
            add(content,feedback,-2,0);
        });
    }
    private String extractInvite(String raw){return com.nocturne.towns.transport.SimplexTransport.extractInvite(raw);}
    void receiveInvite(android.content.Intent intent){if(LOCAL_ONLY||intent==null)return;String text=android.content.Intent.ACTION_SEND.equals(intent.getAction())?intent.getStringExtra(android.content.Intent.EXTRA_TEXT):intent.getDataString();String invite=extractInvite(text);if(invite.isEmpty())return;h.setIntent(new android.content.Intent(h,MainActivity.class).setAction(android.content.Intent.ACTION_MAIN));h.currentHomeTab=TAB;route=0;pendingInvite=invite;h.showHome();if(remote!=null){pendingInvite="";joinTown(invite);}}
    private boolean inviteInFlight;
    private boolean inviteSurfaceCurrent(View content,TownClient captured,UUID target){
        return !h.isFinishing()&&!h.isDestroyed()&&content.isAttachedToWindow()&&h.currentHomeTab==TAB&&client==captured&&Objects.equals(townId,target);
    }
    private void copyActionDiagnostics(String diagnostic){
        android.content.ClipboardManager cb=(android.content.ClipboardManager)h.getSystemService(Context.CLIPBOARD_SERVICE);
        cb.setPrimaryClip(android.content.ClipData.newPlainText("Nocturne action diagnostic",diagnostic));h.toast("Diagnostics copied");
    }
    private Throwable actionCause(Throwable error){
        while(error!=null&&(error instanceof java.util.concurrent.CompletionException||error instanceof java.util.concurrent.ExecutionException)&&error.getCause()!=null)error=error.getCause();return error;
    }
    private String inviteFailureMessage(Throwable error,String detail){
        Throwable c=actionCause(error);if(c instanceof Failure f&&f.code()==Code.NOT_AUTHORIZED)return "Only this Town’s owner can create an invitation.";
        if(detail.contains("Action stage: relay-ready-retry")||detail.contains("Action category: retry_prepared"))return "A relay passed the connection check. Tap Retry invitation to create a new one-time invitation. Nothing has been shared.";
        if(c instanceof java.util.concurrent.TimeoutException||detail.contains("Action category: timeout"))return "The messaging relay did not answer in time. Your Town is saved locally, but no invitation route has been confirmed. Retry later; an unused invitation may expire on its own.";
        if(detail.contains("Action stage: limit"))return "There are already too many unused invitations. Wait for them to expire or ask a friend to use an existing one.";
        if(detail.contains("Action stage: persist")||detail.contains("Action category: storage_io"))return "The private invitation could not be saved safely. Try again; nothing has been shared.";
        if(detail.contains("Action stage: schema")||detail.contains("Action stage: relay-link"))return "The messaging engine returned an invitation this app could not verify. Nothing has been shared. Copy the diagnostic.";
        return "No invitation route has been confirmed with the private messaging relay. Your Town is saved locally. Retry or copy the diagnostic if it keeps failing.";
    }
    private void inviteFailure(LinearLayout content,TownClient captured,UUID target,Throwable error){
        if(!inviteSurfaceCurrent(content,captured,target))return;
        String detail="";if(captured instanceof RemoteTownClient r){try{detail=r.diagnostics();}catch(RuntimeException ignored){}}if(detail==null)detail="";
        content.removeAllViews();add(content,heading("Invitation not ready",20),-2,8);note(content,inviteFailureMessage(error,detail));
        if(detail!=null)for(String line:detail.split("\\r?\\n")){if(line.startsWith("Action code: ")){String code=line.substring(13).trim();if(code.matches("[A-Za-z0-9_.-]{1,80}")&&!code.equals("none")){add(content,label("Code: "+code,12,MainActivity.MUTED),-2,7);break;}}}
        final String diagnostic=platformDiagnostics()+"\nAction: Create invitation\nFailure type: "+safeFailureClass(error)+(detail==null||detail.isEmpty()?"":"\n"+detail);
        primary(content,action("Retry invitation","rotate-cw",true,()->requestInvite(content,captured,target)));add(content,new View(h),7,0);
        primary(content,action("Copy diagnostics","copy",false,()->copyActionDiagnostics(diagnostic)));
        note(content,"No invitation has been shared. Retry creates a new one-time invitation.");
    }
    private void inviteReady(LinearLayout content,String link){
        content.removeAllViews();String shareLink=new android.net.Uri.Builder().scheme("nocturne").authority("join").appendQueryParameter("invite",link).build().toString();
        try{ImageView qr=ThemedQr.image(h,shareLink,512,"Private Town invitation QR code");add(content,qr,260,10);}catch(Exception ignored){note(content,"QR could not be rendered. You can still share or copy the invitation.");}note(content,"One friend per invitation · expires in 1 hour. Tap QR to switch contrast. Let your friend scan this QR in Towns → Join town, or share the private link.");primary(content,action("Share invite","share-2",true,()->{android.content.Intent send=new android.content.Intent(android.content.Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(android.content.Intent.EXTRA_TEXT,"Join my Nocturne town:\n"+shareLink);h.startActivity(android.content.Intent.createChooser(send,"Share Town invitation"));}));add(content,new View(h),7,0);primary(content,action("Copy invite","copy",false,()->{android.content.ClipboardManager cb=(android.content.ClipboardManager)h.getSystemService(Context.CLIPBOARD_SERVICE);android.content.ClipData clip=android.content.ClipData.newPlainText("Private Town invitation",shareLink);if(Build.VERSION.SDK_INT>=33){android.os.PersistableBundle flags=new android.os.PersistableBundle();flags.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(flags);}cb.setPrimaryClip(clip);h.toast("Invitation copied");}));
    }
    private void requestInvite(LinearLayout content,TownClient captured,UUID target){
        if(!inviteSurfaceCurrent(content,captured,target)||inviteInFlight||commandPending)return;
        if(!captured.canInvite(target)){inviteFailure(content,captured,target,new Failure(Code.NOT_AUTHORIZED));return;}
        inviteInFlight=true;commandPending=true;content.removeAllViews();
        TextView heading=heading("Creating private invitation…",19);heading.setGravity(Gravity.CENTER);add(content,heading,-2,12);
        ProgressBar wait=new ProgressBar(h);LinearLayout.LayoutParams spin=h.lp(38,38);spin.gravity=Gravity.CENTER_HORIZONTAL;content.addView(wait,spin);note(content,"Waiting for the messaging relay. Each invitation is valid for one friend.");
        try{captured.inviteAsync(target).whenComplete((link,error)->h.runOnUiThread(()->{
            inviteInFlight=false;commandPending=false;if(!inviteSurfaceCurrent(content,captured,target))return;
            if(error!=null){inviteFailure(content,captured,target,error);return;}
            if(link==null||extractInvite(link).isEmpty()){inviteFailure(content,captured,target,new IllegalStateException("Invalid invitation response"));return;}
            inviteReady(content,link);
        }));}catch(RuntimeException error){inviteInFlight=false;commandPending=false;inviteFailure(content,captured,target,error);}
    }
    private void inviteFriends(){
        if(client==null||townId==null||commandPending||inviteInFlight)return;TownClient captured=client;UUID target=townId;
        h.openBottom("Invite friends · QR",620,l->{LinearLayout content=col();scroll(l,content);content.post(()->requestInvite(content,captured,target));});
    }
    private void showChat(){
        route=1;TownView view=town();LinearLayout p=page();chatPage=p;chatSignature="";pinSignature="";
        LinearLayout bar=h.row();bar.setGravity(Gravity.CENTER_VERTICAL);bar.addView(h.vectorButton("chevron-left","Back to towns",this::goBack),h.lp(48,48));LinearLayout titles=col();chatTitle=heading(view.name(),20);h.fitLine(chatTitle,12,20);add(titles,chatTitle,27,0);chatSub=label("",11,MainActivity.MUTED);h.fitLine(chatSub,10,11);add(titles,chatSub,20,0);LinearLayout.LayoutParams titleSize=new LinearLayout.LayoutParams(0,-2,1);titleSize.setMargins(h.dp(8),0,h.dp(5),0);bar.addView(titles,titleSize);bar.addView(h.vectorButton("users","Town members",this::members),h.lp(48,48));add(p,bar,56,6);
        pinnedArea=col();add(p,pinnedArea,-2,6);
        chatViewport=new FrameLayout(h);chatMessages=col();chatMessages.setPadding(h.dp(3),h.dp(6),h.dp(3),h.dp(8));chatScroll=h.scroll(chatMessages);chatScroll.setFillViewport(false);chatViewport.addView(chatScroll,new FrameLayout.LayoutParams(-1,-1));newMessagesButton=action("New messages ↓",null,true,()->scrollChatBottom(true));newMessagesButton.setTextSize(12);newMessagesButton.setVisibility(View.GONE);FrameLayout.LayoutParams jump=new FrameLayout.LayoutParams(h.dp(154),Math.max(h.dp(48),h.touchSize()),Gravity.END|Gravity.BOTTOM);jump.setMargins(0,0,h.dp(8),h.dp(10));chatViewport.addView(newMessagesButton,jump);p.addView(chatViewport,new LinearLayout.LayoutParams(-1,0,1));
        chatScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(restoringScroll||!visibleChat())return;if(atBottom())markChatSeen();updateUnreadButton();});
        LinearLayout composer=h.row();composer.setGravity(Gravity.BOTTOM);composer.setPadding(0,h.dp(6),0,0);final UUID draftTown=townId;EditText message=h.edit("Message",chatStore.draft(draftTown));chatInput=message;message.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});message.setSingleLine(false);message.setMinLines(1);message.setMaxLines(4);message.setGravity(Gravity.TOP|Gravity.START);message.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);message.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);message.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEND){sendMessage(message,draftTown);return true;}return false;});h.watch(message,text->chatStore.draft(draftTown,text));LinearLayout.LayoutParams inputSize=new LinearLayout.LayoutParams(0,-2,1);inputSize.bottomMargin=h.dp(1);composer.addView(message,inputSize);TextView send=h.vectorButton("arrow-right","Send message",()->sendMessage(message,draftTown));send.setBackground(h.tactileButton());IconGlyph.apply(send,"arrow-right",MainActivity.ON_ACCENT,20,false);LinearLayout.LayoutParams sendSize=h.lp(48,48);sendSize.leftMargin=h.dp(7);sendSize.bottomMargin=h.dp(1);composer.addView(send,sendSize);add(p,composer,-2,0);if(!chatStore.encryptedPersistenceAvailable()){TextView notice=label("Drafts are kept in memory on this device.",10,MainActivity.MUTED);notice.setGravity(Gravity.CENTER);add(p,notice,20,0);}push(p);refreshChat(!chatAnchors.containsKey(draftTown));
    }
    private boolean visibleChat(){return foreground&&route==1&&"home".equals(h.screen)&&h.currentHomeTab==TAB&&chatPage==pages.peekLast();}
    private boolean atBottom(){return chatScroll==null||chatMessages==null||chatMessages.getHeight()-chatScroll.getHeight()-chatScroll.getScrollY()<=h.dp(56);}
    private ChatAnchor captureChatAnchor(){if(chatScroll==null||chatMessages==null)return new ChatAnchor("",0,true);int y=chatScroll.getScrollY();for(int i=0;i<chatMessages.getChildCount();i++){View child=chatMessages.getChildAt(i);if(child.getBottom()>y&&child.getTag() instanceof String tag)return new ChatAnchor(tag,child.getTop()-y,atBottom());}return new ChatAnchor("",-y,atBottom());}
    private void rememberChatAnchor(){if(client==remote&&chatPage!=null&&townId!=null&&chatScroll!=null)chatAnchors.put(townId,captureChatAnchor());}
    private void restoreChatAnchor(ChatAnchor anchor,boolean forceBottom){final ScrollView sc=chatScroll;final LinearLayout messages=chatMessages;final UUID captured=townId;if(sc==null||messages==null)return;restoringScroll=true;sc.post(()->{if(sc!=chatScroll||!Objects.equals(captured,townId)){restoringScroll=false;return;}int y=Math.max(0,-anchor.offset());if(forceBottom||(anchor.bottom()&&visibleChat()))y=Math.max(0,messages.getHeight()-sc.getHeight());else if(!anchor.tag().isEmpty())for(int i=0;i<messages.getChildCount();i++){View child=messages.getChildAt(i);if(anchor.tag().equals(child.getTag())){y=child.getTop()-anchor.offset();break;}}sc.scrollTo(0,Math.max(0,y));restoringScroll=false;if(visibleChat()&&atBottom())markChatSeen();updateUnreadButton();});}
    private void scrollChatBottom(boolean user){if(chatScroll==null||chatMessages==null)return;if(user&&!h.data.reduceMotion)chatScroll.smoothScrollTo(0,Math.max(0,chatMessages.getHeight()-chatScroll.getHeight()));else chatScroll.scrollTo(0,Math.max(0,chatMessages.getHeight()-chatScroll.getHeight()));if(user){chatScroll.postDelayed(()->{if(visibleChat()&&atBottom())markChatSeen();updateUnreadButton();},h.data.reduceMotion?0:220);}}
    private void markChatSeen(){if(client!=null&&townId!=null&&visibleChat())chatStore.markSeen(townId,client.chatHistory(townId));}
    private void updateUnreadButton(){if(newMessagesButton==null||client==null||townId==null)return;int unread=chatStore.unread(townId,client.chatHistory(townId));boolean show=visibleChat()&&!atBottom()&&unread>0;newMessagesButton.setText(unread==1?"1 new message ↓":unread+" new messages ↓");newMessagesButton.setContentDescription(unread+" new messages, scroll to latest");newMessagesButton.setVisibility(show?View.VISIBLE:View.GONE);}
    private void sendMessage(EditText input,UUID requestTown){String msg=input.getText().toString().trim();if(msg.isEmpty()||client==null||!requestTown.equals(townId))return;try{TownClient sender=client;TownChatStore.Outgoing row=chatStore.begin(requestTown,msg,chatStore.maxItem(sender.chatHistory(requestTown)));input.setText("");chatStore.draft(requestTown,"");refreshChat(true);dispatchChat(sender,requestTown,row);}catch(Exception e){h.toast("Message could not be queued. Your draft is retained.");}}
    private boolean definiteSendFailure(Throwable error){Throwable cause=error;while(cause instanceof java.util.concurrent.CompletionException&&cause.getCause()!=null)cause=cause.getCause();return cause instanceof Failure f&&(f.code()==Code.INVALID_INPUT||f.code()==Code.NOT_AUTHORIZED||f.code()==Code.NOT_AUTHENTICATED);}
    private void dispatchChat(TownClient sender,UUID target,TownChatStore.Outgoing row){sender.sendChatTrackedAsync(target,row.text()).whenComplete((item,error)->h.runOnUiThread(()->{if(error!=null){boolean definite=definiteSendFailure(error);if(definite&&chatStore.draft(target).isEmpty()){chatStore.draft(target,row.text());chatStore.remove(target,row.localId());if(!h.isDestroyed()&&Objects.equals(townId,target)&&chatInput!=null&&chatInput.getText().length()==0){chatInput.setText(row.text());chatInput.setSelection(chatInput.length());h.toast("Message not sent. Draft restored.");}}else chatStore.update(target,row.localId(),definite?TownChatStore.SendState.FAILED:TownChatStore.SendState.UNCERTAIN,0);}else{long accepted=item==null?0:item;chatStore.update(target,row.localId(),TownChatStore.SendState.ACCEPTED,accepted);if(accepted<=0)try{List<TownClient.ChatLine> known=sender.chatHistory(target);List<TownClient.ChatLine> matching=known.stream().filter(line->line.mine()&&line.itemId()>row.baseline()&&line.text().equals(row.text())).collect(java.util.stream.Collectors.toList());if(matching.size()==1)chatStore.update(target,row.localId(),TownChatStore.SendState.ACCEPTED,matching.get(0).itemId());}catch(RuntimeException ignored){}}if(!h.isDestroyed()&&Objects.equals(townId,target)&&chatPage!=null)refreshChat(false);}));}
    private void retryChat(UUID target,TownChatStore.Outgoing old){Runnable retry=()->{if(!Objects.equals(townId,target)||client==null)return;TownClient sender=client;try{List<TownClient.ChatLine> history=sender.chatHistory(target);if(old.state()==TownChatStore.SendState.UNCERTAIN&&history.stream().anyMatch(line->line.mine()&&line.itemId()>old.baseline()&&line.text().equals(old.text()))){chatStore.remove(target,old.localId());refreshChat(false);h.toast("Message already appears in chat");return;}TownChatStore.Outgoing row=chatStore.begin(target,old.text(),chatStore.maxItem(history));chatStore.remove(target,old.localId());refreshChat(true);dispatchChat(sender,target,row);}catch(Exception e){h.toast("Retry unavailable. Message retained.");}};if(old.state()==TownChatStore.SendState.FAILED)retry.run();else h.confirm("Try sending this message again? The previous send could not be confirmed. Check the chat to avoid a duplicate.",retry);}
    private void members(){TownView t=town();UUID target=townId;h.openBottom("Town members",660,l->{LinearLayout body=col();add(body,label(t.name()+" · "+t.members().size()+" member"+(t.members().size()==1?"":"s"),13,MainActivity.MUTED),-2,10);for(MemberView m:t.members()){LinearLayout row=h.row();row.setPadding(h.dp(7),h.dp(5),h.dp(7),h.dp(5));row.setBackground(h.bg(MainActivity.SURFACE,0,12));row.addView(avatar(m.displayName(),m.peerId(),42),h.lp(42,42));LinearLayout words=col();TextView name=label(m.displayName()+(m.peerId().equals(me())?" (you)":""),15,MainActivity.TEXT);h.fitLine(name,11,15);add(words,name,25,0);if(m.owner())add(words,label("Town owner",11,MainActivity.GOLD),18,0);LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=h.dp(10);row.addView(words,wp);add(body,row,58,5);}scroll(l,body);if(client.canInvite(target))primary(l,action("Invite friends","users",true,this::inviteFriends));});}
    private String memberName(TownView town,UUID peer){for(MemberView m:town.members())if(m.peerId().equals(peer))return m.displayName();return "Former member";}
    private List<EventFrame> events(){ArrayList<EventFrame> result=new ArrayList<>();long cursor=0;for(int i=0;i<20;i++){CatchUp page=client.catchUp(townId,cursor,256);result.addAll(page.events());if(page.nextCursor()<=cursor||page.nextCursor()>=page.headSequence())break;cursor=page.nextCursor();}return result;}
    @Override protected void refreshChat(boolean bottom){
        if(chatMessages==null||chatPage==null||townId==null||client==null||client==nearby)return;TownView t=town();chatTitle.setText(t.name());String summary=t.members().size()+" member"+(t.members().size()==1?"":"s");chatSub.setText(summary);refreshPinned(t);
        List<TownClient.ChatLine> history=client.chatHistory(townId);List<TownChatStore.Outgoing> pending=chatStore.reconcile(townId,history);List<ArchiveView> archives=socialArchiveHistory(townId);String signature=townId+":"+history.hashCode()+":"+pending.hashCode()+":"+archives.hashCode();if(signature.equals(chatSignature)){if(bottom)scrollChatBottom(false);updateUnreadButton();return;}ChatAnchor anchor=chatMessages.getChildCount()==0?chatAnchors.getOrDefault(townId,new ChatAnchor("",0,true)):captureChatAnchor();chatSignature=signature;restoringScroll=true;chatMessages.removeAllViews();String day="";String priorAuthor="";boolean priorMine=false;long priorTime=0;for(TownClient.ChatLine line:history){String nextDay=dayKey(line.timestampMillis());if(!nextDay.equals(day)&&!nextDay.isEmpty()){day=nextDay;systemMessage(dayLabel(line.timestampMillis()));priorAuthor="";}boolean continuation=priorAuthor.equals(line.author())&&priorMine==line.mine()&&line.timestampMillis()>0&&priorTime>0&&line.timestampMillis()-priorTime>=0&&line.timestampMillis()-priorTime<120000;chatBubble("message:"+line.itemId(),line.author(),line.text(),line.mine(),line.timestampMillis(),line.deliveryState(),!continuation,null);priorAuthor=line.author();priorMine=line.mine();priorTime=line.timestampMillis();}
        for(TownChatStore.Outgoing row:pending)chatBubble("pending:"+row.localId(),"You",row.text(),true,row.created(),row.state()==TownChatStore.SendState.SENDING?"sending":row.state()==TownChatStore.SendState.ACCEPTED?"accepted":row.state()==TownChatStore.SendState.FAILED?"failed":"unconfirmed",false,row);
        if(!archives.isEmpty()){ArchiveView newest=archives.get(archives.size()-1);LinearLayout past=archiveCard(newest);past.setTag("archive:"+newest.gameId());add(chatMessages,past,-2,7);}
        if(chatMessages.getChildCount()==0){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.addView(image("users",MainActivity.MUTED,28),h.lp(48,48));TextView text=label("No messages yet",14,MainActivity.MUTED);text.setGravity(Gravity.CENTER);add(empty,text,28,0);add(chatMessages,empty,100,4);}restoreChatAnchor(anchor,bottom);
    }
    private String dayKey(long millis){if(millis<=0)return "";return java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();}
    private String dayLabel(long millis){if(millis<=0)return "";java.time.LocalDate date=java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),today=java.time.LocalDate.now();if(date.equals(today))return "Today";if(date.equals(today.minusDays(1)))return "Yesterday";return java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(date);}
    private String messageTime(long millis){if(millis<=0)return "";return java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date(millis));}
    private void systemMessage(String text){TextView v=tinyBadge(text,MainActivity.MUTED);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.gravity=Gravity.CENTER_HORIZONTAL;p.topMargin=h.dp(5);p.bottomMargin=h.dp(7);chatMessages.addView(v,p);}
    private String deliveryLabel(String state){if(state==null)return "";switch(state.toLowerCase(Locale.ROOT)){case "sending":return "Sending";case "pending":case "queued":return "Queued";case "accepted":case "sent":return "Sent";case "delivered":return "Delivered";case "read":return "Read";case "failed":case "error":return "Failed";case "unconfirmed":return "Not confirmed";default:return "";}}
    private void chatBubble(String tag,String authorName,String text,boolean own,long time,String delivery,boolean showAuthor,TownChatStore.Outgoing pending){LinearLayout bubble=col();int max=Math.max(h.dp(145),(int)(h.getResources().getDisplayMetrics().widthPixels*.77f));bubble.setPadding(h.dp(11),h.dp(7),h.dp(11),h.dp(5));bubble.setBackground(h.bg(own?MainActivity.RAISED:MainActivity.SURFACE,MainActivity.LINE,12));if(!own&&showAuthor){TextView author=label(authorName,11,MainActivity.GOLD);author.setMaxWidth(max-h.dp(22));author.setSingleLine(true);author.setEllipsize(android.text.TextUtils.TruncateAt.END);author.setTypeface(Typeface.DEFAULT_BOLD);add(bubble,author,-2,3);}TextView msg=label(text,15,MainActivity.TEXT);msg.setMaxWidth(max-h.dp(22));msg.setTextIsSelectable(true);add(bubble,msg,-2,2);String stamp=messageTime(time),state=own?deliveryLabel(delivery):"";if(!stamp.isEmpty()||!state.isEmpty()){TextView meta=label(stamp+(stamp.isEmpty()||state.isEmpty()?"":" · ")+state,10,(state.equals("Not confirmed")||state.equals("Failed"))?MainActivity.RED:MainActivity.MUTED);meta.setGravity(Gravity.END);meta.setMaxWidth(max-h.dp(22));add(bubble,meta,-2,0);}if(pending!=null&&(pending.state()==TownChatStore.SendState.UNCERTAIN||pending.state()==TownChatStore.SendState.FAILED)){UUID target=townId;TextView retry=action("Retry","rotate-cw",false,()->retryChat(target,pending));retry.setMinWidth(h.dp(88));add(bubble,retry,48,0);}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.gravity=own?Gravity.RIGHT:Gravity.LEFT;p.bottomMargin=h.dp(showAuthor?7:3);bubble.setTag(tag);chatMessages.addView(bubble,p);}
    private String stageLabel(Stage stage){switch(stage){case JOINING:return "Joining";case LOCKED:return "Preparing bag";case DRAWING:return "Drawing tokens";default:return "In play";}}
    private void refreshPinned(TownView town){
        if(client!=remote||remote==null)return;List<ArchiveView> archives=socialArchiveHistory(townId);boolean invite=client.canInvite(townId);String signature=townId+":"+archives.hashCode()+":"+invite+":"+(nearby!=null)+":"+Objects.equals(nearbySocialTown,townId)+":"+nearbyStarting;if(signature.equals(pinSignature))return;pinSignature=signature;pinnedArea.removeAllViews();
        LinearLayout card=sectionCard();UUID social=townId;add(card,heading("Play nearby",16),-2,5);note(card,"Play in the same room. The Town chat stays available afterwards.");
        if(nearby!=null&&Objects.equals(nearbySocialTown,social))primary(card,action("Return to town","book-open",true,this::resumeNearby));
        else pair(card,shortAction("Start","Start nearby game","plus",true,()->beginNearby(true,social)),shortAction("Join game","Join nearby game","scan-qr",false,()->beginNearby(false,social)));
        if(completedGames!=null&&(!completedGames.pending(social).isEmpty()||remote.pendingCompletedArchives(social)>0))note(card,"Completed game saved. Sharing to Town when messaging is available.");
        LinearLayout tools=h.row();if(invite){TextView add=shortAction("Invite QR","Invite friends · QR","scan-qr",false,this::inviteFriends);tools.addView(add,new LinearLayout.LayoutParams(0,h.dp(48),1));}if(!archives.isEmpty()){TextView history=shortAction("History · "+archives.size(),"Game history","book-open",false,this::showGameHistory);LinearLayout.LayoutParams pos=new LinearLayout.LayoutParams(0,h.dp(48),1);if(invite)pos.leftMargin=h.dp(7);tools.addView(history,pos);}if(tools.getChildCount()>0){add(card,new View(h),7,0);add(card,tools,48,0);}add(pinnedArea,card,-2,0);
    }
    private void showGameHistory(){UUID target=townId;h.openBottom("Game history",640,l->{LinearLayout content=col();List<ArchiveView> all=socialArchiveHistory(target);if(all.isEmpty())note(content,"No completed games yet");for(int i=all.size()-1;i>=0;i--)add(content,archiveCard(all.get(i)),-2,8);scroll(l,content);});}
    @Override protected LinearLayout archiveCard(ArchiveView a){
        LinearLayout c=sectionCard();add(c,heading(a.winner()==Winner.GOOD?"Good wins":a.winner()==Winner.EVIL?"Evil wins":"Game ended",17),-2,4);add(c,label(a.title()+" · "+a.playerCount()+" players · "+a.finalCycle()+" night"+(a.finalCycle()==1?"":"s"),12,MainActivity.MUTED),-2,4);add(c,label(a.publishedGrim().isPresent()?"Grimoire revealed":"Grimoire kept private",12,MainActivity.GOLD),-2,3);c.setFocusable(true);c.setContentDescription("Archived game "+a.title());c.setOnClickListener(v->showArchive(a));h.pressFeedback(c);return c;
    }
    private void showArchive(ArchiveView a){
        h.openBottom(a.title(),650,l->{LinearLayout b=col();add(b,heading(a.winner()==Winner.GOOD?"Good wins":a.winner()==Winner.EVIL?"Evil wins":"Game ended",20),-2,8);add(b,label(a.playerCount()+" players · "+a.finalCycle()+" night"+(a.finalCycle()==1?"":"s"),13,MainActivity.MUTED),-2,8);
            if(a.publishedGrim().isPresent()){Map<UUID,PublishedRole> rows=new HashMap<>();for(PublishedRole r:a.publishedGrim().get())rows.put(r.peerId(),r);for(SeatView s:a.seats()){PublishedRole r=rows.get(s.peerId());if(r!=null){LinearLayout row=h.row();row.addView(roleArt(r.roleId(),r.roleLabel(),r.team(),52),h.lp(52,52));LinearLayout t=col();add(t,label(s.displayName(),15,MainActivity.TEXT),26,0);add(t,label(r.roleLabel(),12,MainActivity.GOLD),23,0);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));add(b,row,56,4);}}}
            else note(b,"The Storyteller kept the Grimoire private.");scroll(l,b);if(LOCAL_ONLY){primary(l,action("Share results","share-2",false,()->shareArchive(a)));add(l,new View(h),7,0);}primary(l,action("Done","check",true,h::dismissUserSheet));});
    }
    // Share only the authorized finished public archive, never the Storyteller's private saved Grim.
    private void shareArchive(ArchiveView archive){
        StringBuilder copy=new StringBuilder(archive.title()).append("\n").append(archive.winner()==Winner.GOOD?"Good wins":archive.winner()==Winner.EVIL?"Evil wins":"Game ended").append(" · ").append(archive.playerCount()).append(" players · ").append(archive.finalCycle()).append(" nights");
        if(archive.publishedGrim().isPresent()){Map<UUID,PublishedRole> roles=new HashMap<>();for(PublishedRole role:archive.publishedGrim().get())roles.put(role.peerId(),role);for(SeatView seat:archive.seats()){PublishedRole role=roles.get(seat.peerId());if(role!=null)copy.append("\n").append(seat.displayName()).append(" — ").append(role.roleLabel());}}
        else copy.append("\nGrimoire kept private");
        android.content.Intent share=new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,copy.toString());h.startActivity(android.content.Intent.createChooser(share,"Share game results"));
    }
}
