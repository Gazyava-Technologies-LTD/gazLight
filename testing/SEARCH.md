# Search measurements for 0.3.0

Windows 11 Pro x64, Ryzen 5 7500F (6 cores, 12 threads), 32 GB RAM, GeForce GTX 1660 SUPER, Temurin 25.0.5.1+2, Gradle 9.6.0. Captured on 2026-12-22 in the 0.3.0 benchmark change following `71b7f53`.

## Independent JVM run

Run `.\gradlew.bat --offline searchBenchmark`. The JavaExec task uses only the test runtime, a 256 MiB initial heap and a 2 GiB maximum. The harness constructs synthetic items with unique ID paths, bilingual names, tags and default properties. Each size uses 200 warmups followed by 1000 synchronous evaluations. The 25 inputs occur 40 times each in a fixed shuffle with seed 2603. They exercise browsing, single characters, exact and partial names, full IDs, Cyrillic, transliteration, layout correction, a typo, synonyms, filters, invalid input and a miss. Requests use the screen's 4096 limit and include held, carried, pinned and recently used IDs. Nearest-rank percentiles measure evaluation including result construction. No Minecraft classes, network, queue or screen work are included.

| Documents | Build ms | p50 ms | p95 ms | p99 ms | Mean KiB allocated | p95 KiB allocated | Heap Δ MiB | Process committed virtual Δ MiB |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1,000 | 72.41 | 0.058 | 0.255 | 0.468 | 22.6 | 57.0 | 1.19 | 7.10 |
| 10,000 | 115.72 | 0.307 | 1.459 | 2.192 | 154.2 | 548.6 | 10.34 | 27.73 |
| 100,000 | 673.79 | 1.172 | 1.809 | 2.238 | 540.3 | 1021.5 | 105.50 | 418.23 |

`ThreadMXBean` measures thread allocations for each query. Heap Δ is an estimate from used heap after explicit GC before creating the fixtures and after building the index. It includes the synthetic documents. Committed virtual memory comes from `OperatingSystemMXBean` for the whole JVM and includes heap expansion, JIT and runtime costs. Neither metric establishes resident memory or the incremental cost in a modpack.

Before bounding ranking and indexing single characters and filter values, the 100k case measured 8.450 ms p95, 11.065 ms p99 and 1586.4 KiB mean allocation. Both versions yielded the same checksum (52376289760). SearchParityTest compares 150 seeded constrained queries to exhaustive scoring and checks filtered sets against a direct scan.

## Packaged client

Run `.\gradlew.bat --offline runClientGameTest` and inspect the two `GAZLIGHT_TIMING` records. The test verifies a JAR origin. It changes the actual edit box in an integrated world with twelve diamonds using ten fixed queries, warms up ten times and records 100 samples. Times below are in milliseconds. The frame measurement starts in the edit callback and ends after the client extracts the first frame with the current results. It includes scheduling. GPU presentation, physical keyboard and display latency are outside the measurement.

| Measurement | p50 | p95 | p99 |
|---|---:|---:|---:|
| Client engine | 0.129 | 0.432 | 0.518 |
| Through first frame extraction | 8.775 | 9.228 | 9.831 |

A second run with `.\gradlew.bat --offline clean build searchBenchmark runClientGameTest` measured 0.275 / 1.846 / 2.102 ms engine p95 for 1k / 10k / 100k. In the packaged client it measured 0.140 / 0.421 / 0.556 ms p50 / p95 / p99 for the engine and 8.799 / 9.283 / 9.770 ms through first frame extraction.

In the controlled LatestJobTest, B appeared before a delayed A and one stale answer was discarded. Three queued callbacks were rejected on session change, reload or dismissal. In a separate burst, 999 out of 1000 queued jobs were cancelled with no stale publications. The client also tested 41 edits in a single callback. These counts describe the tests, not normal usage.

## Remaining measurements

The 10 ms p95 engine target was met on this workload. No claims are made here for opening time, a paired vanilla/client resident-memory comparison, 6000 idle ticks, real modpacks, container bursts or other machines. Storage providers and their update workloads belong to subsequent milestones.
