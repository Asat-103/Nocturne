package com.pocketgrimoire.v2.nativeapp;

/** Android-independent geometry proof: full rings, edge/corner partial arcs and narrow panes. */
public final class RadialGeometrySpec {
    public static void main(String[] args){
        int cases=0;
        for(float density:new float[]{1,1.5f,2.625f})for(int[] pane:new int[][]{{320,580},{580,320},{411,820},{960,600},{600,960},{280,420}})
          for(float tokenDp:new float[]{24,42,58})for(int count=1;count<=5;count++){
            float w=pane[0]*density,h=pane[1]*density,tr=tokenDp*density;
            for(float[] origin:new float[][]{{w/2,h/2},{tr+8*density,h/2},{w-tr-8*density,h/2},{w/2,tr+8*density},{w/2,h-tr-8*density},{tr+8*density,tr+8*density},{w-tr-8*density,tr+8*density},{tr+8*density,h-tr-8*density},{w-tr-8*density,h-tr-8*density}}){
                var p=RadialGeometry.INSTANCE.layout(w,h,density,origin[0],origin[1],tr,count);
                if(p==null)throw new AssertionError("No feasible arc in "+pane[0]+"x"+pane[1]+" n="+count+" token="+tokenDp);
                if(p.getX()!=origin[0]||p.getY()!=origin[1])throw new AssertionError("Origin shifted");
                if(p.direction(origin[0],origin[1])!=-1)throw new AssertionError("Unsafe centre");
                for(int i=0;i<count;i++){
                    var t=p.getTargets().get(i);float r=t.getRadius();
                    if(t.getX()-r<-.01||t.getX()+r>w+.01||t.getY()-r<-.01||t.getY()+r>h+.01)throw new AssertionError("Outside bounds");
                    if(Math.hypot(t.getX()-origin[0],t.getY()-origin[1])<tr+r+4*density)throw new AssertionError("Token overlap");
                    if(p.direction(t.getX(),t.getY())!=i)throw new AssertionError("Directional selection mismatch");
                    for(int j=0;j<i;j++) {var u=p.getTargets().get(j);if(Math.hypot(t.getX()-u.getX(),t.getY()-u.getY())<r+u.getRadius()+3*density)throw new AssertionError("Options overlap");}
                }
                cases++;
            }
          }
        System.out.println(cases+" anchored radial layouts passed");
    }
}
