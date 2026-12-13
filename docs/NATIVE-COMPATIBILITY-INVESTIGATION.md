# Native compatibility investigation — 2026-12-13

## Result

**No complete native dependency combination is verified.** This is an evidence gap, not proof that no compatible combination exists. No Android/Kotlin/Room/Location dependency or toolchain version was changed, and no implementation or Android test was run.

Pinned project baseline retained during this review:

| Component | Pinned value |
|---|---:|
| Capacitor Android | `9.2.0` |
| Android Gradle Plugin | `9.4.1` |
| Gradle wrapper | `9.8.2` |
| JDK / Java source target | `21` |
| Android SDK compile/target | `37` |
| Android min SDK | `26` |
| Workout database | AndroidX Room only |

The baseline comes from the checked-in generated Android project and Capacitor 9.2.0 template. This investigation does not alter it.

## Official evidence checked

Checked on **2026-12-13 (UTC)**. The repository/toolchain versions above were read from the current checkout. GitHub release, documentation-source and AndroidX catalog data were queried through their official GitHub repositories/API.

| Area | Official source and version/date | What it establishes—and does not establish |
|---|---|---|
| Kotlin Gradle Plugin compatibility | [Kotlin Gradle compatibility table, source commit `89ff177`](https://github.com/JetBrains/kotlin-web-site/blob/89ff1774808e2443a66a2265e079c0b44cf8a20c/docs/topics/gradle/gradle-configure-project.md), checked 2026-12-13; [Kotlin `v2.5.0` release](https://github.com/JetBrains/kotlin/releases/tag/v2.5.0), published 2026-12-02 | The table gives KGP `2.4.20–2.4.21` fully supported ranges of Gradle `7.6.3–9.7.0` and AGP `8.5.2–9.3.1`. The project pins Gradle `9.8.2` / AGP `9.4.1`, above those maxima. The same table's `2.5.0` range is still represented by unresolved placeholders in the checked source; the release notes do not provide replacement bounds. Kotlin documentation says KGP and Kotlin use the same version numbering, so `2.5.0` is the corresponding compiler/KGP candidate, but that does not prove target compatibility. |
| Kotlin 2.5.0 development-build evidence | [AndroidX mainline commit `e644fd5`](https://github.com/androidx/androidx/commit/e644fd530e4dac02ea41359ffc29d00ff118ba14), dated 2026-12-13; its [Gradle version catalog](https://github.com/androidx/androidx/blob/e644fd530e4dac02ea41359ffc29d00ff118ba14/gradle/libs.versions.toml) and [wrapper properties](https://github.com/androidx/androidx/blob/e644fd530e4dac02ea41359ffc29d00ff118ba14/gradle/wrapper/gradle-wrapper.properties) | AndroidX mainline's development tree specifies Kotlin/KGP `2.5.0`, AGP `9.6.0-alpha01` and Gradle `9.9.2`. This is useful evidence that AndroidX development is exercising Kotlin `2.5.0`, but it is not a published KGP support range or a tested declaration for this app's AGP `9.4.1` / Gradle `9.8.2` target. |
| KSP release and declared support | [KSP `2.3.15` release](https://github.com/google/ksp/releases/tag/2.3.15), published 2026-12-03; [KSP 2.3.15 README](https://github.com/google/ksp/blob/2.3.15/README.md), checked 2026-12-13 | The release notes and README enforce minimums of Gradle `8.13+` and KGP `2.2.10+`; KSP2's release numbering is decoupled from Kotlin. These are minimum requirements, not a complete supported-version matrix for KGP `2.5.0`, AGP `9.4.1` and Room. |
| KSP 2.3.15 source-tree build settings | KSP [`2.3.15` version catalog](https://github.com/google/ksp/blob/2.3.15/gradle/libs.versions.toml) and [wrapper properties](https://github.com/google/ksp/blob/2.3.15/gradle/wrapper/gradle-wrapper.properties), checked 2026-12-13 | The KSP source tree specifies KGP `2.4.21`, AGP `9.6.0-alpha02` and wrapper Gradle `9.8.2`. That is project development/test configuration, not a published guarantee for the requested `KGP 2.5.0 + AGP 9.4.1` combination. It does not close the Kotlin table gap. |
| AndroidX Room release status | [AndroidX `libraryversions.toml`, commit `3aa4521`](https://github.com/androidx/androidx/blob/3aa45218b4116aad5f7b98578125592b350a3b82/libraryversions.toml), checked 2026-12-13; [Room3 move to Kotlin 2.5.0 commit](https://github.com/androidx/androidx/commit/a1e23befbac950afacddbe00eb8c1ca3f40c5fc3), dated 2026-12-02 | The checked mainline catalog lists `ROOM3 = 3.1.0-rc01` (`androidx.room3`), which is a release candidate and is not acceptable as the requested stable Room dependency. The Room3 Kotlin 2.5.0 development commit does not establish a stable Room runtime/compiler combination. No stable Room runtime/compiler version or POM dependency graph was verified in this review. This does not assert that no stable Room 2.x artifact exists. |
| Google Play Services Location | No official release/POM metadata could be retrieved in this environment; no version selected | The exact `com.google.android.gms:play-services-location` release, POM and transitive dependency constraints remain unknown. A version from an old sample or an unverified catalog would not satisfy the requested evidence. |

## Compatibility matrix (partial; not a selected dependency set)

| Relationship / candidate | Official compatibility guarantee | Development-build evidence | Experimental build in this task | Status |
|---|---|---|---|---|
| KGP `2.4.21` with pinned AGP `9.4.1` / Gradle `9.8.2` | Published full-support maxima are AGP `9.3.1` / Gradle `9.7.0`; pinned pair is outside that range. | No exact-target evidence found. | None. | **Not covered by the published full-support range.** |
| KGP/Kotlin `2.5.0` with pinned AGP `9.4.1` / Gradle `9.8.2` | No authoritative `2.5.0` bounds found; official docs row has placeholders. | AndroidX mainline uses `2.5.0` with AGP `9.6.0-alpha01` / Gradle `9.9.2`, not this target. | None. | **Unverified.** |
| KSP `2.3.15` with KGP `2.5.0` and pinned AGP/Gradle | Official release declares only minimum KGP `2.2.10+` / Gradle `8.13+`; no upper bound or exact integration matrix. | KSP source-tree settings use KGP `2.4.21`, AGP `9.6.0-alpha02`, Gradle `9.8.2`; this is not the requested tuple. | None. | **Unverified.** |
| Stable Room 2.x runtime/compiler with the selected KGP/KSP | No stable Room version/POM or official KSP/KAPT integration declaration could be retrieved. | Accessible AndroidX catalog lists Room3 `3.1.0-rc01`, which is excluded. | None. | **Unverified; no version selected.** Kotlin, KSP/KAPT, Android and min-SDK requirements remain unknown. |
| `play-services-location` with the pinned Android stack | No current official artifact metadata/POM retrieved. | None establishing this target. | None. | **Unverified; no version selected.** Android requirements and transitive dependencies remain unknown. |
| Complete Room/Kotlin/KSP/Location tuple | No complete official compatibility statement or POM graph. | No exact-target development matrix. | No Android build or dependency experiment was run. | **Cannot verify.** |

No experimental Gradle or Android build was run in this task. Development-build observations above are explicitly not treated as compatibility guarantees.

## POM and compatibility gaps

Artifact POMs and Maven version metadata were **not retrieved** for the Kotlin Gradle plugin/compiler, KSP, stable Room runtime/compiler, or `play-services-location`. The available network access for this investigation did not permit fetching their Maven repository endpoints. Consequently, there is no recorded POM graph, `minCompileSdk`/variant metadata, transitive dependency check, or official dependency-matrix test for one proposed complete tuple.

The Kotlin compatibility table addresses supported Gradle/AGP ranges, but it does not supply the missing stable Room/KSP/Location artifact metadata. The available KSP minimums cannot be promoted to a maximum-version or full-stack guarantee. AndroidX mainline's Room3 source/build settings are not a substitute for stable Room POMs. In particular, this review cannot confirm whether stable Room 2.x runtime/compiler artifacts are currently available, which Room 2.x release to use, whether its processor is supported with KSP versus KAPT for the candidate Kotlin version, or its Android/minimum SDK constraints.

### Exact Maven endpoints still missing

These URLs identify the official repository endpoints that still need retrieval. They were **not fetched** because this environment does not allow direct access to Maven Central or Google Maven. The Kotlin/KSP versions below identify the official release candidates observed in GitHub metadata; listing their POM URLs is not a compatibility selection.

**Maven Central — Kotlin/KGP and Kotlin compiler `2.5.0`:**

- Version index: [`org.jetbrains.kotlin:kotlin-gradle-plugin`](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml)
- Version index: [`org.jetbrains.kotlin:kotlin-compiler-embeddable`](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-compiler-embeddable/maven-metadata.xml)
- Exact POM needed: [`kotlin-gradle-plugin:2.5.0`](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/2.5.0/kotlin-gradle-plugin-2.5.0.pom)
- Exact POM needed: [`kotlin-compiler-embeddable:2.5.0`](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-compiler-embeddable/2.5.0/kotlin-compiler-embeddable-2.5.0.pom)

**Maven Central — KSP `2.3.15`:** the official [`2.3.15` source build](https://github.com/google/ksp/blob/2.3.15/gradle-plugin/build.gradle.kts) declares plugin id `com.google.devtools.ksp` and artifact `symbol-processing-gradle-plugin`; the root build sets group `com.google.devtools.ksp` ([source](https://github.com/google/ksp/blob/2.3.15/build.gradle.kts)). The exact implementation artifact is therefore `com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15`:

- Version index: [`symbol-processing-gradle-plugin`](https://repo.maven.apache.org/maven2/com/google/devtools/ksp/symbol-processing-gradle-plugin/maven-metadata.xml)
- Exact POM needed: [`symbol-processing-gradle-plugin:2.3.15`](https://repo.maven.apache.org/maven2/com/google/devtools/ksp/symbol-processing-gradle-plugin/2.3.15/symbol-processing-gradle-plugin-2.3.15.pom)

**Google Maven — stable Room 2.x runtime/compiler:**

- Runtime version index: [`androidx.room:room-runtime`](https://dl.google.com/dl/android/maven2/androidx/room/room-runtime/maven-metadata.xml)
- Compiler version index: [`androidx.room:room-compiler`](https://dl.google.com/dl/android/maven2/androidx/room/room-compiler/maven-metadata.xml)
- The version-specific `room-runtime` and `room-compiler` POM URLs cannot be made exact until these indexes identify a stable Room 2.x version. No Room3 release candidate is proposed.

**Google Maven — Play Services Location:**

- Version index: [`com.google.android.gms:play-services-location`](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-location/maven-metadata.xml)
- Its version-specific POM URL cannot be made exact until the index identifies the current stable version; no Location version is selected.

Retrieving those exact metadata/POM URLs is a prerequisite for determining stable Room versions, the Room compiler's KSP/KAPT support, dependency/transitive requirements, Android metadata and the current Location dependency graph. Until they can be retrieved, those fields remain **unverified**.

**Conclusion:** a complete, mutually compatible tuple for Capacitor `9.2.0` + AGP `9.4.1` + Gradle `9.8.2` + JDK `21` + SDK `37` + min SDK `26` + stable AndroidX Room + KSP + Play Services Location cannot be verified from the evidence available here. This conclusion is “not verified,” not “impossible.” No dependency should be added on this basis.

## Smallest evidence-based toolchain adjustment to consider

The smallest *documented-bound* fallback visible in the Kotlin table is to use KGP/Kotlin `2.4.21` and lower both:

- AGP `9.4.1` → `9.3.1`
- Gradle `9.8.2` → `9.7.0`

Those are the latest fully supported maxima published for KGP `2.4.21`; changing only one of AGP/Gradle would still leave the other above its documented maximum. This is **a proposal only; it has not been applied or approved**.

Consequences and limits:

1. It deviates from the Capacitor `9.2.0` Android template (AGP `9.4.1` / Gradle `9.8.2`) and could affect Capacitor/plugin builds. Compatibility with Capacitor `9.2.0`, JDK `21`, SDK `37` and min SDK `26` would need separate authoritative verification and an actual Windows Android build.
2. It does **not** resolve the missing stable Room runtime/compiler POMs, a full KSP support matrix, or the Play Services Location POM. Therefore this two-version adjustment alone would not open the native implementation gate.
3. A less disruptive path is to keep all pins and wait for official KGP `2.5.0` compatibility bounds and accessible official Maven metadata for the requested stable artifacts.

No toolchain change is requested as necessary or sufficient at this stage. **Wait for explicit approval before changing any pinned version.** Room schema, bridge, settings persistence, Android builds and database tests remain blocked; Phase 1 exclusions in [Architecture §12](ARCHITECTURE.md#12-phase-1-implementation-checklist--active-and-authorized) remain in force.
