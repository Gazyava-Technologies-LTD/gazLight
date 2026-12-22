package dev.gazyava.gazlight.ui

import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import org.joml.Vector4f
import org.slf4j.LoggerFactory
import java.util.Optional

/** GPU-only downsampling of the world before any GUI. No pixel readback, file or server access. */
internal class GlassBackdrop : AutoCloseable {
    private val levels = mutableListOf<TextureTarget>()
    private var disabled = false
    private var width = 0
    private var height = 0
    var ready = false
        private set

    fun capture(client: Minecraft) {
        if (levels.isEmpty() || disabled || client.options.menuBackgroundBlurriness <= 0) return
        ready = false
        try {
            var input = client.gameRenderer.mainRenderTarget().colorTextureView ?: return
            val pipeline = RenderSystem.getCompiledPipeline(RenderPipelines.ENTITY_OUTLINE_BLIT)
            val sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
            val encoder = RenderSystem.getDevice().createCommandEncoder()
            // The game's screen blit writes RGB. Keep alpha opaque in the reduced images.
            val clear = Optional.of<org.joml.Vector4fc>(Vector4f(0f, 0f, 0f, 1f))
            for (target in levels) {
                val output = requireNotNull(target.colorTextureView)
                encoder.createRenderPass({ "gazLight panel blur" }, output, clear).use { pass ->
                    pass.setPipeline(pipeline)
                    RenderSystem.bindDefaultUniforms(pass)
                    pass.setUniform("InSampler", input, sampler)
                    pass.draw(3, 1, 0, 0)
                }
                input = output
            }
            ready = true
        } catch (error: RuntimeException) {
            fallback(error)
        }
    }

    fun draw(client: Minecraft, g: GuiGraphicsExtractor, layout: PanelLayout): Boolean {
        val strength = client.options.menuBackgroundBlurriness
        val w = client.window.width
        val h = client.window.height
        if (disabled || strength <= 0 || client.level == null || w <= 1 || h <= 1) {
            if (levels.isNotEmpty()) close()
            return strength <= 0
        }
        val passes = (3 + strength / 2).coerceIn(3, 6)
        try {
            if (width != w || height != h || levels.size != passes) {
                close()
                width = w
                height = h
                for (i in 1..passes) {
                    levels.add(TextureTarget("gazLight glass $i", (w shr i).coerceAtLeast(1),
                        (h shr i).coerceAtLeast(1), GpuFormat.RGBA8_UNORM, null))
                }
                // Wait for END_MAIN without flashing full-screen blur on open or resize.
                return true
            }
            if (!ready) return false
            val layer = requireNotNull(levels.last().colorTextureView)
            val sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
            val u = 1f / g.guiWidth()
            val v = 1f / g.guiHeight()
            for (strip in layout.glass) {
                g.blit(layer, sampler, strip.x, strip.y, strip.right, strip.bottom,
                    strip.x * u, strip.right * u, 1f - strip.y * v, 1f - strip.bottom * v)
            }
            return true
        } catch (error: RuntimeException) {
            fallback(error)
            return false
        }
    }

    private fun fallback(error: RuntimeException) {
        disabled = true
        ready = false
        LoggerFactory.getLogger("gazlight").warn("Using vanilla background blur ({})", error.javaClass.simpleName)
    }

    override fun close() {
        ready = false
        for (target in levels) target.destroyBuffers()
        levels.clear()
    }
}
