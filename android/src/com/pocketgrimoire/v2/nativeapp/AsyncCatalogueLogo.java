package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.lang.ref.WeakReference;
import java.io.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Exact native raster at the measured catalogue slot size. No Activity/View touches from worker.
 * At most two background-priority exact renders, with visible jobs ranked ahead of prewarm. */
final class AsyncCatalogueLogo extends View {
    private static final int CACHE_BYTES=16*1024*1024;
    private static final int QUEUE_LIMIT=48;
    private static final java.util.concurrent.atomic.AtomicLong SEQUENCE=new java.util.concurrent.atomic.AtomicLong();
    private static final class RankedTask extends FutureTask<Void> implements Comparable<RankedTask>{final long sequence=SEQUENCE.getAndIncrement();volatile int rank;RankedTask(Callable<Void> task,boolean visible){super(task);rank=visible?0:1;}public int compareTo(RankedTask other){int order=Integer.compare(rank,other.rank);return order!=0?order:Long.compare(sequence,other.sequence);}}
    private static final android.util.LruCache<String,Bitmap> CACHE=new android.util.LruCache<String,Bitmap>(CACHE_BYTES){
        @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
    };
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor WORK=new ThreadPoolExecutor(2,2,30L,TimeUnit.SECONDS,new PriorityBlockingQueue<Runnable>(QUEUE_LIMIT),r->{
        Thread t=new Thread(()->{try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);}catch(RuntimeException ignored){}r.run();},"Nocturne-catalogue-logo");t.setDaemon(true);return t;
    });
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30L,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16),r->{Thread t=new Thread(()->{try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);}catch(RuntimeException ignored){}r.run();},"Nocturne-logo-disk");t.setDaemon(true);return t;});
    private static final Object DISK_LOCK=new Object();private static final java.util.Set<String> DISK_PENDING=new java.util.HashSet<>();private static long diskPendingBytes;
    static {WORK.allowCoreThreadTimeOut(true);DISK.allowCoreThreadTimeOut(true);}
    private final Context app;
    private final ScriptIdentity.LogoSpec spec;private final ScriptLogoShimmer shimmer;
    private final boolean light,still;
    private final long rowDelay;
    private final int skeletonColor;
    private boolean pageWarm,diskReady,retainPage=true;private int pageCount=1;
    private static final long PAGE_RASTER_LIMIT=40L*1024*1024, DISK_LIMIT=96L*1024*1024;
    private float radius;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect visible=new Rect();
    private final RectF destination=new RectF();
    private Bitmap image;
    private RankedTask pending;
    private long generation,fadeStart;
    private boolean failed,atomic,deliveredCallback,fallbackReturn;
    // Fallback is a presentation state, NOT cancellation or render failure.
    // A visible queued/in-flight job must keep its place; only true failures use backoff.
    private int renderFailures;
    private long retryAfter;
    private static final int MAX_RENDER_FAILURES=3;
    private static final long FALLBACK_MS=2600;
    private long visibleSince;
    private Runnable onReady;private WeakReference<View> visibilityAnchor;
    // Stable periodic watchdog: a queue rejection, cancellation or missed draw must not
    // leave the slot shimmering forever. Time counts only while the slot is visible.
    private final Runnable watchdog=this::tick;
    private boolean tickQueued;
    private final ViewTreeObserver.OnScrollChangedListener scrollListener=this::checkVisibility;

    AsyncCatalogueLogo(Context c,String title,boolean horizontal,boolean light,boolean reduceMotion,int rowIndex){
        super(c);Context application=c.getApplicationContext();app=application==null?c:application;
        spec=new ScriptIdentity.LogoSpec(c,title,horizontal,horizontal,0);shimmer=new ScriptLogoShimmer(this,spec.name);this.light=light;still=reduceMotion;
        rowDelay=Math.min(5,Math.max(0,rowIndex))*18L;
        skeletonColor=MainActivity.LINE;radius=radiusFor(c,16,ScriptTools.CARD_PAD);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setWillNotDraw(false);
    }
    private float radiusFor(Context c,float outer,float inset){if(c instanceof MainActivity){MainActivity h=(MainActivity)c;return Math.max(0,h.dp(h.corner(h.innerRadius(outer,inset))));}return Math.max(0,c.getResources().getDisplayMetrics().density*Math.max(0,outer-inset));}
    void setContainerCorner(float outer,float inset){radius=radiusFor(getContext(),outer,inset);invalidate();}
    void setReadyListener(Runnable listener){atomic=true;onReady=listener;notifyReady();checkVisibility();}
    boolean isReady(){return image!=null||diskReady||failed;}
    void prewarmPage(int count){pageWarm=true;pageCount=Math.max(1,Math.min(50,count));post(this::checkVisibility);}
    boolean isFallback(){return failed;}
    private void notifyReady(){if(!isReady()||deliveredCallback||onReady==null)return;deliveredCallback=true;post(()->{if(isAttachedToWindow()&&onReady!=null&&isReady())onReady.run();});}
    private void scheduleTick(){if(!tickQueued&&isAttachedToWindow()){tickQueued=true;postDelayed(watchdog,100);}}
    private void tick(){tickQueued=false;checkVisibility();}
    private void resetClock(){visibleSince=0;removeCallbacks(watchdog);tickQueued=false;}
    private void resetRetry(){renderFailures=0;retryAfter=0;fallbackReturn=false;}
    void setVisibilityAnchor(View anchor){visibilityAnchor=new WeakReference<>(anchor);}
    private boolean measured(){return isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE&&getWidth()>1&&getHeight()>1;}
    private boolean requestNow(){return measured()&&(visibleNow()||pageWarm&&!diskReady);}
    private boolean visibleNow(){View anchor=visibilityAnchor==null?this:visibilityAnchor.get();if(anchor==null)anchor=this;return isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE&&getWidth()>1&&getHeight()>1&&anchor.isShown()&&anchor.getLocalVisibleRect(visible);}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();shimmer.attach();getViewTreeObserver().addOnScrollChangedListener(scrollListener);post(this::checkVisibility);}
    @Override protected void onDetachedFromWindow(){shimmer.detach();ViewTreeObserver v=getViewTreeObserver();if(v.isAlive())v.removeOnScrollChangedListener(scrollListener);cancel();resetClock();resetRetry();image=null;diskReady=false;failed=false;deliveredCallback=false;super.onDetachedFromWindow();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)post(this::checkVisibility);else {shimmer.stop();cancel();resetClock();if(failed)resetRetry();}}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);cancel();resetClock();resetRetry();image=null;diskReady=false;failed=false;deliveredCallback=false;post(this::checkVisibility);}
    private void checkVisibility(){
        if(!measured()){if(pending!=null)cancel();resetClock();return;}
        boolean visibleNow=visibleNow();if(visibleNow&&pending!=null&&pending.rank!=0&&WORK.remove(pending)){pending.rank=0;WORK.getQueue().offer(pending);}if(visibleNow&&pageWarm&&failed&&renderFailures==MAX_RENDER_FAILURES&&visibleSince==0){resetRetry();}retainPage=!pageWarm||(long)getWidth()*getHeight()*4*pageCount<=PAGE_RASTER_LIMIT;
        if(!visibleNow&&!pageWarm){if(pending!=null)cancel();resetClock();if(failed)resetRetry();return;}
        if(pageWarm&&!retainPage&&!visibleNow&&(diskReady||image!=null)){if(!diskReady&&image!=null){queueDisk(app,spec.cacheKey(getWidth(),getHeight(),light),image,new WeakReference<>(this),generation,getWidth(),getHeight());failed=true;renderFailures=MAX_RENDER_FAILURES;}image=null;notifyReady();resetClock();return;}
        if(image!=null){notifyReady();resetClock();return;}
        long now=SystemClock.uptimeMillis();if(visibleNow&&visibleSince==0)visibleSince=now;
        if(visibleNow&&!failed&&now-visibleSince>=FALLBACK_MS){
            // Display readable text now; NEVER cancel a legitimate visible queued/in-flight job.
            failed=true;invalidate();notifyReady();
        }
        maybeRequest();
        // Pending fallback needs no polling: deliver() will post its result. Queue saturation
        // keeps the single bounded watchdog active until a request has actually been accepted.
        if(image==null&&requestNow()&&((pending!=null&&!failed)||(pending==null&&renderFailures<MAX_RENDER_FAILURES)))scheduleTick();
        else if(image!=null)resetClock();
    }
    private void cancel(){generation++;RankedTask task=pending;pending=null;if(task!=null){task.cancel(false);WORK.remove(task);}}
    private void maybeRequest(){
        if(image!=null||pending!=null||!requestNow()||renderFailures>=MAX_RENDER_FAILURES||SystemClock.uptimeMillis()<retryAfter)return;
        final int w=getWidth(),h=getHeight();
        String key=spec.cacheKey(w,h,light);Bitmap cached=CACHE.get(key);
        final boolean onScreen=visibleNow();
        if(cached!=null&&(!pageWarm||retainPage||onScreen||diskReady)){boolean was=failed;failed=false;image=cached;fallbackReturn=was;fadeStart=was&&!still?SystemClock.uptimeMillis():0;deliveredCallback=was?false:deliveredCallback;invalidate();notifyReady();if(pageWarm&&!diskReady)queueDisk(app,key,cached,new WeakReference<>(this),generation,w,h);return;}
        // The requested size is bounded by the actual slot. Do not silently downsample artwork.
        if((long)w*h>4L*1024*1024){renderFailures=MAX_RENDER_FAILURES;failed=true;invalidate();notifyReady();return;}
        final long id=++generation;WeakReference<AsyncCatalogueLogo> target=new WeakReference<>(this);
        Context context=app;ScriptIdentity.LogoSpec inputs=spec;boolean theme=light,prewarm=pageWarm,needDiskBeforeRelease=prewarm&&!retainPage&&!onScreen;
        RankedTask task=new RankedTask(()->{
            Bitmap raster=null;boolean stored=false;try{raster=CACHE.get(key);File file=prewarm?diskFile(context,key):null;
            if(raster==null&&file!=null&&file.isFile()){BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),bounds);if(bounds.outWidth==w&&bounds.outHeight==h){raster=BitmapFactory.decodeFile(file.getPath());stored=raster!=null;if(stored)file.setLastModified(System.currentTimeMillis());}if(!stored)file.delete();}
            if(raster==null)raster=renderExact(context,inputs,w,h,theme);
            if(raster!=null){if(raster.getAllocationByteCount()<=CACHE_BYTES)CACHE.put(key,raster);if(file!=null){stored=stored||file.isFile();if(!stored&&needDiskBeforeRelease)stored=writeDisk(file,raster);}}
            }catch(RuntimeException|OutOfMemoryError ignored){}
            Bitmap ready=raster;boolean saved=stored;UI.post(()->{AsyncCatalogueLogo v=target.get();if(v!=null)v.deliver(id,w,h,ready,saved);});if(ready!=null&&prewarm&&!saved&&!needDiskBeforeRelease)queueDisk(context,key,ready,target,id,w,h);return null;
        },onScreen);
        pending=task;
        try{if(WORK.getQueue().size()>=QUEUE_LIMIT)throw new RejectedExecutionException();WORK.execute(task);}catch(RejectedExecutionException full){pending=null;retryAfter=SystemClock.uptimeMillis()+80;scheduleTick();}
    }
    private void deliver(long id,int w,int h,Bitmap raster,boolean stored){
        if(id!=generation||!isAttachedToWindow()||getWidth()!=w||getHeight()!=h)return;
        pending=null;if(raster==null){renderFailures++;retryAfter=SystemClock.uptimeMillis()+300L*renderFailures;failed=true;invalidate();notifyReady();if(renderFailures<MAX_RENDER_FAILURES&&requestNow())scheduleTick();return;}
        boolean was=failed;failed=false;renderFailures=0;retryAfter=0;fallbackReturn=was;diskReady=stored;image=pageWarm&&!retainPage&&!visibleNow()?null:raster;if(pageWarm&&!retainPage&&!visibleNow()&&!stored){failed=true;renderFailures=MAX_RENDER_FAILURES;queueDisk(app,spec.cacheKey(w,h,light),raster,new WeakReference<>(this),id,w,h);}fadeStart=still?0:was?SystemClock.uptimeMillis():atomic?0:SystemClock.uptimeMillis()+rowDelay;if(was)deliveredCallback=false;resetClock();invalidate();notifyReady();
    }
    private static void queueDisk(Context context,String key,Bitmap raster,WeakReference<AsyncCatalogueLogo> target,long id,int w,int h){if(raster==null)return;long bytes=raster.getAllocationByteCount();synchronized(DISK_LOCK){if(DISK_PENDING.contains(key)||diskPendingBytes+bytes>20L*1024*1024)return;DISK_PENDING.add(key);diskPendingBytes+=bytes;}try{DISK.execute(()->{boolean ok=false;try{File file=diskFile(context,key);ok=file!=null&&(file.isFile()||writeDisk(file,raster));}finally{synchronized(DISK_LOCK){DISK_PENDING.remove(key);diskPendingBytes-=bytes;}}if(ok)UI.post(()->{AsyncCatalogueLogo v=target.get();if(v!=null&&v.generation==id&&v.isAttachedToWindow()&&v.getWidth()==w&&v.getHeight()==h){v.diskReady=true;if(v.pageWarm&&!v.retainPage&&!v.visibleNow())v.image=null;v.invalidate();}});});}catch(RejectedExecutionException full){synchronized(DISK_LOCK){DISK_PENDING.remove(key);diskPendingBytes-=bytes;}}}
    private static File diskFile(Context context,String key){try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder();for(byte b:digest)name.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return new File(new File(context.getCacheDir(),"script-logos-8511"),name+".png");}catch(Exception e){return null;}}
    private static boolean writeDisk(File file,Bitmap bitmap){File dir=file.getParentFile(),tmp=null;try{if(!dir.isDirectory()&&!dir.mkdirs())return false;tmp=File.createTempFile("logo-",".tmp",dir);try(FileOutputStream out=new FileOutputStream(tmp)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))return false;}synchronized(DISK_LOCK){if(file.isFile())return true;if(!tmp.renameTo(file))return false;File[] files=dir.listFiles((d,n)->n.endsWith(".png"));if(files!=null){java.util.Arrays.sort(files,java.util.Comparator.comparingLong(File::lastModified));long used=0;for(File f:files)used+=f.length();for(File f:files)if(used>DISK_LIMIT&&!f.equals(file)){long n=f.length();if(f.delete())used-=n;}}}return true;}catch(IOException e){return false;}finally{if(tmp!=null)tmp.delete();}}
    static Bitmap renderExact(Context app,ScriptIdentity.LogoSpec spec,int width,int height,boolean light){
        if(width<=1||height<=1||(long)width*height>4L*1024*1024)return null;
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);b.setDensity(Bitmap.DENSITY_NONE);
        new ScriptIdentity.Renderer(app,spec).draw(new Canvas(b),width,height,light);return b;
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);destination.set(0,0,getWidth(),getHeight());
        if(image==null){checkVisibility();if(failed||diskReady){fallback(c);return;}placeholder(c,1);return;}
        float alpha=fadeStart==0||still||atomic&&!fallbackReturn?1:Math.max(0,Math.min(1,(SystemClock.uptimeMillis()-fadeStart)/170f));
        if(alpha<1){if(fallbackReturn)fallback(c,1-alpha);else placeholder(c,1-alpha);postInvalidateOnAnimation();}
        shimmer.drawBitmap(c,image,destination,Math.round(alpha*255));
    }
    private void placeholder(Canvas c,float alpha){
        paint.setShader(null);paint.setColor(skeletonColor);paint.setAlpha(Math.round(Color.alpha(skeletonColor)*alpha));c.drawRoundRect(destination,radius,radius,paint);
        if(!still&&alpha>0&&visibleNow()){float x=((SystemClock.uptimeMillis()%1300)/1300f)*(getWidth()*2)-getWidth();paint.setAlpha(Math.round(255*alpha));paint.setShader(new LinearGradient(x,0,x+Math.max(1,getWidth()*.65f),0,new int[]{0x00ffffff,0x2affffff,0x00ffffff},null,Shader.TileMode.CLAMP));c.drawRoundRect(destination,radius,radius,paint);paint.setShader(null);postInvalidateOnAnimation();}
        paint.setAlpha(255);
    }
    private void fallback(Canvas c){fallback(c,1);}
    private void fallback(Canvas c,float alpha){
        paint.setShader(null);paint.setColor(ScriptIdentity.logoInk(spec.name,false));paint.setAlpha(Math.round(255*alpha));paint.setTypeface(ScriptIdentity.typeface(getContext()));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(Math.max(9,Math.min(getHeight()*.34f,44*spec.density)));float available=Math.max(1,getWidth()-8*spec.density);float textW=paint.measureText(spec.name);if(textW>available)paint.setTextSize(paint.getTextSize()*available/textW);Paint.FontMetrics fm=paint.getFontMetrics();c.drawText(spec.name,getWidth()/2f,getHeight()/2f-(fm.ascent+fm.descent)/2,paint);paint.setAlpha(255);
    }
    static int queuedCount(){return WORK.getQueue().size();}
    static int cacheBytes(){return CACHE.size();}
    boolean hasRaster(){return image!=null||diskReady;}
}
