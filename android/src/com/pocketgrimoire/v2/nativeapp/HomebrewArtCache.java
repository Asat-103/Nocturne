package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Only source-owned public artwork requested for the opened Homebrew page.
 * Selected character definitions/art remain in the separate permanent saved collection. */
final class HomebrewArtCache {
    static final int MEMORY_BYTES=10*1024*1024,DISK_BYTES=16*1024*1024,FILE_MAX=512*1024,FILE_COUNT=256;
    static final long TTL=7L*24*60*60*1000;
    private static final int MAGIC=0x48424131;
    private static final java.util.concurrent.atomic.AtomicLong SEQUENCE=new java.util.concurrent.atomic.AtomicLong();
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(6,6,20L,TimeUnit.SECONDS,new PriorityBlockingQueue<Runnable>(64),r->{Thread t=new Thread(r,"Nocturne-homebrew-art");t.setDaemon(true);return t;});
    static{IO.allowCoreThreadTimeOut(true);}
    interface Fetcher {byte[] fetch(String url) throws Exception;}
    static final class Entry{final Bitmap bitmap;final long fetched;Entry(Bitmap b,long f){bitmap=b;fetched=f;}}
    private final File dir;private final Fetcher fetcher;private long lastTrim;
    private final ConcurrentMap<String,CompletableFuture<DiskData>> pendingBytes=new ConcurrentHashMap<>();
    private final LruCache<String,Entry> memory=new LruCache<String,Entry>(MEMORY_BYTES){protected int sizeOf(String k,Entry e){return e.bitmap.getAllocationByteCount();}};
    private static HomebrewArtCache shared;
    static synchronized HomebrewArtCache get(Context c){File d=new File(c.getCacheDir(),"homebrew-art-v1");if(shared==null||!shared.dir.equals(d))shared=new HomebrewArtCache(d,HomebrewArtCache::fetchPublic);return shared;}
    HomebrewArtCache(File directory,Fetcher fetcher){dir=directory;this.fetcher=fetcher;}
    private static byte[] fetchPublic(String url)throws Exception{if(url.startsWith("https://botchomebrew.wiki/assets/"))url=HomebrewIndex.ORIGIN+java.net.URI.create(url).getRawPath();HttpsURLConnection c=HomebrewIndex.connect(url,"image/webp,image/png,image/jpeg",FILE_MAX);try{c.setConnectTimeout(4000);c.setReadTimeout(5000);int code=c.getResponseCode();String original=HomebrewIndex.originalThumb(url);if((code==404||code==410)&&!original.isEmpty())return fetchPublic(original);return HomebrewIndex.read(c,FILE_MAX,"image/");}finally{c.disconnect();}}
    static boolean fresh(long when){long age=System.currentTimeMillis()-when;return age>=-60000&&age<TTL;}
    private void remember(String url,Entry entry){
        memory.put(url,entry);
        String original=HomebrewIndex.originalThumb(url);
        if(original.isEmpty())original=url;
        try{String key=HomebrewCatalog.artUri(original).toString();if(!key.equals(url))memory.put(key,entry);}
        catch(IllegalArgumentException ignored){}
    }
    Bitmap hit(String url){if(url==null||url.isEmpty())return null;Entry e=memory.get(url);if(e==null)return null;if(!fresh(e.fetched)){memory.remove(url);return null;}return e.bitmap;}
    private static Bitmap decode(byte[] raw){if(raw==null||raw.length==0||raw.length>FILE_MAX)return null;BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,o);if(o.outWidth<=0||o.outHeight<=0||o.outWidth>2048||o.outHeight>2048)return null;o.inJustDecodeBounds=false;o.inSampleSize=Math.max(1,Integer.highestOneBit(Math.max(o.outWidth,o.outHeight)/192));Bitmap b=BitmapFactory.decodeByteArray(raw,0,raw.length,o);if(b==null)return null;int max=Math.max(b.getWidth(),b.getHeight());if(max<=192)return b;Bitmap scaled=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*192f/max)),Math.max(1,Math.round(b.getHeight()*192f/max)),true);if(scaled!=b)b.recycle();return scaled;}
    private static String key(String url){try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder(64);for(byte x:digest)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}catch(Exception ex){throw new IllegalStateException(ex);}}
    File file(String url){return new File(dir,key(url)+".img");}
    static final class DiskData{final byte[] bytes;final long fetched;DiskData(byte[] b,long f){bytes=b;fetched=f;}}
    private synchronized DiskData readFile(String url){File f=file(url);if(!f.isFile())return null;try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){if(f.length()>FILE_MAX+16||in.readInt()!=MAGIC)throw new IOException("Invalid preview");long fetched=in.readLong();int n=in.readInt();if(!fresh(fetched)||n<=0||n>FILE_MAX||f.length()!=16L+n)throw new IOException("Expired preview");byte[] raw=new byte[n];in.readFully(raw);f.setLastModified(System.currentTimeMillis());return new DiskData(raw,fetched);}catch(Exception ex){f.delete();return null;}}
    private synchronized void writeFile(String url,byte[] raw,long fetched){if(raw==null||raw.length>FILE_MAX||Thread.currentThread().isInterrupted())return;File tmp=null;try{if(!dir.isDirectory()&&!dir.mkdirs())return;tmp=File.createTempFile("art-",".tmp",dir);try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){out.writeInt(MAGIC);out.writeLong(fetched);out.writeInt(raw.length);out.write(raw);}if(Thread.currentThread().isInterrupted())return;File target=file(url);if(!tmp.renameTo(target)){target.delete();if(!tmp.renameTo(target))return;}tmp=null;trim();}catch(IOException ignored){}finally{if(tmp!=null)tmp.delete();}}
    synchronized void trim(){File[] listing=dir.listFiles();if(listing==null)return;ArrayList<File> files=new ArrayList<>();long total=0;for(File f:listing){if(!f.isFile())continue;String name=f.getName();if(!name.matches("[a-f0-9]{64}\\.img"))continue;boolean keep=false;try(DataInputStream in=new DataInputStream(new FileInputStream(f))){keep=in.readInt()==MAGIC&&fresh(in.readLong())&&f.length()<=FILE_MAX+16;}catch(IOException ignored){}if(!keep){f.delete();continue;}files.add(f);total+=f.length();}files.sort(Comparator.comparingLong(File::lastModified));int remain=files.size();for(File f:files){if(remain<=FILE_COUNT&&total<=DISK_BYTES)break;long bytes=f.length();if(f.delete()){remain--;total-=bytes;}}}
    private synchronized void maybeTrim(){long now=android.os.SystemClock.elapsedRealtime();if(lastTrim==0||now-lastTrim>3600000){lastTrim=Math.max(1,now);trim();}}
    Bitmap load(String url,boolean network)throws Exception{if(Thread.currentThread().isInterrupted())return null;maybeTrim();Bitmap b=hit(url);if(b!=null)return b;DiskData disk=readFile(url);if(disk!=null){b=decode(disk.bytes);if(b!=null){remember(url,new Entry(b,disk.fetched));return b;}file(url).delete();}if(!network||Thread.currentThread().isInterrupted())return null;return loadShared(url);}
    private Bitmap loadShared(String url)throws Exception{
        CompletableFuture<DiskData> own=new CompletableFuture<>(),prior=pendingBytes.putIfAbsent(url,own);
        if(prior!=null){DiskData stored=prior.get();Bitmap b=hit(url);if(b!=null)return b;if(stored==null)return null;b=decode(stored.bytes);if(b!=null)remember(url,new Entry(b,stored.fetched));return b;}
        try{
            byte[] raw=fetcher.fetch(url);if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            Bitmap b=decode(raw);if(b!=null){long now=System.currentTimeMillis();remember(url,new Entry(b,now));writeFile(url,raw,now);own.complete(new DiskData(raw,now));}
            else own.complete(null);
            return b;
        }catch(Exception e){own.completeExceptionally(e);throw e;}finally{pendingBytes.remove(url,own);}
    }
    // Exact original URL only; thumbnail aliases never satisfy permanent retention.
    byte[] rawExact(String url){
        DiskData stored=readFile(url);if(stored!=null)return stored.bytes;
        CompletableFuture<DiskData> loading=pendingBytes.get(url);if(loading!=null)try{stored=loading.get(6,TimeUnit.SECONDS);return stored==null?null:stored.bytes;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}catch(Exception ignored){}
        return null;
    }
    void clearMemory(){memory.evictAll();}

    /** One generation-safe scope; only current-page keys and explicit detail.
     * A pending row displays a neutral art skeleton, never a fake role symbol. */
    static final class Page {
        final HomebrewArtCache cache;final Handler main=new Handler(Looper.getMainLooper());
        final LinkedHashSet<String> current=new LinkedHashSet<>();final Map<String,Job> jobs=new HashMap<>();final Set<String> failed=new HashSet<>(),retryScheduled=new HashSet<>();final Map<String,Integer> retries=new HashMap<>();
        final Map<String,List<WeakReference<Preview>>> targets=new HashMap<>();boolean network=true,attached=false;
        Page(HomebrewArtCache c){cache=c;}
        void activate(){attached=true;}
        private void network(boolean online){if(online&&!network){failed.clear();ArrayList<Job> stale=new ArrayList<>();for(String key:new ArrayList<>(jobs.keySet()))if(!jobs.get(key).online)stale.add(jobs.remove(key));for(Job j:stale)IO.remove(j);for(Job j:stale)j.cancel(true);}network=online;}
        void page(List<HomebrewIndex.Card> rows,boolean online){ArrayList<String> keys=new ArrayList<>();for(HomebrewIndex.Card c:rows)keys.add(c.thumb);pageKeys(keys,online);}
        void pageKeys(Collection<String> keys,boolean online){network(online);LinkedHashSet<String> next=new LinkedHashSet<>();for(String key:keys)if(key!=null&&!key.isEmpty()&&next.size()<HomebrewIndex.PAGE_SIZE)next.add(key);
            ArrayList<Job> obsolete=new ArrayList<>();for(String url:new ArrayList<>(jobs.keySet()))if(!next.contains(url))obsolete.add(jobs.remove(url));for(Job j:obsolete)IO.remove(j);for(Job j:obsolete)j.cancel(true);
            targets.keySet().retainAll(next);failed.retainAll(next);retryScheduled.retainAll(next);retries.keySet().retainAll(next);current.clear();current.addAll(next);for(String url:current)request(url);}
        void retry(boolean online){network(online);failed.clear();retries.clear();for(String url:current)request(url);}
        void detach(){attached=false;for(Job job:jobs.values())IO.remove(job);for(Job job:jobs.values())job.cancel(true);jobs.clear();current.clear();failed.clear();targets.clear();retryScheduled.clear();retries.clear();}
        void bind(Preview v,String url){v.url=url;if(url==null||url.isEmpty()){v.unavailable(false);return;}Bitmap hit=cache.hit(url);if(hit!=null){v.ready(hit,false);return;}if(failed.contains(url))v.unavailable(true);else v.pending();if(!current.contains(url))return;List<WeakReference<Preview>> refs=targets.computeIfAbsent(url,k->new ArrayList<>());refs.removeIf(w->w.get()==null);while(refs.size()>=8)refs.remove(0);refs.add(new WeakReference<>(v));request(url);Job active=jobs.get(url);if(active!=null&&active.rank!=0&&IO.remove(active)){active.rank=0;IO.getQueue().offer(active);}}
        private void deliver(String url,Bitmap bitmap){List<WeakReference<Preview>> refs=bitmap==null?targets.get(url):targets.remove(url);if(refs!=null)for(WeakReference<Preview> w:refs){Preview v=w.get();if(v!=null&&url.equals(v.url)){if(bitmap==null)v.unavailable(true);else v.ready(bitmap,true);}}}
        private void request(String url){if(!attached||!current.contains(url)||jobs.containsKey(url)||failed.contains(url)||retryScheduled.contains(url))return;Bitmap hit=cache.hit(url);if(hit!=null){deliver(url,hit);return;}Job job=new Job(url,network);jobs.put(url,job);try{if(IO.getQueue().size()>=64)throw new RejectedExecutionException();IO.execute(job);retries.remove(url);}catch(RejectedExecutionException ex){jobs.remove(url);int n=retries.getOrDefault(url,0)+1;retries.put(url,n);if(n>12){failed.add(url);deliver(url,null);return;}retryScheduled.add(url);main.postDelayed(()->{retryScheduled.remove(url);if(attached&&current.contains(url))request(url);},180);}}
        final class Job extends FutureTask<Bitmap> implements Comparable<Job>{final String url;final boolean online;final long sequence=SEQUENCE.getAndIncrement();volatile int rank=1;public int compareTo(Job other){int x=Integer.compare(rank,other.rank);return x!=0?x:Long.compare(sequence,other.sequence);}Job(String key,boolean online){super(()->{try{return cache.load(key,online);}catch(Exception|OutOfMemoryError bad){return null;}});url=key;this.online=online;}protected void done(){Bitmap result=null;try{if(!isCancelled())result=get();}catch(Exception ignored){}Bitmap finalResult=result;main.post(()->{if(!attached||jobs.get(url)!=this||!current.contains(url))return;jobs.remove(url);if(finalResult==null)failed.add(url);deliver(url,finalResult);});}}
    }
    static final class Preview extends FrameLayout {
        final MainActivity h;final ImageView image;final TextView label;String url="";String state="pending";Runnable stateChanged;void onState(Runnable action){stateChanged=action;if(action!=null)action.run();}void notifyState(){if(stateChanged!=null)stateChanged.run();}
        Preview(MainActivity h){super(h);this.h=h;setClipChildren(false);image=new ImageView(h){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final RectF dst=new RectF();@Override protected void onDraw(Canvas canvas){android.graphics.drawable.Drawable d=getDrawable();if(d instanceof android.graphics.drawable.BitmapDrawable){Bitmap b=((android.graphics.drawable.BitmapDrawable)d).getBitmap();if(b!=null&&!b.isRecycled()&&getWidth()>0&&getHeight()>0){float scale=Math.min(getWidth()/(float)b.getWidth(),getHeight()/(float)b.getHeight());float w=b.getWidth()*scale,ht=b.getHeight()*scale;dst.set((getWidth()-w)/2,(getHeight()-ht)/2,(getWidth()+w)/2,(getHeight()+ht)/2);canvas.drawBitmap(b,null,dst,p);return;}}super.onDraw(canvas);}};image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);addView(image,new FrameLayout.LayoutParams(-1,-1));label=h.text("",10,MainActivity.MUTED,false);label.setGravity(Gravity.CENTER);label.setMaxLines(2);label.setIncludeFontPadding(false);label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);addView(label,new FrameLayout.LayoutParams(-1,-1));setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void pending(){state="pending";image.animate().cancel();image.setImageDrawable(null);image.setAlpha(1);label.setText("");label.setVisibility(View.GONE);setBackground(h.bg(MainActivity.PANEL,MainActivity.LINE,8));notifyState();}
        void unavailable(boolean retry){state="unavailable";image.animate().cancel();image.setImageDrawable(null);setBackground(null);label.setText(retry?"Art unavailable":"No art");label.setVisibility(View.VISIBLE);notifyState();}
        void ready(Bitmap b,boolean animate){state="ready";setBackground(null);label.setVisibility(View.GONE);image.animate().cancel();image.setImageBitmap(b);image.invalidate();invalidate();if(animate&&!h.data.reduceMotion&&android.animation.ValueAnimator.areAnimatorsEnabled()){image.setAlpha(.2f);image.animate().alpha(1f).setDuration(150).start();}else image.setAlpha(1f);notifyState();}
    }
}

