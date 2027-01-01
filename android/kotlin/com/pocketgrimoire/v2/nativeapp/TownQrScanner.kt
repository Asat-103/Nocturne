package com.pocketgrimoire.v2.nativeapp

import android.Manifest
import android.app.Dialog
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.Camera
import android.os.*
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.nocturne.towns.transport.SimplexTransport
import java.util.EnumMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer
import java.util.function.Function

/** Ephemeral native Town invitation scanner. Preview and QR payload are never saved,
 * uploaded or logged. Camera operations remain on a dedicated Looper. */
@Suppress("DEPRECATION")
internal class TownQrScanner(private val host:MainActivity,private val onInvite:Consumer<String>?,
                    private val validator:Function<String,String?>,private val nearby:Boolean){
    constructor(host:MainActivity,onInvite:Consumer<String>?):this(host,onInvite,Function{canonicalInvite(it)},false)
    private val ui=Handler(Looper.getMainLooper())
    private val closed=AtomicBoolean()
    private val matched=AtomicBoolean()
    private var dialog:Dialog?=null
    private lateinit var preview:TextureView
    private lateinit var overlay:ScannerOverlay
    private lateinit var status:TextView
    private lateinit var torch:TextView
    private var cameraThread:HandlerThread?=null
    private var worker:Handler?=null
    private var camera:Camera?=null
    private var bufferWidth=0
    private var bufferHeight=0
    private var displayAngle=0
    @Volatile private var lastDecode=0L
    @Volatile private var lastRejected=0L
    private var torchOn=false
    private var hasTorch=false
    @Volatile private var starting=false
    private fun dp(n:Float)=host.dp(n)
    private fun dp(n:Int)=host.dp(n.toFloat())

    fun show(){
        if(Looper.myLooper()!=Looper.getMainLooper()){ui.post(::show);return}
        if(closed.get()||dialog!=null)return
        if(host.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            host.toast(if(nearby)"Allow camera access to scan the game QR code, or ask the Storyteller to deal your token." else "Allow camera access to scan an invitation, or paste the invitation link.")
            close();return
        }
        val thread=HandlerThread("NocturneTownQr").apply{start()}
        cameraThread=thread;worker=Handler(thread.looper)
        val opened=Dialog(host,android.R.style.Theme_Material_NoActionBar)
        dialog=opened;opened.requestWindowFeature(Window.FEATURE_NO_TITLE);opened.setCancelable(true)
        val shell=LinearLayout(host).apply{orientation=LinearLayout.VERTICAL;background=host.bg(INK,0,0f);setPadding(dp(12),dp(10),dp(12),dp(12))}
        val bar=LinearLayout(host).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val head=host.title(if(nearby)"Scan nearby game" else "Scan invitation",22f).apply{setTextColor(GOLD);gravity=Gravity.CENTER_VERTICAL}
        bar.addView(head,LinearLayout.LayoutParams(0,dp(52),1f))
        val cancel=host.vectorButton("x","Close scanner",Runnable(::close)).apply{
            background=host.bg(0xff282131.toInt(),0xff514439.toInt(),9f);IconGlyph.apply(this,"x",PAPER,22,false)
        }
        bar.addView(cancel,LinearLayout.LayoutParams(dp(48),dp(48)))
        shell.addView(bar,LinearLayout.LayoutParams(-1,dp(56)))
        val stage=FrameLayout(host).apply{setBackgroundColor(Color.BLACK);clipChildren=true;clipToPadding=true}
        preview=TextureView(host).apply{contentDescription="Live camera preview";importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        stage.addView(preview,FrameLayout.LayoutParams(-1,-1))
        overlay=ScannerOverlay();stage.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        shell.addView(stage,LinearLayout.LayoutParams(-1,0,1f).apply{setMargins(0,dp(5),0,dp(8))})
        val footer=LinearLayout(host).apply{
            orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(12),dp(9),dp(12),dp(7))
            background=host.bg(0xff201928.toInt(),0xff554431.toInt(),13f)
        }
        status=host.text("Opening camera…",16f,PAPER,false).apply{gravity=Gravity.CENTER;accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE}
        footer.addView(status,LinearLayout.LayoutParams(-1,-2))
        val hint=host.text(if(nearby)"Centre the Storyteller's game QR code in the frame." else "Centre the invitation QR code in the frame.",12f,MUTED,false).apply{gravity=Gravity.CENTER}
        footer.addView(hint,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(5)})
        torch=host.pill("Light",false,Runnable(::toggleTorch)).apply{
            setTextColor(PAPER);background=host.bg(0xff332737.toInt(),0xff69513a.toInt(),8f)
            contentDescription="Turn camera light on";visibility=View.GONE
        }
        footer.addView(torch,LinearLayout.LayoutParams(dp(120),dp(44)).apply{topMargin=dp(7)})
        shell.addView(footer,LinearLayout.LayoutParams(-1,-2))
        preview.surfaceTextureListener=object:TextureView.SurfaceTextureListener{
            override fun onSurfaceTextureAvailable(surface:SurfaceTexture,width:Int,height:Int){open(surface,width,height)}
            override fun onSurfaceTextureSizeChanged(surface:SurfaceTexture,width:Int,height:Int){adjustPreview(width,height)}
            override fun onSurfaceTextureDestroyed(surface:SurfaceTexture):Boolean{close();return true}
            override fun onSurfaceTextureUpdated(surface:SurfaceTexture){}
        }
        opened.setContentView(shell);opened.setOnDismissListener{close()};opened.show()
        opened.window?.let{window->
            host.registerBack(window,{shell},{false},::close)
            window.setLayout(-1,-1);window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);host.applyWindowPrivacy(window)
            window.statusBarColor=INK;window.navigationBarColor=INK
        }
        if(preview.isAvailable)open(preview.surfaceTexture,preview.width,preview.height)
    }

    private fun screenDegrees()=when(host.windowManager.defaultDisplay.rotation){
        Surface.ROTATION_90->90;Surface.ROTATION_180->180;Surface.ROTATION_270->270;else->0
    }
    private fun open(texture:SurfaceTexture?,viewWidth:Int,viewHeight:Int){
        val handler=worker?:return
        if(closed.get()||starting||texture==null)return
        starting=true
        val degrees=screenDegrees()
        handler.post{
            try{
                if(closed.get())return@post
                val count=Camera.getNumberOfCameras()
                var chosen=-1;val info=Camera.CameraInfo()
                for(i in 0 until count){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){chosen=i;break}}
                if(chosen<0&&count>0)chosen=0
                if(chosen<0){fail(if(nearby)"No camera available. Ask the Storyteller for your token." else "No camera found. Paste the invitation instead.");return@post}
                Camera.getCameraInfo(chosen,info)
                val angle=if(info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT)(360-(info.orientation+degrees)%360)%360 else (info.orientation-degrees+360)%360
                val opened=Camera.open(chosen)
                if(closed.get()){opened.release();return@post}
                camera=opened
                val params=opened.parameters
                chooseSize(params.supportedPreviewSizes,viewWidth,viewHeight,angle)?.let{params.setPreviewSize(it.width,it.height)}
                val formats=params.supportedPreviewFormats
                if(formats!=null&&ImageFormat.NV21 !in formats){
                    fail(if(nearby)"This camera can't scan QR codes. Ask the Storyteller for your token." else "This camera can't scan QR codes. Paste the invitation link instead.");return@post
                }
                params.previewFormat=ImageFormat.NV21
                val focus=params.supportedFocusModes
                if(focus!=null&&Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE in focus)params.focusMode=Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                else if(focus!=null&&Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO in focus)params.focusMode=Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
                val flash=params.supportedFlashModes;hasTorch=flash!=null&&Camera.Parameters.FLASH_MODE_TORCH in flash
                opened.parameters=params;val actual=opened.parameters.previewSize
                bufferWidth=actual.width;bufferHeight=actual.height;displayAngle=angle
                opened.setDisplayOrientation(angle);texture.setDefaultBufferSize(bufferWidth,bufferHeight);opened.setPreviewTexture(texture)
                val bytes=bufferWidth*bufferHeight*ImageFormat.getBitsPerPixel(ImageFormat.NV21)/8
                opened.addCallbackBuffer(ByteArray(bytes));opened.addCallbackBuffer(ByteArray(bytes))
                opened.setPreviewCallbackWithBuffer{frame,source->onFrame(frame,source)}
                opened.setErrorCallback{_,_->if(!closed.get()&&!matched.get())fail(cameraUnavailable())}
                opened.startPreview()
                ui.post{
                    if(closed.get())return@post
                    adjustPreview(preview.width,preview.height)
                    status.text=if(nearby)"Looking for a nearby game" else "Looking for a Town invitation"
                    torch.visibility=if(hasTorch)View.VISIBLE else View.GONE
                    overlay.scanning=true;overlay.invalidate()
                }
            }catch(_:Exception){fail(cameraUnavailable())}
        }
    }
    private fun cameraUnavailable()=if(nearby)"Camera unavailable. Ask the Storyteller for your token." else "Camera unavailable. Paste the invitation link instead."
    private fun adjustPreview(width:Int,height:Int){
        if(!::preview.isInitialized||width<=0||height<=0||bufferWidth<=0||bufferHeight<=0)return
        val ratio=if(displayAngle%180==0)bufferWidth/bufferHeight.toFloat()else bufferHeight/bufferWidth.toFloat()
        val viewRatio=width/height.toFloat()
        val transform=Matrix()
        if(ratio>viewRatio)transform.setScale(ratio/viewRatio,1f,width/2f,height/2f)else transform.setScale(1f,viewRatio/ratio,width/2f,height/2f)
        preview.setTransform(transform)
    }
    private fun onFrame(frame:ByteArray?,source:Camera?){
        try{
            if(closed.get()||matched.get()||frame==null)return
            val now=SystemClock.elapsedRealtime();if(now-lastDecode<115)return;lastDecode=now
            val side=(minOf(bufferWidth,bufferHeight)*.92f).toInt()
            if(side<21||bufferWidth.toLong()*bufferHeight>frame.size)return
            val raw=decodeQrRegion(frame,bufferWidth,bufferHeight,(bufferWidth-side)/2,(bufferHeight-side)/2,side,side)
            if(raw.isEmpty())return
            val invite=try{validator.apply(raw).orEmpty()}catch(_:RuntimeException){""}
            if(invite.isEmpty()){
                if(now-lastRejected>2200){lastRejected=now;ui.post{if(!closed.get()&&!matched.get())status.text=if(nearby)"Not a Nocturne nearby game QR" else "Not a Nocturne Town invitation"}}
                return
            }
            if(!matched.compareAndSet(false,true))return
            ui.post{
                if(closed.get())return@post
                status.text=if(nearby)"Nearby game recognized" else "Invitation recognized"
                overlay.locked=true;overlay.lockedAt=SystemClock.elapsedRealtime();overlay.invalidate()
                if(host.data?.haptics==true)host.haptic()
                val finish=Runnable{if(!closed.get()){close();onInvite?.accept(invite)}}
                if(host.data?.reduceMotion==true)finish.run()else ui.postDelayed(finish,160)
            }
        }finally{
            if(!closed.get()&&source!=null&&source===camera&&frame!=null)try{source.addCallbackBuffer(frame)}catch(_:RuntimeException){}
        }
    }
    private fun toggleTorch(){
        val h=worker?:return
        if(closed.get()||!hasTorch)return
        h.post{
            if(closed.get())return@post
            val current=camera?:return@post
            try{
                val p=current.parameters;val next=!torchOn
                p.flashMode=if(next)Camera.Parameters.FLASH_MODE_TORCH else Camera.Parameters.FLASH_MODE_OFF
                current.parameters=p;torchOn=next
                ui.post{if(!closed.get()){torch.text=if(next)"Light off" else "Light";torch.contentDescription=if(next)"Turn camera light off" else "Turn camera light on"}}
            }catch(_:RuntimeException){ui.post{if(!closed.get())torch.visibility=View.GONE}}
        }
    }
    private fun fail(message:String){
        releaseCamera();ui.post{
            if(closed.get())return@post
            status.text=message;torch.visibility=View.GONE;overlay.scanning=false;overlay.invalidate()
        }
    }
    private fun releaseCamera(){
        val old=camera;camera=null;torchOn=false
        if(old!=null){
            try{old.setPreviewCallbackWithBuffer(null)}catch(_:RuntimeException){}
            try{old.stopPreview()}catch(_:RuntimeException){}
            try{old.release()}catch(_:RuntimeException){}
        }
    }
    fun close(){
        if(Looper.myLooper()!=Looper.getMainLooper()){ui.post(::close);return}
        if(!closed.compareAndSet(false,true))return
        if(::overlay.isInitialized){overlay.scanning=false;overlay.invalidate()}
        val current=dialog;dialog=null
        if(current?.isShowing==true)current.dismiss()
        val h=worker;val t=cameraThread;worker=null;cameraThread=null
        if(h!=null)h.post{releaseCamera();t?.quitSafely()}else t?.quitSafely()
    }

    private inner class ScannerOverlay:View(host){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        var scanning=false;var locked=false;var lockedAt=0L
        init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        override fun onDraw(c:Canvas){
            val w=width.toFloat();val h=height.toFloat();val s=minOf(w,h)*.76f
            val l=(w-s)/2;val t=(h-s)/2;val r=l+s;val b=t+s
            p.style=Paint.Style.FILL;p.shader=null;p.color=0x9b100d15.toInt()
            c.drawRect(0f,0f,w,t,p);c.drawRect(0f,b,w,h,p);c.drawRect(0f,t,l,b,p);c.drawRect(r,t,w,b,p)
            p.color=if(locked)0xff9bdbb0.toInt()else GOLD;p.style=Paint.Style.STROKE;p.strokeWidth=dp(2.5f).toFloat();p.strokeCap=Paint.Cap.ROUND
            val a=maxOf(dp(18).toFloat(),s*.16f)
            c.drawLine(l,t,l+a,t,p);c.drawLine(l,t,l,t+a,p);c.drawLine(r-a,t,r,t,p);c.drawLine(r,t,r,t+a,p)
            c.drawLine(l,b-a,l,b,p);c.drawLine(l,b,l+a,b,p);c.drawLine(r-a,b,r,b,p);c.drawLine(r,b-a,r,b,p)
            val reduce=host.data?.reduceMotion==true
            if(scanning&&!locked&&!reduce){
                val cycle=(SystemClock.elapsedRealtime()%1850)/1850f;val y=t+s*(.08f+.84f*cycle)
                p.style=Paint.Style.FILL
                p.shader=LinearGradient(l,y,r,y,intArrayOf(0x00e5c17b,0xbbe5c17b.toInt(),0x00e5c17b),null,Shader.TileMode.CLAMP)
                val thick=maxOf(2,dp(2)).toFloat()
                c.drawRect(l+4,y-thick/2,r-4,y+thick/2,p);p.shader=null;postInvalidateOnAnimation()
            }
            if(locked){
                val progress=if(reduce)1f else minOf(1f,(SystemClock.elapsedRealtime()-lockedAt)/150f)
                p.style=Paint.Style.FILL;p.color=((54*(1-progress)).toInt() shl 24) or 0x9bdbb0
                c.drawRoundRect(RectF(l,t,r,b),dp(7).toFloat(),dp(7).toFloat(),p);if(progress<1)postInvalidateOnAnimation()
            }
            p.style=Paint.Style.FILL;p.shader=null
        }
    }

    companion object{
        private val INK=0xff140f1b.toInt();private val PAPER=0xfff5e7cf.toInt();private val GOLD=0xffe5c17b.toInt();private val MUTED=0xffc7b9a5.toInt()
        /** Only a complete, owned invitation; never a generic or partial QR payload. */
        @JvmStatic fun canonicalInvite(raw:String?):String{
            if(raw==null||raw.length>16384)return ""
            val candidate=raw.trim{it<=' '}
            if(!candidate.startsWith("nocturne-town:")&&!candidate.startsWith("nocturne://join?"))return ""
            if(candidate.any{Character.isWhitespace(it)||Character.isISOControl(it)})return ""
            val rawLink=if(candidate.startsWith("nocturne-town:"))candidate.substring(14)else try{
                val wrapper=android.net.Uri.parse(candidate)
                if(wrapper.scheme!="nocturne"||wrapper.host!="join"||wrapper.fragment!=null||wrapper.queryParameterNames.size!=1||wrapper.getQueryParameters("invite").size!=1)return ""
                val link=wrapper.getQueryParameter("invite")
                if(link?.startsWith("nocturne-town:")==true)link.substring(14)else link
            }catch(_:RuntimeException){return ""}
            if(rawLink.isNullOrEmpty())return ""
            try{
                val uri=java.net.URI(rawLink);val path=uri.path;val fragment=uri.rawFragment
                if(path==null||fragment.isNullOrEmpty()||!(path.endsWith("/invitation")||path.endsWith("/invitation/")||path.endsWith("/i")||path.endsWith("/i/")))return ""
            }catch(_:java.net.URISyntaxException){return ""}
            val wrapped="nocturne-town:"+rawLink
            val canonical=SimplexTransport.extractInvite(wrapped)
            return if(wrapped==canonical)canonical else ""
        }
        @JvmStatic fun decodeQrLuma(luma:ByteArray?,width:Int,height:Int):String{
            if(luma==null||width<21||height<21||width.toLong()*height>luma.size||width.toLong()*height>4_000_000L)return ""
            return decodeQrRegion(luma,width,height,0,0,width,height)
        }
        private fun decodeQrRegion(luma:ByteArray,width:Int,height:Int,left:Int,top:Int,regionWidth:Int,regionHeight:Int):String{
            try{
                val source=PlanarYUVLuminanceSource(luma,width,height,left,top,regionWidth,regionHeight,false)
                val hints=EnumMap<DecodeHintType,Any>(DecodeHintType::class.java).apply{
                    put(DecodeHintType.TRY_HARDER,true);put(DecodeHintType.CHARACTER_SET,"UTF-8")
                }
                val reader=QRCodeReader()
                for(mode in 0..3){
                    if(mode==2)hints[DecodeHintType.PURE_BARCODE]=true
                    try{return reader.decode(BinaryBitmap(HybridBinarizer(if((mode and 1)==0)source else source.invert())),hints).text}
                    catch(_:ReaderException){}finally{reader.reset()}
                }
                return ""
            }catch(_:RuntimeException){return ""}
        }
        private fun chooseSize(sizes:List<Camera.Size>?,viewW:Int,viewH:Int,angle:Int):Camera.Size?{
            if(sizes.isNullOrEmpty())return null
            var best:Camera.Size?=null;var score=Double.MAX_VALUE
            val target=maxOf(1,viewW)/maxOf(1,viewH).toDouble()
            for(size in sizes){
                val area=size.width.toLong()*size.height
                if(area<=0||area>4_000_000)continue
                val ratio=if(angle%180==0)size.width/size.height.toDouble() else size.height/size.width.toDouble()
                val aspectPenalty=Math.abs(Math.log(ratio/target));val pixels=Math.abs(Math.log(area/614400.0))
                val s=aspectPenalty*.55+pixels+(if(area>1_200_000)1.4 else 0.0)+(if(area<230400)1 else 0)
                if(s<score){score=s;best=size}
            }
            return best
        }
    }
}
