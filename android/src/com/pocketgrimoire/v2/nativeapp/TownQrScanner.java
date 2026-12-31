package com.pocketgrimoire.v2.nativeapp;

import android.Manifest;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.nocturne.towns.transport.SimplexTransport;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Ephemeral, in-app Town invitation QR reader. Uses the Android camera compatibility
 * interface (supported on API26+), a native TextureView and ZXing core only. Camera work
 * runs on a dedicated Looper; the app never saves, uploads or logs a preview or QR payload.
 * Permission request and Activity stop handling belong to the integration.
 */
@SuppressWarnings("deprecation")
final class TownQrScanner {
    private static final int INK=0xff140f1b, PAPER=0xfff5e7cf, GOLD=0xffe5c17b, MUTED=0xffc7b9a5;
    private final MainActivity host;
    private final Consumer<String> onInvite;
    private final java.util.function.Function<String,String> validator;private final boolean nearby;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final AtomicBoolean closed=new AtomicBoolean(), matched=new AtomicBoolean();
    private Dialog dialog;
    private TextureView preview;
    private ScannerOverlay overlay;
    private TextView status,torch;
    private HandlerThread cameraThread;
    private Handler worker;
    private Camera camera;
    private int bufferWidth,bufferHeight,displayAngle;
    private volatile long lastDecode, lastRejected;
    private boolean torchOn, hasTorch;
    private volatile boolean starting;

    TownQrScanner(MainActivity h,Consumer<String> onInvite){this(h,onInvite,TownQrScanner::canonicalInvite,false);}
    TownQrScanner(MainActivity h,Consumer<String> onInvite,java.util.function.Function<String,String> validator,boolean nearby){this.host=h;this.onInvite=onInvite;this.validator=validator;this.nearby=nearby;}

    /** No text fragments or arbitrary SimpleX QR codes may enter scanner join flow. */
    static String canonicalInvite(String raw){
        if(raw==null||raw.length()>16384)return "";
        String candidate=raw.trim();
        if(!(candidate.startsWith("nocturne-town:")||candidate.startsWith("nocturne://join?")))return "";
        for(int i=0;i<candidate.length();i++)if(Character.isWhitespace(candidate.charAt(i))||Character.isISOControl(candidate.charAt(i)))return "";
        String rawLink;
        if(candidate.startsWith("nocturne-town:"))rawLink=candidate.substring(14);
        else try{android.net.Uri wrapper=android.net.Uri.parse(candidate);if(!"nocturne".equals(wrapper.getScheme())||!"join".equals(wrapper.getHost())||wrapper.getFragment()!=null||wrapper.getQueryParameterNames().size()!=1||wrapper.getQueryParameters("invite").size()!=1)return "";rawLink=wrapper.getQueryParameter("invite");if(rawLink!=null&&rawLink.startsWith("nocturne-town:"))rawLink=rawLink.substring(14);}catch(RuntimeException malformed){return "";}
        if(rawLink==null||rawLink.isEmpty())return "";
        // Require a complete invitation URI, not a partial text containing a relay.
        try{java.net.URI uri=new java.net.URI(rawLink);String path=uri.getPath(),fragment=uri.getRawFragment();if(path==null||fragment==null||fragment.isEmpty()||!(path.endsWith("/invitation")||path.endsWith("/invitation/")||path.endsWith("/i")||path.endsWith("/i/")))return "";}catch(java.net.URISyntaxException malformed){return "";}
        String canonical=SimplexTransport.extractInvite("nocturne-town:"+rawLink);
        return ("nocturne-town:"+rawLink).equals(canonical)?canonical:"";
    }

    /** Package-visible, pure image decoder for independent orientation/format testing. */
    static String decodeQrLuma(byte[] luma,int width,int height){
        if(luma==null||width<21||height<21||(long)width*height>luma.length||(long)width*height>4_000_000L)return "";
        return decodeQrRegion(luma,width,height,0,0,width,height);
    }

    private static String decodeQrRegion(byte[] luma,int width,int height,int left,int top,int regionWidth,int regionHeight){
        try{
            PlanarYUVLuminanceSource source=new PlanarYUVLuminanceSource(luma,width,height,left,top,regionWidth,regionHeight,false);
            Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);hints.put(DecodeHintType.CHARACTER_SET,"UTF-8");
            QRCodeReader reader=new QRCodeReader();
            // Finder detection remains the primary camera path, including inverted QR.
            // Perfectly aligned screen images can miss a ZXing finder pattern despite
            // having valid modules. Only after both finder attempts, try its exact-grid
            // fallback (no change to the owned-invitation validation after decoding).
            for(int mode=0;mode<4;mode++){if(mode==2)hints.put(DecodeHintType.PURE_BARCODE,Boolean.TRUE);
                try{Result result=reader.decode(new BinaryBitmap(new HybridBinarizer((mode&1)==0?source:source.invert())),hints);return result.getText();}
                catch(ReaderException missed){}finally{reader.reset();}
            }
            return "";
        }catch(RuntimeException badFrame){return "";}
    }

    void show(){
        if(Looper.myLooper()!=Looper.getMainLooper()){ui.post(this::show);return;}
        if(closed.get()||dialog!=null)return;
        if(host.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            host.toast(nearby?"Allow camera access to scan the nearby game. Ask the Storyteller if scanning is unavailable.":"Allow camera access to scan an invitation, or paste the invitation instead.");close();return;
        }
        cameraThread=new HandlerThread("NocturneTownQr");cameraThread.start();worker=new Handler(cameraThread.getLooper());
        dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setCancelable(true);
        LinearLayout shell=new LinearLayout(host);shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(host.bg(INK,0,0));shell.setPadding(host.dp(12),host.dp(10),host.dp(12),host.dp(12));
        LinearLayout bar=new LinearLayout(host);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView head=host.title(nearby?"Scan nearby game":"Scan invitation",22);head.setTextColor(GOLD);head.setGravity(Gravity.CENTER_VERTICAL);bar.addView(head,new LinearLayout.LayoutParams(0,host.dp(52),1));
        TextView cancel=host.vectorButton("x","Close scanner",this::close);cancel.setBackground(host.bg(0xff282131,0xff514439,9));IconGlyph.apply(cancel,"x",PAPER,22,false);bar.addView(cancel,new LinearLayout.LayoutParams(host.dp(48),host.dp(48)));shell.addView(bar,new LinearLayout.LayoutParams(-1,host.dp(56)));
        FrameLayout stage=new FrameLayout(host);stage.setBackgroundColor(Color.BLACK);stage.setClipChildren(true);stage.setClipToPadding(true);
        preview=new TextureView(host);preview.setContentDescription("Live camera preview");preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        stage.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        overlay=new ScannerOverlay();stage.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout.LayoutParams stageSize=new LinearLayout.LayoutParams(-1,0,1);stageSize.setMargins(0,host.dp(5),0,host.dp(8));shell.addView(stage,stageSize);
        LinearLayout footer=new LinearLayout(host);footer.setOrientation(LinearLayout.VERTICAL);footer.setGravity(Gravity.CENTER_HORIZONTAL);footer.setPadding(host.dp(12),host.dp(9),host.dp(12),host.dp(7));footer.setBackground(host.bg(0xff201928,0xff554431,13));
        status=host.text("Opening camera…",16,PAPER,false);status.setGravity(Gravity.CENTER);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);footer.addView(status,new LinearLayout.LayoutParams(-1,-2));
        TextView hint=host.text(nearby?"Place the Storyteller’s game QR inside the frame.":"Place the Town invitation inside the frame.",12,MUTED,false);hint.setGravity(Gravity.CENTER);LinearLayout.LayoutParams hintSize=new LinearLayout.LayoutParams(-1,-2);hintSize.topMargin=host.dp(5);footer.addView(hint,hintSize);
        torch=host.pill("Light",false,this::toggleTorch);torch.setTextColor(PAPER);torch.setBackground(host.bg(0xff332737,0xff69513a,8));torch.setContentDescription("Turn camera light on");torch.setVisibility(View.GONE);LinearLayout.LayoutParams torchSize=new LinearLayout.LayoutParams(host.dp(120),host.dp(44));torchSize.topMargin=host.dp(7);footer.addView(torch,torchSize);
        shell.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int width,int height){open(surface,width,height);}
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int width,int height){adjustPreview(width,height);}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){close();return true;}
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface){}
        });
        dialog.setContentView(shell);dialog.setOnDismissListener(d->close());dialog.show();host.registerBack(dialog.getWindow(),()->shell,()->false,this::close);
        Window window=dialog.getWindow();if(window!=null){window.setLayout(-1,-1);window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);host.applyWindowPrivacy(window);window.setStatusBarColor(INK);window.setNavigationBarColor(INK);}
        if(preview.isAvailable())open(preview.getSurfaceTexture(),preview.getWidth(),preview.getHeight());
    }

    private int screenDegrees(){
        int rotation=host.getWindowManager().getDefaultDisplay().getRotation();
        return rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
    }

    private void open(SurfaceTexture texture,int viewWidth,int viewHeight){
        if(closed.get()||starting||worker==null||texture==null)return;starting=true;
        final int degrees=screenDegrees();
        worker.post(()->{
            try{
                if(closed.get())return;
                int count=Camera.getNumberOfCameras(),chosen=-1;Camera.CameraInfo info=new Camera.CameraInfo();
                for(int i=0;i<count;i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){chosen=i;break;}}
                if(chosen<0&&count>0)chosen=0;
                if(chosen<0){fail(nearby?"No camera found. Ask the Storyteller.":"No camera found. Paste the invitation instead.");return;}
                Camera.getCameraInfo(chosen,info);
                int angle=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(360-(info.orientation+degrees)%360)%360:(info.orientation-degrees+360)%360;
                Camera opened=Camera.open(chosen);
                if(closed.get()){opened.release();return;}camera=opened;
                Camera.Parameters params=camera.getParameters();
                Camera.Size size=chooseSize(params.getSupportedPreviewSizes(),viewWidth,viewHeight,angle);
                if(size!=null)params.setPreviewSize(size.width,size.height);
                List<Integer> formats=params.getSupportedPreviewFormats();
                if(formats!=null&&!formats.contains(ImageFormat.NV21)){fail(nearby?"Camera does not support scanning. Ask the Storyteller.":"Camera does not support scanning. Paste the invitation instead.");return;}
                params.setPreviewFormat(ImageFormat.NV21);
                List<String> focus=params.getSupportedFocusModes();
                if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
                else if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
                List<String> flash=params.getSupportedFlashModes();hasTorch=flash!=null&&flash.contains(Camera.Parameters.FLASH_MODE_TORCH);
                camera.setParameters(params);Camera.Size actual=camera.getParameters().getPreviewSize();bufferWidth=actual.width;bufferHeight=actual.height;displayAngle=angle;
                camera.setDisplayOrientation(angle);texture.setDefaultBufferSize(bufferWidth,bufferHeight);camera.setPreviewTexture(texture);
                int bytes=bufferWidth*bufferHeight*ImageFormat.getBitsPerPixel(ImageFormat.NV21)/8;
                camera.addCallbackBuffer(new byte[bytes]);camera.addCallbackBuffer(new byte[bytes]);
                camera.setPreviewCallbackWithBuffer((frame,source)->onFrame(frame,source));
                camera.setErrorCallback((error,source)->{if(!closed.get()&&!matched.get())fail(nearby?"Camera unavailable. Ask the Storyteller.":"Camera unavailable. Paste the invitation instead.");});
                camera.startPreview();
                ui.post(()->{if(closed.get())return;adjustPreview(preview.getWidth(),preview.getHeight());status.setText(nearby?"Looking for a nearby game":"Looking for a Town invitation");torch.setVisibility(hasTorch?View.VISIBLE:View.GONE);overlay.scanning=true;overlay.invalidate();});
            }catch(Exception failure){fail(nearby?"Camera unavailable. Ask the Storyteller.":"Camera unavailable. Paste the invitation instead.");}
        });
    }

    private static Camera.Size chooseSize(List<Camera.Size> sizes,int viewW,int viewH,int angle){
        if(sizes==null||sizes.isEmpty())return null;Camera.Size best=null;double score=Double.MAX_VALUE;
        double target=Math.max(1,viewW)/(double)Math.max(1,viewH);
        for(Camera.Size size:sizes){
            long area=(long)size.width*size.height;
            if(area<=0||area>4_000_000)continue;
            double ratio=angle%180==0?size.width/(double)size.height:size.height/(double)size.width;
            double aspectPenalty=Math.abs(Math.log(ratio/target));
            double pixels=Math.abs(Math.log(area/614400.0));
            double s=aspectPenalty*.55+pixels+(area>1_200_000?1.4:0)+(area<230400?1:0);
            if(s<score){score=s;best=size;}
        }return best;
    }

    private void adjustPreview(int width,int height){
        if(preview==null||width<=0||height<=0||bufferWidth<=0||bufferHeight<=0)return;
        float ratio=displayAngle%180==0?bufferWidth/(float)bufferHeight:bufferHeight/(float)bufferWidth,viewRatio=width/(float)height;
        Matrix transform=new Matrix();if(ratio>viewRatio)transform.setScale(ratio/viewRatio,1,width/2f,height/2f);else transform.setScale(1,viewRatio/ratio,width/2f,height/2f);
        preview.setTransform(transform);
    }

    private void onFrame(byte[] frame,Camera source){
        try{
            if(closed.get()||matched.get()||frame==null)return;
            long now=SystemClock.elapsedRealtime();if(now-lastDecode<115)return;lastDecode=now;
            int side=(int)(Math.min(bufferWidth,bufferHeight)*.92f);if(side<21||(long)bufferWidth*bufferHeight>frame.length)return;
            String raw=decodeQrRegion(frame,bufferWidth,bufferHeight,(bufferWidth-side)/2,(bufferHeight-side)/2,side,side);if(raw.isEmpty())return;
            String parsed;try{parsed=validator.apply(raw);}catch(RuntimeException malformed){parsed="";}final String invite=parsed==null?"":parsed;
            if(invite.isEmpty()){if(now-lastRejected>2200){lastRejected=now;ui.post(()->{if(!closed.get()&&!matched.get())status.setText(nearby?"Not a Nocturne nearby game QR":"Not a Nocturne Town invitation");});}return;}
            if(!matched.compareAndSet(false,true))return;
            ui.post(()->{
                if(closed.get())return;status.setText(nearby?"Nearby game recognized":"Invitation recognized");overlay.locked=true;overlay.lockedAt=SystemClock.elapsedRealtime();overlay.invalidate();
                if(host.data!=null&&host.data.haptics)host.haptic();
                Runnable finish=()->{if(closed.get())return;close();if(onInvite!=null)onInvite.accept(invite);};
                if(host.data!=null&&host.data.reduceMotion)finish.run();else ui.postDelayed(finish,160);
            });
        }finally{if(!closed.get()&&source==camera&&frame!=null)try{source.addCallbackBuffer(frame);}catch(RuntimeException ignored){}}
    }

    private void toggleTorch(){
        Handler h=worker;if(closed.get()||h==null||!hasTorch)return;
        h.post(()->{if(closed.get()||camera==null)return;try{Camera.Parameters p=camera.getParameters();boolean next=!torchOn;p.setFlashMode(next?Camera.Parameters.FLASH_MODE_TORCH:Camera.Parameters.FLASH_MODE_OFF);camera.setParameters(p);torchOn=next;ui.post(()->{if(!closed.get()){torch.setText(next?"Light off":"Light");torch.setContentDescription(next?"Turn camera light off":"Turn camera light on");}});}catch(RuntimeException ignored){ui.post(()->{if(!closed.get())torch.setVisibility(View.GONE);});}});
    }

    private void fail(String message){
        releaseCamera();ui.post(()->{if(closed.get())return;status.setText(message);torch.setVisibility(View.GONE);overlay.scanning=false;overlay.invalidate();});
    }

    private void releaseCamera(){
        Camera old=camera;camera=null;torchOn=false;
        if(old!=null){try{old.setPreviewCallbackWithBuffer(null);}catch(RuntimeException ignored){}try{old.stopPreview();}catch(RuntimeException ignored){}try{old.release();}catch(RuntimeException ignored){}}
    }

    void close(){
        if(Looper.myLooper()!=Looper.getMainLooper()){ui.post(this::close);return;}
        if(!closed.compareAndSet(false,true))return;
        if(overlay!=null){overlay.scanning=false;overlay.invalidate();}
        Dialog current=dialog;dialog=null;if(current!=null&&current.isShowing())current.dismiss();
        Handler h=worker;HandlerThread t=cameraThread;worker=null;cameraThread=null;
        if(h!=null)h.post(()->{releaseCamera();if(t!=null)t.quitSafely();});else if(t!=null)t.quitSafely();
    }

    private final class ScannerOverlay extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean scanning,locked;private long lockedAt;
        ScannerOverlay(){super(host);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),s=Math.min(w,h)*.76f,l=(w-s)/2,t=(h-s)/2,r=l+s,b=t+s;
            p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(0x9b100d15);c.drawRect(0,0,w,t,p);c.drawRect(0,b,w,h,p);c.drawRect(0,t,l,b,p);c.drawRect(r,t,w,b,p);
            p.setColor(locked?0xff9bdbb0:GOLD);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(host.dp(2.5f));p.setStrokeCap(Paint.Cap.ROUND);
            float a=Math.max(host.dp(18),s*.16f);
            c.drawLine(l,t,l+a,t,p);c.drawLine(l,t,l,t+a,p);c.drawLine(r-a,t,r,t,p);c.drawLine(r,t,r,t+a,p);
            c.drawLine(l,b-a,l,b,p);c.drawLine(l,b,l+a,b,p);c.drawLine(r-a,b,r,b,p);c.drawLine(r,b-a,r,b,p);
            boolean reduce=host.data!=null&&host.data.reduceMotion;
            if(scanning&&!locked&&!reduce){float cycle=(SystemClock.elapsedRealtime()%1850)/1850f,y=t+s*(.08f+.84f*cycle);p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(l,y,r,y,new int[]{0x00e5c17b,0xbbe5c17b,0x00e5c17b},null,Shader.TileMode.CLAMP));float thickness=Math.max(2,host.dp(2));c.drawRect(l+4,y-thickness/2,r-4,y+thickness/2,p);p.setShader(null);postInvalidateOnAnimation();}
            if(locked){float progress=reduce?1:Math.min(1,(SystemClock.elapsedRealtime()-lockedAt)/150f);p.setStyle(Paint.Style.FILL);p.setColor(((int)(54*(1-progress))<<24)|0x9bdbb0);c.drawRoundRect(new RectF(l,t,r,b),host.dp(7),host.dp(7),p);if(progress<1)postInvalidateOnAnimation();}
            p.setStyle(Paint.Style.FILL);p.setShader(null);
        }
    }
}
