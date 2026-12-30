package com.pocketgrimoire.v2.nativeapp;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.Consumer;

/** Canonical reusable list/detail workspace. Compact never builds a second pane;
 * semantic selection keys survive the same Activity's configuration rebuild.
 * Every renderer receives the actual local pane width, not display width. */
final class AdaptiveCataloguePane {
    private static final WeakHashMap<MainActivity,Map<String,String>> SELECTIONS=new WeakHashMap<>();private static final WeakHashMap<View,Integer> WIDTH_HINTS=new WeakHashMap<>();
    private static final WeakHashMap<MainActivity,WeakReference<AdaptiveCataloguePane>> ACTIVE=new WeakHashMap<>();
    private record CompactMark(String key,long ticket){}
    private static final WeakHashMap<MainActivity,Map<String,CompactMark>> COMPACT_ACTIVE=new WeakHashMap<>();private static long compactEpoch;
    final MainActivity a;final String channel,placeholder;final LinearLayout root,list;final FrameLayout detail;
    final int listWidth,detailWidth;final Map<View,Mark> cards=new WeakHashMap<>();String shown="";long generation;Runnable dismiss;
    private record Mark(String key,String alias,Drawable foreground){}
    static AdaptiveCataloguePane mount(MainActivity a,LinearLayout parent,String channel,String placeholder){
        AdaptiveWindow window=AdaptiveWindow.of(a);if(!window.cataloguePane())return null;
        int width=Math.max(0,window.contentWidthPx()-a.dp(28));int gap=a.dp(14),minList=a.dp(276),minDetail=a.dp(340);
        if(window.separatingHinge()!=null){int safety=Math.max(4,Math.round(window.density*8));int left=window.leftPanePx()-window.railWidthPx()-a.dp(14)-safety;gap=window.hingeGapPx()+2*safety;return new AdaptiveCataloguePane(a,parent,channel,placeholder,width,gap,Math.max(1,left),1,left);}
        if(width<minList+minDetail+gap)return null;
        return new AdaptiveCataloguePane(a,parent,channel,placeholder,width,gap,minList,minDetail,0);
    }
    private AdaptiveCataloguePane(MainActivity a,LinearLayout parent,String channel,String placeholder,int width,int gap,int minList,int minDetail,int hingeLeft){
        this.a=a;this.channel=channel;this.placeholder=placeholder;COMPACT_ACTIVE.computeIfAbsent(a,k->new HashMap<>()).remove(channel);root=a.row();root.setGravity(Gravity.TOP);root.setTag(this);root.setClipChildren(false);
        int estimate=Math.max(minList,Math.min(a.dp(440),Math.round(width*.39f)));
        listWidth=hingeLeft>0?hingeLeft:Math.max(minList,Math.min(estimate,width-gap-minDetail));detailWidth=Math.max(minDetail,width-listWidth-gap);
        list=a.vertical();list.setTag(this);list.setClipChildren(false);root.addView(list,new LinearLayout.LayoutParams(listWidth,-1));
        detail=new FrameLayout(a);detail.setTag(this);detail.setClipChildren(true);detail.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,18));LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-1,1);right.leftMargin=gap;root.addView(detail,right);
        parent.addView(root,new LinearLayout.LayoutParams(-1,0,1));ACTIVE.put(a,new WeakReference<>(this));root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){ACTIVE.put(a,new WeakReference<>(AdaptiveCataloguePane.this));}public void onViewDetachedFromWindow(View v){if(active(a)==AdaptiveCataloguePane.this)ACTIVE.remove(a);if(dismiss!=null)dismiss.run();dismiss=null;cards.clear();}});
        empty();
    }
    static void saveState(MainActivity a,android.os.Bundle out){if(out==null)return;android.os.Bundle keys=new android.os.Bundle();Map<String,String> values=SELECTIONS.get(a);if(values!=null)for(Map.Entry<String,String> e:values.entrySet())if(e.getKey().length()<80&&e.getValue().length()<512)keys.putString(e.getKey(),e.getValue());out.putBundle("nocturne.catalogue.selection",keys);CharactersUi.saveAdaptiveState(a,out);WikiUi.saveAdaptiveState(a,out);ScriptTools.saveAdaptiveState(a,out);HomebrewBrowseUi.saveAdaptiveState(a,out);}
    static void restoreState(MainActivity a,android.os.Bundle in){if(in==null)return;android.os.Bundle keys=in.getBundle("nocturne.catalogue.selection");if(keys!=null){Map<String,String> values=SELECTIONS.computeIfAbsent(a,k->new HashMap<>());for(String channel:keys.keySet()){String key=keys.getString(channel,"");if(channel.length()<80&&key.length()<512&&!key.isEmpty())values.put(channel,key);}}CharactersUi.restoreAdaptiveState(a,in);WikiUi.restoreAdaptiveState(a,in);ScriptTools.restoreAdaptiveState(a,in);HomebrewBrowseUi.restoreAdaptiveState(a,in);}
    static String remembered(MainActivity a,String channel){Map<String,String> values=SELECTIONS.get(a);return values==null?"":values.getOrDefault(channel,"");}
    static boolean compactRestored(MainActivity a,String channel,String key){return compactTicket(a,channel,key)>0;}
    static long compactTicket(MainActivity a,String channel,String key){Map<String,CompactMark> values=COMPACT_ACTIVE.get(a);CompactMark mark=values==null?null:values.get(channel);return mark!=null&&key.equals(mark.key)?mark.ticket:0;}
    static void beginReflow(MainActivity a){COMPACT_ACTIVE.remove(a);}
    static void restoreCompact(MainActivity a,View host,String channel,String key,Runnable action){if(key==null||key.isEmpty()||!key.equals(remembered(a,channel))||compactRestored(a,channel,key))return;host.post(()->{AdaptiveCataloguePane active=active(a);if(!host.isAttachedToWindow()||active!=null&&active.root.isAttachedToWindow()||!key.equals(remembered(a,channel))||compactRestored(a,channel,key))return;COMPACT_ACTIVE.computeIfAbsent(a,k->new HashMap<>()).put(channel,new CompactMark(key,++compactEpoch));action.run();});}
    static void closeCompact(MainActivity a,String channel,String key,long ticket){if(ticket<=0||compactTicket(a,channel,key)!=ticket)return;COMPACT_ACTIVE.get(a).remove(channel);if(!a.isChangingConfigurations()&&!AdaptiveWindow.of(a).cataloguePane()){Map<String,String> values=SELECTIONS.get(a);if(values!=null&&key.equals(values.get(channel)))values.remove(channel);}}
    static AdaptiveCataloguePane active(MainActivity a){WeakReference<AdaptiveCataloguePane> ref=ACTIVE.get(a);return ref==null?null:ref.get();}
    static AdaptiveCataloguePane of(View v){for(View x=v;x!=null;){Object tag=x.getTag();if(tag instanceof AdaptiveCataloguePane)return (AdaptiveCataloguePane)tag;ViewParent p=x.getParent();x=p instanceof View?(View)p:null;}return null;}
    /** Layout estimates usable width before initial measure, with actual width preferred. */
    static void hint(View host,int width){if(host!=null&&width>0)WIDTH_HINTS.put(host,width);}
    static int width(View v,MainActivity a,int fallback){if(v!=null&&v.getWidth()>0)return v.getWidth()-v.getPaddingLeft()-v.getPaddingRight();for(View x=v;x!=null;){Integer hint=WIDTH_HINTS.get(x);if(hint!=null)return hint;ViewParent parent=x.getParent();x=parent instanceof View?(View)parent:null;}AdaptiveCataloguePane pane=of(v);if(pane!=null){for(View x=v;x!=null;){if(x==pane.list)return pane.listWidth;if(x==pane.detail)return Math.min(pane.detailWidth,a.dp(760));ViewParent p=x.getParent();x=p instanceof View?(View)p:null;}}return fallback;}
    String selected(){return SELECTIONS.computeIfAbsent(a,k->new HashMap<>()).getOrDefault(channel,"");}
    boolean selected(String key){return key!=null&&key.equals(selected());}
    void select(String key){SELECTIONS.computeIfAbsent(a,k->new HashMap<>()).put(channel,key);shown=key;paintCards();}
    void register(String key,View card){register(key,"",card);}
    void register(String key,String alias,View card){Mark prior=cards.get(card);Drawable foreground=prior==null?card.getForeground():prior.foreground;cards.put(card,new Mark(key,alias,foreground));paint(card,cards.get(card));}
    void paintCards(){for(Map.Entry<View,Mark> entry:new ArrayList<>(cards.entrySet()))if(entry.getKey()!=null)paint(entry.getKey(),entry.getValue());}
    void paint(View card,Mark mark){boolean on=selected(mark.key)||!mark.alias.isEmpty()&&selected(mark.alias);card.setSelected(on);card.setActivated(on);card.setForeground(on?outline():mark.foreground);}
    Drawable outline(){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(Color.TRANSPARENT);d.setStroke(Math.max(1,a.dp(2)),MainActivity.GOLD);d.setCornerRadius(a.dp(a.corner(12)));return d;}
    void restore(String key,Runnable action){if(!selected(key)||!shown.isEmpty())return;long epoch=generation;root.post(()->{if(epoch==generation&&root.isAttachedToWindow()&&selected(key)&&shown.isEmpty())action.run();});}
    void attach(String key,LinearLayout content,Runnable onDismiss){if(dismiss!=null)dismiss.run();generation++;select(key);detail.removeAllViews();dismiss=onDismiss;int cap=a.dp(760);FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(detailWidth>cap?cap:-1,-1,Gravity.CENTER);detail.addView(content,p);}
    boolean contains(View v){for(View x=v;x!=null;){if(x==detail)return true;ViewParent p=x.getParent();x=p instanceof View?(View)p:null;}return false;}
    void clear(){SELECTIONS.computeIfAbsent(a,k->new HashMap<>()).remove(channel);shown="";generation++;if(dismiss!=null)dismiss.run();dismiss=null;paintCards();empty();}
    void empty(){detail.removeAllViews();LinearLayout message=a.vertical();message.setGravity(Gravity.CENTER);message.setPadding(a.dp(24),a.dp(24),a.dp(24),a.dp(24));TextView icon=a.text("",16,MainActivity.GOLD,false);IconGlyph.apply(icon,"book-open",MainActivity.GOLD,42,false);icon.setGravity(Gravity.CENTER);message.addView(icon,new LinearLayout.LayoutParams(a.dp(64),a.dp(64)));TextView title=a.text(placeholder,18,MainActivity.GOLD,true);title.setGravity(Gravity.CENTER);a.add(message,title,-1,-2,12);TextView sub=a.text("Choose an item from the list",13,MainActivity.MUTED,false);sub.setGravity(Gravity.CENTER);a.add(message,sub,-1,-2,4);detail.addView(message,new FrameLayout.LayoutParams(-1,-1));}
    void page(String key,String title,Consumer<LinearLayout> builder){LinearLayout root=a.vertical();LinearLayout head=a.row();head.setPadding(a.dp(12),a.dp(5),a.dp(8),a.dp(5));TextView caption=a.title(title,21);caption.setMaxLines(2);head.addView(caption,new LinearLayout.LayoutParams(0,-2,1));head.addView(a.vectorButton("x","Close detail",this::clear),new LinearLayout.LayoutParams(a.dp(48),a.dp(48)));a.add(root,head,-1,-2,3);LinearLayout body=a.vertical();body.setPadding(a.dp(12),0,a.dp(12),a.dp(10));root.addView(body,new LinearLayout.LayoutParams(-1,0,1));attach(key,root,null);builder.accept(body);}
}
