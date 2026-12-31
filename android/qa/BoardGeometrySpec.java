import com.nocturne.core.TableLayout;
/** Physical board faces stay separated at 100%; enlarged modes honor bounds. */
public final class BoardGeometrySpec {
 public static void main(String[] args){
  int cases=0,increased=0,phoneCases=0;float sumLegacy=0,sumNew=0;
  for(float density:new float[]{1,1.5f,2.625f,3.5f})for(int[] window:new int[][]{{300,436},{385,612},{596,176},{620,720},{950,640},{214,335}})
  for(String mode:new String[]{"circle","columns","horseshoe"})for(int n=1;n<=20;n++)for(boolean names:new boolean[]{true,false}){
   TableLayout old=new TableLayout(),neo=new TableLayout();int w=Math.round(window[0]*density),h=Math.round(window[1]*density),edge=Math.round(8*density);old.measure(w,h,edge,density,n,mode,100);
   int previous=0;
   for(int zoom:new int[]{60,70,80,90,100,110,120,130,140}){
    neo.measureBoard(w,h,edge,density,n,mode,zoom,names);int size=neo.face();
    if(size<previous)throw new AssertionError("zoom reversed");previous=size;
    for(int i=0;i<n;i++){
     if(neo.x(i)<edge+neo.seatWidth()/2f-.1f||neo.x(i)>w-edge-neo.seatWidth()/2f+.1f||neo.y(i)<edge+neo.seatHeight()/2f-.1f||neo.y(i)>h-edge-neo.seatHeight()/2f+.1f)throw new AssertionError("bounds "+w+" "+h+" "+n);
     if(zoom==100)for(int j=0;j<i;j++){
      double dx=Math.abs(neo.x(i)-neo.x(j)),dy=Math.abs(neo.y(i)-neo.y(j));
      if(Math.hypot(dx,dy)+.5<size*.89f)throw new AssertionError("painted face overlap "+w+" "+h+" "+n+" "+size+" "+dx+" "+dy+" "+mode);
      if(names&&dx+.5<neo.seatWidth()&&dy+.5<19*density)throw new AssertionError("label overlap");
     }
    }
    if(zoom==100&&names&&window[0]==385&&n>=5&&n<=15){phoneCases++;sumLegacy+=old.face()/density;sumNew+=size/density;if(size>old.face())increased++;}
    neo.pin(0,.5f,.5f);if(Math.abs(neo.x(0)-w*.5f)>.1f||Math.abs(neo.y(0)-h*.5f)>.1f)throw new AssertionError("manual");
    cases++;
   }
  }
  System.out.printf("%d configurations, phone %d/%d increased, mean %.1fdp -> %.1fdp%n",cases,increased,phoneCases,sumLegacy/phoneCases,sumNew/phoneCases);
 }
}
