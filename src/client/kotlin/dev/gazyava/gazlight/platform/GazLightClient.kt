package dev.gazyava.gazlight.platform

import com.mojang.blaze3d.platform.InputConstants
import dev.gazyava.gazlight.ui.Preferences
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.options.OptionsScreen

class GazLightClient : ClientModInitializer {
    private val preferences = Preferences()

    override fun onInitializeClient() {
        val mapping = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.gazlight.search", InputConstants.KEY_G, KeyMapping.Category.MISC)
        )
        val catalog = ItemCatalog()
        var pending: Screen? = null
        ScreenEvents.AFTER_INIT.register { client, screen, _, _ ->
            if (screen is TitleScreen || screen is ChatScreen || screen is ContainerScreen ||
                screen is PauseScreen || screen is OptionsScreen
            ) {
                // Consume the matching text event before changing screens on the next tick.
                ScreenKeyboardEvents.allowKeyPress(screen).register { _, event ->
                    val ctrl = event.hasControlDown() || client.hasControlDown()
                    val alt = event.hasAltDown() || client.hasAltDown()
                    val open = (mapping.matches(event) && (screen !is ChatScreen || ctrl)) ||
                        (alt && event.key() == InputConstants.KEY_SPACE)
                    if (open) pending = screen
                    !open
                }
                ScreenKeyboardEvents.allowCharType(screen).register { _, _ -> pending !== screen }
                ScreenMouseEvents.allowMouseClick(screen).register { _, event ->
                    val open = mapping.matchesMouse(event)
                    if (open) pending = screen
                    !open
                }
            }
        }

        var chordHeld = false
        ClientTickEvents.START_CLIENT_TICK.register { client ->
            val current = client.gui.screen()
            val chord = client.hasAltDown() && InputConstants.isKeyDown(InputConstants.KEY_SPACE)
            var pressed = chord && !chordHeld
            chordHeld = chord
            while (mapping.consumeClick()) pressed = true
            val requested = pending != null && pending === current
            pending = null
            val fromPlay = pressed && current == null && client.player != null
            if ((requested || fromPlay) && client.gui.overlay() == null) {
                if (current is ContainerScreen && (current.menu !== client.player?.containerMenu ||
                        !current.menu.carried.isEmpty || current.isDragging)) return@register
                catalog.refresh(client, retry = true)
                open(client, current, catalog)
            } else if (current is SearchScreen) {
                catalog.refresh(client)
            }
        }
    }

    private fun open(client: Minecraft, parent: Screen?, catalog: ItemCatalog) {
        val player = client.player
        val level = client.level
        val focus = parent?.focused as? AbstractWidget
        val draft = if (parent is ChatScreen && focus is EditBox) ChatDraft.capture(focus) else null
        val chest = parent as? ContainerScreen
        val screen = SearchScreen(catalog::snapshot, catalog::icon, chest != null || parent is ChatScreen, preferences) {
            val valid = client.player === player && client.level === level &&
                (chest == null || player?.containerMenu === chest.menu)
            client.gui.setScreen(if (valid) parent else null)
            if (valid && parent != null && client.gui.screen() === parent) {
                if (draft != null) draft.restore(parent)
                else if (focus != null) {
                    parent.focused = parent.children().filterIsInstance<AbstractWidget>()
                        .firstOrNull { it.message == focus.message }
                }
            }
        }
        client.gui.setScreen(screen)
    }
}

private data class ChatDraft(val text: String, val cursor: Int, val anchor: Int) {
    companion object {
        fun capture(field: EditBox): ChatDraft {
            // 26.3 exposes selected text but no anchor getter. Moving only the cursor
            // to zero measures the anchor even with duplicate substrings in the draft.
            val cursor = field.cursorPosition
            field.setCursorPosition(0)
            val anchor = field.highlighted.length
            field.setCursorPosition(cursor)
            return ChatDraft(field.value, cursor, anchor)
        }
    }

    fun restore(parent: Screen) {
        val field = parent.children().filterIsInstance<EditBox>().first()
        parent.focused = field
        field.value = text
        field.setHighlightPos(anchor)
        field.setCursorPosition(cursor)
    }
}
