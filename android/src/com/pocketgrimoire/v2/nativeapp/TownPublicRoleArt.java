package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import org.json.*;
import java.io.ByteArrayOutputStream;
import java.util.*;

/** Cache-only bridge for public artwork from a selected saved script. No remote fetch or private role is used. */
final class TownPublicRoleArt {
 private static final int MAX_EDGE=320,MAX_BYTES=512*1024,MAX_TOTAL=8*1024*1024;
 record Snapshot(Map<String,byte[]> images,int unavailable){}
 static Snapshot collect(Context app,JSONArray script,Set<String> official){Map<String,byte[]> out=new LinkedHashMap<>();int missing=0,total=0;if(script==null)return new Snapshot(out,0);
  for(int i=0;i<Math.min(script.length(),121);i++){JSONObject role=script.optJSONObject(i);if(role==null)continue;String id=role.optString("id");if("_meta".equals(id)||official.contains(id)||!id.matches("[A-Za-z0-9_:-]{1,120}"))continue;Object ref=role.opt("image");if(ref==null||ref==JSONObject.NULL)ref=role.opt("art");if(ref==null||ref==JSONObject.NULL||"".equals(ref)||ref instanceof JSONArray&&((JSONArray)ref).length()==0)continue;Bitmap bitmap=null,scaled=null;try{bitmap=HomebrewCatalog.durableArtBitmap(app,role);if(bitmap==null||bitmap.isRecycled())throw new IllegalStateException("Artwork not saved");float ratio=Math.min(1f,MAX_EDGE/(float)Math.max(bitmap.getWidth(),bitmap.getHeight()));scaled=ratio==1?bitmap:Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*ratio)),Math.max(1,Math.round(bitmap.getHeight()*ratio)),true);ByteArrayOutputStream bytes=new ByteArrayOutputStream();Bitmap.CompressFormat format=Build.VERSION.SDK_INT>=30?Bitmap.CompressFormat.WEBP_LOSSLESS:Bitmap.CompressFormat.WEBP;if(!scaled.compress(format,95,bytes)||bytes.size()<20||bytes.size()>MAX_BYTES||total+bytes.size()>MAX_TOTAL)throw new IllegalStateException("Artwork unavailable");byte[] encoded=bytes.toByteArray();out.put(id,encoded);total+=encoded.length;}catch(RuntimeException unavailable){missing++;}finally{if(scaled!=null&&scaled!=bitmap)scaled.recycle();if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}}
  return new Snapshot(Collections.unmodifiableMap(out),missing);
 }
}
