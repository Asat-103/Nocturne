package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Color;
import android.text.*;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Native official-Wiki index and a personal, interactive read-only API reader.
 * The glossary index works offline; an article is retrieved only after a tap. */
final class WikiUi {
    private final WikiIndexController indexController=new WikiIndexController(this);
    static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"wiki-public-reader");t.setDaemon(true);return t;});
    private static final WeakHashMap<MainActivity,State> STATES=new WeakHashMap<>();
    static final class State {String query="";int first=0,offset=0;List<WikiClient.Result> remote=null;}
    static final class Topic {
        final String group,title,subtitle;final GrimoireData.Role role;
        Topic(String g,String t,String s){this(g,t,s,null);}
        Topic(String g,String t,String s,GrimoireData.Role r){group=g;title=t;subtitle=s;role=r;}
    }
    // Titles verified in the official Wiki sidebar. Descriptions are brief
    // original navigation labels, not copied article text or a bundled compendium.
    static final Topic[] INDEX={
        new Topic("Getting started","Rules Explanation","Player briefing and game flow"),
        new Topic("Getting started","Setup","Prepare the table and choose the characters"),
        new Topic("Getting started","Glossary","Terms used during play"),
        new Topic("Rulebook","Abilities","Ability timing and interactions"),
        new Topic("Rulebook","States","Alive, dead, drunk and poisoned"),
        new Topic("Rulebook","Teensyville","Small-player games"),
        new Topic("At the table","Storyteller Advice","Running games and adjudicating"),
        new Topic("At the table","Player Strategy","Advice for good and evil players"),
        new Topic("At the table","Script Tool","Custom character lists"),
        new Topic("Editions & characters","Trouble Brewing","Core edition"),
        new Topic("Editions & characters","Bad Moon Rising","Core edition"),
        new Topic("Editions & characters","Sects & Violets","Core edition"),
        new Topic("Editions & characters","Travellers","Players who join and leave"),
        new Topic("Editions & characters","Fabled","Storyteller-selected modifiers"),
        new Topic("Editions & characters","Loric","Special rules and characters"),
        new Topic("Editions & characters","Experimental","Additional released characters"),
        new Topic("Updates","Changelog","Official Wiki changes")
    };
    static void saveAdaptiveState(MainActivity a,android.os.Bundle out){State s=STATES.get(a);if(s==null)return;android.os.Bundle b=new android.os.Bundle();b.putString("query",s.query);b.putInt("first",s.first);b.putInt("offset",s.offset);out.putBundle("nocturne.catalogue.wiki",b);}
    static void restoreAdaptiveState(MainActivity a,android.os.Bundle in){android.os.Bundle b=in.getBundle("nocturne.catalogue.wiki");if(b==null)return;State s=STATES.computeIfAbsent(a,k->new State());s.query=b.getString("query","");s.first=Math.max(0,b.getInt("first"));s.offset=b.getInt("offset");}
    AdaptiveCataloguePane pane;final MainActivity a;final GrimoireData data;final WikiClientSource source;final State state;final WikiClient.Cache cache;
    LinearLayout root;EditText search;TextView status;ListView list;TopicAdapter adapter;Future<?> pending;int generation=0;boolean compactIndex;
    WikiUi(MainActivity a){this(a,new WikiClient(),WikiClient.CACHE);}
    WikiUi(MainActivity a,WikiClientSource source,WikiClient.Cache cache){this.a=a;data=a.data;this.source=source;this.cache=cache;state=STATES.computeIfAbsent(a,k->new State());}
    static void open(MainActivity a,String title){new WikiUi(a).openArticle(title);}
    static String editionTitle(String edition){if(edition==null)return null;return Arrays.asList("tb","bmr","snv","taf").contains(edition)?GrimoireData.EDITIONS.get(edition):null;}
    static void openIndex(MainActivity a){WikiUi ui=new WikiUi(a);ScriptTools.Window w=new ScriptTools.Window(a,"Wiki");w.root.removeView(w.scroll);View content=ui.content(false);content.setPadding(a.dp(16),a.dp(8),a.dp(16),a.dp(12));w.root.addView(content,new LinearLayout.LayoutParams(-1,0,1));w.d.setOnDismissListener(d->ui.cancelSearch());}
    int dp(float n){return a.dp(n);}
    int touch(){return ScriptTools.touch(a);}
    LinearLayout column(){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void add(LinearLayout host,View child,int h,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h);p.topMargin=dp(gap);host.addView(child,p);}
    TextView text(CharSequence s,int size,int color,boolean bold){TextView t=a.text(s==null?"":s.toString(),size,color,false);t.setText(s);if(bold)t.setTypeface(AppTypography.bold(a,data.bodyFont));t.setIncludeFontPadding(false);return t;}
    TextView action(String title,String glyph,boolean primary,Runnable fn){TextView b=a.pill(title,primary,fn);b.setMinHeight(touch());b.setSingleLine(true);b.setEllipsize(TextUtils.TruncateAt.END);b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(13));b.setPadding(dp(6),0,dp(6),0);if(glyph!=null)IconGlyph.apply(b,glyph,primary?MainActivity.ON_ACCENT:MainActivity.TEXT,18,true);return b;}
    TextView icon(String glyph,String description,boolean primary,Runnable fn){TextView b=a.vectorButton(glyph,description,fn);b.setMinWidth(touch());b.setMinHeight(touch());if(primary){b.setBackground(a.bg(MainActivity.GOLD,0,10));IconGlyph.apply(b,glyph,MainActivity.ON_ACCENT,22,false);}return b;}
    static String fold(String s){return s==null?"":s.toLowerCase(Locale.ROOT).trim();}
    static String teamLabel(String team){String[] ids={"townsfolk","outsider","minion","demon","traveller","fabled","loric"},labels={"Townsfolk","Outsider","Minion","Demon","Traveller","Fabled","Loric"};for(int i=0;i<ids.length;i++)if(ids[i].equals(team))return labels[i];return "Character";}
    View content(){return content(true);}
    View content(boolean adaptive){return indexController.content(adaptive);}
    void hideKeyboard(){indexController.hideKeyboard();}
    void cancelSearch(){indexController.cancelSearch();}
    void renderLocal(boolean restore){indexController.renderLocal(restore);}
    void searchOnline(){indexController.searchOnline();}
    void renderRemote(List<WikiClient.Result> results,boolean restore){indexController.renderRemote(results,restore);}
    void openArticle(String title){indexController.openArticle(title);}
    static final class Entry {final String header;final Topic topic;Entry(String s){header=s;topic=null;}Entry(Topic t){topic=t;header=null;}}
    final class TopicAdapter extends BaseAdapter{
        final ArrayList<Entry> entries=new ArrayList<>();
        void replace(List<Topic> topics){entries.clear();String group=null;for(Topic t:topics){if(!Objects.equals(group,t.group)){group=t.group;entries.add(new Entry(group));}entries.add(new Entry(t));}if(entries.isEmpty())entries.add(new Entry("No matches"));notifyDataSetChanged();}
        public int getCount(){return entries.size();}public Object getItem(int i){return entries.get(i);}public long getItemId(int i){return i;}public int getViewTypeCount(){return 2;}public int getItemViewType(int i){return entries.get(i).topic==null?0:1;}public boolean areAllItemsEnabled(){return false;}public boolean isEnabled(int i){return entries.get(i).topic!=null;}
        public View getView(int i,View old,ViewGroup parent){Entry e=entries.get(i);if(e.topic==null){TextView t=old instanceof TextView?(TextView)old:text("",14,MainActivity.GOLD,true);t.setText(e.header);t.setPadding(dp(2),dp(8),dp(2),dp(6));t.setLayoutParams(new AbsListView.LayoutParams(-1,-2));return t;}TopicRow row=old instanceof TopicRow?(TopicRow)old:new TopicRow();row.bind(e.topic);return row;}
    }
    final class TopicRow extends LinearLayout{
        final LinearLayout card;final FrameLayout lead;final ImageView art;final TextView glyph,title,subtitle,arrow;Topic bound;
        TopicRow(){super(a);setOrientation(VERTICAL);setPadding(0,0,0,dp(5));setLayoutParams(new AbsListView.LayoutParams(-1,-2));card=row();card.setPadding(dp(9),dp(7),dp(8),dp(7));card.setMinimumHeight(touch());card.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,12));addView(card,new LinearLayout.LayoutParams(-1,-2));
            lead=new FrameLayout(a);glyph=text("",14,MainActivity.GOLD,false);glyph.setGravity(Gravity.CENTER);IconGlyph.apply(glyph,"book-open-text",MainActivity.GOLD,22,false);lead.addView(glyph,new FrameLayout.LayoutParams(-1,-1));art=new ImageView(a);art.setScaleType(ImageView.ScaleType.FIT_CENTER);art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);lead.addView(art,new FrameLayout.LayoutParams(-1,-1));card.addView(lead,new LinearLayout.LayoutParams(dp(38),dp(38)));
            LinearLayout copy=column();title=text("",14,MainActivity.TEXT,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);subtitle=text("",12,MainActivity.MUTED,false);subtitle.setMaxLines(2);subtitle.setEllipsize(TextUtils.TruncateAt.END);add(copy,title,-2,0);add(copy,subtitle,-2,3);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=dp(8);cp.rightMargin=dp(4);card.addView(copy,cp);
            arrow=text("",13,MainActivity.MUTED,false);arrow.setGravity(Gravity.CENTER);IconGlyph.apply(arrow,"chevron-right",MainActivity.MUTED,18,false);card.addView(arrow,new LinearLayout.LayoutParams(dp(23),dp(32)));card.setClickable(true);card.setFocusable(true);card.setOnClickListener(v->{if(bound!=null)openArticle(bound.title);});a.pressFeedback(card);}
        void bind(Topic t){bound=t;title.setText(t.title);subtitle.setText(t.subtitle);subtitle.setVisibility(t.subtitle.isEmpty()?View.GONE:View.VISIBLE);if(t.role!=null){art.setImageBitmap(data.roleArtAt(t.role,t.role.evil()?"evil":"good",dp(38)));if(art.getDrawable() instanceof BitmapDrawable)((BitmapDrawable)art.getDrawable()).setFilterBitmap(true);glyph.setVisibility(View.GONE);art.setVisibility(View.VISIBLE);}else{art.setImageDrawable(null);art.setVisibility(View.GONE);glyph.setVisibility(View.VISIBLE);String g=t.group;String icon="Getting started".equals(g)?"book-open":"Rulebook".equals(g)?"shield":"At the table".equals(g)?"users":"Editions & characters".equals(g)?"book-marked":"Updates".equals(g)?"refresh-cw":"book-open-text";IconGlyph.apply(glyph,icon,MainActivity.GOLD,22,false);}card.setContentDescription("Open Wiki article: "+t.title);if(pane!=null)pane.register("wiki:"+t.title,card);}
    }

    /** Native editorial article composition is Kotlin; the semantic views and
     * public Wiki reader remain shared, with the same Java entry point. */
    static void renderAlmanac(MainActivity a,GrimoireData.Role role,WikiClient.Article article,LinearLayout host,LinearLayout contents,View referenceAnchor){
        AlmanacArticleRenderer.render(a,role,article,host,contents,referenceAnchor);
    }
    static void renderFlavour(MainActivity a,WikiClient.Article article,LinearLayout host){WikiUi ui=new WikiUi(a);Reader r=ui.new Reader(article.title);for(WikiClient.Block b:article.blocks)if(b.semantic==WikiClient.Semantic.QUOTE&&b.section==WikiClient.Semantic.BODY&&!b.text.isEmpty()){View quote=r.callout(b,"QUOTE");ui.add(host,quote,-2,5);}}

    final class Reader{
        private final WikiReaderPresentation presentation=new WikiReaderPresentation(WikiUi.this,this);
        LinearLayout almanacHost;
        String requested;ScriptTools.Window window;Future<?> job;int token=0;TextView original;Reader(String title){requested=title;}
        void open(){presentation.open();}
        void fetch(){presentation.fetch();}
        void unavailable(){presentation.unavailable();}
        final LinkedHashMap<Integer,View> sectionViews=new LinkedHashMap<>();
        LinearLayout contents;
        int linkedArtBudget;final Set<String> shownRelated=new HashSet<>();
        void render(WikiClient.Article article,boolean sessionCopy){presentation.render(article,sessionCopy);}
        GrimoireData.Role officialRole(String title){return presentation.officialRole(title);}
        String officialEdition(String title){return presentation.officialEdition(title);}
        int teamColor(GrimoireData.Role r){return presentation.teamColor(r);}
        TextView glyph(String name,int color,int size){TextView v=text("",13,color,false);v.setGravity(Gravity.CENTER);IconGlyph.apply(v,name,color,size,false);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
        ImageView roleImage(GrimoireData.Role role,int size){return presentation.roleImage(role,size);}
        View characterHero(GrimoireData.Role r){return presentation.characterHero(r);}
        View editionHero(String code,String title){return presentation.editionHero(code,title);}
        void buildContents(WikiClient.Article article){presentation.buildContents(article);}
        String semanticGlyph(String semantic){return presentation.semanticGlyph(semantic);}
        View sectionHeading(WikiClient.Block b,String semantic){return presentation.sectionHeading(b,semantic);}
        TextView paragraph(WikiClient.Block b,int size){return presentation.paragraph(b,size);}
        void enableLinks(TextView v,List<WikiClient.Run> runs){presentation.enableLinks(v,runs);}
        LinearLayout callout(WikiClient.Block b,String semantic){return presentation.callout(b,semantic);}
        View example(WikiClient.Block b){return presentation.example(b);}
        View listItem(WikiClient.Block b){return presentation.listItem(b);}
        static final class RoleItem {final GrimoireData.Role role;final String label,target;RoleItem(GrimoireData.Role r,String l,String t){role=r;label=l;target=t;}}
        static final class RoleSequence {final List<RoleItem> items;final int end;RoleSequence(List<RoleItem> items,int end){this.items=items;this.end=end;}}
        boolean separators(String text){return presentation.separators(text);}
        List<RoleItem> pureRoles(String text,List<WikiClient.Run> runs){return presentation.pureRoles(text,runs);}
        List<RoleItem> blockRoles(WikiClient.Block b){return presentation.blockRoles(b);}
        RoleSequence roleSequence(List<WikiClient.Block> blocks,int start){return presentation.roleSequence(blocks,start);}
        void fitSingleWord(TextView v,String name,int width){presentation.fitSingleWord(v,name,width);}
        View roleGrid(List<RoleItem> items,int widthPx){return presentation.roleGrid(items,widthPx);}
        int definitionPrefix(WikiClient.Block b){return presentation.definitionPrefix(b);}
        int definitionRun(List<WikiClient.Block> blocks,int i){return presentation.definitionRun(blocks,i);}
        static final class Placement {final WikiClient.Cell cell;final int row,col,rs,cs;Placement(WikiClient.Cell cell,int row,int col,int rs,int cs){this.cell=cell;this.row=row;this.col=col;this.rs=rs;this.cs=cs;}}
        View table(List<WikiClient.Block> rows){return presentation.table(rows);}
        View tableCellView(WikiClient.Cell cell){return presentation.tableCellView(cell);}
        View media(WikiClient.Block b,GrimoireData.Role hero){return presentation.media(b,hero);}
        void collectLinks(List<WikiClient.Run> runs,LinkedHashMap<String,GrimoireData.Role> links,GrimoireData.Role own){presentation.collectLinks(runs,links,own);}
        void addRelated(LinearLayout target,LinkedHashMap<String,GrimoireData.Role> links,GrimoireData.Role own){presentation.addRelated(target,links,own);}
        SpannableString spans(WikiClient.Block b){return spans(b.text,b.runs);}
        SpannableString spans(String value,List<WikiClient.Run> runs){return presentation.spans(value,runs);}
    }
}

