# Build decisions
Target Minecraft Java 26.3, Fabric client entrypoint, Kotlin application code, Java Mixins only where stable hooks are absent. Base namespace dev.gazyava.gazlight unless the repository establishes another. Use Fabric Language Kotlin compatible with the selected Kotlin compiler. Verify Java toolchain, loader, API, Kotlin runtime and plugin versions against official metadata and an actual clean build. Record the resolved matrix, wrapper and checksums. No floating dependencies or silent game downgrade.
Fabric release baseline https://fabricmc.net/2026/09/15/263.html lists Loom 1.17 and Gradle 9.6.0. Treat these as historical guidance. Respect a working existing wrapper. Inspect the target version's actual mappings, render stages, input hooks and resource reload behavior.
Prefer JVM-only search tests and bundled local JSON resources. SQLite driver packaging must be tested from the distributed JAR on Windows and macOS, including native loading and file locking. Report any untested platform. Keep optional mods out of required metadata. Record third-party notices for bundled fonts and libraries.

## 0.1.0 verified build on Windows x64
Use JDK 25 (tested with Temurin 25.0.5.1+2). The build uses the unobfuscated Minecraft 26.3 client. See [Mojang metadata](https://piston-meta.mojang.com/v1/packages/8a56e718e635b6285e362744be29149f3402cc6c/26.3.json), [Fabric loader metadata](https://meta.fabricmc.net/v2/versions/loader/26.3), [Fabric Maven](https://maven.fabricmc.net/net/fabricmc/) and [Gradle checksums](https://gradle.org/release-checksums/). The client SHA-1 matched `e877b6a07acd633fb3bb475002175cec036e7b87`. Gradle verifies the distribution in `gradle/wrapper/gradle-wrapper.properties`. Other SHA-256 values below are records of the files used.

| File | SHA-256 |
|---|---|
| Gradle 9.6.0 bin ZIP | `bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01` |
| Gradle 9.6.0 wrapper JAR | `497c8c2a7e5031f6aa847f88104aa80a93532ec32ee17bdb8d1d2f67a194a9c7` |
| Fabric Loom 1.17.21 | `89c08938d865621172e3fb31036081399b2731a4971f599b42724b2509ff5b64` |
| Kotlin Gradle plugin 2.4.21 (gradle96) | `d0a11912936c8801f1773a47e8fc51835a6ab568d73e4e1d188281955a7f575b` |
| Fabric Loader 0.20.1 | `d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad` |
| Fabric API 0.170.0+26.3 | `b09d2387498d66f1abaf68a88ad7d26e9f59d2a3eb75e6f7c4cd25b4972ce63b` |
| Fabric Language Kotlin 1.14.2+kotlin.2.4.21 | `fbdbf5286ab9d65fedb49e6e01c15e338ae303eb7b9d8c7423d0a9bcfe526ef9` |

Build with `./gradlew clean build` (`.\gradlew.bat clean build` on Windows). Run `runClient` for interactive play or `runClientGameTest` for the packaged smoke test. The client mod JAR requires Fabric Loader, Fabric API and Fabric Language Kotlin. It bundles no third-party libraries or fonts.
