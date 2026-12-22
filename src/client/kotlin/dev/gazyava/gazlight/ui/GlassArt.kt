package dev.gazyava.gazlight.ui

import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RadialGradientPaint
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.RoundRectangle2D
import kotlin.math.roundToInt

internal val white = 0xfffcf9fa.toInt()
internal val secondary = 0xffd0c6ce.toInt()
internal val dim = 0xffb5aab5.toInt()
internal val aqua = 0xff39e1e4.toInt()
internal const val rule = 0x36ffffff

internal enum class Mark { SEARCH, BACK, RETURN, DOWN, STAR, LOGO, LEFT, RIGHT }
private data class Symbol(val mark: Mark, val tint: Int)
private data class ShapeKey(val width: Int, val height: Int, val radius: Int, val fill: Int, val edge: Int)
private data class Surface(val theme: Theme, val modal: Boolean)

internal fun GlassCanvas.mark(mark: Mark, x: Float, y: Float, size: Float, tint: Int) {
    sprite(Symbol(mark, tint), 72, 72, x - size / 2, y - size / 2, size, size) {
        scale(3.0, 3.0)
        color = Color(tint, true)
        stroke = BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = draw(Line2D.Float(x1, y1, x2, y2))
        when (mark) {
            Mark.LOGO, Mark.SEARCH -> {
                if (mark == Mark.LOGO) {
                    paint = GradientPaint(0f, 0f, Color(0xff3adade.toInt()), 23f, 22f, Color(0xff0a9cae.toInt()))
                    fill(RoundRectangle2D.Float(0f, 0f, 24f, 24f, 8f, 8f))
                    stroke = BasicStroke(0.55f)
                    color = Color(0x68ffffff, true)
                    draw(RoundRectangle2D.Float(0.4f, 0.4f, 23.2f, 23.2f, 7.5f, 7.5f))
                    translate(3.0, 3.0)
                    scale(0.75, 0.75)
                    color = Color.WHITE
                    stroke = BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                }
                draw(Ellipse2D.Float(3f, 3f, 13.5f, 13.5f))
                line(14.8f, 14.8f, 21f, 21f)
            }
            Mark.BACK -> {
                line(4f, 12f, 20f, 12f)
                line(4f, 12f, 10f, 6f)
                line(4f, 12f, 10f, 18f)
            }
            Mark.RETURN -> {
                line(20f, 5f, 20f, 13f)
                line(20f, 13f, 4f, 13f)
                line(4f, 13f, 9f, 8f)
                line(4f, 13f, 9f, 18f)
            }
            Mark.DOWN -> {
                line(5f, 9f, 12f, 16f)
                line(12f, 16f, 19f, 9f)
            }
            Mark.STAR -> fillPolygon(intArrayOf(12, 15, 23, 17, 19, 12, 5, 7, 1, 9),
                intArrayOf(1, 8, 9, 14, 22, 18, 22, 14, 9, 8), 10)
            Mark.LEFT, Mark.RIGHT -> {
                val dx = if (mark == Mark.LEFT) -3f else 3f
                line(12f - dx, 5f, 12f + dx, 12f)
                line(12f + dx, 12f, 12f - dx, 19f)
            }
        }
    }
}

internal fun GlassCanvas.pill(box: Box, radius: Float, fill: Int, edge: Int = 0) {
    // Limit the source width for long selection bars. Rasterize the corners at double density.
    val width = (box.w * 2).coerceIn(2, 1500)
    val height = (box.h * 2).coerceIn(2, 500)
    val arc = (4 * radius).roundToInt()
    sprite(ShapeKey(width, height, arc, fill, edge), width, height,
        box.x.toFloat(), box.y.toFloat(), box.w.toFloat(), box.h.toFloat()) {
        val shape = RoundRectangle2D.Float(0.75f, 0.75f, width - 1.5f, height - 1.5f,
            arc * width.toFloat() / (2 * box.w), arc.toFloat())
        color = Color(fill, true)
        fill(shape)
        if (edge != 0) {
            color = Color(edge, true)
            stroke = BasicStroke(1.15f)
            draw(shape)
        }
    }
}

private fun Graphics2D.glow(x: Float, y: Float, radius: Float, rgb: Int) {
    paint = RadialGradientPaint(x, y, radius, floatArrayOf(0f, 1f),
        arrayOf(Color(rgb, true), Color(rgb and 0xffffff, true)))
    fillRect(0, 0, 720, 432)
}

internal fun GlassCanvas.panel(box: Box, theme: Theme, modal: Boolean = false) {
    val dx = box.w / 30f
    val dy = box.h / 18f
    sprite(Surface(theme, modal), 768, 480, box.x - dx, box.y - dy, box.w + dx * 2, box.h + dy * 2) {
        translate(24, 24)
        val arc = if (theme == Theme.NATIVE) 0f else if (modal) 38f else 28f
        val surface = RoundRectangle2D.Float(0f, 0f, 720f, 432f, arc, arc)
        color = Color(0x04000000, true)
        for (i in 1..16) {
            val r = i.toFloat()
            fill(RoundRectangle2D.Float(-r, 6 - r, 720 + 2 * r, 432 + 2 * r, arc + r, arc + r))
        }
        val top = if (modal) theme.top or 0xff000000.toInt() else theme.top
        val bottom = if (modal) theme.bottom or 0xff000000.toInt() else theme.bottom
        paint = GradientPaint(0f, 0f, Color(top, true), 0f, 432f, Color(bottom, true))
        fill(surface)
        if (theme == Theme.GLASS) {
            clip = surface
            glow(444f, -72f, 326f, 0x54b25783)
            glow(714f, 216f, 246f, 0x50c56839)
            glow(210f, 375f, 327f, 0x305e3a72)
            clip = null
        }
        color = Color(0x65000000, true)
        stroke = BasicStroke(2.3f)
        draw(surface)
        color = Color(if (modal) 0x50ffffff else 0x75fff7ff, true)
        stroke = BasicStroke(if (modal) 1.4f else 0.85f)
        draw(surface)
    }
}
