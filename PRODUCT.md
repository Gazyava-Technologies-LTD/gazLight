# Product contract
gazLight is a client-only keyboard launcher for Minecraft Java 26.3. Press a configurable shortcut from play or a supported screen, type in English or Russian, inspect matches, choose an explicit action and return to the previous context. Primary users are survival players looking for items, builders invoking commands and technical players inspecting data. A clean install must work offline after dependencies have been installed. No telemetry, updater, account, mandatory launcher or companion server.

## Critical journeys
1. Search железо in survival. See the carried quantity separately from last-observed container counts. Preview a recipe. Pin the missing ingredients. Close the overlay and collect materials. HUD progress updates without rebuilding the entire search index.
2. Enter fov 90 from settings. Show the previous value, validate the actual range, commit once and offer undo until an external change invalidates it.
3. Search key G on a large pack. Inspect collisions by context, rebind one entry, cancel or persist, reopen and verify.
4. Open a chest, search for a stack, move it with one confirmed action and return to that same chest. A closed or replaced menu invalidates the action.
5. In creative, construct a command from suggestions. Preview its exact text. Permission checks use known client evidence and the server retains final authority.
6. From the title screen launch a local world or open settings. Hide unavailable world operations and never display stale data from the previous connection.

## Boundaries
The playable MVP is the cumulative core through 0.8 plus the P0 compatibility work. 0.1 is a walking prototype. Later integrations depend on verified support. Defer tabs, general macros, command chains, arbitrary scripts, public SDK, marketplace, live theme editor and world mapping. No automatic crafting, combat, movement or best-gear automation. Sorting is explicitly user initiated.
