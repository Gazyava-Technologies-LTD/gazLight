package dev.gazyava.gazlight.platform

import com.mojang.blaze3d.platform.InputConstants
import dev.gazyava.gazlight.persistence.DisplaySettings
import dev.gazyava.gazlight.ui.PanelFonts
import dev.gazyava.gazlight.ui.Preferences
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.fabricmc.loader.api.FabricLoader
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
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture

class GazLightClient : ClientModInitializer {
    private val settings = DisplaySettings(FabricLoader.getInstance().configDir.resolve("gazlight.json"))
    private val log = LoggerFactory.getLogger("gazlight")
    private val preferences = try {
        settings.load()
    } catch (error: Exception) {
        log.warn("Cannot load gazLight display settings. Using defaults ({})", error.javaClass.simpleName)
        Preferences()
    }

    override fun onInitializeClient() {
        CompletableFuture.runAsync(PanelFonts::prepare).whenComplete { _, failure ->
            if (failure != null) log.warn("Cannot prepare system typefaces ({})", failure.javaClass.simpleName)
        }
        val search = ClientSearch(Minecraft.getInstance())
        LevelRenderEvents.END_MAIN.register {
            (Minecraft.getInstance().gui.screen() as? SearchScreen)?.captureBackground()
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register {
            search.close()
            try {
                settings.save(preferences)
            } catch (error: Exception) {
                log.warn("Cannot save gazLight display settings ({})", error.javaClass.simpleName)
            }
        }
        val mapping = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.gazlight.search", InputConstants.KEY_G, KeyMapping.Category.MISC)
        )
        val catalog = ItemCatalog(search)
        catalog.register()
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

        var connection = Minecraft.getInstance().connection
        var level = Minecraft.getInstance().level
        var player = Minecraft.getInstance().player
        var chordHeld = false
        ClientTickEvents.START_CLIENT_TICK.register { client ->
            if (client.connection !== connection || client.level !== level || client.player !== player) {
                connection = client.connection
                level = client.level
                player = client.player
                preferences.resetSession()
                catalog.invalidate(newSession = true)
            }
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
                open(client, current, catalog, search)
            } else if (client.gui.overlay() == null && (current is SearchScreen || current is TitleScreen || level != null)) {
                catalog.refresh(client)
            }
        }
    }

    private fun open(client: Minecraft, parent: Screen?, catalog: ItemCatalog, search: ClientSearch) {
        val player = client.player
        val level = client.level
        val focus = parent?.focused as? AbstractWidget
        val draft = if (parent is ChatScreen && focus is EditBox) ChatDraft.capture(focus) else null
        val chest = parent as? ContainerScreen
        val screen = SearchScreen(
            catalog::snapshot, catalog::icon, catalog::inventoryCount,
            chest != null || parent is ChatScreen, preferences, { catalog.context(client, preferences) },
            search, search::dismiss
        ) {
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
