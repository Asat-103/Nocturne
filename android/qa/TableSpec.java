import com.nocturne.core.TableLayout;
public final class TableSpec {
 public static void main(String[] args){
  TableLayout table=new TableLayout();int cases=0;
  for(float density:new float[]{1,1.5f,2.625f,3.5f})
   for(int[] window:new int[][]{{300,436},{385,612},{596,176},{620,720},{950,640},{214,335}})
    for(String mode:new String[]{"ring","columns","horseshoe"})
     for(int n=1;n<=20;n++){
      int last=0,w=Math.round(window[0]*density),h=Math.round(window[1]*density),inset=Math.round(5*density);
      for(int zoom:new int[]{60,80,100,110,120,140}){
       table.measure(w,h,inset,density,n,mode,zoom);
       if(table.face()<last)throw new AssertionError("zoom");last=table.face();
       for(int i=0;i<n;i++){
        if(!(table.x(i)>=table.seatWidth()*.5f&&table.x(i)<=w-table.seatWidth()*.5f&&table.y(i)>=table.seatHeight()*.5f&&table.y(i)<=h-table.seatHeight()*.5f))throw new AssertionError("bounds");
        if(zoom==100)for(int j=0;j<i;j++)if(Math.abs(table.x(i)-table.x(j))<table.seatWidth()-.1f&&Math.abs(table.y(i)-table.y(j))<table.seatHeight()-.1f)throw new AssertionError("overlap "+w+" "+h+" "+n);
       }
       table.pin(0,.5f,.5f);if(table.x(0)!=w*.5f||table.y(0)!=h*.5f)throw new AssertionError("manual");
       cases++;
      }
     }
  System.out.println(cases+" table configurations passed");
 }
}
