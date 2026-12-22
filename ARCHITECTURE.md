# Modular monolith
Start with packages in one build. Extract a Gradle module only for a demonstrated isolation or test need. Dependency flow: platform adapters implement ports defined by core and features. Features depend on core values, search contracts and storage interfaces. UI observes immutable view models and emits intents. Persistence owns SQL. Composition root wires implementations. Search logic must run without a game classpath.

## Ownership
- core owns lifecycle, typed IDs, clocks, cancellation and profile transitions. Avoid a global mutable service locator.
- platform owns screen/input hooks, game registries, world access, inventory clicks and thread dispatch. Copy bounded immutable snapshots on the client thread. Never pass live stacks, players or world objects to workers.
- search owns normalized documents, token lookup, ranking and result merging. Rebuild snapshots off thread and atomically swap after successful validation.
- features owns behavior per domain. Each provider declares its availability, required permissions, supported scopes and local failure state.
- ui owns focus, rendering, geometry, motion and accessibility. No SQL, file reads or blocking joins in input or drawing.
- persistence owns migrations, quotas and a serialized writer. Read snapshots through bounded jobs. Coalesce superseded updates to the same container.
- integrations load through presence and version guards. Defer optional class linkage until the guard passes. extensions parses data only.
- diagnostics records timings and redacted errors locally. Never serialize a whole game context.

## Lifecycle
Boot → validate config → register providers → title ready. Join → derive partition → increment session generation → load local snapshots → enable world providers. World switch, disconnect, account change or profile change cancels pending requests and invalidates actions before binding new data. Save pending writes only to their captured partition. Shutdown closes jobs and database handles. Reload language or resources via staged rebuild. Retain the last valid snapshot on failure and show a retry action.

## Failure containment
A provider timeout yields partial results with an unobtrusive status and no repeated popup. Repeated optional failures disable that adapter for the session. Log one redacted reason. Failed database startup leaves settings, calculator and static item search functional. Fail closed for unknown permissions or stale state. Never fabricate a successful action.
