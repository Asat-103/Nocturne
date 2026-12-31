package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;

/** Optional appearance/preferences setup. Never creates a game or modifies its data. */
final class FirstRunHelp {
 private static final String PREFS="nocturne_first_game_help",KNOWN="known_install",INTRO="intro_seen",ACTIVE="guide_active";
 private FirstRunHelp(){}
 static SharedPreferences prefs(MainActivity h){return h.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 static void onLaunch(MainActivity h,boolean priorState){
  SharedPreferences p=prefs(h);if(!p.getBoolean(KNOWN,false)){SharedPreferences.Editor e=p.edit().putBoolean(KNOWN,true);if(priorState)e.putBoolean(INTRO,true);e.commit();}
  p.edit().putBoolean(ACTIVE,false).apply();if(p.getBoolean(INTRO,false)||h.root==null)return;
  new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{if(prefs(h).getBoolean(INTRO,false)||h.isFinishing()||h.isDestroyed())return;prefs(h).edit().putBoolean(INTRO,true).commit();if(!"home".equals(h.screen)||h.currentHomeTab!=0||h.hasActiveSheet()||h.data.hasActiveSession())return;show(h);},h.data.reduceMotion?120:440);
 }
 static boolean guiding(MainActivity h){return false;}
 static boolean seen(MainActivity h,String id){return prefs(h).getBoolean("seen_"+id,false);}
 static void replay(MainActivity h){prefs(h).edit().putBoolean(KNOWN,true).putBoolean(INTRO,true).putBoolean(ACTIVE,false).commit();show(h);}
 static void reset(MainActivity h){h.getSharedPreferences("nocturne_ui_hints",Context.MODE_PRIVATE).edit().remove("pull_used").remove("wiki_pin_seen").apply();h.toast("Interface hints reset.");}
 static void setupStep(MainActivity h,int step){} static void bagReady(MainActivity h){} static void boardReady(MainActivity h){}
 static final class Draft {
  String mode,accent,background;boolean homebrew,towns;final Set<String> hidden;
  Draft(GrimoireData d){mode=d.theme;accent=d.accent;background=d.backgroundPalette;homebrew=d.homebrewDiscovery;towns=d.townsEnabled;hidden=new LinkedHashSet<>(d.hiddenHomeTabs);}
  void apply(MainActivity h){h.data.theme=mode;h.data.accent=accent;h.data.backgroundPalette=background;h.data.homebrewDiscovery=homebrew;h.data.townsEnabled=towns||(h.townsUi!=null&&h.townsUi.linked());h.data.hiddenHomeTabs=new ArrayList<>(hidden);h.data.save();}
 }
 private static void show(MainActivity h){Draft draft=new Draft(h.data);h.openBottom("Make Nocturne yours",690,root->{
  LinearLayout body=h.vertical();android.widget.ScrollView s=h.scroll(body);s.setFillViewport(false);s.setVerticalScrollBarEnabled(false);root.addView(s,new LinearLayout.LayoutParams(-1,0,1));
  Preview preview=new Preview(h,draft);h.add(body,preview,-1,68,6);
  final android.widget.SeekBar[] accentControl={null};PaletteStrip strip=new PaletteStrip(h,draft);
  h.sectionSubheading(body,"Mode");String[] modes={"light","dark","midnight"};AnimatedSegments mode=new AnimatedSegments(h,new String[]{"Light","Dark","AMOLED"},null,Math.max(0,Arrays.asList(modes).indexOf(draft.mode)),i->{draft.mode=modes[i];preview.invalidate();strip.invalidate();if(accentControl[0]!=null)accentControl[0].setThumb(SliderStyle.thumb(h,AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background)));});h.add(body,mode,-1,SettingsHub.touchDp(h),8);
  h.sectionSubheading(body,"Theme colour");final TextView colourLabel=h.text(AppearanceDesign.ACCENT_LABELS[Math.max(0,Arrays.asList(AppearanceDesign.ACCENTS).indexOf(draft.accent))],13,MainActivity.MUTED,false);colourLabel.setGravity(Gravity.CENTER);h.add(body,strip,-1,23,0);android.widget.SeekBar accent=h.expressiveSlider();accentControl[0]=accent;accent.setMax(AppearanceDesign.ACCENTS.length-1);accent.setProgress(Math.max(0,Arrays.asList(AppearanceDesign.ACCENTS).indexOf(draft.accent)));accent.setContentDescription("Theme colour");accent.setThumb(SliderStyle.thumb(h,AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background)));h.add(body,accent,-1,SettingsHub.touchDp(h),0);h.add(body,colourLabel,-1,-2,7);accent.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(android.widget.SeekBar b){}public void onStopTrackingTouch(android.widget.SeekBar b){}public void onProgressChanged(android.widget.SeekBar b,int i,boolean user){draft.accent=AppearanceDesign.ACCENTS[i];colourLabel.setText(AppearanceDesign.ACCENT_LABELS[i]);accent.setContentDescription("Theme colour · "+AppearanceDesign.ACCENT_LABELS[i]);accent.setThumb(SliderStyle.thumb(h,AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background)));preview.invalidate();strip.invalidate();}});
  h.insetDivider(body,8);h.sectionSubheading(body,"Homebrew");AnimatedSegments hb=new AnimatedSegments(h,new String[]{"Official only","Show homebrew"},null,draft.homebrew?1:0,i->draft.homebrew=i==1);h.add(body,hb,-1,SettingsHub.touchDp(h),4);h.add(body,h.text("Imported scripts always work.",12,MainActivity.MUTED,false),-1,-2,9);
  h.insetDivider(body,8);h.sectionSubheading(body,"Navigation");h.add(body,h.text("Choose the tabs you want to see.",12,MainActivity.MUTED,false),-1,-2,6);String[] ids={"1","2","6","5","7"},labels={"Scripts","Saved","Glossary","Towns","Wiki"};int columns=h.sheetWidthEstimateDp()>=325?3:2;for(int i=0;i<ids.length;i+=columns){LinearLayout r=h.row();for(int j=i;j<Math.min(ids.length,i+columns);j++){String id=ids[j];String label=labels[j];final TextView tile=h.pill(label,false,()->{});Runnable paint=()->{boolean on="5".equals(id)?draft.towns:!draft.hidden.contains(id);tile.setSelected(on);tile.setText(label);IconGlyph.apply(tile,on?"check":"plus",on?MainActivity.GOLD:MainActivity.MUTED,16,true);tile.setContentDescription(label+(on?", visible":", hidden"));tile.setBackground(h.bg(on?MainActivity.RAISED:MainActivity.SURFACE,on?MainActivity.GOLD:MainActivity.LINE,12));};paint.run();tile.setOnClickListener(v->{if("5".equals(id)){if(h.townsUi!=null&&h.townsUi.linked())return;draft.towns=!draft.towns;}else if(!draft.hidden.remove(id))draft.hidden.add(id);paint.run();h.haptic();});h.fitLine(tile,10,13);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(0,Math.max(h.touchSize(),h.dp(48)),1);if(j>i)pp.leftMargin=h.dp(6);r.addView(tile,pp);}while(r.getChildCount()<columns)r.addView(new View(h),new LinearLayout.LayoutParams(0,1,1));h.add(body,r,-1,-2,5);}
  h.add(body,h.text("More layout and display options are in Settings. Hold a tile to customize it.",12,MainActivity.MUTED,false),-1,-2,12);
  LinearLayout actions=h.row();int target=Math.max(h.touchSize(),h.dp(48));TextView skip=h.pill("Skip",false,h::dismissUserSheet);TextView done=h.pill("Done",true,()->{draft.apply(h);h.closeSheet();h.applyTheme();h.showHome();});h.fitLine(skip,10,13);h.fitLine(done,10,13);actions.addView(skip,new LinearLayout.LayoutParams(0,target,1));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,target,2);q.leftMargin=h.dp(8);actions.addView(done,q);h.add(root,actions,-1,SettingsHub.touchDp(h),0);
 });}
 private static final class PaletteStrip extends View {
  final MainActivity h;final Draft draft;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  PaletteStrip(MainActivity h,Draft draft){super(h);this.h=h;this.draft=draft;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
  @Override protected void onDraw(Canvas c){float inset=h.dp(12),step=(getWidth()-2*inset)/(AppearanceDesign.ACCENTS.length-1f),cy=getHeight()*.5f;for(int i=0;i<AppearanceDesign.ACCENTS.length;i++){String key=AppearanceDesign.ACCENTS[i];float x=inset+i*step,rad=Math.min(h.dp(7),step*.35f);int color=AppearanceDesign.accentFor(h,key,draft.mode,draft.background);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,cy,rad,p);if(key.equals(draft.accent)){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(h.dp(1.5f));p.setColor(MainActivity.TEXT);c.drawCircle(x,cy,rad+h.dp(2),p);}}}
 }
 private static final class Preview extends View {
  final MainActivity h;final Draft draft;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  Preview(MainActivity h,Draft draft){super(h);this.h=h;this.draft=draft;setContentDescription("Live preview of selected mode and theme colour");}
  @Override protected void onDraw(Canvas c){float w=getWidth(),ht=getHeight(),in=h.dp(7),r=h.cornerPixels(h.dp(16));int[] roles=AppearanceDesign.backgroundRoles(draft.mode,draft.background);int gold=AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background);p.setColor(roles[0]);c.drawRoundRect(0,0,w,ht,r,r,p);p.setColor(roles[2]);c.drawRoundRect(in,in,w-in,ht-in,Math.max(0,r-in),Math.max(0,r-in),p);p.setColor(gold);c.drawRoundRect(2*in,2*in,w*.28f,ht-2*in,h.dp(7),h.dp(7),p);p.setTypeface(AppTypography.secondary(h,h.data.secondaryFont));p.setTextSize(h.dp(19));p.setColor(gold);c.drawText("Nocturne",w*.34f,ht*.43f,p);p.setColor(roles[4]);p.setStrokeWidth(h.dp(3));p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(w*.34f,ht*.66f,w*.88f,ht*.66f,p);p.setColor(gold);c.drawLine(w*.34f,ht*.66f,w*.62f,ht*.66f,p);}
 }
}
