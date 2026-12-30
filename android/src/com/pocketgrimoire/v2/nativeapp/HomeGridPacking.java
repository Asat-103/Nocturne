package com.pocketgrimoire.v2.nativeapp;
import java.util.*;
/** Ordered native-grid packing with stable keys and deterministic no-overlap spans. */
final class HomeGridPacking {
    static final class Cell {
        final int col,row,width,height;
        Cell(int c,int r,int w,int h){col=c;row=r;width=w;height=h;}
    }
    static final class Layout {
        final Map<String,Cell> cells;
        final int rows;
        Layout(Map<String,Cell> c,int r){cells=Collections.unmodifiableMap(c);rows=r;}
    }
    static int spanWidth(int size){switch(size){case 2:case 3:return 2;case 4:case 6:return 3;default:return 1;}}
    static int spanHeight(int size){return size==3||size==5||size==6?2:1;}
    static String sizeLabel(int size){return spanWidth(size)+" × "+spanHeight(size);}
    static Layout pack(List<String> keys,Map<String,Integer> sizes,int columns){
        if(columns<1||columns>12||keys.size()>1000||new HashSet<>(keys).size()!=keys.size())throw new IllegalArgumentException("Invalid grid");
        ArrayList<boolean[]> used=new ArrayList<>();LinkedHashMap<String,Cell> result=new LinkedHashMap<>();
        int start=0,height=0;
        for(String key:keys){
            int size=sizes.getOrDefault(key,1);if(size<1||size>6)size=1;
            int w=Math.min(columns,spanWidth(size)),h=spanHeight(size);
            // Row-major anchors never move backwards, so visible order matches persisted/script order.
            int i=start;
            for(;;i++){
                int row=i/columns,col=i%columns;if(col+w>columns)continue;
                while(used.size()<row+h)used.add(new boolean[columns]);
                boolean fits=true;for(int y=row;y<row+h;y++)for(int x=col;x<col+w;x++)if(used.get(y)[x])fits=false;
                if(!fits)continue;
                for(int y=row;y<row+h;y++)for(int x=col;x<col+w;x++)used.get(y)[x]=true;
                result.put(key,new Cell(col,row,w,h));height=Math.max(height,row+h);start=i+1;break;
            }
        }
        return new Layout(result,height);
    }
}
