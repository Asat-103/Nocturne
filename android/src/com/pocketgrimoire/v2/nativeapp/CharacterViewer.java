package com.pocketgrimoire.v2.nativeapp;

import android.content.SharedPreferences;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Shared render and presentation state for character reference and selection.
 * The caller retains ownership of the selection action and character source. */
final class CharacterViewer {
 static final int ICONS=0,SINGLE=1,DOUBLE=2,TILES=3,FITTED=4;
 static final String[] LABELS={"Icons","Single column","Two columns","Tiles","Fit to screen"};
 static final String[] GLYPHS={"grid-dense","list","columns-2","layout-grid","maximize-2"};
 static final int[] SIZES={75,80,85,90,95,100,105,110,115,120,125,130};
 static final int[] LEGACY_SIZES={85,100,120};
 final MainActivity h;final String scope;final SharedPreferences prefs;final boolean fit;int mode,zoom;boolean abilities;
 CharacterViewer(MainActivity h,String scope,int defaultMode,boolean fit){
  this.h=h;this.scope=scope;this.fit=fit;prefs=h.getSharedPreferences("character-viewer",0);
  int savedMode=prefs.getInt(scope+".mode",defaultMode);mode=Math.max(ICONS,Math.min(fit?FITTED:TILES,scope.equals("picker")?defaultMode:savedMode));
  int legacy=LEGACY_SIZES[Math.max(0,Math.min(LEGACY_SIZES.length-1,prefs.getInt(scope+".size",1)))];zoom=nearest(SIZES,prefs.getInt(scope+".sizePercent",legacy));abilities=savedMode==mode?prefs.getBoolean(scope+".info",mode!=ICONS):mode!=ICONS;
 }
 void mode(int value){if(value<0||value>(fit?FITTED:TILES)||mode==value)return;mode=value;abilities=value!=ICONS;save();}
 void toggleInfo(){abilities=!abilities;save();}
 void zoom(int value){zoom=Math.max(0,Math.min(SIZES.length-1,value));save();}
 static int nearest(int[] values,int amount){int best=0;for(int i=1;i<values.length;i++)if(Math.abs(values[i]-amount)<Math.abs(values[best]-amount))best=i;return best;}
 void save(){prefs.edit().putInt(scope+".mode",mode).putInt(scope+".size",nearest(LEGACY_SIZES,SIZES[zoom])).putInt(scope+".sizePercent",SIZES[zoom]).putBoolean(scope+".info",abilities).apply();}
 int dp(float x){return h.dp(x);}
 int touch(){return ScriptTools.touch(h);}
 int artSize(boolean bare){int base=mode==ICONS?(bare?42:65):mode==SINGLE?52:mode==DOUBLE?38:mode==FITTED?30:57;return Math.round(base*SIZES[zoom]/100f);}
 int columns(int availablePx,boolean bare){if(mode==SINGLE)return 1;if(mode==DOUBLE||mode==FITTED)return 2;if(mode==TILES)return Math.max(2,Math.min(4,availablePx/dp(124*SIZES[zoom]/100f)));int cell=Math.max(touch()+dp(12),dp(75*SIZES[zoom]/100f));if(abilities)cell=Math.max(cell,dp(105));return Math.max(2,Math.min(8,availablePx/cell));}
 static int controlGap(MainActivity h){return Math.max(1,Math.round(3*h.getResources().getDisplayMetrics().density));}
 static int menuWidth(MainActivity h){return ExpressiveChoices.touch(h)+h.dp(11);}
 static int compactWidth(MainActivity h){return menuWidth(h)+ExpressiveChoices.touch(h)+controlGap(h);}
 LinearLayout controls(Runnable changed){LinearLayout bar=h.row();bar.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  TextView menu=h.vectorButton(GLYPHS[mode],"Character view: "+LABELS[mode],()->{});TextView info=h.vectorButton("info","Show character abilities",()->{});
  Runnable paint=()->{IconGlyph.apply(menu,GLYPHS[mode],MainActivity.TEXT,21,false);menu.setCompoundDrawables(null,null,IconGlyph.drawable(h,"chevron-down",MainActivity.MUTED,9),null);menu.setContentDescription("Character view: "+LABELS[mode]+(mode==FITTED?"":", "+SIZES[zoom]+" percent"));info.setSelected(abilities);info.setContentDescription(abilities?"Hide character abilities":"Show character abilities");info.setBackground(h.bg(abilities?MainActivity.RAISED:MainActivity.PANEL,abilities?MainActivity.GOLD:MainActivity.LINE,10));IconGlyph.apply(info,"info",abilities?MainActivity.GOLD:MainActivity.TEXT,21,false);};paint.run();
  menu.setOnClickListener(v->{
   String[] labels=Arrays.copyOf(LABELS,fit?5:4),glyphs=Arrays.copyOf(GLYPHS,labels.length);
   int width=Math.max(dp(220),Math.min(dp(288),labels.length*touch()+dp(30)));ExpressiveChoices.Floating popup=new ExpressiveChoices.Floating(h,menu,width,"Character view");Dialog dialog=popup.dialog;LinearLayout body=popup.body;
   TextView selected=ScriptTools.t(h,LABELS[mode],13,MainActivity.MUTED,false);selected.setGravity(Gravity.CENTER);selected.setMaxLines(1);
   LinearLayout sizing=h.vertical();LinearLayout sizeRow=h.row();sizeRow.setGravity(Gravity.CENTER_VERTICAL);TextView sizeLabel=h.text(SIZES[zoom]+"%",12,MainActivity.GOLD,true);sizeLabel.setSingleLine(true);sizeLabel.setContentDescription("Character size "+SIZES[zoom]+" percent");sizeRow.addView(sizeLabel,new LinearLayout.LayoutParams(0,-2,1));
   SeekBar slider=SliderStyle.create(h);slider.setMax(SIZES.length-1);slider.setProgress(zoom);slider.setContentDescription("Character size "+SIZES[zoom]+" percent");sizeRow.addView(slider,new LinearLayout.LayoutParams(dp(142),touch()));
   Runnable place=popup::place;
   Runnable repaint=()->{selected.setText(LABELS[mode]);sizing.setVisibility(mode==FITTED?View.GONE:View.VISIBLE);sizeLabel.setText(SIZES[zoom]+"%");sizeLabel.setContentDescription("Character size "+SIZES[zoom]+" percent");slider.setProgress(zoom);slider.setContentDescription("Character size "+SIZES[zoom]+" percent");paint.run();if(dialog.isShowing())body.post(place);};
   AnimatedSegments group=ExpressiveChoices.iconGroup(h,labels,glyphs,mode,i->{mode(i);repaint.run();changed.run();if(!menu.isAttachedToWindow())dialog.dismiss();});
   body.addView(group,new LinearLayout.LayoutParams(-1,touch()));ScriptTools.add(body,selected,4);
   View divider=ScriptTools.sectionRule(h);LinearLayout.LayoutParams dividerParams=new LinearLayout.LayoutParams(-1,Math.max(1,dp(1)));dividerParams.topMargin=dp(6);dividerParams.bottomMargin=dp(3);sizing.addView(divider,dividerParams);sizing.addView(sizeRow,new LinearLayout.LayoutParams(-1,-2));
   final int[] draft={zoom};final boolean[] dragging={false};
   Runnable commit=()->{if(draft[0]!=zoom){zoom(draft[0]);repaint.run();changed.run();if(!menu.isAttachedToWindow())dialog.dismiss();}};
   slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int progress,boolean fromUser){if(fromUser){draft[0]=progress;sizeLabel.setText(SIZES[progress]+"%");sizeLabel.setContentDescription("Character size "+SIZES[progress]+" percent");slider.setContentDescription("Character size "+SIZES[progress]+" percent");if(!dragging[0])commit.run();}}public void onStartTrackingTouch(SeekBar b){dragging[0]=true;}public void onStopTrackingTouch(SeekBar b){dragging[0]=false;commit.run();}});
   body.addView(sizing,new LinearLayout.LayoutParams(-1,-2));repaint.run();popup.show();
  });
  info.setOnClickListener(v->{toggleInfo();paint.run();changed.run();});
  bar.addView(menu,new LinearLayout.LayoutParams(menuWidth(h),touch()));LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(ExpressiveChoices.touch(h),touch());ip.leftMargin=controlGap(h);bar.addView(info,ip);return bar;
 }
 void animate(View view){if(h.data.reduceMotion)return;view.animate().cancel();view.setAlpha(.72f);view.setScaleX(.985f);view.setScaleY(.985f);view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).start();}
 static int teamColor(GrimoireData.Role role){boolean light=Color.red(MainActivity.BG)>160;return role.evil()?(light?0xff982f3c:0xffef9da4):role.team.equals("fabled")||role.team.equals("loric")?MainActivity.GOLD:(light?0xff245b85:0xffa7caff);}
 /** Fit each indivisible word to its measured cell; never split a character name mid-word. */
 static final class Name extends TextView{
  final MainActivity h;final int size;final android.graphics.Paint measure=new android.graphics.Paint();
  Name(MainActivity h,int size){super(h);this.h=h;this.size=size;setIncludeFontPadding(false);setTypeface(AppTypography.bold(h,h.data.bodyFont));setTextColor(MainActivity.TEXT);setMaxLines(3);}
  @Override protected void onMeasure(int ws,int hs){int width=MeasureSpec.getSize(ws)-getCompoundPaddingLeft()-getCompoundPaddingRight()-2;float px=h.dp(size),max=0;measure.set(getPaint());measure.setTextSize(px);for(String word:getText().toString().split("\\s+"))max=Math.max(max,measure.measureText(word));if(width>0&&max>width)px=Math.max(1,px*width/max*.97f);if(Math.abs(getTextSize()-px)>.15f)setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px);super.onMeasure(ws,hs);}
 }
 static final class Card {final LinearLayout view;final View art;final TextView name,badge,ability;Card(LinearLayout v,View a,TextView n,TextView b,TextView copy){view=v;art=a;name=n;badge=b;ability=copy;}}
 Card card(GrimoireData.Role role,boolean bare,Runnable activate,Runnable reference,boolean showInfo){
  boolean tall=mode==ICONS||mode==TILES, doubleColumn=mode==DOUBLE;LinearLayout tile=tall||doubleColumn?h.vertical():h.row();tile.setGravity(tall?Gravity.TOP|Gravity.CENTER_HORIZONTAL:doubleColumn?Gravity.TOP:Gravity.CENTER_VERTICAL);tile.setPadding(dp(tall?4:6),dp(5),dp(tall?4:6),dp(5));tile.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,10));tile.setMinimumHeight(touch());
  int size=dp(artSize(bare));View art;if(bare){ImageView img=new ImageView(h);img.setScaleType(ImageView.ScaleType.FIT_CENTER);CharacterPanel.bindArt(h,role,img,size);img.setTag("v8-role-art");if(h.data.grayscaleIcons)img.setColorFilter(GrimoireBoard.MONO);art=img;}else art=new GrimoireBoard.TokenView(h,h.data,role,role.evil()?"evil":"good",false,false,0);
  art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);FrameLayout icon=new FrameLayout(h);icon.setClipChildren(false);icon.addView(art,new FrameLayout.LayoutParams(-1,-1));TextView badge=h.text("!",12,0xffffffff,false);badge.setGravity(Gravity.CENTER);badge.setBackground(h.bg(0xffb53e42,0,99));badge.setVisibility(View.GONE);badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);icon.addView(badge,new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.TOP|Gravity.RIGHT));LinearLayout header=doubleColumn?h.row():tile;header.setGravity(doubleColumn?Gravity.CENTER_VERTICAL:tile.getGravity());header.addView(icon,new LinearLayout.LayoutParams(size,size));
  LinearLayout copy=h.vertical();TextView name=new Name(h,tall?(mode==ICONS?11:13):mode==DOUBLE?12:14);name.setGravity(tall?Gravity.CENTER:Gravity.START);name.setText(role.name);name.setTextColor(teamColor(role));copy.addView(name,new LinearLayout.LayoutParams(-1,-2));
  TextView ability=h.text(role.ability,mode==ICONS?11:12,MainActivity.TEXT,false);ability.setIncludeFontPadding(false);ability.setVisibility(showInfo?View.VISIBLE:View.GONE);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=dp(3);if(!doubleColumn)copy.addView(ability,ap);
  if(doubleColumn){LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=dp(5);header.addView(copy,cp);tile.addView(header,new LinearLayout.LayoutParams(-1,-2));tile.addView(ability,ap);}else if(tall){tile.addView(copy,new LinearLayout.LayoutParams(-1,-2));}else{LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=dp(7);tile.addView(copy,cp);}
  tile.setContentDescription(role.name+(showInfo?", "+role.ability:""));tile.setFocusable(true);tile.setClickable(true);tile.setOnClickListener(v->activate.run());if(reference!=null){tile.setOnLongClickListener(v->{reference.run();return true;});}
  h.pressFeedback(tile);return new Card(tile,art,name,badge,ability);
 }
 void rows(LinearLayout parent,List<GrimoireData.Role> roles,boolean bare,boolean showInfo,Consumer<GrimoireData.Role> activate,Consumer<GrimoireData.Role> reference,BiConsumer<GrimoireData.Role,Card> hook){int cols=columns(Math.max(dp(180),AdaptiveWindow.of(h).widthDp>=600?AdaptiveCataloguePane.width(parent,h,Math.min(AdaptiveWindow.of(h).contentWidthPx(),Math.max(dp(240),h.adaptiveDialogWidthPx()))-dp(40)):h.getResources().getDisplayMetrics().widthPixels-dp(40)),bare);for(int i=0;i<roles.size();i+=cols){LinearLayout row=h.row();row.setGravity(Gravity.TOP);for(int j=0;j<cols;j++){View child;if(i+j>=roles.size())child=new View(h);else{GrimoireData.Role r=roles.get(i+j);Card tile=card(r,bare,()->activate.accept(r),reference==null?null:()->reference.accept(r),showInfo);if(hook!=null)hook.accept(r,tile);child=tile.view;}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(j>0)p.leftMargin=dp(5);row.addView(child,p);}h.add(parent,row,-1,-2,5);}}
}
