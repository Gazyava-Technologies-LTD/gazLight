package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants as Keys
import dev.gazyava.gazlight.ui.Box
import dev.gazyava.gazlight.ui.Category
import dev.gazyava.gazlight.ui.Layer
import dev.gazyava.gazlight.ui.PanelLayout
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.components.EditBox

internal fun ClientGameTestContext.checkNavigation(scale: Int, width: Int, height: Int, previousPreview: String? = null): String {
    val ui = PanelLayout(width / scale, height / scale)
    fun click(box: Box) {
        input.setCursorPos(box.centerX * scale.toDouble(), box.centerY * scale.toDouble())
        input.pressMouse(Keys.MOUSE_BUTTON_LEFT)
    }
    fun verify(check: (SearchScreen) -> Boolean) = runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        check(check(screen)) { "Scale $scale, width $width, layer ${screen.layer}, id ${screen.selectedItem?.id}" }
    }
    fun ctrl(key: Int) {
        input.holdControl()
        input.pressKey(key)
        input.releaseControl()
    }
    val suffix = "$width-${scale}x"
    val second = previousPreview ?: "minecraft:deepslate_diamond_ore"
    click(ui.row(1))
    verify { it.selectedItem?.id == second && (it.selectedTrace!!.frequency > 0) == (previousPreview != null) }
    input.pressKey(Keys.KEY_UP)
    verify { it.selectedItem?.id == "minecraft:diamond" }
    input.scroll(-1.0)
    verify { it.selectedItem?.id == second }
    input.scroll(1.0)
    verify { it.selectedItem?.id == "minecraft:diamond" }
    input.pressKey(Keys.KEY_PAGEDOWN)
    val target = computeOnClient<String, Exception> { (it.gui.screen() as SearchScreen).selectedItem!!.id }
    click(ui.previewButton)
    verify { it.layer == Layer.PREVIEW }
    waitTicks(4)
    takeScreenshot("preview-$suffix")
    ctrl(Keys.KEY_K)
    verify { it.layer == Layer.ACTIONS }
    input.pressKey(Keys.KEY_ESCAPE)
    verify { it.layer == Layer.PREVIEW && it.selectedItem?.id == target }
    input.pressKey(Keys.KEY_ESCAPE)
    verify { it.layer == Layer.LIST && it.selectedItem?.id == target }
    input.pressKey(Keys.KEY_PAGEUP)
    click(ui.actionButton)
    verify { it.layer == Layer.ACTIONS }
    input.typeChars("ignored")
    verify { (it.focused as EditBox).value == "алмаз" }
    waitTicks(4)
    takeScreenshot("actions-$suffix")
    click(ui.option(3, 2))
    click(ui.category)
    verify { it.layer == Layer.CATEGORIES }
    click(ui.option(4, Category.FAVORITES.ordinal))
    awaitResults()
    verify { it.category == Category.FAVORITES && it.selectedItem?.id == "minecraft:diamond" }
    ctrl(Keys.KEY_P)
    awaitResults()
    verify { it.selectedItem == null && it.layer == Layer.LIST }
    input.pressKey(Keys.KEY_RETURN)
    verify { it.layer == Layer.LIST }
    input.pressKey(Keys.KEY_ESCAPE)
    awaitResults()
    verify { it.category == Category.ALL && it.selectedItem?.id == "minecraft:diamond" }
    ctrl(Keys.KEY_COMMA)
    verify { it.layer == Layer.SETTINGS }
    checkStaticPanel()
    takeScreenshot("settings-$suffix")
    input.pressKey(Keys.KEY_RETURN)
    input.pressKey(Keys.KEY_DOWN)
    input.pressKey(Keys.KEY_RETURN)
    input.pressKey(Keys.KEY_ESCAPE)
    waitTicks(4)
    takeScreenshot("theme-$suffix")
    verify { (it.focused as EditBox).value == "алмаз" }
    if (scale == 2) {
        input.resizeWindow(640, 480)
        waitTicks(4)
        ctrl(Keys.KEY_COMMA)
        input.pressKey(Keys.KEY_RETURN)
        input.pressKey(Keys.KEY_ESCAPE)
        waitTicks(5)
        takeScreenshot("frost-small")
        ctrl(Keys.KEY_COMMA)
        input.pressKey(Keys.KEY_RETURN)
        input.pressKey(Keys.KEY_ESCAPE)
        ctrl(Keys.KEY_SPACE)
        waitTicks(5)
        verify { it.layer == Layer.PREVIEW }
        takeScreenshot("blockglass-small")
        input.pressKey(Keys.KEY_ESCAPE)
    }
    return target
}
