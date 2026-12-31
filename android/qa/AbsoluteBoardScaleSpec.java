import com.nocturne.core.TableLayout;
public final class AbsoluteBoardScaleSpec {
 public static void main(String[] args){
  int cases=0;
  for(float dp:new float[]{1,1.5f,2.625f,3.5f})for(int[] window:new int[][]{{300,436},{385,612},{596,176},{620,720},{950,640},{214,335}}){
   int w=Math.round(window[0]*dp),h=Math.round(window[1]*dp),edge=Math.round(8*dp);
   for(boolean names:new boolean[]{true,false}){
    int expected=0;
    for(String mode:new String[]{"circle","columns","horseshoe"})for(int n=1;n<=20;n++){
     TableLayout t=new TableLayout();t.measureBoardAbsolute(w,h,edge,dp,n,mode,100,names,false);
     if(expected==0)expected=t.face();if(t.face()!=expected)throw new AssertionError("100% changed because of count/arrangement");
     int previous=0;
     for(int percent=20;percent<=160;percent+=10){
      t.measureBoardAbsolute(w,h,edge,dp,n,mode,percent,names,false);
      if(t.face()<previous)throw new AssertionError("manual zoom reversed");previous=t.face();
      if(t.effectivePercent()!=percent)throw new AssertionError("manual choice overwritten");
      for(int i=0;i<n;i++) if(t.x(i)<edge+t.seatWidth()/2f-.1f||t.x(i)>w-edge-t.seatWidth()/2f+.1f||t.y(i)<edge+t.seatHeight()/2f-.1f||t.y(i)>h-edge-t.seatHeight()/2f+.1f)throw new AssertionError("off canvas");
      cases++;
     }
     t.measureBoardAbsolute(w,h,edge,dp,n,mode,100,names,true);
     if(t.effectivePercent()!=t.suggestedPercent()||t.effectivePercent()%10!=0)throw new AssertionError("slider fit differs");
     for(int i=0;i<n;i++)for(int j=0;j<i;j++)if(Math.hypot(t.x(i)-t.x(j),t.y(i)-t.y(j))+.5<t.face()*.89f)throw new AssertionError("fit collision "+w+" "+h+" "+n+" "+mode+" "+t.face());
    }
   }
  }
  System.out.println("Absolute board scale verified: "+cases+" manual measurements, automatic fit and stable 100%");
 }
}
