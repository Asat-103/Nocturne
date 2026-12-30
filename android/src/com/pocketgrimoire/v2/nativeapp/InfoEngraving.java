package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import java.util.Locale;

/** Hand-drawn vector woodcut motifs for the original information-card surfaces.
 * Deliberate ink contours, fine parallel hatching, and small asymmetric details.
 * No referenced bitmap was traced, sampled, or incorporated. */
final class InfoEngraving {
 private static final int WASH=0x11eed9ae, INK=0x48eed9ae, DETAIL=0x2ce8d2a6, DARK=0x33100813;
 private InfoEngraving(){}
 private static void stroke(Canvas c,Paint p,Path path,float width,int color){p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(width);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);c.drawPath(path,p);}
 private static void fill(Canvas c,Paint p,Path path,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawPath(path,p);}
 private static Path line(float x,float y,float... q){Path p=new Path();p.moveTo(x,y);for(int i=0;i+1<q.length;i+=2)p.lineTo(q[i],q[i+1]);return p;}
 private static void circle(Canvas c,Paint p,float x,float y,float r,float width,int color){p.setColor(color);p.setStyle(width>0?Paint.Style.STROKE:Paint.Style.FILL);p.setStrokeWidth(width);c.drawCircle(x,y,r,p);}
 private static void hatch(Canvas c,Paint p,Path region,float step,float angle){c.save();c.clipPath(region);c.rotate(angle);p.setStyle(Paint.Style.STROKE);p.setColor(DETAIL);p.setStrokeWidth(.006f);for(float x=-1.5f;x<1.5f;x+=step)c.drawLine(x,-1.6f,x,1.6f,p);c.restore();}
 private static void eye(Canvas c,Paint p,float x,float y,float s,boolean brow){
   c.save();c.translate(x,y);c.scale(s,s);
   Path almond=new Path();almond.moveTo(-.52f,.04f);almond.cubicTo(-.34f,-.06f,-.25f,-.23f,.01f,-.22f);almond.cubicTo(.24f,-.23f,.40f,-.08f,.53f,-.005f);almond.cubicTo(.36f,.10f,.18f,.20f,-.025f,.19f);almond.cubicTo(-.25f,.18f,-.40f,.09f,-.52f,.04f);almond.close();
   fill(c,p,almond,WASH);stroke(c,p,almond,.024f,INK);
   c.save();c.clipPath(almond);circle(c,p,.025f,-.025f,.169f,.019f,INK);circle(c,p,.025f,-.025f,.079f,0,INK);
   for(int i=0;i<32;i++){double a=i*Math.PI/16;float a1=(i%3==0?.090f:.118f),a2=.15f;stroke(c,p,line(.025f+(float)Math.cos(a)*a1,-.025f+(float)Math.sin(a)*a1,.025f+(float)Math.cos(a)*a2,-.025f+(float)Math.sin(a)*a2),i%4==0?.009f:.0055f,DETAIL);}
   circle(c,p,-.016f,-.069f,.027f,0,0x65eed9ae);c.restore();
   Path lid=new Path();lid.moveTo(-.52f,.04f);lid.cubicTo(-.26f,-.29f,.13f,-.29f,.53f,-.005f);stroke(c,p,lid,.014f,INK);
   Path fold=new Path();fold.moveTo(-.44f,-.095f);fold.cubicTo(-.22f,-.32f,.18f,-.32f,.42f,-.14f);stroke(c,p,fold,.011f,DETAIL);
   Path lower=new Path();lower.moveTo(-.42f,.12f);lower.cubicTo(-.16f,.30f,.18f,.27f,.43f,.075f);stroke(c,p,lower,.010f,DETAIL);
   for(int i=0;i<9;i++){float q=-.40f+i*.099f;float yy=-.185f+(q*q*.56f);stroke(c,p,line(q,yy,q-.025f,yy-.04f),.0065f,DETAIL);}
   if(brow){Path arch=new Path();arch.moveTo(-.56f,-.26f);arch.cubicTo(-.30f,-.51f,.05f,-.46f,.50f,-.25f);arch.cubicTo(.18f,-.39f,-.25f,-.37f,-.56f,-.26f);arch.close();fill(c,p,arch,INK);hatch(c,p,arch,.035f,30);}
   c.restore();
 }
 private static void hand(Canvas c,Paint p,float x,float y,float angle,boolean mirror){
   c.save();c.translate(x,y);c.rotate(angle);c.scale(mirror?-.8f:.8f,.8f);
   Path hand=new Path();hand.moveTo(-.16f,.54f);hand.cubicTo(-.21f,.37f,-.35f,.25f,-.43f,.10f);hand.cubicTo(-.48f,.005f,-.44f,-.065f,-.39f,-.085f);hand.cubicTo(-.35f,-.095f,-.30f,-.03f,-.25f,.04f);hand.cubicTo(-.22f,.09f,-.18f,.09f,-.16f,.045f);
   hand.cubicTo(-.18f,-.06f,-.245f,-.37f,-.25f,-.48f);hand.cubicTo(-.256f,-.57f,-.19f,-.61f,-.15f,-.56f);hand.cubicTo(-.10f,-.47f,-.07f,-.32f,-.035f,-.17f);
   hand.cubicTo(-.01f,-.30f,-.021f,-.54f,.015f,-.65f);hand.cubicTo(.043f,-.74f,.115f,-.72f,.135f,-.64f);hand.cubicTo(.161f,-.52f,.105f,-.25f,.13f,-.16f);
   hand.cubicTo(.17f,-.33f,.213f,-.48f,.257f,-.55f);hand.cubicTo(.306f,-.61f,.37f,-.58f,.366f,-.50f);hand.cubicTo(.345f,-.34f,.27f,-.14f,.245f,-.06f);
   hand.cubicTo(.30f,-.13f,.385f,-.31f,.43f,-.315f);hand.cubicTo(.478f,-.33f,.505f,-.276f,.485f,-.216f);hand.cubicTo(.45f,-.115f,.38f,-.012f,.335f,.10f);hand.cubicTo(.285f,.23f,.245f,.37f,.23f,.54f);hand.close();
   fill(c,p,hand,WASH);hatch(c,p,hand,.052f,-30);stroke(c,p,hand,.023f,INK);
   Path palm=new Path();palm.moveTo(-.18f,.07f);palm.cubicTo(-.01f,.08f,.055f,.21f,.052f,.40f);palm.moveTo(-.07f,.08f);palm.cubicTo(.09f,-.01f,.23f,.07f,.245f,.17f);palm.moveTo(-.095f,-.02f);palm.cubicTo(.035f,.03f,.12f,-.035f,.17f,-.045f);stroke(c,p,palm,.012f,INK);
   Path creases=new Path();creases.moveTo(-.226f,-.37f);creases.quadTo(-.17f,-.40f,-.123f,-.37f);creases.moveTo(-.026f,-.39f);creases.quadTo(.056f,-.42f,.126f,-.39f);creases.moveTo(.196f,-.32f);creases.quadTo(.262f,-.34f,.312f,-.31f);creases.moveTo(.346f,-.13f);creases.quadTo(.39f,-.16f,.429f,-.12f);stroke(c,p,creases,.010f,DETAIL);
   Path cuff=line(-.18f,.53f,-.216f,.64f,-.23f,.73f,.27f,.73f,.26f,.64f,.23f,.53f);cuff.close();fill(c,p,cuff,DARK);stroke(c,p,cuff,.024f,INK);stroke(c,p,line(-.19f,.625f,.25f,.625f),.010f,DETAIL);
   for(int i=0;i<7;i++){float q=-.17f+i*.06f;Path d=line(q,.66f,q+.023f,.636f,q+.046f,.66f,q+.023f,.688f);d.close();stroke(c,p,d,.006f,DETAIL);}c.restore();
 }
 private static void horns(Canvas c,Paint p){for(int i=-1;i<=1;i+=2){c.save();c.scale(i,1);Path horn=new Path();horn.moveTo(.15f,.18f);horn.cubicTo(.49f,.02f,.67f,-.18f,.52f,-.58f);horn.cubicTo(.81f,-.27f,.68f,.14f,.36f,.35f);horn.cubicTo(.28f,.36f,.20f,.29f,.15f,.18f);horn.close();fill(c,p,horn,WASH);hatch(c,p,horn,.045f,-60);stroke(c,p,horn,.025f,INK);Path ridge=new Path();ridge.moveTo(.19f,.19f);ridge.cubicTo(.51f,.01f,.64f,-.18f,.52f,-.58f);stroke(c,p,ridge,.011f,DETAIL);c.restore();}eye(c,p,0,.05f,.85f,false);}
 private static void compass(Canvas c,Paint p){circle(c,p,0,0,.43f,.012f,DETAIL);circle(c,p,0,0,.32f,.017f,INK);for(int i=0;i<16;i++){c.save();c.rotate(i*22.5f);float t=i%4==0?.72f:i%2==0?.58f:.49f;Path ray=line(0,-t,.045f,-.32f,0,-.37f,-.045f,-.32f);ray.close();fill(c,p,ray,i%2==0?INK:DETAIL);c.restore();}circle(c,p,0,0,.19f,.018f,INK);circle(c,p,0,0,.055f,0,INK);}
 public static void draw(Canvas c,Paint p,String phrase){String s=phrase.toLowerCase(Locale.ROOT);if(s.contains("not in play")){eye(c,p,-.47f,-.04f,.84f,true);eye(c,p,.47f,-.04f,.84f,true);}else if(s.contains("selected you")||s.contains("vote")||s.contains("nominate")){hand(c,p,-.35f,.01f,-14,false);hand(c,p,.35f,.01f,14,true);}else if(s.contains("player is")||s.equals("you are")){eye(c,p,0,-.11f,1.37f,true);circle(c,p,0,.43f,.078f,.015f,INK);circle(c,p,0,.64f,.039f,.010f,DETAIL);}else if(s.contains("demon")||s.contains("minions"))horns(c,p);else compass(c,p);p.setStyle(Paint.Style.FILL);p.setAlpha(255);}
}
