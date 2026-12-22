package dev.gazyava.gazlight.search

import org.junit.Assert.*
import org.junit.Test

class FilterTest {
    private val blade = ItemHit("minecraft:diamond_sword", "Алмазный меч", facts = ItemFacts(
        setOf("minecraft:swords", "minecraft:weapons"), 1, 7.0, 1561, rarity = "common", enchantable = true
    ))
    private val food = ItemHit("minecraft:bread", "Хлеб", facts = ItemFacts(stack = 64, food = 5, enchantable = false))
    private val lamp = ItemHit("example:blue_lamp", "Синий фонарь", true, facts = ItemFacts(
        tags = setOf("example:blue_lights"), stack = 64, rarity = "rare", light = 14
    ))
    private val unknown = ItemHit("mod:unknown", "Без данных", true)
    private val index = ItemIndex(listOf(blade, food, lamp, unknown))

    @Test fun combinesTypesNamesAndRealUnits() {
        for (text in listOf(
            "type:sword damage:>6", "damage:7 stack:<=1 меч", "durability:>=1560 durability:<1562",
            """tag:"minecraft:swords" tag:weapons""", "enchantable:true rarity:common", "# minecraft:diamond_sword"
        )) assertEquals(text, listOf(blade), index.filter(text))
        assertEquals(listOf(food), index.filter("food:>4 stack:64 type:item"))
        assertEquals(listOf(food), index.filter("enchantable:false"))
        assertEquals(listOf(lamp), index.filter("""MOD:example type:block tag:"example:blue_lights" light:>=14"""))
        assertEquals(listOf(unknown), index.filter("mod:mod type:block"))
    }

    @Test fun unknownPropertiesAreNotZero() {
        for (field in listOf("food", "light", "stack", "damage", "durability")) {
            assertTrue(index.filter("$field:<=0").isEmpty())
            assertFalse(unknown in index.filter("$field:>=0"))
        }
        assertEquals(SearchIssue.WORLD, ItemIndex(listOf(unknown)).search("stack:64").query.issue)
    }

    @Test fun syntaxErrorsCannotTurnIntoUnfilteredResults() {
        val invalid = mapOf(
            "tag:\"bad" to SearchIssue.QUOTE, "stack:" to SearchIssue.VALUE, "food:NaN" to SearchIssue.VALUE,
            "stack:>32 stack:<=32" to SearchIssue.CONFLICT, "food:>4 food:<5" to SearchIssue.CONFLICT,
            "durability:>8 durability:5" to SearchIssue.CONFLICT, "mod:one mod:two" to SearchIssue.CONFLICT,
            "damage:>1+2" to SearchIssue.VALUE, "type:invalid" to SearchIssue.VALUE,
            "color:red" to SearchIssue.FIELD, "a".repeat(257) to SearchIssue.TOO_LONG,
            "\"\"" to SearchIssue.VALUE
        )
        for ((text, expected) in invalid) {
            val page = index.search(text)
            assertEquals(text, expected, page.query.issue)
            assertTrue(page.results.isEmpty())
        }
    }

    @Test fun routingDoesNotRewriteCommandsOrInterpretQuotedPrefixes() {
        val command = """  /give @p[distance=..4] minecraft:stone  2  """
        assertEquals(command.trimStart(), Query.parse(command).command)
        assertEquals(command, Query.parse(command).raw)
        for (route in Route.entries.filter { it.prefix != null }) {
            assertEquals(route, Query.parse("  ${route.prefix}").route)
            assertEquals(Route.SEARCH, Query.parse("word ${route.prefix}").route)
            assertEquals(Route.SEARCH, Query.parse("\"${route.prefix}word\"").route)
        }
        val example = ItemHit("x:literal", "#test")
        val literal = ItemIndex(listOf(example, ItemHit("x:test", "Test")))
        assertEquals(listOf(example), literal.filter("\"#test\""))
        assertEquals(Route.ITEMS, index.search("#").query.route)
        assertEquals(4, index.search("#").total)
        assertTrue(index.search("?").results.isEmpty())
        assertTrue(index.search(command).results.isEmpty())
    }

    @Test fun scopeAndFiltersRunBeforeTruncation() {
        val page = index.search("stack:64", SearchContext(scope = ItemScope.BLOCKS), limit = 1)
        assertEquals(1, page.total)
        assertEquals(lamp, page.results.single().hit)
        assertTrue(index.search("mod:example", SearchContext(scope = ItemScope.ITEMS)).results.isEmpty())
    }

    @Test fun exactRegistryPathBeatsLongerPathsInsideTag() {
        val facts = ItemFacts(tags = setOf("minecraft:logs"))
        val plain = ItemHit("minecraft:oak_log", "Дубовое бревно", true, facts = facts)
        val dark = ItemHit("minecraft:dark_oak_log", "Бревно тёмного дуба", true, facts = facts)
        val logs = ItemIndex(listOf(dark, plain))
        assertEquals(listOf(plain, dark), logs.filter("""mod:minecraft oak_log tag:"minecraft:logs""""))
        assertEquals(MatchKind.NAME, logs.search("oak_log").results.first().trace.kind)
    }
}
