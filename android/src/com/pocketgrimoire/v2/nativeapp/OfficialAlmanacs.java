package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.util.AtomicFile;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;

/** Official roster reference. Prefer valid device copies, fall back to the private
 * build's revision-attributed, compressed official reference assets. */
final class OfficialAlmanacs {
 private OfficialAlmanacs(){}
 static final int MAX_ROLES=512;
 static final long MAX_DISK=128L*1024*1024;
 static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"official-almanacs");t.setDaemon(true);return t;});
 static final ExecutorService UPDATES=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"official-almanac-updates");t.setDaemon(true);return t;});
 private static final Object DISK_LOCK=new Object();
 interface Provider {JSONObject retrieve(String title)throws Exception;}
 static final Provider LIVE=title->WikiClient.request(WikiClient.articleUrl(title));
 static final class Store {
  final File dir;
  private final Context context;
  private static final String BUNDLED="official-almanacs-v1/";
  Store(Context context){this.context=context.getApplicationContext();dir=new File(context.getFilesDir(),"official-almanacs-v1");}
  static String key(String title)throws Exception {
   String t=WikiClient.title(title);if(t==null)throw new IOException("Invalid title");
   byte[] digest=MessageDigest.getInstance("SHA-256").digest(t.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));StringBuilder k=new StringBuilder();
   for(byte b:digest)k.append(String.format(Locale.ROOT,"%02x",b&255));return k.toString();
  }
  File file(String title)throws Exception{return new File(dir,key(title)+".json");}
  private WikiClient.Article check(String title,JSONObject json)throws Exception{
   WikiClient.Article a=WikiClient.parseArticle(json);
   // Refuse a redirect to an unrelated article. Punctuation/space differences
   // that normalize to the same canonical official name are allowed.
   if(!norm(title).equals(norm(a.title)))throw new IOException("Unexpected character page");
   return a;
  }
  private String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
  private WikiClient.Article checkedStream(String title,InputStream in)throws Exception {
   ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];
   for(int n;(n=in.read(b))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>WikiClient.MAX_BYTES)throw new IOException("Almanac too large");out.write(b,0,n);}
   return check(title,new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)));
  }
  private String asset(String title)throws Exception{return BUNDLED+key(title)+".json.gz";}
  WikiClient.Article read(String title){
   WikiClient.Article local=null,bundled=null;
   synchronized(DISK_LOCK){try(InputStream in=new AtomicFile(file(title)).openRead()){local=checkedStream(title,in);}catch(Exception ignored){}}
   if(Thread.currentThread().isInterrupted())return local;
   try(InputStream raw=context.getAssets().open(asset(title));InputStream in=new GZIPInputStream(raw)){bundled=checkedStream(title,in);}catch(Exception ignored){}
   if(local==null)return bundled;
   if(bundled==null||local.revision>=bundled.revision)return local;
   return bundled;
  }
  boolean update(String title,Provider provider)throws Exception{
   WikiClient.Article previous=read(title);
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   JSONObject reply=provider.retrieve(title);
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   WikiClient.Article candidate=check(title,reply);
   if(previous!=null&&candidate.revision<=previous.revision)return false;
   if(previous!=null){
    EnumSet<WikiClient.Semantic> oldSections=sectionKinds(previous),newSections=sectionKinds(candidate);
    for(WikiClient.Semantic required:new WikiClient.Semantic[]{WikiClient.Semantic.SUMMARY,WikiClient.Semantic.HOW_TO_RUN,WikiClient.Semantic.EXAMPLE})if(oldSections.contains(required)&&!newSections.contains(required))throw new IOException("Updated article misses an existing almanac section");
   }
   WikiClient.Article stored=write(title,reply);WikiClient.CACHE.put(title,stored,System.currentTimeMillis());
   return true;
  }
  private static EnumSet<WikiClient.Semantic> sectionKinds(WikiClient.Article article){
   EnumSet<WikiClient.Semantic> result=EnumSet.noneOf(WikiClient.Semantic.class);
   for(WikiClient.Block b:article.blocks){result.add(b.semantic);result.add(b.section);}
   for(WikiClient.Section s:article.sections)result.add(s.semantic);
   return result;
  }
  synchronized boolean exists(String title){
   try{File f=file(title);if(f.isFile()&&f.length()>0&&f.length()<=WikiClient.MAX_BYTES)return true;
    try(InputStream ignored=context.getAssets().open(asset(title))){return true;}
   }catch(Exception e){return false;}
  }
  WikiClient.Article write(String title,JSONObject json)throws Exception{
   WikiClient.Article a=check(title,json);byte[] bytes=json.toString().getBytes(StandardCharsets.UTF_8);
   if(bytes.length>WikiClient.MAX_BYTES)throw new IOException("Almanac too large");
   synchronized(DISK_LOCK){WikiClient.Article latest=read(title);if(latest!=null&&latest.revision>=a.revision)return latest;
   if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create offline storage");
   File target=file(title);long size=0;File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&!f.equals(target))size+=f.length();
   if(size+bytes.length>MAX_DISK)throw new IOException("Offline storage limit reached");
   AtomicFile f=new AtomicFile(target);FileOutputStream out=f.startWrite();try{out.write(bytes);f.finishWrite(out);}catch(Exception e){f.failWrite(out);throw e;}return a;}
  }
  WikiClient.Article load(String title,Provider provider)throws Exception{
   WikiClient.Article a=read(title);if(a!=null)return a;if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();JSONObject data=provider.retrieve(title);if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();return write(title,data);
  }
 }
 static List<String> roster(GrimoireData data){LinkedHashSet<String> names=new LinkedHashSet<>();for(GrimoireData.Role r:data.official.values()){String name=WikiClient.title(r.name);if(name!=null&&names.size()<MAX_ROLES)names.add(name);}return new ArrayList<>(names);}
 interface Progress {void update(int done,int total,int failed,String name);}
 // Sequential, polite pace; stop after three consecutive failures so a lost
 // connection doesn't hammer the service. Every successful page is atomic and
 // future runs skip it, including after cancellation/process restart.
 static void batch(Store store,List<String> roster,Provider source,Progress progress,long pauseMs)throws InterruptedException{
  int done=0,failed=0,streak=0;int total=Math.min(MAX_ROLES,roster.size());for(int i=0;i<total;i++){if(Thread.currentThread().isInterrupted())throw new InterruptedException();String name=roster.get(i);boolean cached=store.read(name)!=null;
   try{if(!cached)store.load(name,source);done++;streak=0;}catch(Exception e){if(Thread.currentThread().isInterrupted())throw new InterruptedException();failed++;streak++;}
   progress.update(done,total,failed,name);if(streak>=3)break;if(!cached&&pauseMs>0)Thread.sleep(pauseMs);
  }
 }
 interface UpdateProgress {void update(int checked,int total,int changed,int failed,String title);}
 static void batchUpdate(Store store,List<String> roles,Provider source,UpdateProgress progress,long pauseMs)throws InterruptedException{
  int checked=0,changed=0,failed=0,streak=0,total=Math.min(MAX_ROLES,roles.size());
  for(int i=0;i<total;i++){
   if(Thread.currentThread().isInterrupted())throw new InterruptedException();
   String name=roles.get(i);
   try{if(store.update(name,source))changed++;streak=0;}catch(Exception ex){if(Thread.currentThread().isInterrupted())throw new InterruptedException();failed++;streak++;}
   checked++;progress.update(checked,total,changed,failed,name);
   if(streak>=3)break;if(pauseMs>0)Thread.sleep(pauseMs);
  }
 }
 static void showDownload(MainActivity h){
  h.openBottom("Update almanacs",440,l->{
   Store store=new Store(h);List<String> roles=roster(h.data);int n=0;for(String title:roles)if(store.exists(title))n++;
   h.add(l,h.text("Official character pages",18,MainActivity.GOLD,true),-1,-2,0);
   h.add(l,h.text("Available offline from installation. Check the official Wiki for newer revisions. Existing pages stay available if a check fails.",14,MainActivity.MUTED,false),-1,-2,8);
   ProgressBar bar=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(roles.size());bar.setProgress(0);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MainActivity.GOLD));h.add(l,bar,-1,14,14);
   TextView status=h.text(n+" / "+roles.size()+" available offline",14,MainActivity.TEXT,false);h.add(l,status,-1,-2,7);
   TextView action=h.pill("Check for updates",true,()->{});IconGlyph.apply(action,"rotate-cw",MainActivity.ON_ACCENT,18,true);h.add(l,action,-1,48,12);
   final Future<?>[] job={null};final int[] generation={0};
   action.setOnClickListener(v->{if(job[0]!=null){generation[0]++;job[0].cancel(true);job[0]=null;status.setText("Paused · existing pages retained");action.setText("Check for updates");return;}
    final int gen=++generation[0];action.setText("Pause updates");status.setText("Checking official Wiki…");bar.setProgress(0);
    job[0]=UPDATES.submit(()->{final int[] last={0,0,0};try{batchUpdate(store,roles,LIVE,(checked,total,changed,failed,name)->{last[0]=checked;last[1]=changed;last[2]=failed;h.runOnUiThread(()->{if(gen!=generation[0]||!l.isAttachedToWindow())return;bar.setProgress(checked);status.setText(checked+" / "+total+" checked · "+changed+" updated"+(failed>0?" · "+failed+" unavailable":"")+" · "+name);});},350);}catch(InterruptedException stopped){return;}h.runOnUiThread(()->{if(gen!=generation[0]||!l.isAttachedToWindow())return;job[0]=null;status.setText(last[0]+" / "+roles.size()+" checked · "+last[1]+" updated"+(last[2]>0?" · "+last[2]+" unavailable":"")+(last[0]<roles.size()?" · Check again when connected":""));action.setText("Check for updates");});});
   });
   l.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){generation[0]++;if(job[0]!=null)job[0].cancel(true);job[0]=null;}});
  });
 }
 static void header(MainActivity h,LinearLayout host,String title){LinearLayout row=h.row();row.setGravity(android.view.Gravity.CENTER_VERTICAL);TextView heading=h.title(title,21);row.addView(heading,new LinearLayout.LayoutParams(0,-2,1));TextView icon=h.vectorButton("rotate-cw","Check for updated official almanacs",()->showDownload(h));row.addView(icon,h.lp(48,48));h.add(host,row,-1,-2,5);}
 /** Preload the small semantic article once for Overview flavour; attach the richer
  * scroll tree only when the user actually selects the Almanac tab. */
 static Runnable bind(MainActivity h,GrimoireData.Role role,LinearLayout host,LinearLayout overviewFlavour,LinearLayout almanacFlavour,LinearLayout contents,View referenceAnchor){
  if(!h.data.official.containsKey(role.id))return ()->{};
  String title=h.data.official.get(role.id).name;Store store=new Store(h);LinearLayout block=h.vertical();block.setTag("official-almanac");h.add(host,block,-1,-2,5);
  TextView status=h.text("Reading offline almanac…",13,MainActivity.MUTED,false);h.add(block,status,-1,-2,0);
  final Future<?>[] job={null};final int[] gen={0};final boolean[] selected={false},drawn={false},failed={false};
  final WikiClient.Article[] article={null};final Runnable[] request={null};
  Runnable publish=()->{
   if(!selected[0]||drawn[0])return;
   WikiClient.Article result=article[0];if(result==null&&!failed[0])return;
   block.removeAllViews();header(h,block,"Official almanac");
   if(result!=null){
    TextView source=h.text(WikiClient.ATTRIBUTION+" · Revision "+result.revision+" · Available offline",12,MainActivity.MUTED,false);h.add(block,source,-1,-2,9);
    WikiUi.renderAlmanac(h,role,result,block,contents,referenceAnchor);drawn[0]=true;
   }else{
    h.add(block,h.text("Official almanac unavailable offline",15,MainActivity.GOLD,true),-1,-2,5);
    h.add(block,h.text("Built-in ability, reminders and night order remain available offline.",13,MainActivity.MUTED,false),-1,-2,8);
    TextView retry=h.pill("Download this page",true,()->{failed[0]=false;drawn[0]=false;block.removeAllViews();h.add(block,status,-1,-2,0);status.setText("Downloading official almanac…");status.setTag("online");request[0].run();});IconGlyph.apply(retry,"download",MainActivity.ON_ACCENT,18,true);h.add(block,retry,-1,48,8);
    drawn[0]=true;
   }
  };
  request[0]=()->{
   if(job[0]!=null||article[0]!=null)return;
   int token=++gen[0];boolean online="online".equals(status.getTag());status.setTag(null);
   job[0]=IO.submit(()->{WikiClient.Article result=null;try{result=online?store.load(title,LIVE):store.read(title);}catch(Exception ignored){}WikiClient.Article ready=result;
    h.runOnUiThread(()->{if(token!=gen[0]||!overviewFlavour.isAttachedToWindow())return;job[0]=null;article[0]=ready;failed[0]=ready==null;drawn[0]=false;
     if(ready!=null){overviewFlavour.removeAllViews();almanacFlavour.removeAllViews();AlmanacPresentation.flavour(h,ready,overviewFlavour);AlmanacPresentation.flavour(h,ready,almanacFlavour);}
     publish.run();
    });
   });
  };
  overviewFlavour.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   public void onViewAttachedToWindow(View v){if(article[0]==null&&!failed[0])overviewFlavour.post(request[0]);}
   public void onViewDetachedFromWindow(View v){gen[0]++;if(job[0]!=null)job[0].cancel(true);job[0]=null;}
  });
  if(overviewFlavour.isAttachedToWindow())overviewFlavour.post(request[0]);
  return ()->{selected[0]=true;if(article[0]==null&&!failed[0]&&job[0]==null&&overviewFlavour.isAttachedToWindow())request[0].run();publish.run();};
 }
}

