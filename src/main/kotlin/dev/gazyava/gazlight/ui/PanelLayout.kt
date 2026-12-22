package dev.gazyava.gazlight.ui

import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right get() = x + w
    val bottom get() = y + h
    val centerX get() = x + w / 2
    val centerY get() = y + h / 2
    fun contains(px: Int, py: Int) = px in x until right && py in y until bottom
    fun inset(dx: Int, dy: Int = dx) = Box(x + dx, y + dy, w - 2 * dx, h - 2 * dy)
}

/** Dimensions are in Minecraft GUI units. Both views use the same seven-slot viewport when space permits. */
class PanelLayout(width: Int, height: Int, val detail: Boolean = false) {
    val expanded = detail && width >= 500
    private val preferred = (width * if (expanded) 0.718f else 0.681f).roundToInt()
    private val w = minOf(width - 24, (height * 1.4f).roundToInt().coerceAtLeast(390), preferred.coerceIn(406, 1080))
    val unit = (w / if (expanded) 569f else 540f).coerceAtLeast(0.82f)
    fun size(value: Float) = (value * unit).roundToInt().coerceAtLeast(1)
    private fun s(value: Int) = size(value.toFloat())
    val rowHeight = s(30)
    private val top = s(if (expanded) 44 else 40)
    private val footer = s(if (expanded) 37 else 34)
    private val section = s(29)
    private val bottom = s(if (expanded) 23 else 12)
    val rows = ((height - 24 - top - footer - section - bottom) / rowHeight).coerceIn(1, 7)
    private val h = top + section + rows * rowHeight + bottom + footer
    val panel = Box((width - w) / 2, ((height * 0.475f).roundToInt() - h / 2).coerceAtLeast(12), w, h)
    // Merge consecutive scanlines with the same inset. The background stops inside the glass rim.
    val glass: List<Box> = buildList {
        val radius = s(11)
        var top = 0
        var inset = radius
        for (y in 0..radius) {
            val dy = (radius - y - 0.5).coerceAtLeast(0.0)
            val next = (radius - sqrt(radius * radius - dy * dy)).roundToInt()
            if (next != inset) {
                if (y > top) {
                    add(Box(panel.x + inset, panel.y + top, panel.w - 2 * inset, y - top))
                    add(Box(panel.x + inset, panel.bottom - y, panel.w - 2 * inset, y - top))
                }
                top = y
                inset = next
            }
        }
        add(Box(panel.x, panel.y + top, panel.w, panel.h - 2 * top))
    }
    val header = Box(panel.x, panel.y, w, top)
    val body = Box(panel.x, header.bottom, w, h - top - footer)
    val list = body.copy(w = if (expanded) (body.w * 0.412f).roundToInt() else body.w)
    val preview = if (expanded) Box(list.right, body.y, body.right - list.right, body.h) else body
    val controls = Box(panel.x, body.bottom, w, footer)
    val back = Box(header.x + s(12), header.centerY - s(12), s(24), s(24))
    val category = if (detail) Box(header.right - s(133), header.centerY - s(13), s(122), s(26))
        else Box(list.x + s(10), list.y + s(2), minOf(list.w / 2, s(145)), section - s(3))
    val input = Box(back.right + s(5), header.y + s(5),
        (if (detail) category.x - s(10) else header.right - s(15)) - back.right - s(5), header.h - s(10))
    val actionButton = Box(controls.right - s(122), controls.y, s(115), footer)
    val previewButton = Box(actionButton.x - s(90), controls.y, s(86), footer)
    val settings = Box(controls.x + s(8), controls.y, minOf(s(100), previewButton.x - controls.x - s(12)), footer)

    fun row(slot: Int): Box {
        val margin = s(if (expanded) 11 else 9)
        return Box(list.x + margin, list.y + section + slot * rowHeight, list.w - margin - s(8), rowHeight - 1)
    }

    fun rowAt(x: Int, y: Int): Int? {
        val slot = (y - list.y - section) / rowHeight
        return slot.takeIf { it in 0 until rows && row(it).contains(x, y) }
    }

    fun proposal(count: Int, index: Int): Box {
        val height = minOf(rowHeight, (body.h - s(44)) / count)
        return Box(body.x + s(12), body.centerY - count * height / 2 + height * index, body.w - s(24), height)
    }

    private val optionHeight = minOf(s(29), (h - s(48)) / 6)
    fun menu(count: Int): Box {
        val width = minOf(s(292), body.w - s(16))
        val height = s(42) + count * optionHeight
        return Box(panel.centerX - width / 2, panel.centerY - height / 2, width, height)
    }

    fun option(count: Int, index: Int): Box {
        val menu = menu(count)
        return Box(menu.x + s(7), menu.y + s(34) + index * optionHeight, menu.w - s(14), optionHeight)
    }
}
