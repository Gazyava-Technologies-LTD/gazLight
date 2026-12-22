# JSON packs and Developer Mode
Only local declarative data. No executable pack code, scripting, public SDK, remote catalog or manager. Support synonyms, localized labels, themes, action aliases, typed intent templates, categories, presets and predefined integration descriptors. Validate each kind against a versioned JSON Schema. Reject unknown versions, path traversal, duplicate identifiers, recursive expansion and excessive size or depth. Initial budgets: 1 MiB per file, nesting 16, 32 expansions per query. Never execute arbitrary regex, file paths, URLs, network calls or shell commands supplied by packs.
Stage → parse → validate schema and references → compile immutable snapshot → atomic swap. Preserve last working revision on error. Report pack, file, JSON pointer, line and column when available. Hot reload with debounce. Aliases inherit permission and confirmation checks. Example proposal:
```json
{"schemaVersion":1,"id":"local:quick","aliases":[{"name":"wide","action":"gazlight:set_fov","args":{"value":90}}]}
```
Developer Mode exposes provider timings, candidate scores, index counts and age, active actions, UI bounds, logs, reload errors and redacted diagnostic export. Include degraded states and actual observed timings. Bound log buffers. No query contents by default.
