package dev.gazyava.gazlight.ui

/** An interrupted transition starts at the current position, including on reversal. */
class Motion(start: Float? = null) {
    private var from = start ?: 0f
    private var target = start
    private var started = 0L

    fun sample(value: Float, nowMs: Long, durationMs: Int): Float {
        val old = target
        if (durationMs <= 0 || old == null) {
            from = value
            target = value
            return value
        }
        val time = ((nowMs - started).toFloat() / durationMs).coerceIn(0f, 1f)
        val current = from + (old - from) * time * time * (3 - 2 * time)
        if (old != value) {
            from = current
            target = value
            started = nowMs
        }
        return current
    }
}
