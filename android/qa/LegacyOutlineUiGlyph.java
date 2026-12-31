package com.pocketgrimoire.v2.nativeapp;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Hand-authored native outline glyphs only where there is no suitable
 * existing Lucide vector, or the existing shape had filled ordinary areas.
 * Fixed 24-unit viewbox, rounded caps/joins and matching 2-unit stroke.
 * Each path is built once, with no bitmaps or allocation on draw. */
final class LegacyOutlineUiGlyph extends Drawable {
 private final Path path;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int size;private ColorStateList tint;private int alpha=255;
 private LegacyOutlineUiGlyph(Path path,int color,int size,float width){this.path=path;this.size=size;tint=ColorStateList.valueOf(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);update();}
 static LegacyOutlineUiGlyph create(String name,int color,int size){Path p=new Path();float sw=2f;
  switch(name){
   case "arrow-up":line(p,12,20,12,4,6,10);line(p,12,4,18,10);break;
   case "arrow-down":line(p,12,4,12,20,6,14);line(p,12,20,18,14);break;
   case "arrow-left-right":line(p,3,7,21,7,17,3);line(p,21,7,17,11);line(p,21,17,3,17,7,13);line(p,3,17,7,21);break;
   case "external-link":p.moveTo(13,4);p.lineTo(20,4);p.lineTo(20,11);line(p,20,4,11,13);p.moveTo(10,6);p.lineTo(5,6);p.quadTo(3,6,3,8);p.lineTo(3,19);p.quadTo(3,21,5,21);p.lineTo(16,21);p.quadTo(18,21,18,19);p.lineTo(18,14);break;
   case "chat":p.moveTo(5,4);p.lineTo(19,4);p.quadTo(21,4,21,6);p.lineTo(21,15);p.quadTo(21,17,19,17);p.lineTo(9,17);p.lineTo(3,21);p.lineTo(3,6);p.quadTo(3,4,5,4);p.close();line(p,7,9,17,9);line(p,7,13,14,13);break;
   case "heart":heart(p);break;
   case "heart-check":heart(p);line(p,8.5f,12,11,14.4f,15.8f,9.6f);break;
   case "heart-crack":heart(p);line(p,12,6,9,11,13,13,10.5f,17);break;
   case "layers":line(p,12,3,22,8.5f,12,14,2,8.5f,12,3);line(p,2,12.5f,12,18,22,12.5f);line(p,2,16.5f,12,22,22,16.5f);break;
   case "shield-alert":p.moveTo(12,2.5f);p.lineTo(20,6);p.lineTo(20,12);p.cubicTo(20,17,16,20,12,22);p.cubicTo(8,20,4,17,4,12);p.lineTo(4,6);p.close();line(p,12,7,12,12.5f);line(p,12,16,12,16.2f);break;
   case "wifi":p.moveTo(2.5f,9);p.cubicTo(7.8f,3.6f,16.2f,3.6f,21.5f,9);p.moveTo(6,12.8f);p.cubicTo(9.3f,9.5f,14.7f,9.5f,18,12.8f);p.moveTo(9.5f,16.4f);p.quadTo(12,13.9f,14.5f,16.4f);p.addCircle(12,20,0.35f,Path.Direction.CW);break;
   case "tag":p.moveTo(3,4);p.lineTo(12,4);p.lineTo(21,13);p.quadTo(22,14,21,15);p.lineTo(15,21);p.quadTo(14,22,13,21);p.lineTo(3,11);p.close();p.addCircle(7.5f,8.5f,1,Path.Direction.CW);break;
   case "move":line(p,12,3,12,21);line(p,9.5f,5.5f,12,3,14.5f,5.5f);line(p,9.5f,18.5f,12,21,14.5f,18.5f);line(p,3,12,21,12);line(p,5.5f,9.5f,3,12,5.5f,14.5f);line(p,18.5f,9.5f,21,12,18.5f,14.5f);break;
   case "circle-x":p.addCircle(12,12,9,Path.Direction.CW);line(p,9,9,15,15);line(p,15,9,9,15);break;
   case "grip-horizontal":for(int y:new int[]{9,15})for(int x:new int[]{6,12,18})p.addCircle(x,y,.6f,Path.Direction.CW);sw=1.8f;break;
   case "sort":line(p,3,5,21,5);line(p,3,10,16,10);line(p,3,15,11,15);line(p,3,20,6,20);break;
   case "sort-by-alpha":line(p,3,10,6.5f,3,10,10);line(p,4.6f,7,8.4f,7);line(p,3,14,10,14,3,21,10,21);line(p,17,4,17,20,13.5f,16.5f);line(p,17,20,20.5f,16.5f);sw=1.7f;break;
   case "trending-up":line(p,3,17,9,11,13,15,21,7);line(p,15,7,21,7,21,13);break;
   case "save":p.moveTo(4,3);p.lineTo(17,3);p.lineTo(21,7);p.lineTo(21,20);p.quadTo(21,21,20,21);p.lineTo(4,21);p.quadTo(3,21,3,20);p.lineTo(3,4);p.quadTo(3,3,4,3);p.close();line(p,7,3,7,9,16,9,16,3);line(p,7,21,7,14,17,14,17,21);break;
   case "book-stack":// layered script sheets, distinct from Wiki and closed Glossary.
    p.moveTo(8,3);p.lineTo(19,3);p.quadTo(21,3,21,5);p.lineTo(21,17);p.quadTo(21,19,19,19);p.lineTo(9,19);p.quadTo(7,19,7,17);p.lineTo(7,5);p.quadTo(7,3,8,3);p.close();p.moveTo(4,7);p.quadTo(3,7,3,9);p.lineTo(3,20);p.quadTo(3,21,5,21);p.lineTo(16,21);line(p,11,7,17,7);line(p,11,11,17,11);line(p,11,15,15,15);sw=1.8f;break;
   case "grid-dense":for(int y:new int[]{3,10,17})for(int x:new int[]{3,10,17})p.addRoundRect(x,y,x+4,y+4,.45f,.45f,Path.Direction.CW);sw=1.55f;break;
   case "grimoire-book":// Existing book-with-star identity, star now also outlined.
    p.moveTo(6.5f,3);p.lineTo(18.5f,3);p.quadTo(20,3,20,4.5f);p.lineTo(20,18);p.lineTo(6.5f,18);p.cubicTo(3.1f,18,3.1f,23,6.5f,23);p.lineTo(20,23);p.moveTo(6.5f,3);p.quadTo(4,3,4,5.5f);p.lineTo(4,20.5f);line(p,8,3,8,18);line(p,20,18,20,20.5f,7.5f,20.5f);p.moveTo(14,6.7f);p.quadTo(14.6f,9.7f,17.4f,10.5f);p.quadTo(14.6f,11.3f,14,14.3f);p.quadTo(13.4f,11.3f,10.6f,10.5f);p.quadTo(13.4f,9.7f,14,6.7f);p.close();sw=1.55f;break;
   default:return null;
  }
  return new LegacyOutlineUiGlyph(p,color,size,sw);
 }
 private static void line(Path p,float... coords){p.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)p.lineTo(coords[i],coords[i+1]);}
 private static void heart(Path p){p.moveTo(12,20.5f);p.cubicTo(10,19,3,14.3f,3,8.9f);p.cubicTo(3,3.2f,8.8f,2.3f,12,6.2f);p.cubicTo(15.2f,2.3f,21,3.2f,21,8.9f);p.cubicTo(21,14.3f,14,19,12,20.5f);p.close();}
 private void update(){int color=tint.getColorForState(getState(),tint.getDefaultColor());paint.setColor(color);paint.setAlpha(Math.round(Color.alpha(color)*alpha/255f));invalidateSelf();}
 @Override public void draw(Canvas c){Rect b=getBounds();if(b.isEmpty())return;float z=Math.min(b.width(),b.height())/24f;int n=c.save();c.translate(b.exactCenterX()-12*z,b.exactCenterY()-12*z);c.scale(z,z);c.drawPath(path,paint);c.restoreToCount(n);}
 @Override public void setAlpha(int a){alpha=Math.max(0,Math.min(255,a));update();}
 @Override public int getAlpha(){return alpha;}
 @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
 @Override public void setTintList(ColorStateList colors){tint=colors==null?ColorStateList.valueOf(Color.WHITE):colors;update();}
 @Override public boolean isStateful(){return tint.isStateful();}
 @Override protected boolean onStateChange(int[] state){update();return true;}
 @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 @Override public int getIntrinsicWidth(){return size;}@Override public int getIntrinsicHeight(){return size;}
}
