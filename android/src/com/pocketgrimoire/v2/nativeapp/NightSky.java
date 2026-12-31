package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Static etched skyline. Repaint only on a size change or theme remount. */
final class NightSky extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path roofs=new Path();
    private final int gold, ground, sky;
    NightSky(Context c,int accent,int ground,int sky) {
        super(c);gold=accent;this.ground=ground;this.sky=sky;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<1||h<1)return;
        ink.setShader(new LinearGradient(0,0,w,h,sky,ground,Shader.TileMode.CLAMP));
        roofs.reset();
        roofs.moveTo(-704,112);for(int i=-44;i<22;i++){
            float x=i*16f, y=99-Math.floorMod(i*11,12);
            roofs.lineTo(x,y);roofs.lineTo(x+8,y-8-Math.floorMod(i*7,9));roofs.lineTo(x+16,y);
        }
        roofs.lineTo(352,112);roofs.close();
    }
    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();if(w==0||h==0)return;
        Shader gradient=ink.getShader();c.drawRect(0,0,w,h,ink);
        ink.setShader(null);ink.setColor(gold);
        c.save();float scale=h/112f;c.translate(w-336*scale,0);c.scale(scale,scale);
        ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(.65f);
        for(int i=0;i<4;i++){ink.setAlpha(65-i*12);c.drawCircle(279,48,28+i*8,ink);}
        ink.setStyle(Paint.Style.FILL);ink.setAlpha(210);c.drawCircle(279,48,24,ink);
        ink.setColor(ground);c.drawPath(roofs,ink);
        c.drawRect(259,49,278,111,ink);
        roofsTower(c);
        ink.setStyle(Paint.Style.STROKE);ink.setColor(gold);ink.setStrokeWidth(.8f);
        c.drawCircle(268.5f,58,5,ink);c.drawLine(268.5f,54,268.5f,58,ink);c.drawLine(268.5f,58,271.5f,60,ink);
        for(int i=0;i<3;i++)c.drawLine(264+i*4,70,264+i*4,79,ink);
        for(int i=0;i<30;i++){
            float x=148+i*47%187,y=7+i*19%59;
            if(Math.hypot(x-279,y-48)<30)continue;
            ink.setAlpha(65+i*17%152);float r=i%6==0?2:.65f;
            c.drawLine(x-r,y,x+r,y,ink);c.drawLine(x,y-r,x,y+r,ink);
        }
        c.restore();ink.setStyle(Paint.Style.FILL);ink.setAlpha(255);ink.setShader(gradient);
    }
    private final Path tower=new Path();
    private void roofsTower(Canvas c){
        if(tower.isEmpty()){tower.moveTo(255,50);tower.lineTo(268.5f,14);tower.lineTo(282,50);tower.close();}
        c.drawPath(tower,ink);ink.setStrokeWidth(1);c.drawLine(268.5f,8,268.5f,24,ink);
    }
}
