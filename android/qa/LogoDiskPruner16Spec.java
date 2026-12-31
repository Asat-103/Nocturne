package com.pocketgrimoire.v2.nativeapp;

import org.junit.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class LogoDiskPruner16Spec {
 @Test public void concurrentTouchesCannotInvalidateComparatorOrEvictCurrentFile() throws Exception {
  File dir=Files.createTempDirectory("nocturne-logo-cache").toFile();
  File keep=new File(dir,"keep.png");
  Files.write(keep.toPath(),new byte[64]);
  List<File> files=new ArrayList<>();
  File other=new File(dir,"ignore.tmp");Files.write(other.toPath(),new byte[64]);
  for(int i=0;i<96;i++){
   File file=new File(dir,"logo-"+i+".png");Files.write(file.toPath(),new byte[128]);files.add(file);
  }
  AtomicBoolean run=new AtomicBoolean(true);
  Thread touching=new Thread(()->{
   Random random=new Random(17L);
   while(run.get()){
     File file=files.get(random.nextInt(files.size()));
     file.setLastModified(1+random.nextInt(100000));
   }
  });
  touching.start();
  try{
   for(int i=0;i<35;i++)LogoDiskPruner.prune(dir,keep,2048L);
   Assert.assertTrue(keep.isFile());Assert.assertTrue(other.isFile());
   long total=0;for(File file:dir.listFiles())if(file.getName().endsWith(".png"))total+=file.length();
   Assert.assertTrue(total<=2048);
  }finally{run.set(false);touching.join(2000);for(File file:dir.listFiles())file.delete();dir.delete();}
 }
}
