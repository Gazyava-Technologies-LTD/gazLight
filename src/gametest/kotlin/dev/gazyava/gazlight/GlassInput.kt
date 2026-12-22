package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants as Keys
import dev.gazyava.gazlight.ui.Box
import dev.gazyava.gazlight.ui.Layer
import dev.gazyava.gazlight.ui.PanelLayout
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.input.InputQuirks
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.PreeditEvent

internal fun ClientGameTestContext.checkGlassInput() {
    val root = PanelLayout(793, 496)
    val preview = PanelLayout(793, 496, true)
    fun click(box: Box) {
        input.setCursorPos(box.centerX * 2.0, box.centerY * 2.0)
        input.pressMouse(Keys.MOUSE_BUTTON_LEFT)
    }
    // TestInputImpl sends zero modifiers in 26.3. EditBox reads the actual event flags.
    fun chord(key: Int, code: Int, modifiers: Int) = runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        val event = KeyEvent(key, code, modifiers)
        check(screen.keyPressed(event))
        screen.keyReleased(event)
    }
    fun verify(check: (SearchScreen, EditBox) -> Boolean) = runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        val field = screen.focused as EditBox
        check(check(screen, field)) {
            "Layer ${screen.layer}, cursor ${field.cursorPosition}, selected ${field.highlighted.length}, length ${field.value.length}"
        }
    }

    enterQuery("?")
    click(root.category)
    verify { screen, _ -> screen.layer == Layer.LIST && "Как искать" in screen.narrationMessage.string }
    enterQuery("алмаз")
    input.setCursorPos(root.input.x * 2.0 + 1, root.input.centerY * 2.0)
    input.holdMouse(Keys.MOUSE_BUTTON_LEFT)
    input.setCursorPos(root.input.right * 2.0 - 4, root.input.centerY * 2.0)
    waitTick()
    input.releaseMouse(Keys.MOUSE_BUTTON_LEFT)
    verify { _, field -> field.highlighted == "алмаз" && field.cursorPosition == 5 }
    takeScreenshot("glass-selection")
    input.typeChars("железо")
    awaitResults()
    verify { screen, field -> field.value == "железо" && screen.selectedItem != null }

    val long = "ж".repeat(120)
    runOnClient<Exception> { (it.gui.screen()!!.focused as EditBox).value = long }
    awaitResults()
    input.pressKey(Keys.KEY_HOME)
    repeat(5) { chord(Keys.KEY_RIGHT, Keys.KEYCODE_RIGHT, Keys.MOD_SHIFT) }
    verify { _, field -> field.highlighted == "ж".repeat(5) && field.cursorPosition == 5 }
    input.pressKey(Keys.KEY_END)
    input.typeChars("алмаз")
    awaitResults()
    verify { _, field -> field.value == long + "алмаз" && field.cursorPosition == 125 }
    chord(Keys.KEY_A, Keys.KEYCODE_A, InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER)
    input.typeChars("алмаз")
    awaitResults()
    verify { screen, field -> field.value == "алмаз" && screen.selectedItem?.id == "minecraft:diamond" }
    runOnClient<Exception> {
        check(it.gui.screen()!!.preeditUpdated(PreeditEvent.fromSdlTextEditing("аз", 1, 0)))
    }
    waitTicks(2)
    verify { _, field -> field.value == "алмаз" }
    runOnClient<Exception> { check(it.gui.screen()!!.preeditUpdated(null)) }

    click(root.settings)
    verify { screen, _ -> screen.layer == Layer.SETTINGS }
    checkStaticPanel()
    input.pressKey(Keys.KEY_ESCAPE)
    click(root.previewButton)
    verify { screen, _ ->
        val spoken = screen.narrationMessage.string
        screen.layer == Layer.PREVIEW && "minecraft:diamond" in spoken && "12 шт." in spoken
    }
    click(preview.category)
    verify { screen, _ -> screen.layer == Layer.CATEGORIES }
    input.pressKey(Keys.KEY_ESCAPE)
    verify { screen, _ -> screen.layer == Layer.PREVIEW }
    click(preview.back)
    verify { screen, field -> screen.layer == Layer.LIST && field.value == "алмаз" }
    input.setCursorPos(4.0, 4.0)
}
