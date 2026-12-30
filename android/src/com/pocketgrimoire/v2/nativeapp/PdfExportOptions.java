package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Arrays;

/** Shared per-export choice; changes here never alter the user's stored defaults. */
final class PdfExportOptions {
 static final String[] THEMES={"light","dark","amoled"},STYLES={"simple","fancy"},OUTPUTS={"digital","print"};
 static String choice(String[] allowed,String value,String fallback){return Arrays.asList(allowed).contains(value)?value:fallback;}
 static final class Selection {
  final String theme,style,output,preferredTheme;
  Selection(String theme,String style,String output){this.preferredTheme=choice(THEMES,"midnight".equals(theme)?"amoled":theme,"light");this.style=choice(STYLES,style,"simple");this.output=choice(OUTPUTS,output,"digital");this.theme=print()?"light":preferredTheme;}
  boolean print(){return "print".equals(output);}
  String suffix(){return print()?"-print":"";}
 }
 private int theme,style,output;
 PdfExportOptions(GrimoireData data){this(new Selection(data.pdfTheme,data.pdfStyle,data.pdfOutput));}
 PdfExportOptions(Selection initial){theme=index(THEMES,initial.preferredTheme);style=index(STYLES,initial.style);output=index(OUTPUTS,initial.output);}
 private static int index(String[] xs,String s){return Math.max(0,Arrays.asList(xs).indexOf(s));}
 Selection selection(){return new Selection(THEMES[theme],STYLES[style],OUTPUTS[output]);}
 static Selection digital(GrimoireData data){return new Selection(data.pdfTheme,data.pdfStyle,"digital");}
 private void caption(Activity a,LinearLayout box,String label){TextView t=ScriptTools.t(a,label,13,MainActivity.GOLD,true);if(android.os.Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);ScriptTools.add(box,t,8);}
 private void segments(Activity a,LinearLayout box,AnimatedSegments control){ScriptTools.add(box,control,4);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)control.getLayoutParams();p.height=Math.max(ScriptTools.dp(a,48),Math.round(48*a.getResources().getDisplayMetrics().density));control.setLayoutParams(p);}
 static void defaultControls(MainActivity h,LinearLayout panel){
  h.sectionSubheading(panel,"Default output");TextView note=h.text("",12,MainActivity.MUTED,false);LinearLayout themes=h.vertical();TextView printLight=h.text("Light · print-friendly",13,MainActivity.GOLD,true);
  Runnable refresh=()->{boolean print="print".equals(h.data.pdfOutput);note.setText(print?"Print uses Light to save ink; reverse cover included.":"Choose output, theme and style per export.");themes.setVisibility(print?View.GONE:View.VISIBLE);printLight.setVisibility(print?View.VISIBLE:View.GONE);};
  h.pdfSelector(panel,OUTPUTS,new String[]{"Digital","Print"},h.data.pdfOutput,"PDF default output",v->{h.data.pdfOutput=v;refresh.run();},8);h.add(panel,note,-1,-2,5);h.insetDivider(panel,6);h.sectionSubheading(panel,"Page theme");h.pdfSelector(themes,THEMES,new String[]{"Light","Dark","AMOLED"},h.data.pdfTheme,"PDF theme",v->h.data.pdfTheme=v,8);h.add(panel,themes,-1,-2,0);h.add(panel,printLight,-1,-2,8);refresh.run();
 }
 View content(Activity a){return content(a,()->{}); }
 View content(Activity a,Runnable changed){
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
  caption(a,box,"PDF output");TextView guidance=ScriptTools.t(a,"",12,MainActivity.MUTED,false);LinearLayout themes=new LinearLayout(a);themes.setOrientation(LinearLayout.VERTICAL);TextView printLight=ScriptTools.t(a,"Light · print-friendly",13,MainActivity.GOLD,false);Runnable refresh=()->{guidance.setText(output==1?"Double-sided · flip on long edge. Print uses Light to save ink.":"Roster pages only");themes.setVisibility(output==1?View.GONE:View.VISIBLE);printLight.setVisibility(output==1?View.VISIBLE:View.GONE);};
  AnimatedSegments kind=new AnimatedSegments(a,new String[]{"Digital","Print"},null,output,i->{output=i;refresh.run();changed.run();}).setContentDescriptions(new String[]{"PDF output Digital","PDF output Print"});
  segments(a,box,kind);refresh.run();ScriptTools.add(box,guidance,4);
  caption(a,box,"PDF theme");segments(a,themes,new AnimatedSegments(a,new String[]{"Light","Dark","AMOLED"},null,theme,i->{theme=i;changed.run();}).setContentDescriptions(new String[]{"PDF theme Light","PDF theme Dark","PDF theme AMOLED"}));box.addView(themes);ScriptTools.add(box,printLight,8);refresh.run();
  caption(a,box,"PDF style");segments(a,box,new AnimatedSegments(a,new String[]{"Simple","Fancy"},null,style,i->{style=i;changed.run();}).setContentDescriptions(new String[]{"PDF style Simple","PDF style Fancy"}));
  return box;
 }
}
