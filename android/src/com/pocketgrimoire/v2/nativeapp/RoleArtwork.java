package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import java.lang.ref.WeakReference;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** A public script definition is sufficient. No saved catalogue entry is required. */
final class RoleArtwork {
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static final Map<String,CompletableFuture<Bitmap>> pending=new HashMap<>();
 private static final WeakHashMap<ImageView,String> bindings=new WeakHashMap<>();
 private static final ExecutorService pool=Executors.newFixedThreadPool(4,r->{
  Thread t=new Thread(r,"Nocturne role art");t.setDaemon(true);return t;
 });
 static void watch(View view,GrimoireData data,GrimoireData.Role role){
  if(role!=null&&!data.official.containsKey(role.id))bind(view,data,role.raw);
 }
 static void bind(View view,GrimoireData data,JSONObject def){
  URI uri=HomebrewCatalog.firstTrustedArt(def);
  if(view instanceof ImageView image)bindings.remove(image);
  if(uri==null)return;
  String url=uri.toString();
  if(view instanceof ImageView image)bindings.put(image,url);
  Bitmap hit=HomebrewCatalog.cachedArt(data.context,def);
  if(hit!=null){display(view,url,hit);return;}
  WeakReference<View> target=new WeakReference<>(view);
  CompletableFuture<Bitmap> work=pending.get(url);
  if(work==null){
   HomebrewArtCache cache=HomebrewArtCache.get(data.context);
   work=CompletableFuture.supplyAsync(()->{
    try{
     if("menagerie.towerrangers.net".equals(uri.getHost())){
      new HomebrewCatalog(data).retainArtUri(uri).get();
      return HomebrewCatalog.cachedArt(data.context,def);
     }
     return cache.load(url,true);
    }catch(Exception unavailable){return null;}
   },pool);
   pending.put(url,work);
   work.whenComplete((bitmap,error)->main.post(()->pending.remove(url)));
  }
  work.thenAccept(bitmap->{if(bitmap!=null)main.post(()->{
   View v=target.get();if(v!=null)display(v,url,bitmap);
  });});
 }
 private static void display(View view,String url,Bitmap bitmap){
  if(view instanceof ImageView image){
   if(!url.equals(bindings.get(image)))return;
   image.setImageBitmap(bitmap);
  }else if(view instanceof HomebrewArtCache.Preview preview)preview.ready(bitmap,false);
  else view.invalidate();
 }
}
