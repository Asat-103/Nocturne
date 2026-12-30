package com.pocketgrimoire.v2.nativeapp;

import java.util.*;
import java.util.regex.*;

/** Conservative bag composition based on setup text, not role IDs or balance predictions.
 * Fixed outsider modifiers are solved exactly. Deception, seating, variable, replacement
 * and other complex setup rules are left to the Storyteller, never guessed. */
final class SetupBagPlanner {
 static final String[] TEAMS={"townsfolk","outsider","minion","demon","traveller"};
 static final Pattern BRACKET=Pattern.compile("\\[([^\\]]+)\\]");
 static final Pattern FIXED=Pattern.compile("^\\s*([+-])\\s*([0-9]{1,2})\\s+outsiders?\\s*\\.?\\s*$",Pattern.CASE_INSENSITIVE);
 static final Pattern DECEPTION=Pattern.compile("(?i)\\byou (?:do not know|don't know|think) you are\\b.{0,100}?(?:\\bbut you are not\\b|\\bthink you are\\b|\\bdo not know you are\\b)");
 record Option(String id,String team,String ability,boolean setup){}
 record Rule(boolean safe,int outsiders){}
 static Rule classify(String ability,boolean setup){
  String a=ability==null?"":ability;
  // These semantics describe character identity deception, not an ordinary warning.
  if(DECEPTION.matcher(a).find()||Pattern.compile("(?i)\\byou (?:do not know|don't know) you are\\b").matcher(a).find())return new Rule(false,0);
  Matcher m=BRACKET.matcher(a);int delta=0;boolean found=false;
  while(m.find()){found=true;Matcher n=FIXED.matcher(m.group(1));if(!n.matches())return new Rule(false,0);int v=Integer.parseInt(n.group(2));if(v>15)return new Rule(false,0);delta+=n.group(1).equals("+")?v:-v;if(Math.abs(delta)>15)return new Rule(false,0);}
  if(setup&&!found)return new Rule(false,0);
  return new Rule(true,delta);
 }
 static Integer fixedModifier(String ability){
  Matcher m=BRACKET.matcher(ability==null?"":ability);int delta=0;boolean found=false;
  while(m.find()){found=true;Matcher n=FIXED.matcher(m.group(1));if(!n.matches())return null;int v=Integer.parseInt(n.group(2));if(v>15)return null;delta+=n.group(1).equals("+")?v:-v;if(Math.abs(delta)>15)return null;}
  return found?delta:null;
 }
 private static List<Map<Integer,List<String>>> options(List<Option> pool,int limit,Random random){
  ArrayList<Map<Integer,List<String>>> dp=new ArrayList<>();for(int i=0;i<=limit;i++)dp.add(new LinkedHashMap<>());dp.get(0).put(0,Collections.emptyList());
  ArrayList<Option> shuffled=new ArrayList<>(pool);Collections.shuffle(shuffled,random);
  for(Option o:shuffled){Rule r=classify(o.ability,o.setup);if(!r.safe)continue;
   for(int n=limit;n>0;n--)for(var entry:dp.get(n-1).entrySet()){
    int delta=entry.getKey()+r.outsiders;if(dp.get(n).containsKey(delta))continue;
    ArrayList<String> selected=new ArrayList<>(entry.getValue());selected.add(o.id);dp.get(n).put(delta,selected);
   }
  }
  return dp;
 }
 static List<String> plan(List<Option> pool,int[] base,int adjustment,List<String> existing,Random random){
  if(base==null||base.length!=5||random==null)return null;for(int n:base)if(n<0||n>20)return null;
  ArrayList<List<Option>> teams=new ArrayList<>();for(int i=0;i<5;i++)teams.add(new ArrayList<>());
  Set<String> unique=new HashSet<>();for(Option o:pool){if(o==null||o.id==null||!unique.add(o.id))continue;int team=Arrays.asList(TEAMS).indexOf(o.team);if(team>=0)teams.get(team).add(o);}
  int good=base[0]+base[1];var tf=options(teams.get(0),good,random);var out=options(teams.get(1),good,random);var min=options(teams.get(2),base[2],random).get(base[2]);var dem=options(teams.get(3),base[3],random).get(base[3]);
  Map<Integer,List<String>> evil=new LinkedHashMap<>();for(var m:min.entrySet())for(var d:dem.entrySet()){int delta=m.getKey()+d.getKey();ArrayList<String> list=new ArrayList<>(m.getValue());list.addAll(d.getValue());if(!evil.containsKey(delta)||random.nextBoolean())evil.put(delta,list);}
  List<String> candidate=null;int found=0;
  for(int outsiders=0;outsiders<=good;outsiders++){int townsfolk=good-outsiders;for(var t:tf.get(townsfolk).entrySet())for(var e:evil.entrySet()){
   int need=outsiders-base[1]-adjustment-t.getKey()-e.getKey();List<String> o=out.get(outsiders).get(need);if(o==null)continue;
   if(random.nextInt(++found)==0){candidate=new ArrayList<>(t.getValue());candidate.addAll(o);candidate.addAll(e.getValue());}
  }}
  if(candidate==null)return null;
  // Travellers are public/manual setup, not hidden-role substitutions. Retain selected
  // travellers when possible and fill remaining distinct candidates for seat count.
  LinkedHashSet<String> travellers=new LinkedHashSet<>();Map<String,Option> available=new LinkedHashMap<>();for(Option o:teams.get(4))if(classify(o.ability,o.setup).safe)available.put(o.id,o);
  if(existing!=null)for(String id:existing)if(travellers.size()<base[4]&&available.containsKey(id))travellers.add(id);
  ArrayList<String> rest=new ArrayList<>(available.keySet());Collections.shuffle(rest,random);for(String id:rest)if(travellers.size()<base[4])travellers.add(id);
  if(travellers.size()!=base[4])return null;candidate.addAll(travellers);return candidate;
 }
}
