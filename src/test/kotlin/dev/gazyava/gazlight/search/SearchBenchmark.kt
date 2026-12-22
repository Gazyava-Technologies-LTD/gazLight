package dev.gazyava.gazlight.search

import com.sun.management.OperatingSystemMXBean
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import java.lang.ref.Reference
import java.util.Locale
import kotlin.random.Random

/** Standalone measurement, deliberately excluded from JUnit and the mod jar. */
object SearchBenchmark {
    private val materials = listOf("diamond", "iron", "silver", "copper", "gold", "ruby", "quartz", "wooden")
    private val names = listOf("алмаз", "железо", "серебро", "медь", "золото", "рубин", "кварц", "дерево")
    private val shapes = listOf("sword", "ore", "lamp", "apple", "block", "slab", "axe", "ingot")
    private val labels = listOf("меч", "руда", "лампа", "яблоко", "блок", "плита", "топор", "слиток")
    private val queries = listOf(
        "", "d", "dia", "diamond", "iron ore", "алмаз", "железо", "almaz", "фдьфя", "diamnd",
        "diamond_sword", "od:missing", "mod:pack2 type:block", "food:>4 stack:64",
        "type:sword damage:>6", "tag:\"minecraft:swords\" iron", "minecraft:diamond", "ква сл",
        "руда", "light:>=14", "бриллиант", "i", "noitemhere", "pack1:iron_sword_1", "медь плита"
    )

    private fun document(i: Int): ItemHit {
        if (i == 0) return ItemHit("minecraft:diamond", "Diamond", translations = listOf("Алмаз"), facts = ItemFacts(stack = 64))
        val material = i % materials.size
        val shape = i / materials.size % shapes.size
        val tool = shape == 0 || shape == 6
        val block = shape in listOf(1, 2, 4, 5)
        val tags = when (shape) {
            0 -> setOf("minecraft:swords")
            6 -> setOf("minecraft:axes")
            else -> emptySet()
        }
        val stats = ItemFacts(tags, if (tool) 1 else 64, if (tool) 5.0 + material else null,
            if (tool) 200 + material * 70 else null, if (shape == 3) 2 + material else null,
            if (i % 9 == 0) "rare" else "common", tool, if (shape == 2) 15 else if (block) 0 else null)
        return ItemHit("pack${i % 13}:${materials[material]}_${shapes[shape]}_$i",
            "${materials[material]} ${shapes[shape]} $i", block,
            listOf("${names[material]} ${labels[shape]} $i"), stats)
    }

    private fun memory(): Long {
        System.gc()
        return ManagementFactory.getMemoryMXBean().heapMemoryUsage.used
    }

    private fun run(size: Int) {
        val bean = ManagementFactory.getThreadMXBean() as ThreadMXBean
        check(bean.isThreadAllocatedMemorySupported)
        bean.isThreadAllocatedMemoryEnabled = true
        val os = ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean
        val baseline = memory()
        val virtual = os.committedVirtualMemorySize
        val documents = List(size, ::document)
        val start = System.nanoTime()
        val index = ItemIndex(documents)
        val buildMs = (System.nanoTime() - start) / 1e6
        val retained = memory() - baseline
        val committed = os.committedVirtualMemorySize - virtual
        val context = SearchContext(
            pins = setOf(documents[5].id), held = setOf(documents[0].id),
            carried = documents.take(20).mapTo(mutableSetOf()) { it.id },
            usage = documents.takeLast(64).associate { it.id to Usage(3, 5L) }, nowMs = 100_000L
        )
        val tasks = queries.map { ItemRequest(index, it, context) }
        val order = List(1000) { it % tasks.size }.shuffled(Random(2603))
        val times = LongArray(order.size)
        val allocations = LongArray(order.size)
        var checksum = 0L
        repeat(200) { tasks[order[it]].evaluate() }
        for ((i, sample) in order.withIndex()) {
            val request = tasks[sample]
            val previous = bean.currentThreadAllocatedBytes
            val begin = System.nanoTime()
            val page = request.evaluate()
            times[i] = System.nanoTime() - begin
            allocations[i] = bean.currentThreadAllocatedBytes - previous
            checksum += page.total + page.results.size + (page.results.firstOrNull()?.hit?.id?.hashCode() ?: 0)
        }
        val slow = queries.indices.map { q ->
            queries[q] to order.indices.filter { order[it] == q }.map { times[it] }.sorted()[37]
        }.sortedByDescending { it.second }.take(6)
        times.sort()
        allocations.sort()
        val mib = 1024.0 * 1024
        println(String.format(Locale.ROOT,
            "BENCH n=%d build=%.2fms heapDelta=%.2fMiB committedVirtualDelta=%.2fMiB p50=%.3fms p95=%.3fms p99=%.3fms allocMean=%.1fKiB alloc95=%.1fKiB checksum=%d",
            size, buildMs, retained/mib, committed/mib, times[499]/1e6, times[949]/1e6, times[989]/1e6,
            allocations.average()/1024, allocations[949]/1024.0, checksum))
        println("SLOW " + slow.joinToString { "'${it.first}' ${it.second / 1000}us" })
        Reference.reachabilityFence(index)
    }

    @JvmStatic fun main(args: Array<String>) {
        println("BENCH Java ${Runtime.version()} PID ${ProcessHandle.current().pid()} 200 warmups + 1000 requests, limit 4096")
        IntentDictionary.bundled
        for (size in listOf(1_000, 10_000, 100_000)) run(size)
    }
}
