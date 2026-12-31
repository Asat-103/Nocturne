package com.pocketgrimoire.v2.nativeapp;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
public final class PullPackingParity07 {
 public static void main(String[] args)throws Exception{
  Random rng=new Random(7081201);MessageDigest digest=MessageDigest.getInstance("SHA-256");
  List<String> all=List.of("Cover","Night","Notes","Info","Show","Add","Undo","More");
  int cases=0;
  for(int c=0;c<50000;c++){
   List<String> ids=new ArrayList<>(all);Collections.shuffle(ids,rng);ids=new ArrayList<>(ids.subList(0,rng.nextInt(9)));
   int w=90+rng.nextInt(1100),h=90+rng.nextInt(1600),size=30+rng.nextInt(75),gap=rng.nextInt(16);
   Map<String,Integer> anchors=new LinkedHashMap<>();for(String id:ids)if(rng.nextBoolean())anchors.put(id,rng.nextInt(4004));
   String moving=ids.isEmpty()||rng.nextBoolean()?null:ids.get(rng.nextInt(ids.size()));Integer destination=moving==null?null:rng.nextInt(4004);
   Map<String,FourEdgePacking.Slot> slots=FourEdgePacking.layout(ids,anchors,w,h,size,gap,moving,destination);StringBuilder line=new StringBuilder();
   for(Map.Entry<String,FourEdgePacking.Slot> en:slots.entrySet()){FourEdgePacking.Slot s=en.getValue();line.append(en.getKey()).append(':').append(s.side).append(',').append(s.x).append(',').append(s.y).append(',').append(s.size).append(',').append(s.packed).append(';');}
   line.append(PullTabPacking.layout(ids,anchors,h,size,gap,moving,destination)).append('|').append(FourEdgePacking.point(rng.nextFloat()*w,rng.nextFloat()*h,w,h,size,gap,rng.nextInt(4))).append('\n');
   digest.update(line.toString().getBytes(StandardCharsets.UTF_8));cases++;
  }
  System.out.println(cases+" pull packing cases "+HexFormat.of().formatHex(digest.digest()));
 }
}
