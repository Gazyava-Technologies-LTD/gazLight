package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.TitleScreen

class SearchSmoke : FabricClientGameTest {
    private fun <T> ClientGameTestContext.onClient(action: (Minecraft) -> T): T =
        computeOnClient<T, Exception> { action(it) }

    override fun runTest(context: ClientGameTestContext) = with(context) {
        val origin = FabricLoader.getInstance().getModContainer("gazlight").orElseThrow().origin
        check(origin.paths.single().toString().endsWith(".jar")) { "Expected packaged mod" }
        val title = onClient { it.gui.screen() as TitleScreen }
        input.pressKey(InputConstants.KEY_TAB)
        val focus = onClient { (title.focused as AbstractWidget).message }
        input.pressKey(InputConstants.KEY_G)
        waitForScreen(SearchScreen::class.java)
        onClient { check((it.gui.screen()!!.focused as EditBox).value.isEmpty()) }
        input.typeChars("diamond")
        waitFor { (it.gui.screen() as SearchScreen).selectedItem?.id == "minecraft:diamond" }
        takeScreenshot("diamond")
        input.pressKey(InputConstants.KEY_DOWN)
        onClient { check((it.gui.screen() as SearchScreen).selectedItem?.id != "minecraft:diamond") }
        input.typeChars("_impossible")
        onClient { check((it.gui.screen() as SearchScreen).selectedItem == null) }
        takeScreenshot("empty")
        input.pressKey(InputConstants.KEY_ESCAPE)
        onClient {
            check(it.gui.screen() === title)
            check((title.focused as AbstractWidget).message == focus)
        }

        val binding = onClient { KeyMapping.get("key.gazlight.search")!! }
        onClient {
            binding.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_H))
            KeyMapping.resetMapping()
        }
        input.pressKey(InputConstants.KEY_G)
        onClient { check(it.gui.screen() === title) }
        input.pressKey(InputConstants.KEY_H)
        waitForScreen(SearchScreen::class.java)
        input.pressKey(InputConstants.KEY_ESCAPE)

        worldBuilder().create().use { world ->
            world.connection.waitForChunksRender()
            waitForScreen(null)
            input.pressKey(InputConstants.KEY_H)
            waitForScreen(SearchScreen::class.java)
            input.typeChars("minecraft:iron_ingot")
            onClient {
                check((it.gui.screen() as SearchScreen).selectedItem?.id == "minecraft:iron_ingot")
                check(!it.mouseHandler.isMouseGrabbed)
            }
            takeScreenshot("iron")
            input.pressKey(InputConstants.KEY_W)
            onClient { check(!it.options.keyUp.isDown) }
            input.pressKey(InputConstants.KEY_ESCAPE)
            input.holdAlt()
            input.holdKey(InputConstants.KEY_SPACE)
            waitTick()
            input.releaseKey(InputConstants.KEY_SPACE)
            input.releaseAlt()
            waitForScreen(SearchScreen::class.java)
            input.typeChars("алмаз")
            val reload = onClient {
                it.languageManager.selected = "ru_ru"
                it.reloadResourcePacks()
            }
            waitFor { reload.isDone && it.gui.overlay() == null }
            reload.get()
            waitFor { (it.gui.screen() as SearchScreen).selectedItem?.title == "Алмаз" }
            input.resizeWindow(1024, 640)
            onClient {
                it.options.guiScale().set(2)
                it.resizeGui()
            }
            waitTicks(2)
            takeScreenshot("almaz-2x")
            onClient {
                it.options.guiScale().set(1)
                it.resizeGui()
            }
            waitTicks(2)
            takeScreenshot("almaz-1x")
            checkNavigation(1, 1024, 640)
            input.resizeWindow(854, 480)
            onClient {
                it.options.guiScale().set(2)
                it.resizeGui()
            }
            waitTicks(4)
            checkNavigation(2, 854, 480)
            input.pressKey(InputConstants.KEY_ESCAPE)
            onClient {
                check(it.gui.screen() == null && it.mouseHandler.isMouseGrabbed)
                check(!it.options.keyUp.isDown)
                binding.setKey(binding.defaultKey)
                KeyMapping.resetMapping()
            }
            checkChat()
            checkChest(world.server)
        }
        Unit
    }
}
