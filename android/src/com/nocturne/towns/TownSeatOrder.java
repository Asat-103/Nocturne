package com.nocturne.towns;
import java.util.*;

/** Clockwise public seat ordering. Only seat IDs cross this boundary: position samples remain host-local. */
public final class TownSeatOrder {
 private TownSeatOrder(){}
 public record Point(UUID peerId,double x,double y){}
 public static List<UUID> clockwise(List<Point> points,List<UUID> previous){
  Objects.requireNonNull(points);Objects.requireNonNull(previous);if(points.size()>40)throw new IllegalArgumentException("Too many seats");
  LinkedHashMap<UUID,Integer> prior=new LinkedHashMap<>();for(UUID id:previous)if(id!=null&&!prior.containsKey(id))prior.put(id,prior.size());
  final int count=points.size();Map<UUID,Long> angles=new HashMap<>();Map<UUID,Integer> fallback=new HashMap<>();ArrayList<UUID> result=new ArrayList<>();
  for(int i=0;i<count;i++){
   Point pt=Objects.requireNonNull(points.get(i));UUID id=Objects.requireNonNull(pt.peerId());if(angles.containsKey(id))throw new IllegalArgumentException("Duplicate seat");
   int stable=prior.getOrDefault(id,i);fallback.put(id,stable);double x=pt.x()-.5,y=pt.y()-.5,angle;
   if(!Double.isFinite(x)||!Double.isFinite(y)||Math.hypot(x,y)<.035)angle=2*Math.PI*(count==0?0:stable%count)/(double)Math.max(1,count);
   else{angle=Math.atan2(y,x)+Math.PI/2;if(angle<0)angle+=2*Math.PI;if(angle>=2*Math.PI)angle-=2*Math.PI;}
   long q=Math.round(angle*1_000_000d);if(q>=Math.round(2*Math.PI*1_000_000d))q=0;angles.put(id,q);result.add(id);
  }
  result.sort(Comparator.<UUID>comparingLong(angles::get).thenComparingInt(fallback::get).thenComparing(UUID::toString));return Collections.unmodifiableList(result);
 }
 /** Approximate unmeasured default positions; actual dragged/laid-out host centers take precedence. */
 public static double[] defaultPoint(int i,int count,String mode){
  if(count<=0||i<0||i>=count)return new double[]{Double.NaN,Double.NaN};
  if("columns".equals(mode)){int rows=(count+1)/2,c=i/rows,r=i%rows,len=c==0?rows:count-rows;return new double[]{c==0?.18:.82,len<2?.5:.12+r*.76/(len-1d)};}
  double a="horseshoe".equals(mode)?Math.toRadians(132+(count<2?.5:(double)i/(count-1))*276):-Math.PI/2+2*Math.PI*i/count;
  return new double[]{.5+.40*Math.cos(a),.5+.40*Math.sin(a)};
 }
}
