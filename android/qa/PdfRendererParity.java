package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.os.Looper;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PdfRendererParity {
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));return a;
    }
    private int[] pixels(Picture p){
        Bitmap b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888);
        new Canvas(b).drawPicture(p,new Rect(0,0,595,842));
        int[] result=new int[595*842];b.getPixels(result,0,595,0,0,595,842);b.recycle();return result;
    }
    private int pair(MainActivity a,List<ScriptTools.RoleLine> roles,JSONObject meta,String theme,String style,boolean print){
        List<Picture> old=LegacyScriptSheetPdf.preview(a,roles,meta,theme,style,print);
        List<Picture> now=ScriptSheetPdf.preview(a,roles,meta,theme,style,print);
        String label=meta.optString("name")+" "+theme+" "+style+" "+print;
        Assert.assertEquals(label,old.size(),now.size());Assert.assertFalse(old.isEmpty());
        if(print){Assert.assertTrue(old.size()>=2);Assert.assertEquals(0,old.size()%2);}
        for(int i=0;i<old.size();i++){
            int[] expected=pixels(old.get(i)), actual=pixels(now.get(i));
            if(!Arrays.equals(expected,actual)){
                int n=0,first=-1;
                for(int j=0;j<expected.length;j++)if(expected[j]!=actual[j]){n++;if(first<0)first=j;}
                Assert.fail(label+" page "+i+": "+n+" changed pixels, first "+first+" ("+first%595+","+first/595+") expected "+Integer.toHexString(expected[first])+" got "+Integer.toHexString(actual[first]));
            }
        }
        return old.size();
    }
    @Test public void officialPairs()throws Exception{
        MainActivity a=app();int pairs=0,pages=0;
        for(String e:Arrays.asList("tb","bmr","snv")){
            JSONArray s=ScriptTools.exportScript(ScriptTools.officialScript(a.data,e));
            List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(a.data,s);JSONObject m=ScriptTools.meta(s);
            for(String style:Arrays.asList("simple","fancy")){
                for(String theme:Arrays.asList("light","dark","amoled")){pages+=pair(a,roles,m,theme,style,false);pairs++;}
                pages+=pair(a,roles,m,"dark",style,true);pairs++;
            }
        }
        Assert.assertEquals(24,pairs);System.out.println("24 official old-Java/new-Kotlin native Picture pairs; "+pages+" pages bit-identical.");a.finish();
    }
    @Test public void multipageCustom()throws Exception{
        MainActivity a=app();
        List<ScriptTools.RoleLine> roles=new ArrayList<>(ScriptTools.roleLines(a.data,ScriptTools.officialScript(a.data,"snv")));
        for(int i=0;i<28;i++){
            String[] teams={"townsfolk","outsider","minion","demon","traveller","fabled","loric","other"};
            JSONObject r=new JSONObject().put("jinxes",new JSONArray().put(new JSONObject().put("id","fanggu")));
            String ability="தமிழ் 🜁 [A setup rule] each character may choose one player. ".repeat(3+i%3)+" AReallyLongWord".repeat(12);
            roles.add(new ScriptTools.RoleLine("custom"+i,"Role "+i+" — A longer name",teams[i%8],ability,r));
        }
        JSONObject m=new JSONObject().put("name","The Long Road — A Long Title of Uneven Length").put("author","An exceptionally long author credit")
            .put("bootlegger",new JSONArray().put("Rule one: "+"special ability only if chosen. ".repeat(20)).put("Rule two: all players listen."));
        int pages=pair(a,roles,m,"light","simple",false);
        Assert.assertTrue("multipage fixture",pages>=2);
        int fancy=pair(a,roles,m,"amoled","fancy",false);
        int print=pair(a,roles,m,"dark","fancy",true);
        Assert.assertTrue(fancy>=2);System.out.println("Custom fixture: "+pages+" simple, "+fancy+" fancy, "+print+" print pages.");a.finish();
    }
    @Test public void printHelpers(){
        for(int i=1;i<=10;i++)Assert.assertEquals(LegacyScriptSheetPdf.printExtraPages(i),ScriptSheetPdf.printExtraPages(i));
        for(String s:Arrays.asList("Trouble Brewing","Bad Moon Rising","Sects & Violets","All Hands on Deck","தமிழ்",""))Assert.assertEquals(LegacyScriptSheetPdf.reversePigment(s),ScriptSheetPdf.reversePigment(s));
    }
}

/** Measured two-column player sheet with optional print-ready duplex reverse, native Android PDF output. */
final class LegacyScriptSheetPdf {
    static final int W=595,H=842,INK=0xff171717,BLUE=0xff0067ab,RED=0xff9c1118,GOLD=0xff9a7c5e,MUTED=0xff777777;
    static final class Palette {
      final boolean light;final int background,ink,blue,red,gold,muted,support,header;
      Palette(String theme){light=!"dark".equals(theme)&&!"amoled".equals(theme);background=light?Color.WHITE:"amoled".equals(theme)?Color.BLACK:0xff24212a;ink=light?INK:0xfff3efe5;blue=light?BLUE:0xff8bcaff;red=light?RED:0xffff999f;gold=light?GOLD:0xffc7a77f;muted=light?MUTED:0xffb9afbd;support=light?0xff93816e:0xffd3ba9e;header=light?Color.BLACK:ink;}
    }
    final Palette palette;final boolean fancy,print;Bitmap titleArtwork,paperStock;
    static final float FANCY_BORDER=24f,M=28.35f,COL=260.5f,GUTTER=W-2*M-2*COL,TEXT_OFF=54.8f,TEXT_W=COL-TEXT_OFF,FOOTER=826f,LIMIT=805f;
    static final String[] TEAMS={"townsfolk","outsider","minion","demon","traveller","fabled","loric","other"};
    static final String[] LABELS={"TOWNSFOLK","OUTSIDERS","MINIONS","DEMONS","TRAVELLERS","FABLED","LORIC","OTHER CHARACTERS"};
    final Activity a;final PdfDocument doc;final ArrayList<Picture> previewPages=new ArrayList<>();Picture recording;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final Typeface regular=Typeface.create("sans-serif-condensed",Typeface.NORMAL),bold=Typeface.create("sans-serif-condensed",Typeface.BOLD),serif,italic;
    final String title,author;final List<ScriptTools.RoleLine> roles;final Map<String,ScriptTools.RoleLine> byId=new LinkedHashMap<>();
    final Map<String,List<String>> jinxes=new LinkedHashMap<>();final List<ScriptTools.RoleLine> supporters=new ArrayList<>();final Map<String,Art> art=new HashMap<>();
    PdfDocument.Page page;Canvas c;int pageIndex;float y,pageStartY,scale=1f;
    private LegacyScriptSheetPdf(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta){this(a,roles,meta,true,"light","simple");}
    private LegacyScriptSheetPdf(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta,boolean pdf,String theme,String style){this(a,roles,meta,pdf,theme,style,false);}
    private LegacyScriptSheetPdf(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta,boolean pdf,String theme,String style,boolean print){this.a=a;doc=pdf?new PdfDocument():null;palette=new Palette(print?"light":theme);fancy="fancy".equals(style);this.print=print;this.roles=roles;title=meta.optString("name","Clocktower script");author=meta.optString("author","");serif=AppTypography.token(a);italic=AppTypography.italic(a);for(ScriptTools.RoleLine r:roles){byId.put(r.id,r);if(r.team.equals("fabled")||r.team.equals("loric"))supporters.add(r);}loadJinxes();if(!jinxes.isEmpty()&&!byId.containsKey("djinn")){ScriptTools.RoleLine d=new ScriptTools.RoleLine("djinn","Djinn","fabled","Use the Djinn’s special rule. All players know what it is.");supporters.add(d);}}
    Typeface font(String name,Typeface fallback){try{return Typeface.createFromAsset(a.getAssets(),"fonts/"+name);}catch(Exception e){return fallback;}}
    void loadJinxes(){try(InputStream in=a.getAssets().open("data/jinxes.json")){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)bytes.write(b,0,n);JSONArray data=new JSONArray(bytes.toString(StandardCharsets.UTF_8.name()));for(int i=0;i<data.length();i++){JSONObject owner=data.optJSONObject(i);if(owner==null)continue;String id=owner.optString("id");if(!byId.containsKey(id))continue;JSONArray arr=owner.optJSONArray("jinx");if(arr==null)continue;LinkedHashSet<String> ids=new LinkedHashSet<>();for(int k=0;k<arr.length();k++){JSONObject j=arr.optJSONObject(k);if(j!=null&&byId.containsKey(j.optString("id")))ids.add(j.optString("id"));}if(!ids.isEmpty())jinxes.put(id,new ArrayList<>(ids));}}catch(Exception ignored){}for(ScriptTools.RoleLine role:roles){JSONArray rows=role.raw.optJSONArray("jinxes");if(rows==null)continue;LinkedHashSet<String> ids=new LinkedHashSet<>(jinxes.getOrDefault(role.id,Collections.emptyList()));for(int i=0;i<rows.length();i++){JSONObject j=rows.optJSONObject(i);if(j!=null&&byId.containsKey(j.optString("id")))ids.add(j.optString("id"));}if(!ids.isEmpty())jinxes.put(role.id,new ArrayList<>(ids));}}
    static byte[] render(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta)throws IOException{return render(a,roles,meta,"light","simple");}
    static byte[] render(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta,String theme,String style)throws IOException{return render(a,roles,meta,theme,style,false);}
    static byte[] render(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta,String theme,String style,boolean print)throws IOException{LegacyScriptSheetPdf s=new LegacyScriptSheetPdf(a,roles,meta,true,theme,style,print);try{return s.write(meta);}finally{s.doc.close();}}
    /** Same renderer and pagination as PDF, recording actual vector page drawing for instant native fit/zoom. */
    static List<Picture> preview(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta){return preview(a,roles,meta,"light","simple");}
    static List<Picture> preview(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta,String theme,String style){return preview(a,roles,meta,theme,style,false);}
    static List<Picture> preview(Activity a,List<ScriptTools.RoleLine> roles,JSONObject meta,String theme,String style,boolean print){LegacyScriptSheetPdf s=new LegacyScriptSheetPdf(a,roles,meta,false,theme,style,print);s.drawAll(meta);return Collections.unmodifiableList(s.previewPages);}
    float size(){return 9.2f*scale;}float leading(){return 10.7f*scale;}float iconSize(){return 42.5f*scale;}float gap(){return 5.0f*scale;}
    void style(Typeface face,float size,int color){paint.setShader(null);paint.setColor(color);paint.setStyle(Paint.Style.FILL);paint.setTypeface(face);paint.setTextSize(size);paint.setTextAlign(Paint.Align.LEFT);paint.setAlpha(255);}
    float measure(String text,Typeface face,float size){style(face,size,INK);return paint.measureText(text);}
    void text(String text,float x,float baseline,Typeface face,float size,int color){style(face,size,color);c.drawText(text,x,baseline,paint);}
    void rule(float x1,float y1,float x2,float y2,int color,float width){paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);c.drawLine(x1,y1,x2,y2,paint);paint.setStyle(Paint.Style.FILL);}

    static final class Art {final Bitmap bitmap;final Rect crop;Art(Bitmap b,Rect r){bitmap=b;crop=r;}}
    private Art croppedIcon(Bitmap b){int w=b.getWidth(),h=b.getHeight(),l=w,t=h,rr=-1,bb=-1;int[] row=new int[w];for(int yy=0;yy<h;yy++){b.getPixels(row,0,w,0,yy,w,1);for(int xx=0;xx<w;xx++)if((row[xx]>>>24)>15){l=Math.min(l,xx);rr=Math.max(rr,xx);t=Math.min(t,yy);bb=Math.max(bb,yy);}}Rect crop=rr<0?new Rect(0,0,w,h):new Rect(Math.max(0,l-2),Math.max(0,t-2),Math.min(w,rr+3),Math.min(h,bb+3));return new Art(b,crop);}
    Art icon(ScriptTools.RoleLine r){if(art.containsKey(r.id))return art.get(r.id);boolean evil=r.team.equals("demon")||r.team.equals("minion");for(String suffix:new String[]{evil?"_e.webp":"_g.webp",evil?"_g.webp":"_e.webp",".webp",".png"})try(InputStream in=a.getAssets().open("characters/"+r.id+suffix)){BitmapFactory.Options opts=new BitmapFactory.Options();opts.inScaled=false;if(doc==null)opts.inSampleSize=2;Bitmap b=BitmapFactory.decodeStream(in,null,opts);if(b==null)continue;Art result=croppedIcon(b);art.put(r.id,result);return result;}catch(Exception ignored){}Bitmap imported=HomebrewCatalog.cachedArt(a,r.raw);Art result=imported==null?null:croppedIcon(imported);art.put(r.id,result);return result;}
    void drawIcon(ScriptTools.RoleLine r,float x,float cy,float extent){Art image=icon(r);if(image==null)return;float iw=image.crop.width(),ih=image.crop.height(),factor=extent/Math.max(iw,ih),ww=iw*factor,hh=ih*factor;paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setAlpha(255);c.drawBitmap(image.bitmap,image.crop,new RectF(x+(extent-ww)/2,cy-hh/2,x+(extent+ww)/2,cy+hh/2),paint);}
    int roleColor(ScriptTools.RoleLine r){if(r.team.equals("minion")||r.team.equals("demon"))return palette.red;if(r.team.equals("fabled"))return palette.light?0xff8b6e3e:0xffe9c68a;if(r.team.equals("loric"))return palette.light?0xff477044:0xffa9d29c;if(r.team.equals("traveller"))return palette.light?0xff79578c:0xffc6a4e2;return palette.blue;}

    static final class Run {final String text;final boolean bold;Run(String t,boolean b){text=t;bold=b;}}
    static final class Line {final List<Run> runs=new ArrayList<>();float width;}
    float width(List<Run> runs,float font){float sum=0;for(Run r:runs)sum+=measure(r.text,r.bold?bold:regular,font);return sum;}
    List<Run> charRuns(String word,int[] brackets,boolean force){List<Run> runs=new ArrayList<>();StringBuilder part=new StringBuilder();Boolean current=null;for(int i=0;i<word.length();){int cp=word.codePointAt(i);if(cp=='[')brackets[0]++;boolean on=force||brackets[0]>0;if(current!=null&&current!=on){runs.add(new Run(part.toString(),current));part.setLength(0);}current=on;part.appendCodePoint(cp);if(cp==']')brackets[0]=Math.max(0,brackets[0]-1);i+=Character.charCount(cp);}if(part.length()>0)runs.add(new Run(part.toString(),current!=null&&current));return runs;}
    void append(Line l,Run r,float font){if(!r.text.isEmpty()){l.runs.add(r);l.width+=measure(r.text,r.bold?bold:regular,font);}}
    List<Line> wrap(String value,float available,float font,boolean force){List<Line> out=new ArrayList<>();Line line=new Line();int[] brackets={0};Matcher matcher=Pattern.compile("\\S+").matcher(value==null?"":value);while(matcher.find()){
        boolean spaceBold=force||brackets[0]>0;List<Run> word=charRuns(matcher.group(),brackets,force);float ww=width(word,font),space=measure(" ",spaceBold?bold:regular,font);
        if(!line.runs.isEmpty()&&line.width+space+ww>available){out.add(line);line=new Line();}
        if(!line.runs.isEmpty())append(line,new Run(" ",spaceBold),font);
        if(ww<=available){for(Run r:word)append(line,r,font);}else for(Run r:word)for(int i=0;i<r.text.length();){int cp=r.text.codePointAt(i);String letter=new String(Character.toChars(cp));float cw=measure(letter,r.bold?bold:regular,font);if(!line.runs.isEmpty()&&line.width+cw>available){out.add(line);line=new Line();}append(line,new Run(letter,r.bold),font);i+=Character.charCount(cp);}
      }if(!line.runs.isEmpty())out.add(line);return out;}
    void drawLine(Line line,float x,float baseline,float font,int color){for(Run run:line.runs){text(run.text,x,baseline,run.bold?bold:regular,font,color);x+=paint.measureText(run.text);}}
    final class RoleLayout {final ScriptTools.RoleLine role;final List<Line> titleLines,ability;final List<String> badges;final boolean isContinuation;final int extraBadgeRows;final float titleHeight,bodyHeight,height;
      RoleLayout(ScriptTools.RoleLine r,List<Line> ability,boolean cont){role=r;this.ability=ability;isContinuation=cont;badges=cont?Collections.emptyList():jinxes.getOrDefault(r.id,Collections.emptyList());titleLines=wrap(r.name+(cont?" (continued)":""),TEXT_W,size(),true);if(titleLines.isEmpty())titleLines.add(new Line());float used=titleLines.get(titleLines.size()-1).width,step=10f*scale;int first=Math.max(0,(int)((TEXT_W-used-4f*scale)/step)),more=Math.max(0,badges.size()-first),per=Math.max(1,(int)(TEXT_W/step));extraBadgeRows=(more+per-1)/per;titleHeight=(titleLines.size()+extraBadgeRows)*leading();bodyHeight=titleHeight+ability.size()*leading();height=Math.max(iconSize(),bodyHeight);}
    }
    RoleLayout layout(ScriptTools.RoleLine role){return new RoleLayout(role,wrap(role.ability,TEXT_W,size(),false),false);}
    List<RoleLayout> layoutTeam(List<ScriptTools.RoleLine> source,float maxRow){ArrayList<RoleLayout> out=new ArrayList<>();for(ScriptTools.RoleLine r:source){RoleLayout one=layout(r);if(one.height<=maxRow){out.add(one);continue;}List<Line> lines=one.ability;int cursor=0;boolean cont=false;while(cursor<lines.size()){RoleLayout sample=new RoleLayout(r,Collections.emptyList(),cont);int capacity=Math.max(1,(int)((maxRow-sample.titleHeight)/leading()));int end=Math.min(lines.size(),cursor+capacity);out.add(new RoleLayout(r,new ArrayList<>(lines.subList(cursor,end)),cont));cursor=end;cont=true;}}return out;}
    void row(RoleLayout row,float left,float top){float center=top+row.height*.5f;if(!row.isContinuation)drawIcon(row.role,left+(TEXT_OFF-iconSize())*.04f,center,iconSize());float tx=left+TEXT_OFF;float textTop=top+(row.height-row.bodyHeight)*.5f;float baseline=textTop+size()*.86f;int color=roleColor(row.role);float badgeStep=10f*scale;int b=0;
      for(int i=0;i<row.titleLines.size();i++){Line line=row.titleLines.get(i);drawLine(line,tx,baseline,size(),color);if(i==row.titleLines.size()-1){float bx=tx+line.width+4f*scale;while(b<row.badges.size()&&bx+badgeStep<=tx+TEXT_W){ScriptTools.RoleLine partner=byId.get(row.badges.get(b++));if(partner!=null)drawIcon(partner,bx,baseline-size()*.32f,8.6f*scale);bx+=badgeStep;}}baseline+=leading();}
      while(b<row.badges.size()){float bx=tx;while(b<row.badges.size()&&bx+badgeStep<=tx+TEXT_W){ScriptTools.RoleLine partner=byId.get(row.badges.get(b++));if(partner!=null)drawIcon(partner,bx,baseline-size()*.32f,8.6f*scale);bx+=badgeStep;}baseline+=leading();}
      for(Line line:row.ability){drawLine(line,tx,baseline,size(),palette.ink);baseline+=leading();}}
    float total(List<RoleLayout> rows){float v=0;for(RoleLayout r:rows)v+=r.height;return v+Math.max(0,rows.size()-1)*gap();}
    static final class Columns {final List<RoleLayout> left,right;final float height;Columns(List<RoleLayout> l,List<RoleLayout> r,float h){left=l;right=r;height=h;}}
    Columns columns(List<RoleLayout> rows){if(rows.size()<2)return new Columns(rows,Collections.emptyList(),total(rows));int preferred=rows.size()>=9?rows.size()/2:(rows.size()+1)/2,best=preferred;float bestScore=Float.MAX_VALUE;for(int i=1;i<rows.size();i++){float l=total(rows.subList(0,i)),r=total(rows.subList(i,rows.size())),score=Math.max(l,r)+Math.abs(l-r)*.05f+Math.abs(i-preferred)*.2f;if(score<bestScore-0.01f){bestScore=score;best=i;}}List<RoleLayout> l=rows.subList(0,best),r=rows.subList(best,rows.size());return new Columns(l,r,Math.max(total(l),total(r)));}
    float sectionHeight(Columns cols){return 11f*scale+cols.height+10.5f*scale;}
    void drawColumn(List<RoleLayout> rows,float left,float top,float sectionBody){if(rows.isEmpty())return;float extra=rows.size()>=5?Math.max(0,sectionBody-total(rows))/(rows.size()-1):0;float yy=top;for(RoleLayout r:rows){row(r,left,yy);yy+=r.height+gap()+extra;}}
    void divider(String label,float at){if(fancy&&!label.startsWith("CUSTOM SETUP")){rule(M,at,W-M,at,palette.gold,.55f);rule(0,at,FANCY_BORDER,at,borderLabelColor(),.55f);return;}float fs=7f;float tw=measure(label,serif,fs),right=W-M-16f,left=right-tw-13f;rule(M,at,W-M,at,palette.gold,.55f);RectF box=new RectF(left,at-6f,right,at+6f);paint.setStyle(Paint.Style.FILL);paint.setColor(palette.background);c.drawRoundRect(box,6f,6f,paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(palette.gold);paint.setStrokeWidth(.5f);c.drawRoundRect(box,6f,6f,paint);RectF inset=new RectF(box);inset.inset(1.1f,1.1f);paint.setStrokeWidth(.28f);c.drawRoundRect(inset,5f,5f,paint);paint.setStyle(Paint.Style.FILL);text(label,left+6.5f,at+2.6f,serif,fs,palette.gold);}
    void section(String label,Columns cols){divider(label,y);if(fancy)sidebarLabel(label,y,y+sectionHeight(cols));float top=y+11f*scale;drawColumn(cols.left,M,top,cols.height);drawColumn(cols.right,M+COL+GUTTER,top,cols.height);y+=sectionHeight(cols);}

    float badgeWidth(ScriptTools.RoleLine r){return 15f+measure(r.name,regular,8.5f)+6f;}
    float supportWidth(){float x=0;for(ScriptTools.RoleLine r:supporters)x+=badgeWidth(r);return x;}
    void header(){if(fancy){fancyHeader();return;}float usable=W-2*M,badgeW=pageIndex==1?supportWidth():0,available=usable;boolean badgesBelow=badgeW>usable*.48f; if(!badgesBelow&&badgeW>0)available-=badgeW+8f;
      float ts=18.0f,authorSize=10.0f;String by=author.isEmpty()?"":"by "+author;float titleWidth=measure(title,serif,ts),authorWidth=by.isEmpty()?0:measure(by,italic,authorSize)+11f;while(titleWidth+authorWidth>available&&ts>13){ts-=.5f;titleWidth=measure(title,serif,ts);}float baseline=35.5f;
      if(titleWidth+authorWidth<=available){text(title,M,baseline,serif,ts,palette.header);if(!by.isEmpty())text(by,M+titleWidth+11f,baseline,italic,authorSize,palette.header);y=52.7f;}
      else{List<String> titleParts=plainWrap(title,available,serif,ts);for(String part:titleParts){text(part,M,baseline,serif,ts,palette.header);baseline+=ts*1.06f;}if(!by.isEmpty()){for(String part:plainWrap(by,available,italic,authorSize)){text(part,M,baseline,italic,authorSize,palette.header);baseline+=authorSize*1.15f;}}y=Math.max(52.7f,baseline+4f);}
      if(pageIndex==1&&!supporters.isEmpty()){if(!badgesBelow){float bx=W-M-badgeW,cy=31f;for(ScriptTools.RoleLine r:supporters){drawIcon(r,bx,cy,13.5f);text(r.name,bx+17f,cy+3f,regular,8.5f,palette.support);bx+=badgeWidth(r);}}else{ArrayList<ScriptTools.RoleLine> line=new ArrayList<>();float rowW=0,cy=y+7f;for(ScriptTools.RoleLine r:supporters){float rw=badgeWidth(r);if(!line.isEmpty()&&rowW+rw>usable){drawSupportRow(line,rowW,cy);cy+=17f;line.clear();rowW=0;}line.add(r);rowW+=rw;}if(!line.isEmpty()){drawSupportRow(line,rowW,cy);cy+=17f;}y=cy+4f;}}
    }
    static int mix(int a,int b,float amount){return Color.rgb((int)(Color.red(a)*(1-amount)+Color.red(b)*amount),(int)(Color.green(a)*(1-amount)+Color.green(b)*amount),(int)(Color.blue(a)*(1-amount)+Color.blue(b)*amount));}
    /** Existing Pocket Grimoire grayscale paper stock and the bundled MIT print plate, tinted for export only. */
    static final class PaperSample{final int w,h;final int[] pixels;PaperSample(Bitmap b){w=b.getWidth();h=b.getHeight();pixels=new int[w*h];b.getPixels(pixels,0,w,0,0,w,h);b.recycle();}int gray(int x,int y){int v=pixels[Math.floorMod(y,h)*w+Math.floorMod(x,w)];return (Color.red(v)*3+Color.green(v)*6+Color.blue(v))/10;}}
    PaperSample paperSample(String asset){try(InputStream in=a.getAssets().open(asset)){Bitmap b=BitmapFactory.decodeStream(in);return b==null?null:new PaperSample(b);}catch(Exception e){return null;}}
    static int channel(int value){return Math.max(0,Math.min(255,value));}
    Bitmap weatheredPaper(){if(paperStock!=null)return paperStock;PaperSample fiber=paperSample("token/background-img.webp"),plate=paperSample("logo-material/clocktower-print.png");if(fiber==null&&plate==null)return null;
      int width=W*2,height=H*2;int[] pixels=new int[width*height];boolean amoled=palette.background==Color.BLACK;int base=palette.light?0xfff7eedb:palette.background;
      for(int yy=0;yy<height;yy++)for(int xx=0;xx<width;xx++){float grain=fiber==null?0:fiber.gray(xx,yy)-207f;float wear=plate==null?0:plate.gray(xx*plate.w/width,yy*plate.h/height)-229f;
        float edge=Math.max(0,1f-Math.min(Math.min(xx,width-1-xx),Math.min(yy,height-1-yy))/(float)Math.round(width*.055f));
        int delta=amoled?Math.max(0,Math.round(1f+grain*.5f+wear*.065f)):Math.round(grain*(palette.light?.92f:.75f)+wear*(palette.light?.21f:.115f)-edge*(palette.light?3f:1f));
        pixels[yy*width+xx]=Color.rgb(channel(Color.red(base)+delta),channel(Color.green(base)+delta),channel(Color.blue(base)+delta));}
      paperStock=Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888);return paperStock;
    }
    void drawFancyPaper(){Bitmap stock=weatheredPaper();if(stock!=null){paint.setShader(null);paint.setColor(Color.WHITE);paint.setAlpha(255);paint.setStyle(Paint.Style.FILL);c.drawBitmap(stock,null,new RectF(0,0,W,H),paint);}}
    int borderPigment(){return ScriptIdentity.ink(title,palette.light);}
    int borderBase(){return mix(borderPigment(),palette.background,.22f);}
    double luminance(int c){double[] channel={Color.red(c)/255.0,Color.green(c)/255.0,Color.blue(c)/255.0};for(int i=0;i<3;i++)channel[i]=channel[i]<=.04045?channel[i]/12.92:Math.pow((channel[i]+.055)/1.055,2.4);return channel[0]*.2126+channel[1]*.7152+channel[2]*.0722;}
    double contrast(int a,int b){double aa=luminance(a),bb=luminance(b);return (Math.max(aa,bb)+.05)/(Math.min(aa,bb)+.05);}
    int borderLabelColor(){int base=borderBase(),dark=0xff181018,cream=0xfffff0d4;return contrast(base,dark)>=contrast(base,cream)?dark:cream;}
    void patternedBorder(){int pigment=borderPigment(),base=borderBase();paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);paint.setColor(base);c.drawRect(0,0,FANCY_BORDER,H,paint);
      paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.7f);paint.setColor(mix(pigment,palette.header,.30f));for(int j=-24;j<H+28;j+=24){c.drawLine(0,j,FANCY_BORDER,j+24,paint);c.drawLine(0,j+24,FANCY_BORDER,j,paint);}paint.setColor(mix(pigment,palette.background,.40f));for(int j=8;j<H;j+=24){Path diamond=new Path();diamond.moveTo(FANCY_BORDER/2,j-5);diamond.lineTo(FANCY_BORDER/2+5,j);diamond.lineTo(FANCY_BORDER/2,j+5);diamond.lineTo(FANCY_BORDER/2-5,j);diamond.close();c.drawPath(diamond,paint);}paint.setStyle(Paint.Style.FILL);rule(FANCY_BORDER+1,0,FANCY_BORDER+1,H,palette.gold,.65f);}
    /** Team names are rotated inside the patterned Fancy sidebar, centered in their exact section. */
    void sidebarLabel(String full,float sectionTop,float sectionBottom){float room=Math.max(1,sectionBottom-sectionTop-12),fs=9.5f;String label=full.replace("CONTINUED","CONT.");while(fs>6.5f&&measure(label,bold,fs)>room)fs-=.25f;if(measure(label,bold,fs)>room&&label.contains(" · "))label=label.substring(0,label.indexOf(" · "));while(fs>5.5f&&measure(label,bold,fs)>room)fs-=.25f;
      float width=measure(label,bold,fs),centerX=FANCY_BORDER*.5f,centerY=(sectionTop+sectionBottom)*.5f;int ink=borderLabelColor();c.save();c.clipRect(0,sectionTop,FANCY_BORDER,sectionBottom);c.translate(centerX,centerY);c.rotate(-90);paint.setShader(null);paint.setAlpha(255);paint.setStyle(Paint.Style.FILL);paint.setColor(borderBase());c.drawRoundRect(new RectF(-width/2-3,-fs*.73f,width/2+3,fs*.73f),2,2,paint);style(bold,fs,ink);paint.setTextAlign(Paint.Align.CENTER);Paint.FontMetrics fm=paint.getFontMetrics();c.drawText(label,0,-(fm.ascent+fm.descent)/2,paint);paint.setTextAlign(Paint.Align.LEFT);c.restore();}
    Bitmap makeTitleArtwork(){
      if(titleArtwork!=null)return titleArtwork;
      java.util.concurrent.FutureTask<Bitmap> task=new java.util.concurrent.FutureTask<>(()->{
        // Identical skull-left horizontal wordmark to the Grimoire header, with the independently selected export theme.
        android.view.View v=ScriptIdentity.headerLogoForTheme(a,title,palette.light);
        int w=1000,h=255;v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
        Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);image.eraseColor(Color.TRANSPARENT);v.draw(new Canvas(image));
        int l=w,t=h,r=-1,b=-1;int[] row=new int[w];for(int yy=0;yy<h;yy++){image.getPixels(row,0,w,0,yy,w,1);for(int xx=0;xx<w;xx++)if((row[xx]>>>24)>8){l=Math.min(l,xx);r=Math.max(r,xx);t=Math.min(t,yy);b=Math.max(b,yy);}}if(r<0){image.recycle();return null;}Bitmap crop=Bitmap.createBitmap(image,l,t,r-l+1,b-t+1);if(crop!=image)image.recycle();return crop;
      });
      try{if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())task.run();else a.runOnUiThread(task);titleArtwork=task.get(8,java.util.concurrent.TimeUnit.SECONDS);return titleArtwork;}catch(Exception e){task.cancel(false);return null;}
    }
    void fancyHeader(){float usable=W-2*M,badgeW=pageIndex==1?supportWidth():0;boolean badgesBelow=badgeW>usable*.48f;float available=usable-(badgesBelow||badgeW==0?0:badgeW+8f);
      Bitmap logo=makeTitleArtwork();float top=14f,logoH=72f,logoW=Math.min(available,320f);boolean authorPlaced=false;if(logo!=null){float f=Math.min(logoW/logo.getWidth(),logoH/logo.getHeight());float dw=logo.getWidth()*f,dh=logo.getHeight()*f;paint.setColor(Color.WHITE);paint.setAlpha(255);paint.setShader(null);c.drawBitmap(logo,null,new RectF(M,top,M+dw,top+dh),paint);y=top+dh+5;
        String by="by "+author;if(!author.isEmpty()&&dw+12f+measure(by,italic,10f)<=available){text(by,M+dw+12f,Math.max(top+11f,top+dh-2f),italic,10f,palette.header);authorPlaced=true;}
      }else{float baseline=31f;for(String part:plainWrap(title,available,serif,18f)){text(part,M,baseline,serif,18f,palette.header);baseline+=20f;}y=baseline;}
      if(!author.isEmpty()&&!authorPlaced){for(String part:plainWrap("by "+author,available,italic,10f)){text(part,M,y+9f,italic,10f,palette.header);y+=12f;}y+=2f;}y=Math.max(64f,y+5f);
      if(pageIndex==1&&!supporters.isEmpty()){if(!badgesBelow){float bx=W-M-badgeW,cy=31f;for(ScriptTools.RoleLine r:supporters){drawIcon(r,bx,cy,13.5f);text(r.name,bx+17f,cy+3f,regular,8.5f,palette.support);bx+=badgeWidth(r);}}else{ArrayList<ScriptTools.RoleLine> line=new ArrayList<>();float rowW=0,cy=y+7f;for(ScriptTools.RoleLine r:supporters){float rw=badgeWidth(r);if(!line.isEmpty()&&rowW+rw>usable){drawSupportRow(line,rowW,cy);cy+=17f;line.clear();rowW=0;}line.add(r);rowW+=rw;}if(!line.isEmpty()){drawSupportRow(line,rowW,cy);cy+=17f;}y=cy+4f;}}
    }
    void drawSupportRow(List<ScriptTools.RoleLine> line,float rowW,float cy){float bx=W-M-rowW;for(ScriptTools.RoleLine r:line){drawIcon(r,bx,cy,13.5f);text(r.name,bx+17f,cy+3,regular,8.5f,palette.support);bx+=badgeWidth(r);}}
    List<String> plainWrap(String value,float available,Typeface face,float font){ArrayList<String> out=new ArrayList<>();StringBuilder current=new StringBuilder();for(String word:value.trim().split("\\s+")){if(word.isEmpty())continue;String add=current.length()==0?word:" "+word;if(current.length()>0&&measure(current+add,face,font)>available){out.add(current.toString());current.setLength(0);add=word;}if(measure(add,face,font)>available){for(int i=0;i<word.length();){int cp=word.codePointAt(i);String ch=new String(Character.toChars(cp));if(current.length()>0&&measure(current+ch,face,font)>available){out.add(current.toString());current.setLength(0);}current.append(ch);i+=Character.charCount(cp);}}else current.append(add);}if(current.length()>0)out.add(current.toString());return out;}
    void beginPage(){pageIndex++;if(doc!=null){page=doc.startPage(new PdfDocument.PageInfo.Builder(W,H,pageIndex).create());c=page.getCanvas();}else{recording=new Picture();c=recording.beginRecording(W,H);}}
    void endPage(){if(doc!=null){doc.finishPage(page);page=null;}else{recording.endRecording();previewPages.add(recording);recording=null;}c=null;}
    void start(){beginPage();c.drawColor(palette.background);if(fancy){drawFancyPaper();patternedBorder();}header();pageStartY=y;}
    void finish(){text("© Steven Medway, bloodontheclocktower.com",M,FOOTER,regular,8.5f,palette.muted);String note="* Not the first night";text(note,W-M-measure(note,regular,8.5f),FOOTER,regular,8.5f,palette.muted);endPage();}
    void next(){finish();start();}
    List<ScriptTools.RoleLine> team(String name){ArrayList<ScriptTools.RoleLine> list=new ArrayList<>();for(ScriptTools.RoleLine r:roles)if(r.team.equals(name))list.add(r);return list;}
    float estimateMain(){float result=0;for(int i=0;i<4;i++){List<ScriptTools.RoleLine> t=team(TEAMS[i]);if(t.isEmpty())continue;result+=sectionHeight(columns(layoutTeam(t,650)));}return result;}
    void fitMain(){// Only reduce enough to keep ordinary full scripts on one sheet; never sacrifice legibility.
       float floor=fancy?.87f:.91f;for(float s=1f;s>=floor;s-=.015f){scale=s;if(y+estimateMain()<=LIMIT)return;}scale=floor;
    }
    void teamSection(String label,List<ScriptTools.RoleLine> source){if(source.isEmpty())return;List<RoleLayout> rows=layoutTeam(source,Math.max(leading()*3,LIMIT-pageStartY-25f*scale));int start=0;boolean continued=false;while(start<rows.size()){
      int end=start;Columns best=null;for(int i=start+1;i<=rows.size();i++){Columns candidate=columns(rows.subList(start,i));if(y+sectionHeight(candidate)<=LIMIT){best=candidate;end=i;}else if(i>start+2)break;}
      if(best==null){if(y>pageStartY+1){next();continue;}best=columns(rows.subList(start,start+1));end=start+1;}
      section(label+(continued?"  ·  CONTINUED":""),best);start=end;continued=true;if(start<rows.size())next();}}
    void setupRules(JSONArray rules){if(rules==null||rules.length()==0)return;boolean first=true;for(int i=0;i<rules.length();i++){List<Line> lines=wrap(rules.optString(i),W-M*2-4,size(),false);if(lines.isEmpty())continue;for(Line line:lines){if(first||y+leading()+7>LIMIT){if(y+leading()+26>LIMIT)next();divider(first?"CUSTOM SETUP":"CUSTOM SETUP  ·  CONTINUED",y);y+=17f*scale;first=false;}drawLine(line,M,y+size()*.86f,size(),palette.ink);y+=leading();}y+=gap();}}
    /** Number of additional PDF pages required for the logo on a physical sheet's reverse. */
    static int printExtraPages(int contentPages){if(contentPages<1)throw new IllegalArgumentException("Content pages required");return (contentPages&1)==1?1:2;}
    /** Complementary muted chroma: opposite the actual script's stable identity, never device accent. */
    static int reversePigment(String name){
      float[] hsv=new float[3];Color.colorToHSV(ScriptIdentity.color(name),hsv);
      hsv[0]=(hsv[0]+180f)%360f;hsv[1]=Math.min(.56f,Math.max(.34f,hsv[1]*.74f));hsv[2]=.62f;
      return Color.HSVToColor(hsv);
    }
    /** The full (not header) shared title renderer, square design canvas. At maximum printed
     * width, 1700 px gives ~249 dpi. Transparent artwork is cropped once before fitting. */
    Bitmap fullCoverLogo(){
      int side=1700;Bitmap full=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);
      full.eraseColor(Color.TRANSPARENT);
      ScriptIdentity.LogoSpec spec=new ScriptIdentity.LogoSpec(a,title,false,false,0);
      new ScriptIdentity.Renderer(a,spec).draw(new Canvas(full),side,side,true);
      int left=side,right=-1,top=side,bottom=-1;int[] row=new int[side];
      for(int yy=0;yy<side;yy++){full.getPixels(row,0,side,0,yy,side,1);for(int xx=0;xx<side;xx++)if((row[xx]>>>24)>0){left=Math.min(left,xx);right=Math.max(right,xx);top=Math.min(top,yy);bottom=Math.max(bottom,yy);}}
      if(right<0||bottom<0){full.recycle();throw new IllegalStateException("Could not generate the script cover logo");}
      Bitmap result=Bitmap.createBitmap(full,left,top,right-left+1,bottom-top+1);if(result!=full)full.recycle();return result;
    }
    /** Ink-friendly colored cover on ordinary A4 printers: unprinted outer margin, warm
     * complement tint, restrained original texture, repeating lozenges and a fine double rule.
     * The center gradually lightens behind the logo. No separate logo art or screenshot. */
    void reverseStock(){
      int pigment=reversePigment(title),base=mix(0xfffffcf4,pigment,.17f),central=mix(0xfffffcf4,pigment,.07f);
      RectF bounds=new RectF(M,M,W-M,H-M);
      paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);
      paint.setShader(new RadialGradient(W*.5f,H*.5f,H*.61f,new int[]{central,base},new float[]{.18f,1},Shader.TileMode.CLAMP));c.drawRect(bounds,paint);paint.setShader(null);
      // Existing authorized paper and MIT print-plate reduced to a low-density seamless stock mask.
      PaperSample fiber=paperSample("token/background-img.webp"),plate=paperSample("logo-material/clocktower-print.png");
      if(fiber!=null||plate!=null){
        int size=192;int[] texture=new int[size*size];int shade=mix(pigment,0xff443627,.20f);
        for(int yy=0;yy<size;yy++)for(int xx=0;xx<size;xx++){
          float grain=fiber==null?0:(fiber.gray(xx,yy)-207f)*.15f;
          float wear=plate==null?0:(plate.gray(xx*plate.w/size,yy*plate.h/size)-229f)*.10f;
          int alpha=Math.max(0,Math.min(20,Math.round(Math.abs(grain+wear))));
          int rgb=grain+wear<0?shade:0xffffff;texture[yy*size+xx]=(alpha<<24)|(rgb&0xffffff);
        }
        Bitmap material=Bitmap.createBitmap(texture,size,size,Bitmap.Config.ARGB_8888);
        BitmapShader shader=new BitmapShader(material,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
        Matrix m=new Matrix();m.setScale(.63f,.63f);shader.setLocalMatrix(m);paint.setShader(shader);paint.setAlpha(210);c.drawRect(bounds,paint);paint.setShader(null);paint.setAlpha(255);
      }
      // Repeated lattice, the same diamond language as the Fancy roster sidebar, at a
      // larger print scale. Center loses pattern contrast so the title remains dominant.
      c.save();c.clipRect(bounds);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.65f);
      int line=mix(base,pigment,.16f);float step=38f;
      for(float yy=M-step;yy<=H-M+step;yy+=step)for(float xx=M-step;xx<=W-M+step;xx+=step){
        float d=(float)Math.hypot((xx-W*.5f)/(W*.5f),(yy-H*.5f)/(H*.5f));paint.setColor(line);paint.setAlpha(Math.round(75+100*Math.min(1,d)));
        Path diamond=new Path();diamond.moveTo(xx,yy-step*.5f);diamond.lineTo(xx+step*.5f,yy);diamond.lineTo(xx,yy+step*.5f);diamond.lineTo(xx-step*.5f,yy);diamond.close();c.drawPath(diamond,paint);
        float small=step*.095f;Path detail=new Path();detail.moveTo(xx,yy-small);detail.lineTo(xx+small,yy);detail.lineTo(xx,yy+small);detail.lineTo(xx-small,yy);detail.close();c.drawPath(detail,paint);
      }c.restore();paint.setStyle(Paint.Style.STROKE);paint.setAlpha(255);paint.setColor(mix(pigment,0xffffffff,.38f));paint.setStrokeWidth(1.15f);c.drawRect(bounds,paint);
      RectF inner=new RectF(bounds);inner.inset(6f,6f);paint.setColor(mix(pigment,0xffffffff,.57f));paint.setStrokeWidth(.5f);c.drawRect(inner,paint);paint.setStyle(Paint.Style.FILL);paint.setShader(null);
    }
    /** A cover is always an even-numbered PDF page (back of a duplex physical sheet).
     * If the roster needs 2, 4, ... pages, insert one intentionally blank front first. */
    void appendPrintReverse(){
      if(printExtraPages(pageIndex)==2){beginPage();c.drawColor(Color.WHITE);endPage();}
      beginPage();c.drawColor(Color.WHITE);if(fancy)reverseStock();
      Bitmap logo=fullCoverLogo();
      // Full square lockup, never the horizontal header or a portrait reflow.
      // Square destination centred on the physical page, as large as the printable
      // width permits. The transparent-cropped ink remains proportionate and centred.
      float inset=fancy?M+12f:M,coverSide=Math.min(W,H)-inset*2f;
      float fit=coverSide/Math.max(logo.getWidth(),logo.getHeight());
      float dw=logo.getWidth()*fit,dh=logo.getHeight()*fit;
      paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setAlpha(255);paint.setColorFilter(null);
      c.drawBitmap(logo,null,new RectF((W-dw)*.5f,(H-dh)*.5f,(W+dw)*.5f,(H+dh)*.5f),paint);
      endPage();
    }
    void drawAll(JSONObject meta){start();fitMain();for(int i=0;i<4;i++)teamSection(LABELS[i],team(TEAMS[i]));for(int i=4;i<TEAMS.length;i++)teamSection(LABELS[i],team(TEAMS[i]));setupRules(meta.optJSONArray("bootlegger"));finish();if(print)appendPrintReverse();}
    byte[] write(JSONObject meta)throws IOException{drawAll(meta);ByteArrayOutputStream out=new ByteArrayOutputStream();doc.writeTo(out);return out.toByteArray();}
}
