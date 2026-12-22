package dev.gazyava.gazlight

import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.components.EditBox

internal fun ClientGameTestContext.enterQuery(text: String) {
    runOnClient<Exception> { (it.gui.screen()!!.focused as EditBox).value = "" }
    input.typeChars(text)
}

internal fun ClientGameTestContext.checkLanguages(label: String) {
    for (query in listOf("алмаз", "diamond", "almaz", "фдьфя", "diamnd", "fkvfp", "вшфьщтв", label.lowercase())) {
        enterQuery(query)
        waitFor { (it.gui.screen() as SearchScreen).selectedItem?.id == "minecraft:diamond" }
        runOnClient<Exception> {
            val screen = it.gui.screen() as SearchScreen
            check(screen.selectedItem?.title == label)
            check((screen.focused as EditBox).value == query)
        }
    }
}
