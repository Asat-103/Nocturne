package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import java.security.*;import java.nio.*;import java.nio.file.Files;import java.nio.file.Path;import java.time.Duration;import java.util.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class DesignPrimitivesParity {
 static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
 static void ints(MessageDigest md,int... nums){ByteBuffer bb=ByteBuffer.allocate(nums.length*4);for(int n:nums)bb.putInt(n);md.update(bb.array());}
 static void bitmap(MessageDigest md,Bitmap b){int[] px=new int[b.getWidth()*b.getHeight()];b.getPixels(px,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());ints(md,b.getWidth(),b.getHeight());ints(md,px);}
 void verify(String key,String digest)throws Exception{Path p=Path.of(System.getProperty("probe.output"),key+".sha");Files.createDirectories(p.getParent());Files.writeString(p,digest+"\n");String reference=System.getProperty("design.reference");if(reference!=null)Assert.assertEquals(key,Files.readString(Path.of(reference,key+".sha")).trim(),digest);System.out.println(key+" "+digest);}
 @Test public void allMaterialPaletteAndAssets()throws Exception{
   MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
   MessageDigest md=MessageDigest.getInstance("SHA-256");
   for(String tex:new String[]{"grain","none","paper","leather"})for(boolean light:new boolean[]{false,true})ints(md,AppearanceDesign.sample(tex,light));
   for(String theme:new String[]{"dark","light","midnight"})for(String bg:AppearanceDesign.BACKGROUNDS){
      ints(md,AppearanceDesign.backgroundRoles(theme,bg));for(String accent:AppearanceDesign.ACCENTS){int c=AppearanceDesign.accentFor(a,accent,theme,bg);ints(md,c,AppearanceDesign.onAccent(c));}
   }
   for(int i=-20;i<300;i+=7)for(int j=-10;j<120;j+=3)ints(md,AppearanceDesign.alpha(i,j));
   AssetBitmapCache cache=new AssetBitmapCache(a.getAssets());
   String[] all=a.getAssets().list("characters");Arrays.sort(all);
   int count=0;for(String f:all){if(!f.endsWith(".png")&&!f.endsWith(".webp"))continue;String path="characters/"+f;Bitmap bmp=cache.original(path);if(bmp==null)continue;for(int size:new int[]{32,64,96,160})bitmap(md,cache.display(path,size));if(++count==8)break;}
   Assert.assertTrue(count>=8);Assert.assertNull(cache.original("missing-fixture.png"));Assert.assertTrue(cache.originalBytes()<=AssetBitmapCache.ORIGINAL_LIMIT);Assert.assertTrue(cache.displayBytes()<=AssetBitmapCache.DISPLAY_LIMIT);
   for(String font:AppearanceDesign.BODY_FONTS){ints(md,AppTypography.body(a,font).getStyle(),AppTypography.bold(a,font).getStyle());}
   Assert.assertEquals(AppTypography.body(a,"Goudy"),AppTypography.body(a,"Literata"));
   verify("design-data",hex(md.digest()));
 }
 @Test public void steppedSliderDotsStayWithinRoundCaps(){
   for(float width:new float[]{80,180,320,610})for(float inset:new float[]{3,4.5f,9}){
      float l=12,r=l+width;
      Assert.assertEquals(l+inset,SliderStyle.stopPosition(l,r,0,14,inset),0.01f);
      Assert.assertEquals(r-inset,SliderStyle.stopPosition(l,r,14,14,inset),0.01f);
      Assert.assertEquals((l+r)/2,SliderStyle.stopPosition(l,r,7,14,inset),0.01f);
      float previous=l;for(int i=0;i<=14;i++){
         float x=SliderStyle.stopPosition(l,r,i,14,inset);
         Assert.assertTrue(x>=previous&&x>=l+inset-0.01f&&x<=r-inset+0.01f);
         if(i>0)Assert.assertEquals((width-2*inset)/14f,x-previous,0.01f);previous=x;
      }
   }
 }
 @Test public void nativeSliderAndSegments()throws Exception {
   MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
   MessageDigest md=MessageDigest.getInstance("SHA-256");
   for(String mode:new String[]{"dark","light","midnight"}){a.data.theme=mode;a.applyTheme();
      FrameLayout frame=new FrameLayout(a);a.setContentView(frame);
      final ArrayList<Integer> changed=new ArrayList<>();AnimatedSegments seg=new AnimatedSegments(a,new String[]{"One","Two","Three"},new String[]{"home","book-open","settings"},0,changed::add);frame.addView(seg,new FrameLayout.LayoutParams(330,64));frame.measure(View.MeasureSpec.makeMeasureSpec(330,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(180,View.MeasureSpec.EXACTLY));frame.layout(0,0,330,180);seg.layout(0,0,330,64);
      for(int i=0;i<3;i++){seg.setSelectedIndex(i,false);Bitmap b=Bitmap.createBitmap(330,64,Bitmap.Config.ARGB_8888);seg.draw(new Canvas(b));bitmap(md,b);Assert.assertEquals(i,seg.selectedIndex());}
      seg.getChildAt(0).performClick();Assert.assertEquals(List.of(0),changed);Assert.assertEquals(0f,seg.indicatorPosition(),0f);
      seg.setLabel(1,"Two changed");Assert.assertTrue(((TextView)seg.getChildAt(1)).getText().toString().contains("Two changed"));
      Bitmap b=Bitmap.createBitmap(160,70,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
      SliderStyle.drawTrack(a,c,20,140,35,MainActivity.GOLD,p);SliderStyle.drawThumb(a,c,90,35,MainActivity.GOLD,0,p);bitmap(md,b);
   }
   verify("design-native",hex(md.digest()));
 }
}
