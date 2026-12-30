package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.widget.TextView;

/** A generous invisible touch target around the thick corner affordance, no separate icon button. */
final class CornerResizeHandle extends TextView {
    private final MainActivity host;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path corner=new Path();
    CornerResizeHandle(MainActivity h){
        super(h);host=h;setFocusable(true);setClickable(true);
        setMinWidth(h.dp(48));setMinHeight(h.dp(48));
        setBackgroundColor(0x00000000);
        setContentDescription("Resize");
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float stroke=Math.max(2,host.dp(isPressed()?5:4)),margin=host.dp(5),right=getWidth()-margin,bottom=getHeight()-margin;
        float arm=Math.min(host.dp(19),Math.min(getWidth(),getHeight())*.47f),radius=Math.min(host.dp(9),arm/2);
        corner.reset();corner.moveTo(right-arm,bottom);corner.lineTo(right-radius,bottom);corner.quadTo(right,bottom,right,bottom-radius);corner.lineTo(right,bottom-arm);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(stroke);paint.setColor(MainActivity.GOLD);canvas.drawPath(corner,paint);
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
}
