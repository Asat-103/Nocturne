package com.pocketgrimoire.v2.nativeapp;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.io.IOException;
import java.io.InputStream;

/** Runtime caches only. Bundled originals remain immutable; evicting a cache entry never
 * recycles artwork that a live View or Canvas could still be using. */
final class AssetBitmapCache {
 static final int ORIGINAL_LIMIT=24*1024*1024, DISPLAY_LIMIT=6*1024*1024;
 private final AssetManager assets;
 private final LruCache<String,Bitmap> originals=cache(ORIGINAL_LIMIT), display=cache(DISPLAY_LIMIT);
 private final LruCache<String,Boolean> unavailable=new LruCache<>(512);
 AssetBitmapCache(AssetManager assets){this.assets=assets;}
 private static LruCache<String,Bitmap> cache(int limit){return new LruCache<String,Bitmap>(limit){@Override protected int sizeOf(String key,Bitmap b){return b.getByteCount();}};}
 private Bitmap decode(String path){if(unavailable.get(path)!=null)return null;try(InputStream in=assets.open(path)){Bitmap b=BitmapFactory.decodeStream(in);if(b!=null)return b;}catch(IOException ignored){}unavailable.put(path,true);return null;}
 synchronized Bitmap original(String path){Bitmap b=originals.get(path);if(b==null){b=decode(path);if(b!=null)originals.put(path,b);}return b;}
 synchronized Bitmap display(String path,int target){
  if(target<=0)return original(path);
  String key=path+"|"+target;Bitmap ready=display.get(key);if(ready!=null)return ready;
  Bitmap source=originals.get(path);boolean owned=source==null;if(owned)source=decode(path);if(source==null)return null;
  Bitmap current=source;int max=Math.max(current.getWidth(),current.getHeight());
  // Same exact downsampling/pixel filtering pipeline previously used by MainActivity.image().
  while(max>target*2L){int w=Math.max(1,current.getWidth()/2),h=Math.max(1,current.getHeight()/2);Bitmap next=Bitmap.createScaledBitmap(current,w,h,true);if(next!=current&&current!=source)current.recycle();current=next;max=Math.max(w,h);}
  if(max>target){float f=target/(float)max;Bitmap next=Bitmap.createScaledBitmap(current,Math.max(1,Math.round(current.getWidth()*f)),Math.max(1,Math.round(current.getHeight()*f)),true);if(next!=current&&current!=source)current.recycle();current=next;}
  if(owned&&current!=source)source.recycle();
  display.put(key,current);return current;
 }
 // Package-private test diagnostics, no image or player data logged.
 synchronized int originalBytes(){return originals.size();}
 synchronized int displayBytes(){return display.size();}
}
