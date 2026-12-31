package com.pocketgrimoire.v2.nativeapp;
import org.junit.runner.*;
import org.junit.runner.manipulation.*;
import org.junit.internal.TextListener;
public final class CharacterPanelUnifiedRunner {
 public static void main(String[] args){
  Request request=Request.aClass(CharacterPanelUnifiedSpec.class).filterWith(new Filter(){
   public boolean shouldRun(Description d){if(d.isSuite()){for(Description c:d.getChildren())if(shouldRun(c))return true;return false;}return d.getMethodName().equals("glossaryAndScriptUseSameSheet")||d.getMethodName().equals("resizeAndNestedParent");}
   public String describe(){return "Unified actual script/glossary native sheet and fit";}
  });
  JUnitCore j=new JUnitCore();j.addListener(new TextListener(System.out));System.exit(j.run(request).wasSuccessful()?0:1);
 }
}
