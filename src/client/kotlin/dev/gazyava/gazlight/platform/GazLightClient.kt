package dev.gazyava.gazlight.platform

import com.mojang.blaze3d.platform.InputConstants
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
import net.minecraft.client.gui.screens.TitleScreen

class GazLightClient : ClientModInitializer {
    override fun onInitializeClient() {
        val mapping = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.gazlight.search", InputConstants.KEY_G, KeyMapping.Category.MISC)
        )
        val catalog = ItemCatalog()
        var pending: TitleScreen? = null
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen is TitleScreen) {
                // Wait until the next tick so the opening key's text event stays on the title.
                ScreenKeyboardEvents.allowKeyPress(screen).register { _, event ->
                    val open = mapping.matches(event) ||
                        (event.hasAltDown() && event.key() == InputConstants.KEY_SPACE)
                    if (open) pending = screen
                    !open
                }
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
            val fromTitle = pending != null && pending === current
            pending = null
            val fromPlay = pressed && current == null && client.player != null
            if ((fromTitle || fromPlay) && client.gui.overlay() == null) {
                catalog.refresh(client, retry = true)
                open(client, current as? TitleScreen, catalog)
            } else if (current is SearchScreen) {
                catalog.refresh(client)
            }
        }
    }

    private fun open(client: Minecraft, title: TitleScreen?, catalog: ItemCatalog) {
        val previous = title?.focused as? AbstractWidget
        val screen = SearchScreen(catalog::snapshot, catalog::icon) {
            client.gui.setScreen(title)
            // Vanilla rebuilds the title buttons when the screen is reattached.
            if (title != null && previous != null && client.gui.screen() === title) {
                title.focused = title.children().filterIsInstance<AbstractWidget>()
                    .firstOrNull { it.message == previous.message }
            }
        }
        client.gui.setScreen(screen)
    }
}
