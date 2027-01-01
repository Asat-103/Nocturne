import com.nocturne.core.TableLayout;

/** Alpha10 shared placement solver: seat rotation, bounds, U spacing, restored defaults. */
public final class ArrangementAlpha10Spec {
 public static void main(String[] args) {
  int cases=0;double worst=1;
  for(float density:new float[]{1,1.5f,2.625f,3.5f})
   for(int[] screen:new int[][]{{385,612},{540,760},{900,580},{280,350}})
    for(String mode:new String[]{"circle","horseshoe","columns"})
     for(int n=1;n<=20;n++)
      for(int[] shape:new int[][]{{100,100,100},{70,100,95},{100,75,90},{60,60,70}}){
       int w=Math.round(screen[0]*density),h=Math.round(screen[1]*density),edge=Math.round(8*density);
       TableLayout t=new TableLayout(),r=new TableLayout();
       t.measureBoardCustomized(w,h,edge,density,n,mode,20,false,true,0,shape[0],shape[1],shape[2]);
       int first=n>1?2%n:0;
       r.measureBoardCustomized(w,h,edge,density,n,mode,20,false,true,first,shape[0],shape[1],shape[2]);
       if(t.face()!=r.face())throw new AssertionError("Rotating seats changed zoom");
       for(int i=0;i<n;i++){
        if(!Float.isFinite(t.x(i))||!Float.isFinite(t.y(i)))throw new AssertionError("non-finite");
        if(t.x(i)<edge+t.seatWidth()/2f-.2f||t.x(i)>w-edge-t.seatWidth()/2f+.2f||
           t.y(i)<edge+t.seatHeight()/2f-.2f||t.y(i)>h-edge-t.seatHeight()/2f+.2f)
         throw new AssertionError("out of board "+mode+" "+n+" "+screen[0]+" "+shape[0]);
        int at=(i+first)%n;
        if(Math.abs(r.x(i)-t.x(at))>.3f||Math.abs(r.y(i)-t.y(at))>.3f)
         throw new AssertionError("Seat rotation moved layout shape");
       }
       r.pin(0,.5f,.5f);r.measureBoardCustomized(w,h,edge,density,n,mode,20,false,true,first,shape[0],shape[1],shape[2]);
       if(Math.abs(r.x(0)-t.x(first))>.3f||Math.abs(r.y(0)-t.y(first))>.3f)throw new AssertionError("pin contaminated shape cache");
       if(mode.equals("horseshoe")&&n>=7&&n<=12&&screen[0]==385&&shape[0]==100&&shape[1]==100){
        double min=Double.MAX_VALUE,max=0;
        for(int i=1;i<n;i++){double d=Math.hypot(t.x(i)-t.x(i-1),t.y(i)-t.y(i-1));min=Math.min(min,d);max=Math.max(max,d);}
        worst=Math.max(worst,max/min);
        if(max/min>1.5)throw new AssertionError("Uneven U spacing: "+max/min+" "+n);
        if(!(t.y(0)>t.y(n/2)&&t.y(n-1)>t.y(n/2)))throw new AssertionError("U has no open bottom");
       }
       cases++;
      }
  double circleWorst=1;
  int equalCircle=0;
  for(int[] board:new int[][]{{360,630},{400,760},{640,360},{760,440},{580,580}})
   for(int n=7;n<=14;n++)for(int[] shape:new int[][]{{100,100,100},{80,100,85},{100,80,85}}){
    TableLayout t=new TableLayout();t.measureBoardCustomized(board[0],board[1],8,1,n,"circle",20,false,false,0,shape[0],shape[1],shape[2]);
    double shortest=Double.MAX_VALUE,longest=0;
    for(int i=0;i<n;i++){
       int next=(i+1)%n;double d=Math.hypot(t.x(i)-t.x(next),t.y(i)-t.y(next));shortest=Math.min(shortest,d);longest=Math.max(longest,d);
    }
    circleWorst=Math.max(circleWorst,longest/shortest);
    if(longest/shortest>1.45)throw new AssertionError("Uneven circle adjacent spacing: "+longest/shortest+" "+n+" "+board[0]+"x"+board[1]);
    equalCircle++;
   }
  System.out.printf("%d elliptical equal-arc cases, worst adjacent chord ratio %.3f%n",equalCircle,circleWorst);

  for(int n=5;n<=14;n++){
    TableLayout t=new TableLayout();
    t.measureBoardCustomized(900,1000,8,1,n,"columns",100,true,false,0,100,100,100);
    int left=(n+1)/2;
    if(!(t.y(0)<t.y(left-1)&&t.y(left)>t.y(n-1)))throw new AssertionError("Columns must form a snake loop");
    if(Math.abs(t.y(left-1)-t.y(left))>.3||Math.abs(t.y(n-1)-t.y(0))>.3)throw new AssertionError("Column joins should not cross");
  }
  int collisions=0;
  for(int w:new int[]{280,385,540,900})for(int h:new int[]{350,612,760,580})for(int n=5;n<=20;n++)for(String mode:new String[]{"circle","horseshoe","columns"})
   for(int[] shape:new int[][]{{100,100,100},{70,100,95},{100,75,90},{60,60,70}}){
    TableLayout t=new TableLayout();t.measureBoardCustomized(w,h,8,1,n,mode,20,true,true,0,shape[0],shape[1],shape[2]);
    for(int i=0;i<n;i++)for(int j=0;j<i;j++)if(Math.hypot(t.x(i)-t.x(j),t.y(i)-t.y(j))<t.face()*.89)
      throw new AssertionError("Auto-fit face overlap in compressed arrangement "+mode);
    collisions++;
   }
  System.out.printf("%d customized board cases, worst tested U adjacent-step ratio %.3f; %d compressed auto-fit overlap checks%n",cases,worst,collisions);
 }
}
