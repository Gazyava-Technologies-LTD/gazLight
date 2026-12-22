package dev.gazyava.gazlight.core

import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.SearchPage
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class LatestJobTest {
    private val callbacks = LinkedBlockingQueue<Runnable>()
    private val workers = ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, ArrayBlockingQueue(1))
    private val job = LatestJob<SearchPage>(workers, callbacks::add)
    private var revision = Revision(5, 1)
    private val index = ItemIndex(listOf(ItemHit("m:a", "Алмаз"), ItemHit("m:b", "Железо")))
    private val applied = mutableListOf<String>()

    private fun publish(result: Result<SearchPage>) {
        applied.add(result.getOrThrow().results.single().hit.id)
    }

    private fun deliver() = requireNotNull(callbacks.poll(5, TimeUnit.SECONDS)) { "No callback" }.run()

    @Test fun interruptedLookupAndRebuildStopCooperatively(): Unit = job.use {
        try {
            Thread.currentThread().interrupt()
            assertThrows(CancellationException::class.java) { index.search("алмаз") }
            assertThrows(CancellationException::class.java) { ItemIndex(listOf(ItemHit("m:a", "Алмаз"))) }
        } finally {
            Thread.interrupted()
        }
    }

    @Test fun slowAIgnoresInterruptAndCompletesAfterFastB() = job.use {
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val a = job.submit(revision, { revision }, {
                started.countDown()
                try {
                    check(release.await(10, TimeUnit.SECONDS))
                } catch (_: InterruptedException) {
                    // Simulate a non-cooperative adapter still returning a real result.
                    interrupted.countDown()
                    check(release.await(10, TimeUnit.SECONDS))
                }
                index.search("алмаз")
            }, ::publish)
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val b = job.submit(revision, { revision }, { index.search("железо") }, ::publish)
            assertTrue(b > a)
            assertTrue(interrupted.await(5, TimeUnit.SECONDS))
            deliver()
            assertEquals(listOf("m:b"), applied)
            release.countDown()
            deliver()
            assertEquals(listOf("m:b"), applied)
            assertEquals(1L, job.cancelled)
            assertEquals(1L, job.dropped)
        } finally {
            release.countDown()
        }
    }

    @Test fun sessionReloadAndDismissInvalidateAlreadyQueuedReplies() = job.use {
        for (next in listOf(Revision(6, 1), Revision(6, 2), null)) {
            job.submit(revision, { revision }, { index.search("алмаз") }, ::publish)
            val queued = requireNotNull(callbacks.poll(5, TimeUnit.SECONDS))
            if (next != null) revision = next else job.cancel()
            queued.run()
        }
        assertTrue(applied.isEmpty())
        assertEquals(3L, job.dropped)
    }

    @Test fun pendingSlotIsBoundedAndLatestRequestSurvivesBurst() = job.use {
        val ready = CountDownLatch(2)
        val release = CountDownLatch(1)
        try {
            repeat(2) {
                workers.execute { ready.countDown(); check(release.await(5, TimeUnit.SECONDS)) }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            repeat(1000) { i ->
                val query = if (i == 999) "железо" else "алмаз"
                job.submit(revision, { revision }, { index.search(query) }, ::publish)
                assertEquals(1, workers.queue.size)
            }
            release.countDown()
            deliver()
            assertEquals(listOf("m:b"), applied)
            assertEquals(999L, job.cancelled)
            assertEquals(0L, job.dropped)
        } finally {
            release.countDown()
        }
    }

    @Test fun reportsFailureThenAcceptsFreshInput() = job.use {
        var failure: Throwable? = null
        job.submit(revision, { revision }, { error("test") }) { failure = it.exceptionOrNull() }
        deliver()
        assertTrue(failure is IllegalStateException)
        job.submit(revision, { revision }, { index.search("алмаз") }, ::publish)
        deliver()
        assertEquals(listOf("m:a"), applied)
    }
}
