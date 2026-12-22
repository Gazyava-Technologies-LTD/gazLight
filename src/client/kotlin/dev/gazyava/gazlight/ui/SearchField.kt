package dev.gazyava.gazlight.ui

import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.PreeditEvent
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

/** EditBox keeps its keyboard, clipboard, narration and IME behavior. The visible run uses our glyph widths. */
internal class SearchField(font: Font, title: Component, private val canvas: GlassCanvas) : EditBox(font, title) {
    var textSize = 14f
    var showCaret = true
    private var anchor = 0
    private var first = 0
    private data class Run(val text: String, val cursor: Int, val width: Int, val size: Float, val density: Float, val end: Int)
    private var run: Run? = null
    private var editing = false
    private var lastMove = System.nanoTime()

    override fun handleCursor(g: GuiGraphicsExtractor) {
        if (showCaret && isHovered) g.requestCursor(CursorTypes.IBEAM)
    }

    override fun setCursorPosition(position: Int) {
        super.setCursorPosition(position)
        lastMove = System.nanoTime()
    }

    override fun setHighlightPos(position: Int) {
        super.setHighlightPos(position)
        anchor = position.coerceIn(0, value.length)
    }

    override fun preeditUpdated(event: PreeditEvent?): Boolean {
        editing = !event?.fullText().isNullOrEmpty()
        return super.preeditUpdated(event)
    }

    private fun width(from: Int, to: Int) = canvas.width(value.substring(from, to), textSize)

    private fun visibleEnd(): Int {
        run?.let {
            if (value == it.text && cursorPosition == it.cursor && width == it.width &&
                textSize == it.size && canvas.density == it.density) return it.end
        }
        val room = (width - 3).coerceAtLeast(1)
        first = first.coerceIn(0, cursorPosition)
        if (first < value.length && value[first].isLowSurrogate()) first = maxOf(0, first - 1)
        while (first < cursorPosition && width(first, cursorPosition) > room) first = value.offsetByCodePoints(first, 1)
        while (first > 0) {
            val earlier = value.offsetByCodePoints(first, -1)
            if (width(earlier, value.length) > room) break
            first = earlier
        }
        var end = value.length
        while (end > cursorPosition && width(first, end) > room) end = value.offsetByCodePoints(end, -1)
        run = Run(value, cursorPosition, width, textSize, canvas.density, end)
        return end
    }

    private fun position(at: Double): Int {
        val end = visibleEnd()
        var i = first
        var left = 0f
        if (at < x && first > 0) return value.offsetByCodePoints(first, -1)
        while (i < end) {
            val next = value.offsetByCodePoints(i, 1)
            val right = width(first, next)
            if (at - x < (left + right) / 2) return i
            i = next
            left = right
        }
        return if (at > x + width && end < value.length) value.offsetByCodePoints(end, 1) else end
    }

    override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
        if (editing) return super.onClick(event, doubleClick)
        val index = position(event.x())
        if (!doubleClick) moveCursorTo(index, event.hasShiftDown()) else {
            var start = index
            var end = index
            while (start > 0 && !value[start - 1].isWhitespace()) start--
            while (end < value.length && !value[end].isWhitespace()) end++
            moveCursorTo(start, false)
            moveCursorTo(end, true)
        }
    }

    override fun onDrag(event: MouseButtonEvent, dx: Double, dy: Double) {
        if (editing) super.onDrag(event, dx, dy) else moveCursorTo(position(event.x()), true)
    }

    override fun extractWidgetRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        if (editing) return super.extractWidgetRenderState(g, mouseX, mouseY, delta)
        val end = visibleEnd()
        val center = y + height / 2f
        val extent = (textSize * 0.59f).roundToInt()
        val cursor = x + width(first, cursorPosition).roundToInt()
        if (anchor != cursorPosition) {
            val edge = x + width(first, anchor.coerceIn(first, end)).roundToInt()
            g.fill(minOf(edge, cursor), center.toInt() - extent, maxOf(edge, cursor), center.toInt() + extent, 0x80538cbd.toInt())
        }
        if (value.isEmpty()) canvas.text(label("search"), x + 2f, center, textSize, dim, width - 2f)
        else canvas.text(value.substring(first, end), x.toFloat(), center, textSize, white, width.toFloat())
        if (showCaret && isFocused && (System.nanoTime() - lastMove) / 550_000_000L % 2 == 0L) {
            g.fill(cursor + 1, center.toInt() - extent, cursor + 1 + maxOf(1, (textSize / 13).roundToInt()),
                center.toInt() + extent, white)
        }
    }
}
