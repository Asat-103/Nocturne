package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.LinearLayout;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class BoardNativeParity06 {
    // Intentionally no statusChanged override: Java default must survive.
    static class Host implements GrimoireBoard.Host {
        int selected=-1,reminderOwner=-2,supportClicks,haptics;
        public void select(int i){selected=i;}
        public void swap(int a,int b){}
        public void moveReminder(int from,int index,int to){}
        public void selectReminder(int owner,int index){reminderOwner=owner;}
        public void selectSupport(String id){supportClicks++;}
        public void haptic(){haptics++;}
    }
    GrimoireData fixture(){
        Context c=RuntimeEnvironment.getApplication();c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();
        GrimoireData data=new GrimoireData(c);data.reduceMotion=true;data.showSeats=true;data.showNames=true;
        data.showFirst=true;data.showOther=true;
        var p=new GrimoireData.Player("South","drunk","fortuneteller",false);p.dead=true;p.ghost=true;
        p.reminders.add(new GrimoireData.Reminder("Red Herring","fortuneteller",0xffd9c89b));data.players.add(p);
        for(String id:List.of("chef","imp","washerwoman","spy","monk","mayor"))
            data.players.add(new GrimoireData.Player(id,id,id,data.role(id).evil()));
        data.orphan.add(new GrimoireData.Reminder("Custom warning","",0xff654589));data.fabled.add("angel");
        return data;
    }
    void layout(GrimoireBoard b,int w,int h){b.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));b.layout(0,0,w,h);}
    String pixels(View v)throws Exception{
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);b.eraseColor(Color.TRANSPARENT);v.draw(new Canvas(b));
        int[] px=new int[b.getWidth()*b.getHeight()];b.getPixels(px,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());b.recycle();
        ByteBuffer buf=ByteBuffer.allocate(8+px.length*4).putInt(v.getWidth()).putInt(v.getHeight());for(int p:px)buf.putInt(p);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(buf.array()));
    }
    @Test public void visualAndGeometryGoldenAcrossModes()throws Exception{
        assertTrue("Host retains real JVM default method",GrimoireBoard.Host.class.getMethod("statusChanged").isDefault());
        GrimoireData d=fixture();Host host=new Host();GrimoireBoard b=new GrimoireBoard(d.context,d,host);
        StringBuilder hashes=new StringBuilder();
        int[][] dimensions={{500,800},{385,600},{800,340},{960,720},{320,440}};
        String[] themes={"dark","light","midnight","dark","light"};
        String[] arrange={"circle","horseshoe","columns","circle","horseshoe"};
        for(int i=0;i<dimensions.length;i++){
            d.theme=themes[i];d.arrangeMode=arrange[i];d.tokenSize=80+i*10;d.showNames=i!=2;d.grayscaleIcons=i==3;
            b.reload();layout(b,dimensions[i][0],dimensions[i][1]);
            float[][] centers=b.publicSeatCenters();assertEquals(7,centers.length);
            for(float[] center:centers){assertTrue(center[0]>=0&&center[0]<=1);assertTrue(center[1]>=0&&center[1]<=1);}
            centers[0][0]=-10;assertTrue(b.publicSeatCenters()[0][0]>=0);
            hashes.append("board-").append(i).append(' ').append(pixels(b)).append('\n');
        }
        java.nio.file.Path f=java.nio.file.Path.of(System.getProperty("board06.parity.path"));
        if(Boolean.getBoolean("board06.parity.write"))Files.writeString(f,hashes.toString());
        else assertEquals(Files.readString(f),hashes.toString());
        System.out.print(hashes);
    }
    private View seat(GrimoireBoard b,int index){
        for(int i=0;i<b.getChildCount();i++){View v=b.getChildAt(i);if(v instanceof LinearLayout&&String.valueOf(v.getContentDescription()).startsWith("Seat "+(index+1)+","))return v;}
        throw new AssertionError("Missing seat "+index);
    }
    private GrimoireBoard.Chip chip(GrimoireBoard b,int owner){
        for(int i=0;i<b.getChildCount();i++)if(b.getChildAt(i) instanceof GrimoireBoard.Chip c&&c.owner==owner)return c;
        throw new AssertionError("Missing chip "+owner);
    }
    private View support(GrimoireBoard b){
        for(int i=0;i<b.getChildCount();i++){View v=b.getChildAt(i);if(String.valueOf(v.getContentDescription()).startsWith("Support token"))return v;}
        throw new AssertionError("Missing support");
    }
    private float[] faceCenter(GrimoireBoard b,int index){
        float[] c=b.publicSeatCenters()[index];return new float[]{c[0]*b.getWidth(),c[1]*b.getHeight()};
    }
    private void event(View b,long start,long offset,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(start,start+offset,action,x,y,0);
        try{b.dispatchTouchEvent(e);}finally{e.recycle();}
    }
    private void tap(GrimoireBoard b,float x,float y){
        long t=SystemClock.uptimeMillis();event(b,t,0,MotionEvent.ACTION_DOWN,x,y);event(b,t,15,MotionEvent.ACTION_UP,x,y);
    }
    private void drag(View b,float x,float y,float toX,float toY,boolean cancel){
        long t=SystemClock.uptimeMillis();event(b,t,0,MotionEvent.ACTION_DOWN,x,y);
        event(b,t,25,MotionEvent.ACTION_MOVE,toX,toY);
        event(b,t,50,cancel?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_UP,toX,toY);
    }
    @Test public void realTouchPlayerReminderSupportAndCancel(){
        GrimoireData d=fixture();Host host=new Host();GrimoireBoard b=new GrimoireBoard(d.context,d,host);
        layout(b,620,850);
        float[] face=faceCenter(b,0);tap(b,face[0],face[1]);assertEquals(0,host.selected);
        drag(b,face[0],face[1],face[0]+35,face[1]+45,false);assertTrue(Float.isFinite(d.players.get(0).x));assertTrue(d.canUndoBoard());
        layout(b,620,850);float oldX=d.players.get(0).x,oldY=d.players.get(0).y;
        face=faceCenter(b,0);drag(b,face[0],face[1],face[0]-50,face[1]+50,true);
        assertEquals(oldX,d.players.get(0).x,0);assertEquals(oldY,d.players.get(0).y,0);assertEquals(0f,seat(b,0).getTranslationX(),0);
        GrimoireBoard.Chip c=chip(b,-1);var rem=c.reminder;
        float cx=c.getLeft()+c.getWidth()/2f,cy=c.getTop()+c.getHeight()/2f;
        float[] target=faceCenter(b,2);
        drag(b,cx,cy,target[0],target[1],false);
        assertFalse(d.orphan.contains(rem));assertTrue(d.players.get(2).reminders.contains(rem));
        layout(b,620,850);assertEquals(-1,b.hoverParent);
        // Support may be geometrically beneath a seat on this fixture; test the
        // real support listener directly instead of selecting a covered pixel.
        View s=support(b);float sx=s.getWidth()/2f,sy=s.getHeight()/2f;
        drag(s,sx,sy,sx+80,sy-70,false);
        assertNotNull(d.supportPositions.get("angel"));assertTrue(d.supportPositions.get("angel")[0]>=0);assertTrue(host.haptics>=5);
    }
}
