package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants as Keys
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ChestBlockEntity

internal fun ClientGameTestContext.checkChat() {
    input.pressKey(Keys.KEY_T)
    waitForScreen(ChatScreen::class.java)
    input.pressKey(Keys.KEY_G)
    input.typeChars("g дубль дубль")
    runOnClient<Exception> {
        val box = it.gui.screen()!!.focused as EditBox
        check(box.value == "g дубль дубль")
        box.setCursorPosition(2)
        box.setHighlightPos(7)
    }
    input.holdControl()
    input.pressKey(Keys.KEY_G)
    input.releaseControl()
    waitForScreen(SearchScreen::class.java)
    input.typeChars("diamond")
    input.pressKey(Keys.KEY_ESCAPE)
    waitForScreen(ChatScreen::class.java)
    runOnClient<Exception> {
        val box = it.gui.screen()!!.focused as EditBox
        check(box.value == "g дубль дубль" && box.cursorPosition == 2 && box.highlighted == "дубль")
    }
    input.pressKey(Keys.KEY_ESCAPE)
    waitForScreen(null)
}

internal fun ClientGameTestContext.checkChest(server: TestServerContext) {
    server.runOnServer<Exception> {
        val player = it.playerList.players.single()
        val pos = player.blockPosition().east()
        val level = player.level()
        check(level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState()))
        check(player.openMenu(level.getBlockEntity(pos) as ChestBlockEntity).isPresent)
    }
    waitForScreen(ContainerScreen::class.java)
    val chest = computeOnClient<ContainerScreen, Exception> { it.gui.screen() as ContainerScreen }
    input.pressKey(Keys.KEY_G)
    waitForScreen(SearchScreen::class.java)
    input.pressKey(Keys.KEY_ESCAPE)
    runOnClient<Exception> {
        check(it.gui.screen() === chest && it.player!!.containerMenu === chest.menu)
    }
    input.pressKey(Keys.KEY_G)
    waitForScreen(SearchScreen::class.java)
    server.runOnServer<Exception> { it.playerList.players.single().closeContainer() }
    waitForScreen(null)
    waitTicks(3)
    runOnClient<Exception> {
        check(it.gui.screen() == null && it.player!!.containerMenu !== chest.menu)
    }
}
