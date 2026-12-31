package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Original hand-authored woodcut vector motifs, migrated without tracing or resampling.
 * All coordinates, stroke widths, tint/alpha and draw order remain identical. */
object InfoEngraving {
    private const val WASH = 0x11eed9ae
    private const val INK = 0x48eed9ae
    private const val DETAIL = 0x2ce8d2a6
    private const val DARK = 0x33100813

    private fun stroke(c: Canvas, p: Paint, path: Path, width: Float, color: Int) {
        p.style = Paint.Style.STROKE
        p.color = color
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        c.drawPath(path, p)
    }
    private fun fill(c: Canvas, p: Paint, path: Path, color: Int) {
        p.style = Paint.Style.FILL
        p.color = color
        c.drawPath(path, p)
    }
    private fun line(x: Float, y: Float, vararg q: Float) = Path().apply {
        moveTo(x, y)
        var i = 0
        while (i + 1 < q.size) { lineTo(q[i], q[i + 1]); i += 2 }
    }
    private fun circle(c: Canvas, p: Paint, x: Float, y: Float, r: Float, width: Float, color: Int) {
        p.color = color
        p.style = if (width > 0f) Paint.Style.STROKE else Paint.Style.FILL
        p.strokeWidth = width
        c.drawCircle(x,y,r,p)
    }
    private fun hatch(c: Canvas, p: Paint, region: Path, step: Float, angle: Float) {
        c.save()
        c.clipPath(region)
        c.rotate(angle)
        p.style = Paint.Style.STROKE
        p.color = DETAIL
        p.strokeWidth = .006f
        // Maintain the original iterative float accumulation; do not recalculate each x.
        var x = -1.5f
        while (x < 1.5f) { c.drawLine(x,-1.6f,x,1.6f,p);x+=step }
        c.restore()
    }

    private fun eye(c: Canvas, p: Paint, x: Float, y: Float, s: Float, brow: Boolean) {
        c.save();c.translate(x,y);c.scale(s,s)
        val almond = Path().apply {
            moveTo(-.52f,.04f)
            cubicTo(-.34f,-.06f,-.25f,-.23f,.01f,-.22f)
            cubicTo(.24f,-.23f,.40f,-.08f,.53f,-.005f)
            cubicTo(.36f,.10f,.18f,.20f,-.025f,.19f)
            cubicTo(-.25f,.18f,-.40f,.09f,-.52f,.04f)
            close()
        }
        fill(c,p,almond,WASH);stroke(c,p,almond,.024f,INK)
        c.save();c.clipPath(almond)
        circle(c,p,.025f,-.025f,.169f,.019f,INK)
        circle(c,p,.025f,-.025f,.079f,0f,INK)
        for(i in 0 until 32){
            val a=i*Math.PI/16
            val a1=if(i%3==0).090f else .118f
            val a2=.15f
            stroke(c,p,line(.025f+cos(a).toFloat()*a1,-.025f+sin(a).toFloat()*a1,
                .025f+cos(a).toFloat()*a2,-.025f+sin(a).toFloat()*a2),if(i%4==0).009f else .0055f,DETAIL)
        }
        circle(c,p,-.016f,-.069f,.027f,0f,0x65eed9ae)
        c.restore()
        val lid=Path().apply { moveTo(-.52f,.04f);cubicTo(-.26f,-.29f,.13f,-.29f,.53f,-.005f) }
        stroke(c,p,lid,.014f,INK)
        val fold=Path().apply { moveTo(-.44f,-.095f);cubicTo(-.22f,-.32f,.18f,-.32f,.42f,-.14f) }
        stroke(c,p,fold,.011f,DETAIL)
        val lower=Path().apply { moveTo(-.42f,.12f);cubicTo(-.16f,.30f,.18f,.27f,.43f,.075f) }
        stroke(c,p,lower,.010f,DETAIL)
        for(i in 0 until 9){
            val q=-.40f+i*.099f
            val yy=-.185f+(q*q*.56f)
            stroke(c,p,line(q,yy,q-.025f,yy-.04f),.0065f,DETAIL)
        }
        if(brow){
            val arch=Path().apply {
                moveTo(-.56f,-.26f);cubicTo(-.30f,-.51f,.05f,-.46f,.50f,-.25f)
                cubicTo(.18f,-.39f,-.25f,-.37f,-.56f,-.26f);close()
            }
            fill(c,p,arch,INK);hatch(c,p,arch,.035f,30f)
        }
        c.restore()
    }

    private fun hand(c: Canvas, p: Paint, x: Float, y: Float, angle: Float, mirror: Boolean) {
        c.save();c.translate(x,y);c.rotate(angle);c.scale(if(mirror)-.8f else .8f,.8f)
        val hand=Path().apply {
            moveTo(-.16f,.54f)
            cubicTo(-.21f,.37f,-.35f,.25f,-.43f,.10f)
            cubicTo(-.48f,.005f,-.44f,-.065f,-.39f,-.085f)
            cubicTo(-.35f,-.095f,-.30f,-.03f,-.25f,.04f)
            cubicTo(-.22f,.09f,-.18f,.09f,-.16f,.045f)
            cubicTo(-.18f,-.06f,-.245f,-.37f,-.25f,-.48f)
            cubicTo(-.256f,-.57f,-.19f,-.61f,-.15f,-.56f)
            cubicTo(-.10f,-.47f,-.07f,-.32f,-.035f,-.17f)
            cubicTo(-.01f,-.30f,-.021f,-.54f,.015f,-.65f)
            cubicTo(.043f,-.74f,.115f,-.72f,.135f,-.64f)
            cubicTo(.161f,-.52f,.105f,-.25f,.13f,-.16f)
            cubicTo(.17f,-.33f,.213f,-.48f,.257f,-.55f)
            cubicTo(.306f,-.61f,.37f,-.58f,.366f,-.50f)
            cubicTo(.345f,-.34f,.27f,-.14f,.245f,-.06f)
            cubicTo(.30f,-.13f,.385f,-.31f,.43f,-.315f)
            cubicTo(.478f,-.33f,.505f,-.276f,.485f,-.216f)
            cubicTo(.45f,-.115f,.38f,-.012f,.335f,.10f)
            cubicTo(.285f,.23f,.245f,.37f,.23f,.54f)
            close()
        }
        fill(c,p,hand,WASH);hatch(c,p,hand,.052f,-30f);stroke(c,p,hand,.023f,INK)
        val palm=Path().apply {
            moveTo(-.18f,.07f);cubicTo(-.01f,.08f,.055f,.21f,.052f,.40f)
            moveTo(-.07f,.08f);cubicTo(.09f,-.01f,.23f,.07f,.245f,.17f)
            moveTo(-.095f,-.02f);cubicTo(.035f,.03f,.12f,-.035f,.17f,-.045f)
        }
        stroke(c,p,palm,.012f,INK)
        val creases=Path().apply {
            moveTo(-.226f,-.37f);quadTo(-.17f,-.40f,-.123f,-.37f)
            moveTo(-.026f,-.39f);quadTo(.056f,-.42f,.126f,-.39f)
            moveTo(.196f,-.32f);quadTo(.262f,-.34f,.312f,-.31f)
            moveTo(.346f,-.13f);quadTo(.39f,-.16f,.429f,-.12f)
        }
        stroke(c,p,creases,.010f,DETAIL)
        val cuff=line(-.18f,.53f,-.216f,.64f,-.23f,.73f,.27f,.73f,.26f,.64f,.23f,.53f)
        cuff.close();fill(c,p,cuff,DARK);stroke(c,p,cuff,.024f,INK)
        stroke(c,p,line(-.19f,.625f,.25f,.625f),.010f,DETAIL)
        for(i in 0 until 7){
            val q=-.17f+i*.06f
            val d=line(q,.66f,q+.023f,.636f,q+.046f,.66f,q+.023f,.688f)
            d.close();stroke(c,p,d,.006f,DETAIL)
        }
        c.restore()
    }

    private fun horns(c: Canvas, p: Paint) {
        for(i in -1..1 step 2){
            c.save();c.scale(i.toFloat(),1f)
            val horn=Path().apply {
                moveTo(.15f,.18f);cubicTo(.49f,.02f,.67f,-.18f,.52f,-.58f)
                cubicTo(.81f,-.27f,.68f,.14f,.36f,.35f)
                cubicTo(.28f,.36f,.20f,.29f,.15f,.18f);close()
            }
            fill(c,p,horn,WASH);hatch(c,p,horn,.045f,-60f);stroke(c,p,horn,.025f,INK)
            val ridge=Path().apply {moveTo(.19f,.19f);cubicTo(.51f,.01f,.64f,-.18f,.52f,-.58f)}
            stroke(c,p,ridge,.011f,DETAIL);c.restore()
        }
        eye(c,p,0f,.05f,.85f,false)
    }
    private fun compass(c: Canvas, p: Paint) {
        circle(c,p,0f,0f,.43f,.012f,DETAIL);circle(c,p,0f,0f,.32f,.017f,INK)
        for(i in 0 until 16){
            c.save();c.rotate(i*22.5f)
            val t=if(i%4==0).72f else if(i%2==0).58f else .49f
            val ray=line(0f,-t,.045f,-.32f,0f,-.37f,-.045f,-.32f)
            ray.close();fill(c,p,ray,if(i%2==0)INK else DETAIL);c.restore()
        }
        circle(c,p,0f,0f,.19f,.018f,INK);circle(c,p,0f,0f,.055f,0f,INK)
    }

    @JvmStatic fun draw(c: Canvas, p: Paint, phrase: String) {
        val s=phrase.lowercase(Locale.ROOT)
        when {
            s.contains("not in play") -> {eye(c,p,-.47f,-.04f,.84f,true);eye(c,p,.47f,-.04f,.84f,true)}
            s.contains("selected you")||s.contains("vote")||s.contains("nominate") -> {hand(c,p,-.35f,.01f,-14f,false);hand(c,p,.35f,.01f,14f,true)}
            s.contains("player is")||s=="you are" -> {
                eye(c,p,0f,-.11f,1.37f,true)
                circle(c,p,0f,.43f,.078f,.015f,INK);circle(c,p,0f,.64f,.039f,.010f,DETAIL)
            }
            s.contains("demon")||s.contains("minions") -> horns(c,p)
            else -> compass(c,p)
        }
        p.style=Paint.Style.FILL
        p.alpha=255
    }
}
