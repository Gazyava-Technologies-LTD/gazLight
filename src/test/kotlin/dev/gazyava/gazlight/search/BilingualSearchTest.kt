package dev.gazyava.gazlight.search

import org.junit.Assert.*
import org.junit.Test

class BilingualSearchTest {
    private val diamond = ItemHit("minecraft:diamond", "Алмаз")
    private val literal = ItemHit("example:literal", "фдьфя")
    private val axe = ItemHit("minecraft:diamond_axe", "Алмазный топор")
    private val index = ItemIndex(listOf(diamond, axe, literal))

    @Test fun alternateQueriesFindTheDiamond() {
        for (text in listOf("алмаз", "diamond", "almaz", "фдьфя", "diamnd", "fkvfp", "вшфьщтв")) {
            assertTrue(text, diamond in index.filter(text).take(2))
        }
    }

    @Test fun exactLabelWinsAgainstCorrectedText() {
        assertEquals(listOf(literal, diamond), index.filter("фдьфя").take(2))
        val results = index.search("фдьфя").results
        assertEquals(MatchKind.NAME, results.first().trace.kind)
        assertEquals(MatchKind.LAYOUT_TRANSLITERATION, results[1].trace.kind)
        assertEquals("алмаз", results[1].trace.matched)
    }

    @Test fun foreignNamesFindOriginalDisplayLabels() {
        val iron = ItemHit("minecraft:iron_ingot", "Железо")
        assertEquals(iron, ItemIndex(listOf(iron)).filter(";tktpj").single())
        val block = ItemHit("example:spark", "Lumière", true, listOf("Glow Stone", "Светящийся блок"))
        val foreign = ItemIndex(listOf(block))
        for (text in listOf("glow stone", "свет блок", "gs", "сб", "светящ", "umiè", "example:spark")) {
            assertEquals(text, block, foreign.filter(text).single())
        }
    }

    @Test fun yoVariantsAreBelowExactAndSpellingErrorsAreBounded() {
        val a = ItemHit("example:a", "Ёжик")
        val b = ItemHit("example:b", "Ежик")
        val names = ItemIndex(listOf(a, b))
        assertEquals(listOf(b, a), names.filter("ежик"))
        assertEquals(listOf(a, b), names.filter("ёжик"))
        assertTrue(index.search("dim").results.none { it.trace.kind == MatchKind.FUZZY })
        assertEquals(MatchKind.FUZZY, index.search("daimond").results.first().trace.kind)
        assertTrue(index.filter("diamxxxxxxxx").isEmpty())
    }

    @Test fun duplicatesAndMalformedScopeDoNotBecomeActions() {
        assertThrows(IllegalArgumentException::class.java) { ItemIndex(listOf(diamond, diamond)) }
        assertThrows(IllegalArgumentException::class.java) { index.search("diamond", limit = 0) }
        assertTrue(index.filter("example:diamond").isEmpty())
    }
}
