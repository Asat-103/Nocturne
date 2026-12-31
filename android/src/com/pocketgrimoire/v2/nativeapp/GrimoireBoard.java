package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class GrimoireBoard extends ViewGroup {
 public interface Host { void select(int i); void swap(int a,int b); void moveReminder(int from,int index,int to); void selectReminder(int owner,int index); void selectSupport(String id); void haptic(); default void statusChanged(){} }
 private final GrimoireData data;
 private final Host host;
 private final ArrayList<LinearLayout> nodes=new ArrayList<>();
 private final ArrayList<Chip> reminderNodes=new ArrayList<>();private final ArrayList<Support> supports=new ArrayList<>();
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private final Path boardInteriorClip=new Path();
 private final Paint attachmentPaint=new Paint(Paint.ANTI_ALIAS_FLAG);int hoverParent=-1,settledParent=-1;float hoverRadius=0,settledRadius=0,settlementPulse=0;private android.animation.ValueAnimator attachmentPulse;private android.animation.ValueAnimator particleMotion;private int particleSeat=-1;private float particleProgress;private final Paint particlePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private Bitmap grain; private float tokenPx; private int currentTokenSize;
 private final float density;
 public GrimoireBoard(Context c,GrimoireData d,Host h){super(c);data=d;host=h;density=getResources().getDisplayMetrics().density;setWillNotDraw(false);setClipChildren(false);setClipToPadding(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);setContentDescription("Storyteller grimoire board, clockwise seat order");grain=makeGrain();reload();}
 /** One physical outline definition for uncovered and sealed Grimoire.
     The surface lives inside it; the outer margin is transparent. */
 static int outlineInset(float density){return Math.round(5*density);}
 static int outlineStroke(float density){return Math.max(1,Math.round(density));}
 static float outlineRadius(GrimoireData data,float density){float scale=data==null||"rounded".equals(data.cornerStyle)?1f:"square".equals(data.cornerStyle)?0f:.4f;return Math.round(12*density*scale);}
 static RectF outlineRect(float left,float top,float right,float bottom,float density){int inset=outlineInset(density);return new RectF(left+inset,top+inset,right-inset,bottom-inset);}
 static void outlinePath(Path target,RectF rect,float radius){target.reset();target.addRoundRect(rect,radius,radius,Path.Direction.CW);}
 static void drawOutline(Canvas canvas,Paint paint,RectF rect,float radius,float density,int color){paint.setShader(null);paint.setColorFilter(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(outlineStroke(density));paint.setColor(color);canvas.drawRoundRect(rect,radius,radius,paint);paint.setStyle(Paint.Style.FILL);}
 int dp(float n){return Math.round(n*density);}
 public static int physicalReminderPx(android.util.DisplayMetrics m){float x=m.xdpi,y=m.ydpi,stable=android.util.DisplayMetrics.DENSITY_DEVICE_STABLE;float reference=stable>=80&&stable<=1000?stable:(m.densityDpi>=80&&m.densityDpi<=1000?m.densityDpi:160);boolean valid=Float.isFinite(x)&&Float.isFinite(y)&&x>=80&&x<=1000&&y>=80&&y<=1000&&Math.max(x,y)/Math.min(x,y)<1.35f&&x/reference>=.5f&&x/reference<=3f;float ppi=valid?Math.max(x,y):reference;return (int)Math.ceil(ppi*.5f/.88f);}
 private Bitmap makeGrain(){Bitmap b=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);Random r=new Random(1208);int[] p=new int[96*96];for(int i=0;i<p.length;i++){int a=r.nextInt(35);p[i]=Color.argb(a,90,43,132);}b.setPixels(p,0,96,0,0,96,96);return b;}
 public void animateRotationForPlayer(int index,int priorRotation){if(index<0||index>=nodes.size()||index>=data.players.size())return;View token=nodes.get(index).getChildAt(0);int finalRotation=data.players.get(index).rotation;token.animate().cancel();if(data.reduceMotion){token.setRotation(finalRotation);return;}token.setRotation(priorRotation);float target=finalRotation;while(target<=priorRotation+.5f)target+=360f;token.animate().rotation(target).setDuration(210).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(()->{if(index<nodes.size()&&nodes.get(index).getChildAt(0)==token)token.setRotation(finalRotation);}).start();}
 public void burstForPlayer(int index){if(data.reduceMotion||index<0||index>=nodes.size())return;if(particleMotion!=null)particleMotion.cancel();particleSeat=index;particleProgress=0;particleMotion=android.animation.ValueAnimator.ofFloat(0f,1f);particleMotion.setDuration(350);particleMotion.setInterpolator(new android.view.animation.DecelerateInterpolator());particleMotion.addUpdateListener(a->{particleProgress=(float)a.getAnimatedValue();invalidate();});particleMotion.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){if(particleMotion==a){particleSeat=-1;invalidate();}}});particleMotion.start();}
 private final Path childGoldClip=new Path();
 @Override protected void dispatchDraw(Canvas canvas){int saved=canvas.save();RectF safe=outlineRect(0,0,getWidth(),getHeight(),density);float inset=Math.max(1,outlineStroke(density)*.5f);safe.inset(inset,inset);outlinePath(childGoldClip,safe,Math.max(0,outlineRadius(data,density)-inset));canvas.clipPath(childGoldClip);try{super.dispatchDraw(canvas);drawReminderParticles(canvas);}finally{canvas.restoreToCount(saved);}}
 private void drawReminderParticles(Canvas canvas){if(particleSeat<0||particleSeat>=nodes.size()||data.reduceMotion)return;float[] center=parentCenter(particleSeat);float t=particleProgress,base=Math.max(dp(14),currentTokenSize*.47f);int color=MainActivity.GOLD;particlePaint.setStyle(Paint.Style.FILL);particlePaint.setColor(color);particlePaint.setAlpha(Math.round(190*(1-t)));for(int i=0;i<10;i++){double theta=(i*36+particleSeat*13)*Math.PI/180;float radius=base+dp(10+((i*7)%9))*t,px=center[0]+(float)Math.cos(theta)*radius,py=center[1]+(float)Math.sin(theta)*radius;float dot=dp(i%3==0?2.5f:1.5f)*(1-.35f*t);if(i%3==0){Path star=new Path();star.moveTo(px,py-dot*1.7f);star.lineTo(px+dot*.7f,py-dot*.15f);star.lineTo(px+dot*1.7f,py);star.lineTo(px+dot*.7f,py+dot*.15f);star.lineTo(px,py+dot*1.7f);star.lineTo(px-dot*.7f,py+dot*.15f);star.lineTo(px-dot*1.7f,py);star.lineTo(px-dot*.7f,py-dot*.15f);star.close();canvas.drawPath(star,particlePaint);}else canvas.drawCircle(px,py,dot,particlePaint);}particlePaint.setAlpha(255);}
 public void animateShroudForPlayer(int index,boolean showing){if(index<0||index>=nodes.size())return;View v=nodes.get(index).getChildAt(0);if(v instanceof TokenView)((TokenView)v).animateShroud(showing);}
 public void reload(){clearAttachmentHover();if(attachmentPulse!=null)attachmentPulse.cancel();if(particleMotion!=null)particleMotion.cancel();particleSeat=-1;settledParent=-1;settlementPulse=0;removeAllViews();nodes.clear();reminderNodes.clear();supports.clear();for(int i=0;i<data.players.size();i++){final int seat=i;GrimoireData.Player p=data.players.get(i);LinearLayout node=new LinearLayout(getContext());node.setGravity(Gravity.CENTER_HORIZONTAL);node.setOrientation(LinearLayout.VERTICAL);node.setClipChildren(false);TokenView t=new TokenView(getContext(),data,data.displayRole(p),p.alignment,p.dead,p.ghost,data.showSeats?i+1:-(i+1));t.setBoardActualRole(data.role(p.roleId));t.setRotation(p.rotation);node.addView(t,new LinearLayout.LayoutParams(dp(70),dp(70)));TextView label=new TextView(getContext());label.setText(data.showNames?(p.name.isEmpty()?"Player "+(i+1):p.name):"");label.setTextColor("light".equals(data.theme)?0xff302532:0xfff5f0fa);label.setTypeface(AppTypography.bold(getContext(),data.bodyFont));
 boolean light="light".equals(data.theme);
 android.graphics.drawable.GradientDrawable nameplate=new android.graphics.drawable.GradientDrawable();
 nameplate.setCornerRadius(dp(9));nameplate.setColor(light?0xeffff9ed:0xee231b30);
 nameplate.setStroke(Math.max(1,dp(.8f)),light?0xff967442:0xffb39970);
 label.setBackground(nameplate);label.setVisibility(data.showNames?VISIBLE:GONE);label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,11*density*data.uiScale/100f);label.setIncludeFontPadding(false);label.setSingleLine(true);label.setHorizontallyScrolling(false);label.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1,dp(8)),Math.max(dp(8)+1,Math.round(11*density*data.uiScale/100f)),Math.max(1,dp(.5f)),android.util.TypedValue.COMPLEX_UNIT_PX);label.setMaxLines(1);label.setEllipsize(android.text.TextUtils.TruncateAt.END);label.setGravity(Gravity.CENTER);label.setPadding(dp(6),0,dp(6),0);node.addView(label,new LinearLayout.LayoutParams(-2,dp(19)));node.setContentDescription("Seat "+(i+1)+", "+p.name+", "+(data.role(p.roleId)==null?"Unassigned":data.role(p.roleId).name)+(!p.perceived.equals(p.roleId)?", believes "+data.displayRole(p).name:"")+(p.dead?", dead":"")+(p.dead&&p.ghost?", ghost vote available":""));node.setFocusable(true);node.setOnClickListener(v->host.select(seat));nodes.add(node);addView(node);bindPlayerDrag(node,seat);
 for(int k=0;k<p.reminders.size();k++){Chip ch=new Chip(getContext(),data,p.reminders.get(k),seat,k);reminderNodes.add(ch);addView(ch);bindReminderDrag(ch);}}
 for(int k=0;k<data.orphan.size();k++){Chip ch=new Chip(getContext(),data,data.orphan.get(k),-1,k);reminderNodes.add(ch);addView(ch);bindReminderDrag(ch);}for(String id:data.fabled){GrimoireData.Role r=data.role(id);if(r==null)continue;Support support=new Support(getContext(),id,new TokenView(getContext(),data,r,"good",false,false,0));support.setContentDescription("Support token "+r.name);support.setFocusable(true);support.setOnClickListener(v->host.selectSupport(id));supports.add(support);addView(support);bindSupport(support);}ArrayList<Integer> layers=new ArrayList<>();for(int i=0;i<nodes.size();i++)layers.add(i);layers.sort(Comparator.comparingInt(i->data.players.get(i).z));for(int i:layers)nodes.get(i).bringToFront();for(Chip ch:reminderNodes)ch.bringToFront();requestLayout();invalidate();host.statusChanged();}
 private static class Support extends FrameLayout{final String id;Support(Context context,String id,View token){super(context);this.id=id;addView(token,new FrameLayout.LayoutParams(-1,-1));}}
 private void bindSupport(Support node){node.setOnTouchListener(new OnTouchListener(){float x,y;boolean move;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();move=false;return true;case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(!move&&Math.hypot(dx,dy)>dp(7)){move=true;v.bringToFront();host.haptic();}if(move){v.setTranslationX(dx);v.setTranslationY(dy);}return true;case MotionEvent.ACTION_UP:if(move){data.checkpoint();data.supportPositions.put(node.id,new float[]{GrimoireData.clamp((v.getLeft()+v.getWidth()/2f+v.getTranslationX())/Math.max(1,getWidth())),GrimoireData.clamp((v.getTop()+v.getHeight()/2f+v.getTranslationY())/Math.max(1,getHeight()))});data.save();reload();}else v.performClick();return true;case MotionEvent.ACTION_CANCEL:v.setTranslationX(0);v.setTranslationY(0);return true;}return true;}});}
 private void persistCenters(){float w=Math.max(1,getWidth()),h=Math.max(1,getHeight());for(int i=0;i<nodes.size();i++){GrimoireData.Player p=data.players.get(i);View v=nodes.get(i);if(!Float.isFinite(p.x)){p.x=GrimoireData.clamp((v.getLeft()+v.getWidth()/2f)/w);p.y=GrimoireData.clamp((v.getTop()+v.getHeight()/2f)/h);}}for(Chip ch:reminderNodes)if(!Float.isFinite(ch.reminder.x)){ch.reminder.x=GrimoireData.clamp((ch.getLeft()+ch.getWidth()/2f)/w);ch.reminder.y=GrimoireData.clamp((ch.getTop()+ch.getHeight()/2f)/h);}}
 private int goldClearance(){return outlineInset(density)+outlineStroke(density)+dp(2);}private float fitCenter(float c,int extent,int size){float edge=size/2f+goldClearance();if(edge*2>=extent)return extent*.5f;return Math.max(edge,Math.min(extent-edge,c));}
 private void bindPlayerDrag(View node,int index){node.setOnTouchListener(new OnTouchListener(){float x,y;boolean moving;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();moving=false;v.setPressed(true);return true;case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(!moving&&Math.hypot(dx,dy)>dp(7)){moving=true;v.bringToFront();v.setElevation(dp(14));if(!data.reduceMotion)v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(100).start();host.haptic();}if(moving){dx=fitCenter(v.getLeft()+v.getWidth()/2f+dx,getWidth(),v.getWidth())-(v.getLeft()+v.getWidth()/2f);dy=fitCenter(v.getTop()+v.getHeight()/2f+dy,getHeight(),v.getHeight())-(v.getTop()+v.getHeight()/2f);v.setTranslationX(dx);v.setTranslationY(dy);for(Chip ch:reminderNodes)if(ch.owner==index){ch.bringToFront();ch.setTranslationX(dx);ch.setTranslationY(dy);}}return true;case MotionEvent.ACTION_UP:if(moving){data.checkpoint();persistCenters();GrimoireData.Player p=data.players.get(index);float xx=GrimoireData.clamp((v.getLeft()+v.getWidth()/2f+v.getTranslationX())/Math.max(1,getWidth())),yy=GrimoireData.clamp((v.getTop()+v.getHeight()/2f+v.getTranslationY())/Math.max(1,getHeight()));float dx2=xx-p.x,dy2=yy-p.y;p.x=xx;p.y=yy;data.raise(p);for(GrimoireData.Reminder r:p.reminders){r.x=GrimoireData.clamp(r.x+dx2);r.y=GrimoireData.clamp(r.y+dy2);}data.save();v.animate().cancel();v.setTranslationX(0);v.setTranslationY(0);v.setScaleX(1);v.setScaleY(1);v.setElevation(0);reload();host.haptic();}else v.performClick();v.setPressed(false);return true;case MotionEvent.ACTION_CANCEL:v.animate().cancel();v.setTranslationX(0);v.setTranslationY(0);v.setScaleX(1);v.setScaleY(1);v.setElevation(0);for(Chip ch:reminderNodes){ch.setTranslationX(0);ch.setTranslationY(0);}v.setPressed(false);return true;}return true;}});}
 /** Parent zones follow the actual circular character face, not its rectangular label/touch target. */
 float attachmentRadius(Chip reminder){float tokenRadius=.445f*Math.max(1,currentTokenSize),reminderRadius=.44f*Math.max(1,reminder.boardVisualSize);return Math.max(dp(24),tokenRadius*1.45f+reminderRadius);}
 private float[] parentCenter(int seat){LinearLayout node=nodes.get(seat);View token=node.getChildAt(0);return new float[]{node.getLeft()+node.getTranslationX()+token.getLeft()+token.getWidth()/2f,node.getTop()+node.getTranslationY()+token.getTop()+token.getHeight()/2f};}
 /** Public Town seat projection. Geometry only, detached copy, index follows
  * current seat ordering. Unmounted/reloading boards return no positions so
  * Towns can use deterministic public layout fallback. */
 float[][] publicSeatCenters(){int w=getWidth(),h=getHeight();if(w<=0||h<=0||!isLaidOut()||nodes.size()!=data.players.size())return new float[0][2];float[][] out=new float[nodes.size()][2];for(int i=0;i<nodes.size();i++){LinearLayout node=nodes.get(i);if(!node.isLaidOut()||node.getWidth()<=0||node.getHeight()<=0||node.getChildAt(0).getWidth()<=0)return new float[0][2];float[] center=parentCenter(i);out[i][0]=GrimoireData.clamp(center[0]/w);out[i][1]=GrimoireData.clamp(center[1]/h);}return out;}

 int attachmentTarget(Chip reminder,float x,float y){int best=-1;float bestDistance=Float.MAX_VALUE,radius=attachmentRadius(reminder);for(int i=0;i<nodes.size();i++){float[] center=parentCenter(i);float distance=(float)Math.hypot(x-center[0],y-center[1]);if(distance<=radius&&distance<bestDistance){best=i;bestDistance=distance;}}return best;}
 private float reminderX(View v){return v.getLeft()+v.getWidth()/2f+v.getTranslationX();}
 private float reminderY(View v){return v.getTop()+v.getHeight()/2f+v.getTranslationY();}
 private void positionDraggedReminder(Chip c,View v,float dx,float dy){v.setTranslationX(fitCenter(v.getLeft()+v.getWidth()/2f+dx,getWidth(),v.getWidth())-(v.getLeft()+v.getWidth()/2f));v.setTranslationY(fitCenter(v.getTop()+v.getHeight()/2f+dy,getHeight(),v.getHeight())-(v.getTop()+v.getHeight()/2f));hoverRadius=attachmentRadius(c);hoverParent=attachmentTarget(c,reminderX(v),reminderY(v));invalidate();}
 private void clearAttachmentHover(){hoverParent=-1;hoverRadius=0;invalidate();}
 private void attachmentFeedback(GrimoireData.Reminder rem,int dest,float radius){
  if(dest<0||data.reduceMotion)return;if(attachmentPulse!=null)attachmentPulse.cancel();settledParent=dest;settledRadius=radius;settlementPulse=1f;
  attachmentPulse=android.animation.ValueAnimator.ofFloat(1f,0f);attachmentPulse.setDuration(300);attachmentPulse.addUpdateListener(a->{settlementPulse=(float)a.getAnimatedValue();invalidate();});attachmentPulse.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){settledParent=-1;settlementPulse=0;invalidate();}});attachmentPulse.start();
  post(()->{for(Chip chip:reminderNodes)if(chip.reminder==rem&&chip.owner==dest){chip.setScaleX(.90f);chip.setScaleY(.90f);chip.setElevation(dp(8));chip.animate().scaleX(1.08f).scaleY(1.08f).setDuration(95).withEndAction(()->chip.animate().scaleX(1f).scaleY(1f).translationZ(0).setDuration(150).withEndAction(()->chip.setElevation(0)).start()).start();break;}});
 }
 private void bindReminderDrag(Chip c){
  c.setOnClickListener(v->host.selectReminder(c.owner,c.index));
  c.setOnTouchListener(new OnTouchListener(){float x,y;boolean moving;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){
   case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();moving=false;v.animate().cancel();v.setScaleX(1);v.setScaleY(1);v.setElevation(0);clearAttachmentHover();return true;
   case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(!moving&&Math.hypot(dx,dy)>dp(7)){moving=true;v.bringToFront();v.setElevation(dp(16));host.haptic();}if(moving)positionDraggedReminder(c,v,dx,dy);return true;
   case MotionEvent.ACTION_UP:
    if(moving){positionDraggedReminder(c,v,e.getRawX()-x,e.getRawY()-y);int dest=hoverParent;float radius=hoverRadius,dropX=reminderX(v),dropY=reminderY(v);clearAttachmentHover();
     data.checkpoint();persistCenters();GrimoireData.Reminder rem=c.reminder;rem.x=GrimoireData.clamp(dropX/Math.max(1,getWidth()));rem.y=GrimoireData.clamp(dropY/Math.max(1,getHeight()));
     if(dest!=c.owner){java.util.List<GrimoireData.Reminder> from=c.owner<0?data.orphan:data.players.get(c.owner).reminders,to=dest<0?data.orphan:data.players.get(dest).reminders;from.remove(rem);to.add(rem);}
     data.save();reload();if(dest>=0){attachmentFeedback(rem,dest,radius);if(dest!=c.owner)burstForPlayer(dest);}host.haptic();
    }else {clearAttachmentHover();v.performClick();}return true;
   case MotionEvent.ACTION_CANCEL:v.animate().cancel();v.setTranslationX(0);v.setTranslationY(0);v.setElevation(0);v.setScaleX(1);v.setScaleY(1);clearAttachmentHover();return true;
  }return true;}});
 }
 @Override protected void onDetachedFromWindow(){if(attachmentPulse!=null)attachmentPulse.cancel();if(particleMotion!=null)particleMotion.cancel();particleSeat=-1;super.onDetachedFromWindow();}
 private void drawAttachmentHalo(Canvas c,int seat,float radius,float strength){if(seat<0||seat>=nodes.size()||radius<=0||strength<=0)return;float[] center=parentCenter(seat);float x=center[0],y=center[1];int gold=MainActivity.GOLD;int tint=gold&0xffffff;attachmentPaint.setStyle(Paint.Style.FILL);attachmentPaint.setShader(new RadialGradient(x,y,radius,new int[]{((int)(23*strength)<<24)|tint,((int)(30*strength)<<24)|tint,0x00000000|tint},new float[]{0f,.78f,1f},Shader.TileMode.CLAMP));c.drawCircle(x,y,radius,attachmentPaint);attachmentPaint.setShader(null);attachmentPaint.setStyle(Paint.Style.STROKE);attachmentPaint.setStrokeWidth(dp(1.2f));attachmentPaint.setColor(((int)(100*strength)<<24)|tint);c.drawCircle(x,y,radius*.97f,attachmentPaint);attachmentPaint.setStyle(Paint.Style.FILL);}
 @Override public boolean dispatchTouchEvent(MotionEvent e){
 if(e.getActionMasked()==MotionEvent.ACTION_DOWN){float x=e.getX(),y=e.getY();Chip closest=null;float best=Float.MAX_VALUE;for(Chip ch:reminderNodes){float d=(float)Math.hypot(x-(ch.getLeft()+ch.getWidth()/2f),y-(ch.getTop()+ch.getHeight()/2f));float r=ch.boardVisualSize*.44f;if(d<=r&&d<best){best=d;closest=ch;}}if(closest!=null)closest.bringToFront();
 }return super.dispatchTouchEvent(e);
 }
 boolean reminderTouch(Chip candidate,float x,float y){float cx=candidate.getLeft()+candidate.getWidth()/2f,cy=candidate.getTop()+candidate.getHeight()/2f;float dist=(float)Math.hypot(x-cx,y-cy);if(dist<=candidate.boardVisualSize*.44f)return true;
  for(Chip ch:reminderNodes)if(ch!=candidate){float other=(float)Math.hypot(x-(ch.getLeft()+ch.getWidth()/2f),y-(ch.getTop()+ch.getHeight()/2f));if(other<=ch.boardVisualSize*.44f||other<dist&&x>=ch.getLeft()&&x<=ch.getRight()&&y>=ch.getTop()&&y<=ch.getBottom())return false;}
  for(View v:nodes)if(x>=v.getLeft()&&x<=v.getRight()&&y>=v.getTop()&&y<=v.getBottom())return false;
  for(View v:supports)if(x>=v.getLeft()&&x<=v.getRight()&&y>=v.getTop()&&y<=v.getBottom())return false;return true;
 }
 private float[][] centers=new float[0][2];
 // Floating controls overlay the play area. Never shift the centre of the town.
 private boolean fits(float[][] p,float ew,float eh,int w,int h){
  float edge=goldClearance();
  for(int i=0;i<p.length;i++){
   float x=p[i][0],y=p[i][1];
   if(x<ew/2+edge||x>w-ew/2-edge||y<eh/2+edge||y>h-eh/2-edge)return false;
   for(int j=0;j<i;j++)if(Math.abs(x-p[j][0])<ew+dp(2)&&Math.abs(y-p[j][1])<eh+dp(2))return false;
  }
  return true;
 }
 private int autoNodeFloor;private void arrange(int w,int h,int maxFace){autoNodeFloor=dp(48);int n=nodes.size();centers=new float[n][2];if(n==0)return;
  String mode=data.arrangeMode;
  for(int size=Math.min(140,maxFace);size>=44;size--){float s=dp(size),ew=s+dp(10),eh=s+dp(22);RectF area=new RectF(goldClearance()+1,goldClearance()+1,w-goldClearance()-1,h-goldClearance()-1);float rx=(area.width()-ew)/2,ry=(area.height()-eh)/2,cx=area.centerX(),cy=area.centerY();if(rx<=0||ry<=0)continue;float[][] p=new float[n][2];for(int i=0;i<n;i++){double angle=-Math.PI/2+2*Math.PI*i/n;p[i][0]=cx+rx*(float)Math.cos(angle);p[i][1]=cy+ry*(float)Math.sin(angle);}
   if(mode.equals("columns")){int rows=(n+1)/2;for(int i=0;i<n;i++){int col=i/rows,r=i%rows,len=col==0?rows:n-rows;p[i][0]=cx+(col==0?-rx*.68f:rx*.68f);p[i][1]=len<2?cy:area.top+eh/2+r*(area.height()-eh)/(len-1f);}}
   else if(mode.equals("horseshoe"))for(int i=0;i<n;i++){double angle=Math.toRadians(132+(n<2?.5:(double)i/(n-1))*276);p[i][0]=cx+rx*(float)Math.cos(angle);p[i][1]=cy+ry*(float)Math.sin(angle);}
   if(fits(p,ew,eh,w,h)){centers=p;tokenPx=s;return;}
  }

 // Centered clockwise perimeter, then serpentine grid for very short screens.
 for(int size=Math.min(80,maxFace);size>=40;size--){float s=dp(size),ew=s+dp(10),eh=s+dp(22);for(int cols=2;cols<=10;cols++)for(int rows=2;rows<=8;rows++){int cap=2*cols+2*rows-4;if(cap<n)continue;float dx=(w-ew-2*goldClearance())/(cols-1),dy=(h-eh-2*goldClearance())/(rows-1);if(dx<ew+dp(2)||dy<eh+dp(2))continue;ArrayList<float[]> pts=new ArrayList<>();float a=ew/2+goldClearance(),b=eh/2+goldClearance();for(int x=0;x<cols;x++)pts.add(new float[]{a+x*dx,b});for(int y=1;y<rows;y++)pts.add(new float[]{a+(cols-1)*dx,b+y*dy});for(int x=cols-2;x>=0;x--)pts.add(new float[]{a+x*dx,b+(rows-1)*dy});for(int y=rows-2;y>0;y--)pts.add(new float[]{a,b+y*dy});float[][] p=new float[n][2];for(int i=0;i<n;i++)p[i]=pts.get((i*pts.size())/n);if(fits(p,ew,eh,w,h)){centers=p;tokenPx=s;return;}}}
 // Dense boards use measured non-overlapping cells
 // rather than pushing several seats into the same cell. Preserve the largest
 // viable physical face and at least a 48dp node target where space permits.
 for(int target:new int[]{48,40,32,24})for(int size=Math.min(76,maxFace);size>=12;size--){float s=dp(size),ew=Math.max(dp(target),s+dp(10)),eh=Math.max(dp(target),s+dp(22));int maxCols=Math.min(n,(int)((w-2*goldClearance()+dp(2))/(ew+dp(2)))),maxRows=Math.min(n,(int)((h-2*goldClearance()+dp(2))/(eh+dp(2))));float[][] best=null;int bestEmpty=Integer.MAX_VALUE;
  for(int cols=1;cols<=maxCols;cols++)for(int rows=1;rows<=maxRows;rows++){if(cols*rows<n)continue;float spreadX=cols>1?(w-ew-2*goldClearance())/(cols-1):0,spreadY=rows>1?(h-eh-2*goldClearance())/(rows-1):0;for(int vx=0;vx<4;vx++)for(int vy=0;vy<4;vy++){float dx=vx==0?spreadX:ew+dp(2),dy=vy==0?spreadY:eh+dp(2);float sx=vx==1?goldClearance()+ew/2:vx==3?w-goldClearance()-ew/2-(cols-1)*dx:w/2f-(cols-1)*dx/2f,sy=vy==1?goldClearance()+eh/2:vy==3?h-goldClearance()-eh/2-(rows-1)*dy:h/2f-(rows-1)*dy/2f;ArrayList<float[]> open=new ArrayList<>();for(int r=0;r<rows;r++)for(int c=0;c<cols;c++){int col=r%2==0?c:cols-c-1;float x=sx+col*dx,y=sy+r*dy;open.add(new float[]{x,y});}if(open.size()<n||open.size()-n>=bestEmpty)continue;float[][] placed=new float[n][2];for(int i=0;i<n;i++)placed[i]=open.get((i*open.size())/n);best=placed;bestEmpty=open.size()-n;if(bestEmpty==0)break;}}
  if(best!=null){centers=best;tokenPx=s;autoNodeFloor=dp(target);return;}
 }
 int margin=goldClearance(),usableW=Math.max(1,w-2*margin),usableH=Math.max(1,h-2*margin),cols=Math.max(1,Math.min(n,(int)Math.ceil(Math.sqrt(n*(double)usableW/usableH)))),rows=(n+cols-1)/cols;float cellW=usableW/(float)cols,cellH=usableH/(float)rows;autoNodeFloor=Math.max(1,(int)Math.min(cellW,cellH));tokenPx=Math.max(1,Math.min(Math.min(cellW-dp(10),cellH-dp(20)),dp(maxFace)));for(int i=0;i<n;i++){int row=i/cols,len=Math.min(cols,n-row*cols),col=i%cols;centers[i][0]=w/2f+((row%2==0?col:len-col-1)-(len-1)/2f)*cellW;centers[i][1]=margin+(row+.5f)*cellH;}}

 // Separate enlarged circular faces without shrinking the selected zoom or
 // repositioning dragged seats. Keep names below the face inside the board.
 private void spaceZoomedSeats(int w,int h,int size){
  float gap=size*.94f+dp(3);
  for(int pass=0;pass<16;pass++){
   boolean moved=false;
   for(int i=0;i<centers.length;i++)for(int j=0;j<i;j++){
    float[] a=centers[i],b=centers[j];
    float dx=a[0]-b[0],dy=a[1]-b[1];
    float distance=(float)Math.hypot(dx,dy);
    float minimum=gap+(Math.abs(dx)<size*.62f?dp(17):0);
    if(distance<.01f||distance>=minimum-.5f)continue;
    float amount=(minimum-distance)*.5f/distance;
    for(int sign=-1;sign<=1;sign+=2){
     float[] point=sign<0?b:a;
     point[0]=fitCenter(point[0]+sign*amount*dx,w,size+dp(10));
     point[1]=fitCenter(point[1]+sign*amount*dy,h,size+dp(20));
    }
    moved=true;
   }
   if(!moved)break;
  }
 }
 @Override protected void onMeasure(int ws,int hs){int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);setMeasuredDimension(w,h);arrange(w,h,110);
 // Measure the baseline once. The zoom slider controls the actual face, even
 // when a bigger non-overlapping ellipse would not fit this window.
 float base=tokenPx;
 float factor=Math.max(.60f,Math.min(1.40f,data.tokenSize/100f));
 int available=Math.min(w-dp(10),h-dp(20))-2*goldClearance();
 int sz=Math.max(1,Math.min(available,Math.round(base*factor)));
 if(sz>base){
  float dx=Math.max(1,w-2*goldClearance()-dp(10)-base);
  float dy=Math.max(1,h-2*goldClearance()-dp(20)-base);
  for(float[] point:centers){
   point[0]=fitCenter(w*.5f+(point[0]-w*.5f)*Math.max(0,1-(sz-base)/dx),w,sz+dp(10));
   point[1]=fitCenter(h*.5f+(point[1]-h*.5f)*Math.max(0,1-(sz-base)/dy),h,sz+dp(20));
  }
 }
 if(sz>base)spaceZoomedSeats(w,h,sz);
 currentTokenSize=sz;for(int i=0;i<nodes.size();i++){GrimoireData.Player p=data.players.get(i);if(Float.isFinite(p.x)&&Float.isFinite(p.y)){centers[i][0]=fitCenter(p.x*w,w,Math.max(autoNodeFloor,sz+dp(10)));centers[i][1]=fitCenter(p.y*h,h,Math.max(autoNodeFloor,sz+dp(20)));}}for(LinearLayout node:nodes){node.getChildAt(0).getLayoutParams().width=sz;node.getChildAt(0).getLayoutParams().height=sz;node.measure(MeasureSpec.makeMeasureSpec(Math.max(autoNodeFloor,sz+dp(10)),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(autoNodeFloor,sz+dp(20)),MeasureSpec.EXACTLY));}for(Support support:supports){int z=Math.max(dp(44),Math.min(dp(70),sz));support.measure(MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY));}for(Chip c:reminderNodes){// Painted character diameter=.89*size and reminder diameter=.88*visual size. Physical reference 25.5mm / 44.5mm. Preserve the ratio at every board zoom.
 int visual=Math.max(1,Math.round(sz*(.89f/.88f)*(25.5f/44.5f)));int z=Math.min(Math.max(1,Math.min(w,h)-dp(8)),Math.max(dp(48),visual));c.boardVisualSize=Math.min(z,visual);c.measure(MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY));}}
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){for(int i=0;i<nodes.size();i++){View v=nodes.get(i);int x=(int)centers[i][0]-v.getMeasuredWidth()/2,y=(int)centers[i][1]-v.getMeasuredHeight()/2;v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());}for(int i=0;i<supports.size();i++){Support v=supports.get(i);int z=v.getMeasuredWidth();float[] pos=data.supportPositions.get(v.id);float x=pos==null?getWidth()/2f+((i%4)-1.5f)*(z+dp(4)):pos[0]*getWidth(),y=pos==null?getHeight()/2f+(i/4)*(z+dp(4)):pos[1]*getHeight();int left=(int)(fitCenter(x,getWidth(),z)-z/2f),top=(int)(fitCenter(y,getHeight(),z)-z/2f);v.layout(left,top,left+z,top+z);}for(Chip ch:reminderNodes){float x,y;int z=ch.getMeasuredWidth();if(Float.isFinite(ch.reminder.x)&&Float.isFinite(ch.reminder.y)){x=ch.reminder.x*getWidth();y=ch.reminder.y*getHeight();}else if(ch.owner>=0){View v=nodes.get(ch.owner);double angle=Math.toRadians(-50+ch.index*58);float rad=Math.max(z*.80f,v.getWidth()*.47f);x=v.getLeft()+v.getWidth()/2f+rad*(float)Math.cos(angle);y=v.getTop()+v.getHeight()/2f+rad*(float)Math.sin(angle);}else{x=getWidth()/2f+((ch.index%4)-1.5f)*(z+dp(4));y=getHeight()/2f+((ch.index/4)-.5f)*(z+dp(4));}int left=(int)(fitCenter(x,getWidth(),z)-z/2f),top=(int)(fitCenter(y,getHeight(),z)-z/2f);ch.layout(left,top,left+z,top+z);}}

 @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();if(w<1||h<1)return;boolean light="light".equals(data.theme),midnight="midnight".equals(data.theme);RectF gold=outlineRect(0,0,w,h,density);float radius=outlineRadius(data,density);int saved=c.save();outlinePath(boardInteriorClip,gold,radius);c.clipPath(boardInteriorClip);paint.setColor(light?0xffeee8da:midnight?0xff000000:0xff201727);c.drawRect(0,0,w,h,paint);if(!midnight&&"grain".equals(data.surfaceTexture)&&data.textureIntensity>0){Bitmap felt=data.image(light?"token/background-img.webp":"token/background-img2.webp");paint.setShader(new BitmapShader(felt!=null?felt:grain,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));paint.setAlpha(AppearanceDesign.alpha(light?225:190,data.textureIntensity));c.drawRect(0,0,w,h,paint);paint.setAlpha(255);paint.setShader(null);paint.setColor(light?0x1cd8caba:0x241c0f2a);c.drawRect(0,0,w,h,paint);}if(!midnight&&getContext() instanceof MainActivity)((MainActivity)getContext()).textureRound(c,new RectF(0,0,w,h),0,light?0xffeee8da:0xff201727);c.restoreToCount(saved);drawOutline(c,paint,gold,radius,density,MainActivity.GOLD);if(settledParent>=0)drawAttachmentHalo(c,settledParent,settledRadius,settlementPulse*.8f);if(hoverParent>=0)drawAttachmentHalo(c,hoverParent,hoverRadius,1f);if(nodes.isEmpty()){paint.setTextAlign(Paint.Align.CENTER);paint.setColor(light?0xff574d60:0xffb8aacb);paint.setTextSize(dp(15));c.drawText("Your grimoire is empty",w/2,h/2,paint);paint.setTextSize(dp(12));c.drawText("Add players or prepare a bag",w/2,h/2+dp(20),paint);}}
 static final ColorMatrixColorFilter MONO;static {ColorMatrix m=new ColorMatrix();m.setSaturation(0);MONO=new ColorMatrixColorFilter(m);}
 public static final class TokenView extends View {
  private final GrimoireData data;private final GrimoireData.Role role;private GrimoireData.Role boardActualRole;private final String alignment;private final boolean dead,ghost;private final int seat;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private Typeface gothic;private boolean ownShadow=true;private float shroudProgress;private android.animation.ValueAnimator shroudMotion;
  private float abilityExpansion=0;private android.animation.ValueAnimator abilityMotion;
  private android.text.StaticLayout abilityLayout;private android.text.TextPaint abilityPaint;private float abilityLayoutRadius=-1;
  /** Private Storyteller board only: actual role beside the shown identity.
      Never set this on a player-facing or generic token. */
  private void setBoardActualRole(GrimoireData.Role actual){boardActualRole=actual!=null&&role!=null&&!actual.id.equals(role.id)?actual:null;RoleArtwork.watch(this,data,boardActualRole);invalidate();}
  boolean hasPrivateDualRole(){return boardActualRole!=null;}
  private void drawBoardRolePair(Canvas c,float x,float y,float r){
   float a=r*.49f,cy=y-r*.06f,dx=r*.34f,dy=r*.20f;int size=Math.max(1,(int)Math.ceil(a*2));Bitmap actual=data.roleArtAt(boardActualRole,alignment,size),shown=data.roleArtAt(role,alignment,size);
   p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(0x73584731);p.setStrokeWidth(Math.max(.6f,r*.022f));c.drawLine(x+r*.15f,cy-r*.27f,x-r*.15f,cy+r*.27f,p);p.setStyle(Paint.Style.FILL);p.setAlpha(255);
   if(data.grayscaleIcons)p.setColorFilter(MONO);if(actual!=null)c.drawBitmap(actual,null,new RectF(x-dx-a,cy-dy-a,x-dx+a,cy-dy+a),p);if(shown!=null)c.drawBitmap(shown,null,new RectF(x+dx-a,cy+dy-a,x+dx+a,cy+dy+a),p);p.setColorFilter(null);
  }
  /** The physical reveal face changes composition in place; other tokens keep their original drawing. */
  public void setAbilityExpanded(boolean expanded){
   if(abilityMotion!=null)abilityMotion.cancel();float target=expanded?1f:0f;
   setContentDescription(role==null?"Unassigned token":role.name+(expanded?", "+role.ability:""));
   if(data.reduceMotion||!isAttachedToWindow()){abilityExpansion=target;invalidate();return;}
   abilityMotion=android.animation.ValueAnimator.ofFloat(abilityExpansion,target);
   abilityMotion.setDuration(Math.max(90,Math.round(310*Math.abs(target-abilityExpansion))));
   abilityMotion.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
   abilityMotion.addUpdateListener(a->{abilityExpansion=(float)a.getAnimatedValue();invalidate();});abilityMotion.start();
  }
  @Override protected void onDetachedFromWindow(){if(abilityMotion!=null)abilityMotion.cancel();super.onDetachedFromWindow();}
  private void drawAbility(Canvas c,float x,float y,float r){
   if(role==null||role.ability==null||role.ability.isEmpty()||abilityExpansion<=.57f)return;
   // Fixed band within circular face: the widest line is still inside the chord at its lowest edge.
   if(abilityLayout==null||Math.abs(abilityLayoutRadius-r)>.5f){abilityLayoutRadius=r;
    abilityPaint=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);abilityPaint.setTypeface(AppTypography.body(getContext(),data.bodyFont));abilityPaint.setColor(0xff211810);
    int width=Math.max(1,(int)(r*1.47f));float height=r*.69f;
    for(float size=r*.19f;size>=r*.040f;size-=Math.max(.25f,r*.004f)){abilityPaint.setTextSize(size);
     abilityLayout=android.text.StaticLayout.Builder.obtain(role.ability,0,role.ability.length(),abilityPaint,width)
       .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0,1.02f)
       .setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL).build();
     if(abilityLayout.getHeight()<=height)break;
    }
   }
   float fade=Math.min(1f,(abilityExpansion-.57f)/.40f);abilityPaint.setAlpha(Math.round(255*fade));
   c.save();c.translate(x-abilityLayout.getWidth()/2f,y+r*.035f-abilityLayout.getHeight()/2f+(1-abilityExpansion)*r*.06f);abilityLayout.draw(c);c.restore();abilityPaint.setAlpha(255);
  }
  public void setExternalShadow(boolean external){ownShadow=!external;}
  /** Animate only the physical banner; data state remains authoritative and immediate. */
  public void animateShroud(boolean showing){if(shroudMotion!=null)shroudMotion.cancel();if(data.reduceMotion){shroudProgress=showing?1:0;invalidate();return;}shroudProgress=showing?0:1;shroudMotion=android.animation.ValueAnimator.ofFloat(shroudProgress,showing?1:0);shroudMotion.setDuration(240);shroudMotion.setInterpolator(new android.view.animation.DecelerateInterpolator());shroudMotion.addUpdateListener(v->{shroudProgress=(float)v.getAnimatedValue();invalidate();});shroudMotion.start();}
  private void drawPhysicalShroud(Canvas c,float x,float y,float r){float progress=Math.max(0,Math.min(1,shroudProgress));if(progress<=0)return;Bitmap shroud=data.image("token/shroud-metal.webp");if(shroud==null)shroud=data.image("token/shroud.webp");if(shroud==null)return;float drop=-r*.24f*(1-progress);RectF box=new RectF(x-r*.47f,y-r*1.06f+drop,x+r*.47f,y+r*.44f+drop);p.setShader(null);p.setStyle(Paint.Style.FILL);p.setAlpha(Math.round(150*progress));p.setColorFilter(new PorterDuffColorFilter(0xff000000,PorterDuff.Mode.SRC_IN));RectF shadow=new RectF(box);shadow.offset(r*.028f,r*.045f);c.drawBitmap(shroud,null,shadow,p);p.setColorFilter(null);p.setAlpha(Math.round(255*progress));c.drawBitmap(shroud,null,box,p);p.setAlpha(255);}

  public TokenView(Context c,GrimoireData d,GrimoireData.Role r,String a,boolean dead,boolean ghost,int seat){super(c);data=d;role=r;alignment=a;this.dead=dead;this.ghost=ghost;this.seat=seat;RoleArtwork.watch(this,d,r);shroudProgress=dead?1f:0f;gothic=AppTypography.token(c);setLayerType(LAYER_TYPE_SOFTWARE,null);setContentDescription(r==null?"Unassigned token":r.name);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
  protected void onDraw(Canvas c){float d=Math.min(getWidth(),getHeight());if(d<=0)return;float x=getWidth()/2f,y=getHeight()/2f,r=d*.445f;p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(0xfffffef0);if(ownShadow)p.setShadowLayer(d*.027f,0,d*.02f,0x94000000);c.drawCircle(x,y,r,p);p.clearShadowLayer();c.save();Path clip=new Path();clip.addCircle(x,y,r,Path.Direction.CW);c.clipPath(clip);if(!PhysicalTokenSkin.paint(data,c,p,"paper",x,y,r)){Bitmap noise=data.image("token/character-token-noise.webp");if(noise!=null){p.setShader(new BitmapShader(noise,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));p.setAlpha(255);c.drawCircle(x,y,r,p);p.setShader(null);}p.setShader(new RadialGradient(x,y,r,new int[]{0x00000000,0x00000000,0x18d7ae56,0x46b68b37},new float[]{0,.60f,.82f,1},Shader.TileMode.CLAMP));c.drawCircle(x,y,r,p);p.setShader(null);Bitmap face=data.image("token/clockface-2.webp");if(face!=null)c.drawBitmap(face,null,new RectF(x-r*.60f,y-r*.60f,x+r*.60f,y+r*.60f),p);}if(role!=null){int rem=Math.min(6,role.reminders.size());if(role.setup)skinLeaf(c,"setup","token/setup.webp",x,y,r);if(!role.other.isEmpty())skinLeaf(c,"other","token/right-1.webp",x,y,r);if(rem>0)skinLeaf(c,"top-"+rem,"token/top-"+rem+".webp",x,y,r);if(!role.first.isEmpty())skinLeaf(c,"first","token/left-1.webp",x,y,r);}float artExpansion=Math.min(1f,abilityExpansion/.70f),ar=r*(.90f-.55f*artExpansion),ay=y-r*.57f*artExpansion;if(boardActualRole!=null)drawBoardRolePair(c,x,y,r);else{Bitmap art=data.roleArtAt(role,alignment,(int)Math.ceil(ar*2));if(art!=null){if(data.grayscaleIcons)p.setColorFilter(MONO);c.drawBitmap(art,null,new RectF(x-ar,ay-ar,x+ar,ay+ar),p);p.setColorFilter(null);}}drawAbility(c,x,y,r);if(role!=null&&d>35){p.setColor(0xff12100d);p.setTypeface(gothic);p.setTextSize(Math.max(7,d*.128f));p.setTextAlign(Paint.Align.LEFT);Path a=new Path();a.addArc(new RectF(x-r*.83f,y-r*.83f,x+r*.83f,y+r*.83f),165,-150);String name=role.name;float length=r*.83f*2.618f;while(p.measureText(name)>length&&p.getTextSize()>6)p.setTextSize(p.getTextSize()-.35f);c.drawTextOnPath(name,a,Math.max(0,(length-p.measureText(name))/2),0,p);}c.restore();drawPhysicalShroud(c,x,y,r);if(seat!=0){if(dead)drawGhostVoteBadge(c,x,y,r,d);if(role!=null&&data.showFirst&&!role.first.isEmpty())badge(c,x-r*.78f,y-r*.74f,rank(role.id,true),0xff2868b3,d);if(role!=null&&data.showOther&&!role.other.isEmpty())badge(c,x+r*.78f,y-r*.74f,rank(role.id,false),0xffbf3747,d);if(seat>0){p.setColor(0xff1b0f29);c.drawCircle(x-r*.72f,y+r*.73f,Math.max(5,d*.12f),p);p.setColor(0xffe5c17b);p.setTextSize(Math.max(8,d*.13f));p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);c.drawText(String.valueOf(seat),x-r*.72f,y+r*.73f-(p.ascent()+p.descent())/2,p);p.setTextAlign(Paint.Align.LEFT);}}}
  private void skinLeaf(Canvas c,String name,String fallback,float x,float y,float r){if(!PhysicalTokenSkin.overlay(data,c,p,name,x,y,r))leaf(c,fallback,x,y,r);}
  private void leaf(Canvas c,String path,float x,float y,float r){Bitmap b=data.image(path);if(b!=null)c.drawBitmap(b,null,new RectF(x-r,y-r,x+r,y+r),p);}
  private int rank(String id,boolean first){List<String> seq=GrimoireData.strings(GrimoireData.meta(data.publicScript).optJSONArray(first?"firstNight":"otherNight"));if(seq.isEmpty())seq=first?data.firstNight:data.otherNight;Set<String> active=new HashSet<>(data.scriptIds);for(GrimoireData.Player v:data.players){active.add(v.roleId);active.add(v.perceived);}int rank=0;for(String k:seq){GrimoireData.Role r=data.role(k);if(r==null||!active.contains(k)||(first?r.first:r.other).isEmpty())continue;rank++;if(k.equals(id))return rank;}return 0;}
  /** Physical ivory vote marker on top of the shroud, not obscured by role
   * art. Lower-right placement leaves seat and night-order badges free. */
  private void drawGhostVoteBadge(Canvas c,float x,float y,float r,float size){
   float bx=x+r*.73f,by=y+r*.64f,rad=Math.max(4.2f,size*.105f);p.setShader(null);p.setStyle(Paint.Style.FILL);p.setAlpha(255);p.setColorFilter(null);
   p.setColor(0x9c000000);c.drawCircle(bx,by+rad*.11f,rad*1.07f,p);
   p.setShader(new RadialGradient(bx-rad*.25f,by-rad*.34f,rad*1.3f,new int[]{0xfffffdf2,0xfff2e8d1,0xffcba971},new float[]{0,.72f,1},Shader.TileMode.CLAMP));c.drawCircle(bx,by,rad,p);p.setShader(null);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(.6f,rad*.10f));p.setColor(0xffb18b56);c.drawCircle(bx,by,rad*.90f,p);
   p.setColor(0xff332242);p.setStrokeWidth(Math.max(1.0f,rad*.22f));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);Path check=new Path();if(ghost){check.moveTo(bx-rad*.43f,by-rad*.01f);check.lineTo(bx-rad*.13f,by+rad*.31f);check.lineTo(bx+rad*.47f,by-rad*.35f);}else{check.moveTo(bx-rad*.38f,by-rad*.38f);check.lineTo(bx+rad*.38f,by+rad*.38f);check.moveTo(bx+rad*.38f,by-rad*.38f);check.lineTo(bx-rad*.38f,by+rad*.38f);}c.drawPath(check,p);p.setStrokeCap(Paint.Cap.BUTT);p.setStrokeJoin(Paint.Join.MITER);p.setStyle(Paint.Style.FILL);p.setAlpha(255);
  }
  private void badge(Canvas c,float x,float y,int number,int color,float size){if(number<1)return;float rad=Math.max(6,size*.125f);p.setColorFilter(null);p.setColor(color);c.drawCircle(x,y,rad,p);p.setColor(Color.WHITE);p.setTextSize(Math.max(8,size*.14f));p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);c.drawText(String.valueOf(number),x,y-(p.ascent()+p.descent())/2,p);p.setTextAlign(Paint.Align.LEFT);}
 }
 public static final class Chip extends View {final GrimoireData data;final GrimoireData.Reminder reminder;final int owner,index;final GrimoireData.Role publicRole;int boardVisualSize=0;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final Typeface gothic;Chip(Context c,GrimoireData data,GrimoireData.Reminder r,int o,int i){this(c,data,r,o,i,null);}Chip(Context c,GrimoireData data,GrimoireData.Reminder r,int o,int i,GrimoireData.Role publicRole){super(c);this.data=data;reminder=r;owner=o;index=i;this.publicRole=publicRole;RoleArtwork.watch(this,data,publicRole!=null?publicRole:data.role(r.roleId));gothic=AppTypography.token(c);setLayerType(LAYER_TYPE_SOFTWARE,null);setContentDescription("Reminder "+r.text+"; drag freely or attach to player");setFocusable(true);}@Override public boolean dispatchTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&getParent() instanceof GrimoireBoard&&!((GrimoireBoard)getParent()).reminderTouch(this,getLeft()+e.getX(),getTop()+e.getY()))return false;return super.dispatchTouchEvent(e);}protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(Math.min(x,y),boardVisualSize>0?boardVisualSize/2f:Float.MAX_VALUE)*.88f;if(r<=0)return;p.setStyle(Paint.Style.FILL);p.setColor(0xff101128);p.setShadowLayer(r*.07f,0,r*.07f,0x99000000);c.drawCircle(x,y,r,p);p.clearShadowLayer();c.save();Path clip=new Path();clip.addCircle(x,y,r,Path.Direction.CW);c.clipPath(clip);if(!PhysicalTokenSkin.paint(data,c,p,"reminder",x,y,r)){p.setShader(new RadialGradient(x,y,r,new int[]{0xff1a1b34,0xff101128,0xff090a19},new float[]{0,.72f,1},Shader.TileMode.CLAMP));c.drawCircle(x,y,r,p);p.setShader(null);if(getContext() instanceof MainActivity)((MainActivity)getContext()).textureRound(c,new RectF(x-r,y-r,x+r,y+r),r,0xff101128);}GrimoireData.Role role=publicRole!=null?publicRole:data.role(reminder.roleId);Bitmap art=data.roleArtAt(role,role!=null&&role.evil()?"evil":"good",(int)Math.ceil(r*1.40f));if(art!=null){if(data.grayscaleIcons)p.setColorFilter(MONO);c.drawBitmap(art,null,new RectF(x-r*.70f,y-r*.70f,x+r*.70f,y+r*.70f),p);p.setColorFilter(null);}if(art==null&&role==null){drawCustomLabel(c,x,y,r);c.restore();return;}p.setColor(0xffffffff);p.setTextAlign(Paint.Align.LEFT);p.setTypeface(gothic);p.setTextSize(Math.max(8,r*.35f));String label=reminder.text;Path arc=new Path();arc.addArc(new RectF(x-r*.83f,y-r*.83f,x+r*.83f,y+r*.83f),165,-150);float len=r*.83f*2.618f;while(p.measureText(label)>len&&p.getTextSize()>5)p.setTextSize(p.getTextSize()-.3f);c.drawTextOnPath(label,arc,Math.max(0,(len-p.measureText(label))/2),0,p);c.restore();}
 private String customLabel="";private float customRadius=-1;private android.text.StaticLayout customLayout;
 private void drawCustomLabel(Canvas c,float x,float y,float r){
  String label=reminder.text==null?"":reminder.text.trim();if(label.isEmpty())return;
  if(customLayout==null||customRadius!=r||!label.equals(customLabel)){
   customLabel=label;customRadius=r;int width=Math.max(1,(int)Math.floor(r*1.58f));float height=r*1.21f;
   android.text.TextPaint text=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);text.setColor(0xfffff4df);text.setTypeface(gothic);text.setTextSize(Math.max(5,r*.72f));
   for(int pass=0;pass<40;pass++){
    customLayout=android.text.StaticLayout.Builder.obtain(label,0,label.length(),text,width).setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0,.98f).setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build();
    if(customLayout.getHeight()<=height||text.getTextSize()<=3.5f)break;
    text.setTextSize(Math.max(3.5f,text.getTextSize()*.90f));
   }
  }
  c.save();c.translate(x-customLayout.getWidth()/2f,y-customLayout.getHeight()/2f);customLayout.draw(c);c.restore();
 }
 }
}
