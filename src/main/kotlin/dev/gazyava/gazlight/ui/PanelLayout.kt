package dev.gazyava.gazlight.ui

data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right get() = x + w
    val bottom get() = y + h
    val centerX get() = x + w / 2
    val centerY get() = y + h / 2
    fun contains(px: Int, py: Int) = px in x until right && py in y until bottom
}

class PanelLayout(width: Int, height: Int) {
    val expanded = width >= 500
    val rowHeight = when {
        height >= 450 -> 40
        height >= 300 -> 30
        else -> 26
    }
    private val header = if (height >= 450) 48 else 36
    private val footer = 32
    val rows = ((height - 24 - header - footer - 20) / rowHeight).coerceIn(1, 8)
    private val w = minOf(if (expanded) 860 else 540, width - 24)
    private val h = header + 20 + rows * rowHeight + footer
    val panel = Box((width - w) / 2, maxOf(12, height * 42 / 100 - h / 2), w, h)
    val back = Box(panel.x + 9, panel.y + (header - 22) / 2, 22, 22)
    val settings = Box(panel.right - 31, back.y, 22, 22)
    val category = Box(settings.x - 106, back.y, 100, 22)
    val input = Box(back.right + 8, back.centerY - 5, category.x - back.right - 14, 12)
    val body = Box(panel.x + 2, panel.y + header, w - 4, h - header - footer)
    val list = body.copy(w = if (expanded) body.w * 41 / 100 else body.w)
    val preview = if (expanded) Box(list.right, body.y, body.right - list.right, body.h) else body
    val controls = Box(panel.x + 9, body.bottom + 5, w - 18, 22)

    val starButton = Box(controls.right - 24, controls.y, 24, 22)
    val actionButton = Box(starButton.x - 104, controls.y, 100, 22)
    val previewButton = Box(actionButton.x - 112, controls.y, 108, 22)

    fun row(slot: Int) = Box(list.x + 6, list.y + 19 + slot * rowHeight, list.w - 12, rowHeight - 1)

    fun proposal(count: Int, index: Int) = Box(body.x + 12, body.centerY - count * 11 + 22 * index, body.w - 24, 21)

    fun rowAt(x: Int, y: Int): Int? {
        val slot = (y - list.y - 19) / rowHeight
        return slot.takeIf { it in 0 until rows && row(it).contains(x, y) }
    }

    fun menu(count: Int): Box {
        val width = minOf(272, body.w - 12)
        val height = 28 + count * 23
        return Box(panel.centerX - width / 2, panel.centerY - height / 2, width, height)
    }

    fun option(count: Int, index: Int): Box {
        val menu = menu(count)
        return Box(menu.x + 6, menu.y + 22 + index * 23, menu.w - 12, 22)
    }
}
