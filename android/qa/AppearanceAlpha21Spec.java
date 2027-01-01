package com.pocketgrimoire.v2.nativeapp;
import android.os.*;import android.view.*;import android.view.accessibility.AccessibilityNodeInfo;import android.widget.*;
import java.time.Duration;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AppearanceAlpha21Spec {
    MainActivity launch(){
        var ctx=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))ctx.getSharedPreferences(key,0).edit().clear().commit();
        new GrimoireData(ctx);ctx.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.navigateHomeTab(4);a.settingsHub.gotoPage("appearance",1);layout(a);return a;
    }
    View layout(MainActivity a){View v=a.getWindow().getDecorView();var m=a.getResources().getDisplayMetrics();v.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(m.heightPixels,View.MeasureSpec.EXACTLY));v.layout(0,0,m.widthPixels,m.heightPixels);idle();return v;}
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
    View get(View r,String tag){View v=r.findViewWithTag(tag);Assert.assertNotNull(tag,v);return v;}
    @Test public void independentModeAndPalette(){
        MainActivity a=launch();View r=layout(a);ViewGroup modes=(ViewGroup)get(r,"appearance-mode-selector");
        Assert.assertTrue(modes.getChildAt(0).performClick());r=layout(a);Assert.assertEquals("light",a.data.theme);
        Assert.assertTrue(get(r,"theme-preset:Druid").performClick());r=layout(a);Assert.assertEquals("light",a.data.theme);Assert.assertEquals("green",a.data.accent);Assert.assertEquals("forest",a.data.backgroundPalette);
        modes=(ViewGroup)get(r,"appearance-mode-selector");modes.getChildAt(2).performClick();r=layout(a);Assert.assertEquals("midnight",a.data.theme);Assert.assertTrue(get(r,"theme-preset:Druid").isSelected());
        Assert.assertEquals("Monochrome",ThemePresets.INSTANCE.getVALUES().get(7).getName());
        for(String palette:List.of("Nocturne","Sapphire","Rosewood","Druid","Amethyst","Amber","Verdigris","Monochrome"))
            Assert.assertNotNull(get(r,"theme-preset:"+palette));
        get(r,"theme-preset:Monochrome").performClick();r=layout(a);
        Assert.assertEquals("midnight",a.data.theme);Assert.assertEquals("monochrome",a.data.accent);Assert.assertEquals("grey",a.data.backgroundPalette);
        get(r,"theme-preset:Verdigris").performClick();r=layout(a);
        Assert.assertEquals("midnight",a.data.theme);Assert.assertEquals("teal",a.data.accent);Assert.assertEquals("charcoal",a.data.backgroundPalette);
        a.finish();
    }
    void set(SeekBar s,float value){Bundle b=new Bundle();b.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,value);Assert.assertTrue(s.performAccessibilityAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),b));idle();}
    @Test public void oneTextureSliderKeepsIndividualIntensity(){
        MainActivity a=launch();View r=layout(a);get(r,"surface-texture-preview");SeekBar slider=(SeekBar)get(r,"surface-texture-slider");
        get(r,"surface-texture:leather").performClick();set(slider,70);Assert.assertEquals(70,a.data.calfskinIntensity);
        get(r,"surface-texture:paper").performClick();set(slider,20);Assert.assertEquals(20,a.data.parchmentIntensity);
        Assert.assertEquals("Texture intensity: 20%",((TextView)get(r,"surface-texture-intensity-label")).getText().toString());
        android.graphics.BitmapShader paper=a.settingsTextureShader("paper",0xff201727);
        Assert.assertNotNull(paper);Assert.assertSame(paper,a.settingsTextureShader("paper",0xff201727));
        Assert.assertNotSame(paper,AppearanceDesign.shader("paper",0xff201727,a.getResources().getDisplayMetrics().density));
        Assert.assertArrayEquals(new String[]{"Velvet","Parchment","Leather","Clean"},AppearanceDesign.TEXTURE_LABELS);
        Assert.assertArrayEquals(new String[]{"grain","paper","leather","none"},AppearanceDesign.TEXTURES);
        Assert.assertEquals("Clean",((TextView)get(r,"surface-texture:none")).getText().toString());
        get(r,"surface-texture:none").performClick();Assert.assertFalse(slider.isEnabled());Assert.assertEquals("none",a.data.surfaceTexture);
        Assert.assertEquals("Clean: no texture",((TextView)get(r,"surface-texture-intensity-label")).getText().toString());
        get(r,"surface-texture:leather").performClick();Assert.assertTrue(slider.isEnabled());Assert.assertEquals(70,slider.getProgress());Assert.assertEquals(20,a.data.parchmentIntensity);a.finish();
    }
    @Test public void fontAssetsAndLegacySettings()throws Exception{
        MainActivity a=launch();Assert.assertEquals(6,AppearanceDesign.BODY_FONTS.length);
        for(String stem:List.of("AlegreyaSans","IBMPlexMono"))for(String suffix:List.of("-Regular.ttf","-Bold.ttf","-OFL.txt"))try(var in=a.getAssets().open("fonts/"+stem+suffix)){Assert.assertTrue(in.read()>-1);}
        for(String font:AppearanceDesign.VALID_BODY_FONTS){a.data.bodyFont=font;AppearanceBackup.validatePrefs(AppearanceBackup.preferences(a.data));Assert.assertNotNull(AppTypography.body(a,font));Assert.assertNotNull(AppTypography.bold(a,font));}a.finish();
    }
}
