@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.view.View
import com.pocketgrimoire.nativegrimoire.R

/** Optional local, lock-screen-safe ongoing game affordance. No private roles or seats. */
object GameNotifier {
    const val RETURN="com.pocketgrimoire.nativegrimoire.RETURN_GAME"
    const val HOME="com.pocketgrimoire.nativegrimoire.OPEN_HOME"
    const val CHANNEL="active_grimoire"
    const val ID=85602
    @JvmStatic fun cancel(c:Context){c.getSystemService(NotificationManager::class.java)?.cancel(ID)}
    @JvmStatic fun permitted(c:Context)=Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
    @JvmStatic fun intent(c:Context,action:String,request:Int):PendingIntent{
        val intent=Intent(c,MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(c,request,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    @JvmStatic fun update(a:MainActivity,data:GrimoireData){
        if(data.players.isEmpty()||data.drawActive){cancel(a);return}
        if(!permitted(a))return
        val manager=a.getSystemService(NotificationManager::class.java)?:return
        if(!manager.areNotificationsEnabled())return
        val channel=NotificationChannel(CHANNEL,"Active Grimoire",NotificationManager.IMPORTANCE_LOW).apply{
            setShowBadge(false);enableVibration(false);lockscreenVisibility=Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
        val icon=R.drawable.nocturne_notification_imp;val accent=MainActivity.GOLD
        val enter=intent(a,RETURN,8561);val home=intent(a,HOME,8562)
        val publicVersion=Notification.Builder(a,CHANNEL).setSmallIcon(icon).setColor(accent)
            .setContentTitle("Nocturne").setContentText("Game in progress").setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(enter).setOngoing(true)
        val elapsed=GrimoireData.durationLabel(data.activeDurationMillis())
        val builder=Notification.Builder(a,CHANNEL).setSmallIcon(icon).setColor(accent)
            .setContentTitle("Game in progress").setContentText(if(elapsed.isEmpty())"Return to grimoire" else "Return to grimoire · $elapsed")
            .setContentIntent(enter).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion.build()).setShowWhen(false)
        // Public branding appears only in the private notification itself.
        try{
            val logo=ScriptIdentity.logo(a,data.scriptName)
            val size=128
            val exact=View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY)
            logo.measure(exact,exact);logo.layout(0,0,size,size)
            val bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(bitmap);val frame=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=MainActivity.PANEL}
            canvas.drawRoundRect(2f,2f,size-2f,size-2f,22f,22f,frame)
            frame.color=accent;frame.style=Paint.Style.STROKE;frame.strokeWidth=2f
            canvas.drawRoundRect(3f,3f,size-3f,size-3f,21f,21f,frame)
            canvas.save();canvas.translate(9f,9f);canvas.scale((size-18f)/size,(size-18f)/size);logo.draw(canvas);canvas.restore()
            builder.setLargeIcon(bitmap)
        }catch(_:RuntimeException){}
        builder.addAction(Notification.Action.Builder(null,"Return",enter).build())
        builder.addAction(Notification.Action.Builder(null,"Home",home).build())
        try{manager.notify(ID,builder.build())}catch(_:SecurityException){}
    }
}
