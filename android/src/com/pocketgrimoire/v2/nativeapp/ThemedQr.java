package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.widget.ImageView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.EnumMap;

/** Local, standards-preserving QR presentation. No payload logging or storage. */
final class ThemedQr {
    private ThemedQr() {}
    private static final int PAPER=0xfffff9e9;
    private static final int QUIET=4;
    /** 4 quiet modules remain untouched; a further three modules form an ornamental rim. */
    private static final int RIM=3;

    static BitMatrix encode(String payload)throws WriterException {
        EnumMap<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");
        hints.put(EncodeHintType.MARGIN,QUIET);
        return new QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,1,1,hints);
    }
    static int mix(int a,int b,float weight){return Color.rgb(Math.round(Color.red(a)*(1-weight)+Color.red(b)*weight),Math.round(Color.green(a)*(1-weight)+Color.green(b)*weight),Math.round(Color.blue(a)*(1-weight)+Color.blue(b)*weight));}
    static int ink(int accent){return mix(0xff16101d,accent,.16f);}
    static Bitmap render(BitMatrix matrix,int pixels,int accent){
        int count=matrix.getWidth();if(count!=matrix.getHeight())throw new IllegalArgumentException("Square QR required");
        int size=Math.max(count,Math.min(2048,pixels));
        // The ornament must never steal a pixel from a dense QR. Omit it if needed.
        int scale=Math.max(1,size/(count+2*RIM));
        boolean framed=size>=count+2*RIM&&size/(count+2*RIM)>=Math.max(1,size/count)-1;
        if(!framed)scale=Math.max(1,size/count);
        int data=count*scale,offset=(size-data)/2;
        Bitmap image=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);image.eraseColor(PAPER);
        Canvas c=new Canvas(image);Paint p=new Paint();p.setAntiAlias(false);p.setColor(ink(accent));
        for(int y=0;y<count;y++)for(int x=0;x<count;x++)if(matrix.get(x,y))c.drawRect(offset+x*scale,offset+y*scale,offset+(x+1)*scale,offset+(y+1)*scale,p);
        if(framed&&offset>=2*scale){
            // Only outside encoder's quiet region. Pale colors cannot resemble finder blocks.
            p.setColor(mix(PAPER,accent,.32f));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,scale*.22f));
            float inset=Math.max(1,offset*.28f);c.drawRect(inset,inset,size-inset,size-inset,p);
            p.setStyle(Paint.Style.FILL);p.setColor(mix(PAPER,accent,.51f));
            float corner=Math.max(scale*2,Math.min(offset*1.12f,size*.075f));float t=Math.max(1,scale*.38f);
            c.drawRect(inset,inset,inset+corner,inset+t,p);c.drawRect(inset,inset,inset+t,inset+corner,p);
            c.drawRect(size-inset-corner,inset,size-inset,inset+t,p);c.drawRect(size-inset-t,inset,size-inset,inset+corner,p);
            c.drawRect(inset,size-inset-t,inset+corner,size-inset,p);c.drawRect(inset,size-inset-corner,inset+t,size-inset,p);
            c.drawRect(size-inset-corner,size-inset-t,size-inset,size-inset,p);c.drawRect(size-inset-t,size-inset-corner,size-inset,size-inset,p);
        }
        return image;
    }
    static ImageView image(Context context,String payload,int pixels,String description)throws WriterException{
        return new NativeImage(context,encode(payload),pixels,description,MainActivity.GOLD);
    }
    private static final class NativeImage extends ImageView {
        private final BitMatrix matrix;private final int accent;private int rendered;
        NativeImage(Context context,BitMatrix code,int pixels,String description,int accent){super(context);this.matrix=code;this.accent=accent;setScaleType(ScaleType.FIT_CENTER);setContentDescription(description);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);bind(pixels);}
        private void bind(int size){if(size==rendered||size<=0)return;rendered=size;Bitmap image=render(matrix,size,accent);setImageBitmap(image);if(getDrawable() instanceof BitmapDrawable)((BitmapDrawable)getDrawable()).setFilterBitmap(false);}
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);if(matrix!=null)bind(Math.min(w,h));}
    }
}
