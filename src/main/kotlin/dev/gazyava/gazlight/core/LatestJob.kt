package dev.gazyava.gazlight.core

import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import java.util.concurrent.ThreadPoolExecutor

data class Revision(val session: Long, val catalog: Long)

/**
 * The owner thread alone submits, invalidates and publishes. Each instance owns its pool.
 * Interrupts reduce wasted work. The final comparison also covers an already queued callback.
 */
class LatestJob<T : Any>(private val workers: ThreadPoolExecutor, private val owner: Executor) : AutoCloseable {
    private var running: FutureTask<Unit>? = null
    private var sequence = 0L
    var dropped = 0L
        private set
    var cancelled = 0L
        private set

    fun submit(revision: Revision, current: () -> Revision?, compute: () -> T, publish: (Result<T>) -> Unit): Long {
        check(!workers.isShutdown)
        cancel()
        val request = sequence
        val task = FutureTask<Unit> {
            val result = try {
                Result.success(compute())
            } catch (error: Exception) {
                Result.failure(error)
            }
            owner.execute {
                if (request == sequence && revision == current()) {
                    running = null
                    publish(result)
                } else dropped++
            }
        }
        running = task
        workers.execute(task)
        return request
    }

    fun cancel() {
        sequence++
        val task = running ?: return
        running = null
        if (task.cancel(true)) {
            cancelled++
            workers.remove(task)
        }
    }

    override fun close() {
        cancel()
        workers.shutdownNow()
    }
}
