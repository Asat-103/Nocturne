package com.pocketgrimoire.v2.nativeapp;
import org.junit.runner.*;
import org.junit.runner.manipulation.*;
import org.junit.internal.TextListener;
public class AlmanacLeadCompactRunner {
 public static void main(String[] args){
  Request request=Request.aClass(AlmanacLeadCompactSpec.class).filterWith(new Filter(){
   public boolean shouldRun(Description d){if(d.isSuite()){for(Description c:d.getChildren())if(shouldRun(c))return true;return false;}
    return d.getMethodName().equals("phoneLead")||d.getMethodName().equals("shortLead");}
   public String describe(){return "Compact lead normal and short phone";}
  });
  JUnitCore j=new JUnitCore();j.addListener(new TextListener(System.out));System.exit(j.run(request).wasSuccessful()?0:1);
 }
}
