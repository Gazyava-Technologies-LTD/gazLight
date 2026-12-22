package dev.gazyava.gazlight

import com.mojang.blaze3d.platform.InputConstants as Keys
import dev.gazyava.gazlight.search.MatchKind
import dev.gazyava.gazlight.search.Proposal
import dev.gazyava.gazlight.search.RankTrace
import dev.gazyava.gazlight.search.SearchIssue
import dev.gazyava.gazlight.ui.Layer
import dev.gazyava.gazlight.ui.SearchScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.components.EditBox

internal fun ClientGameTestContext.enterQuery(text: String) {
    runOnClient<Exception> { (it.gui.screen()!!.focused as EditBox).value = "" }
    input.typeChars(text)
    awaitResults()
}

internal fun ClientGameTestContext.awaitResults() {
    waitFor { !(it.gui.screen() as SearchScreen).searchPending }
}

internal fun ClientGameTestContext.checkRapidEdits() {
    runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        val field = screen.focused as EditBox
        repeat(40) { n -> field.value = if (n % 2 == 0) "d" else "type:block" }
        field.value = "minecraft:iron_ingot"
        check(screen.searchPending && screen.selectedItem == null && screen.selectedTrace == null)
    }
    awaitResults()
    waitTicks(4)
    runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        check(screen.selectedItem?.id == "minecraft:iron_ingot")
        check(screen.engineNanos > 0)
    }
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

internal fun ClientGameTestContext.checkIssue(text: String, expected: SearchIssue) {
    enterQuery(text)
    waitFor { (it.gui.screen() as SearchScreen).searchIssue == expected }
    runOnClient<Exception> { check((it.gui.screen() as SearchScreen).selectedItem == null) }
}

internal fun ClientGameTestContext.checkFilters() {
    for ((query, id) in listOf(
        "type:sword damage:>6 diamond" to "diamond_sword",
        "diamond_sword enchantable:true durability:>=1500" to "diamond_sword",
        "food:>4 stack:64 bread" to "bread",
        "light:>=14 type:block glowstone" to "glowstone",
        "mod:minecraft oak_log tag:\"minecraft:logs\"" to "oak_log",
        "rarity:common iron_ingot" to "iron_ingot"
    )) {
        enterQuery(query)
        runOnClient<Exception> {
            val screen = it.gui.screen() as SearchScreen
            check(screen.selectedItem?.id == "minecraft:$id") {
                "$query expected $id, got ${screen.selectedItem?.id}, issue=${screen.searchIssue}"
            }
        }
    }
    checkIssue("stack:>64 stack:<=64", SearchIssue.CONFLICT)
    checkIssue("tag:\"minecraft:logs", SearchIssue.QUOTE)
    checkIssue("/give @s minecraft:diamond", SearchIssue.UNAVAILABLE)
}

internal fun ClientGameTestContext.checkDictionary() {
    fun verify(check: (SearchScreen) -> Boolean) = runOnClient<Exception> {
        val screen = it.gui.screen() as SearchScreen
        check(check(screen)) { "Layer ${screen.layer}, id ${screen.selectedItem?.id}, proposal ${screen.selectedProposal?.key}" }
    }
    enterQuery("бриллиант")
    verify { it.selectedItem?.id == "minecraft:diamond" }
    enterQuery("полёт")
    verify { it.selectedItem?.id == "minecraft:elytra" }
    enterQuery("покажи алмаз")
    verify { it.selectedItem?.id == "minecraft:diamond" && it.layer == Layer.LIST }
    input.pressKey(Keys.KEY_RETURN)
    verify { it.layer == Layer.PREVIEW }
    input.pressKey(Keys.KEY_ESCAPE)
    enterQuery("torch menu")
    verify { it.selectedItem?.id == "minecraft:torch" && it.layer == Layer.LIST }
    input.pressKey(Keys.KEY_RETURN)
    verify { it.layer == Layer.ACTIONS }
    input.pressKey(Keys.KEY_ESCAPE)

    val before = computeOnClient<Double, Exception> { it.options.gamma().get() }
    enterQuery("яркость 70%")
    verify { it.selectedProposal == Proposal.Percent("brightness", 70) && it.selectedItem == null }
    input.pressKey(Keys.KEY_RETURN)
    verify { it.layer == Layer.PREVIEW && it.selectedItem == null }
    input.pressKey(Keys.KEY_ESCAPE)
    checkIssue("brightness 170%", SearchIssue.INVALID_CAPTURE)
    runOnClient<Exception> { check(it.options.gamma().get() == before) }

    enterQuery("перевести -80 256")
    verify { it.selectedProposal?.key == "nether" }
    input.pressKey(Keys.KEY_DOWN)
    verify { it.selectedProposal?.key == "overworld" }
    takeScreenshot("intents")
    input.pressKey(Keys.KEY_RETURN)
    verify { it.layer == Layer.PREVIEW && it.selectedProposal?.key == "overworld" }
    input.pressKey(Keys.KEY_ESCAPE)
    enterQuery("?")
    takeScreenshot("help")
}

internal fun ClientGameTestContext.checkRanking() {
    fun trace(): RankTrace {
        awaitResults()
        return computeOnClient<RankTrace, Exception> {
            requireNotNull((it.gui.screen() as SearchScreen).selectedTrace)
        }
    }
    val keys = input
    enterQuery("! фдьфя")
    val personalized = trace()
    check(personalized.kind == MatchKind.LAYOUT_TRANSLITERATION && personalized.matched == "алмаз")
    check(personalized.availability > 0 && personalized.context > 0)
    check(personalized.frequency > 0 && personalized.recency > 0)
    keys.pressKey(Keys.KEY_RETURN)
    waitTicks(4)
    takeScreenshot("rank")
    keys.pressKey(Keys.KEY_ESCAPE)
    keys.holdControl()
    keys.pressKey(Keys.KEY_COMMA)
    keys.releaseControl()
    repeat(3) { keys.pressKey(Keys.KEY_DOWN) }
    keys.pressKey(Keys.KEY_RETURN)
    val plain = trace()
    check(plain.score == plain.lexical && plain.matched == "алмаз")
    keys.pressKey(Keys.KEY_RETURN)
    check(trace().frequency == 0.0 && trace().context > 0)
    keys.pressKey(Keys.KEY_DOWN)
    keys.pressKey(Keys.KEY_RETURN)
    keys.pressKey(Keys.KEY_DOWN)
    keys.pressKey(Keys.KEY_RETURN)
    runOnClient<Exception> { check((it.gui.screen() as SearchScreen).layer == Layer.WEIGHTS) }
    keys.pressKey(Keys.KEY_RIGHT)
    check(trace().lexical > plain.lexical)
    waitTicks(4)
    takeScreenshot("weights")
    keys.pressKey(Keys.KEY_UP)
    keys.pressKey(Keys.KEY_RETURN)
    check(trace().lexical == plain.lexical)
    keys.pressKey(Keys.KEY_ESCAPE)
    runOnClient<Exception> { check((it.gui.screen() as SearchScreen).layer == Layer.SETTINGS) }
    keys.pressKey(Keys.KEY_UP)
    keys.pressKey(Keys.KEY_RETURN)
    keys.pressKey(Keys.KEY_ESCAPE)
    enterQuery("diamond")
    check(trace().frequency == 0.0)
}
