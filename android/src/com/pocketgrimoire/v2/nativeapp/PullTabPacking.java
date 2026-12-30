package com.pocketgrimoire.v2.nativeapp;

import java.util.*;

/** Pure one-axis packing: persisted fractions survive changes in display and font scale.
 * When there is no room for every 48dp target, extra shortcuts remain available from More. */
final class PullTabPacking {
    private PullTabPacking(){}
    static Map<String,Integer> layout(List<String> input,Map<String,Integer> normalized,int railHeight,int tabHeight,int gap,String movingId,Integer desiredBottom){
        LinkedHashMap<String,Integer> out=new LinkedHashMap<>();
        if(input==null||input.isEmpty()||railHeight<tabHeight||tabHeight<=0)return out;
        int maxBottom=Math.max(0,railHeight-tabHeight),space=Math.max(0,gap);
        int count=Math.min(input.size(),railHeight/tabHeight);
        if(count<=0)return out;
        List<String> ids=new ArrayList<>(input.subList(0,count));
        if(movingId!=null&&input.contains(movingId)&&!ids.contains(movingId)){ids.set(count-1,movingId);}
        final Map<String,Integer> ideal=new HashMap<>(),sourceIndex=new HashMap<>();
        // Default offsets build upwards from the bottom. Cover has breathing space.
        int off=Math.min(Math.max(0,space/2),maxBottom);
        for(int i=ids.size()-1;i>=0;i--){
            String id=ids.get(i);
            sourceIndex.put(id,i);
            Integer n=normalized==null?null:normalized.get(id);
            int want=n==null?off:Math.round(maxBottom*clamp(n,0,1000)/1000f);
            ideal.put(id,clamp(want,0,maxBottom));
            if(i>0)off+=tabHeight+space+coverExtra(id,ids.get(i-1),space);
        }
        if(movingId!=null&&ideal.containsKey(movingId)&&desiredBottom!=null)ideal.put(movingId,clamp(desiredBottom,0,maxBottom));
        ids.sort((a,b)->{int x=Integer.compare(ideal.get(a),ideal.get(b));return x!=0?x:Integer.compare(sourceIndex.get(b),sourceIndex.get(a));});
        int totalBase=(count-1)*tabHeight;
        int free=Math.max(0,maxBottom-totalBase);
        int desiredGap=space;
        int extraCount=0;
        for(int i=1;i<count;i++)if("Cover".equals(ids.get(i))||"Cover".equals(ids.get(i-1)))extraCount++;
        int gapUnits=(count-1)+extraCount*2;
        int fittingGap=gapUnits==0?0:Math.min(desiredGap,free/gapUnits);
        int[] lower=new int[count],upper=new int[count],positions=new int[count],separation=new int[count];
        for(int i=1;i<count;i++){
            separation[i]=tabHeight+fittingGap+coverExtra(ids.get(i),ids.get(i-1),fittingGap);
            lower[i]=lower[i-1]+separation[i];
        }
        upper[count-1]=maxBottom;
        for(int i=count-2;i>=0;i--)upper[i]=upper[i+1]-separation[i+1];
        int anchor=movingId==null?-1:ids.indexOf(movingId);
        if(anchor<0){
            // Nearest valid monotone layout; the upper bounds guarantee space for remaining targets.
            for(int i=0;i<count;i++)positions[i]=clamp(ideal.get(ids.get(i)),Math.max(lower[i],i==0?0:positions[i-1]+separation[i]),upper[i]);
        }else{
            positions[anchor]=clamp(ideal.get(ids.get(anchor)),lower[anchor],upper[anchor]);
            for(int i=anchor-1;i>=0;i--)positions[i]=clamp(ideal.get(ids.get(i)),lower[i],Math.min(upper[i],positions[i+1]-separation[i+1]));
            for(int i=anchor+1;i<count;i++)positions[i]=clamp(ideal.get(ids.get(i)),Math.max(lower[i],positions[i-1]+separation[i]),upper[i]);
        }
        for(int i=0;i<count;i++)out.put(ids.get(i),positions[i]);
        return out;
    }
    private static int coverExtra(String a,String b,int gap){return ("Cover".equals(a)||"Cover".equals(b))?gap*2:0;}
    static Map<String,Integer> normalizedPositions(Map<String,Integer> positions,int railHeight,int tabHeight){
        LinkedHashMap<String,Integer> result=new LinkedHashMap<>();
        int maxBottom=Math.max(0,railHeight-tabHeight);
        if(positions==null)return result;
        for(Map.Entry<String,Integer> e:positions.entrySet()){
            if(e.getKey()==null||e.getValue()==null)continue;
            result.put(e.getKey(),maxBottom==0?0:clamp(Math.round(1000f*e.getValue()/maxBottom),0,1000));
        }
        return result;
    }
    static int clamp(int n,int lo,int hi){return Math.min(hi,Math.max(lo,n));}
}
