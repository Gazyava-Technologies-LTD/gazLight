package dev.gazyava.gazlight.ui

import com.mojang.blaze3d.platform.cursor.CursorTypes
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemSnapshot
import dev.gazyava.gazlight.search.Route
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import kotlin.math.roundToInt

internal data class Preview(val hit: ItemHit, val stack: ItemStack?, val count: Int?)

internal class PanelPainter(private val preferences: Preferences) {
    val canvas = GlassCanvas()
    private val theme get() = preferences.theme
    private val accent get() = theme.accent
    private lateinit var ui: PanelLayout
    private lateinit var g: GuiGraphicsExtractor
    private var mouseX = 0
    private var mouseY = 0
    private var frameMs = 0L
    private var selection = Motion()
    private var scrollbar = Motion()
    private var lastLayout: PanelLayout? = null
    private var lastId: String? = null
    private var iconMotion = Motion(0f)
    private var lastScroll = 0
    private var scrollUntil = 0L
    private val u get() = ui.unit
    private fun s(size: Float) = ui.size(size)
    private fun Box.over() = contains(mouseX, mouseY)
    private fun Motion.at(target: Float) = sample(target, frameMs, preferences.duration)

    fun draw(
        graphics: GuiGraphicsExtractor, layout: PanelLayout, nav: SearchNavigation, snapshot: ItemSnapshot,
        preview: Preview?, stack: (ItemHit) -> ItemStack?, count: (ItemStack) -> Int?, x: Int, y: Int,
        copied: Boolean, guiScale: Int
    ) {
        ui = layout
        g = graphics
        mouseX = if (nav.modal) -1 else x
        mouseY = if (nav.modal) -1 else y
        frameMs = System.nanoTime() / 1_000_000L
        if (lastLayout !== layout) {
            lastLayout = layout
            selection = Motion()
            scrollbar = Motion()
        }
        canvas.begin(g, ui, guiScale)
        canvas.panel(ui.panel, theme)
        val query = nav.page?.query
        val messageQuery = nav.messageQuery
        header(nav)
        when {
            nav.proposal != null -> proposals(nav)
            messageQuery != null -> message(messageQuery.feedback())
            else -> {
                if (!ui.detail || ui.expanded) list(nav, snapshot, stack, count)
                if (ui.expanded) {
                    canvas.hairline(ui.list.right, ui.body.y, ui.body.h, vertical = true)
                }
                if (ui.detail) {
                    val trace = nav.trace
                    when {
                        preview == null -> message(listOf(label("loading")), ui.preview)
                        trace != null && (preferences.developer || query?.route == Route.DIAGNOSTICS) ->
                            canvas.trace(ui, preview.hit.title, trace)
                        else -> {
                            if (lastId != preview.hit.id) {
                                lastId = preview.hit.id
                                iconMotion = Motion(0f)
                            }
                            canvas.details(g, ui, preview, query, iconMotion.at(1f))
                        }
                    }
                }
            }
        }
        footer(nav, copied)
    }

    private fun header(nav: SearchNavigation) {
        val box = ui.header
        val back = ui.back
        val detail = ui.detail || nav.category != Category.ALL
        if (back.over() || (nav.categoryVisible && ui.category.over())) g.requestCursor(CursorTypes.POINTING_HAND)
        if (detail || back.over()) {
            canvas.pill(back.inset(s(2f)), 4 * u, if (back.over()) 0x3cffffff else 0x26ffffff)
            canvas.mark(Mark.BACK, back.centerX.toFloat(), back.centerY.toFloat(), 12 * u, white)
        } else canvas.mark(Mark.SEARCH, back.centerX.toFloat(), back.centerY.toFloat(), 13.5f * u, dim)
        if (ui.detail) {
            val button = ui.category
            canvas.pill(button, 5 * u, if (button.over()) 0x28ffffff else 0x30000000, 0x55ffffff)
            canvas.text(nav.category.label(), button.x + 10 * u, button.centerY.toFloat(),
                10 * u, white, button.w - 32 * u)
            canvas.mark(Mark.DOWN, button.right - 13 * u, button.centerY.toFloat(), 9 * u, white)
        }
        canvas.hairline(box.x, box.bottom, box.w)
    }

    private fun list(nav: SearchNavigation, state: ItemSnapshot, stack: (ItemHit) -> ItemStack?, count: (ItemStack) -> Int?) {
        val list = ui.list
        val head = when {
            state.failed -> label("failed")
            nav.page?.query?.route == Route.DIAGNOSTICS -> label("score.title")
            nav.openActions -> label("actionHint")
            nav.page?.query?.alias != null -> label("aliasHint")
            nav.page?.query?.route == Route.ITEMS && nav.page?.query?.text.isNullOrEmpty() -> label("itemsHint")
            nav.category != Category.ALL -> nav.category.label()
            else -> label("items")
        }
        val headY = list.y + 15.5f * u
        val hovering = !ui.detail && ui.category.over()
        val titleWidth = canvas.text(head, list.x + 17 * u, headY, 10.2f * u, if (hovering) white else secondary,
            list.w - 39 * u, bold = true)
        if (hovering) canvas.mark(Mark.DOWN, list.x + 24 * u + titleWidth, headY, 9 * u, white)
        if (nav.item == null) {
            val status = when {
                state.failed -> "failed"
                state.index == null || state.rebuilding || nav.pending -> "loading"
                else -> "empty"
            }
            message(listOf(label(status)), list)
            return
        }
        if (nav.first != lastScroll) {
            lastScroll = nav.first
            scrollUntil = frameMs + 800
        }
        val target = ui.row(nav.selected - nav.first)
        val animated = selection.at(target.y.toFloat()).roundToInt().coerceIn(ui.row(0).y, ui.row(ui.rows - 1).y)
        val band = target.copy(y = animated)
        canvas.pill(band, if (theme == Theme.NATIVE) 0f else 6 * u, theme.slot, 0x1fffffff)
        for (slot in 0 until ui.rows) {
            val hit = nav.visible(slot) ?: break
            val row = ui.row(slot)
            val chosen = nav.first + slot == nav.selected
            if (row.over()) g.requestCursor(CursorTypes.POINTING_HAND)
            if (!chosen && row.over()) canvas.pill(row, 6 * u, 0x0fffffff)
            val icon = stack(hit)
            if (icon != null) {
                val size = 22f * u
                g.drawStack(icon, row.x + 19.5f * u, row.centerY.toFloat(), size)
            } else {
                canvas.text((slot + 1).toString(), row.x + 19.5f * u, row.centerY.toFloat(), 10f * u, dim, 16 * u, Align.CENTER)
            }
            val left = row.x + 44 * u
            var right = row.right - 10 * u
            if (!ui.expanded && icon != null) {
                val amount = icon.let(count)
                if (amount != null && amount > 0) {
                    val shown = canvas.text(amount.quantity(), right, row.centerY.toFloat(),
                        10.3f * u, secondary, 80 * u, Align.RIGHT)
                    right -= shown + 10 * u
                }
            }
            if (hit.id in preferences.favorites) {
                canvas.mark(Mark.STAR, right - 6 * u, row.centerY.toFloat(), 11 * u, 0xffffce7e.toInt())
                right -= 17 * u
            }
            val labelWidth = canvas.text(hit.title, left, row.centerY.toFloat(), 11 * u, white, right - left, bold = true)
            val idX = left + labelWidth + 11 * u
            if (!ui.expanded && right - idX > 56 * u) {
                canvas.text(hit.id, idX, row.centerY.toFloat(), 10.2f * u, secondary, right - idX)
            }
            if (row.over() && canvas.width(hit.title, 11 * u, true) > right - left) {
                g.setTooltipForNextFrame(Component.literal(hit.title), mouseX, mouseY)
            }
        }
        if (nav.hits.size > ui.rows && (frameMs < scrollUntil || list.over() && mouseX > list.right - s(10f))) {
            val track = ui.rows * ui.rowHeight
            val thumb = maxOf(s(16f), track * ui.rows / nav.hits.size)
            val offset = scrollbar.at(nav.first.toFloat() / (nav.hits.size - ui.rows))
            val y = ui.row(0).y + ((track - thumb) * offset).roundToInt()
            canvas.pill(Box(list.right - s(5f), y, s(2f), thumb), u, 0x78ffffff)
        }
    }

    private fun message(lines: List<String>, area: Box = ui.body) {
        val line = minOf(19 * u, (area.h - 6f) / lines.size)
        val start = area.centerY - (lines.size - 1) * line / 2f
        for ((i, value) in lines.withIndex()) {
            canvas.text(value, area.centerX.toFloat(), start + line * i, if (i == 0) 11.2f * u else 10f * u,
                if (i == 0) white else secondary, area.w - 20 * u, Align.CENTER, i == 0)
        }
    }

    private fun proposals(nav: SearchNavigation) {
        val proposal = nav.proposal ?: return
        if (ui.detail) {
            message(listOf(proposal.description(), proposal.unavailable()))
            return
        }
        val count = nav.proposals.size
        val x = ui.body.centerX.toFloat()
        canvas.text(label("proposal"), x, ui.proposal(count, 0).y - 13 * u, 11 * u, white,
            ui.body.w - 20 * u, Align.CENTER, true)
        for ((i, choice) in nav.proposals.withIndex()) {
            val row = ui.proposal(count, i)
            if (row.over()) g.requestCursor(CursorTypes.POINTING_HAND)
            if (i == nav.selected || row.over()) canvas.pill(row, 6 * u, if (i == nav.selected) theme.slot else 0x14ffffff)
            canvas.text(choice.description(), x, row.centerY.toFloat(), 10.5f * u, white, row.w - 12 * u, Align.CENTER)
        }
        canvas.text(label("proposal.hint"), x, ui.proposal(count, count - 1).bottom + 13 * u, 10 * u,
            secondary, ui.body.w - 20 * u, Align.CENTER)
    }

    private fun footer(nav: SearchNavigation, copied: Boolean) {
        val box = ui.controls
        val center = box.centerY.toFloat()
        canvas.hairline(box.x, box.y, box.w)
        val brand = ui.settings
        val logo = if (ui.detail) Mark.SEARCH else Mark.LOGO
        canvas.mark(logo, brand.x + 16 * u, center, if (ui.detail) 14 * u else 17 * u, aqua)
        val word = when {
            copied -> label("copied")
            brand.over() -> label("settings")
            else -> "gazLight"
        }
        canvas.text(word, brand.x + 33 * u, center, 10.4f * u, if (copied || brand.over()) accent else white,
            brand.w - 34 * u, bold = true)

        val primary = ui.previewButton
        val actions = ui.actionButton
        val canOpen = nav.item != null || nav.proposal != null || ui.detail
        val canAct = nav.item != null
        if (brand.over() || (canOpen && primary.over()) || (canAct && actions.over())) {
            g.requestCursor(CursorTypes.POINTING_HAND)
        }
        val separator = (primary.right + actions.x) / 2
        g.fill(separator, box.centerY - s(6f), separator + 1, box.centerY + s(6f), rule)
        fun key(right: Int, width: Float, name: String, enabled: Boolean, over: Boolean): Int {
            val cap = Box(right - s(width), box.centerY - s(8.5f), s(width), s(17f))
            val tone = if (enabled) white else dim
            canvas.pill(cap, 3.2f * u, if (over && enabled) 0x45ffffff else 0x22ffffff, 0x10ffffff)
            if (name.isEmpty()) canvas.mark(Mark.RETURN, cap.centerX.toFloat(), center, 10.4f * u, tone)
            else canvas.text(name, cap.centerX.toFloat(), center, 9.2f * u, tone, cap.w - 2 * u, Align.CENTER)
            return cap.x
        }
        val leftKey = if (ui.detail) key(separator - s(13f), 23f, "Esc", true, primary.over())
            else key(separator - s(13f), 20f, "", canOpen, primary.over())
        val open = when {
            ui.detail -> label("back")
            nav.openActions -> label("actions")
            else -> label("open")
        }
        canvas.text(open, leftKey - 8 * u, center, 10.1f * u,
            if (!canOpen) dim else if (primary.over()) accent else white, leftKey - primary.x - 8 * u, Align.RIGHT, true)
        val k = key(actions.right - s(5f), 17f, "K", canAct, actions.over())
        val ctrl = key(k - s(3f), 25f, "Ctrl", canAct, actions.over())
        canvas.text(label("actions"), ctrl - 8 * u, center, 10.1f * u,
            if (!canAct) dim else if (actions.over()) accent else white, ctrl - actions.x - 9 * u, Align.RIGHT, true)
    }

    fun menu(nav: SearchNavigation, labels: List<String>, x: Int, y: Int) {
        g.nextStratum()
        val box = ui.menu(labels.size)
        for (strip in ui.glass) g.fill(strip.x, strip.y, strip.right, strip.bottom, 0x9b0e0b13.toInt())
        canvas.panel(box, theme, modal = true)
        canvas.text(label(nav.layer.name.lowercase()), box.x + 14 * u, box.y + 17 * u,
            11.6f * u, white, box.w - 62 * u, bold = true)
        canvas.text("Esc", box.right - 14 * u, box.y + 17 * u, 9f * u, secondary, 30 * u, Align.RIGHT)
        for ((i, value) in labels.withIndex()) {
            val row = ui.option(labels.size, i)
            val chosen = i == nav.option
            if (row.contains(x, y)) g.requestCursor(CursorTypes.POINTING_HAND)
            if (chosen || row.contains(x, y)) canvas.pill(row, 5 * u, if (chosen) theme.slot else 0x14ffffff)
            val parts = value.split("   ", limit = 2)
            val weight = nav.layer == Layer.WEIGHTS && i < 5
            val right = row.right - 10 * u
            val center = row.centerY.toFloat()
            val trailing = when {
                weight -> {
                    canvas.mark(Mark.LEFT, row.centerX - 10 * u, center, 8 * u, secondary)
                    canvas.mark(Mark.RIGHT, right - 4 * u, center, 8 * u, secondary)
                    canvas.text(parts.last(), right - 22 * u, center, 10.5f * u, white, 40 * u, Align.RIGHT)
                    row.w / 2 + 16 * u
                }
                parts.size > 1 -> canvas.text(parts[1], right, center, 10.5f * u, if (chosen) accent else secondary,
                    row.w * 0.4f, Align.RIGHT) + 10 * u
                else -> 0f
            }
            canvas.text(parts.first(), row.x + 10 * u, center, 10.5f * u, white, row.w - 20 * u - trailing, bold = chosen)
        }
    }
}
