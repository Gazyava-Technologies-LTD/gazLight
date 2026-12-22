package dev.gazyava.gazlight.platform

import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.ItemSnapshot
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.language.ClientLanguage
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.locale.Language
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture

internal class ItemCatalog {
    private var language: Language? = null
    private var translations = emptyList<Language>()
    private var generation = 0L
    var snapshot = ItemSnapshot()
        private set

    fun register() {
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
            Identifier.parse("gazlight:item_names"),
            object : SimplePreparableReloadListener<List<Language>>() {
                override fun prepare(manager: ResourceManager, profiler: ProfilerFiller): List<Language> =
                    listOf("en_us", "ru_ru").mapNotNull { locale ->
                        try {
                            ClientLanguage.loadFrom(manager, listOf(locale), false)
                        } catch (error: RuntimeException) {
                            LoggerFactory.getLogger("gazlight").warn("Missing {} names ({})", locale, error.javaClass.simpleName)
                            null
                        }
                    }

                override fun apply(data: List<Language>, manager: ResourceManager, profiler: ProfilerFiller) {
                    translations = data
                    language = null
                    generation++
                }
            }
        )
    }

    fun icon(id: String): ItemStack? {
        val holder = BuiltInRegistries.ITEM.get(Identifier.parse(id)).orElseThrow()
        return if (holder.areComponentsBound()) ItemStack(holder) else null
    }

    fun inventoryCount(item: ItemStack): Int? =
        Minecraft.getInstance().player?.inventory?.nonEquipmentItems?.sumOf { carried ->
            if (carried.item === item.item) carried.count() else 0
        }

    fun refresh(client: Minecraft, retry: Boolean = false) {
        val current = Language.getInstance()
        if (language === current && !(retry && snapshot.failed)) return
        val revision = ++generation
        language = current
        snapshot = snapshot.copy(failed = false)

        val items = try {
            val registry = BuiltInRegistries.ITEM
            registry.filter { it !== Items.AIR }.map { item ->
                val id = registry.getKey(item)
                val key = item.descriptionId
                val title = current.getOrDefault(key, id.path)
                val aliases = translations.mapNotNull { it.getOrDefault(key, "").takeIf { s -> s.isNotBlank() && s != title } }
                ItemHit(id.toString(), title, item is BlockItem, aliases)
            }
        } catch (failure: RuntimeException) {
            failed(failure)
            return
        }
        // Only immutable strings cross the thread boundary. Never publish a superseded translation.
        CompletableFuture.supplyAsync { ItemIndex(items) }.whenCompleteAsync({ result, failure ->
            if (revision == generation && current === Language.getInstance()) {
                if (failure == null) snapshot = ItemSnapshot(result)
                else failed(failure.cause ?: failure)
            }
        }, client)
    }

    private fun failed(failure: Throwable) {
        snapshot = snapshot.copy(failed = true)
        LoggerFactory.getLogger("gazlight").error("Item index failed: {}", failure.javaClass.simpleName)
    }
}
