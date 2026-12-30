package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.content.res.Configuration;

/** Observed current window geometry, not device model/orientation. Width classes
 * match Android adaptive guidance; two-pane feasibility also requires height. */
final class AdaptiveWindow {
 enum Size {COMPACT, MEDIUM, EXPANDED}
 final int widthPx,heightPx,widthDp,heightDp;
 final float density;
 final Size size;
 private final Rect full,area,hinge;
 private final boolean home;
 private AdaptiveWindow(int w,int h,float d,Rect separating,boolean span,boolean home){
  density=Math.max(.5f,d);full=new Rect(0,0,Math.max(1,w),Math.max(1,h));this.home=home;
  Rect gap=separating==null?null:new Rect(separating);
  if(gap!=null){if(gap.width()==0&&gap.height()>0)gap.right++;if(gap.height()==0&&gap.width()>0)gap.bottom++;if(!gap.intersect(full)||gap.width()<=0||gap.height()<=0)gap=null;}
  boolean vertical=gap!=null&&gap.height()>=full.height()/2&&gap.height()>gap.width();
  boolean horizontal=gap!=null&&!vertical;
  boolean canSpan=span&&(vertical&&gap.left>=px(320)&&full.right-gap.right>=px(280)&&full.height()>=px(480)||horizontal&&!home&&full.width()>=px(720)&&gap.top>=px(400)&&full.bottom-gap.bottom>=px(260));
  Rect safe=new Rect(full);
  if(gap!=null&&!canSpan){if(vertical){if(gap.left>=full.right-gap.right)safe.right=gap.left;else safe.left=gap.right;}else if(horizontal){if(gap.top>=full.bottom-gap.bottom)safe.bottom=gap.top;else safe.top=gap.bottom;}}
  if(safe.width()<=0||safe.height()<=0)safe.set(full);
  area=safe;hinge=canSpan?new Rect(gap):null;
  if(hinge!=null)hinge.offset(-area.left,-area.top);
  widthPx=area.width();heightPx=area.height();widthDp=Math.round(widthPx/density);heightDp=Math.round(heightPx/density);size=widthDp<600?Size.COMPACT:widthDp<840?Size.MEDIUM:Size.EXPANDED;
 }
 private int px(float n){return Math.round(n*density);}
 static AdaptiveWindow geometry(int w,int h,float density,Rect separating,boolean span,boolean home){return new AdaptiveWindow(w,h,density,separating,span,home);}
 static AdaptiveWindow of(MainActivity h){return forScene(h,h.screen);}
 static AdaptiveWindow forScene(MainActivity h,String scene){Configuration c=h.getResources().getConfiguration();float d=h.getResources().getDisplayMetrics().density;int w=h.adaptiveMeasuredWidthPx>0?h.adaptiveMeasuredWidthPx:c.screenWidthDp>0?Math.round(c.screenWidthDp*d):h.getResources().getDisplayMetrics().widthPixels;int height=h.adaptiveMeasuredHeightPx>0?h.adaptiveMeasuredHeightPx:c.screenHeightDp>0?Math.round(c.screenHeightDp*d):h.getResources().getDisplayMetrics().heightPixels;boolean home="home".equals(scene);Rect fold=h.adaptiveSeparatingHinge;boolean settingsSpan=h.currentHomeTab==4&&fold!=null&&fold.left>=Math.round(320*d)&&w-fold.right>=Math.round(320*d);boolean span="board".equals(scene)||home&&(h.currentHomeTab==0||h.currentHomeTab==1||h.currentHomeTab==6||h.currentHomeTab==7||settingsSpan);return geometry(w,height,d,h.adaptiveSeparatingHinge,span,home);}
 boolean workspace(){return heightDp>=480&&(widthDp>=720||hinge!=null);}
 boolean rail(){return home&&((heightDp>=480&&widthDp>=840)||(heightDp<480&&widthDp>=600))&&(hinge==null||leftPanePx()>=px(400));}
 int railWidthPx(){return rail()?px(94):0;}
 int contentWidthPx(){return Math.max(1,widthPx-railWidthPx());}
 int contentWidthDp(){return Math.round(contentWidthPx()/density);}
 boolean cataloguePane(){return workspace()&&((hinge==null&&contentWidthDp()>=720)||(hinge!=null&&leftPanePx()-railWidthPx()>=px(300)&&rightPanePx()>=px(280)));}
 Rect separatingHinge(){return hinge==null?null:new Rect(hinge);}
 Rect safeBounds(){return new Rect(area);}
 Rect fullBounds(){return new Rect(full);}
 boolean horizontalHinge(){return hinge!=null&&hinge.width()>hinge.height();}
 int topPanePx(){return horizontalHinge()?hinge.top:heightPx;}
 int bottomPanePx(){return horizontalHinge()?heightPx-hinge.bottom:0;}
 int leftPanePx(){return hinge==null||horizontalHinge()?widthPx:hinge.left;}
 int rightPanePx(){return hinge==null||horizontalHinge()?0:widthPx-hinge.right;}
 int hingeGapPx(){return hinge==null?0:horizontalHinge()?hinge.height():hinge.width();}
 String topology(){return size+"/"+workspace()+"/"+rail()+"/"+(hinge==null?"flat":hinge.flattenToString())+"/"+area.flattenToString();}
}
