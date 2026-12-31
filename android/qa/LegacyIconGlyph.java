package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ImageSpan;
import android.widget.TextView;
import android.view.Gravity;
import java.util.*;

/** One coherent outline system: existing Lucide resources and matched local Canvas icons.
 * Legacy Material names remain aliases so existing controls do not change meaning. */
public final class LegacyIconGlyph {
 private LegacyIconGlyph(){}
 private static final Map<String,String> ALIASES=new HashMap<>();
 static{
  String[][] pairs={{"bookmark-border","bookmark"},{"shroud","bookmark"},{"favorite-border","heart"},{"favorite","heart"},{"heart-filled","heart-check"},{"share","share-2"},{"delete","trash-2"},{"add","plus"},{"close","x"},{"arrow-back","arrow-left"},{"arrow-upward","arrow-up"},{"arrow-downward","arrow-down"},{"open-in-new","external-link"},{"visibility","eye"},{"heart-broken","heart-crack"},{"swap-horiz","arrow-left-right"},{"gpp-maybe","shield-alert"},{"filter-list","filter-funnel"},{"library-books","book-stack"},{"drag-handle","grip-horizontal"},{"grip","grip-vertical"},{"material-bookmark","bookmark-check"}};
  for(String[] p:pairs)ALIASES.put(p[0],p[1]);
 }
 /** Action-only defaults; callers with bespoke controls can still replace the inline glyph. */
 static String buttonIcon(String label){
  if(label==null)return null;
  String s=label.trim().toLowerCase(Locale.US);
  switch(s){
   case "back":case "return":case "return to grimoire":case "return to town":return "chevron-left";
   case "continue":case "characters →":case "next":return "chevron-right";
   case "previous":return "chevron-left";
   case "reveal":case "show character":return "visibility";
   case "preview pdf":return "eye";
   case "cover":case "confirm & hide":return "eye_off";
   case "restore":case "restore defaults":case "reset preferences":case "reset":case "retry":case "retry refresh":return "refresh-cw";
   case "open grimoire":return "book-open";
   case "script reference":case "open in wiki":return "book-open-text";
   case "open json file":return "folder-open";
   case "public script qr":return "scan-qr";
   case "import":return "file-down";
   case "paste clipboard":case "paste json":case "copy json text":return "copy";
   case "browse script catalogue":return "search";
   case "attach to player":return "user-round";
   case "detach":return "circle-minus";
   case "delete":case "remove player":case "remove reminder":case "remove support token":case "clear current notes":case "clear custom cards & reminders":case "clear saved scripts":return "trash-2";
   case "archive & clear current game":case "archive & start":case "archive & start new":return "file-text";
   case "end without saving":return "x";
   case "randomize":return "dice-5";
   case "draw tokens":case "resume assignments":return "hand";
   case "publish tokens":return "file-up";
   case "setup game":return "settings";
   case "sheet & share":return "share-2";
   case "token scale & arrangement":return "layout-grid";
   case "read agpl-3.0":case "upstream source":case "android build recipe":case "visit botc scripts":case "open official script tool ↗":return "external-link";
   case "apply":case "use script":return "check";
   case "filters":return "sliders-horizontal";
   case "manage saved scripts":return "grip";
  }
  // Preserve prior established defaults. No guessing for dynamic role/name labels or toggles.
  return s.contains("new game")||s.contains("start new")||s.startsWith("add ")?"plus":s.startsWith("import ")?"file-down":s.startsWith("export ")?"file-up":s.startsWith("share ")?"share-2":s.startsWith("save ")?"bookmark":s.startsWith("confirm")?"check":s.startsWith("cancel")?"x":s.equals("done")?"check":s.startsWith("undo")?"undo-2":s.startsWith("redo")?"redo-2":s.startsWith("pick one")?"hand":s.startsWith("back to")?"chevron-left":null;
 }
 public static Drawable drawable(Context c,String name,int tint,int sizeDp){
  if(name==null)return null;
  String src=name.toLowerCase(Locale.ROOT).replace('_','-');
  boolean legacy=src.startsWith("material:");if(legacy)src=src.substring(9);
  // Previously filled save markers get a checked outline; ordinary shroud
  // actions pass their own semantic name instead of borrowing Saved state.
  if(legacy&&src.equals("bookmark"))src="material-bookmark";
  String outline=ALIASES.getOrDefault(src,src);
  int px=Math.max(1,Math.round(sizeDp*c.getResources().getDisplayMetrics().density));
  Drawable d=LegacyOutlineUiGlyph.create(outline,tint,px);
  if(d==null){int res=c.getResources().getIdentifier("lucide_"+outline.replace('-','_'),"drawable",c.getPackageName());if(res==0)return null;d=c.getDrawable(res);if(d==null)return null;d=d.mutate();d.setTint(tint);}
  d.setBounds(0,0,px,px);return d;
 }
 public static void apply(TextView t,String name,int tint,int sizeDp,boolean showText){
  // The legacy filled favourite action meant selected. Likes/counts still
  // use drawable("material:favorite") as a plain outline heart.
  String visual="material:favorite".equals(name)?"heart-check":name;
  Drawable d=drawable(t.getContext(),visual,tint,sizeDp);if(d==null)return;
  String label=t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","");
  if(t.getContentDescription()==null||t.getContentDescription().length()==0)t.setContentDescription(!label.isEmpty()?label:name);
  t.setCompoundDrawables(null,null,null,null);
  SpannableString s=new SpannableString(showText&&!label.isEmpty()?"\uFFFC\u2009 "+label:"\uFFFC");
  s.setSpan(new ImageSpan(d,ImageSpan.ALIGN_CENTER),0,1,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
  t.setText(s);t.setGravity(Gravity.CENTER);
 }
}
