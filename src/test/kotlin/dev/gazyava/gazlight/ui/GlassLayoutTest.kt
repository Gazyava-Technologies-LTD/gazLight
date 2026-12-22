package dev.gazyava.gazlight.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class GlassLayoutTest {
    @Test fun listAndPreviewFollowReferenceProportions() {
        val list = PanelLayout(793, 496)
        val card = PanelLayout(793, 496, detail = true)
        assertFalse(list.expanded)
        assertEquals(list.body, list.list)
        assertTrue(abs(list.panel.w * 2 - 1080) <= 2)
        assertTrue(abs(list.panel.h * 2 - 652) <= 4)
        assertTrue(card.expanded)
        assertTrue(abs(card.panel.w * 2 - 1138) <= 2)
        assertTrue(abs(card.panel.h * 2 - 694) <= 10)
        assertEquals(0.412, card.list.w.toDouble() / card.body.w, 0.003)
        assertEquals(card.list.right, card.preview.x)
        assertEquals(7, list.rows)
        assertEquals(7, card.rows)
        assertEquals(list.panel.centerY, card.panel.centerY)
    }

    @Test fun controlsAndModalTargetsFitAtAllSupportedScales() {
        for (detail in listOf(false, true)) {
            for (width in listOf(320, 427, 499, 500, 512, 793, 860, 1024, 1920, 3840)) {
                for (height in listOf(240, 260, 320, 450, 496, 640, 1080)) {
                    val ui = PanelLayout(width, height, detail)
                    val strips = ui.glass.sortedBy { it.y }
                    assertEquals(ui.panel.y, strips.first().y)
                    assertEquals(ui.panel.bottom, strips.last().bottom)
                    for ((a, b) in strips.zipWithNext()) assertEquals(a.bottom, b.y)
                    for (strip in strips) {
                        assertTrue(strip.h > 0 && strip.x >= ui.panel.x && strip.right <= ui.panel.right)
                        assertEquals(ui.panel.centerX, strip.centerX)
                    }
                    assertEquals(detail && width >= 500, ui.expanded)
                    assertTrue(ui.panel.x >= 12 && ui.panel.right <= width - 12)
                    assertTrue(ui.panel.y >= 12 && ui.panel.bottom <= height - 12)
                    assertTrue(ui.back.right <= ui.input.x)
                    if (detail) assertTrue(ui.input.right <= ui.category.x)
                    else assertTrue(ui.category.bottom <= ui.row(0).y)
                    assertTrue(ui.settings.right <= ui.previewButton.x)
                    assertTrue(ui.previewButton.right < ui.actionButton.x)
                    assertTrue(ui.actionButton.right <= ui.panel.right)
                    for (n in 3..6) {
                        val menu = ui.menu(n)
                        assertTrue(menu.x >= ui.panel.x && menu.right <= ui.panel.right)
                        assertTrue(menu.y >= ui.panel.y && menu.bottom <= ui.panel.bottom)
                        for (i in 0 until n) {
                            val row = ui.option(n, i)
                            assertTrue(row.h > 16)
                            assertTrue(menu.contains(row.x, row.y))
                            assertTrue(menu.contains(row.right - 1, row.bottom - 1))
                            assertFalse(row.contains(row.right, row.bottom))
                        }
                    }
                    assertTrue(ui.row(ui.rows - 1).bottom < ui.controls.y)
                }
            }
        }
    }
}
