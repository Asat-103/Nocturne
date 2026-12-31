package com.pocketgrimoire.v2.nativeapp;

import com.nocturne.core.TableLayout;
import java.util.*;
import java.security.MessageDigest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Execute against both legacy and Kotlin core source. Identical SHA-256 output
 * proves exact geometry/solver parity for deterministic fixtures, not just visual
 * similarity. No Android runtime or network is required.
 */
public final class CoreMigrationSpec {
  private static MessageDigest digest;
  private static int assertions;
  private static void check(boolean ok,String msg){assertions++;if(!ok)throw new AssertionError(msg);}
  private static void number(int n){digest.update(ByteBuffer.allocate(4).putInt(n).array());}
  private static void floats(float... points){for(float p:points)number(Float.floatToIntBits(p));}
  private static void text(String n){if(n==null){number(-1);return;}byte[] b=n.getBytes(StandardCharsets.UTF_8);number(b.length);digest.update(b);}
  private static String hex(byte[] b){return HexFormat.of().formatHex(b);}
  private static void table(){
    TableLayout t=new TableLayout();
    int fixtures=0;
    for(float density:new float[]{1,1.5f,2.625f,3.5f})
      for(int[] sz:new int[][]{{300,436},{385,612},{596,176},{620,720},{950,640},{214,335}})
        for(String mode:new String[]{"ring","columns","horseshoe"})
          for(int seats=1;seats<=20;seats++){
            int w=Math.round(sz[0]*density),h=Math.round(sz[1]*density),edge=Math.round(5*density);
            for(int zoom:new int[]{60,80,100,110,120,140}){
              t.measure(w,h,edge,density,seats,mode,zoom);
              int face=t.face(),sw=t.seatWidth(),sh=t.seatHeight();number(face);number(sw);number(sh);
              float x=t.x(0),y=t.y(0);
              for(int j=0;j<seats;j++){floats(t.x(j),t.y(j));check(Float.isFinite(t.x(j))&&Float.isFinite(t.y(j)),"non-finite geometry");}
              t.pin(0,.29f,.85f);
              floats(t.x(0),t.y(0));
              t.measure(w,h,edge,density,seats,mode,zoom);
              check(t.x(0)==x&&t.y(0)==y,"pin contaminated automatic cache");
              fixtures++;
            }
          }
    System.out.println(fixtures+" board geometries, exact coordinate and repeated-measure comparison");
  }
  private static void corners(){
    for(float outer:new float[]{0,4,8,20,48,Float.NaN,Float.POSITIVE_INFINITY,-1})
      for(float gap:new float[]{0,4,12,24,50,Float.NaN,-1})
        for(float factor:new float[]{0,.4f,1}){
          float inner=CornerMath.nominalInner(outer,gap,factor); floats(inner);
          check(inner>=0&&Float.isFinite(inner),"invalid nested radius");
          for(float density:new float[]{1,2.625f,3.5f}){
            float[] r=CornerMath.insetRadii(new float[]{outer,outer+4,outer/2,outer},gap,gap/2,gap+2,gap*2,factor,density);
            floats(r);float[] limited=CornerMath.limitRadii(r,36,22);floats(limited);
            check(limited[0]+limited[2]<=36.001f&&limited[1]+limited[7]<=22.001f,"radii exceed container");
            check(r.length==8&&limited.length==8,"wrong corner count");
          }
        }
  }
  private static void bag(){
    String[] abilities={null,"","Each night, choose a player.","[+2 Outsiders]","[-1 Outsider]",
      "Thing [+1 Outsider] [-2 Outsiders]","[+1 or +2 Outsiders]","[2 Demons]","[+16 Outsiders]",
      "[+15 Outsiders] [+1 Outsider]","You do not know you are the Drunk","You think you are good but you are not",
      "Choose a person. [+ 2 outsiders.]","[+00 Outsiders]","[none]"};
    for(String a:abilities)for(boolean setup:new boolean[]{false,true}){
      var rule=SetupBagPlanner.classify(a,setup);number(rule.safe()?1:0);number(rule.outsiders());
      Integer modifier=SetupBagPlanner.fixedModifier(a);number(modifier==null?Integer.MIN_VALUE:modifier);
    }
    List<SetupBagPlanner.Option> pool=new ArrayList<>();
    for(String team:SetupBagPlanner.TEAMS)for(int i=0;i<12;i++)
      pool.add(new SetupBagPlanner.Option(team+i,team,abilities[i],i==3||i==7||i==8));
    pool.add(new SetupBagPlanner.Option("duplicate","bogus","",false));
    pool.add(new SetupBagPlanner.Option("duplicate","townsfolk","",false));
    pool.add(null);
    for(int n=5;n<=20;n++) {
      int x=Math.min(n,15);
      int[] old=x<=6?new int[]{3,x-5,1,1}:x<=9?new int[]{5,x-7,1,1}:x<=12?new int[]{7,x-10,2,1}:new int[]{9,x-13,3,1};
      int[] base={old[0],old[1],old[2],old[3],Math.max(0,n-15)};
      for(int adjust=-2;adjust<=2;adjust++)for(int seed=0;seed<64;seed++){
        var result=SetupBagPlanner.plan(pool,base,adjust,List.of("traveller2","traveller1"),new Random(seed));
        if(result==null){number(-1);continue;}
        number(result.size());for(String id:result)text(id);
        check(result.size()==n&&new HashSet<>(result).size()==n,"invalid randomized bag count");
        int good=0,out=0,evil=0,trav=0,delta=0;
        for(String id:result){
          var role=pool.stream().filter(Objects::nonNull).filter(p->id.equals(p.id())).findFirst().orElseThrow();
          var rule=SetupBagPlanner.classify(role.ability(),role.setup());
          check(rule.safe(),"unsafe automatic role");
          if(role.team().equals("townsfolk"))good++;
          if(role.team().equals("outsider")){good++;out++;}
          if(role.team().equals("minion")||role.team().equals("demon"))evil++;
          if(role.team().equals("traveller"))trav++;else delta+=rule.outsiders();
        }
        check(good==base[0]+base[1]&&evil==base[2]+base[3]&&trav==base[4]&&out==base[1]+adjust+delta,"incorrect composition");
      }
    }
    System.out.println("5,120 seeded bag cases, 30 fixed/complex setup metadata cases");
  }
  public static void main(String[] args)throws Exception{
    digest=MessageDigest.getInstance("SHA-256");table();corners();bag();
    String hash=hex(digest.digest());
    check(hash.equals("8d3b75e0b4c51306c56535fd7b57b477d5ef5fb7eee418cde73172b300db1423"),"V8 core parity digest: "+hash);
    System.out.println("CORE_PARITY_SHA256="+hash);
    System.out.println(assertions+" invariant checks");
  }
}

