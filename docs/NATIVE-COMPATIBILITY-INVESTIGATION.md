# Native Android compatibility investigation — 2026-12-13

**Scope:** Evaluate Kotlin/KGP `2.5.0`, KSP `2.3.15`, Room `2.8.5`, and Play Services Location `21.4.0` against the pinned Capacitor Android toolchain.
**Decision:** **AGP built-in Kotlin/KGP `2.2.10` default + KSP `2.3.15` + Room `2.8.5` selected and implemented for authorized Phase 1. Published constraints show no hard conflict, but exact Gradle resolution, Room code generation and Android build remain unverified.**

## Pinned project baseline

| Component | Current project value | Evidence / status |
|---|---:|---|
| Capacitor Android | `9.2.0` | Existing checked-in template. |
| Android Gradle Plugin | `9.4.1` | Existing checked-in template. |
| Gradle wrapper | `9.8.2` | Existing checked-in wrapper. |
| Gradle runtime JDK / Java target | `21` / `21` | Existing project target; no JDK is installed in this Linux workspace. |
| Compile / target SDK | `37` / `37` | Existing checked-in template. |
| Minimum SDK | `26` | Existing checked-in template. |

The repository now selects AGP 9 built-in Kotlin (KGP `2.2.10` default), KSP `2.3.15`, and Room runtime/compiler `2.8.5`; the existing AGP/Gradle/SDK/JDK pins are unchanged. The dependencies and Room/Capacitor source are integrated, but no Gradle dependency resolution, Android compilation, KSP Room generation, native test, or device test has run because this workspace has no JDK or Android SDK. Play Services Location remains unselected and out of Phase 1 scope.

## Findings

### Kotlin / AGP / Gradle

- The current [Kotlin Gradle compatibility table](https://kotlinlang.org/docs/gradle-configure-project.html) lists KGP `2.5.0` as fully supported with Gradle `8.14–9.8.1` and AGP `8.8.2–9.4.1`. The project's AGP `9.4.1` is at the published upper bound, but wrapper `9.8.2` is one patch above the fully supported Gradle maximum. Kotlin says later Gradle releases may still be used, with possible deprecation warnings or features that do not work. This is **not proof of incompatibility**, but it is also **not a fully supported KGP/Gradle tuple**. KGP `2.5.0` has not been selected; do not downgrade the approved wrapper without evidence and approval.
- AGP `9.4` officially supports API 37, requires Gradle `9.6.0+` and JDK `17+`, and defaults to SDK Build Tools `36.0.0`. Gradle `9.8.2` supports running on JDK `21` and its compatibility documentation includes stable AGP `9.4.1` within its tested AGP range. These official bounds cover the pinned AGP/Gradle/JDK/SDK baseline, but do not verify a local build.
- AGP `9.0–9.5` enables built-in Kotlin and has a runtime/default/minimum KGP version of `2.2.10`. Android instructs projects using built-in Kotlin not to apply `org.jetbrains.kotlin.android`; if a different supported KGP is chosen, it must be declared through the documented built-in-Kotlin configuration path. This is separate from deciding whether external KGP `2.5.0` is worth using.

### KSP `2.3.15`

The versioned [KSP `2.3.15` README](https://github.com/google/ksp/blob/2.3.15/README.md) sets minimums of KGP `2.2.10+`, Gradle `8.13+`, and AGP `8.12.0+` (or AGP `9.0.0-alpha14+` when using built-in Kotlin). It states that KSP 2.x versions are decoupled from Kotlin and can be upgraded independently when the KGP and build tools meet those minimums. The selected KSP `2.3.15` therefore meets its published minimums against this project's AGP `9.4.1`, Gradle `9.8.2`, and AGP's built-in KGP `2.2.10` default.

These are **minimum requirements**, not a published, exact test matrix for Capacitor `9.2.0` + AGP `9.4.1` + Gradle `9.8.2` + JDK `21` + Room `2.8.5`. They do not replace plugin resolution and compilation in this project.

### Room `2.8.5`

The official [AndroidX Room release/dependency page](https://developer.android.com/jetpack/androidx/releases/room) lists `2.8.5` as stable and its Kotlin example uses `room-runtime:2.8.5` with `room-compiler:2.8.5` on KSP. Room `2.8.x` has Android min SDK 23; this app's min SDK 26 is above that floor. Android's Room release notes say Room supports KSP2 and recommend it with Kotlin 2.0 or later.

The Room compiler `2.8.5` POM declares `com.google.devtools.ksp:symbol-processing-api:2.0.10-1.0.24`, an older KSP API coordinate. KSP's [KSP2 API notes](https://github.com/google/ksp/blob/main/docs/ksp2api.md) state that KSP2 is binary-compatible with KSP1 processors. That explains why the coordinate difference alone does **not** establish a conflict; it also does not prove the Room compiler's processor classpath resolves correctly or generates this app's sources under KSP `2.3.15`. Those questions require the actual Gradle resolution and build.

The prior claim that a moving AndroidX mainline `Room3` entry was needed to find a stable Room version is superseded: the official Room release page identifies stable Room `2.8.5`.

### Play Services Location `21.4.0`

The current [Google Play services setup guide](https://developers.google.com/android/guides/setup) lists `com.google.android.gms:play-services-location:21.4.0` and uses it in the location dependency example. The guide describes compatible test devices/emulators at Android API 24 or higher; the app's min SDK 26 is above that general Google Play services floor. The [Google Play services release notes](https://developers.google.com/android/guides/releases) identify `21.4.0` as the June 25, 2026 location release and describe a change to `IMPLICIT_MIN_UPDATE_INTERVAL`.

The fetched `21.4.0` POM declares direct dependencies on Play Services base `18.9.0`, basement `18.9.0`, tasks `18.4.0`, Kotlin stdlib `1.9.0`, and coroutines `1.7.3`. The AAR metadata and final Gradle-resolved transitive graph have not been checked, and no integration build was run. The artifact's official availability and POM do not prove a clean build. Location is **not needed or in scope for Phase 1**; no location dependency or GPS code should be added as part of this investigation.

## Artifact metadata inspected

The official POMs and Gradle module metadata were fetched on 2026-12-13. They establish published coordinates and declared variants/dependency edges only.

| Artifact | Metadata observed | What it does not prove |
|---|---|---|
| `org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0` POM and `.module` | Plugin API/BOM and compiler-related plugin components use Kotlin `2.5.0`; the compiler runner references `kotlin-compiler-embeddable:2.5.0`. | Whether this project should override AGP's built-in KGP, whether the wrapper `9.8.2` works without caveats, or whether the full app builds. |
| `com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15` POM and `.module` | Plugin declares KSP API/common dependencies at `2.3.15`; the published plugin variant targets JVM 11. | Exact KGP/AGP/Room plugin integration or generated source compilation. |
| `androidx.room:room-runtime:2.8.5` POM and `.module` | Android runtime variant, Room `2.8.5` atomic-group constraints, and runtime dependency metadata are published. | The final app's selected/conflict-resolved runtime graph or successful Android packaging. |
| `androidx.room:room-compiler:2.8.5` POM and `.module` | Compiler metadata includes KSP API `2.0.10-1.0.24`; published variants include JVM 17 and Room `2.8.5` atomic-group constraints. | That KSP `2.3.15` resolves the processor classpath and generates the app's Room database successfully. |
| `com.google.android.gms:play-services-location:21.4.0` POM | Direct dependency edges listed above. | AAR metadata/manifest requirements, the final selected graph, or runtime availability of Google Play services on a device. |

Direct metadata URLs:

- `https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/2.5.0/kotlin-gradle-plugin-2.5.0.pom`
- `https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/2.5.0/kotlin-gradle-plugin-2.5.0.module`
- `https://repo.maven.apache.org/maven2/com/google/devtools/ksp/symbol-processing-gradle-plugin/2.3.15/symbol-processing-gradle-plugin-2.3.15.pom`
- `https://repo.maven.apache.org/maven2/com/google/devtools/ksp/symbol-processing-gradle-plugin/2.3.15/symbol-processing-gradle-plugin-2.3.15.module`
- `https://dl.google.com/dl/android/maven2/androidx/room/room-runtime/2.8.5/room-runtime-2.8.5.pom`
- `https://dl.google.com/dl/android/maven2/androidx/room/room-runtime/2.8.5/room-runtime-2.8.5.module`
- `https://dl.google.com/dl/android/maven2/androidx/room/room-compiler/2.8.5/room-compiler-2.8.5.pom`
- `https://dl.google.com/dl/android/maven2/androidx/room/room-compiler/2.8.5/room-compiler-2.8.5.module`
- `https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-location/21.4.0/play-services-location-21.4.0.pom`

The raw responses are not checked into the repository. The optional Windows script's ZIP is a retrieval record, not a compatibility test.

## Compatibility gate and next decision

| Candidate | Published evidence | Assessment for this repository |
|---|---|---|
| KGP `2.5.0` | AGP `9.4.1` is within KGP's fully supported AGP range; Gradle `9.8.2` is one patch above the fully supported `9.8.1` maximum. | **Not selected.** Preserve the wrapper; the tuple is outside Kotlin's stated full-support range and has not been built here. |
| KSP `2.3.15` | Its published KGP/Gradle/AGP minimums are met; versioning is decoupled from Kotlin. | **Selected and integrated; not build-verified.** Minimums are not an exact integration matrix. |
| Room `2.8.5` | Stable; official Kotlin setup uses KSP; min SDK 23 is below app min SDK 26; KSP2/KSP1 processor binary compatibility is documented. | **Selected and integrated; not build-verified.** The v1 schema JSON is now present from main commit `74ec845` and matches the archive entry, but Room compiler/API resolution, KSP task execution and code generation have not been reproduced in Arena. |
| Play Services Location `21.4.0` | Current Google setup guide lists the coordinate; POM edges inspected; general API-24 device baseline is below app min SDK 26. | **Not selected for Phase 1.** AAR metadata/final graph are unverified; no GPS feature is authorized. |

**Result:** The stale incompatibility claims have been corrected: KGP `2.5.0` has a published compatibility row; Room `2.8.5` is stable; and Play Services Location `21.4.0` is listed in Google's setup guide and its POM was inspected. The user authorized proceeding with Phase 1 once a supportable candidate was established. The implementation therefore uses built-in Kotlin/KGP `2.2.10` default + KSP `2.3.15` + Room `2.8.5`, which meets reviewed published constraints without changing the approved toolchain. The **published-constraints decision is complete**; the **project build gate remains open** until Windows dependency resolution, KSP task/provenance verification, Android compilation and Room tests pass.

KSP/Room dependencies, schema v1 source and JSON, repositories, migrations, Kotlin Capacitor plugin and Angular settings/dashboard integration are now present. The JSON came from main commit `74ec845` and matches the updated Windows archive; Arena has not regenerated it because Java/JDK and Android SDK are unavailable. Play Services Location/GPS remains excluded. Do not treat the artifact or POM evidence as a local build result, change approved toolchain pins, or proceed to Phase 2.
