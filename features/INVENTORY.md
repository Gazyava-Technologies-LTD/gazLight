# Client-side sorting
Scope choices: player storage only, explicitly chosen open container or eligible slots in the current inventory. Never cross ownership boundaries while sorting. Default excludes armor, offhand, hotbar, pinned slots, output, ghost and special-purpose slots. Unknown menu layouts disable sorting until an adapter validates slot roles. Cursor must be empty. Show an actionable reason if sorting is unavailable.

1. Snapshot menu identity, revision where available, slot roles, stack limits and components. Freeze protected positions. Plan locally against a copy.
2. Merge only game-compatible stacks respecting component equality, per-item and per-slot limits. Order by category, name, count, remaining durability or registry ID. Presets define direction and secondary keys. Use stable ordering and deterministic tie breaks.
3. Validate conservation by item plus components, empty cursor at finish, no change to protected slots and no invalid destinations. If no valid plan exists, issue zero clicks.
4. Execute standard permitted UI interactions from an explicit hotkey or action. Prevent duplicate in-flight requests. Compare observed menu state to expected state between steps. Stop on close, server correction, disconnect, manual intervention, timeout or epoch change. Do not drop a carried item or blindly roll back. Show recovery instructions for a nonempty cursor.
5. Multiplayer starts disabled for sorting per server. Restricted blocks it regardless of keybind or alias. No custom networking.

Manual actions: select an existing hotbar slot, move one chosen stack with a validated destination, equip manually, rename via an accessible anvil with cost preview, drop with quantity and confirmation. No bulk macros.
Tests: sorted inventory emits zero clicks, second sort is idempotent, incompatible components remain separate, partial stacks respect caps, identical double chest views never mix ownership. Simulate a server correction mid-plan and assert no subsequent clicks.
