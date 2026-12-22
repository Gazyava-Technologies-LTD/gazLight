package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import org.junit.Assert.*
import org.junit.Test

class NavigationTest {
    private val items = (0..100).map { ItemHit("example:item_$it", "Предмет $it", it % 2 == 0) }
    private val index = ItemIndex(items)
    private val nav = SearchNavigation(mutableSetOf()).apply { resize(5); update(index, "") }

    @Test fun panelFitsAndRowHitboxesExcludeGaps() {
        for (width in listOf(320, 427, 499, 500, 512, 860, 1920)) {
            for (height in listOf(240, 260, 320, 450, 1080)) {
                val ui = PanelLayout(width, height)
                assertTrue(ui.panel.x >= 12 && ui.panel.y >= 12)
                assertTrue(ui.panel.bottom <= height - 12 && ui.panel.right <= width - 12)
                assertTrue(ui.rows in 1..8 && ui.input.w > 0)
                for (i in 0 until ui.rows) {
                    val r = ui.row(i)
                    assertEquals(i, ui.rowAt(r.x, r.y))
                    assertEquals(i, ui.rowAt(r.right - 1, r.bottom - 1))
                    assertNull(ui.rowAt(r.right, r.y))
                    assertNull(ui.rowAt(r.x, r.bottom))
                }
                assertTrue(ui.row(ui.rows - 1).bottom <= ui.body.bottom)
            }
        }
    }

    @Test fun layersRestoreSelectionAndScroll() {
        nav.choose(Category.BLOCKS)
        nav.select(40)
        val selected = nav.item
        nav.show(Layer.PREVIEW)
        nav.show(Layer.ACTIONS)
        assertTrue(nav.back())
        assertEquals(Layer.PREVIEW, nav.layer)
        assertTrue(nav.back())
        assertEquals(selected, nav.visible(4))
        assertNull(nav.visible(5))
        assertTrue(nav.back())
        assertEquals(Category.ALL, nav.category)
        assertFalse(nav.back())
        nav.forward()
        nav.forward()
        assertEquals(Category.BLOCKS, nav.category)
        assertEquals(Layer.PREVIEW, nav.layer)
        assertEquals(selected, nav.item)
    }

    @Test fun removedItemCannotRemainActionTarget() {
        nav.toggleFavorite()
        nav.choose(Category.FAVORITES)
        nav.show(Layer.ACTIONS)
        nav.toggleFavorite()
        assertNull(nav.item)
        nav.show(Layer.PREVIEW)
        assertEquals(Layer.LIST, nav.layer)
        assertEquals(0, nav.first)
    }

    @Test fun resizeAndLanguageChangeKeepStableSelection() {
        nav.select(1000)
        nav.resize(8)
        val id = nav.item!!.id
        nav.update(ItemIndex(items.map { it.copy(title = "renamed") }), "")
        assertEquals(id, nav.visible(7)?.id)
        nav.update(index, "missing")
        assertNull(nav.item)
        nav.show(Layer.ACTIONS)
        assertFalse(nav.back())
    }
}
