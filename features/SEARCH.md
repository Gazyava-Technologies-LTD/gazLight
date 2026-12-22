# Search semantics
## Implemented subset in 0.1.0
G is the default remappable key under Controls → Key Binds → Miscellaneous. Alt+Space is also recognized when delivered by the OS. Only title and gameplay open the item list. A new search starts empty and displays the registry in ID order, excluding air. Match a contiguous substring in the current client translation, full ID or path with underscores converted to spaces. Normalize the query and translated name with NFKC, locale-independent lowercasing and collapsed whitespace. A full ID wins, followed by exact name or path, then partial matches. Sort ties by ID. Keep the original display label. Refresh the index on language replacement and retain the last successful index on failure. Reopening retries a failed build.

Arrows, wheel and row clicks select results. There is no activation in 0.1.0. Escape returns to the same title screen and focused button or to play.

## 0.2.0 interface
F6 or the category button narrows the current query to blocks (BlockItem), other items, or session favorites. Page Up/Down moves a viewport. Ctrl+1 through Ctrl+8 previews only populated visible slots. Tab fills the current title. Enter, double-click and Ctrl+Space open the selected item. Ctrl+K or right-click offers copy ID, copy localized name and toggle favorite. Ctrl+C gives selected text priority and otherwise copies the item ID. Ctrl+P toggles a favorite. Empty results cannot open item actions. Escape unwinds one menu, preview or category at a time. Backspace on an empty field ascends one level. The following sections describe later milestones, including simultaneous RU/EN lookup, aliases and ranking.

Alt+Left and Alt+Right go back and forward through scopes and previews while the query and source index remain valid. Session favorites are cleared when the connection changes. No chat draft, inventory count, search query or favorite is saved by gazLight.

## Routing
An empty query shows pinned and recent actions filtered by availability. At the start of the trimmed query recognize > actions, / Minecraft commands, @ players, # items/blocks, ? help, = calculator, : settings, ! diagnostics, $ JSON packs, ~ chat, ^ waypoints and % containers. Preserve the rest of a slash command verbatim, including selectors. Provide a quoted literal escape for prefix characters. Only interpret a prefix in the first position. A bare prefix lists eligible entries and usage hints. Nested scopes further narrow results. Help lists enabled prefixes, aliases and examples.

## Text pipeline
Keep the display string and raw command unchanged. Normalize search copies using Unicode NFKC, locale-independent case folding, whitespace collapse and an optional ё/е variant. Index active locale plus en_us and ru_ru where translation resources are present. Fall back to the registry path. Generate bounded alternate queries for wrong keyboard layout, transliteration, synonyms, token prefixes and initials. Handle punctuation in registry IDs before token splitting. Cap expansion count, skip edit-distance work on tiny tokens and compute fuzzy scores only on shortlisted candidates. Use exact lookup and inverted token postings before fuzzy matching. Reindex on language, tag or pack changes.

## Filters
Allow field:scalar, field:>number, >=, <, <= and quoted strings. Split on the first colon for recognized fields only. minecraft:iron_ingot remains an ID. Combine filters by AND. Support type, mod, tag, stack, damage, durability, food, rarity, enchantable and light. Unknown attributes never satisfy numeric predicates. Explain unsupported fields and conflicting ranges without crashing. State units and whether a value is a base statistic or current stack property. Keep modded unknowns unknown.
Examples: type:sword damage:>6, mod:create type:block, tag:minecraft:logs, food:>4 stack:64. Treat filter syntax as data. Never evaluate arbitrary expressions.

## Ranking
Explicit scope and valid filters constrain candidates before scoring. Rank exact ID or exact localized name ahead of transformed equivalents. Within a tier, start with 60% lexical match, 15% context, 10% availability, 10% bounded frequency and 5% recency. Normalize each component to [0,1]. Use log frequency and exponential time decay. Stable tie break by key. Pins lead the empty view and break ties in relevant searches. Expose configurable weights and reset. Count successful explicit activations only. Disable personalization without losing basic search. In Developer Mode show contributions and which alternate query matched. Tune weights against fixtures.

## Intent resolution
JSON dictionaries map phrases to categories and typed templates. Include food, light, flight, repairs, underwater breathing and performance. Support RU/EN templates for brightness, volume, nearest known storage, last death, stack division and dimension conversion. Validate typed captures, show the proposed action and request explicit selection. Ambiguous phrases yield choices. Aliases map a name to one registered action with typed literal parameters. Reject recursion, chains, collisions with reserved prefixes and automatic execution. No interpreter.
