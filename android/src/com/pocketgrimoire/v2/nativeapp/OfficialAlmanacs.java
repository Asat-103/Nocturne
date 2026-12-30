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

/** Explicit local-only retrieval of the built-in official roster. No third-party
 * imports, recursive link requests or prepackaged article corpus. */
final class OfficialAlmanacs {
 private OfficialAlmanacs(){}
 static final int MAX_ROLES=512;
 static final long MAX_DISK=128L*1024*1024;
 static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"official-almanacs");t.setDaemon(true);return t;});
 interface Provider {JSONObject retrieve(String title)throws Exception;}
 static final Provider LIVE=title->WikiClient.request(WikiClient.articleUrl(title));
 static final class Store {
  final File dir;
  Store(Context context){dir=new File(context.getFilesDir(),"official-almanacs-v1");}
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
  synchronized WikiClient.Article read(String title){
   try{AtomicFile f=new AtomicFile(file(title));byte[] bytes;try(InputStream in=f.openRead()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;){if(out.size()+n>WikiClient.MAX_BYTES)return null;out.write(b,0,n);}bytes=out.toByteArray();}return check(title,new JSONObject(new String(bytes,StandardCharsets.UTF_8)));}catch(Exception ignored){return null;}
  }
  synchronized boolean exists(String title){try{File f=file(title);return f.isFile()&&f.length()>0&&f.length()<=WikiClient.MAX_BYTES;}catch(Exception e){return false;}}
  synchronized WikiClient.Article write(String title,JSONObject json)throws Exception{
   WikiClient.Article a=check(title,json);byte[] bytes=json.toString().getBytes(StandardCharsets.UTF_8);
   if(bytes.length>WikiClient.MAX_BYTES)throw new IOException("Almanac too large");
   if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create offline storage");
   File target=file(title);long size=0;File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&!f.equals(target))size+=f.length();
   if(size+bytes.length>MAX_DISK)throw new IOException("Offline storage limit reached");
   AtomicFile f=new AtomicFile(target);FileOutputStream out=f.startWrite();try{out.write(bytes);f.finishWrite(out);}catch(Exception e){f.failWrite(out);throw e;}return a;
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
 static void showDownload(MainActivity h){
  h.openBottom("Offline almanacs",440,l->{
   Store store=new Store(h);List<String> roles=roster(h.data);int n=0;for(String title:roles)if(store.exists(title))n++;
   h.add(l,h.text("Official character pages",18,MainActivity.GOLD,true),-1,-2,0);
   h.add(l,h.text("Keep official Wiki character references on this device for offline games. Downloads use the public Wiki, include revision attribution, and resume without repeating saved pages.",14,MainActivity.MUTED,false),-1,-2,8);
   ProgressBar bar=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(roles.size());bar.setProgress(n);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MainActivity.GOLD));h.add(l,bar,-1,14,14);
   TextView status=h.text(n+" / "+roles.size()+" local pages",14,MainActivity.TEXT,false);h.add(l,status,-1,-2,7);
   TextView action=h.pill(n==roles.size()?"Verify saved pages":"Download or resume",true,()->{});IconGlyph.apply(action,"download",MainActivity.ON_ACCENT,18,true);h.add(l,action,-1,48,12);
   final Future<?>[] job={null};final int[] generation={0};
   action.setOnClickListener(v->{if(job[0]!=null){generation[0]++;job[0].cancel(true);job[0]=null;status.setText("Paused · saved pages retained");action.setText("Resume downloads");return;}
    final int gen=++generation[0];action.setText("Pause downloads");status.setText("Checking saved pages…");job[0]=IO.submit(()->{final int[] last={0,0};try{batch(store,roles,LIVE,(done,total,failed,name)->{last[0]=done;last[1]=failed;h.runOnUiThread(()->{if(gen!=generation[0]||!l.isAttachedToWindow())return;bar.setProgress(done);status.setText(done+" / "+total+" saved"+(failed>0?" · "+failed+" unavailable":"")+" · "+name);});},350);}catch(InterruptedException ignored){return;}h.runOnUiThread(()->{if(gen!=generation[0]||!l.isAttachedToWindow())return;job[0]=null;status.setText(last[0]+" / "+roles.size()+" pages saved"+(last[0]<roles.size()?" · Resume to retry unavailable pages":" · Ready offline"));action.setText(last[0]==roles.size()?"Verify saved pages":"Resume downloads");});});
   });
   l.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){generation[0]++;if(job[0]!=null)job[0].cancel(true);job[0]=null;}});
  });
 }
 static void header(MainActivity h,LinearLayout host,String title){LinearLayout row=h.row();row.setGravity(android.view.Gravity.CENTER_VERTICAL);TextView heading=h.title(title,21);row.addView(heading,new LinearLayout.LayoutParams(0,-2,1));TextView icon=h.vectorButton("download","Download official character almanacs for offline",()->showDownload(h));row.addView(icon,h.lp(48,48));h.add(host,row,-1,-2,5);}
 static void bind(MainActivity h,GrimoireData.Role role,LinearLayout host,LinearLayout flavour){
  if(!h.data.official.containsKey(role.id))return;
  String title=h.data.official.get(role.id).name;Store store=new Store(h);LinearLayout block=h.vertical();block.setTag("official-almanac");h.add(host,block,-1,-2,12);
  TextView status=h.text("Checking official almanac…",13,MainActivity.MUTED,false);h.add(block,status,-1,-2,0);
  final Future<?>[] job={null};final int[] gen={0};
  final boolean[] fetch={false};Runnable[] request={null};request[0]=()->{int token=++gen[0];block.removeAllViews();h.add(block,status,-1,-2,0);status.setText(fetch[0]?"Downloading official almanac…":"Reading saved almanac…");boolean online=fetch[0];fetch[0]=false;if(job[0]!=null)job[0].cancel(true);job[0]=IO.submit(()->{WikiClient.Article page=null;try{page=online?store.load(title,LIVE):store.read(title);}catch(Exception ignored){}WikiClient.Article result=page;h.runOnUiThread(()->{if(token!=gen[0]||!block.isAttachedToWindow())return;job[0]=null;block.removeAllViews();if(result!=null){flavour.removeAllViews();WikiUi.renderFlavour(h,result,flavour);header(h,block,"Official almanac");h.add(block,h.text(WikiClient.ATTRIBUTION+" · Revision "+result.revision+" · Saved offline",12,MainActivity.MUTED,false),-1,-2,4);WikiUi.renderAlmanac(h,role,result,block);}else{header(h,block,"Official almanac");h.add(block,h.text("Official almanac not downloaded",15,MainActivity.GOLD,true),-1,-2,0);h.add(block,h.text("Built-in ability, reminders and night order remain available offline.",13,MainActivity.MUTED,false),-1,-2,5);TextView retry=h.pill(online?"Retry download":"Download this page",true,()->{fetch[0]=true;request[0].run();});IconGlyph.apply(retry,"download",MainActivity.ON_ACCENT,18,true);h.add(block,retry,-1,48,8);}});});};
  block.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){block.post(request[0]);}public void onViewDetachedFromWindow(View v){gen[0]++;if(job[0]!=null)job[0].cancel(true);job[0]=null;}});if(block.isAttachedToWindow())block.post(request[0]);
 }
}
