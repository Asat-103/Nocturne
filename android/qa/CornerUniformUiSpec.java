package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;import android.graphics.drawable.*;import android.view.*;import android.widget.*;
import java.lang.reflect.Field;import java.util.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.RobolectricTestRunner;import org.robolectric.annotation.*;
/** Ordinary surfaces must remain uniform wherever a sheet/row happens to be
 * mounted; only call-site explicit joined edges are allowed to be mixed. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CornerUniformUiSpec extends Visual {
 int uniform,joined;
 void inspectDrawable(Drawable d,String label,Field explicit,Set<Drawable> seen)throws Exception{
  if(d==null||!seen.add(d))return;
  if(d instanceof CornerSurface c){
   float[] r=c.getCornerRadii();
   if(r!=null){boolean mixed=false;for(int i=1;i<8;i++)mixed|=Math.abs(r[0]-r[i])>.01f;
    if(mixed){Assert.assertNotNull("unexpected inherited mixed corner: "+label,explicit.get(c));joined++;}else uniform++;
   }else uniform++;
  }
  if(d instanceof LayerDrawable l)for(int i=0;i<l.getNumberOfLayers();i++)inspectDrawable(l.getDrawable(i),label,explicit,seen);
 }
 void inspect(View v,Field explicit,Set<Drawable> seen)throws Exception{
  String label=v.getClass().getSimpleName()+" "+String.valueOf(v.getContentDescription())+" "+String.valueOf(v.getTag());
  inspectDrawable(v.getBackground(),label,explicit,seen);
  if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)inspect(group.getChildAt(i),explicit,seen);
 }
 void check(MainActivity a,String name)throws Exception{
  View v=surf(a);Bitmap raster=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(raster));raster.recycle();
  Field field=CornerSurface.class.getDeclaredField("explicit");field.setAccessible(true);
  int before=uniform;
  inspect(v,field,Collections.newSetFromMap(new IdentityHashMap<>()));
  Assert.assertTrue("No native surfaces discovered "+name,uniform>before);
  shot(a,name);
 }
 void exercise(String prefix,String shape,String theme)throws Exception{
  MainActivity a=launch(theme,100);a.data.cornerStyle=shape;
  for(int tab:new int[]{0,1,4,5,6}){
   a.currentHomeTab=tab;a.scriptsSaved=true;a.settingsRoute="";a.showHome();check(a,prefix+"-tab"+tab);
  }
  CharacterPanel.show(a,a.data.role("soldier"),"Add to draft",()->{});check(a,prefix+"-character");a.dismissUserSheet();
  a.data.resetGame();a.data.players.add(new GrimoireData.Player("one","chef","chef",false));a.showBoard();check(a,prefix+"-grim");a.openPlayer(0);check(a,prefix+"-player");a.dismissUserSheet();
  System.out.println(prefix+" uniform surface objects "+uniform+" explicitly joined "+joined);
 }
 @Test public void ordinaryPhoneSurfaces()throws Exception{exercise("phone","rounded","dark");}
 @Test @Config(qualifiers="w320dp-h640dp-mdpi") public void ordinaryNarrowSurfaces()throws Exception{exercise("narrow","pill","light");}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void ordinaryTabletSurfaces()throws Exception{exercise("tablet","soft","dark");}
}
