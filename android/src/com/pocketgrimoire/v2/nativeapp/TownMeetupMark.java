package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Original line-art village silhouette authored for Nocturne. A loose pen-and-ink
 * mark with variable line weight; nothing copied, rasterized, or remotely loaded. */
final class TownMeetupMark extends View {
 private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);private final Path path=new Path();private int accent;
 TownMeetupMark(Context c,int color){super(c);accent=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setWillNotDraw(false);}
 private int tone(float strength){return (Math.round(255*strength)<<24)|(accent&0xffffff);}
 private void stroke(Canvas c,float weight,float opacity,float... coords){path.reset();path.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)path.lineTo(coords[i],coords[i+1]);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(weight);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);ink.setColor(tone(opacity));c.drawPath(path,ink);}
 private void filled(Canvas c,float opacity,float... coords){path.reset();path.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)path.lineTo(coords[i],coords[i+1]);path.close();ink.setStyle(Paint.Style.FILL);ink.setColor(tone(opacity));c.drawPath(path,ink);}
 private void window(Canvas c,float x,float y,float w,float h){path.reset();path.moveTo(x,y+h);path.lineTo(x,y+h*.37f);path.quadTo(x+w*.5f,y-h*.14f,x+w,y+h*.37f);path.lineTo(x+w,y+h);path.close();ink.setStyle(Paint.Style.FILL);ink.setColor(tone(.39f));c.drawPath(path,ink);ink.setStyle(Paint.Style.STROKE);ink.setColor(tone(.70f));ink.setStrokeWidth(.9f);c.drawPath(path,ink);stroke(c,.7f,.49f,x+w*.5f,y+h*.26f,x+w*.5f,y+h);}
 private void house(Canvas c,float x,float y,float w,float h,boolean chimney){float roof=y-h*.37f,base=y+h;filled(c,.13f,x,base,x,y,x+w*.49f,roof,x+w,y,x+w,base);stroke(c,1.8f,.69f,x-4,y+1,x+w*.49f,roof-2,x+w+4,y+1);stroke(c,.9f,.45f,x+1,y+2,x+w*.49f,roof+4,x+w-1,y+2);stroke(c,1.25f,.50f,x,y,x,base,x+w,base,x+w,y);if(chimney){filled(c,.13f,x+w*.70f,roof+11,x+w*.70f,roof-4,x+w*.82f,roof-4,x+w*.82f,y-1);stroke(c,1.15f,.55f,x+w*.70f,roof+11,x+w*.70f,roof-4,x+w*.82f,roof-4,x+w*.82f,y-1);stroke(c,1.65f,.70f,x+w*.68f,roof-5,x+w*.84f,roof-5);}window(c,x+w*.18f,y+7,w*.22f,h*.32f);window(c,x+w*.60f,y+7,w*.22f,h*.32f);window(c,x+w*.43f,base-h*.37f,w*.18f,h*.37f);stroke(c,.55f,.31f,x+2,y+h*.53f,x+w-2,y+h*.53f);}
 @Override protected void onDraw(Canvas c){super.onDraw(c);float scale=Math.min(getWidth()/320f,getHeight()/170f);if(scale<=0)return;c.save();c.translate((getWidth()-320*scale)/2,(getHeight()-170*scale)/2);c.scale(scale,scale);
  // Long ground line fades at the edges rather than enclosing the illustration.
  stroke(c,.7f,.22f,9,150,27,151,48,147,78,149);stroke(c,1.8f,.53f,47,150,93,149,128,152,171,148,210,151,269,149);stroke(c,.7f,.22f,262,150,290,149,311,151);
  house(c,28,113,45,36,false);house(c,66,101,51,48,true);house(c,207,104,52,45,true);house(c,249,117,43,32,false);
  // Central church/clocktower: unbalanced roof and brick insets are intentional.
  filled(c,.15f,113,149,113,96,126,84,126,55,138,55,138,46,157,10,176,46,176,55,189,55,189,84,203,97,203,149);
  stroke(c,2.15f,.77f,110,96,126,84,126,54,137,54,157,9,177,54,189,54,189,84,206,97);
  stroke(c,.9f,.52f,139,53,157,17,175,53);stroke(c,1.2f,.53f,157,9,157,1);stroke(c,.75f,.43f,151,5,163,5);
  stroke(c,1.45f,.65f,113,97,113,149,203,149,203,97);stroke(c,1.0f,.55f,128,55,128,145);stroke(c,1.0f,.55f,187,55,187,145);
  stroke(c,1.65f,.64f,127,81,189,81);stroke(c,.7f,.40f,129,84,187,84);stroke(c,.75f,.39f,129,118,187,118);
  ink.setStyle(Paint.Style.FILL);ink.setColor(tone(.12f));c.drawCircle(157,68,12,ink);ink.setStyle(Paint.Style.STROKE);ink.setColor(tone(.78f));ink.setStrokeWidth(1.35f);c.drawCircle(157,68,12,ink);ink.setStrokeWidth(.7f);c.drawCircle(157,68,9,ink);stroke(c,1.15f,.75f,157,68,157,61);stroke(c,1.35f,.75f,157,68,163,71);
  window(c,135,92,10,19);window(c,168,92,10,19);window(c,150,126,15,24);
  // Slender belfry lines and staggered little masonry marks.
  for(int i=0;i<3;i++){stroke(c,.6f,.29f,132,59+i*6,137,59+i*6);stroke(c,.6f,.29f,178,61+i*7,183,61+i*7);}
  for(int i=0;i<4;i++){stroke(c,.55f,.25f,116+(i%2)*3,106+i*9,125,106+i*9);stroke(c,.55f,.25f,190,108+i*9,199-(i%2)*3,108+i*9);}
  // Two simple branches and spare rooks make the silhouette feel hand-penned.
  stroke(c,1.7f,.57f,17,149,14,133,18,114,14,99);stroke(c,.85f,.48f,16,123,8,116,5,108);stroke(c,.8f,.42f,16,120,24,109,27,100);stroke(c,.65f,.38f,14,111,7,102);stroke(c,1.4f,.51f,304,149,305,130,300,118,303,105);stroke(c,.75f,.43f,304,130,313,116,316,113);stroke(c,.65f,.38f,300,118,294,109,291,105);
  stroke(c,1.1f,.46f,88,56,94,53,100,56,106,52,111,54);stroke(c,.8f,.39f,216,44,220,42,225,45,230,42,234,44);
  c.restore();
 }
}
