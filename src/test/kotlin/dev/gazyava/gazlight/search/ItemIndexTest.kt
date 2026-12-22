package dev.gazyava.gazlight.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemIndexTest {
    private val block = ItemHit("minecraft:diamond_block", "Алмазный блок")
    private val ore = ItemHit("minecraft:deepslate_diamond_ore", "Алмазоносный глубинный сланец")
    private val gem = ItemHit("minecraft:diamond", "Алмаз")
    private val index = ItemIndex(listOf(block, gem, ore))

    @Test fun exactMatchesLeadAndOtherHitsUseStableIds() {
        for (query in listOf(" АЛМАЗ ", "Ｄiamond")) {
            assertEquals(listOf(gem, ore, block), index.filter(query))
        }
    }

    @Test fun fullIdMatchesContiguousTextOnly() {
        assertEquals(listOf(gem, block), index.filter("MINECRAFT:DIAMOND"))
        val other = ItemHit("example:alias", gem.id)
        assertEquals(listOf(gem, other), ItemIndex(listOf(other, gem)).filter(gem.id))
    }

    @Test fun matchesDisplayTextAndRegistryPathsWithoutChangingLabels() {
        for (query in listOf("алмазный\t  блок", "diamond block", "diamond_block")) {
            assertEquals(listOf(block), index.filter(query))
        }
    }

    @Test fun emptyAndUnmatchedInput() {
        assertTrue(index.filter("[.*]").isEmpty())
        assertEquals(listOf(ore, gem, block), index.filter("  "))
        assertTrue(ItemIndex(emptyList()).filter("").isEmpty())
    }

    @Test fun duplicateLabelsKeepTheirRegistryIdentities() {
        val other = ItemHit("example:blue_gem", gem.title)
        assertEquals(listOf(other, gem), ItemIndex(listOf(gem, other)).filter("алмаз"))
    }
}
