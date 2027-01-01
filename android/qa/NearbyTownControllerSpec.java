package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.os.Looper;
import android.view.View;
import com.nocturne.towns.TownProtocol.Stage;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Local native controller verification. Does not certify Android radio hardware. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NearbyTownControllerSpec {
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));}
    private MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();for(String p:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","towns-grim-link","towns-friend-connection"})c.getSharedPreferences(p,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=TownUi.TAB;a.showHome();idle();return a;
    }
    @Test public void browserInviteExactBoundary(){
        String key="a".repeat(43);
        for(String host:List.of("10.0.0.1","172.16.0.1","172.31.255.255","192.168.1.2","169.254.1.1","100.64.0.1","100.127.255.255")){
            for(int port:List.of(1,80,8080,65535)){String url="http://"+host+":"+port+"/#join="+key;Assert.assertEquals(url,TownUi.canonicalBrowserInvite(url));}
        }
        for(String host:List.of("127.0.0.1","8.8.8.8","172.15.1.1","172.32.1.1","100.63.1.1","100.128.1.1","192.168.001.1","192.168.0.256","localhost","[::1]","192.168.0.1.evil.test","0.0.0.0")){
            Assert.assertEquals("",TownUi.canonicalBrowserInvite("http://"+host+":80/#join="+key));
        }
        for(String url:Arrays.asList(null,"","https://192.168.0.1:80/#join="+key,"http://192.168.0.1:0/#join="+key,"http://192.168.0.1:65536/#join="+key,"http://192.168.0.1:080/#join="+key,"http://192.168.0.1:80/#join="+key+"=","http://192.168.0.1:80/path/#join="+key,"http://192.168.0.1:80/?x=1#join="+key)){Assert.assertEquals("",TownUi.canonicalBrowserInvite(url));}
    }
    @Test public void exactAssetAllowlistAndLogoClone()throws Exception{
        MainActivity a=launch();TownUi controller=a.townUi;Method asset=NearbyTownController.class.getDeclaredMethod("browserAsset",String.class);asset.setAccessible(true);
        for(String path:List.of("index.html","app.js","night-audio.js","style.css","assets/characters/imp_e.webp","assets/token/background-img.webp","assets/editions/tb_logo.webp")){
            byte[] bytes=(byte[])asset.invoke(controller,path);Assert.assertNotNull(path,bytes);Assert.assertTrue(path,bytes.length>0&&bytes.length<=2_000_000);
        }
        for(String path:List.of("../AndroidManifest.xml","../towns-private","assets/../../private.json","assets/characters/../../private.webp","assets/characters/imp_e.webp?x=1","assets/token/custom.webp","assets/editions/evil_logo.webp","assets/characters/imp_e.png","assets/towns-source/Nocturne-Towns-Corresponding-Source.zip","assets/private/roles.json","assets/fonts/other.ttf","assets/script-logo.png")){
            Assert.assertNull(path,asset.invoke(controller,path));
        }
        byte[] logo={1,2,3};controller.publicScriptLogo=logo;byte[] copy=(byte[])asset.invoke(controller,"assets/script-logo.png");Assert.assertArrayEquals(logo,copy);copy[0]=99;Assert.assertEquals(1,controller.publicScriptLogo[0]);
    }
    @Test public void localOnlyAndPermissionCallbacksStayOneShot(){
        MainActivity a=launch();TownUi c=a.townUi;Assert.assertTrue(TownUi.LOCAL_ONLY);Assert.assertNull(c.remote);Assert.assertFalse(c.hasLiveSession());
        AtomicInteger granted=new AtomicInteger(),denied=new AtomicInteger();c.pendingRadioAction=granted::incrementAndGet;c.pendingRadioDenied=denied::incrementAndGet;
        Assert.assertTrue(c.permissionResult(8075,new int[]{0,0}));Assert.assertEquals(1,granted.get());Assert.assertEquals(0,denied.get());Assert.assertNull(c.pendingRadioAction);Assert.assertNull(c.pendingRadioDenied);
        c.permissionResult(8075,new int[]{0});Assert.assertEquals(1,granted.get());
        c.pendingRadioAction=granted::incrementAndGet;c.pendingRadioDenied=denied::incrementAndGet;c.permissionResult(8075,new int[]{0,-1});Assert.assertEquals(1,denied.get());Assert.assertEquals(1,granted.get());
        c.pendingScan=link->Assert.fail("denied scan cannot invoke callback");c.pendingScanAnchor=new View(a);c.pendingScanNearby=true;c.permissionResult(8074,new int[]{-1});Assert.assertNull(c.pendingScan);Assert.assertNull(c.pendingScanAnchor);Assert.assertFalse(c.pendingScanNearby);Assert.assertFalse(c.permissionResult(999,new int[]{0}));
        long generation=c.nearbyGeneration;c.closeNearbySession(false);Assert.assertTrue(c.nearbyGeneration>generation);Assert.assertNull(c.nearby);Assert.assertNull(c.publicScriptLogo);
    }
    @Test public void durableLinkedMetadataDoesNotContainRoles(){
        MainActivity a=launch();TownUi controller=a.townUi;UUID town=UUID.randomUUID(),game=UUID.randomUUID();controller.linkedTown=town;controller.linkedGame=game;controller.linkedStage=Stage.DRAWING;controller.linkedNearby=true;controller.persistLink();
        Map<String,?> stored=a.getSharedPreferences("towns-grim-link",0).getAll();Assert.assertEquals(Set.of("town","game","stage","nearby","practice"),stored.keySet());Assert.assertEquals(town.toString(),stored.get("town"));Assert.assertEquals(game.toString(),stored.get("game"));Assert.assertEquals("DRAWING",stored.get("stage"));
        TownUi restored=new TownUi(a);try{Assert.assertTrue(restored.linked());Assert.assertEquals(town,restored.linkedTown);Assert.assertEquals(game,restored.linkedGame);Assert.assertFalse(restored.linkedControlReady());restored.clearLink();Assert.assertTrue(a.getSharedPreferences("towns-grim-link",0).getAll().isEmpty());}finally{restored.close();}
    }
}
