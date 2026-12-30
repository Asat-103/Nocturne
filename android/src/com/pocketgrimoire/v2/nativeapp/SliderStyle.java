package com.pocketgrimoire.v2.nativeapp;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.Gravity;
import android.widget.SeekBar;

/** One tactile slider treatment. Geometry matches the player distribution thumb;
 * native SeekBar retains Android range/keyboard/accessibility semantics. */
final class SliderStyle {
 private SliderStyle(){}
 static int track(MainActivity h){return Math.max(1,h.dp(9));}
 static void drawTrack(MainActivity h,Canvas c,float start,float end,float y,int color,Paint p){
  if(end<start){float swap=start;start=end;end=swap;}float radius=track(h)/2f;
  RectF r=new RectF(start-radius,y-radius,end+radius,y+radius);p.setShader(null);p.setAlpha(255);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRoundRect(r,h.cornerPixels(radius),h.cornerPixels(radius),p);h.textureRound(c,r,h.cornerPixels(radius),color);
 }
 static int notchColor(MainActivity h,int pigment){if(pigment==MainActivity.GOLD)return MainActivity.ON_ACCENT;double y=.2126*Color.red(pigment)+.7152*Color.green(pigment)+.0722*Color.blue(pigment);return y>143?0xff211a24:0xfff7f2e7;}
 static void drawThumb(MainActivity h,Canvas c,float x,float y,int color,float press,Paint p){
  float hw=h.dp(6)+h.dp(2)*press,hh=h.dp(14)+h.dp(2)*press,rad=h.dp(h.corner(5));RectF bounds=new RectF(x-hw,y-hh,x+hw,y+hh);
  p.setStyle(Paint.Style.FILL);p.setShader(null);p.setAlpha(255);p.setColor(color);c.drawRoundRect(bounds,rad,rad,p);h.textureRound(c,bounds,rad,color);if(AppearanceDesign.contrast(color,MainActivity.SURFACE)<1.6){p.setColor(MainActivity.MUTED);p.setStrokeWidth(Math.max(1,h.dp(1)));p.setStyle(Paint.Style.STROKE);c.drawRoundRect(bounds,rad,rad,p);p.setStyle(Paint.Style.FILL);}p.setColor(notchColor(h,color));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(Math.max(1,h.dp(1.5f)));c.drawLine(x,y-h.dp(5),x,y+h.dp(5),p);
 }
 static Drawable thumb(MainActivity h,int color){return new Drawable(){
  final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);float press;ValueAnimator anim;
  @Override public int getIntrinsicWidth(){return h.dp(16);}
  @Override public int getIntrinsicHeight(){return h.dp(32);}
  @Override public boolean isStateful(){return true;}
  @Override protected boolean onStateChange(int[] state){boolean down=false;for(int n:state)if(n==android.R.attr.state_pressed)down=true;float target=down?1f:0f;if(anim!=null)anim.cancel();if(h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()){press=target;invalidateSelf();return true;}anim=ValueAnimator.ofFloat(press,target);anim.setDuration(120);anim.addUpdateListener(v->{press=(float)v.getAnimatedValue();invalidateSelf();});anim.start();return true;}
  @Override public void draw(Canvas canvas){Rect b=getBounds();drawThumb(h,canvas,b.exactCenterX(),b.exactCenterY(),color,press,paint);}
  @Override public void setAlpha(int a){}
  @Override public void setColorFilter(ColorFilter f){}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 };}
 static void install(MainActivity h,SeekBar s){
  GradientDrawable inactive=h.bg(MainActivity.LINE,0,4.5f);inactive.setSize(0,track(h));
  GradientDrawable active=h.bg(MainActivity.GOLD,0,4.5f);active.setSize(0,track(h));
  LayerDrawable bars=new LayerDrawable(new Drawable[]{inactive,new ClipDrawable(active,Gravity.START,ClipDrawable.HORIZONTAL)});bars.setId(0,android.R.id.background);bars.setId(1,android.R.id.progress);
  s.setProgressTintList(null);s.setProgressBackgroundTintList(null);s.setThumbTintList(null);s.setProgressDrawable(bars);s.setThumb(thumb(h,MainActivity.GOLD));s.setThumbOffset(h.dp(8));s.setSplitTrack(false);if(android.os.Build.VERSION.SDK_INT>=29)s.setMaxHeight(track(h));s.setPadding(h.dp(12),0,h.dp(12),0);s.setMinHeight(Math.max(h.dp(48),h.touchSize()));
 }
 static SeekBar create(MainActivity h){SeekBar slider=new SeekBar(h);install(h,slider);return slider;}
}
