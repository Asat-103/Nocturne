import com.nocturne.core.TableLayout;

/** Rotation permutes a single collision-resolved geometry, including high manual scales. */
public final class ArrangementPermutation22Spec {
 public static void main(String[] args){int cases=0;TableLayout t=new TableLayout();
  for(int[] pane:new int[][]{{360,680},{680,360},{960,600},{600,960}})for(String mode:new String[]{"circle","horseshoe","columns"})for(int count=5;count<=20;count++)for(int zoom:new int[]{100,120,160}){
   t.measureBoardCustomized(pane[0],pane[1],5,1,count,mode,zoom,true,false,0,100,100,100);float[][] canonical=new float[count][2];for(int i=0;i<count;i++){canonical[i][0]=t.x(i);canonical[i][1]=t.y(i);}
   for(int first=1;first<count;first++){
    t.measureBoardCustomized(pane[0],pane[1],5,1,count,mode,zoom,true,false,first,100,100,100);
    for(int i=0;i<count;i++){int slot=(i+first)%count;if(Math.abs(t.x(i)-canonical[slot][0])>.01||Math.abs(t.y(i)-canonical[slot][1])>.01)throw new AssertionError("Canonical geometry changed on rotation");}
    cases++;
   }
  }
  System.out.println(cases+" rotation permutation configurations passed");
 }
}
