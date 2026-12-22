package dev.gazyava.gazlight

import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.components.EditBox
import java.util.Locale

/** Measure real field changes through extraction of the first matching frame, excluding display scan-out. */
internal fun ClientGameTestContext.measureSearch() {
    val inputs = listOf("diamond", "алмаз", "фдьфя", "diamnd", "iron", "d", "type:sword damage:>6",
        "food:>4 stack:64", "бриллиант", "minecraft:iron_ingot")
    val engine = LongArray(100)
    val frame = LongArray(100)
    repeat(110) { i ->
        val text = inputs[i % inputs.size]
        runOnClient<Exception> { (it.gui.screen()!!.focused as EditBox).value = text }
        waitFor { client ->
            val screen = client.gui.screen() as SearchScreen
            return@waitFor !screen.searchPending && screen.visibleNanos > 0L
        }
        runOnClient<Exception> {
            val screen = it.gui.screen() as SearchScreen
            check(screen.selectedItem != null && screen.engineNanos > 0)
            check((screen.focused as EditBox).value == text)
            if (i >= 10) {
                engine[i - 10] = screen.engineNanos
                frame[i - 10] = screen.visibleNanos
            }
        }
    }
    fun report(name: String, data: LongArray) {
        data.sort()
        println(String.format(Locale.ROOT, "GAZLIGHT_TIMING %s n=100 p50=%.3fms p95=%.3fms p99=%.3fms",
            name, data[49] / 1e6, data[94] / 1e6, data[98] / 1e6))
    }
    report("engine", engine)
    report("firstFrameExtraction", frame)
}
