package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Bitmap;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import java.util.HashMap;
import java.util.WeakHashMap;

/** Shared physical token skin: exact private-use reference materials with normalized leaf placement.
 * Pin the small set of decoded textures to each live data model, so role-art cache churn does not
 * cause repeated texture decoding while dragging or rotating. Values never retain a data model.
 */
final class PhysicalTokenSkin {
 private PhysicalTokenSkin(){}
 // Original owner-approved purple plate remains byte-exact. Only the shared draw
 // operation grades its value and saturation, preserving every paper-fibre detail.
 private static final ColorMatrixColorFilter REMINDER_GRADE=reminderGrade();
 private static ColorMatrixColorFilter reminderGrade(){ColorMatrix cm=new ColorMatrix();cm.setSaturation(.68f);ColorMatrix gain=new ColorMatrix();gain.setScale(.78f,.78f,.78f,1f);cm.postConcat(gain);return new ColorMatrixColorFilter(cm);}

 private static final WeakHashMap<GrimoireData,HashMap<String,Bitmap>> SKINS=new WeakHashMap<>();
 private static synchronized Bitmap material(GrimoireData d,String name){HashMap<String,Bitmap> images=SKINS.get(d);if(images==null){images=new HashMap<>();SKINS.put(d,images);}if(images.containsKey(name))return images.get(name);Bitmap bmp=d.image("token/nocturne-"+name+".webp");images.put(name,bmp);return bmp;}
 static boolean paint(GrimoireData d,Canvas c,Paint p,String name,float x,float y,float r){Bitmap b=material(d,name);if(b==null)return false;p.setShader(null);p.setAlpha(255);ColorFilter old=p.getColorFilter();if("reminder".equals(name))p.setColorFilter(REMINDER_GRADE);c.drawBitmap(b,null,new RectF(x-r,y-r,x+r,y+r),p);p.setColorFilter(old);return true;}
 static boolean overlay(GrimoireData d,Canvas c,Paint p,String name,float x,float y,float r){Bitmap b=material(d,name);float[] a=placement(name);if(b==null||a==null)return false;float left=x-r,top=y-r,dia=2*r;p.setShader(null);p.setAlpha(255);c.drawBitmap(b,null,new RectF(left+dia*a[0],top+dia*a[1],left+dia*a[2],top+dia*a[3]),p);return true;}
 private static float[] placement(String name){switch(name){
case "top-1":return new float[]{234f/500f,0f/500f,265f/500f,85f/500f};
case "top-2":return new float[]{210f/500f,0f/500f,291f/500f,85f/500f};
case "top-3":return new float[]{185f/500f,0f/500f,314f/500f,84f/500f};
case "top-4":return new float[]{163f/500f,0f/500f,331f/500f,85f/500f};
case "top-5":return new float[]{143f/500f,0f/500f,351f/500f,84f/500f};
case "top-6":return new float[]{129f/500f,0f/500f,370f/500f,84f/500f};
case "first":return new float[]{0f/500f,210f/500f,97f/500f,300f/500f};
case "other":return new float[]{422f/500f,194f/500f,500f/500f,289f/500f};
case "setup":return new float[]{401f/500f,308f/500f,483f/500f,429f/500f};
default:return null;}}
}
