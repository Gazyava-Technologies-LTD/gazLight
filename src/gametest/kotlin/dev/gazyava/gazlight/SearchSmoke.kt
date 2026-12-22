package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants
import dev.gazyava.gazlight.search.SearchIssue
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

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
        onClient { check(!(it.gui.screen() as SearchScreen).panelBlurReady) }
        checkIssue("damage:>6", SearchIssue.WORLD)
        checkLanguages("Diamond")
        input.pressKey(InputConstants.KEY_DOWN)
        onClient { check((it.gui.screen() as SearchScreen).selectedItem?.id != "minecraft:diamond") }
        input.typeChars("_impossible")
        awaitResults()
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
        val options = onClient { OptionsScreen(title, it.options) }
        setScreen { options }
        input.pressKey(InputConstants.KEY_H)
        waitForScreen(SearchScreen::class.java)
        input.pressKey(InputConstants.KEY_ESCAPE)
        onClient { check(it.gui.screen() === options) }
        input.pressKey(InputConstants.KEY_ESCAPE)
        waitForScreen(TitleScreen::class.java)

        worldBuilder().create().use { world ->
            world.connection.waitForChunksRender()
            waitForScreen(null)
            world.server.runOnServer<Exception> {
                check(it.playerList.players.single().inventory.add(ItemStack(Items.DIAMOND, 12)))
            }
            waitFor { client ->
                client.player!!.inventory.nonEquipmentItems.any { it.item === Items.DIAMOND && it.count() == 12 }
            }
            input.pressKey(InputConstants.KEY_H)
            waitForScreen(SearchScreen::class.java)
            input.typeChars("minecraft:iron_ingot")
            awaitResults()
            onClient {
                check((it.gui.screen() as SearchScreen).selectedItem?.id == "minecraft:iron_ingot")
                check(!it.mouseHandler.isMouseGrabbed)
            }
            takeScreenshot("iron")
            onClient { it.gui.toastManager().clear() }
            checkRapidEdits()
            checkFilters()
            checkDictionary()
            checkRanking()
            measureSearch()
            input.pressKey(InputConstants.KEY_W)
            onClient { check(!it.options.keyUp.isDown) }
            input.pressKey(InputConstants.KEY_ESCAPE)
            world.server.prepareDuskScene()
            waitTicks(24)
            world.connection.waitForChunksRender()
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
            checkLanguages("Алмаз")
            // The test inventory triggers recipe and advancement toasts over the header.
            val hideHud = onClient {
                it.gui.toastManager().clear()
                !it.gui.hud.isHidden
            }
            if (hideHud) onClient { it.gui.hud.toggle() }
            input.resizeWindow(1586, 992)
            onClient {
                it.options.guiScale().set(2)
                it.resizeGui()
            }
            input.setCursorPos(4.0, 4.0)
            waitTicks(10)
            input.pressKey(InputConstants.KEY_HOME)
            input.pressKey(InputConstants.KEY_END)
            checkGlassShot(takeScreenshot("glass-list"), detail = false)
            input.pressKey(InputConstants.KEY_RETURN)
            waitTicks(6)
            input.pressKey(InputConstants.KEY_END)
            checkGlassShot(takeScreenshot("glass-detail"), detail = true)
            input.pressKey(InputConstants.KEY_ESCAPE)
            onClient { check((it.gui.screen() as SearchScreen).selectedItem?.id == "minecraft:diamond") }
            checkGlassBlur()
            checkGlassInput()
            input.resizeWindow(1920, 1080)
            onClient {
                it.options.guiScale().set(3)
                it.resizeGui()
            }
            waitTicks(6)
            onClient { check((it.gui.screen() as SearchScreen).panelBlurReady) }
            checkStaticPanel()
            takeScreenshot("glass-3x")
            checkGlassResize()
            if (hideHud) onClient { it.gui.hud.toggle() }
            input.resizeWindow(1024, 640)
            onClient {
                it.options.guiScale().set(2)
                it.resizeGui()
            }
            waitTicks(6)
            takeScreenshot("almaz-2x")
            onClient {
                it.options.guiScale().set(1)
                it.resizeGui()
            }
            waitTicks(6)
            takeScreenshot("almaz-1x")
            val previousPreview = checkNavigation(1, 1024, 640)
            input.resizeWindow(854, 480)
            onClient {
                it.options.guiScale().set(2)
                it.resizeGui()
            }
            waitTicks(4)
            checkNavigation(2, 854, 480, previousPreview)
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
