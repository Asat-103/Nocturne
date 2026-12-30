package com.pocketgrimoire.v2.nativeapp;

import java.util.*;

/** A capacity-aware, corner-safe perimeter rail. Old 0..1000 anchors are the right edge. */
final class FourEdgePacking {
 static final int RIGHT=0, LEFT=1, TOP=2, BOTTOM=3, UNIT=1001;
 static int edge(int packed){return Math.max(0,Math.min(3,packed/UNIT));}
 static int anchor(int packed){return Math.max(0,Math.min(1000,packed%UNIT));}
 static int pack(int side,int anchor){return Math.max(0,Math.min(3,side))*UNIT+Math.max(0,Math.min(1000,anchor));}
 static boolean vertical(int e){return e==RIGHT||e==LEFT;}
 static final class Slot {
  final int side,x,y,size,packed;
  Slot(int s,int x,int y,int size,int packed){this.side=s;this.x=x;this.y=y;this.size=size;this.packed=packed;}
 }
 static int nearestEdge(float x,float y,int w,int h,int previous){
  float[] d={w-x,x,y,h-y}; int best=Math.max(0,Math.min(3,previous));
  for(int i=0;i<4;i++)if(d[i]<d[best]-3)best=i;return best;
 }
 static int point(float x,float y,int w,int h,int size,int gap,int previous){
  int side=nearestEdge(x,y,w,h,previous),inset=size+gap,len=(vertical(side)?h:w)-2*inset;
  float pos=vertical(side)?h-y-inset-size*.5f:x-inset-size*.5f;
  return pack(side,len<=size?500:Math.round(1000*pos/(len-size)));
 }
 static Map<String,Slot> layout(List<String> ids,Map<String,Integer> saved,int width,int height,int size,int gap,String moving,Integer destination){
  LinkedHashMap<String,Slot> out=new LinkedHashMap<>();if(width<=0||height<=0||size<=0)return out;
  int inset=size+Math.max(0,gap);
  int[] lengths={Math.max(0,height-2*inset),Math.max(0,height-2*inset),Math.max(0,width-2*inset),Math.max(0,width-2*inset)};
  @SuppressWarnings("unchecked") ArrayList<String>[] groups=new ArrayList[4];for(int e=0;e<4;e++)groups[e]=new ArrayList<>();
  Map<String,Integer> wants=new HashMap<>();ArrayList<String> priority=new ArrayList<>(ids);
  if(moving!=null&&priority.remove(moving))priority.add(0,moving);
  for(String id:priority){Integer n=id.equals(moving)&&destination!=null?destination:saved.get(id);int side=n==null?RIGHT:edge(n);
   int[] choices={side,side==LEFT?RIGHT:LEFT,TOP,BOTTOM};if(side==TOP||side==BOTTOM)choices=new int[]{side,side==TOP?BOTTOM:TOP,RIGHT,LEFT};
   int chosen=-1;for(int e:choices)if(groups[e].size()<lengths[e]/size){chosen=e;break;}
   if(chosen<0)continue;groups[chosen].add(id);if(n!=null&&side==chosen)wants.put(id,anchor(n));else if(chosen!=side)wants.put(id,500);
  }
  for(int e=0;e<4;e++){
   final int side=e;groups[e].sort(Comparator.comparingInt(ids::indexOf));
   Integer target=moving!=null&&destination!=null&&groups[e].contains(moving)?Math.round(Math.max(0,lengths[e]-size)*anchor(destination)/1000f):null;
   Map<String,Integer> slots=PullTabPacking.layout(groups[e],wants,lengths[e],size,gap,moving,target);
   for(Map.Entry<String,Integer> en:slots.entrySet()){
    int p=en.getValue(),x,y;if(vertical(e)){x=e==RIGHT?width-size:0;y=height-inset-size-p;}
    else{x=inset+p;y=e==TOP?0:height-size;}
    int normalized=lengths[e]==size?500:Math.round(1000f*p/Math.max(1,lengths[e]-size));
    out.put(en.getKey(),new Slot(side,x,y,size,pack(side,normalized)));
   }
  }
  return out;
 }
}
