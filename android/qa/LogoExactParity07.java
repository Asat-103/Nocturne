package com.pocketgrimoire.v2.nativeapp;
import java.io.*;import java.security.*;import java.util.*;import java.lang.reflect.*;
/** Pure JVM: exact derived data bytes and end-to-end deterministic title plans. */
public final class LogoExactParity07 {
 static final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
 static final DataOutputStream out=new DataOutputStream(bytes);
 static void data(String clazz,String oldField,String newField)throws Exception{
  Class<?> c=Class.forName("com.pocketgrimoire.v2.nativeapp."+clazz);
  Field f;try{f=c.getDeclaredField(newField);}catch(NoSuchFieldException e){f=c.getDeclaredField(oldField);}
  f.setAccessible(true);Object rows=f.get(null);
  if(rows instanceof String[] strings){out.writeInt(strings.length);for(String s:strings){byte[] b=Base64.getDecoder().decode(s);out.writeInt(b.length);out.write(b);}}
  else if(rows instanceof byte[][] raw){out.writeInt(raw.length);for(byte[] b:raw){out.writeInt(b.length);out.write(b);}}
  else if(rows instanceof int[][] ints){out.writeInt(ints.length);for(int[] row:ints){out.writeInt(row.length);for(int x:row)out.writeInt(x);}}
  else throw new AssertionError(f);
 }
 static void rect(SkullLayout.Rect r)throws Exception{out.writeBoolean(r!=null);if(r!=null){out.writeFloat(r.x);out.writeFloat(r.y);out.writeFloat(r.w);out.writeFloat(r.h);}}
 static void layout(SkullLayout.Layout l)throws Exception{
  out.writeUTF(l.name);out.writeLong(l.seed);out.writeInt(l.skull);out.writeInt(l.side);out.writeInt(l.align);out.writeInt(l.lineCount);out.writeBoolean(l.mirrored);rect(l.art);rect(l.frame);out.writeFloat(l.size);out.writeFloat(l.decorationOverlap);out.writeDouble(l.score);
  out.writeInt(l.words.length);for(SkullLayout.Word w:l.words){out.writeUTF(w.text);out.writeFloat(w.x);out.writeFloat(w.y);out.writeFloat(w.w);out.writeFloat(w.h);out.writeFloat(w.size);}
 }
 public static void main(String[] a)throws Exception{
  data("SkullHorizontalGlyphs","DATA","ROWS");data("SkullArtProfiles","MASKS","ROWS");data("SkullGlyphProfiles","DATA","DATA");
  for(String f:List.of("TRIM","PROTECTED","DECOR","GLYPHS"))data("SkullLayoutData",f,f);
  System.out.println("profile bytes "+bytes.size()+" SHA "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())));
  bytes.reset();
  var titles=List.of("All Hands on Deck","A Little Bit of Magic","Trouble Brewing","Bad Moon Rising","Sects & Violets","Laissez un Faire","The Minotaur's Labyrinth","Nobody Fucking Move","I Am the Night","Poppyganda","Boozling","Cross-Examination","Catfishing","Extension Cord","Sea of Blood","The Ghost at Midnight","A Vow of Silence","Tour","Social Strings v2.2","Outed Evil","It’s a Wonderful Night","Éclipse de Minuit","The Witch's Hour","One");
  int cases=0;
  for(int i=0;i<titles.size();i++){
    String name=titles.get(i);
    for(float ratio:new float[]{.75f,1f,1.8f,3.5f}){
      layout(SkullLayout.responsivePlan(name,true,true,ratio,-1));cases++;
    }
    layout(SkullLayout.headerPlan(name,true,true,5.5f,-1));cases++;
    layout(SkullLayout.plan(name,false,true));cases++;
  }
  for(int i=0;i<3;i++){String name=titles.get(i+2);layout(SkullLayout.officialPlan(name,i));layout(SkullLayout.headerPlan(name,true,true,5f,i));cases+=2;}
  System.out.println(cases+" title layout fixtures SHA "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())));
 }
}
