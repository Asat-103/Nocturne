package com.pocketgrimoire.v2.nativeapp;
import org.junit.runner.*;
import org.junit.runner.manipulation.*;
import org.junit.internal.TextListener;
public final class NativeArticleParityRunner {
 public static void main(String[] args) {
  boolean candidate=Boolean.getBoolean("probe.kotlin");
  Class<?>[] suite=candidate?new Class[]{AlmanacVisualSpec.class,WikiReaderKotlinParitySpec.class,HomebrewArticleKotlinParitySpec.class,OfflineReferencesSpec.class}:new Class[]{AlmanacVisualSpec.class,WikiReaderKotlinParitySpec.class,HomebrewArticleKotlinParitySpec.class};
  Request request=Request.classes(suite).filterWith(new Filter(){
   public boolean shouldRun(Description d){
    if(d.isSuite()){for(Description c:d.getChildren())if(shouldRun(c))return true;return false;}
    String type=d.getClassName(),name=d.getMethodName();
    if(type.endsWith("WikiReaderKotlinParitySpec"))return name.startsWith("nativeArticle");
    if(type.endsWith("HomebrewArticleKotlinParitySpec"))return name.startsWith("homebrewArticleAndComments");
    return true;
   }
   public String describe(){return "Four almanac layout cases, actual Wiki and Homebrew article cases, candidate offline cases";}
  });
  JUnitCore core=new JUnitCore();core.addListener(new TextListener(System.out));Result r=core.run(request);
  System.exit(r.wasSuccessful()?0:1);
 }
}
