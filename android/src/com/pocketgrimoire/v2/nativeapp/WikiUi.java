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
    View content(boolean adaptive){
        LinearLayout outer=column();pane=adaptive&&a.currentHomeTab==7?AdaptiveCataloguePane.mount(a,outer,"wiki","Official Wiki reader"):null;root=pane==null?outer:pane.list;root.setFocusableInTouchMode(true);root.setPadding(0,dp(2),0,0);
        android.content.res.Configuration config=a.getResources().getConfiguration();compactIndex=config.screenHeightDp<500&&config.screenWidthDp>config.screenHeightDp;
        LinearLayout sourceRow=row();LinearLayout credit=column();add(credit,text(compactIndex?"BOTC Wiki":"Blood on the Clocktower Wiki",14,MainActivity.GOLD,true),-2,0);add(credit,text("The Pandemonium Institute",compactIndex?10:11,MainActivity.MUTED,false),-2,3);sourceRow.addView(credit,new LinearLayout.LayoutParams(0,-2,1));
        TextView official=icon("external-link","Open official Wiki",false,()->a.openSite(WikiClient.original("Main Page")));sourceRow.addView(official,new LinearLayout.LayoutParams(touch(),touch()));TextView offline=icon("rotate-cw","Check for updated official almanacs",false,()->OfficialAlmanacs.showDownload(a));sourceRow.addView(offline,new LinearLayout.LayoutParams(touch(),touch()));if(!compactIndex)add(root,sourceRow,-2,0);
        LinearLayout find=row();search=a.edit("Search the Wiki",state.query);search.setSingleLine(true);search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(13));search.setPadding(dp(10),0,dp(10),0);search.setBackground(a.bg(MainActivity.PANEL,MainActivity.GOLD,10));search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);search.setContentDescription("Search the Wiki");find.addView(search,new LinearLayout.LayoutParams(0,touch(),1));
        TextView submit=icon("search","Search official Wiki online",true,this::searchOnline);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(touch(),touch());sp.leftMargin=dp(6);find.addView(submit,sp);if(compactIndex){LinearLayout toolbar=row();toolbar.addView(sourceRow,new LinearLayout.LayoutParams(0,-2,1.1f));LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(0,-2,2f);fp.leftMargin=dp(7);toolbar.addView(find,fp);add(root,toolbar,-2,0);}else add(root,find,-2,7);
        status=text("",12,MainActivity.MUTED,false);status.setPadding(dp(2),dp(1),dp(2),0);add(root,status,-2,6);
        list=new ListView(a);list.setDivider(null);list.setDividerHeight(0);list.setSelector(new ColorDrawable(Color.TRANSPARENT));list.setVerticalScrollBarEnabled(false);list.setClipToPadding(false);list.setPadding(0,dp(2),0,dp(5));adapter=new TopicAdapter();list.setAdapter(adapter);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,0,1);lp.topMargin=dp(2);root.addView(list,lp);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){state.query=s.toString();state.remote=null;state.first=state.offset=0;cancelSearch();renderLocal(false);}public void afterTextChanged(Editable s){}});
        search.setOnEditorActionListener((v,action,event)->{searchOnline();return true;});list.setOnScrollListener(new AbsListView.OnScrollListener(){public void onScrollStateChanged(AbsListView v,int s){}public void onScroll(AbsListView v,int first,int count,int total){if(total>0){state.first=first;View top=list.getChildAt(0);state.offset=top==null?0:top.getTop();}}});
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){cancelSearch();}});
        if(state.remote!=null&&!fold(state.query).isEmpty())renderRemote(state.remote,true);else renderLocal(true);root.requestFocus();if(adaptive&&a.currentHomeTab==7){String key=pane!=null?pane.selected():AdaptiveCataloguePane.remembered(a,"wiki");if(key.startsWith("wiki:")){String title=key.substring(5);if(pane!=null)pane.restore(key,()->openArticle(title));else AdaptiveCataloguePane.restoreCompact(a,root,"wiki",key,()->openArticle(title));}}return outer;
    }
    void hideKeyboard(){if(search!=null)try{((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);}catch(Exception ignored){}}
    void cancelSearch(){generation++;if(pending!=null)pending.cancel(true);pending=null;}
    void renderLocal(boolean restore){
        String q=fold(state.query);ArrayList<Topic> entries=new ArrayList<>();for(Topic topic:INDEX){if(q.isEmpty()||fold(topic.title+" "+topic.subtitle+" "+topic.group).contains(q))entries.add(topic);}
        if(!q.isEmpty()){ArrayList<GrimoireData.Role> matches=new ArrayList<>();for(GrimoireData.Role role:data.official.values())if(fold(role.name+" "+role.id).contains(q))matches.add(role);matches.sort(Comparator.comparing(r->fold(r.name)));for(GrimoireData.Role role:matches)entries.add(new Topic("Character articles",role.name,teamLabel(role.team),role));}
        status.setText(q.isEmpty()?"Wiki index":entries.size()+" local matches · search online for more");status.setVisibility(compactIndex&&q.isEmpty()?View.GONE:View.VISIBLE);
        adapter.replace(entries);if(restore&&adapter.getCount()>0)list.setSelectionFromTop(Math.min(state.first,adapter.getCount()-1),state.offset);else list.setSelection(0);
    }
    void searchOnline(){
        String q=WikiClient.query(state.query);if(q.isEmpty()){cancelSearch();renderLocal(false);return;}hideKeyboard();cancelSearch();final int token=generation;status.setVisibility(View.VISIBLE);status.setText("Searching official Wiki…");pending=IO.submit(()->{
            List<WikiClient.Result> result=null;try{result=source.search(q);}catch(Exception ignored){}final List<WikiClient.Result> answer=result;a.runOnUiThread(()->{if(token!=generation||root==null||!root.isAttachedToWindow())return;pending=null;if(answer==null){renderLocal(false);status.setText("Wiki unavailable · local index");}else{state.remote=answer;state.first=state.offset=0;renderRemote(answer,false);}});
        });
    }
    void renderRemote(List<WikiClient.Result> results,boolean restore){
        ArrayList<Topic> rows=new ArrayList<>();for(WikiClient.Result r:results){GrimoireData.Role role=null;for(GrimoireData.Role candidate:data.official.values())if(fold(candidate.name).equals(fold(r.title))){role=candidate;break;}rows.add(new Topic("Wiki results",r.title,role==null?"":teamLabel(role.team),role));}
        status.setVisibility(View.VISIBLE);status.setText(results.size()+" Wiki "+(results.size()==1?"result":"results"));adapter.replace(rows);if(restore&&adapter.getCount()>0)list.setSelectionFromTop(Math.min(state.first,adapter.getCount()-1),state.offset);else list.setSelection(0);
    }
    void openArticle(String title){String safe=WikiClient.title(title);if(safe==null)return;hideKeyboard();cancelSearch();new Reader(safe).open();}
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

    /** Shared native almanac content. Semantic blocks use the same hardened parser,
     * link spans, native tables and local role icons as the standalone Wiki reader. */
    static void renderAlmanac(MainActivity a,GrimoireData.Role role,WikiClient.Article article,LinearLayout host,LinearLayout contents,View referenceAnchor){
        WikiUi ui=new WikiUi(a);Reader r=ui.new Reader(article.title);r.almanacHost=host;r.linkedArtBudget=24;
        LinearLayout section=null;LinkedHashMap<String,GrimoireData.Role> links=new LinkedHashMap<>();
        LinkedHashMap<String,View> anchors=new LinkedHashMap<>();if(referenceAnchor.getVisibility()==View.VISIBLE)anchors.put("Quick reference",referenceAnchor);
        for(int i=0;i<article.blocks.size();){
            WikiClient.Block b=article.blocks.get(i);
            if(b.kind==WikiClient.Kind.HEADING){
                String semantic=b.semantic==WikiClient.Semantic.BODY?b.section.name():b.semantic.name();
                if(section!=null&&b.level>2){TextView sub=AlmanacPresentation.subheading(a,section,b.text,semantic);sub.setText(r.spans(b));r.enableLinks(sub,b.runs);i++;continue;}
                if(section!=null)r.addRelated(section,links,role);links.clear();
                section=AlmanacPresentation.section(a,host,b.text,semantic,r.semanticGlyph(semantic));
                anchors.putIfAbsent(b.text,section);i++;continue;
            }
            if((b.semantic==WikiClient.Semantic.ABILITY&&b.text.replaceAll("[^\\p{L}\\p{N}]","").equalsIgnoreCase(role.ability.replaceAll("[^\\p{L}\\p{N}]","")))||b.semantic==WikiClient.Semantic.QUOTE&&b.section==WikiClient.Semantic.BODY){i++;continue;}
            if(b.semantic==WikiClient.Semantic.MEDIA&&b.media!=null){
                String edition=r.officialEdition(b.media.characterTitle);
                if(edition!=null){if(section==null){section=AlmanacPresentation.section(a,host,"Information","INFOBOX","info");anchors.putIfAbsent("Information",section);}
                    LinearLayout tile=ui.row();tile.setGravity(Gravity.CENTER_VERTICAL);tile.setPadding(ui.dp(8),ui.dp(6),ui.dp(8),ui.dp(6));tile.setBackground(a.bg(MainActivity.PANEL,MainActivity.LINE,12));View logo=ScriptIdentity.logo(a,b.media.characterTitle);tile.addView(logo,new LinearLayout.LayoutParams(ui.dp(80),ui.dp(64)));TextView caption=ui.text(b.media.characterTitle,15,MainActivity.TEXT,true);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=ui.dp(10);tile.addView(caption,cp);tile.setOnClickListener(v->open(a,b.media.characterTitle));tile.setContentDescription("Read "+b.media.characterTitle);a.pressFeedback(tile);ui.add(section,tile,-2,7);i++;continue;}
                if(r.officialRole(b.media.characterTitle)==null&&b.text.isEmpty()){i++;continue;}
            }
            if(b.section==WikiClient.Semantic.BODY&&b.text.equals("Information")){i++;continue;}
            if(section==null){section=AlmanacPresentation.section(a,host,"Information","INFOBOX","info");anchors.putIfAbsent("Information",section);}
            Reader.RoleSequence sequence=r.roleSequence(article.blocks,i);
            if(sequence!=null){
                List<Reader.RoleItem> items=new ArrayList<>();for(Reader.RoleItem item:sequence.items){if(role.id.equals(item.role.id))continue;items.add(item);r.shownRelated.add(item.role.id);links.remove(item.role.id);}
                if(!items.isEmpty())ui.add(section,r.roleGrid(items,0),-2,9);i=sequence.end;continue;
            }
            r.collectLinks(b.runs,links,role);
            String local=b.semantic.name(),effective="BODY".equals(local)?b.section.name():local;
            if(b.kind==WikiClient.Kind.TABLE&&!b.cells.isEmpty()){List<WikiClient.Block> rows=new ArrayList<>();int j=i;while(j<article.blocks.size()){WikiClient.Block item=article.blocks.get(j);if(item.kind!=WikiClient.Kind.TABLE||item.group!=b.group||item.cells.isEmpty())break;rows.add(item);r.collectLinks(item.runs,links,role);j++;}ui.add(section,r.table(rows),-2,10);i=j;continue;}
            if("EXAMPLE".equals(effective)){
                ui.add(section,r.example(b),-2,9);
            }else if(b.kind==WikiClient.Kind.LIST){
                LinearLayout list=ui.column();list.setPadding(ui.dp(10),ui.dp(7),ui.dp(10),ui.dp(7));list.setBackground(a.bg(MainActivity.PANEL,MainActivity.LINE,11));
                int j=i;while(j<article.blocks.size()){WikiClient.Block item=article.blocks.get(j);if(item.kind!=WikiClient.Kind.LIST||(j>i&&item.group!=b.group))break;r.collectLinks(item.runs,links,role);ui.add(list,r.listItem(item),-2,j==i?0:4);j++;}
                ui.add(section,list,-2,8);i=j;continue;
            }else if("DEFINITION".equals(local)){
                LinearLayout defs=ui.column();defs.setPadding(ui.dp(11),ui.dp(7),ui.dp(11),ui.dp(9));defs.setBackground(a.bg(MainActivity.PANEL,MainActivity.LINE,11));
                int j=i;while(j<article.blocks.size()){WikiClient.Block item=article.blocks.get(j);if(item.semantic!=WikiClient.Semantic.DEFINITION||item.group!=b.group||item.kind==WikiClient.Kind.HEADING)break;r.collectLinks(item.runs,links,role);boolean term=item.level>=4;TextView line=r.paragraph(item,term?16:15);if(term){line.setTypeface(AppTypography.bold(a,a.data.bodyFont));line.setTextColor(MainActivity.GOLD);}ui.add(defs,line,-2,j==i?0:(term?10:4));j++;}
                ui.add(section,defs,-2,9);i=j;continue;
            }else if(b.semantic==WikiClient.Semantic.MEDIA){View media=r.media(b,role);if(media!=null)ui.add(section,media,-2,8);}
            else if(b.semantic==WikiClient.Semantic.DIVIDER){View divider=new View(a);divider.setBackgroundColor(MainActivity.LINE);ui.add(section,divider,ui.dp(1),8);}
            else if("ABILITY".equals(effective)||"QUOTE".equals(local)||"ASIDE".equals(local)||"INFOBOX".equals(local)||"RULE".equals(local)&&!"RULE".equals(b.section.name())){ui.add(section,r.callout(b,effective),-2,9);}
            else if("CAPTION".equals(local)){TextView caption=r.paragraph(b,12);caption.setTextColor(MainActivity.MUTED);caption.setGravity(Gravity.CENTER);ui.add(section,caption,-2,7);}
            else if(!b.text.isEmpty()){
                TextView copy=r.paragraph(b,"SUMMARY".equals(effective)?17:15);
                ui.add(section,copy,-2,10);
            }
            i++;
        }
        if(section!=null)r.addRelated(section,links,role);
        AlmanacPresentation.contents(a,contents,anchors);
    }
    static void renderFlavour(MainActivity a,WikiClient.Article article,LinearLayout host){WikiUi ui=new WikiUi(a);Reader r=ui.new Reader(article.title);for(WikiClient.Block b:article.blocks)if(b.semantic==WikiClient.Semantic.QUOTE&&b.section==WikiClient.Semantic.BODY&&!b.text.isEmpty()){View quote=r.callout(b,"QUOTE");ui.add(host,quote,-2,5);}}

    final class Reader{
        LinearLayout almanacHost;
        String requested;ScriptTools.Window window;Future<?> job;int token=0;TextView original;Reader(String title){requested=title;}
        void open(){
            window=pane!=null&&pane.root.isAttachedToWindow()?new ScriptTools.Window(a,requested,pane,"wiki:"+requested):new ScriptTools.Window(a,requested);window.title.setMaxLines(2);window.title.setEllipsize(TextUtils.TruncateAt.END);window.title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(20));
            // Pin the source link separately from scrolling article body.
            LinearLayout footer=column();footer.setPadding(dp(14),dp(6),dp(14),dp(9));footer.setBackground(a.bg(MainActivity.SURFACE,0,0));original=action("Open original","external-link",false,()->a.openSite(WikiClient.original(requested)));add(footer,original,touch(),0);window.root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
            String selectedKey="wiki:"+requested;long ticket=AdaptiveCataloguePane.compactTicket(a,"wiki",selectedKey);window.onDismiss(()->{token++;if(job!=null)job.cancel(true);job=null;if(pane==null)AdaptiveCataloguePane.closeCompact(a,"wiki",selectedKey,ticket);});
            WikiClient.Article cached=cache.get(requested,System.currentTimeMillis());if(cached!=null)render(cached,true);else fetch();
        }
        void fetch(){final int current=++token;if(job!=null)job.cancel(true);window.body.removeAllViews();add(window.body,text(WikiClient.ATTRIBUTION,12,MainActivity.MUTED,false),-2,0);LinearLayout loading=row();ProgressBar spinner=new ProgressBar(a);spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(MainActivity.GOLD));loading.addView(spinner,new LinearLayout.LayoutParams(dp(28),dp(28)));TextView label=text("Loading Wiki article…",14,MainActivity.TEXT,false);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(12);loading.addView(label,p);add(window.body,loading,-2,16);
            job=IO.submit(()->{WikiClient.Article article=null;try{GrimoireData.Role local=officialRole(requested);article=local!=null&&source instanceof WikiClient?new OfficialAlmanacs.Store(a).load(local.name,OfficialAlmanacs.LIVE):source.article(requested);}catch(Exception ignored){}final WikiClient.Article result=article;a.runOnUiThread(()->{if(current!=token||!window.showing())return;job=null;if(result==null)unavailable();else{cache.put(requested,result,System.currentTimeMillis());render(result,false);}});});
        }
        void unavailable(){window.body.removeAllViews();add(window.body,text(WikiClient.ATTRIBUTION,12,MainActivity.MUTED,false),-2,0);add(window.body,text("Article unavailable",18,MainActivity.TEXT,true),-2,18);add(window.body,text("Read this page on the official Wiki.",14,MainActivity.MUTED,false),-2,5);add(window.body,action("Retry","rotate-cw",true,this::fetch),touch(),12);}
        final LinkedHashMap<Integer,View> sectionViews=new LinkedHashMap<>();
        LinearLayout contents;
        int linkedArtBudget;final Set<String> shownRelated=new HashSet<>();
        void render(WikiClient.Article article,boolean sessionCopy){
            requested=article.title;window.title.setText(article.title);window.body.removeAllViews();window.scroll.scrollTo(0,0);
            sectionViews.clear();linkedArtBudget=30;shownRelated.clear();
            if(article.title.length()>65)add(window.body,text(article.title,22,MainActivity.GOLD,true),-2,0);
            // Known character/edition art is the focal point; attribution remains
            // visible but subdued and does not compete with the article title.
            GrimoireData.Role role=officialRole(article.title);String edition=officialEdition(article.title);
            boolean illustrated=role!=null||edition!=null;
            if(role!=null)add(window.body,characterHero(role),-2,article.title.length()>65?8:0);
            else if(edition!=null)add(window.body,editionHero(edition,article.title),-2,article.title.length()>65?8:0);
            LinearLayout sourceBox=row();sourceBox.setPadding(dp(2),dp(3),dp(2),dp(3));
            TextView sourceGlyph=glyph("book-marked",MainActivity.MUTED,18);sourceBox.addView(sourceGlyph,new LinearLayout.LayoutParams(dp(24),dp(29)));
            LinearLayout sourceCopy=column();add(sourceCopy,text(WikiClient.ATTRIBUTION,11,MainActivity.MUTED,false),-2,0);
            add(sourceCopy,text("Revision "+article.revision+(sessionCopy?" · Read earlier this session":""),10,MainActivity.MUTED,false),-2,3);
            LinearLayout.LayoutParams sc=new LinearLayout.LayoutParams(0,-2,1);sc.leftMargin=dp(7);sourceBox.addView(sourceCopy,sc);add(window.body,sourceBox,-2,illustrated||article.title.length()>65?8:0);
            buildContents(article);
            LinearLayout sectionBody=column();boolean hasSections=false;String sectionName="BODY";LinkedHashMap<String,GrimoireData.Role> links=new LinkedHashMap<>();
            for(int i=0;i<article.blocks.size();){
                WikiClient.Block b=article.blocks.get(i);
                if(b.kind==WikiClient.Kind.HEADING){
                    addRelated(sectionBody,links,role);links.clear();
                    String semantic=b.section.name();if("BODY".equals(semantic))semantic=b.semantic.name();
                    View banner=sectionHeading(b,semantic);
                    add(window.body,banner,-2,hasSections?20:14);sectionViews.put(i,banner);sectionBody=column();add(window.body,sectionBody,-2,0);sectionName=semantic;hasSections=true;i++;continue;
                }
                if(!hasSections&&sectionBody.getParent()==null)add(window.body,sectionBody,-2,10);
                // A source role index is structurally different from prose. Compact only whole
                // links/role-only media blocks; never truncate mixed or numbered instructions.
                RoleSequence sequence=roleSequence(article.blocks,i);
                if(sequence!=null){for(RoleItem item:sequence.items){shownRelated.add(item.role.id);links.remove(item.role.id);}add(sectionBody,roleGrid(sequence.items,0),-2,10);i=sequence.end;continue;}
                int terms=definitionRun(article.blocks,i);
                if(terms>=3){LinearLayout definitions=column();for(int j=i;j<i+terms;j++){WikiClient.Block term=article.blocks.get(j);collectLinks(term.runs,links,role);if(j>i){View line=new View(a);line.setBackgroundColor(MainActivity.LINE);add(definitions,line,dp(1),8);}TextView value=paragraph(term,14);SpannableString styled=spans(term);int prefix=definitionPrefix(term);styled.setSpan(new android.text.style.ForegroundColorSpan(MainActivity.GOLD),0,prefix+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);styled.setSpan(new StyleSpan(android.graphics.Typeface.BOLD),0,prefix+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);value.setText(styled);add(definitions,value,-2,j==i?0:8);}add(sectionBody,definitions,-2,10);i+=terms;continue;}
                collectLinks(b.runs,links,role);
                String local=b.semantic.name(),effective="BODY".equals(local)?sectionName:local;
                if(b.kind==WikiClient.Kind.TABLE&&b.cells!=null&&!b.cells.isEmpty()){
                    List<WikiClient.Block> tables=new ArrayList<>();tables.add(b);int j=i+1;while(j<article.blocks.size()){WikiClient.Block next=article.blocks.get(j);if(next.kind!=WikiClient.Kind.TABLE||next.group!=b.group||next.cells==null||next.cells.isEmpty())break;tables.add(next);collectLinks(next.runs,links,role);j++;}
                    add(sectionBody,table(tables),-2,10);i=j;continue;
                }
                if(b.kind==WikiClient.Kind.LIST){
                    LinearLayout list=column();list.setPadding(dp(9),dp(5),dp(9),dp(5));list.setBackground(a.bg(MainActivity.SURFACE,0,10));
                    int j=i;while(j<article.blocks.size()){
                        WikiClient.Block item=article.blocks.get(j);if(item.kind!=WikiClient.Kind.LIST||(j>i&&item.group!=b.group))break;
                        collectLinks(item.runs,links,role);add(list,listItem(item),-2,j==i?0:4);j++;
                    }
                    add(sectionBody,list,-2,9);i=j;continue;
                }
                if("DEFINITION".equals(local)){
                    LinearLayout defs=column();defs.setPadding(dp(11),dp(9),dp(11),dp(10));defs.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,10));
                    int j=i;while(j<article.blocks.size()){WikiClient.Block item=article.blocks.get(j);if(!"DEFINITION".equals(item.semantic.name())||item.group!=b.group||item.kind==WikiClient.Kind.HEADING)break;collectLinks(item.runs,links,role);boolean term=item.level>=4;TextView v=paragraph(item,term?15:14);if(term){v.setTypeface(AppTypography.bold(a,data.bodyFont));v.setTextColor(MainActivity.GOLD);}add(defs,v,-2,j==i?0:(term?11:4));j++;}
                    if(j>i){add(sectionBody,defs,-2,10);i=j;continue;}
                }
                if("DIVIDER".equals(local)){View line=new View(a);line.setBackgroundColor(MainActivity.LINE);add(sectionBody,line,dp(1),12);}
                else if("MEDIA".equals(local)){View media=media(b,role);if(media!=null)add(sectionBody,media,-2,10);}
                else if("ABILITY".equals(effective)||"QUOTE".equals(local)||"ASIDE".equals(local)||"INFOBOX".equals(local) ){
                    add(sectionBody,callout(b,effective),-2,10);
                }else if("RULE".equals(local)&&!"RULE".equals(b.section.name())){add(sectionBody,callout(b,effective),-2,10);}
                else if("EXAMPLE".equals(effective)){add(sectionBody,example(b),-2,10);}
                else if(b.kind==WikiClient.Kind.TABLE){TextView line=paragraph(b,13);line.setPadding(dp(10),dp(8),dp(10),dp(8));line.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,8));add(sectionBody,line,-2,7);}
                else if("CAPTION".equals(local)){TextView caption=paragraph(b,12);caption.setTextColor(MainActivity.MUTED);caption.setGravity(Gravity.CENTER_HORIZONTAL);add(sectionBody,caption,-2,6);}
                else{TextView copy=paragraph(b,"SUMMARY".equals(effective)?16:14);add(sectionBody,copy,-2,sectionBody.getChildCount()==0?8:10);}
                i++;
            }
            addRelated(sectionBody,links,role);
            boolean externalArt=article.images&&article.media.isEmpty();for(WikiClient.MediaRef media:article.media)if(officialRole(media.characterTitle)==null){externalArt=true;break;}
            if(externalArt)add(window.body,text("Illustrations: see original article.",12,MainActivity.MUTED,false),-2,14);
            window.scroll.post(()->window.scroll.scrollTo(0,0));
        }
        GrimoireData.Role officialRole(String title){String f=fold(title);if(f.isEmpty())return null;for(GrimoireData.Role r:data.official.values())if(fold(r.name).equals(f))return r;return null;}
        String officialEdition(String title){for(Map.Entry<String,String> e:GrimoireData.EDITIONS.entrySet())if(!"custom".equals(e.getKey())&&fold(e.getValue()).equals(fold(title)))return e.getKey();return null;}
        int teamColor(GrimoireData.Role r){if("townsfolk".equals(r.team))return MainActivity.BLUE;if("outsider".equals(r.team))return MainActivity.TEAL;if("minion".equals(r.team))return MainActivity.RED;if("demon".equals(r.team))return MainActivity.DEMON;return MainActivity.GOLD;}
        TextView glyph(String name,int color,int size){TextView v=text("",13,color,false);v.setGravity(Gravity.CENTER);IconGlyph.apply(v,name,color,size,false);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
        ImageView roleImage(GrimoireData.Role role,int size){ImageView v=new ImageView(a);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setImageBitmap(data.roleArtAt(role,role.evil()?"evil":"good",dp(size)));if(v.getDrawable()==null)RoleArtwork.watch(v,data,role);if(v.getDrawable() instanceof BitmapDrawable)((BitmapDrawable)v.getDrawable()).setFilterBitmap(true);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
        View characterHero(GrimoireData.Role r){
            LinearLayout hero=row();hero.setPadding(dp(10),dp(9),dp(12),dp(9));hero.setBackground(a.bg(MainActivity.PANEL,teamColor(r),14));
            GrimoireBoard.TokenView token=new GrimoireBoard.TokenView(a,data,r,r.evil()?"evil":"good",false,false,0);hero.addView(token,new LinearLayout.LayoutParams(dp(102),dp(102)));
            LinearLayout copy=column();TextView team=text(teamLabel(r.team),20,teamColor(r),true);team.setTypeface(AppTypography.secondary(a,data.secondaryFont));add(copy,team,-2,0);
            String edition=GrimoireData.EDITIONS.get(r.edition);if(edition!=null&&!"custom".equals(r.edition))add(copy,text(edition,14,MainActivity.TEXT,false),-2,6);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=dp(10);hero.addView(copy,cp);hero.setContentDescription("Open character reference: "+r.name);hero.setFocusable(true);hero.setOnClickListener(v->CharacterPanel.showInWindow(a,r,null,null,false));a.pressFeedback(hero);FrameLayout shell=new FrameLayout(a);shell.addView(hero,new FrameLayout.LayoutParams(-1,-2));TextView hint=glyph("info",MainActivity.MUTED,17);FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.TOP|Gravity.RIGHT);ip.topMargin=dp(3);ip.rightMargin=dp(5);shell.addView(hint,ip);return shell;
        }
        View editionHero(String code,String title){
            LinearLayout hero=column();hero.setPadding(dp(10),dp(10),dp(10),dp(10));hero.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,12));View logo=ScriptIdentity.logo(a,title);logo.setContentDescription(title);add(hero,logo,dp(120),0);return hero;
        }
        void buildContents(WikiClient.Article article){
            final ArrayList<Integer> indices=new ArrayList<>();for(int i=0;i<article.blocks.size();i++)if(article.blocks.get(i).kind==WikiClient.Kind.HEADING)indices.add(i);
            if(indices.size()<2)return;
            LinearLayout toc=column();toc.setPadding(dp(8),dp(2),dp(8),dp(7));toc.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,12));LinearLayout header=row();
            header.addView(glyph("list",MainActivity.GOLD,20),new LinearLayout.LayoutParams(dp(32),touch()));
            TextView title=text("Contents",14,MainActivity.TEXT,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            TextView toggle=glyph("chevron-down",MainActivity.MUTED,20);header.addView(toggle,new LinearLayout.LayoutParams(dp(38),touch()));header.setContentDescription("Show article contents");header.setFocusable(true);add(toc,header,-2,0);
            contents=column();contents.setVisibility(View.GONE);
            for(int index:indices){WikiClient.Block heading=article.blocks.get(index);LinearLayout jump=row();jump.setPadding(dp(8+Math.max(0,Math.min(3,heading.level-2))*9),dp(7),dp(7),dp(7));TextView label=text(heading.text,13,MainActivity.TEXT,false);jump.addView(label,new LinearLayout.LayoutParams(0,-2,1));jump.addView(glyph("chevron-right",MainActivity.MUTED,16),new LinearLayout.LayoutParams(dp(22),dp(30)));jump.setMinimumHeight(touch());jump.setFocusable(true);jump.setContentDescription("Jump to "+heading.text);jump.setOnClickListener(v->{View target=sectionViews.get(index);if(target==null)return;if(contents.getParent()==toc)toc.removeView(contents);contents.setVisibility(View.GONE);toggle.setRotation(0);header.setContentDescription("Show article contents");window.body.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){public void onGlobalLayout(){if(window.body.getViewTreeObserver().isAlive())window.body.getViewTreeObserver().removeOnGlobalLayoutListener(this);if(data.reduceMotion)window.scroll.scrollTo(0,target.getTop());else window.scroll.smoothScrollTo(0,target.getTop());}});window.body.requestLayout();});a.pressFeedback(jump);add(contents,jump,-2,0);}
            header.setOnClickListener(v->{boolean show=contents.getParent()==null;if(show){contents.setVisibility(View.VISIBLE);add(toc,contents,-2,0);}else{toc.removeView(contents);contents.setVisibility(View.GONE);}header.setContentDescription(show?"Hide article contents":"Show article contents");if(data.reduceMotion)toggle.setRotation(show?180:0);else toggle.animate().rotation(show?180:0).setDuration(150).start();});a.pressFeedback(header);add(window.body,toc,-2,10);
        }
        String semanticGlyph(String semantic){switch(semantic){case "ABILITY":return "sparkles";case "HOW_TO_RUN":return "list";case "EXAMPLE":return "book-open";case "STRATEGY":return "badge-check";case "RULE":return "shield";case "INFOBOX":case "ASIDE":return "info";default:return "book-open-text";}}
        View sectionHeading(WikiClient.Block b,String semantic){
            if(b.level>2){TextView t=text(b.text,16,MainActivity.GOLD,true);t.setText(spans(b));enableLinks(t,b.runs);t.setPadding(0,dp(2),0,dp(3));return t;}
            LinearLayout heading=row();heading.setPadding(dp(9),dp(8),dp(9),dp(8));heading.setBackground(a.bg(MainActivity.PANEL,0,8));
            heading.addView(glyph(semanticGlyph(semantic),MainActivity.GOLD,23),new LinearLayout.LayoutParams(dp(34),dp(33)));
            TextView label=text(b.text,19,MainActivity.GOLD,true);label.setTypeface(AppTypography.secondary(a,data.secondaryFont));label.setText(spans(b));enableLinks(label,b.runs);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(7);heading.addView(label,lp);return heading;
        }
        TextView paragraph(WikiClient.Block b,int size){TextView v=text(b.text,size,MainActivity.TEXT,false);v.setText(spans(b));v.setLineSpacing(dp(2),1.06f);v.setTextIsSelectable(false);enableLinks(v,b.runs);return v;}
        void enableLinks(TextView v,List<WikiClient.Run> runs){for(WikiClient.Run r:runs)if(r.style==WikiClient.Style.LINK){v.setMovementMethod(LinkMovementMethod.getInstance());v.setHighlightColor(0x337f7f7f);break;}}
        LinearLayout callout(WikiClient.Block b,String semantic){
            LinearLayout card=row();card.setGravity(Gravity.TOP);card.setPadding(dp(0),dp(0),dp(9),dp(0));card.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,10));
            View line=new View(a);line.setBackgroundColor(MainActivity.GOLD);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(3),-1);lp.rightMargin=dp(9);card.addView(line,lp);
            LinearLayout body=column();body.setPadding(0,dp(10),0,dp(11));TextView copy=paragraph(b,"ABILITY".equals(semantic)?16:14);if("QUOTE".equals(semantic))copy.setTypeface(AppTypography.secondary(a,data.secondaryFont));add(body,copy,-2,0);card.addView(body,new LinearLayout.LayoutParams(0,-2,1));return card;
        }
        View example(WikiClient.Block b){if(almanacHost!=null){LinearLayout card=column();card.setBackground(a.bg(MainActivity.PANEL,MainActivity.LINE,11));card.setPadding(dp(10),dp(10),dp(11),dp(11));TextView copy=paragraph(b,15);copy.setSingleLine(false);copy.setMaxLines(Integer.MAX_VALUE);copy.setCompoundDrawablesRelativeWithIntrinsicBounds(IconGlyph.drawable(a,"book-open",MainActivity.BLUE,19),null,null,null);copy.setCompoundDrawablePadding(dp(9));copy.setGravity(Gravity.TOP|Gravity.START);add(card,copy,-2,0);return card;}LinearLayout card=column();card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackground(a.bg(MainActivity.SURFACE,0,10));add(card,paragraph(b,14),-2,0);return card;}
        View listItem(WikiClient.Block b){LinearLayout line=row();line.setGravity(Gravity.TOP);line.setPadding(dp(Math.min(4,Math.max(0,b.level))*9),dp(5),0,dp(5));TextView txt=paragraph(b,almanacHost!=null?15:14);
            // Highlight the exact source ordinal or bullet without adding a duplicate.
            if(!b.continuation){String prefix=b.ordered?b.ordinal+". ":"• ";if(b.text.startsWith(prefix)){SpannableString value=spans(b);value.setSpan(new android.text.style.ForegroundColorSpan(MainActivity.GOLD),0,prefix.length()-1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);value.setSpan(new StyleSpan(android.graphics.Typeface.BOLD),0,prefix.length()-1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);txt.setText(value);}}
            line.addView(txt,new LinearLayout.LayoutParams(0,-2,1));return line;}
        static final class RoleItem {final GrimoireData.Role role;final String label,target;RoleItem(GrimoireData.Role r,String l,String t){role=r;label=l;target=t;}}
        static final class RoleSequence {final List<RoleItem> items;final int end;RoleSequence(List<RoleItem> items,int end){this.items=items;this.end=end;}}
        boolean separators(String text){if(text==null)return true;for(int i=0;i<text.length();i++){char c=text.charAt(i);if(!Character.isWhitespace(c)&&c!='•'&&c!='·'&&c!=','&&c!=';'&&c!='/'&&c!='|'&&c!='–'&&c!='—')return false;}return true;}
        List<RoleItem> pureRoles(String text,List<WikiClient.Run> runs){
            ArrayList<WikiClient.Run> links=new ArrayList<>();for(WikiClient.Run r:runs)if(r.style==WikiClient.Style.LINK)links.add(r);
            links.sort(Comparator.comparingInt(r->r.start));if(links.isEmpty())return Collections.emptyList();ArrayList<RoleItem> items=new ArrayList<>();int offset=0;
            for(WikiClient.Run r:links){if(r.start<offset||r.end<=r.start||r.end>text.length()||!separators(text.substring(offset,r.start)))return Collections.emptyList();GrimoireData.Role role=officialRole(r.target);if(role==null)return Collections.emptyList();String label=text.substring(r.start,r.end).trim();if(label.isEmpty()||!fold(label).equals(fold(role.name)))return Collections.emptyList();items.add(new RoleItem(role,label,r.target));offset=r.end;}
            return separators(text.substring(offset))?items:Collections.emptyList();
        }
        List<RoleItem> blockRoles(WikiClient.Block b){
            if(b.kind==WikiClient.Kind.HEADING||b.kind==WikiClient.Kind.TABLE||b.ordered||b.continuation||b.level>0)return Collections.emptyList();
            if(b.semantic==WikiClient.Semantic.MEDIA&&b.media!=null){GrimoireData.Role r=officialRole(b.media.characterTitle);if(r==null)return Collections.emptyList();String label=b.text.trim();if(!label.isEmpty()&&!fold(label).equals(fold(r.name)))return Collections.emptyList();return Collections.singletonList(new RoleItem(r,label.isEmpty()?r.name:label,b.media.characterTitle));}
            if(b.kind!=WikiClient.Kind.PARAGRAPH&&b.kind!=WikiClient.Kind.LIST)return Collections.emptyList();
            return pureRoles(b.text,b.runs);
        }
        RoleSequence roleSequence(List<WikiClient.Block> blocks,int start){
            ArrayList<RoleItem> items=new ArrayList<>();int j=start;boolean priorMedia=false;
            while(j<blocks.size()){
                WikiClient.Block b=blocks.get(j);List<RoleItem> found=blockRoles(b);if(found.isEmpty())break;
                boolean media=b.semantic==WikiClient.Semantic.MEDIA;
                // MediaWiki emits linked image then linked name for one visual role.
                // Collapse only that exact adjacent duplicate, not distinct list entries.
                if(priorMedia&&!media&&found.size()==1&&!items.isEmpty()&&items.get(items.size()-1).role.id.equals(found.get(0).role.id)){items.set(items.size()-1,found.get(0));}
                else items.addAll(found);
                priorMedia=media;j++;
            }
            return items.isEmpty()?null:new RoleSequence(items,j);
        }
        void fitSingleWord(TextView v,String name,int width){if(name.matches(".*\\s.*"))return;float measured=v.getPaint().measureText(name);if(measured>width)v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(1,v.getTextSize()*width/measured));}
        View roleGrid(List<RoleItem> items,int widthPx){LinearLayout grid=column();int usable=widthPx>0?widthPx:almanacHost!=null?Math.max(dp(180),AdaptiveCataloguePane.width(almanacHost,a,dp(300))-dp(24)):Math.max(dp(180),pane!=null?AdaptiveCataloguePane.width(almanacHost!=null?almanacHost:window.body,a,Math.min(pane.detailWidth,dp(760))-dp(28)):AdaptiveWindow.of(a).widthDp>=600?AdaptiveCataloguePane.width(almanacHost!=null?almanacHost:window.body,a,a.adaptiveDialogWidthPx()-dp(32)):a.getResources().getDisplayMetrics().widthPixels-dp(40));int cols=Math.max(2,Math.min(7,usable/Math.max(dp(76),dp(52))));if(items.size()==1)cols=Math.min(cols,3);
            for(int i=0;i<items.size();i+=cols){LinearLayout line=row();line.setGravity(Gravity.TOP);for(int j=0;j<cols;j++){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(j>0)p.leftMargin=dp(5);if(i+j>=items.size()){line.addView(new View(a),p);continue;}RoleItem item=items.get(i+j);LinearLayout tile=column();tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.setPadding(dp(3),dp(5),dp(3),dp(6));tile.setBackground(a.bg(MainActivity.SURFACE,0,8));tile.addView(roleImage(item.role,46),new LinearLayout.LayoutParams(dp(46),dp(46)));TextView label=text(item.label,11,MainActivity.TEXT,true);label.setGravity(Gravity.CENTER);fitSingleWord(label,item.label,Math.max(dp(44),(usable-dp(5)*(cols-1))/cols-dp(12)));add(tile,label,-2,3);tile.setMinimumHeight(touch());tile.setFocusable(true);tile.setContentDescription("Open character reference: "+item.role.name);tile.setOnClickListener(v->CharacterPanel.showInWindow(a,item.role,"Read wiki article",()->openArticle(item.target)));a.pressFeedback(tile);line.addView(tile,p);}add(grid,line,-2,i==0?0:5);}
            return grid;
        }
        int definitionPrefix(WikiClient.Block b){if(b.kind!=WikiClient.Kind.PARAGRAPH||b.semantic!=WikiClient.Semantic.BODY||b.text.length()<5)return -1;int c=b.text.indexOf(':');if(c<1||c>72||c>=b.text.length()-2)return -1;String name=b.text.substring(0,c);if(name.contains(".")||name.contains("!")||name.contains("?")||name.contains("\n")||name.split("\\s+").length>12)return -1;return c;}
        int definitionRun(List<WikiClient.Block> blocks,int i){int j=i;while(j<blocks.size()&&definitionPrefix(blocks.get(j))>=0)j++;return j-i;}
        static final class Placement {final WikiClient.Cell cell;final int row,col,rs,cs;Placement(WikiClient.Cell cell,int row,int col,int rs,int cs){this.cell=cell;this.row=row;this.col=col;this.rs=rs;this.cs=cs;}}
        View table(List<WikiClient.Block> rows){
            // Public roster indexes are often two-column tables: team label and
            // nothing but links to real characters. Preserve team order in a
            // responsive full-width icon grid rather than long vertical cells.
            boolean roleIndex=!rows.isEmpty();ArrayList<List<RoleItem>> teams=new ArrayList<>();
            for(WikiClient.Block b:rows){if(b.cells.size()!=2){roleIndex=false;break;}WikiClient.Cell category=b.cells.get(0),members=b.cells.get(1);List<RoleItem> items=pureRoles(members.text,members.runs);boolean unfamiliarMedia=false;for(WikiClient.MediaRef ref:members.media){GrimoireData.Role known=officialRole(ref.characterTitle);if(known==null||!ref.caption.isEmpty()||!ref.alt.isEmpty()&&!fold(ref.alt).equals(fold(known.name))){unfamiliarMedia=true;break;}}if(category.text.trim().isEmpty()||category.text.length()>32||!category.media.isEmpty()||unfamiliarMedia||category.columnSpan!=1||category.rowSpan!=1||members.columnSpan!=1||members.rowSpan!=1||items.isEmpty()){roleIndex=false;break;}teams.add(items);}
            if(roleIndex){LinearLayout roster=column();for(int ri=0;ri<rows.size();ri++){WikiClient.Cell category=rows.get(ri).cells.get(0);TextView label=text(category.text,13,MainActivity.GOLD,true);label.setText(spans(category.text,category.runs));enableLinks(label,category.runs);add(roster,label,-2,ri==0?0:11);for(RoleItem item:teams.get(ri))shownRelated.add(item.role.id);add(roster,roleGrid(teams.get(ri),0),-2,5);}return roster;}
            int[] busyUntil=new int[64];ArrayList<Placement> placements=new ArrayList<>();int count=1;boolean overflow=false;
            for(int r=0;r<rows.size()&&!overflow;r++){int col=0;for(WikiClient.Cell cell:rows.get(r).cells){int cs=Math.max(1,Math.min(32,cell.columnSpan)),rs=Math.max(1,Math.min(rows.size()-r,cell.rowSpan));
                while(col+cs<=busyUntil.length){boolean free=true;for(int k=col;k<col+cs;k++)if(busyUntil[k]>r){free=false;break;}if(free)break;col++;}
                if(col+cs>busyUntil.length){overflow=true;break;}placements.add(new Placement(cell,r,col,rs,cs));for(int k=col;k<col+cs;k++)busyUntil[k]=r+rs;col+=cs;count=Math.max(count,col);}}
            if(overflow){LinearLayout fallback=column();fallback.setPadding(dp(9),dp(5),dp(9),dp(5));fallback.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,10));for(WikiClient.Block b:rows){for(WikiClient.Cell cell:b.cells)add(fallback,tableCellView(cell),-2,5);}return fallback;}
            HorizontalScrollView scroll=new HorizontalScrollView(a);scroll.setFillViewport(true);scroll.setHorizontalScrollBarEnabled(true);scroll.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,10));
            GridLayout matrix=new GridLayout(a);matrix.setRowCount(rows.size());matrix.setColumnCount(count);matrix.setPadding(dp(4),dp(4),dp(4),dp(4));matrix.setBackgroundColor(MainActivity.LINE);int usable=almanacHost!=null?Math.max(dp(180),AdaptiveCataloguePane.width(almanacHost,a,dp(300))-dp(24)):Math.max(dp(200),pane!=null?AdaptiveCataloguePane.width(almanacHost!=null?almanacHost:window.body,a,Math.min(pane.detailWidth,dp(760))-dp(28)):AdaptiveWindow.of(a).widthDp>=600?AdaptiveCataloguePane.width(almanacHost!=null?almanacHost:window.body,a,a.adaptiveDialogWidthPx()-dp(32)):a.getResources().getDisplayMetrics().widthPixels-dp(48));
            boolean[] imageOnly=new boolean[count],hasArt=new boolean[count];Arrays.fill(imageOnly,true);
            for(Placement p:placements)if(p.cs==1){if(!p.cell.text.trim().isEmpty())imageOnly[p.col]=false;for(WikiClient.MediaRef ref:p.cell.media)if(officialRole(ref.characterTitle)!=null)hasArt[p.col]=true;}
            int[] widths=new int[count];int mediaCols=0;for(int c=0;c<count;c++)if(imageOnly[c]&&hasArt[c])mediaCols++;int remaining=Math.max(dp(120),usable-mediaCols*dp(64));int ordinary=Math.max(1,count-mediaCols);
            for(int c=0;c<count;c++)widths[c]=imageOnly[c]&&hasArt[c]?dp(64):Math.max(dp(count==1?200:count==2?98:112),remaining/Math.min(3,ordinary));
            for(Placement placement:placements){WikiClient.Cell cell=placement.cell;View v=tableCellView(cell);int width=0;for(int c=placement.col;c<placement.col+placement.cs;c++)width+=widths[c];GridLayout.LayoutParams p=new GridLayout.LayoutParams(GridLayout.spec(placement.row,placement.rs,GridLayout.FILL),GridLayout.spec(placement.col,placement.cs,GridLayout.FILL));p.width=Math.max(dp(48),width-dp(1));p.height=-2;p.setMargins(0,0,dp(1),dp(1));matrix.addView(v,p);}
            scroll.addView(matrix,new FrameLayout.LayoutParams(-2,-2));return scroll;
        }
        View tableCellView(WikiClient.Cell cell){
            LinearLayout box=row();box.setGravity(Gravity.CENTER_VERTICAL);box.setPadding(dp(5),dp(6),dp(5),dp(6));box.setBackground(a.bg(cell.header?MainActivity.PANEL:MainActivity.SURFACE,0,0));
            List<RoleItem> pure=cell.header?Collections.emptyList():pureRoles(cell.text,cell.runs);LinkedHashMap<String,GrimoireData.Role> art=new LinkedHashMap<>();List<String> alternatives=new ArrayList<>();for(WikiClient.MediaRef ref:cell.media){GrimoireData.Role r=officialRole(ref.characterTitle);if(r!=null){art.putIfAbsent(r.id,r);shownRelated.add(r.id);}else if(!ref.alt.isEmpty()&&!cell.text.contains(ref.alt))alternatives.add(ref.alt);}
            for(RoleItem item:pure){art.putIfAbsent(item.role.id,item.role);shownRelated.add(item.role.id);}boolean pureCell=!pure.isEmpty();if(pureCell){box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER_HORIZONTAL);}LinearLayout icons=column();icons.setGravity(Gravity.CENTER_HORIZONTAL);for(GrimoireData.Role r:art.values()){ImageView icon=roleImage(r,48);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);icon.setContentDescription("Open character reference: "+r.name);icon.setFocusable(true);icon.setOnClickListener(v->CharacterPanel.showInWindow(a,r,"Read wiki article",()->openArticle(r.name)));a.pressFeedback(icon);icons.addView(icon,new LinearLayout.LayoutParams(touch(),touch()));}
            boolean hasText=!cell.text.isEmpty()||!alternatives.isEmpty();if(icons.getChildCount()>0){LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(hasText?touch():0,-2,hasText?0:1);if(pureCell){ip=new LinearLayout.LayoutParams(-1,-2);ip.bottomMargin=dp(3);}else if(hasText)ip.rightMargin=dp(5);box.addView(icons,ip);}
            if(hasText){LinearLayout copy=column();if(!cell.text.isEmpty()){TextView v=text(cell.text,almanacHost!=null?13:12,cell.header?MainActivity.GOLD:MainActivity.TEXT,cell.header);v.setText(spans(cell.text,cell.runs));enableLinks(v,cell.runs);if(pureCell){v.setGravity(Gravity.CENTER);if(pure.size()==1)fitSingleWord(v,pure.get(0).label,dp(84));}v.setLineSpacing(dp(1),1.03f);add(copy,v,-2,0);}for(String alt:alternatives)add(copy,text(alt,11,MainActivity.MUTED,false),-2,3);box.addView(copy,pureCell?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));}
            else if(icons.getChildCount()==0&&!cell.media.isEmpty()){TextView unavailable=text("Illustration",11,MainActivity.MUTED,false);unavailable.setGravity(Gravity.CENTER);box.addView(unavailable,new LinearLayout.LayoutParams(0,-2,1));}
            return box;
        }
        View media(WikiClient.Block b,GrimoireData.Role hero){
            if(b.media==null)return b.text.isEmpty()?null:paragraph(b,12);GrimoireData.Role role=officialRole(b.media.characterTitle);LinearLayout media=column();media.setGravity(Gravity.CENTER_HORIZONTAL);
            if(role!=null&&(hero==null||!hero.id.equals(role.id))){ImageView img=roleImage(role,82);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(82),dp(82));media.addView(img,p);}
            if(!b.text.isEmpty())add(media,paragraph(b,12),-2,3);
            return media.getChildCount()==0?null:media;
        }
        void collectLinks(List<WikiClient.Run> runs,LinkedHashMap<String,GrimoireData.Role> links,GrimoireData.Role own){for(WikiClient.Run run:runs)if(run.style==WikiClient.Style.LINK&&links.size()<6){GrimoireData.Role r=officialRole(run.target);if(r!=null&&!shownRelated.contains(r.id)&&(own==null||!own.id.equals(r.id)))links.putIfAbsent(r.id,r);}}
        void addRelated(LinearLayout target,LinkedHashMap<String,GrimoireData.Role> links,GrimoireData.Role own){
            if(links.isEmpty()||linkedArtBudget<=0)return;HorizontalScrollView rail=new HorizontalScrollView(a);rail.setHorizontalScrollBarEnabled(false);LinearLayout cards=row();cards.setGravity(Gravity.TOP);
            for(GrimoireData.Role role:links.values()){if(shownRelated.contains(role.id))continue;if(linkedArtBudget--<=0)break;shownRelated.add(role.id);LinearLayout card=column();card.setGravity(Gravity.CENTER_HORIZONTAL);card.setPadding(dp(5),dp(6),dp(5),dp(7));card.setBackground(a.bg(MainActivity.SURFACE,MainActivity.LINE,9));card.addView(roleImage(role,51),new LinearLayout.LayoutParams(dp(51),dp(51)));
                TextView name=text(role.name,11,MainActivity.TEXT,true);name.setGravity(Gravity.CENTER);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);add(card,name,-2,4);card.setMinimumHeight(dp(86));card.setContentDescription("Open character reference: "+role.name);card.setFocusable(true);card.setOnClickListener(v->CharacterPanel.showInWindow(a,role,"Read wiki article",()->openArticle(role.name)));a.pressFeedback(card);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(83),-2);cp.rightMargin=dp(6);cards.addView(card,cp);}
            if(cards.getChildCount()>0){rail.addView(cards,new FrameLayout.LayoutParams(-2,-2));add(target,rail,-2,12);}
        }
        SpannableString spans(WikiClient.Block b){return spans(b.text,b.runs);}
        SpannableString spans(String value,List<WikiClient.Run> runs){SpannableString s=new SpannableString(value);for(WikiClient.Run r:runs){if(r.start<0||r.end>value.length()||r.start>=r.end)continue;Object span;
            if(r.style==WikiClient.Style.BOLD)span=new StyleSpan(android.graphics.Typeface.BOLD);else if(r.style==WikiClient.Style.ITALIC)span=new StyleSpan(android.graphics.Typeface.ITALIC);else{String target=WikiClient.title(r.target);if(target==null)continue;span=new ClickableSpan(){@Override public void onClick(View v){openArticle(target);}@Override public void updateDrawState(TextPaint p){p.setColor(MainActivity.GOLD);p.setUnderlineText(true);}};}s.setSpan(span,r.start,r.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}return s;}
    }
}

