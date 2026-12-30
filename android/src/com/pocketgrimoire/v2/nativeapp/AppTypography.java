package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import android.graphics.Typeface;
import java.util.HashMap;
final class AppTypography {
 private AppTypography(){}
 static String normalizeFont(String name){return "Goudy".equals(name)?"Literata":name;}
 private static final HashMap<String,Typeface> CACHE=new HashMap<>();
 private static synchronized Typeface asset(Context c,String file,Typeface fallback){
   Typeface cached=CACHE.get(file);if(cached!=null)return cached;
   try{cached=Typeface.createFromAsset(c.getAssets(),"fonts/"+file+".ttf");}
   catch(Exception ex){cached=fallback;}
   CACHE.put(file,cached);return cached;
 }
 static Typeface secondary(Context c,String name){
   if("Vinque".equals(name))return asset(c,"Vinque",Typeface.SERIF);
   if("Literata".equals(normalizeFont(name)))return asset(c,"Literata-Regular",Typeface.SERIF);
   return asset(c,"Metamorphous",Typeface.SERIF);
 }
 static Typeface body(Context c,String name){
   if("Atkinson Hyperlegible".equals(name))return asset(c,"AtkinsonHyperlegible-Regular",Typeface.DEFAULT);
   if("Eczar".equals(name))return asset(c,"Eczar-Regular",Typeface.SERIF);
   if("Lora".equals(name))return asset(c,"Lora-Regular",Typeface.SERIF);
   if("Classic serif".equals(name))return Typeface.SERIF;
   if("Literata".equals(normalizeFont(name)))return asset(c,"Literata-Regular",Typeface.SERIF);
   return Typeface.DEFAULT;
 }
 static Typeface token(Context c){return asset(c,"Literata-Regular",Typeface.SERIF);}
 static Typeface italic(Context c){return asset(c,"Literata-Italic",Typeface.create(Typeface.SERIF,Typeface.ITALIC));}
 static Typeface bold(Context c,String name){
   if("Literata".equals(normalizeFont(name)))return asset(c,"Literata-Bold",Typeface.create(Typeface.SERIF,Typeface.BOLD));
   if("Atkinson Hyperlegible".equals(name))return asset(c,"AtkinsonHyperlegible-Bold",Typeface.DEFAULT_BOLD);
   if("Eczar".equals(name))return asset(c,"Eczar-Bold",Typeface.create(Typeface.SERIF,Typeface.BOLD));
   if("Lora".equals(name))return asset(c,"Lora-Bold",Typeface.create(Typeface.SERIF,Typeface.BOLD));
   return Typeface.create(body(c,name),Typeface.BOLD);
 }
}
