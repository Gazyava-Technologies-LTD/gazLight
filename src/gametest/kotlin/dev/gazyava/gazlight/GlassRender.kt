package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants as Keys
import dev.gazyava.gazlight.ui.Box
import dev.gazyava.gazlight.ui.Layer
import dev.gazyava.gazlight.ui.PanelLayout
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.components.EditBox
import java.nio.file.Path
import javax.imageio.ImageIO

/** Check the rendered frame independently of the selected hit. Allow for GPU and system font differences. */
internal fun checkGlassShot(path: Path, detail: Boolean) {
    val image = ImageIO.read(path.toFile())
    check(image.width == 1586 && image.height == 992)
    val layout = PanelLayout(793, 496, detail)
    val first = layout.row(0)
    fun pixels(box: Box, accept: (Int, Int, Int) -> Boolean): Int {
        var count = 0
        for (y in box.y * 2 until box.bottom * 2) for (x in box.x * 2 until box.right * 2) {
            val rgb = image.getRGB(x, y)
            if (accept((rgb shr 16) and 255, (rgb shr 8) and 255, rgb and 255)) count++
        }
        return count
    }

    fun diamond(area: Box) = pixels(area) { r, g, b -> r < 130 && g > 160 && b > 150 }
    val icon = diamond(first.copy(w = 38))
    check(icon > 80) { "Missing row icon in $path ($icon cyan pixels)" }
    val count = if (detail) {
        val area = layout.preview
        val hero = diamond(Box(area.centerX - 56, area.y + 12, 112, 115))
        check(hero > 3000) { "Missing large icon in $path ($hero cyan pixels)" }
        Box(area.right - 60, area.bottom - 86, 50, 20)
    } else Box(first.right - 56, first.y, 52, first.h)
    val glyphs = pixels(count) { r, g, b -> r > 165 && g > 165 && b > 165 }
    check(glyphs > 40) { "Missing quantity in $path ($glyphs light pixels)" }
}

internal fun ClientGameTestContext.checkGlassBlur() {
    val saved = computeOnClient<Int, Exception> {
        check((it.gui.screen() as SearchScreen).panelBlurReady)
        it.options.menuBackgroundBlurriness().get()
    }
    try {
        runOnClient<Exception> { it.options.menuBackgroundBlurriness().set(0) }
        waitTicks(4)
        runOnClient<Exception> {
            val screen = it.gui.screen() as SearchScreen
            check(!screen.panelBlurReady) { "Panel blur remained active with menu blur disabled" }
            check(screen.selectedItem?.id == "minecraft:diamond")
        }
    } finally {
        runOnClient<Exception> { it.options.menuBackgroundBlurriness().set(saved) }
    }
    waitFor { (it.gui.screen() as SearchScreen).panelBlurReady }
}

internal fun ClientGameTestContext.checkStaticPanel() {
    fun uploads() = computeOnClient<Long, Exception> { (it.gui.screen() as SearchScreen).panelUploads }
    waitTicks(5)
    val before = uploads()
    waitTicks(5)
    val repeated = uploads() - before
    check(repeated == 0L) { "Uploaded $repeated sheets for an unchanged panel in five ticks" }
}

/** At 1920×1080 a 3× card has a sidebar. A 4× card takes the whole body. */
internal fun ClientGameTestContext.checkGlassResize() {
    input.pressKey(Keys.KEY_RETURN)
    fun verify(scale: Int, layer: Layer) = runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        check(it.window.guiScale == scale && screen.layer == layer && screen.panelBlurReady)
        check(screen.selectedItem?.id == "minecraft:diamond")
        check((screen.focused as EditBox).value == "алмаз")
    }
    waitTicks(5)
    verify(3, Layer.PREVIEW)
    for (scale in listOf(4, 3)) {
        runOnClient<Exception> {
            it.options.guiScale().set(scale)
            it.resizeGui()
        }
        waitTicks(5)
        verify(scale, Layer.PREVIEW)
        takeScreenshot("glass-card-${scale}x")
    }
    input.pressKey(Keys.KEY_ESCAPE)
    verify(3, Layer.LIST)
}
