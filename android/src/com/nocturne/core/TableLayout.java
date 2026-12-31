package com.nocturne.core;

/** Pure table geometry. Inputs are physical pixels, saved positions are normalized.
 * A board owns one instance. Repeated measures reuse the baseline and output arrays. */
public final class TableLayout {
    private int width, height, inset, count = -1, baseline, unit, face, nodeW, nodeH;
    private float density;
    private String mode;
    private float[][] points;
    private boolean grid;
    private int cols;
    private int dp(int size) { return Math.round(size * density); }
    public int face() { return face; }
    public int seatWidth() { return nodeW; }
    public int seatHeight() { return nodeH; }
    public float x(int i) { return points[i][0]; }
    public float y(int i) { return points[i][1]; }
    public void measure(int w,int h,int edge,float scale,int n,String arrangement,int percent) {
        if(n!=count || w!=width || h!=height || edge!=inset || scale!=density || !java.util.Objects.equals(mode,arrangement)){
            if(count!=n) points=new float[n][2];
            count=n; width=w; height=h; inset=edge; density=scale; mode=arrangement;
            chooseBaseline();
        }
        int fit=Math.min(width-dp(10),height-dp(20))-2*inset;
        face=Math.max(1,Math.min(fit,Math.round(baseline*Math.max(60,Math.min(140,percent))/100f)));
        nodeW=Math.max(1,Math.min(width-2*inset,Math.max(unit,face+dp(10))));
        nodeH=Math.max(1,Math.min(height-2*inset,Math.max(unit,face+dp(20))));
        position(nodeW,nodeH);
        if(face>baseline) spread();
    }
    public void pin(int i,float x,float y) {
        if(!Float.isFinite(x)||!Float.isFinite(y))return;
        points[i][0]=bound(x*width,width,nodeW);
        points[i][1]=bound(y*height,height,nodeH);
    }
    private float bound(float p,int extent,int seat){
        float margin=Math.min(extent*.5f,inset+seat*.5f);
        return Math.max(margin,Math.min(extent-margin,p));
    }
    private void chooseBaseline(){
        grid=false; unit=dp(48);
        int low=0,high=dp(112);
        while(low<high){
            int size=(low+high+1)/2;
            int w=Math.max(unit,size+dp(10)),h=Math.max(unit,size+dp(20));
            position(w,h);
            if(fits(w,h))low=size;else high=size-1;
        }
        baseline=low;
        if(count<2 || baseline>=dp(48))return;
        // Use all rows only when an ellipse would make the faces illegible.
        int best=0,bestCols=1,bestUnit=unit;
        for(int c=1;c<=count;c++){
            int rows=(count+c-1)/c;
            int cw=(width-2*inset)/c, ch=(height-2*inset)/rows;
            int possible=Math.min(cw-dp(12),ch-dp(22));
            if(possible>best){best=possible;bestCols=c;bestUnit=Math.min(unit,Math.min(cw,ch));}
        }
        if(best>baseline){
            cols=bestCols;grid=true;unit=bestUnit;
            baseline=Math.min(dp(84),best);
        }
    }
    private boolean fits(int w,int h){
        if(w>width-2*inset||h>height-2*inset)return false;
        for(int i=0;i<count;i++)for(int j=0;j<i;j++)
            if(Math.abs(x(i)-x(j))<w+dp(2)&&Math.abs(y(i)-y(j))<h+dp(2))return false;
        return true;
    }
    private void position(int w,int h){
        float cx=width*.5f,cy=height*.5f,rx=Math.max(0,cx-inset-w*.5f),ry=Math.max(0,cy-inset-h*.5f);
        for(int i=0;i<count;i++){
            float px=cx,py=cy;
            if(grid){
                int row=i/cols,rows=(count+cols-1)/cols,len=Math.min(cols,count-row*cols);
                int k=row%2==0?i%cols:len-1-i%cols;
                if(len>1)px=cx+rx*(2f*k/(len-1)-1);
                if(rows>1)py=cy+ry*(2f*row/(rows-1)-1);
            }else if(count>1&&"columns".equals(mode)){
                int left=(count+1)/2,n=i<left?left:count-left;
                px=cx+(i<left?-rx:rx)*.78f;
                if(n>1)py=cy+ry*(2f*(i%left)/(n-1)-1);
            }else if(count>1){
                double a="horseshoe".equals(mode)?Math.toRadians(132+276d*i/(count-1)):Math.PI*(2d*i/count-.5);
                px+=rx*(float)Math.cos(a);py+=ry*(float)Math.sin(a);
            }
            points[i][0]=px;points[i][1]=py;
        }
    }
    private void spread(){
        for(int pass=0;pass<12;pass++){
            boolean changed=false;
            for(int i=0;i<count;i++)for(int j=0;j<i;j++){
                float dx=x(i)-x(j),dy=y(i)-y(j),dist=(float)Math.hypot(dx,dy);
                float min=face*.94f+dp(3)+(Math.abs(dx)<face*.62f?dp(17):0);
                if(dist<.01f||dist>=min-.5f)continue;
                float by=(min-dist)*.5f/dist;
                for(int sign=-1;sign<=1;sign+=2){
                    int k=sign==1?i:j;
                    points[k][0]=bound(x(k)+sign*by*dx,width,nodeW);
                    points[k][1]=bound(y(k)+sign*by*dy,height,nodeH);
                }
                changed=true;
            }
            if(!changed)break;
        }
    }
}
