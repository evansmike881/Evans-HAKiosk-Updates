package com.evans.hakiosk

class EscapeGesture {
    private var count = 0
    private var first = 0L
    fun reset() { count = 0 }
    fun tap(x: Float, y: Float, width: Int, height: Int, size: Int, corner: String, now: Long): Boolean {
        val horizontal = if (corner.endsWith("left")) x >= 0 && x < size else x >= width - size && x < width
        val vertical = if (corner.startsWith("top")) y >= 0 && y < size else y >= height - size && y < height
        if (!horizontal || !vertical) { reset(); return false }
        if (count == 0) { first = now; count = 1; return false }
        if (now - first >= 3000) { first = now; count = 1; return false }
        count++
        if (count >= 5) { reset(); return true }
        return false
    }
}
