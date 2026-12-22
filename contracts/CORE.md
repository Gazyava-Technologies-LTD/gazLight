# Internal contracts • illustrative Kotlin
```kotlin
data class Scope(val account: String, val world: String, val dimension: String)
data class Request(val id: Long, val epoch: Long, val text: String, val scope: Scope?)
data class Hit(val key: String, val title: String, val detail: String,
               val rank: Double, val actions: List<String>)
interface Provider {
    val id: String
    suspend fun search(request: Request, limit: Int): List<Hit>
}
```
Stable hit keys use a provider namespace plus a stable object key. Never key by translated text or visible row index. Reject duplicate provider IDs. A hit contains immutable display data and action references. Never deserialize executable behavior. Preview work is separately cancellable and keyed by epoch, request and selection.

## Dispatch
The 0.3.0 item implementation uses LatestJob with one bounded executor for catalog construction and a separate two-worker executor for item queries. Each pool has one waiting slot. A new task interrupts the previous task and removes superseded queued work. The client thread gates publication on the request number, current session, catalog revision and active player/connection. Closing the screen cancels its request. Reloads keep the last valid snapshot for recovery and suspend action targets during the replacement. Stable item IDs restore selection. There is one item provider at this milestone. Multiple providers, partial results and world actions are later contracts.

1. Capture input, monotonic request ID, session epoch and applicable context revision. Cancel superseded work.
2. Query eligible providers concurrently with bounded parallelism. Cap per-provider results before merge. Avoid starvation by slow history queries.
3. Publish only if the active request and epoch still match. Preserve selection by key during progressive updates. Announce loading, empty, partial, denied and failed states distinctly.
4. Resolve the action again on the client thread. Validate target, current screen, slot revision, profile, permission and arguments. Return Ready, NeedsConfirmation, Unavailable or Invalid with a localized reason.
5. Confirm against a fingerprint of the exact payload. Changed payload requires a new confirmation. Consume the trigger once. Return Applied, Pending, Cancelled, Stale or Failed. Server-bound actions stay pending until observable evidence arrives. On timeout refresh state and avoid automatic retries.

Undo holds the previous and applied values for reversible settings. Refuse undo when an intervening edit changed the value. No universal undo for world actions.
