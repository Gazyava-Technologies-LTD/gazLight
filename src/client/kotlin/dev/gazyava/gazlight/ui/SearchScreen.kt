package dev.gazyava.gazlight.ui

import com.mojang.blaze3d.platform.InputConstants
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemSnapshot
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

private const val ROW = 26
private const val HEADER = 54
private const val FOOTER = 30
private val ink = 0xff0e0b14.toInt()
private val text = 0xfffff5ed.toInt()
private val muted = 0xffd4c6cf.toInt()
private val mint = 0xff89e9da.toInt()

class SearchScreen internal constructor(
    private val snapshot: () -> ItemSnapshot,
    private val icon: (String) -> ItemStack?,
    private val liveMenu: Boolean,
    private val restore: () -> Unit
) : Screen(Component.translatable("gazlight.search")) {
    private val icons = mutableMapOf<String, ItemStack>()
    private val field = EditBox(font, title)
    private var state = ItemSnapshot()
    private var hits = emptyList<ItemHit>()
    private var selected = 0
    private var first = 0
    val selectedItem: ItemHit? get() = hits.getOrNull(selected)

    private val panelWidth get() = minOf(460, width - 24)
    private val rows get() = ((height - 24 - HEADER - FOOTER) / ROW).coerceIn(1, 8)
    private val panelHeight get() = HEADER + rows * ROW + FOOTER
    private val left get() = (width - panelWidth) / 2
    private val right get() = left + panelWidth
    private val top get() = maxOf(12, height * 42 / 100 - panelHeight / 2)
    private val listTop get() = top + HEADER

    override fun init() {
        field.setMaxLength(128)
        field.setBordered(false)
        field.setCanLoseFocus(false)
        field.setTextColor(text)
        field.setHint(title)
        field.setResponder { filter() }
        addRenderableWidget(field)
        repositionElements()
        tick()
    }

    override fun repositionElements() {
        field.x = left + 36
        field.y = top + 14
        field.setSize(panelWidth - 48, 12)
        move(0)
    }

    override fun setInitialFocus() = setInitialFocus(field)
    override fun isPauseScreen() = !liveMenu && minecraft.hasSingleplayerServer()
    override fun onClose() = restore()

    override fun tick() {
        val updated = snapshot()
        if (state !== updated) {
            state = updated
            icons.clear()
            filter()
        }
    }

    private fun filter() {
        hits = state.index?.filter(field.value).orEmpty()
        selected = 0
        first = 0
    }

    private fun move(delta: Int) {
        selected = (selected + delta).coerceIn(0, maxOf(0, hits.lastIndex))
        first = first.coerceIn(maxOf(0, selected - rows + 1), selected)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        when (event.key()) {
            InputConstants.KEY_UP -> move(-1)
            InputConstants.KEY_DOWN -> move(1)
            else -> return super.keyPressed(event)
        }
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, dx: Double, dy: Double): Boolean {
        if (dy == 0.0) return false
        move(if (dy > 0) -1 else 1)
        return true
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val x = event.x().toInt()
        val y = event.y().toInt()
        if (event.button() == 0 && x in left + 8 until right - 8 && y in listTop until listTop + rows * ROW) {
            val row = first + (y - listTop) / ROW
            if (row in hits.indices) move(row - selected)
            return true
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun getNarrationMessage(): Component =
        selectedItem?.let { title.copy().append(" " + it.title) } ?: title

    override fun extractBackground(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        if (minecraft.level == null) extractPanorama(g, delta)
        g.fill(0, 0, width, height, 0x54130d20)
    }

    override fun extractRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        val bottom = top + panelHeight
        g.fill(left + 3, top + 5, right + 3, bottom + 5, 0x60000000)
        g.fillGradient(left, top, right, bottom, 0xf137212a.toInt(), 0xf1171825.toInt())
        g.bevel(left, top, right, bottom)
        g.fill(left + 2, top + 34, right - 2, top + 35, 0x32ffffff)
        g.slot(left + 9, top + 7, 0xff4a3e49.toInt())
        val x = left + 14
        val y = top + 12
        g.fill(x, y, x + 8, y + 8, mint)
        g.fill(x + 2, y + 2, x + 6, y + 6, 0xff4a3e49.toInt())
        for (i in 7..10) g.fill(x + i, y + i, x + i + 2, y + i + 2, mint)
        val heading = if (state.failed) "gazlight.failed" else "gazlight.items"
        g.text(font, Component.translatable(heading), left + 14, top + 41, muted)
        val count = if (hits.isEmpty()) "0" else "${selected + 1} / ${hits.size}"
        g.text(font, count, right - 14 - font.width(count), top + 41, muted)

        if (hits.isEmpty() && !state.failed) {
            val key = if (state.index == null) "gazlight.loading" else "gazlight.empty"
            g.centeredText(font, Component.translatable(key), width / 2, listTop + rows * ROW / 2 - 4, muted)
        }
        for (row in first until minOf(first + rows, hits.size)) {
            val hit = hits[row]
            val rowY = listTop + (row - first) * ROW
            if (row == selected) {
                g.fill(left + 8, rowY, right - 8, rowY + ROW - 1, 0x24ffffff)
                g.fill(left + 8, rowY, left + 10, rowY + ROW - 1, mint)
            }
            g.slot(left + 14, rowY + 2, 0xff39313f.toInt())
            val stack = if (minecraft.level == null) null else icons[hit.id]
                ?: icon(hit.id)?.also { icons[hit.id] = it }
            if (stack != null) g.item(stack, left + 17, rowY + 5)
            else g.centeredText(font, (row - first + 1).toString(), left + 25, rowY + 9, mint)
            val available = panelWidth - 58
            val showId = font.width(hit.title) + 10 + font.width(hit.id) <= available
            val label = if (font.width(hit.title) <= available) hit.title
                else font.plainSubstrByWidth(hit.title, available - font.width("…")) + "…"
            g.text(font, label, left + 42, rowY + 9, text)
            if (showId) g.text(font, hit.id, right - 16 - font.width(hit.id), rowY + 9, muted)
        }
        g.fill(left + 2, bottom - 27, right - 2, bottom - 26, 0x32ffffff)
        val footer = bottom - 17
        g.text(font, "↑↓", left + 14, footer, mint)
        g.text(font, Component.translatable("gazlight.navigate"), left + 32, footer, muted)
        val close = Component.translatable("gazlight.close")
        g.text(font, "Esc", right - 38 - font.width(close), footer, mint)
        g.text(font, close, right - 14 - font.width(close), footer, muted)
        super.extractRenderState(g, mouseX, mouseY, delta)
    }

    private fun GuiGraphicsExtractor.slot(x: Int, y: Int, color: Int) {
        fill(x, y, x + 22, y + 22, ink)
        fill(x + 1, y + 1, x + 21, y + 21, color)
        bevel(x + 1, y + 1, x + 21, y + 21)
    }

    private fun GuiGraphicsExtractor.bevel(x: Int, y: Int, endX: Int, endY: Int) {
        fill(x, y, endX, y + 1, 0x4affffff)
        fill(x, y + 1, x + 1, endY, 0x30ffffff)
        fill(x + 1, endY - 2, endX, endY, 0x70000000)
        fill(endX - 2, y + 1, endX, endY - 2, 0x5c000000)
    }
}
