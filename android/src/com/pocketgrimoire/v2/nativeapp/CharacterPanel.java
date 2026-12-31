package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.function.BiConsumer;

/** Shared public role reference. Only the explicit context action may change game/draft state. */
final class CharacterPanel {
 private CharacterPanel(){}
 static void show(MainActivity h,GrimoireData.Role role){show(h,role,null,null);}
 static void show(MainActivity h,GrimoireData.Role role,String actionLabel,Runnable action){show(h,role,actionLabel,action,null,null);}
 static void show(MainActivity h,GrimoireData.Role role,String actionLabel,Runnable action,Runnable changed,BiConsumer<LinearLayout,ImageView> extras){show(h,role,actionLabel,action,changed,extras,null);}
 static void show(MainActivity h,GrimoireData.Role role,String actionLabel,Runnable action,Runnable changed,BiConsumer<LinearLayout,ImageView> extras,Runnable closed){
  if(role==null)return;
  h.openBottom("Character",720,l->{
   if(closed!=null)l.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){closed.run();}});ScrollView sc=new ScrollView(h);sc.setClipToPadding(false);sc.setVerticalScrollBarEnabled(false);LinearLayout page=h.vertical();page.setPadding(h.dp(3),0,h.dp(3),h.dp(6));sc.addView(page,new ScrollView.LayoutParams(-1,-2));l.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
   render(h,role,page,changed,extras);
   attachWiki(h,page,role,actionLabel);
   attachAction(h,l,actionLabel,action,h::dismissUserSheet);
  });
 }
 static void showInWindow(MainActivity h,GrimoireData.Role role,String actionLabel,Runnable action){showInWindow(h,role,actionLabel,action,true);}
 static void showInWindow(MainActivity h,GrimoireData.Role role,String actionLabel,Runnable action,boolean wiki){if(role==null)return;ScriptTools.Window w=new ScriptTools.Window(h,"Character",true);w.scroll.setFillViewport(false);render(h,role,w.body,null,null);if(wiki)attachWiki(h,w.body,role,actionLabel);attachAction(h,w.root,actionLabel,action,w.d::dismiss);android.view.Window window=w.d.getWindow();if(window!=null){int width=AdaptiveWindow.of(h).widthDp>=600?Math.max(1,h.adaptiveDialogWidthPx()):h.getResources().getDisplayMetrics().widthPixels;int cap=window.getAttributes().height;if(cap<=0)cap=Math.min(h.dp(620),(int)(h.getResources().getDisplayMetrics().heightPixels*.76f));w.root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));int fit=Math.min(cap,Math.max(h.dp(220),w.root.getMeasuredHeight()));if(AdaptiveWindow.of(h).widthDp>=600)h.positionAdaptiveDialog(w.d,fit);else window.setLayout(-1,fit);}}
 static void renderInline(MainActivity h,GrimoireData.Role role,LinearLayout container,String actionLabel,Runnable action,Runnable changed,BiConsumer<LinearLayout,ImageView> extras){
  if(role==null)return;ScrollView sc=new ScrollView(h);sc.setClipToPadding(false);sc.setVerticalScrollBarEnabled(false);LinearLayout page=h.vertical();page.setPadding(h.dp(3),0,h.dp(3),h.dp(9));sc.addView(page,new ScrollView.LayoutParams(-1,-2));container.addView(sc,new LinearLayout.LayoutParams(-1,0,1));render(h,role,page,changed,extras,true);attachWiki(h,page,role,actionLabel,true);if(action!=null&&actionLabel!=null){LinearLayout footer=h.row();footer.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);LinearLayout buttonBox=h.vertical();int available=AdaptiveCataloguePane.width(container,h,h.dp(240));footer.addView(buttonBox,new LinearLayout.LayoutParams(Math.min(h.dp(220),Math.max(h.dp(48),available-h.dp(8))),-2));attachAction(h,buttonBox,actionLabel,action,()->{});h.add(container,footer,-1,-2,3);}
 }
 private static void attachWiki(MainActivity h,LinearLayout page,GrimoireData.Role role,String actionLabel){attachWiki(h,page,role,actionLabel,false);}
 private static void attachWiki(MainActivity h,LinearLayout page,GrimoireData.Role role,String actionLabel,boolean inline){if(!h.data.official.containsKey(role.id)||actionLabel!=null&&actionLabel.toLowerCase(Locale.ROOT).contains("wiki"))return;TextView b=h.pill("Open in Wiki",false,()->WikiUi.open(h,h.data.official.get(role.id).name));IconGlyph.apply(b,"book-open",MainActivity.TEXT,19,true);h.add(page,b,inline?Math.min(h.dp(220),AdaptiveCataloguePane.width(page,h,h.dp(260))):-1,48,10);}
 private static void attachAction(MainActivity h,LinearLayout container,String actionLabel,Runnable action,Runnable close){if(action!=null&&actionLabel!=null&&!actionLabel.isEmpty()){TextView button=h.pill(actionLabel,true,()->{close.run();action.run();});String glyph=actionLabel.startsWith("Remove")?"minus":actionLabel.startsWith("Read")?"book-open":"plus";IconGlyph.apply(button,glyph,MainActivity.ON_ACCENT,19,true);h.add(container,button,-1,52,8);}}
 private static void render(MainActivity h,GrimoireData.Role role,LinearLayout page,Runnable changed,BiConsumer<LinearLayout,ImageView> extras){render(h,role,page,changed,extras,false);}
 private static void render(MainActivity h,GrimoireData.Role role,LinearLayout page,Runnable changed,BiConsumer<LinearLayout,ImageView> extras,boolean inline){
   boolean official=h.data.official.containsKey(role.id);
   LinearLayout overview=h.vertical(),tokenPage=h.vertical(),almanac=h.vertical();
   LinearLayout overviewFlavour=h.vertical(),almanacFlavour=h.vertical(),almanacIndex=h.vertical(),almanacDetails=h.vertical(),almanacArticle=h.vertical();
   List<Runnable> favouritePainters=new ArrayList<>();
   CharacterReferenceFacts facts=CharacterReferenceFacts.build(h.data,role);
   final Runnable[] openAlmanac={null};
   String[] labels=official?new String[]{"Overview","Token","Almanac"}:new String[]{"Overview","Token"};
   LinearLayout[] pages={overview,tokenPage,almanac};
   AnimatedSegments tabs=new AnimatedSegments(h,labels,null,0,index->{
    for(int i=0;i<labels.length;i++)pages[i].setVisibility(i==index?View.VISIBLE:View.GONE);
    if(index==2&&openAlmanac[0]!=null)openAlmanac[0].run();
    if(index==1&&tokenPage.getChildCount()==0){
     GrimoireBoard.TokenView token=new GrimoireBoard.TokenView(h,h.data,role,role.evil()?"evil":"good",false,false,0);
     token.setContentDescription(role.name+". "+role.ability);
     token.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
     FrameLayout square=new FrameLayout(h){
      @Override protected void onMeasure(int widthSpec,int heightSpec){
       int side=Math.min(MeasureSpec.getSize(widthSpec),Math.min(h.dp(360),Math.round(getResources().getDisplayMetrics().heightPixels*(getResources().getConfiguration().screenHeightDp<480?.41f:.68f))));
       int exact=MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY);
       super.onMeasure(exact,exact);
      }
     };
     square.addView(token,new FrameLayout.LayoutParams(-1,-1));
     LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-2,-2);
     bounds.gravity=Gravity.CENTER_HORIZONTAL;
     tokenPage.addView(square,bounds);
     TextView ability=h.text(role.ability,15,MainActivity.TEXT,false);
     ability.setGravity(Gravity.CENTER);
     h.add(tokenPage,ability,-1,-2,6);
    }
   });
   h.add(page,tabs,-1,52,2);
   for(int i=0;i<labels.length;i++){pages[i].setVisibility(i==0?View.VISIBLE:View.GONE);h.add(page,pages[i],-1,-2,4);}
   renderReference(h,role,facts,overview,overview,changed,extras,inline,overviewFlavour,false,favouritePainters);
   if(official){
    View quick=AlmanacPresentation.referenceTitle(h,almanacDetails);
    Runnable showArticle=OfficialAlmanacs.bind(h,role,almanacArticle,overviewFlavour,almanacFlavour,almanacIndex,quick);
    openAlmanac[0]=()->{
     if(almanac.getChildCount()==0){
      renderReference(h,role,facts,almanac,almanacDetails,changed,extras,inline,almanacFlavour,true,favouritePainters);
      h.add(almanac,almanacIndex,-1,-2,15);
      if(almanacDetails.getChildCount()>1)h.add(almanac,almanacDetails,-1,-2,13);else quick.setVisibility(View.GONE);
      h.add(almanac,almanacArticle,-1,-2,8);
     }
     showArticle.run();
    };
   }
 }
 /** Overview and Almanac share the actual public content and actions; only the lead treatment differs. */
 private static void renderReference(MainActivity h,GrimoireData.Role role,CharacterReferenceFacts facts,LinearLayout page,LinearLayout details,Runnable changed,BiConsumer<LinearLayout,ImageView> extras,boolean inline,LinearLayout flavour,boolean editorial,List<Runnable> favouritePainters){
   FrameLayout hero=new FrameLayout(h);hero.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,14));int estimated=h.sheetWidthEstimateDp();boolean compact=estimated<340;android.content.res.Configuration config=h.getResources().getConfiguration();boolean inlineHorizontal=inline&&AdaptiveCataloguePane.width(page,h,h.dp(440))>=h.dp(390);boolean shortLandscape=inlineHorizontal||config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE&&config.screenHeightDp<500;boolean editorialShort=editorial&&config.screenHeightDp<500;int referenceWidth=AdaptiveCataloguePane.width(page,h,h.dp(estimated));boolean editorialWide=editorial&&!editorialShort&&referenceWidth>=h.dp(520);boolean editorialHorizontal=editorial&&(editorialShort||referenceWidth>=h.dp(315));int size=editorial?(editorialShort?Math.max(52,Math.min(68,estimated/6)):editorialWide?96:editorialHorizontal?Math.max(80,Math.min(124,estimated/3)):104):inlineHorizontal?(AdaptiveCataloguePane.width(page,h,h.dp(440))>=h.dp(490)?132:112):shortLandscape?Math.max(52,Math.min(96,Math.round(82/h.uiScale()))):Math.max(104,Math.min(156,estimated-(compact?136:104)));int edge=h.dp(size);ImageView art=new ImageView(h);art.setScaleType(ImageView.ScaleType.FIT_CENTER);art.setContentDescription(role.name+" character icon");art.setTag("character-panel-hero");bindArt(h,role,art,edge);if(!shortLandscape&&!editorial){FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(edge,edge,Gravity.CENTER);hero.addView(art,ap);}
   TextView favorite=h.vectorButton("material:favorite_border","",()->{});int touch=Math.max(h.dp(48),Math.round(48*h.getResources().getDisplayMetrics().density));FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(touch,touch,Gravity.TOP|Gravity.RIGHT);fp.topMargin=h.dp(5);fp.rightMargin=h.dp(5);if(!editorial)hero.addView(favorite,fp);if(!shortLandscape&&!editorial)hero.addOnLayoutChangeListener((v,left,top,right,bottom,ol,ot,orr,ob)->{float shift=Math.max(0,art.getRight()+h.dp(4)-favorite.getLeft());art.setTranslationX(-Math.min(shift,Math.max(0,art.getLeft()-h.dp(4))));});
   Runnable paint=()->{boolean selected=FavoriteRoles.contains(h,role.id);favorite.setSelected(selected);favorite.setContentDescription((selected?"Remove ":"Add ")+role.name+(selected?" from favourites":" to favourites"));IconGlyph.apply(favorite,selected?"material:favorite":"material:favorite_border",selected?MainActivity.GOLD:MainActivity.TEXT,24,false);favorite.setBackground(h.bg(selected?MainActivity.RAISED:MainActivity.PANEL,selected?MainActivity.GOLD:MainActivity.LINE,10));};favouritePainters.add(paint);paint.run();favorite.setOnClickListener(v->{boolean selected=FavoriteRoles.contains(h,role.id);if(FavoriteRoles.set(h,role.id,!selected)){for(Runnable repaint:favouritePainters)repaint.run();h.haptic();if(changed!=null)changed.run();}else h.toast("Could not update favourites");});
   boolean homebrew=facts.homebrew;String team=facts.team,edition=facts.edition;TextView title=h.title(role.name,editorial?(editorialShort?22:27):inlineHorizontal?25:shortLandscape?21:24);title.setTextColor(teamColor(role));if(!editorial&&shortLandscape&&!role.name.contains(" ")){title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);final float originalSize=title.getTextSize();title.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{int width=r-l-title.getCompoundPaddingLeft()-title.getCompoundPaddingRight()-h.dp(2);if(width<=0)return;android.graphics.Paint titlePaint=new android.graphics.Paint(title.getPaint());titlePaint.setTextSize(originalSize);float fit=Math.max(originalSize*.60f,Math.min(originalSize,originalSize*width/Math.max(1,titlePaint.measureText(role.name))));if(Math.abs(title.getTextSize()-fit)>.15f)title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,fit);});}TextView meta=h.text(team+"  ·  "+edition,shortLandscape?12:13,MainActivity.MUTED,false);TextView abilityText=h.text(role.ability,editorial?16:inlineHorizontal?16:shortLandscape?14:16,MainActivity.TEXT,false);
   if(editorial){
    hero.setTag("character-almanac-lead");hero.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,17));
    LinearLayout lead=h.vertical();lead.setPadding(h.dp(12),h.dp(editorialShort?7:10),h.dp(12),h.dp(editorialShort?7:12));
    LinearLayout top=h.row();top.setGravity(Gravity.CENTER_VERTICAL);
    TextView eyebrow=h.text("CHARACTER ALMANAC",11,MainActivity.MUTED,false);eyebrow.setTypeface(AppTypography.bold(h,h.data.bodyFont));eyebrow.setLetterSpacing(.13f);top.addView(eyebrow,new LinearLayout.LayoutParams(0,-2,1));
    if(!editorialShort){top.addView(favorite,h.lp(48,48));h.add(lead,top,-1,-2,6);}
    LinearLayout identity=editorialHorizontal?h.row():h.vertical();identity.setGravity(Gravity.CENTER_VERTICAL|Gravity.CENTER_HORIZONTAL);
    FrameLayout artPlate=new FrameLayout(h);artPlate.setBackground(h.bg(MainActivity.PANEL,MainActivity.LINE,14));artPlate.setPadding(h.dp(4),h.dp(4),h.dp(4),h.dp(4));artPlate.addView(art,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));identity.addView(artPlate,h.lp(size+8,size+8));
    LinearLayout words=h.vertical();title.setGravity(editorialHorizontal?Gravity.START:Gravity.CENTER);h.add(words,title,-1,-2,5);
    if(editorialShort){TextView compactMeta=h.text(team+" · "+edition,13,MainActivity.TEXT,false);compactMeta.setTextColor(teamColor(role));h.add(words,compactMeta,-1,-2,0);}else{AlmanacPresentation.fact(h,words,"Team",team,teamColor(role));AlmanacPresentation.fact(h,words,"Edition",edition,MainActivity.TEXT);}
    LinearLayout.LayoutParams wp=editorialHorizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
    if(editorialHorizontal)wp.leftMargin=h.dp(12);else wp.topMargin=h.dp(10);identity.addView(words,wp);if(editorialWide){LinearLayout abilityColumn=h.vertical();LinearLayout.LayoutParams column=new LinearLayout.LayoutParams(0,-2,1.25f);column.leftMargin=h.dp(12);identity.addView(abilityColumn,column);AlmanacPresentation.ability(h,abilityColumn,abilityText,teamColor(role));}if(editorialShort){LinearLayout.LayoutParams fav=h.lp(48,48);fav.leftMargin=h.dp(6);identity.addView(favorite,fav);}
    h.add(lead,identity,-1,-2,0);hero.addView(lead,new FrameLayout.LayoutParams(-1,-2));h.add(page,hero,-1,-2,9);
    if(!editorialWide)AlmanacPresentation.ability(h,page,abilityText,teamColor(role));
   }else if(shortLandscape){LinearLayout heroRow=h.row();heroRow.setGravity(Gravity.CENTER_VERTICAL);heroRow.setPadding(h.dp(9),h.dp(7),touch+h.dp(12),h.dp(7));heroRow.addView(art,new LinearLayout.LayoutParams(edge,edge));LinearLayout words=h.vertical();title.setGravity(Gravity.START);meta.setGravity(Gravity.START);h.add(words,title,-1,-2,2);h.add(words,meta,-1,-2,4);h.add(words,abilityText,-1,-2,0);LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=h.dp(10);heroRow.addView(words,wp);hero.addView(heroRow,0,new FrameLayout.LayoutParams(-1,-2));h.add(page,hero,-1,-2,6);}
   else{h.add(page,hero,-1,size+16,3);title.setGravity(Gravity.CENTER);h.add(page,title,-1,-2,6);meta.setGravity(Gravity.CENTER);h.add(page,meta,-1,-2,8);LinearLayout ability=h.card();h.add(ability,abilityText,-1,-2,0);h.add(page,ability,-1,-2,4);}
   if(!homebrew)h.add(page,flavour,-1,-2,editorial?10:0);
   if(facts.setup!=null)section(h,details,"Setup adjustment","triangle-alert",facts.setup);
   if((editorial||inlineHorizontal)&&AdaptiveCataloguePane.width(details,h,h.dp(440))>=h.dp(500)&&facts.firstNight!=null&&facts.otherNight!=null){LinearLayout nights=h.row();nights.setGravity(Gravity.TOP);LinearLayout left=h.vertical(),right=h.vertical();LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,-2,1),other=new LinearLayout.LayoutParams(0,-2,1);other.leftMargin=h.dp(10);nights.addView(left,first);nights.addView(right,other);section(h,left,"First night","moon-star",facts.firstNight);section(h,right,"Other nights","moon",facts.otherNight);h.add(details,nights,-1,-2,0);}else{if(facts.firstNight!=null)section(h,details,"First night","moon-star",facts.firstNight);if(facts.otherNight!=null)section(h,details,"Other nights","moon",facts.otherNight);}
   if(!facts.reminders.isEmpty())reminderSection(h,details,role,size,facts.reminders);
   Map<String,HomebrewCatalog.Entry> imported=facts.imported;
   if(!facts.jinxes.isEmpty())jinxSection(h,details,facts.jinxes,imported);
   if(homebrew){String credit=role.raw.optString("creator"),icon=role.raw.optString("icon_credit"),source=role.raw.optString("source_url");HomebrewCatalog.Entry entry=imported.get(role.id);if(entry!=null){credit=entry.creator();icon=entry.iconCredit();source=entry.verifiedWiki()?entry.sourceUrl():"";}LinearLayout provenance=sectionCard(h,details,"Homebrew · unofficial","info");if(!credit.isEmpty())h.add(provenance,h.text((entry!=null&&entry.verifiedWiki()?"Creator: ":"Creator (provided): ")+credit,13,MainActivity.MUTED,false),-1,-2,4);else if(entry!=null&&!entry.sourceNamespace().isEmpty())h.add(provenance,h.text("Wiki page: "+entry.sourceNamespace(),13,MainActivity.MUTED,false),-1,-2,4);if(!icon.isEmpty())h.add(provenance,h.text("Icon: "+icon,13,MainActivity.MUTED,false),-1,-2,4);if(!source.isEmpty()&&entry!=null&&entry.verifiedWiki()){final String url=source;TextView sourceButton=h.pill("Open Wiki source",false,()->h.openSite(url));IconGlyph.apply(sourceButton,"external-link",MainActivity.TEXT,18,true);h.add(provenance,sourceButton,-1,48,5);}else h.add(provenance,h.text("Imported definition · source not verified",13,MainActivity.MUTED,false),-1,-2,4);}
   if(extras!=null)extras.accept(details,art);
 }
 static void bindArt(MainActivity h,GrimoireData.Role role,ImageView art,int edge){Bitmap b=h.data.roleArtAt(role,role.evil()?"evil":"good",edge);if(b==null)art.setImageDrawable(IconGlyph.drawable(h,"user-round",teamColor(role),Math.max(32,edge/2)));else art.setImageBitmap(b);if(art.getDrawable() instanceof BitmapDrawable){((BitmapDrawable)art.getDrawable()).setFilterBitmap(true);((BitmapDrawable)art.getDrawable()).setAntiAlias(true);}art.clearColorFilter();if(b==null)RoleArtwork.watch(art,h.data,role);else RoleArtwork.unbind(art);}
 private static int teamColor(GrimoireData.Role r){return CharacterViewer.teamColor(r);}
 /** A restrained labelled surface, shared for all public character sections. */
 private static LinearLayout sectionCard(MainActivity h,LinearLayout page,String label,String glyph){LinearLayout card=h.vertical();card.setPadding(h.dp(11),h.dp(10),h.dp(11),h.dp(10));card.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,12));card.setTag("character-section:"+label);LinearLayout header=h.row();header.setGravity(Gravity.CENTER_VERTICAL);ImageView icon=new ImageView(h);icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);icon.setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,21));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);header.addView(icon,h.lp(26,26));TextView heading=h.text(label,15,MainActivity.GOLD,true);heading.setGravity(Gravity.CENTER_VERTICAL);heading.setIncludeFontPadding(false);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,-2,1);hp.leftMargin=h.dp(6);header.addView(heading,hp);h.add(card,header,-1,-2,7);divide(h,card,7);h.add(page,card,-1,-2,10);return card;}
 private static void divide(MainActivity h,LinearLayout host,int margin){View line=new View(h);line.setBackgroundColor(MainActivity.LINE);h.add(host,line,-1,1,margin);}
 private static void section(MainActivity h,LinearLayout page,String label,String glyph,String text){LinearLayout card=sectionCard(h,page,label,glyph);TextView copy=h.text(text,14,MainActivity.TEXT,false);copy.setMaxLines(Integer.MAX_VALUE);copy.setSingleLine(false);h.add(card,copy,-1,-2,0);}
 private static void reminderSection(MainActivity h,LinearLayout page,GrimoireData.Role role,int heroSize,Map<String,Integer> labels){if(labels.isEmpty())return;LinearLayout card=sectionCard(h,page,"Reminder tokens","circle-dot");int estimate=h.sheetWidthEstimateDp();boolean wide=AdaptiveCataloguePane.width(page,h,h.dp(320))>=h.dp(500);int cols=wide?Math.max(2,Math.min(5,AdaptiveCataloguePane.width(page,h,h.dp(500))/h.dp(112))):Math.max(2,Math.min(4,(estimate-64)/104));int chipSize=Math.max(48,Math.min(72,Math.round(heroSize*(25.5f/44.5f))));List<String> names=new ArrayList<>(labels.keySet());int rows=(names.size()+cols-1)/cols,base=names.size()/rows,extra=names.size()%rows,maxRow=base+(extra>0?1:0);for(int line=0,i=0;line<rows;line++){int rowCount=base+(line<extra?1:0);LinearLayout row=h.row();row.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);float spacer=(maxRow-rowCount)/2f;if(spacer>0&&!wide)row.addView(new View(h),new LinearLayout.LayoutParams(0,1,spacer));for(int j=0;j<rowCount;j++,i++){LinearLayout tile=h.vertical();tile.setGravity(Gravity.CENTER_HORIZONTAL);LinearLayout.LayoutParams tp=wide?new LinearLayout.LayoutParams(h.dp(100),-2):new LinearLayout.LayoutParams(0,-2,1);if(j>0)tp.leftMargin=h.dp(5);row.addView(tile,tp);String label=names.get(i);GrimoireData.Reminder ref=new GrimoireData.Reminder(label,role.id,0xffd9c89b);GrimoireBoard.Chip chip=new GrimoireBoard.Chip(h,h.data,ref,-1,-1,role);chip.setFocusable(false);chip.setClickable(false);chip.setLongClickable(false);chip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);chip.setTag("character-reminder-art");LinearLayout.LayoutParams cp=h.lp(chipSize,chipSize);cp.gravity=Gravity.CENTER_HORIZONTAL;tile.addView(chip,cp);TextView caption=h.text(label+(labels.get(label)>1?" ×"+labels.get(label):""),12,MainActivity.TEXT,false);caption.setGravity(Gravity.CENTER);caption.setSingleLine(false);caption.setMaxLines(Integer.MAX_VALUE);caption.setIncludeFontPadding(false);h.add(tile,caption,-1,-2,5);}if(spacer>0&&!wide)row.addView(new View(h),new LinearLayout.LayoutParams(0,1,spacer));h.add(card,row,-1,-2,line+1<rows?6:0);}}
 private static void jinxSection(MainActivity h,LinearLayout page,Collection<CharacterReferenceFacts.Jinx> lines,Map<String,HomebrewCatalog.Entry> imported){LinearLayout card=sectionCard(h,page,"Jinxes","sparkles");int index=0;for(CharacterReferenceFacts.Jinx entry:lines){if(index++>0)divide(h,card,7);GrimoireData.Role partner=h.data.official.get(entry.id);if(partner==null&&imported.containsKey(entry.id))partner=imported.get(entry.id).role();final GrimoireData.Role target=partner;String name=target==null?entry.id:target.name;LinearLayout row=h.row();row.setGravity(Gravity.TOP);row.setMinimumHeight(Math.max(h.dp(54),Math.round(48*h.getResources().getDisplayMetrics().density)));ImageView icon=new ImageView(h);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);icon.setTag("character-jinx-art");if(target!=null)bindArt(h,target,icon,h.dp(48));else icon.setImageDrawable(IconGlyph.drawable(h,"circle-help",MainActivity.MUTED,30));row.addView(icon,h.lp(48,48));LinearLayout copy=h.vertical();TextView title=h.text(name,15,target==null?MainActivity.GOLD:teamColor(target),false);title.setTypeface(AppTypography.bold(h,h.data.bodyFont));title.setSingleLine(false);h.add(copy,title,-1,-2,3);TextView reason=h.text(entry.reason,14,MainActivity.TEXT,false);reason.setSingleLine(false);reason.setMaxLines(Integer.MAX_VALUE);h.add(copy,reason,-1,-2,0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=h.dp(8);row.addView(copy,p);if(target!=null){row.setContentDescription("Read "+name+" character; Jinx: "+entry.reason);row.setFocusable(true);row.setClickable(true);row.setOnClickListener(v->showInWindow(h,target,null,null));h.pressFeedback(row);}h.add(card,row,-1,-2,7);}}
}

