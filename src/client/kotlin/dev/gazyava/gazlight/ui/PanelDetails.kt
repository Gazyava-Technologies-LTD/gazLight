package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.Query
import dev.gazyava.gazlight.search.RankTrace
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import kotlin.math.roundToInt

internal fun Int.quantity() = Component.translatable("gazlight.quantity", this).string

internal fun GuiGraphicsExtractor.drawStack(stack: ItemStack, centerX: Float, centerY: Float, size: Float) {
    pose().pushMatrix()
    pose().translate(centerX - size / 2, centerY - size / 2)
    pose().scale(size / 16f)
    item(stack, 0, 0)
    pose().popMatrix()
}

internal fun GlassCanvas.details(
    g: GuiGraphicsExtractor, ui: PanelLayout, preview: Preview, query: Query?, motion: Float
) {
    val (hit, stack, count) = preview
    val area = ui.preview
    val u = ui.unit
    val values = buildList {
        add("ID" to hit.id)
        addAll(hit.filterLines(query))
        if (count != null) add(label("inventory") to count.quantity())
        if (stack != null && stack.isDamageableItem) add(label("durability") to stack.maxDamage.toString())
        add(label("type") to label(if (hit.block) "block" else "item"))
        if (stack != null) add(label("stack") to stack.maxStackSize.toString())
        else add(label("namespace") to hit.id.substringBefore(':'))
    }.distinctBy { it.first }.take(5)
    val compact = area.h < 210 * u
    val line = minOf(22.5f * u, area.h / (values.size + if (compact) 5f else 4f))
    val left = area.x + 16 * u
    val right = area.right - 17 * u
    val end = area.bottom - minOf(21 * u, area.h * 0.075f)
    val start = end - line * values.size
    val heroHeight = start - area.y - line
    val center = area.y + heroHeight / 2
    val title = !compact && (!ui.expanded || stack == null || width(hit.title, 11 * u, true) > ui.row(0).w - 54 * u)
    if (stack != null) {
        val space = heroHeight - if (title) line else 0f
        val size = minOf(110 * u, space * if (compact) 0.95f else 0.84f) * (0.9f + 0.1f * motion)
        g.drawStack(stack, area.centerX.toFloat(), area.y + space * 0.54f, size)
    } else {
        text(label("world"), area.centerX.toFloat(), center + 9 * u, 10 * u, secondary, right - left, Align.CENTER)
    }
    if (title) {
        val y = if (stack == null) center - 9 * u else area.y + heroHeight - line / 2
        text(hit.title, area.centerX.toFloat(), y, 11 * u, white, right - left, Align.CENTER, true)
    }
    if (compact) text(hit.title, area.centerX.toFloat(), start - line / 2, 11 * u, white, right - left, Align.CENTER, true)
    else text(label("details"), left, start - line / 2, 10 * u, secondary, right - left, bold = true)
    for ((i, pair) in values.withIndex()) {
        val (key, value) = pair
        val y = start + i * line
        val labelWidth = text(key, left, y + line / 2, 10.1f * u, secondary, (right - left) * 0.53f)
        text(value, right, y + line / 2, 10.3f * u, white, right - left - labelWidth - 8 * u, Align.RIGHT, true)
        val divider = (y + line).roundToInt()
        hairline(left.roundToInt(), divider, (right - left).roundToInt())
    }
}

internal fun GlassCanvas.trace(ui: PanelLayout, title: String, trace: RankTrace) {
    val area = ui.preview
    val u = ui.unit
    val line = minOf(24 * u, (area.h - 12) / 8f)
    val left = area.x + 16 * u
    val right = area.right - 16 * u
    val start = area.centerY - line * 4
    val kind = label("kind." + trace.kind.name.lowercase())
    val matched = if (trace.matched.isEmpty()) kind else kind + "   →   " + trace.matched
    text(title, area.centerX.toFloat(), start + line / 2, 12 * u, white, right - left, Align.CENTER, true)
    text(matched, area.centerX.toFloat(), start + line * 1.5f, 10 * u, secondary, right - left, Align.CENTER)
    val values = listOf(trace.lexical, trace.context, trace.availability, trace.frequency, trace.recency, trace.score)
    for ((i, value) in values.withIndex()) {
        val y = start + (i + 2.5f) * line
        val key = if (i == 5) "score.total" else weightLabels[i]
        val percent = (value * 1000).roundToInt()
        val shown = "${percent / 10}.${percent % 10}%"
        text(label(key), left, y, 10.5f * u, secondary, right - left - 54 * u)
        text(shown, right, y, 10.5f * u, if (i == 5) aqua else white, 52 * u, Align.RIGHT, true)
    }
}
