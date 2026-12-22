package dev.gazyava.gazlight.platform

import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.ItemSnapshot
import net.minecraft.client.Minecraft
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.locale.Language
import net.minecraft.resources.Identifier
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture

internal class ItemCatalog {
    private var language: Language? = null
    var snapshot = ItemSnapshot()
        private set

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
        language = current
        snapshot = snapshot.copy(failed = false)

        val items = try {
            val registry = BuiltInRegistries.ITEM
            registry.filter { it !== Items.AIR }.map { item ->
                val id = registry.getKey(item)
                ItemHit(id.toString(), current.getOrDefault(item.descriptionId, id.path), item is BlockItem)
            }
        } catch (failure: RuntimeException) {
            failed(failure)
            return
        }
        // Only immutable strings cross the thread boundary. Never publish a superseded translation.
        CompletableFuture.supplyAsync { ItemIndex(items) }.whenCompleteAsync({ result, failure ->
            if (current === Language.getInstance()) {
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
