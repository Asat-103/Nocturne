package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.util.Log;
import androidx.core.util.Consumer;
import androidx.window.java.layout.WindowInfoTrackerCallbackAdapter;
import androidx.window.layout.DisplayFeature;
import androidx.window.layout.FoldingFeature;
import androidx.window.layout.WindowInfoTracker;
import androidx.window.layout.WindowLayoutInfo;

/** Actual Jetpack WindowManager feature callback, no sensor/size inference.
 * Vendor extension absence yields an ordinary continuous window. */
final class AdaptiveHingeTracker {
 private final MainActivity host;
 private WindowInfoTrackerCallbackAdapter tracker;
 private boolean registered;
 final Consumer<WindowLayoutInfo> consumer=this::changed;
 AdaptiveHingeTracker(MainActivity host){this.host=host;}
 void start(){if(registered)return;try{tracker=new WindowInfoTrackerCallbackAdapter(WindowInfoTracker.getOrCreate(host));tracker.addWindowLayoutInfoListener(host,command->host.runOnUiThread(command),consumer);registered=true;}catch(RuntimeException|LinkageError failure){tracker=null;registered=false;Log.w("NocturneWindow","WindowManager feature service unavailable",failure);host.receiveWindowHinge(null);}}
 void stop(){if(tracker!=null&&registered)try{tracker.removeWindowLayoutInfoListener(consumer);}catch(RuntimeException|LinkageError ignored){}registered=false;tracker=null;}
 boolean registered(){return registered;}
 private void changed(WindowLayoutInfo info){Rect separating=null;long extent=-1;for(DisplayFeature feature:info.getDisplayFeatures())if(feature instanceof FoldingFeature){FoldingFeature fold=(FoldingFeature)feature;if(!fold.isSeparating()&&fold.getOcclusionType()!=FoldingFeature.OcclusionType.FULL)continue;Rect bounds=new Rect(fold.getBounds());long length=Math.max(bounds.width(),bounds.height());if(length>extent){extent=length;separating=bounds;}}host.receiveWindowHinge(separating);}
}
