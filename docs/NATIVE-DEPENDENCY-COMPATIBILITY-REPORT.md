# Native dependency compatibility report

**Updated:** 2026-12-13
**Branch:** `arena/3fed8545-r-c-fitness`
**Status:** **Candidate evidence assessed; project compatibility gate remains open. Native Room implementation is not approved.**

## Summary

The pinned Android baseline remains Capacitor `9.2.0` / AGP `9.4.1` / Gradle `9.8.2` / JDK target `21` / SDK `37` / min SDK `26`. No native dependency or implementation change has been made.

Official sources now clarify several previously stale conclusions:

- The current Kotlin compatibility table lists KGP `2.5.0` as fully supported with AGP through `9.4.1` and Gradle through `9.8.1`. The project uses the supported AGP upper bound, but Gradle `9.8.2` is one patch above the fully supported maximum. Kotlin allows newer Gradle releases with caveats; that is not an outright incompatibility, but it is not a fully supported pair.
- AGP `9.4.1` uses built-in Kotlin, with KGP `2.2.10` as its documented default/minimum. KSP `2.3.15` lists minimums of KGP `2.2.10`, Gradle `8.13`, and AGP `8.12` (or AGP `9.0.0-alpha14+` with built-in Kotlin). These published floors are met, but they are not an exact tested project matrix.
- AndroidX lists Room `2.8.5` as stable and uses matching Room runtime/compiler with KSP in its Kotlin example. The Room compiler POM's KSP API version differs from KSP `2.3.15`; KSP documents KSP2 binary compatibility with KSP1 processors, so the difference alone is neither a demonstrated conflict nor proof of successful code generation.
- Google's current setup guide lists Play Services Location `21.4.0`. Its POM dependency edges are known, but its full AAR metadata and app-resolved dependency graph are not verified. It is not needed for the Phase 1 database investigation and is not selected.

**Conclusion:** The sources support continued evaluation of KSP `2.3.15` + Room `2.8.5` against AGP's built-in Kotlin path. They do not establish this project's final Gradle resolution, KSP processor classpath, generated Room sources, or Android build. The compatibility gate is **not cleared**. The required approval to implement Room has **not** been given. Do not add native dependencies, implement Room, or proceed to Phase 2.

## Candidate matrix

| Candidate | Official/dependency evidence | Assessment against pinned baseline |
|---|---|---|
| Kotlin/KGP `2.5.0` | [Kotlin Gradle compatibility table](https://kotlinlang.org/docs/gradle-configure-project.html): fully supported Gradle `8.14–9.8.1`; AGP `8.8.2–9.4.1`. AGP's built-in Kotlin path has KGP `2.2.10` default/minimum for AGP `9.0–9.5`. | **Not selected.** AGP `9.4.1` is within KGP 2.5's listed AGP range, but Gradle `9.8.2` exceeds its full-support maximum by one patch. Kotlin allows later Gradle versions with caveats. Preserve the wrapper; do not silently downgrade or override AGP's KGP. |
| KSP `2.3.15` | [Versioned KSP README](https://github.com/google/ksp/blob/2.3.15/README.md): minimum KGP `2.2.10+`, Gradle `8.13+`, AGP `8.12.0+` (or AGP `9.0.0-alpha14+` with built-in Kotlin); KSP 2.x is decoupled from Kotlin. POM/module metadata declare KSP API/common dependencies at `2.3.15`, with plugin bytecode targeting JVM 11. | **Plausible candidate, not integrated or build-verified.** Published minimums are met under the pinned toolchain, whether AGP's built-in KGP default is used or a later supported KGP is considered. No exact project/Room build matrix is established. |
| Room `2.8.5` | [Official Room page](https://developer.android.com/jetpack/androidx/releases/room): stable release; Kotlin sample pairs runtime/compiler `2.8.5` and uses KSP; Room `2.8.x` min SDK 23. Compiler POM declares KSP API `2.0.10-1.0.24`; [KSP2 API notes](https://github.com/google/ksp/blob/main/docs/ksp2api.md) say KSP2 is binary-compatible with KSP1 processors. | **Plausible candidate, not integrated or build-verified.** App min SDK 26 exceeds Room's API floor. The KSP processor classpath, resolution and generated code must still be tested. |
| Play Services Location `21.4.0` | [Google setup guide](https://developers.google.com/android/guides/setup) lists the dependency and Android API 24+ test-device baseline; [release notes](https://developers.google.com/android/guides/releases) list the June 2026 `21.4.0` update. POM declares base `18.9.0`, basement `18.9.0`, tasks `18.4.0`, Kotlin stdlib `1.9.0`, coroutines `1.7.3`. | **Not selected for Phase 1.** App min SDK 26 is above the guide's general API floor, but AAR metadata and final dependency graph are not verified. No GPS feature is authorized. |

## Pinned platform evidence

| Component | Official evidence | Result |
|---|---|---|
| AGP `9.4.1` | [AGP 9.4 release notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes): supports API 37; Gradle minimum/default `9.6.0`; JDK minimum/default `17`; Build Tools minimum/default `36.0.0`. | Existing Gradle `9.8.2`, SDK 37 and target JDK 21 satisfy these listed platform floors. This does not prove app build success. |
| Gradle `9.8.2` / JDK 21 | [Gradle 9.8.2 compatibility matrix](https://docs.gradle.org/9.8.2/userguide/compatibility.html): Gradle runtime supports JVM `17–27`, including 21; its Android integration range includes stable AGP `9.4.1`. | Platform-level range is met; no local JDK/SDK is installed here. |
| AGP built-in Kotlin | [Android built-in Kotlin guidance](https://developer.android.com/build/migrate-to-built-in-kotlin): AGP 9 enables Kotlin by default; AGP `9.0–9.5` has KGP `2.2.10` as runtime/default/minimum; do not apply `org.jetbrains.kotlin.android` with built-in Kotlin. | Relevant default path for the pinned AGP. Selecting external KGP `2.5.0` would be a separate explicit build configuration decision. |

## Metadata inspected

The official POMs and available Gradle module metadata were fetched and inspected on 2026-12-13. Direct URLs, variants, and edges are recorded in [the detailed investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md). Metadata availability proves publication and declarations only; it does not prove build compatibility or a selected dependency graph.

No Java/JDK, Android SDK, `ANDROID_HOME` or `ANDROID_SDK_ROOT` is available in this Linux workspace. No Gradle configuration, dependency report, `assembleDebug`, KSP task, Room schema generation, native test or device test has run.

## Decision and next gate

1. Preserve Capacitor `9.2.0`, AGP `9.4.1`, Gradle `9.8.2`, JDK target `21`, SDK `37`, and min SDK `26` unless authoritative evidence and explicit user approval support a change.
2. Treat KSP `2.3.15` + Room `2.8.5` with AGP built-in Kotlin as a **candidate for verification**, not as a selected or approved implementation tuple.
3. Do not add `play-services-location` in Phase 1. Reassess it only for a separately approved GPS feature.
4. Before Room implementation, obtain the required explicit approval and then verify Gradle dependency resolution, Android compilation, generated schema and Room tests on an authorized Windows setup with JDK 21 and SDK Platform 37 (AGP 9.4's SDK Build Tools default is 36.0.0).
5. Do not add a second JavaScript-owned workout database, GPS acquisition, foreground/background services, maps, tile requests, login/backend, fake workouts, or Phase 2 behavior.
