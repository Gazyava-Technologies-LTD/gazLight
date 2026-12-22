package dev.gazyava.gazlight.platform

import dev.gazyava.gazlight.search.ItemFacts
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.ItemSnapshot
import dev.gazyava.gazlight.search.SearchContext
import dev.gazyava.gazlight.ui.Preferences
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.language.ClientLanguage
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.locale.Language
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.attributes.DefaultAttributes
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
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
        CommonLifecycleEvents.TAGS_LOADED.register { _, client ->
            if (client) Minecraft.getInstance().execute { invalidate() }
        }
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
                    invalidate()
                }
            }
        )
    }

    fun invalidate(newSession: Boolean = false) {
        language = null
        generation++
        if (newSession) snapshot = ItemSnapshot()
    }

    private fun facts(item: Item): ItemFacts? {
        val holder = BuiltInRegistries.ITEM.wrapAsHolder(item)
        if (!holder.areComponentsBound()) return null
        val stack = ItemStack(holder)
        val modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS)
        val damage = modifiers?.takeIf { attributes ->
            attributes.modifiers().any {
                it.attribute() == Attributes.ATTACK_DAMAGE && it.slot().test(EquipmentSlot.MAINHAND)
            }
        }?.let {
            val base = DefaultAttributes.getSupplier(EntityTypes.PLAYER).getBaseValue(Attributes.ATTACK_DAMAGE)
            it.compute(Attributes.ATTACK_DAMAGE, base, EquipmentSlot.MAINHAND)
        }
        return ItemFacts(
            tags = holder.tags().map { it.location().toString() }.toList().toSet(),
            stack = stack.get(DataComponents.MAX_STACK_SIZE),
            damage = damage,
            durability = stack.get(DataComponents.MAX_DAMAGE),
            food = stack.get(DataComponents.FOOD)?.nutrition(),
            rarity = stack.get(DataComponents.RARITY)?.serializedName,
            enchantable = stack.isEnchantable,
            light = (item as? BlockItem)?.block?.defaultBlockState()?.lightEmission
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

    fun context(client: Minecraft, preferences: Preferences): SearchContext {
        val player = client.player
        if (player == null || !preferences.personalization) return SearchContext(weights = preferences.weights)
        val registry = BuiltInRegistries.ITEM
        fun id(stack: ItemStack) = if (stack.isEmpty) null else registry.getKey(stack.item).toString()
        val held = setOfNotNull(id(player.mainHandItem), id(player.offhandItem))
        val carried = player.inventory.nonEquipmentItems.mapNotNullTo(mutableSetOf(), ::id)
        return SearchContext(
            held = held, carried = carried, nowMs = System.nanoTime() / 1_000_000L,
            usage = if (client.singleplayerServer?.isPublished == false) preferences.history.snapshot() else emptyMap(),
            weights = preferences.weights
        )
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
                ItemHit(id.toString(), title, item is BlockItem, aliases, if (client.level != null) facts(item) else null)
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
