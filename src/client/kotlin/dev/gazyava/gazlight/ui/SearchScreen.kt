package dev.gazyava.gazlight.ui

import com.mojang.blaze3d.platform.InputConstants as Keys
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemSnapshot
import dev.gazyava.gazlight.search.SearchContext
import dev.gazyava.gazlight.search.SearchRunner
import dev.gazyava.gazlight.search.Weights
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

internal fun label(key: String) = Component.translatable("gazlight.$key").string
internal fun Category.label() = label(name.lowercase())

class SearchScreen internal constructor(
    private val snapshot: () -> ItemSnapshot,
    private val icon: (String) -> ItemStack?,
    private val inventoryCount: (ItemStack) -> Int?,
    private val liveMenu: Boolean,
    private val preferences: Preferences,
    context: () -> SearchContext,
    runner: SearchRunner,
    private val cancel: () -> Unit,
    private val restore: () -> Unit
) : Screen(Component.translatable("gazlight.search")) {
    private val nav = SearchNavigation(preferences.favorites, context, runner)
    private val painter = PanelPainter(preferences)
    private val backdrop = GlassBackdrop()
    val panelBlurReady get() = backdrop.ready
    val panelUploads get() = painter.canvas.uploads
    internal fun captureBackground() = backdrop.capture(minecraft)
    private val field = SearchField(font, title, painter.canvas)
    private var state = ItemSnapshot()
    private val icons = mutableMapOf<String, ItemStack>()
    private lateinit var layout: PanelLayout
    val selectedItem: ItemHit? get() = nav.item
    val searchIssue get() = nav.page?.query?.issue
    val selectedProposal get() = nav.proposal
    val selectedTrace get() = nav.trace
    val searchPending get() = nav.pending || state.rebuilding || state.index == null && !state.failed
    val engineNanos get() = nav.page?.engineNanos ?: 0L
    val visibleNanos get() = if (lastDrawn == nav.startedNanos) firstFrameNanos else 0L
    private var firstFrameNanos = 0L
    private var lastDrawn = 0L
    private val index get() = state.index.takeUnless { state.rebuilding }
    val layer get() = nav.layer
    val category get() = nav.category
    private var copiedUntil = 0L
    private val held = mutableSetOf<Int>()

    override fun init() {
        field.setMaxLength(128)
        field.setBordered(false)
        field.setTextShadow(false)
        field.setCanLoseFocus(false)
        field.setTextColor(0xfffff5ed.toInt())
        field.setHint(title)
        field.setResponder { nav.update(index, it) }
        addRenderableWidget(field)
        repositionElements()
        tick()
    }

    override fun repositionElements() {
        layout = PanelLayout(width, height, nav.detail)
        val input = layout.input
        field.x = input.x
        field.y = input.y
        field.setSize(input.w, input.h)
        field.textSize = 14.8f * layout.unit
        nav.resize(layout.rows)
    }

    override fun setInitialFocus() = setInitialFocus(field)
    override fun isPauseScreen() = !liveMenu && preferences.pause && minecraft.singleplayerServer?.isPublished == false

    override fun onClose() {
        if (minecraft.gui.screen() === this && !nav.back()) restore()
    }

    override fun removed() {
        cancel()
        painter.canvas.close()
        backdrop.close()
        super.removed()
    }

    override fun tick() {
        val updated = snapshot()
        if (state !== updated) {
            state = updated
            icons.clear()
            nav.update(index, field.value)
        }
    }

    private fun stack(hit: ItemHit): ItemStack? {
        if (minecraft.level == null) return null
        return icons[hit.id] ?: icon(hit.id)?.also { icons[hit.id] = it }
    }

    private fun copy(value: String) {
        minecraft.keyboardHandler.clipboard = value
        copiedUntil = System.nanoTime() + 1_300_000_000L
    }

    private fun record(hit: ItemHit) {
        if (preferences.personalization && minecraft.singleplayerServer?.isPublished == false && minecraft.player != null) {
            preferences.history.record(hit.id, System.nanoTime() / 1_000_000L)
        }
    }

    private fun preview() {
        nav.show(Layer.PREVIEW)
        if (layer == Layer.PREVIEW) nav.item?.let(::record)
    }

    private fun favorite() {
        val hit = nav.item ?: return
        nav.toggleFavorite()
        record(hit)
    }

    private fun changeWeight(option: Int, delta: Int) {
        preferences.weights = if (option == 5) Weights() else preferences.weights.adjust(option, delta)
        nav.update(index, field.value)
    }

    private fun menuLabels(): List<String> = when (layer) {
        Layer.ACTIONS -> listOf(label("copyId"), label("copyName"), label(if (nav.favorite) "unstar" else "star"))
        Layer.CATEGORIES -> Category.entries.map { it.label() }
        Layer.SETTINGS -> listOf(
            label("theme") + "   " + preferences.theme.title,
            label("motion") + "   " + label(if (preferences.reduced) "off" else "on"),
            label("pause") + "   " + label(if (preferences.pause) "on" else "off"),
            label("personalization") + "   " + label(if (preferences.personalization) "on" else "off"),
            label("developer") + "   " + label(if (preferences.developer) "on" else "off"),
            label("weights") + "   ›"
        )
        Layer.WEIGHTS -> preferences.weights.values().mapIndexed { i, value ->
            label(weightLabels[i]) + "   " + kotlin.math.round(value * 100).toInt()
        } + label("reset")
        else -> emptyList()
    }

    private fun activate(option: Int = nav.option) {
        when (layer) {
            Layer.LIST -> if (nav.openActions) nav.show(Layer.ACTIONS) else preview()
            Layer.PREVIEW -> if (nav.proposal != null) nav.back() else nav.show(Layer.ACTIONS)
            Layer.CATEGORIES -> nav.choose(Category.entries[option])
            Layer.ACTIONS -> {
                val hit = nav.item ?: return
                nav.back()
                when (option) {
                    0 -> { copy(hit.id); record(hit) }
                    1 -> { copy(hit.title); record(hit) }
                    2 -> favorite()
                }
            }
            Layer.SETTINGS -> when (option) {
                0 -> preferences.nextTheme()
                1 -> preferences.reduced = !preferences.reduced
                2 -> preferences.pause = !preferences.pause
                3 -> {
                    preferences.personalization = !preferences.personalization
                    nav.update(index, field.value)
                }
                4 -> preferences.developer = !preferences.developer
                5 -> nav.show(Layer.WEIGHTS)
            }
            Layer.WEIGHTS -> changeWeight(option, 5)
        }
    }

    private fun move(delta: Int) {
        if (nav.modal) nav.highlight(nav.option + delta, menuLabels().size)
        else nav.select(nav.selected + delta)
    }

    private fun toggle(target: Layer) {
        if (target == layer) nav.back() else if (target == Layer.PREVIEW) preview() else nav.show(target)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
        val ctrl = event.hasControlDownWithQuirk() || minecraft.hasControlDown()
        val alt = event.hasAltDown() || minecraft.hasAltDown()
        val single = event.isConfirmation() || event.isEscape() || key == Keys.KEY_F6 ||
            (ctrl && key in listOf(Keys.KEY_P, Keys.KEY_K, Keys.KEY_COMMA, Keys.KEY_SPACE))
        if (single && !held.add(key)) return true
        when {
            event.isEscape() -> onClose()
            alt && key == Keys.KEY_LEFT -> nav.back()
            alt && key == Keys.KEY_RIGHT -> nav.forward()
            key == Keys.KEY_UP -> move(-1)
            key == Keys.KEY_DOWN -> move(1)
            event.isConfirmation() -> activate()
            ctrl && key == Keys.KEY_K -> toggle(Layer.ACTIONS)
            ctrl && key == Keys.KEY_COMMA -> toggle(Layer.SETTINGS)
            key == Keys.KEY_F6 -> toggle(Layer.CATEGORIES)
            layer == Layer.WEIGHTS && (key == Keys.KEY_LEFT || key == Keys.KEY_RIGHT) && nav.option < 5 ->
                changeWeight(nav.option, if (key == Keys.KEY_LEFT) -5 else 5)
            nav.modal -> return true
            ctrl && key == Keys.KEY_SPACE -> toggle(Layer.PREVIEW)
            ctrl && key == Keys.KEY_P -> favorite()
            ctrl && key == Keys.KEY_C -> if (field.highlighted.isNotEmpty()) copy(field.highlighted)
                else nav.item?.let { copy(it.id); record(it) }
            ctrl && key in Keys.KEY_1..Keys.KEY_9 -> {
                val slot = key - Keys.KEY_1
                if (nav.visible(slot) != null) {
                    nav.select(nav.first + slot)
                    preview()
                }
            }
            key == Keys.KEY_PAGEDOWN -> move(layout.rows)
            key == Keys.KEY_PAGEUP -> move(-layout.rows)
            key == Keys.KEY_TAB -> nav.item?.let { field.value = it.title }
            key == Keys.KEY_BACKSPACE && field.value.isEmpty() -> nav.back()
            else -> return super.keyPressed(event)
        }
        return true
    }

    override fun keyReleased(event: KeyEvent): Boolean {
        held.remove(event.key())
        return super.keyReleased(event)
    }

    override fun charTyped(event: CharacterEvent) = nav.modal || super.charTyped(event)

    override fun mouseScrolled(x: Double, y: Double, dx: Double, dy: Double): Boolean {
        if (dy == 0.0 || !layout.panel.contains(x.toInt(), y.toInt())) return false
        move(if (dy > 0) -1 else 1)
        return true
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (layout.detail != nav.detail) repositionElements()
        val x = event.x().toInt()
        val y = event.y().toInt()
        val left = event.button() == Keys.MOUSE_BUTTON_LEFT
        if (nav.modal) {
            val count = menuLabels().size
            val index = (0 until count).firstOrNull { layout.option(count, it).contains(x, y) }
            if (left && index != null && layer == Layer.WEIGHTS && index < 5) {
                nav.highlight(index, count)
                changeWeight(index, if (x < layout.menu(count).centerX) -5 else 5)
            } else if (left && index != null) activate(index)
            else if (!layout.menu(count).contains(x, y) || y < layout.option(count, 0).y) nav.back()
            return true
        }
        val slot = layout.rowAt(x, y)
        if (left && layer == Layer.LIST && nav.proposals.isNotEmpty()) {
            nav.proposals.indices.firstOrNull { layout.proposal(nav.proposals.size, it).contains(x, y) }?.let {
                nav.select(it)
                if (doubleClick) activate()
                return true
            }
        }
        if ((left || event.button() == Keys.MOUSE_BUTTON_RIGHT) &&
            (layout.expanded || layer == Layer.LIST) && slot != null && nav.visible(slot) != null) {
            nav.select(nav.first + slot)
            if (event.button() == Keys.MOUSE_BUTTON_RIGHT) nav.show(Layer.ACTIONS)
            else if (left && doubleClick) activate()
            return true
        }
        if (!left) return false
        when {
            layout.back.contains(x, y) -> onClose()
            layout.settings.contains(x, y) -> nav.show(Layer.SETTINGS)
            nav.categoryVisible && layout.category.contains(x, y) -> nav.show(Layer.CATEGORIES)
            layout.previewButton.contains(x, y) -> if (layer == Layer.LIST) activate() else nav.back()
            layout.actionButton.contains(x, y) -> nav.show(Layer.ACTIONS)
            else -> return super.mouseClicked(event, doubleClick)
        }
        return true
    }

    override fun getNarrationMessage(): Component {
        val message = nav.messageQuery
        val item = nav.item
        val description = when {
            nav.modal -> menuLabels()[nav.option]
            nav.proposal != null -> nav.proposal!!.description()
            message != null -> message.feedback().joinToString(". ")
            item != null && nav.detail -> buildList {
                add(item.title)
                add(item.id)
                stack(item)?.let { stack ->
                    inventoryCount(stack)?.let { add(label("inventory") + " " + it.quantity()) }
                    add(label("stack") + " " + stack.maxStackSize)
                }
            }.joinToString(". ")
            item != null -> item.title
            state.failed -> label("failed")
            else -> label(if (searchPending) "loading" else "empty")
        }
        return title.copy().append(" " + description)
    }

    override fun extractBackground(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        if (minecraft.level == null) extractPanorama(g, delta)
        if (layout.detail != nav.detail) repositionElements()
        if (preferences.theme == Theme.GLASS || preferences.theme == Theme.FROST) {
            if (!backdrop.draw(minecraft, g, layout)) extractBlurredBackground(g)
        } else backdrop.close()
        g.fill(0, 0, width, height, 0x20110d18)
    }

    override fun extractRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        if (layout.detail != nav.detail) repositionElements()
        field.showCaret = !nav.modal
        val hit = nav.item
        if (icons.size > layout.rows * 2) icons.clear()
        val preview = hit?.takeIf { layout.detail }?.let {
            val item = stack(it)
            Preview(it, item, item?.let(inventoryCount))
        }
        painter.draw(g, layout, nav, state, preview, ::stack, inventoryCount, mouseX, mouseY,
            System.nanoTime() < copiedUntil, minecraft.window.guiScale)
        super.extractRenderState(g, mouseX, mouseY, delta)
        if (nav.modal) painter.menu(nav, menuLabels(), mouseX, mouseY)
        painter.canvas.end()
        if (nav.page != null && lastDrawn != nav.startedNanos) {
            lastDrawn = nav.startedNanos
            firstFrameNanos = System.nanoTime() - lastDrawn
        }
    }
}
