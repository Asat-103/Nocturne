package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.nocturne.towns.TownClient;
import com.nocturne.towns.TownProtocol.*;
import java.lang.reflect.Constructor;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TownGameDrawControllerSpec {
    static final UUID T=UUID.fromString("c8e356fe-7f31-4c5b-9d6d-19d91c938b62"), G=UUID.fromString("c8e356fe-7f31-4c5b-9d6d-19d91c938b63"), ST=UUID.randomUUID(), ME=UUID.randomUUID(), SLOT=UUID.randomUUID();
    static final String SECRET="PRIVATE TEST FACE 9173";
    static final ScriptRef SCRIPT=new ScriptRef("fixture","Fixture script",ScriptKind.FULL,List.of(new PublicCharacter("chef","Chef","townsfolk","Public ability")));
    static class FakeClient implements TownClient {
        boolean claimed,closed;int claims,clears;
        Stage stage=Stage.DRAWING;
        CompletableFuture<ClaimOutcome> result=new CompletableFuture<>();
        GameView view(){return new GameView(G,ST,"Test table",SCRIPT,stage,5,claimed?9:8,stage==Stage.PLAYING?Phase.NIGHT:null,stage==Stage.PLAYING?1:0,List.of(new SeatView(ME,"Public player",true,false,claimed)),claimed?List.of():List.of(SLOT),List.of(new SlotView(1,SLOT,claimed)));}
        public UUID peerId(){return ME;}public String displayName(){return "Public player";}
        public List<TownSummary> listTowns(){return List.of(new TownSummary(T,"Test town",1,1));}
        public TownView snapshot(UUID t){return new TownView(T,"Test town",1,1,List.of(new MemberView(ME,"Public player",false),new MemberView(ST,"ST",true)),Optional.of(view()),List.of());}
        public CatchUp catchUp(UUID t,long a,int max){return new CatchUp(1,1,1,1,List.of());}
        public PrivateGrim storytellerSnapshot(UUID t,UUID g){throw new AssertionError("Player UI queried private authority");}
        public CompletableFuture<TownCreated> createTownAsync(String n){throw new AssertionError();}
        public CompletableFuture<Reply> submitAsync(UUID t,Command c){throw new AssertionError("Guest cannot submit host commands");}
        public CompletableFuture<ClaimOutcome> claimAsync(UUID t,UUID g,UUID slot){Assert.assertEquals(T,t);Assert.assertEquals(G,g);Assert.assertEquals(SLOT,slot);claims++;return result;}
        public boolean canHost(UUID t){return false;}public void clearVolatileReveal(){clears++;}public void close(){closed=true;}
    }
    private MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();for(String p:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","towns-grim-link","towns-friend-connection"})c.getSharedPreferences(p,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=TownUi.TAB;a.showHome();idle(200);return a;
    }
    private void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private void layout(MainActivity a){View r=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;r.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));r.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);r.draw(new Canvas(b));b.recycle();idle(100);}
    private View description(View v,String text){if(text.equals(v.getContentDescription()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=description(g.getChildAt(i),text);if(found!=null)return found;}return null;}
    private boolean textContains(View v,String text){if(v instanceof TextView t&&t.getText().toString().contains(text))return true;if(v.getContentDescription()!=null&&v.getContentDescription().toString().contains(text))return true;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(textContains(g.getChildAt(i),text))return true;return false;}
    private FakeClient mountDraw(MainActivity a){FakeClient f=new FakeClient();TownUi c=a.townUi;c.client=f;c.townId=T;c.selectedGame=G;c.showSquare();layout(a);Assert.assertNotNull(c.remoteDrawOverlay);Assert.assertNull(c.secureOverlay);Assert.assertFalse(textContains(a.root,SECRET));return f;}
    private EphemeralReveal reveal()throws Exception{Constructor<EphemeralReveal> cons=EphemeralReveal.class.getDeclaredConstructor(RoleSpec.class);cons.setAccessible(true);return cons.newInstance(new RoleSpec("private-test-face",SECRET,Team.TOWNSFOLK));}
    private void clickSlot(MainActivity a,FakeClient f){View token=description(a.townUi.remoteDrawOverlay,"Token 1, choose concealed token");Assert.assertNotNull(token);Assert.assertTrue(token.isEnabled());token.performClick();idle(50);Assert.assertEquals(1,f.claims);}
    private void issue(FakeClient f,EphemeralReveal reveal){f.claimed=true;f.result.complete(new ClaimOutcome(new Claimed(G,SLOT,2,1,9),Optional.of(reveal)));idle(100);}
    private void closed(EphemeralReveal reveal){Assert.assertEquals(0,reveal.remainingMillis());try{reveal.copyRoleId();Assert.fail("private payload remained accessible");}catch(IllegalStateException expected){}}
    @Test public void storytellerCanReorderDrawingSeatsWithoutTouchingClaims(){
        MainActivity a=launch();TownUi c=a.townUi;
        List<UUID> ids=List.of(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID());
        class Host extends FakeClient {
            List<UUID> order=new ArrayList<>(ids);long revision=8;ReorderSeats submitted;
            @Override public UUID peerId(){return ST;}
            @Override GameView view(){
                List<SeatView> seats=new ArrayList<>();for(UUID id:order)seats.add(new SeatView(id,"Player "+(ids.indexOf(id)+1),true,false,id.equals(ids.get(1))));
                return new GameView(G,ST,"Test table",SCRIPT,Stage.DRAWING,5,revision,null,0,seats,List.of(SLOT),List.of(new SlotView(1,SLOT,false)));
            }
            @Override public CompletableFuture<Reply> submitAsync(UUID town,Command cmd){
                Assert.assertEquals(T,town);Assert.assertTrue(cmd instanceof ReorderSeats);submitted=(ReorderSeats)cmd;
                Assert.assertEquals(G,submitted.gameId());Assert.assertEquals(revision,submitted.expectedRevision());
                order=new ArrayList<>(submitted.seatOrder());revision++;return CompletableFuture.completedFuture(new Receipt(9,1,G,revision));
            }
        }
        Host host=new Host();c.client=host;c.townId=T;c.selectedGame=G;c.showSquare();layout(a);
        View button=description(c.remoteDrawOverlay,"Arrange seating");Assert.assertNotNull(button);button.performClick();idle(50);
        View body=a.sheetBody;Assert.assertNotNull(body);ReorderLayout list=(ReorderLayout)body.findViewWithTag("town-seat-order-list");Assert.assertNotNull(list);
        View handle=description(list,"Hold to reorder Player 2");Assert.assertNotNull(handle);Assert.assertTrue(handle.performAccessibilityAction(0x1021020,null));
        View save=description(body,"Save order");Assert.assertNotNull(save);save.performClick();idle(100);
        Assert.assertNotNull(host.submitted);Assert.assertEquals(List.of(ids.get(1),ids.get(0),ids.get(2),ids.get(3),ids.get(4)),host.order);
        Assert.assertTrue(host.view().seats().get(0).claimed());Assert.assertEquals(0,host.claims);Assert.assertFalse(textContains(a.root,SECRET));
        a.finish();
    }
    @Test public void successfulOneShotCanDismissAndNeverRepeat()throws Exception{
        MainActivity a=launch();FakeClient f=mountDraw(a);clickSlot(a,f);EphemeralReveal r=reveal();issue(f,r);layout(a);Assert.assertNotNull(a.townUi.secureOverlay);Assert.assertTrue(textContains(a.townUi.secureOverlay,SECRET));closed(r);
        Assert.assertNotNull(description(a.townUi.secureOverlay,"Dismiss role permanently"));a.townUi.goBack();idle(100);Assert.assertNull(a.townUi.secureOverlay);Assert.assertFalse(textContains(a.root,SECRET));
        a.townUi.refreshSquare();Assert.assertFalse(textContains(a.root,SECRET));Assert.assertEquals(1,f.claims);
    }
    @Test public void lateResponseAfterBackgroundCannotReveal()throws Exception{
        MainActivity a=launch();FakeClient f=mountDraw(a);clickSlot(a,f);a.townUi.onPause();EphemeralReveal r=reveal();issue(f,r);closed(r);
        Assert.assertNull(a.townUi.secureOverlay);Assert.assertFalse(textContains(a.root,SECRET));Assert.assertEquals(1,f.claims);
        a.townUi.onResume();idle(100);Assert.assertFalse(textContains(a.root,SECRET));
    }
    @Test public void maximumSevenSecondsAndPublicOnlySquare()throws Exception{
        MainActivity a=launch();FakeClient f=mountDraw(a);clickSlot(a,f);EphemeralReveal r=reveal();issue(f,r);Assert.assertNotNull(a.townUi.secureOverlay);
        idle(7100);Assert.assertNull(a.townUi.secureOverlay);Assert.assertFalse(textContains(a.root,SECRET));closed(r);
        f.stage=Stage.PLAYING;a.townUi.refreshSquare();layout(a);Assert.assertNull(a.townUi.remoteDrawOverlay);Assert.assertTrue(textContains(a.root,"Public player"));Assert.assertFalse(textContains(a.root,SECRET));Assert.assertEquals(1,f.claims);
    }
}
