package com.pocketgrimoire.v2.nativeapp

import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.Drawable

/**
 * Hand-authored native outline glyphs supplementing the Lucide resources.
 * Exact same 24-unit viewbox, rounded caps/joins, stroke widths and paths.
 * Path is built once; draw performs only transform and stroke.
 */
class OutlineUiGlyph private constructor(
    private val path:Path,color:Int,private val size:Int,width:Float
):Drawable(){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var tint=ColorStateList.valueOf(color)
    private var opacityAlpha=255
    init{
        paint.style=Paint.Style.STROKE;paint.strokeWidth=width
        paint.strokeCap=Paint.Cap.ROUND;paint.strokeJoin=Paint.Join.ROUND;updateInk()
    }
    companion object {
        @JvmStatic fun create(name:String,color:Int,size:Int):OutlineUiGlyph?{
            val p=Path();var sw=2f
            when(name){
                "arrow-up"->{line(p,12f,20f,12f,4f,6f,10f);line(p,12f,4f,18f,10f);}
                "arrow-down"->{line(p,12f,4f,12f,20f,6f,14f);line(p,12f,20f,18f,14f);}
                "arrow-left-right"->{line(p,3f,7f,21f,7f,17f,3f);line(p,21f,7f,17f,11f);line(p,21f,17f,3f,17f,7f,13f);line(p,3f,17f,7f,21f);}
                "external-link"->{p.moveTo(13f,4f);p.lineTo(20f,4f);p.lineTo(20f,11f);line(p,20f,4f,11f,13f);p.moveTo(10f,6f);p.lineTo(5f,6f);p.quadTo(3f,6f,3f,8f);p.lineTo(3f,19f);p.quadTo(3f,21f,5f,21f);p.lineTo(16f,21f);p.quadTo(18f,21f,18f,19f);p.lineTo(18f,14f);}
                "chat"->{p.moveTo(5f,4f);p.lineTo(19f,4f);p.quadTo(21f,4f,21f,6f);p.lineTo(21f,15f);p.quadTo(21f,17f,19f,17f);p.lineTo(9f,17f);p.lineTo(3f,21f);p.lineTo(3f,6f);p.quadTo(3f,4f,5f,4f);p.close();line(p,7f,9f,17f,9f);line(p,7f,13f,14f,13f);}
                "heart"->{heart(p);}
                "heart-check"->{heart(p);line(p,8.5f,12f,11f,14.4f,15.8f,9.6f);}
                "heart-crack"->{heart(p);line(p,12f,6f,9f,11f,13f,13f,10.5f,17f);}
                "layers"->{line(p,12f,3f,22f,8.5f,12f,14f,2f,8.5f,12f,3f);line(p,2f,12.5f,12f,18f,22f,12.5f);line(p,2f,16.5f,12f,22f,22f,16.5f);}
                "shield-alert"->{p.moveTo(12f,2.5f);p.lineTo(20f,6f);p.lineTo(20f,12f);p.cubicTo(20f,17f,16f,20f,12f,22f);p.cubicTo(8f,20f,4f,17f,4f,12f);p.lineTo(4f,6f);p.close();line(p,12f,7f,12f,12.5f);line(p,12f,16f,12f,16.2f);}
                "wifi"->{p.moveTo(2.5f,9f);p.cubicTo(7.8f,3.6f,16.2f,3.6f,21.5f,9f);p.moveTo(6f,12.8f);p.cubicTo(9.3f,9.5f,14.7f,9.5f,18f,12.8f);p.moveTo(9.5f,16.4f);p.quadTo(12f,13.9f,14.5f,16.4f);p.addCircle(12f,20f,0.35f,Path.Direction.CW);}
                "tag"->{p.moveTo(3f,4f);p.lineTo(12f,4f);p.lineTo(21f,13f);p.quadTo(22f,14f,21f,15f);p.lineTo(15f,21f);p.quadTo(14f,22f,13f,21f);p.lineTo(3f,11f);p.close();p.addCircle(7.5f,8.5f,1f,Path.Direction.CW);}
                "move"->{line(p,12f,3f,12f,21f);line(p,9.5f,5.5f,12f,3f,14.5f,5.5f);line(p,9.5f,18.5f,12f,21f,14.5f,18.5f);line(p,3f,12f,21f,12f);line(p,5.5f,9.5f,3f,12f,5.5f,14.5f);line(p,18.5f,9.5f,21f,12f,18.5f,14.5f);}
                "circle-x"->{p.addCircle(12f,12f,9f,Path.Direction.CW);line(p,9f,9f,15f,15f);line(p,15f,9f,9f,15f);}
                "grip-horizontal"->{for(y in intArrayOf(9,15))for(x in intArrayOf(6,12,18))p.addCircle(x.toFloat(),y.toFloat(),.6f,Path.Direction.CW);sw=1.8f;}
                "sort"->{line(p,3f,5f,21f,5f);line(p,3f,10f,16f,10f);line(p,3f,15f,11f,15f);line(p,3f,20f,6f,20f);}
                "sort-by-alpha"->{line(p,3f,10f,6.5f,3f,10f,10f);line(p,4.6f,7f,8.4f,7f);line(p,3f,14f,10f,14f,3f,21f,10f,21f);line(p,17f,4f,17f,20f,13.5f,16.5f);line(p,17f,20f,20.5f,16.5f);sw=1.7f;}
                "trending-up"->{line(p,3f,17f,9f,11f,13f,15f,21f,7f);line(p,15f,7f,21f,7f,21f,13f);}
                "save"->{p.moveTo(4f,3f);p.lineTo(17f,3f);p.lineTo(21f,7f);p.lineTo(21f,20f);p.quadTo(21f,21f,20f,21f);p.lineTo(4f,21f);p.quadTo(3f,21f,3f,20f);p.lineTo(3f,4f);p.quadTo(3f,3f,4f,3f);p.close();line(p,7f,3f,7f,9f,16f,9f,16f,3f);line(p,7f,21f,7f,14f,17f,14f,17f,21f);}
                "book-stack"->{p.moveTo(8f,3f);p.lineTo(19f,3f);p.quadTo(21f,3f,21f,5f);p.lineTo(21f,17f);p.quadTo(21f,19f,19f,19f);p.lineTo(9f,19f);p.quadTo(7f,19f,7f,17f);p.lineTo(7f,5f);p.quadTo(7f,3f,8f,3f);p.close();p.moveTo(4f,7f);p.quadTo(3f,7f,3f,9f);p.lineTo(3f,20f);p.quadTo(3f,21f,5f,21f);p.lineTo(16f,21f);line(p,11f,7f,17f,7f);line(p,11f,11f,17f,11f);line(p,11f,15f,15f,15f);sw=1.8f;}
                "saved-list-standard"->{for(y in intArrayOf(4,14)){p.addRoundRect(3f,y.toFloat(),9f,(y+6).toFloat(),1f,1f,Path.Direction.CW);line(p,12f,y+1f,21f,y+1f);line(p,12f,y+5f,18f,y+5f)};sw=1.8f}
                "saved-list-large"->{p.addRoundRect(3f,4f,11f,20f,1f,1f,Path.Direction.CW);line(p,14f,7f,21f,7f);line(p,14f,12f,21f,12f);line(p,14f,17f,19f,17f);sw=1.8f}
                "grid-dense"->{for(y in intArrayOf(3,10,17))for(x in intArrayOf(3,10,17))p.addRoundRect(x.toFloat(),y.toFloat(),(x+4).toFloat(),(y+4).toFloat(),.45f,.45f,Path.Direction.CW);sw=1.55f;}
                "grimoire-book"->{p.moveTo(6.5f,3f);p.lineTo(18.5f,3f);p.quadTo(20f,3f,20f,4.5f);p.lineTo(20f,18f);p.lineTo(6.5f,18f);p.cubicTo(3.1f,18f,3.1f,23f,6.5f,23f);p.lineTo(20f,23f);p.moveTo(6.5f,3f);p.quadTo(4f,3f,4f,5.5f);p.lineTo(4f,20.5f);line(p,8f,3f,8f,18f);line(p,20f,18f,20f,20.5f,7.5f,20.5f);p.moveTo(14f,6.7f);p.quadTo(14.6f,9.7f,17.4f,10.5f);p.quadTo(14.6f,11.3f,14f,14.3f);p.quadTo(13.4f,11.3f,10.6f,10.5f);p.quadTo(13.4f,9.7f,14f,6.7f);p.close();sw=1.55f;}
                else->return null
            }
            return OutlineUiGlyph(p,color,size,sw)
        }
        private fun line(p:Path,vararg coords:Float){p.moveTo(coords[0],coords[1]);for(i in 2 until coords.size step 2)p.lineTo(coords[i],coords[i+1])}
        private fun heart(p:Path){p.moveTo(12f,20.5f);p.cubicTo(10f,19f,3f,14.3f,3f,8.9f);p.cubicTo(3f,3.2f,8.8f,2.3f,12f,6.2f);p.cubicTo(15.2f,2.3f,21f,3.2f,21f,8.9f);p.cubicTo(21f,14.3f,14f,19f,12f,20.5f);p.close();}
    }
    private fun updateInk(){
        val color=tint.getColorForState(state,tint.defaultColor)
        paint.color=color;paint.alpha=Math.round(Color.alpha(color)*opacityAlpha/255f);invalidateSelf()
    }
    override fun draw(c:Canvas){
        val b=bounds;if(b.isEmpty)return
        val z=minOf(b.width(),b.height())/24f
        val n=c.save();c.translate(b.exactCenterX()-12*z,b.exactCenterY()-12*z);c.scale(z,z);c.drawPath(path,paint);c.restoreToCount(n)
    }
    override fun setAlpha(a:Int){opacityAlpha=a.coerceIn(0,255);updateInk()}
    override fun getAlpha()=opacityAlpha
    override fun setColorFilter(filter:ColorFilter?){paint.colorFilter=filter;invalidateSelf()}
    override fun setTintList(colors:ColorStateList?){tint=colors?:ColorStateList.valueOf(Color.WHITE);updateInk()}
    override fun isStateful()=tint.isStateful
    override fun onStateChange(state:IntArray):Boolean{updateInk();return true}
    @Suppress("DEPRECATION")
    override fun getOpacity()=PixelFormat.TRANSLUCENT
    override fun getIntrinsicWidth()=size
    override fun getIntrinsicHeight()=size
}
