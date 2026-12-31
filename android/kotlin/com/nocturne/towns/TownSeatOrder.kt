package com.nocturne.towns

import java.util.Collections
import java.util.UUID

/** Host-local coordinate samples remain private; only the clockwise seat IDs
 * cross the public boundary. Exact original quantization and tie-break order. */
object TownSeatOrder {
    @JvmRecord data class Point(val peerId: UUID?, val x: Double, val y: Double)

    @JvmStatic
    fun clockwise(points: List<Point?>?, previous: List<UUID?>?): List<UUID> {
        if (points == null || previous == null) throw NullPointerException()
        if (points.size > 40) throw IllegalArgumentException("Too many seats")
        val prior = LinkedHashMap<UUID, Int>()
        for (id in previous) if (id != null && !prior.containsKey(id)) prior[id] = prior.size
        val count = points.size
        val angles = HashMap<UUID, Long>()
        val fallback = HashMap<UUID, Int>()
        val result = ArrayList<UUID>()
        for ((i, point) in points.withIndex()) {
            val pt = point ?: throw NullPointerException()
            val id = pt.peerId ?: throw NullPointerException()
            if (angles.containsKey(id)) throw IllegalArgumentException("Duplicate seat")
            val stable = prior[id] ?: i
            fallback[id] = stable
            val x = pt.x - .5
            val y = pt.y - .5
            var angle = if (!x.isFinite() || !y.isFinite() || Math.hypot(x, y) < .035) {
                2 * Math.PI * (if (count == 0) 0 else stable % count) / Math.max(1, count).toDouble()
            } else {
                Math.atan2(y, x) + Math.PI / 2
            }
            if (angle < 0) angle += 2 * Math.PI
            if (angle >= 2 * Math.PI) angle -= 2 * Math.PI
            var q = Math.round(angle * 1_000_000.0)
            if (q >= Math.round(2 * Math.PI * 1_000_000.0)) q = 0
            angles[id] = q
            result.add(id)
        }
        result.sortWith(Comparator { a, b ->
            val ap = angles.getValue(a).compareTo(angles.getValue(b))
            if (ap != 0) ap else {
                val order = fallback.getValue(a).compareTo(fallback.getValue(b))
                if (order != 0) order else a.toString().compareTo(b.toString())
            }
        })
        return Collections.unmodifiableList(result)
    }

    @JvmStatic
    fun defaultPoint(i: Int, count: Int, mode: String?): DoubleArray {
        if (count <= 0 || i < 0 || i >= count) return doubleArrayOf(Double.NaN, Double.NaN)
        if (mode == "columns") {
            val rows = (count + 1) / 2
            val c = i / rows
            val r = i % rows
            val len = if (c == 0) rows else count - rows
            return doubleArrayOf(if (c == 0) .18 else .82, if (len < 2) .5 else .12 + r * .76 / (len - 1.0))
        }
        val a = if (mode == "horseshoe") Math.toRadians(132 + (if (count < 2) .5 else i.toDouble() / (count - 1)) * 276)
            else -Math.PI / 2 + 2 * Math.PI * i / count
        return doubleArrayOf(.5 + .40 * Math.cos(a), .5 + .40 * Math.sin(a))
    }
}
