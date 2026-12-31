package com.pocketgrimoire.v2.nativeapp;
import org.junit.runner.*;
import org.junit.runner.manipulation.*;
import org.junit.internal.TextListener;
import java.util.Set;
public class AlmanacCompactRunner {
 public static void main(String[] args){
  Request request=Request.aClass(AlmanacCompactSpec.class).filterWith(new Filter(){
   public boolean shouldRun(Description d){if(d.isSuite()){for(Description c:d.getChildren())if(shouldRun(c))return true;return false;}
    if(Boolean.getBoolean("probe.tableOnly"))return d.getMethodName().equals("phoneDarkCollapsed");return Set.of("phoneDarkCollapsed","shortLightCollapsed","tabletCollapsed","duplicateFactsAndSourcePreserved").contains(d.getMethodName());
   }
   public String describe(){return "Collapsed almanac, sticky header, source dedup";}
  });
  JUnitCore j=new JUnitCore();j.addListener(new TextListener(System.out));System.exit(j.run(request).wasSuccessful()?0:1);
 }
}
