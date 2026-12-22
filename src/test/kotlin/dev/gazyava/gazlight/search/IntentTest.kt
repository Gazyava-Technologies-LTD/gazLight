package dev.gazyava.gazlight.search

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class IntentTest {
    private val diamond = ItemHit("minecraft:diamond", "Алмаз")
    private val torch = ItemHit("minecraft:torch", "Факел", true, facts = ItemFacts(light = 14))
    private val food = ItemHit("example:sushi", "Суши", facts = ItemFacts(food = 4))
    private val wings = ItemHit("minecraft:elytra", "Элитры")
    private val anvil = ItemHit("minecraft:anvil", "Наковальня", true)
    private val shell = ItemHit("minecraft:turtle_helmet", "Черепаший панцирь")
    private val index = ItemIndex(listOf(diamond, torch, food, wings, anvil, shell))

    @Test fun categoriesAndSynonymsOnlyReturnRealItems() {
        for ((words, hit) in listOf(
            listOf("food", "поесть") to food, listOf("light", "освещение") to torch,
            listOf("flight", "полёт") to wings, listOf("repairs", "ремонт") to anvil,
            listOf("water breathing", "дышать под водой") to shell
        )) for (word in words) {
            assertEquals(word, listOf(hit), index.filter(word))
            assertEquals(MatchKind.INTENT, index.search(word).results.first().trace.kind)
        }
        assertEquals(Proposal.Performance, index.search("производительность").query.proposals.single())
        assertEquals(Proposal.Performance, index.search("FPS").query.proposals.single())
        assertEquals(diamond, index.filter("бриллиант").single())
        assertEquals(MatchKind.SYNONYM, index.search("gem").results.single().trace.kind)
        assertTrue(index.filter("\"gem\"").isEmpty())
        assertTrue(index.filter("поесть mod:minecraft").isEmpty())
        val direct = ItemHit("minecraft:light", "Свет")
        assertEquals(direct, ItemIndex(listOf(torch, direct)).filter("light").first())
    }

    @Test fun capturesTypedProposalsWithoutReturningActionableItems() {
        val prompts = listOf(
            listOf("brightness 80%", "яркость 80") to Proposal.Percent("brightness", 80),
            listOf("volume 0", "громкость 0 %") to Proposal.Percent("volume", 0),
            listOf("nearest storage diamond", "ближайший сундук diamond") to Proposal.Storage("diamond"),
            listOf("nearest known storage", "ближайшее хранилище") to Proposal.Storage(""),
            listOf("last death", "последняя смерть") to Proposal.Death,
            listOf("split 1456", "разделить 1456 64") to Proposal.Stacks(1456, 64),
            listOf("to nether -8.5 2 0", "в незер -8.5 2 0") to
                Proposal.Coordinates("nether", BigDecimal("-8.5"), BigDecimal("2"), BigDecimal.ZERO)
        )
        for ((inputs, expected) in prompts) for (input in inputs) {
            val page = index.search(input)
            assertTrue(page.results.isEmpty())
            assertEquals(input, expected, page.query.proposals.single())
        }
        for (input in listOf("convert -5 16", "перевести -5 16")) {
            assertEquals(listOf("nether", "overworld"), index.search(input).query.proposals.map { it.key })
        }
        assertTrue(index.search("# volume 50").query.proposals.isEmpty())
        assertTrue(index.search("\"volume 50\"").query.proposals.isEmpty())
        assertTrue(index.search("volume 50", SearchContext(ItemScope.FAVORITES)).query.proposals.isEmpty())
    }

    @Test fun invalidArgumentsFailClosed() {
        for (input in listOf("brightness", "volume 120%", "громкость -1", "last death now", "стаки 0",
            "stacks 22 0", "split 8 100", "split 123456789123", "nether 1", "convert 1e99 1",
            "в ад 0 30000001", "в незер 1 + 2", "nearest chest /give")) {
            val page = index.search(input)
            assertEquals(input, SearchIssue.INVALID_CAPTURE, page.query.issue)
            assertTrue(page.results.isEmpty() && page.query.proposals.isEmpty())
        }
    }

    @Test fun aliasesAreSingleActionReferencesConstrainedByFiltersScopeAndAvailability() {
        val page = index.search("Покажи алмаз")
        assertEquals(Alias(AliasAction.PREVIEW, diamond.id), page.query.alias)
        assertEquals(diamond, page.results.single().hit)
        assertEquals(AliasAction.ACTIONS, index.search("torch menu").query.alias?.action)
        assertTrue(index.filter("torch menu type:item").isEmpty())
        assertTrue(index.search("torch menu", SearchContext(ItemScope.FAVORITES)).results.isEmpty())
        assertNull(index.search("\"torch menu\"").query.alias)
        assertNull(index.search("> torch menu").query.alias)
        assertEquals(SearchIssue.UNAVAILABLE, ItemIndex(listOf(torch)).search("gem info").query.issue)
        val direct = ItemHit("mod:direct", "Покажи алмаз")
        assertEquals(direct, ItemIndex(listOf(diamond, direct)).filter("покажи алмаз").first())
    }

    @Test fun strictReaderRejectsAmbiguousNamesChainsExecutablePayloadsAndExcessiveDepth() {
        val source = checkNotNull(javaClass.getResourceAsStream("/gazlight/search.json")).bufferedReader().use { it.readText() }
        val invalid = listOf(
            source.replace("gem info", ">diamond"), source.replace("gem info", "/give"),
            source.replace("gem info", "  TORCH  MENU "), source.replace("gem info", "brightness 42"),
            source.replace("gazlight:preview", "gazlight:actions\",\"action\":\"gazlight:actions"),
            source.replace("gazlight:preview", "gem info"), source.replace("gazlight:preview", "torch menu"),
            source.replace("gazlight:preview", "shell"), source.replace("minecraft:diamond", "file:../path"),
            source.replace("minecraft:diamond", "https://example.org"),
            source.replace("\"gem\": [\"diamond\"", "\"gem\": [\"gem\""),
            source.replace("\"gem\": [\"diamond\"", "\"gem\": [\"torch menu\""),
            source.replace("\"item\":", "\"auto\":true,\"item\":"),
            source.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"),
            source.replace("\"schemaVersion\": 1", "\"schemaVersion\": 1,\"schemaVersion\":1"),
            source.replace("\"food\": [", "\"food\": " + "[".repeat(2000)),
            source + "{}", source + " ".repeat(65_536), "{/* comment */}", "{}"
        )
        for ((n, data) in invalid.withIndex()) {
            assertNotEquals(source, data)
            assertThrows("dictionary case $n", Exception::class.java) { IntentDictionary.parse(data) }
        }
        assertEquals(diamond, index.filter("gem").single())
    }
}
