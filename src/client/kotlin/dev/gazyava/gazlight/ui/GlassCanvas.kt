package dev.gazyava.gazlight.ui

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.texture.DynamicTexture
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.roundToInt

internal enum class Align { LEFT, CENTER, RIGHT }

/** System typefaces only. The JVM logical family also covers characters absent from the UI face. */
internal object PanelFonts {
    private val regular = Font("Segoe UI", Font.PLAIN, 12).availableOr(Font.SANS_SERIF, Font.PLAIN)
    private val medium = Font("Segoe UI Semibold", Font.PLAIN, 12).availableOr(regular.name, Font.BOLD)
    private val fallback = Font(Font.SANS_SERIF, Font.PLAIN, 12)
    val context = FontRenderContext(AffineTransform(), true, true)

    private fun Font.availableOr(name: String, style: Int) =
        if (family == Font.DIALOG) Font(name, style, 12) else this

    fun face(text: String, bold: Boolean, size: Float): Font {
        val preferred = if (bold) medium else regular
        return (if (preferred.canDisplayUpTo(text) == -1) preferred else fallback).deriveFont(size)
    }

    fun prepare() {
        for (face in listOf(regular, medium, fallback)) face.getStringBounds("газLight 0123456789", context)
    }
}

private const val WIDTH = 1536
private const val HEIGHT = 512

private data class Tile(val page: Page, val x: Int, val y: Int, val w: Int, val h: Int)
private class Page : AutoCloseable {
    private val texture = DynamicTexture("gazLight interface", WIDTH, HEIGHT, true)
    private val pixels = checkNotNull(texture.pixels).pixelBytes.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
    private var x = 1
    private var y = 1
    private var line = 0
    private var dirty = false
    var lastFrame = 0L

    fun insert(w: Int, h: Int, paint: Graphics2D.() -> Unit): Tile? {
        if (x + w >= WIDTH) {
            x = 1
            y += line + 2
            line = 0
        }
        if (y + h >= HEIGHT) return null
        val tile = Tile(this, x, y, w, h)
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            g.paint()
        } finally {
            g.dispose()
        }
        val argb = (image.raster.dataBuffer as DataBufferInt).data
        for (i in argb.indices) {
            val p = argb[i]
            argb[i] = (p and 0xff00ff00.toInt()) or ((p ushr 16) and 255) or ((p and 255) shl 16)
        }
        for (row in 0 until h) pixels.put((y + row) * WIDTH + x, argb, row * w, w)
        x += w + 2
        line = maxOf(line, h)
        dirty = true
        return tile
    }

    fun draw(g: GuiGraphicsExtractor, tile: Tile, x: Int, y: Int, w: Int, h: Int) {
        val sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
        g.blit(texture.textureView, sampler, x, y, x + w, y + h,
            tile.x.toFloat() / WIDTH, (tile.x + tile.w).toFloat() / WIDTH,
            tile.y.toFloat() / HEIGHT, (tile.y + tile.h).toFloat() / HEIGHT)
    }

    fun flush() {
        if (dirty) texture.upload()
        dirty = false
    }

    override fun close() = texture.close()
}

/** Screen-owned sheets. A static frame reuses the same textures, including during selection motion. */
internal class GlassCanvas : AutoCloseable {
    private lateinit var g: GuiGraphicsExtractor
    private var scale = 1
    private var density = 1f
    private val pages = ArrayList<Page>()
    private val tiles = HashMap<Any, Tile>()
    private var frame = 0L

    fun begin(g: GuiGraphicsExtractor, ui: PanelLayout, guiScale: Int) {
        if (pages.size > 3) close()
        this.g = g
        scale = guiScale.coerceAtLeast(1)
        density = minOf(scale.toFloat(), (WIDTH - 16f) / ui.panel.w)
        frame++
    }

    fun hairline(x: Int, y: Int, length: Int, vertical: Boolean = false) {
        val extent = length * scale
        g.pose().pushMatrix()
        g.pose().scale(1f / scale)
        val left = x * scale
        val top = y * scale
        g.fill(left, top, left + if (vertical) 1 else extent, top + if (vertical) extent else 1, rule)
        g.pose().popMatrix()
    }

    fun end() {
        for (page in pages) page.flush()
        if (pages.size > 2) {
            val stale = pages.filter { it.lastFrame < frame - 1 }.take(pages.size - 2)
            if (stale.isNotEmpty()) {
                tiles.values.removeIf { it.page in stale }
                pages.removeAll(stale.toSet())
                stale.forEach(Page::close)
            }
        }
    }

    fun sprite(key: Any, sourceWidth: Int, sourceHeight: Int, x: Float, y: Float, w: Float, h: Float,
               paint: Graphics2D.() -> Unit) {
        if (w <= 0 || h <= 0) return
        val tile = tiles.getOrPut(key) {
            require(sourceWidth in 1..WIDTH - 2 && sourceHeight in 1..HEIGHT - 2)
            pages.lastOrNull()?.insert(sourceWidth, sourceHeight, paint)
                ?: checkNotNull(Page().also(pages::add).insert(sourceWidth, sourceHeight, paint))
        }
        tile.page.lastFrame = frame
        g.pose().pushMatrix()
        g.pose().scale(1f / scale)
        tile.page.draw(g, tile, (x * scale).roundToInt(), (y * scale).roundToInt(),
            (w * scale).roundToInt(), (h * scale).roundToInt())
        g.pose().popMatrix()
    }

    private data class Text(val value: String, val size: Float, val bold: Boolean, val color: Int)

    fun width(text: String, size: Float, bold: Boolean = false): Float {
        val face = PanelFonts.face(text, bold, size * density)
        return face.getStringBounds(text, PanelFonts.context).width.toFloat() / density
    }

    fun fit(value: String, size: Float, limit: Float, bold: Boolean = false): String {
        if (limit <= 0) return ""
        if (width(value, size, bold) <= limit) return value
        val room = limit - width("…", size, bold)
        if (room <= 0) return ""
        var lo = 0
        var hi = value.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (width(value.substring(0, mid), size, bold) <= room) lo = mid else hi = mid - 1
        }
        if (lo > 0 && value[lo - 1].isHighSurrogate()) lo--
        return value.take(lo).trimEnd() + "…"
    }

    fun text(value: String, x: Float, centerY: Float, size: Float, color: Int, limit: Float,
             align: Align = Align.LEFT, bold: Boolean = false): Float {
        val shown = fit(value, size, minOf(limit, (WIDTH - 16f) / density), bold)
        if (shown.isEmpty()) return 0f
        val face = PanelFonts.face(shown, bold, size * density)
        val bounds = face.getStringBounds(shown, PanelFonts.context)
        val w = ceil(bounds.width).toInt() + 6
        val h = ceil(bounds.height).toInt() + 4
        val advance = bounds.width.toFloat() / density
        val left = x - when (align) {
            Align.LEFT -> 0f
            Align.RIGHT -> advance
            Align.CENTER -> advance / 2
        }
        sprite(Text(shown, face.size2D, bold, color), w, h, left - 3 / density, centerY - h / (2 * density),
            w / density, h / density) {
            this.font = face
            this.color = Color(color, true)
            drawString(shown, 3f, 2f - bounds.y.toFloat())
        }
        return advance
    }

    override fun close() {
        pages.forEach(Page::close)
        pages.clear()
        tiles.clear()
    }
}
