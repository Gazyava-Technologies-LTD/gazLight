package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemSnapshot
import dev.gazyava.gazlight.search.Query
import dev.gazyava.gazlight.search.RankTrace
import dev.gazyava.gazlight.search.Route
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import kotlin.math.roundToInt

internal data class Preview(val hit: ItemHit, val stack: ItemStack?, val count: Int?)

private val ink = 0xff0e0b14.toInt()
private val text = 0xfffff5ed.toInt()
private val muted = 0xffd4c6cf.toInt()
private const val LINE = 0x32ffffff

internal class PanelPainter(private val font: Font, private val preferences: Preferences) {
    private val theme get() = preferences.theme
    private val accent get() = theme.accent
    private var mouseX = 0
    private var mouseY = 0
    private val selection = Motion()
    private val scrollbar = Motion()
    private val hover = mutableMapOf<Box, Motion>()
    private var frameMs = 0L
    private var lastView: Pair<Category, Layer>? = null
    private var reveal = Motion(0f)
    private var lastId: String? = null
    private var iconMotion = Motion(0f)

    private fun Motion.at(target: Float) = sample(target, frameMs, preferences.duration)

    private fun fit(value: String, width: Int): String =
        if (font.width(value) <= width) value
        else font.plainSubstrByWidth(value, width - font.width("…")) + "…"

    private fun GuiGraphicsExtractor.bevel(box: Box) = with(box) {
        fill(x, y, right, y + 1, 0x4affffff)
        fill(x, y + 1, x + 1, bottom, 0x30ffffff)
        fill(x + 1, bottom - 2, right, bottom, 0x70000000)
        fill(right - 2, y + 1, right, bottom - 2, 0x5c000000)
    }

    private fun GuiGraphicsExtractor.slot(box: Box, color: Int = theme.slot) {
        with(box) {
            fill(x, y, right, bottom, ink)
            fill(x + 1, y + 1, right - 1, bottom - 1, color)
            bevel(Box(x + 1, y + 1, w - 2, h - 2))
        }
    }

    private fun GuiGraphicsExtractor.button(box: Box, value: String, active: Boolean = false, enabled: Boolean = true) {
        slot(box)
        val over = enabled && box.contains(mouseX, mouseY)
        val strength = hover.getOrPut(box) { Motion(0f) }.at(if (over) 1f else 0f)
        if (strength > 0) outline(box.x, box.y, box.w, box.h, (accent and 0xffffff) or ((strength * 255).toInt() shl 24))
        val color = when {
            !enabled -> 0xffb5aeb7.toInt()
            active || over -> accent
            else -> text
        }
        centeredText(font, fit(value, box.w - 8), box.centerX, box.centerY - 4, color)
    }

    private fun GuiGraphicsExtractor.panel(box: Box) {
        with(box) {
            fill(x + 3, y + 5, right + 3, bottom + 5, 0x60000000)
            fillGradient(x, y, right, bottom, theme.top, theme.bottom)
            bevel(box)
        }
    }

    fun draw(
        g: GuiGraphicsExtractor, ui: PanelLayout, nav: SearchNavigation, snapshot: ItemSnapshot,
        preview: Preview?, stack: (ItemHit) -> ItemStack?, x: Int, y: Int, copied: Boolean
    ) = with(g) {
        mouseX = x
        mouseY = y
        frameMs = System.nanoTime() / 1_000_000L
        val view = nav.category to nav.layer
        if (lastView != view) {
            lastView = view
            reveal = Motion(0f)
        }
        if (hover.size > 12) hover.clear()
        panel(ui.panel)
        button(ui.back, "←")
        button(ui.category, nav.category.label() + "  ▾")
        button(ui.settings, "⚙")
        val body = ui.body
        fill(body.x, body.y, body.right, body.y + 1, LINE)
        fill(body.x, body.bottom, body.right, body.bottom + 1, LINE)
        val detail = nav.layer == Layer.PREVIEW
        val query = nav.page?.query
        val proposal = nav.proposal
        if (proposal != null) {
            if (detail) {
                centeredText(font, fit(proposal.description(), body.w - 24), body.centerX, body.centerY - 16, accent)
                centeredText(font, fit(proposal.unavailable(), body.w - 24), body.centerX, body.centerY + 4, muted)
            } else {
                val count = nav.proposals.size
                centeredText(font, label("proposal"), body.centerX, ui.proposal(count, 0).y - 16, accent)
                for ((i, choice) in nav.proposals.withIndex()) {
                    val row = ui.proposal(count, i)
                    if (i == nav.selected || row.contains(x, y)) fill(row.x, row.y, row.right, row.bottom, 0x24ffffff)
                    if (i == nav.selected) fill(row.x, row.y, row.x + 2, row.bottom, accent)
                    centeredText(font, fit(choice.description(), row.w - 12), row.centerX, row.centerY - 4, text)
                }
                centeredText(font, fit(label("proposal.hint"), body.w - 24), body.centerX, ui.proposal(count, count).y + 6, muted)
            }
        } else if (query != null && (query.issue != null || query.route == Route.HELP)) {
            val lines = query.feedback()
            val start = body.centerY - lines.size * 8
            for ((i, line) in lines.withIndex()) {
                centeredText(font, fit(line, body.w - 24), body.centerX, start + i * 16, if (i == 0) accent else text)
            }
        } else {
            if (!detail || ui.expanded) drawList(g, ui, nav, snapshot, stack)
            if (ui.expanded) fill(ui.list.right, body.y, ui.list.right + 1, body.bottom, LINE)
            if (ui.expanded || detail) {
                val trace = nav.trace
                if (trace != null && (preferences.developer || query?.route == Route.DIAGNOSTICS)) {
                    drawTrace(g, ui.preview, trace)
                } else drawPreview(g, ui.preview, preview, query)
            }
        }
        val brand = if (copied) label("copied") else "gazLight"
        if (ui.previewButton.x - ui.controls.x >= font.width(brand) + 10) {
            text(font, brand, ui.controls.x + 4, ui.controls.centerY - 4, if (copied) accent else muted)
        }
        val hasItem = nav.item != null
        val primary = if (nav.openActions) label("actions") else label("preview")
        button(ui.previewButton, if (detail) label("back") + "  Esc" else primary + "  Enter", detail, hasItem || proposal != null)
        button(ui.actionButton, label("actions") + "  Ctrl K", enabled = hasItem)
        button(ui.starButton, if (nav.favorite) "★" else "☆", nav.favorite, hasItem)
        val opacity = ((1f - reveal.at(1f)) * 100).roundToInt()
        if (opacity > 0) fill(body.x, body.y, body.right, body.bottom, (opacity shl 24) or 0x100d17)
        if (!nav.modal) {
            val hint = when {
                ui.settings.contains(x, y) -> label("settings") + "  Ctrl+,"
                ui.category.contains(x, y) -> label("categories") + "  F6"
                ui.back.contains(x, y) -> label("back") + "  Esc"
                ui.starButton.contains(x, y) -> label(if (nav.favorite) "unstar" else "star") + "  Ctrl+P"
                else -> null
            }
            if (hint != null) setTooltipForNextFrame(Component.literal(hint), x, y)
        }
    }

    private fun drawList(
        g: GuiGraphicsExtractor, ui: PanelLayout, nav: SearchNavigation, state: ItemSnapshot,
        stack: (ItemHit) -> ItemStack?
    ) = with(g) {
        val list = ui.list
        val count = if (nav.item == null) "0" else "${nav.selected + 1} / ${nav.hits.size}"
        val head = when {
            state.failed -> label("failed")
            nav.page?.query?.route == Route.DIAGNOSTICS -> label("score.title")
            nav.openActions -> label("actionHint")
            nav.page?.query?.alias != null -> label("aliasHint")
            nav.page?.query?.route == Route.ITEMS -> label("itemsHint")
            else -> label("results")
        }
        text(font, fit(head, list.w - font.width(count) - 30), list.x + 12, list.y + 6, muted)
        text(font, count, list.right - 12 - font.width(count), list.y + 6, muted)
        if (nav.item == null) {
            val status = when {
                state.failed -> "failed"
                state.index == null || state.rebuilding || nav.pending -> "loading"
                else -> "empty"
            }
            centeredText(font, fit(label(status), list.w - 12), list.centerX, list.centerY, muted)
        }
        if (nav.item != null) {
            val chosen = ui.row(nav.selected - nav.first)
            val pos = selection.at(chosen.y.toFloat()).roundToInt()
                .coerceIn(ui.row(0).y, ui.row(ui.rows - 1).y)
            fill(chosen.x, pos, chosen.right, pos + chosen.h, 0x24ffffff)
            fill(chosen.x, pos, chosen.x + 2, pos + chosen.h, accent)
        }
        for (i in 0 until ui.rows) {
            val hit = nav.visible(i) ?: break
            val row = ui.row(i)
            val chosen = nav.first + i == nav.selected
            if (!chosen && row.contains(mouseX, mouseY)) {
                fill(row.x, row.y, row.right, row.bottom, 0x12ffffff)
            }
            val icon = Box(row.x + 6, row.centerY - 11, 22, 22)
            slot(icon)
            val item = stack(hit)
            if (item != null) item(item, icon.x + 3, icon.y + 3)
            else centeredText(font, (i + 1).toString(), icon.centerX, icon.centerY - 4, accent)
            val left = icon.right + 6
            val space = row.right - left - 6
            val twoLines = row.h >= 36
            text(font, fit(hit.title, space), left, row.centerY - if (twoLines) 10 else 4, text)
            if (twoLines) text(font, fit(hit.id, space), left, row.centerY + 3, muted)
            else if (!ui.expanded && font.width(hit.title) + font.width(hit.id) + 12 <= space) {
                text(font, hit.id, row.right - 6 - font.width(hit.id), row.centerY - 4, muted)
            }
        }
        if (nav.hits.size > ui.rows) {
            val track = list.h - 22
            val size = maxOf(8, track * ui.rows / nav.hits.size)
            val offset = scrollbar.at(nav.first.toFloat() / (nav.hits.size - ui.rows))
            val start = list.y + 19 + ((track - size) * offset).roundToInt()
            fill(list.right - 4, start, list.right - 2, start + size, 0x88ffffff.toInt())
        }
    }

    private fun drawTrace(g: GuiGraphicsExtractor, box: Box, trace: RankTrace) = with(g) {
        val line = minOf(25, (box.h - 8) / 8)
        val start = box.centerY - line * 4
        val name = label("kind." + trace.kind.name.lowercase())
        val matched = if (trace.matched.isEmpty()) name else name + "   →   " + trace.matched
        centeredText(font, fit(label("score.title"), box.w - 24), box.centerX, start + line / 2 - 4, accent)
        centeredText(font, fit(matched, box.w - 24), box.centerX, start + line + line / 2 - 4, text)
        val values = listOf(trace.lexical, trace.context, trace.availability, trace.frequency, trace.recency, trace.score)
        for ((i, value) in values.withIndex()) {
            val y = start + (i + 2) * line
            fill(box.x + 14, y, box.right - 14, y + 1, LINE)
            val key = if (i == 5) "score.total" else weightLabels[i]
            val percent = (value * 1000).roundToInt()
            val shown = "${percent / 10}.${percent % 10}%"
            text(font, label(key), box.x + 14, y + line / 2 - 4, muted)
            text(font, shown, box.right - 14 - font.width(shown), y + line / 2 - 4, if (i == 5) accent else text)
        }
    }

    private fun drawPreview(g: GuiGraphicsExtractor, box: Box, preview: Preview?, query: Query?): Unit = with(g) {
        if (preview == null) {
            centeredText(font, label("select"), box.centerX, box.centerY - 4, muted)
            return
        }
        val (hit, stack, count) = preview
        if (lastId != hit.id) {
            lastId = hit.id
            iconMotion = Motion(0f)
        }
        val facts = buildList {
            add("ID" to hit.id)
            addAll(hit.filterLines(query))
            add(label("type") to label(if (hit.block) "block" else "item"))
            if (stack != null) {
                add(label("stack") to stack.maxStackSize.toString())
                if (stack.isDamageableItem) add(label("durability") to stack.maxDamage.toString())
                if (count != null) add(label("inventory") to count.toString())
            } else add(label("namespace") to hit.id.substringBefore(':'))
        }.distinctBy { it.first }.take(5)
        val line = minOf(25, box.h / 9)
        val hero = box.h - facts.size * line - 14
        val scale = ((hero - 32) / 16).coerceIn(1, 5)
        val center = box.y + hero / 2 - 3
        if (stack != null) {
            val frame = Box(box.centerX - scale * 8 - 5, center - scale * 8 - 5, scale * 16 + 10, scale * 16 + 10)
            slot(frame)
            pose().pushMatrix()
            val zoom = scale * (0.85f + 0.15f * iconMotion.at(1f))
            pose().translate(frame.centerX - 8 * zoom, frame.centerY - 8 * zoom)
            pose().scale(zoom)
            item(stack, 0, 0)
            pose().popMatrix()
        }
        val nameY = if (stack == null) center - 10 else center + 8 * scale + 10
        centeredText(font, fit(hit.title, box.w - 24), box.centerX, nameY, accent)
        if (stack == null) centeredText(font, fit(label("world"), box.w - 24), box.centerX, center + 6, muted)
        for ((i, fact) in facts.withIndex()) {
            val (key, value) = fact
            val y = box.bottom - 6 - (facts.size - i) * line
            val left = box.x + 14
            fill(left, y, box.right - 14, y + 1, LINE)
            text(font, key, left, y + line / 2 - 4, muted)
            val shown = fit(value, box.w - 38 - font.width(key))
            text(font, shown, box.right - 14 - font.width(shown), y + line / 2 - 4, text)
        }
    }

    fun menu(g: GuiGraphicsExtractor, ui: PanelLayout, nav: SearchNavigation, labels: List<String>, x: Int, y: Int) = with(g) {
        nextStratum()
        fill(ui.panel.x, ui.panel.y, ui.panel.right, ui.panel.bottom, 0xb00b0811.toInt())
        val box = ui.menu(labels.size)
        panel(box)
        text(font, label(nav.layer.name.lowercase()), box.x + 12, box.y + 7, accent)
        text(font, "Esc", box.right - 26, box.y + 7, muted)
        for ((i, value) in labels.withIndex()) {
            val option = ui.option(labels.size, i)
            if (nav.option == i || option.contains(x, y)) {
                fill(option.x, option.y, option.right, option.bottom, 0x24ffffff)
                if (nav.option == i) fill(option.x, option.y, option.x + 2, option.bottom, accent)
            }
            text(font, fit(value, option.w - 16), option.x + 8, option.centerY - 4, text)
        }
    }
}
