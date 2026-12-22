package dev.gazyava.gazlight.platform

import dev.gazyava.gazlight.core.LatestJob
import dev.gazyava.gazlight.core.Revision
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.ItemRequest
import dev.gazyava.gazlight.search.Query
import dev.gazyava.gazlight.search.Route
import dev.gazyava.gazlight.search.SearchIssue
import dev.gazyava.gazlight.search.SearchPage
import dev.gazyava.gazlight.search.SearchRunner
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Client-thread adapter. The queue holds only the latest replacement while cancelled work drains. */
internal class ClientSearch(private val client: Minecraft) : SearchRunner, AutoCloseable {
    private fun <T : Any> job(name: String, threads: Int): LatestJob<T> {
        val factory = Thread.ofPlatform().daemon().name("gazLight-$name-", 1).factory()
        val pool = ThreadPoolExecutor(threads, threads, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(1), factory)
        pool.allowCoreThreadTimeOut(true)
        return LatestJob(pool, client)
    }

    private val rebuild = job<ItemIndex>("catalog", 1)
    private val lookup = job<SearchPage>("search", 2)
    private var revision = Revision(0, 0)
    private var loggedFailure = false

    fun invalidate(newSession: Boolean) {
        revision = Revision(revision.session + if (newSession) 1 else 0, revision.catalog + 1)
        lookup.cancel()
        rebuild.cancel()
    }

    fun build(items: List<ItemHit>, publish: (Result<ItemIndex>) -> Unit) {
        rebuild.submit(revision, { revision }, { ItemIndex(items) }, publish)
    }

    override fun request(input: ItemRequest, publish: (SearchPage) -> Unit) {
        val level = client.level
        val connection = client.connection
        val player = client.player
        lookup.submit(revision, {
            if (client.level === level && client.connection === connection && client.player === player) revision else null
        }, input::evaluate) { result ->
            publish(result.getOrElse {
                if (!loggedFailure) {
                    loggedFailure = true
                    LoggerFactory.getLogger("gazlight").warn("Search failed ({})", it.javaClass.simpleName)
                }
                SearchPage(Query(input.text, Route.SEARCH, issue = SearchIssue.FAILED))
            })
        }
    }

    fun dismiss() = lookup.cancel()

    override fun close() {
        lookup.close()
        rebuild.close()
    }
}
