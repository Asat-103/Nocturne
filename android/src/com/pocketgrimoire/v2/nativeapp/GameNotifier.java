package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;

/** Optional local, lock-screen-safe ongoing game affordance. Never contains roles, seats, notes or invite data. */
final class GameNotifier {
    static final String RETURN="com.pocketgrimoire.nativegrimoire.RETURN_GAME", HOME="com.pocketgrimoire.nativegrimoire.OPEN_HOME";
    static final String CHANNEL="active_grimoire";
    static final int ID=85602;
    private GameNotifier(){}
    static void cancel(Context c){NotificationManager n=c.getSystemService(NotificationManager.class);if(n!=null)n.cancel(ID);}
    static boolean permitted(Context c){return Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    static PendingIntent intent(Context c,String action,int request){Intent i=new Intent(c,MainActivity.class).setAction(action).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);return PendingIntent.getActivity(c,request,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void update(MainActivity a,GrimoireData data){
        if(data.players.isEmpty()||data.drawActive){cancel(a);return;}
        if(!permitted(a))return;
        NotificationManager n=a.getSystemService(NotificationManager.class);if(n==null||!n.areNotificationsEnabled())return;
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Active Grimoire",NotificationManager.IMPORTANCE_LOW);channel.setShowBadge(false);channel.enableVibration(false);channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);n.createNotificationChannel(channel);
        int icon=com.pocketgrimoire.nativegrimoire.R.drawable.nocturne_notification_imp;int accent=MainActivity.GOLD;
        PendingIntent enter=intent(a,RETURN,8561),home=intent(a,HOME,8562);
        Notification.Builder publicVersion=new Notification.Builder(a,CHANNEL).setSmallIcon(icon).setColor(accent).setContentTitle("Nocturne").setContentText("Game in progress").setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(enter).setOngoing(true);
        String elapsed=GrimoireData.durationLabel(data.activeDurationMillis());
        Notification.Builder builder=new Notification.Builder(a,CHANNEL).setSmallIcon(icon).setColor(accent).setContentTitle("Game in progress").setContentText(elapsed.isEmpty()?"Return to grimoire":"Return to grimoire · "+elapsed).setContentIntent(enter).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion.build()).setShowWhen(false);
        // Public script branding in private notification visibility, rendered at its own real target size.
        try{android.view.View logo=ScriptIdentity.logo(a,data.scriptName);int size=128;int exact=android.view.View.MeasureSpec.makeMeasureSpec(size,android.view.View.MeasureSpec.EXACTLY);logo.measure(exact,exact);logo.layout(0,0,size,size);Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);android.graphics.Canvas canvas=new android.graphics.Canvas(b);android.graphics.Paint frame=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);frame.setColor(MainActivity.PANEL);canvas.drawRoundRect(2,2,size-2,size-2,22,22,frame);frame.setColor(accent);frame.setStyle(android.graphics.Paint.Style.STROKE);frame.setStrokeWidth(2f);canvas.drawRoundRect(3,3,size-3,size-3,21,21,frame);canvas.save();canvas.translate(9,9);canvas.scale((size-18f)/size,(size-18f)/size);logo.draw(canvas);canvas.restore();builder.setLargeIcon(b);}catch(RuntimeException ignored){}
        builder.addAction(new Notification.Action.Builder(null,"Return",enter).build());builder.addAction(new Notification.Action.Builder(null,"Home",home).build());
        try{n.notify(ID,builder.build());}catch(SecurityException ignored){}
    }
}
