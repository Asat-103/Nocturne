package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Native artwork picker and full-size attached reveal, using production backup
 * and retained nested-sheet paths. No external downloads are required. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class InfoArtworkAlpha11Spec {
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.data.customInfo=new JSONArray();a.data.verticalInfoTokens=true;
        a.data.players.clear();a.data.players.add(new GrimoireData.Player("Seat A","chef","chef",false));
        a.showBoard();layout(a,null);return a;
    }
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));}
    private View layout(MainActivity a,Dialog dialog){
        View v=dialog==null?a.getWindow().getDecorView():dialog.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(dialog!=null){WindowManager.LayoutParams p=dialog.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    private View current(MainActivity a){idle();layout(a,a.sheet);layout(a,a.sheet);Assert.assertNotNull(a.sheetBody);return a.sheetBody;}
    private View desc(View v,String name){
        if(v.getContentDescription()!=null&&name.contentEquals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=desc(g.getChildAt(i),name);if(result!=null)return result;}return null;
    }
    private View text(View v,String name){
        if(v instanceof TextView t&&(name.contentEquals(t.getText())||(t.isClickable()&&t.getText().toString().endsWith(name))))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=text(g.getChildAt(i),name);if(result!=null)return result;}return null;
    }
    private EditText field(View v,String hint){
        if(v instanceof EditText t&&hint.contentEquals(t.getHint()))return t;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){EditText result=field(g.getChildAt(i),hint);if(result!=null)return result;}return null;
    }
    private void tap(View v){Assert.assertNotNull(v);while(!v.isClickable()&&v.getParent() instanceof View p)v=p;Assert.assertTrue("Click failed: "+v.getClass().getName(),v.performClick());idle();}
    private void snap(View v,String name){
        String output=System.getProperty("probe.output");if(output==null)return;
        Bitmap image=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(image));
        File dir=new File(output);dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,f);}catch(IOException e){throw new AssertionError(e);}finally{image.recycle();}
    }
    private void choose(MainActivity a,boolean back,String id){
        View editor=current(a);
        if(back&&!editor.findViewWithTag("info-reverse-artwork").isShown()){tap(editor.findViewWithTag("info-reverse-toggle"));editor=current(a);}
        tap(editor.findViewWithTag(back?"info-reverse-artwork":"info-front-artwork"));
        View picker=current(a);if(!back&&"eye".equals(id))snap(layout(a,a.sheet),"info-artwork-picker");tap(picker.findViewWithTag("info-art-option:"+id));
    }
    private int inkPixels(View view){
        Assert.assertTrue(view.getWidth()>0&&view.getHeight()>0);
        Bitmap raster=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(raster));
        int[] p=new int[raster.getWidth()*raster.getHeight()];raster.getPixels(p,0,raster.getWidth(),0,0,raster.getWidth(),raster.getHeight());
        int count=0;for(int c:p)if(Color.alpha(c)>16)count++;raster.recycle();return count;
    }
    @Test public void createEditAndOfflinePersistence() throws Exception{
        MainActivity a=app();
        Assert.assertEquals("Twelve curated plates plus automatic/none",14,InfoEngraving.choices().size());
        TokenStudio.showHub(a,a.data);
        View hub=current(a);tap(desc(hub,"Add custom info token"));View editor=current(a);
        Assert.assertTrue(field(editor,"Front").isShown());Assert.assertFalse(field(editor,"Reverse (optional)").isShown());Assert.assertFalse(editor.findViewWithTag("info-reverse-artwork").isShown());
        snap(editor,"info-editor-collapsed");
        field(editor,"Front").setText("Choose now");tap(editor.findViewWithTag("info-reverse-toggle"));editor=current(a);
        Assert.assertTrue(field(editor,"Reverse (optional)").isShown());field(editor,"Reverse (optional)").setText("Well done");
        snap(editor,"info-editor-expanded");tap(editor.findViewWithTag("info-reverse-toggle"));editor=current(a);
        Assert.assertFalse(field(editor,"Reverse (optional)").isShown());Assert.assertEquals("Well done",field(editor,"Reverse (optional)").getText().toString());
        choose(a,false,"eye");editor=current(a);
        Assert.assertEquals("Choose now",field(editor,"Front").getText().toString());
        Assert.assertEquals("Artwork: eye",editor.findViewWithTag("info-custom-preview-art").getContentDescription());
        choose(a,true,"pray");editor=current(a);
        Assert.assertEquals("Well done",field(editor,"Reverse (optional)").getText().toString());
        Assert.assertEquals("Artwork: pray",editor.findViewWithTag("info-custom-preview-art").getContentDescription());
        tap(text(editor,"Save"));hub=current(a);
        JSONArray card=a.data.customInfo.getJSONArray(0);
        Assert.assertEquals(5,card.length());Assert.assertEquals("eye",TokenStudio.artworkId(card,false));Assert.assertEquals("pray",TokenStudio.artworkId(card,true));
        Assert.assertEquals("auto",TokenStudio.artworkId(new JSONArray().put("Legacy").put(""),false));
        Assert.assertEquals("auto",TokenStudio.artworkId(new JSONArray().put("Legacy").put("").put(4),true));
        Assert.assertEquals(4,TokenStudio.swatchIndex(new JSONArray().put("Legacy").put("").put(4)));
        tap(desc(hub,"Manage Choose now"));Dialog menu=ShadowDialog.getLatestDialog();tap(text(menu.getWindow().getDecorView(),"Edit"));editor=current(a);choose(a,false,"compass");editor=current(a);
        tap(text(editor,"Save"));hub=current(a);
        Assert.assertEquals("compass",a.data.customInfo.getJSONArray(0).getString(3));
        Assert.assertEquals("pray",a.data.customInfo.getJSONArray(0).getString(4));
        a.data.validateBackup(a.data.fullJson());a.data.save();
        GrimoireData recovered=new GrimoireData(a);Assert.assertEquals("compass",recovered.customInfo.getJSONArray(0).getString(3));
        Assert.assertEquals("pray",recovered.customInfo.getJSONArray(0).getString(4));
        JSONObject invalid=a.data.fullJson();invalid.getJSONArray("customInfo").getJSONArray(0).put(3,"../private");
        try{a.data.validateBackup(invalid);Assert.fail("Invalid traversal artwork ID accepted");}catch(IllegalArgumentException expected){Assert.assertEquals("Invalid information token",expected.getMessage());}
        a.finish();
    }
    @Test public void attachedArtworkHasDedicatedSizeAndFlips()throws Exception{
        MainActivity a=app();
        TokenReveal.present(a,a.data,"Choose now","Well done",Arrays.asList("chef","monk","washerwoman"),TokenStudio.INFO_SWATCHES[1],"eye","pray");
        idle();Dialog dialog=ShadowDialog.getLatestDialog();View root=layout(a,dialog);root=layout(a,dialog);
        View artwork=root.findViewWithTag("info-reveal-artwork");
        Assert.assertNotNull(artwork);Assert.assertTrue("Attachment art region not a sliver",artwork.getHeight()>=a.dp(96));
        Assert.assertEquals("Artwork: eye",artwork.getContentDescription());int front=inkPixels(artwork);
        Assert.assertTrue("Selected eye ink rendered offline",front>50);snap(root,"info-attached-artwork");
        tap(desc(root,"Flip info token"));root=layout(a,dialog);root=layout(a,dialog);
        artwork=root.findViewWithTag("info-reveal-artwork");Assert.assertEquals("Artwork: pray",artwork.getContentDescription());
        Assert.assertTrue("Reverse remains large and visible",artwork.getHeight()>=a.dp(96)&&inkPixels(artwork)>50);snap(root,"info-reverse-artwork");
        a.closePrivateOverlay();a.finish();
    }
    @Test public void automaticArtworkRespectsTheDifferentGestures(){
        Assert.assertEquals("grasp",InfoEngraving.automatic("This character selected you"));
        Assert.assertEquals("hands",InfoEngraving.automatic("Did you vote today?"));
        Assert.assertEquals("hands",InfoEngraving.automatic("Did you nominate today?"));
        Assert.assertEquals("ink_question",InfoEngraving.automatic("Use your ability?"));
    }
    @Test public void reversibleCornerMarkDoesNotChangeMessageText(){
        MainActivity a=app();
        Bitmap one=Bitmap.createBitmap(180,320,Bitmap.Config.ARGB_8888);
        Bitmap two=Bitmap.createBitmap(180,320,Bitmap.Config.ARGB_8888);
        android.graphics.drawable.Drawable d=TokenStudio.physicalCard(a,0xff174e7a,false,"",false,"none",false);
        android.graphics.drawable.Drawable r=TokenStudio.physicalCard(a,0xff174e7a,false,"",false,"none",true);
        d.setBounds(0,0,180,320);r.setBounds(0,0,180,320);d.draw(new Canvas(one));r.draw(new Canvas(two));
        int changed=0;for(int y=0;y<50;y++)for(int x=0;x<50;x++)if(one.getPixel(x,y)!=two.getPixel(x,y))changed++;
        Assert.assertTrue("Reversible icon is visible in the top-left",changed>40);
        Assert.assertEquals("Lower half of the surface unchanged",one.getPixel(90,250),two.getPixel(90,250));
        one.recycle();two.recycle();a.finish();
    }
    @Test public void everyCatalogueChoiceResolvesOffline(){
        MainActivity a=app();Set<String> ids=new HashSet<>();int images=0;
        for(InfoEngraving.Choice choice:InfoEngraving.choices()){
            String id=choice.getId();Assert.assertTrue("Unique artwork ID",ids.add(id));
            if("auto".equals(id)||"none".equals(id))continue;
            String path=InfoEngraving.assetPath(id);Assert.assertNotNull(id,path);
            Bitmap art=a.data.image(path);Assert.assertNotNull("Bundled "+id,art);
            int pixels=0,transparent=0;
            for(int y=0;y<art.getHeight();y+=Math.max(1,art.getHeight()/24)){
                for(int x=0;x<art.getWidth();x+=Math.max(1,art.getWidth()/24)){
                    int alpha=Color.alpha(art.getPixel(x,y));if(alpha>32)pixels++;if(alpha<8)transparent++;
                }
            }
            Assert.assertTrue("Visible ink "+id,pixels>5);
            Assert.assertTrue("Clear paper background "+id,transparent>5);
            for(int x=0;x<art.getWidth();x++){Assert.assertEquals(0,Color.alpha(art.getPixel(x,0)));Assert.assertEquals(0,Color.alpha(art.getPixel(x,art.getHeight()-1)));}
            for(int y=0;y<art.getHeight();y++){Assert.assertEquals(0,Color.alpha(art.getPixel(0,y)));Assert.assertEquals(0,Color.alpha(art.getPixel(art.getWidth()-1,y)));}
            Assert.assertTrue("Readable native plate dimensions",Math.max(art.getWidth(),art.getHeight())>=180&&Math.min(art.getWidth(),art.getHeight())>=100);
            images++;
        }
        Assert.assertEquals("Twelve curated plates",12,images);
        System.out.println("Offline info artwork choices: "+images);
        a.finish();
    }
    @Test public void retiredChoicesDoNotReappearOrCorruptSaves()throws Exception{
        MainActivity a=app();
        Set<String> retired=Set.of("question","exclamation","plus","minus","star","cross","danger","horns","thumb-up","thumb-down","point","fist","stop","sun","moon","hourglass","skull");
        for(String id:retired){
            Assert.assertNull(InfoEngraving.assetPath(id));
            Assert.assertEquals("none",InfoEngraving.normalizeChoice(id));
            JSONArray card=new JSONArray().put("Legacy message").put("").put(1).put(id).put("auto");
            Assert.assertEquals("none",TokenStudio.artworkId(card,false));Assert.assertEquals(id,card.getString(3));
            a.data.customInfo.put(card);
        }
        a.data.validateBackup(a.data.fullJson());a.data.save();
        Assert.assertEquals(retired.size(),new GrimoireData(a).customInfo.length());
        a.finish();
    }
    @Test public void inlineStyleAndIndependentInfoOrderingPersist()throws Exception{
        MainActivity a=app();
        String phrase="**Important** and *secret*; __choose__";
        Assert.assertEquals("Important and secret; choose",InfoTextStyle.plain(phrase));
        android.text.Spanned styled=(android.text.Spanned)InfoTextStyle.styled(phrase);
        Assert.assertEquals(2,styled.getSpans(0,styled.length(),android.text.style.StyleSpan.class).length);
        Assert.assertEquals(1,styled.getSpans(0,styled.length(),android.text.style.UnderlineSpan.class).length);
        Assert.assertEquals("<script>alert(1)</script>",InfoTextStyle.plain("<script>alert(1)</script>"));
        a.data.customInfo.put(new JSONArray().put(phrase).put("").put(1).put("minion").put("none"));
        List<String> initial=InfoTokenOrdering.reconcile(Collections.emptyList(),TokenStudio.UPSTREAM_MESSAGES.length,1);
        a.data.infoTokenOrder=new ArrayList<>(InfoTokenOrdering.move(initial,"custom:0","builtin:0"));
        Assert.assertEquals("custom:0",a.data.infoTokenOrder.get(0));
        a.data.validateBackup(a.data.fullJson());a.data.save();GrimoireData restored=new GrimoireData(a);
        Assert.assertEquals("custom:0",restored.infoTokenOrder.get(0));
        Assert.assertEquals(phrase,restored.customInfo.getJSONArray(0).getString(0));
        Assert.assertEquals(List.of("builtin:0","custom:0"),InfoTokenOrdering.deleted(List.of("custom:0","builtin:0","custom:1"),0));
        a.finish();
    }
    private View townInk(View v){
        if(v instanceof TownMeetupMark)return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=townInk(g.getChildAt(i));if(found!=null)return found;}
        return null;
    }
    @Test public void townArtworkRendersOnActualLanding(){
        MainActivity a=app();a.navigateHomeTab(5);idle();View root=layout(a,null);root=layout(a,null);
        View ink=townInk(root);Assert.assertNotNull("Historical town view",ink);
        Assert.assertTrue("Village drawn with real ink pixels",inkPixels(ink)>100);
        snap(root,"town-village-landing");a.finish();
    }
}
