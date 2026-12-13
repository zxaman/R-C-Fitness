# Native Android Dependency Compatibility Investigation

**Investigation date:** 2026-12-13 (UTC)
**Repository branch:** `arena/3fed8545-r-c-fitness`
**Project snapshot examined:** `cee26bda15a276f318e982737eb23e3a4b92feb6`
**Overall compatibility status:** **UNVERIFIED** — the uploaded evidence includes all six Maven metadata XML indexes, but not the six raw POMs recorded by the retrieval log; no Android Gradle build was run.

## 1. Executive summary

The repository confirms the core Android baseline: `@capacitor/android`, `@capacitor/core`, and `@capacitor/cli` are pinned to **9.2.0**; the root Android build uses **AGP 9.4.1** and the wrapper uses **Gradle 9.8.2**; Java source/target compatibility is **21**; `compileSdkVersion` and `targetSdkVersion` are **37**; and `minSdkVersion` is **26**. The Java 21 compile target is in the repository, but the actual JDK running Gradle on a developer machine was not observed.

The candidate artifacts reported by the six metadata indexes are **Kotlin Gradle Plugin/compiler 2.5.0**, **KSP 2.3.15**, **Room runtime/compiler 2.8.5**, and **Play Services Location 21.4.0**. Official sources support important individual claims: Kotlin 2.5.0 is fully supported through Gradle 9.8.1 and AGP 9.4.1; AGP 9.4 supports API 37 and requires Gradle 9.6.0 or newer; Room 2.8.5 is a stable release and Room 2.8.x raised its Android minimum to API 23; and KSP 2.3.15's documented minimum KGP/Gradle/AGP floors are met by the current candidate versions.

**Gradle 9.8.2 is one patch version above Kotlin 2.5.0's documented fully supported maximum (9.8.1), but Kotlin explicitly permits using newer Gradle releases with a warning that deprecations or unsupported new features may occur. This is not evidence of incompatibility and does not, by itself, require a downgrade.** The current AGP pin matches the published Capacitor Android 9.2.0 source package; the Gradle 9.8.2 wrapper pin is verified in this repository and is also corroborated by the upstream Capacitor template change.

The project does not currently declare Kotlin/KSP, Room, or Location dependencies, and there are no Kotlin source files under `android/`. AGP 9 enables built-in Kotlin by default. For that default new DSL, Android's AGP 9 documentation says the `org.jetbrains.kotlin.android` plugin is not compatible; use the built-in Kotlin integration or deliberately opt out and validate that route. AGP 9 supplies KGP 2.2.10 at runtime by default; a higher KGP/KSP version is configured through the top-level buildscript classpath as documented by Android.

**Recommendation:** retain AGP 9.4.1 and Gradle 9.8.2 for now; available official evidence does not require lowering either. Treat the Kotlin/KSP/Room/Location candidates as **UNVERIFIED as a complete dependency set** until the POM contents and actual resolved graph are inspected and a Gradle sync/compile is run in an environment with the intended JDK and Android SDK. Do not claim a successful Android build or begin native Room implementation on the strength of artifact availability alone.

**Phase 1 go/no-go:** **No — not yet safe to proceed to production native Room implementation.** This report is a bounded investigation with unresolved POM and build validation. The missing evidence and exact closure steps are listed below.

## 2. Scope, evidence, and status vocabulary

This is an investigation only. No build scripts, dependency versions, Kotlin/Android source, lockfiles, or package manifests were changed. No dependencies were installed or upgraded, no Android build was run, and no Room implementation or Phase 2 work was started.

The following status words are used as the only compatibility status values:

- **VERIFIED** — the specific, limited claim is directly supported by an inspected project file or official documentation. It does not imply that the complete application build has passed.
- **INCOMPATIBLE** — official evidence explicitly rules out the exact configuration described.
- **UNVERIFIED** — required source evidence, an exact version matrix, raw metadata, local toolchain evidence, or an actual build result is missing.
- **EXPERIMENTAL** — the only support evidence is alpha, beta, RC, dev, or otherwise pre-stable. No proposed dependency combination in this report relies on such evidence.

No complete candidate stack is marked **INCOMPATIBLE**: the gaps found are evidence gaps or documented support-range boundaries, not proof that the artifacts cannot work together. Prerelease rows present in Maven metadata were not used as stable-version evidence.

## 3. Verified current project configuration

Project files inspected: `package.json`, `package-lock.json`, `android/build.gradle`, `android/gradle/wrapper/gradle-wrapper.properties`, `android/variables.gradle`, `android/app/build.gradle`, `android/app/capacitor.build.gradle`, `android/gradle.properties`, and the Android source tree.

| Setting | Repository evidence | Finding | Status |
|---|---|---|---|
| Capacitor packages | `package.json`, `package-lock.json` | `@capacitor/android`, `@capacitor/core`, and `@capacitor/cli` are `9.2.0`. `@capacitor/app` is `9.0.2`; it is a separate plugin version. | VERIFIED |
| Web stack | `package.json` | Angular packages are `21.2.11`; `@ionic/angular` is `9.1.0`. | VERIFIED |
| Android Gradle Plugin | `android/build.gradle` | Root buildscript classpath is `com.android.tools.build:gradle:9.4.1`. | VERIFIED |
| Gradle wrapper | `android/gradle/wrapper/gradle-wrapper.properties` | Distribution is `gradle-9.8.2-all.zip`. | VERIFIED |
| Java compile target | `android/app/capacitor.build.gradle` | Generated Capacitor configuration sets `sourceCompatibility` and `targetCompatibility` to `JavaVersion.VERSION_21`. | VERIFIED |
| JDK actually running Gradle | Not recorded in project files; no machine command/build was run | Java 21 is the compile target, not proof that `JAVA_HOME`, Android Studio's Gradle JDK, or the Gradle daemon is actually using JDK 21. | UNVERIFIED |
| SDK levels | `android/variables.gradle`; `android/app/build.gradle` | `compileSdkVersion = 37`, `targetSdkVersion = 37`, and `minSdkVersion = 26`. The app module takes compile/min from root variables and does not spell out `targetSdkVersion` in its `defaultConfig`. Capacitor 9 documentation says AGP 9 infers the app target from compile SDK when it is not explicit; the project values therefore align with target 37. | VERIFIED |
| Kotlin/KSP/Room/Location declarations | Android Gradle files and source search | No explicit KGP, KSP, Room, or Play Services Location dependency was found. The Android source tree currently contains Java, not Kotlin, sources. | VERIFIED |
| AGP 9 Kotlin mode | `android/gradle.properties` and `android/app/build.gradle` | There is no `android.builtInKotlin=false` opt-out and no external Kotlin Android plugin declaration. AGP 9's built-in Kotlin/new DSL defaults therefore matter when adding Kotlin. | VERIFIED |
| Android SDK installation | No local SDK or Gradle build was checked | Presence of SDK Platform 37 / matching build tools on the target machine is not established. | UNVERIFIED |

The published `@capacitor/android@9.2.0` source package was also inspected through the official npm registry: its `capacitor/build.gradle` declares AGP 9.4.1, defaults to compile SDK 37 and min SDK 26, and sets Java source/target compatibility to 21. This is corroborating upstream package evidence, not an Android app build result. [Capacitor Android 9.2.0 package metadata](https://registry.npmjs.org/%40capacitor%2fandroid/9.2.0) · [published package tarball](https://registry.npmjs.org/@capacitor/android/-/android-9.2.0.tgz)

## 4. Maven metadata and candidate artifacts

All six uploaded metadata XML files were read in full. They name the following latest/release versions in the supplied indexes:

| Uploaded metadata file | Maven coordinate | XML `latest` / `release` | Status and limitation |
|---|---|---:|---|
| `maven-metadata.xml` | `androidx.room:room-compiler` | `2.8.5` / `2.8.5` | The version index was inspected. It is not a POM or compatibility proof. |
| `maven-metadata-2.xml` | `androidx.room:room-runtime` | `2.8.5` / `2.8.5` | The version index was inspected. It is not a POM or compatibility proof. |
| `maven-metadata-3.xml` | `com.google.android.gms:play-services-location` | `21.4.0` / `21.4.0` | The version index was inspected. It is not a POM or compatibility proof. |
| `maven-metadata-4.xml` | `org.jetbrains.kotlin:kotlin-compiler-embeddable` | `2.5.0` / `2.5.0` | The version index was inspected. It does not show that KGP resolves this exact compiler artifact. |
| `maven-metadata-5.xml` | `com.google.devtools.ksp:symbol-processing-gradle-plugin` | `2.3.15` / `2.3.15` | The version index was inspected. It is not a tested AGP/Kotlin matrix. |
| `maven-metadata-6.xml` | `org.jetbrains.kotlin:kotlin-gradle-plugin` | `2.5.0` / `2.5.0` | The version index was inspected. It is not a POM or compatibility proof. |

The retrieval report/log state that the run received 12 HTTP 2xx responses: six metadata responses and six POM responses, with zero failed, unparseable, or unselected items. The log records these POM responses as “Retrieved,” but the raw POM bodies (or the retrieval ZIP/run directory containing them) are **not** in the supplied uploads or repository. The log itself explicitly says that HTTP retrieval does not certify compatibility. Therefore, this investigation does **not** represent the POMs as inspected and cannot report their actual transitive dependency edges.

The six missing raw POMs, with the sizes recorded by the retrieval log, are:

| Coordinate | URL recorded by retrieval log | Logged bytes | Raw POM available here? | Status |
|---|---|---:|---|---|
| `org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0` | `https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/2.5.0/kotlin-gradle-plugin-2.5.0.pom` | 10,827 | No | UNVERIFIED |
| `org.jetbrains.kotlin:kotlin-compiler-embeddable:2.5.0` | `https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-compiler-embeddable/2.5.0/kotlin-compiler-embeddable-2.5.0.pom` | 2,448 | No | UNVERIFIED |
| `com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15` | `https://repo.maven.apache.org/maven2/com/google/devtools/ksp/symbol-processing-gradle-plugin/2.3.15/symbol-processing-gradle-plugin-2.3.15.pom` | 1,863 | No | UNVERIFIED |
| `androidx.room:room-runtime:2.8.5` | `https://dl.google.com/dl/android/maven2/androidx/room/room-runtime/2.8.5/room-runtime-2.8.5.pom` | 6,292 | No | UNVERIFIED |
| `androidx.room:room-compiler:2.8.5` | `https://dl.google.com/dl/android/maven2/androidx/room/room-compiler/2.8.5/room-compiler-2.8.5.pom` | 7,181 | No | UNVERIFIED |
| `com.google.android.gms:play-services-location:21.4.0` | `https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-location/21.4.0/play-services-location-21.4.0.pom` | 2,045 | No | UNVERIFIED |

### Transitive dependency analysis boundary

The metadata indexes establish version strings and release fields only. Without the six POM bodies (and, for Android artifacts, the resolved AAR metadata/manifest), the following remain **UNVERIFIED**:

- Whether KGP 2.5.0 selects `kotlin-compiler-embeddable:2.5.0` in this configuration, and the precise KGP plugin API, Kotlin runtime, and compiler dependency graph.
- Which KSP implementation/runtime artifacts and Kotlin metadata/stdlib versions are selected by the `symbol-processing-gradle-plugin:2.3.15` POM and Gradle module metadata.
- The exact Room runtime/compiler dependency graphs, scopes, exclusions, and whether the two resolved Room artifacts remain aligned at 2.8.5 after Gradle conflict resolution.
- The exact Play Services Location 21.4.0 graph (including which common Google Play services artifacts and versions are declared) and the AAR's Android requirements. The API 24 testing guidance in Google documentation is not a substitute for the library's min-SDK metadata.
- Any version conflict with AndroidX or Google Play services dependencies already introduced by Capacitor or other plugins after Gradle resolution.

Do not infer these edges from artifact coordinates, HTTP 200 responses, metadata XML, or a neighboring release. The POM review should record dependency scopes, versions, exclusions, optional flags, parent/BOM information, and relevant Gradle module metadata. Also inspect the resolved Android AAR manifest/metadata for SDK constraints; a POM alone may not capture every Android packaging requirement.

## 5. Official documentation and release evidence

1. **Kotlin Gradle Plugin 2.5.0 range.** Kotlin's compatibility table lists KGP 2.5.0 as fully supported with **Gradle 8.14–9.8.1** and **AGP 8.8.2–9.4.1**. The same page says newer Gradle/AGP versions may be used but can produce deprecation warnings or leave some new features unsupported. Thus AGP 9.4.1 is inside the listed KGP range; Gradle 9.8.2 is just above the fully supported maximum, not documented as incompatible. [Kotlin Gradle compatibility](https://kotlinlang.org/docs/gradle-configure-project.html)

2. **Kotlin 2.5.0 and Java.** Kotlin's release notes identify 2.5.0 as a stable release (released 2026-12-02). The notes describe raising the compiler's minimum runtime JDK from 8 to 17, with a temporary opt-out; JDK 21 is above that threshold. This supports the version/JDK requirement, but does not establish which JDK a particular developer machine uses. [Kotlin 2.5.0 release notes](https://kotlinlang.org/docs/whatsnew25.html)

3. **AGP 9.4 release-line constraints.** Android's AGP 9.4 compatibility table says the maximum supported API level is **37**, the minimum/default Gradle is **9.6.0**, and the JDK minimum/default is **17**. The project uses Gradle 9.8.2 and API 37, which meet those stated bounds. The page is the AGP 9.4 release-line page; the exact 9.4.1 pin is also present in the project's build file and the inspected Capacitor 9.2.0 source package. [AGP 9.4.0 release notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes)

4. **Gradle 9.8.2 runtime.** Gradle's version-specific matrix states that a JVM from 17 through 27 is required to run Gradle 9.8.2 and lists Java 21 as supported for running Gradle from 8.5 onward. Its Android integration section says Gradle is tested with AGP 9.0 through 9.5.0-alpha02; AGP 9.4.1 is within that interval. These facts support the Gradle/AGP and JDK requirements, but are not a substitute for an app build. [Gradle 9.8.2 compatibility matrix](https://docs.gradle.org/9.8.2/userguide/compatibility.html)

5. **AGP 9 built-in Kotlin behavior.** Android's AGP 9 release notes say built-in Kotlin is enabled by default and that `org.jetbrains.kotlin.android` is not compatible with the AGP 9 new DSL. They also state AGP 9 has a runtime dependency on KGP 2.2.10 and document adding a higher KGP/KSP version to the top-level buildscript classpath. This is a configuration constraint for future Kotlin/Room work; it does not mean KGP 2.5.0 is incompatible with AGP 9.4.1. [AGP 9.0 release notes](https://developer.android.com/build/releases/agp-9-0-0-release-notes)

6. **KSP 2.3.15.** The KSP 2.3.15 release notes say it enforces minimum Gradle **8.13+** and KGP **2.2.10+**. KSP's compatibility page also lists AGP **8.12.0+**, with AGP built-in Kotlin support available from the documented 9.0 alpha14 threshold, and says KSP2's standalone `2.x.y` versions are decoupled from the exact Kotlin compiler version. The candidate Gradle/KGP/AGP versions clear those documented minimum floors. These are minimum requirements, not a full tested upper-bound matrix for the exact project combination. [KSP 2.3.15 release](https://github.com/google/ksp/releases/tag/2.3.15) · [KSP compatibility requirements](https://github.com/google/ksp#compatibility-and-minimum-requirements)

7. **Room 2.8.5.** The Android Room page lists 2.8.5 as its stable release, dated 2026-09-09; its Kotlin dependency example uses `room-runtime:2.8.5` and `room-compiler:2.8.5` through KSP. The page documents Kotlin/KSP use, while the Room 2.8.0 notes raise Android min SDK to API 23. The project min SDK 26 exceeds that Room minimum. Room 2.8.5's actual POM graph and exact KSP 2.3.15 integration remain unverified here. [Room releases and dependency instructions](https://developer.android.com/jetpack/androidx/releases/room)

8. **Play Services Location 21.4.0.** Google's Play Services setup page shows `com.google.android.gms:play-services-location:21.4.0` as a dependency example. Its release notes list Location 21.4.0 as released on 2026-06-25. The setup page's API 24+ device/emulator statement is a testing requirement for Google Play services APIs; it does **not** establish the `play-services-location:21.4.0` AAR's min SDK or transitive dependencies. Google also says to check whether Google Play services is present before using APIs. [Google Play services setup](https://developers.google.com/android/guides/setup) · [Google Play services release notes](https://developers.google.com/android/guides/releases)

9. **Capacitor Android SDK policy.** Capacitor v9 documents Android API **26+** support and a 9.x target SDK of **37**. The target SDK guide says AGP 9 infers app target SDK from compile SDK when the app does not explicitly set it. This matches the repository's min 26, compile 37, and target 37 settings. [Capacitor Android docs](https://capacitorjs.com/docs/android) · [Capacitor target SDK matrix](https://capacitorjs.com/docs/android/setting-target-sdk)

10. **Capacitor template corroboration.** The Capacitor Android 9.2.0 package source declares AGP 9.4.1, compile SDK 37, min SDK 26, and Java 21; upstream Capacitor also merged a template change to AGP 9.4.1 / Gradle 9.8.2. This supports retaining the current Capacitor baseline, but an upstream template or merged PR is not proof that every additional plugin and processor in this app resolves and builds. [Capacitor 9.2.0 package](https://registry.npmjs.org/@capacitor/android/-/android-9.2.0.tgz) · [Capacitor upstream PR #8667](https://github.com/ionic-team/capacitor/pull/8667)

## 6. Component compatibility matrix and options A/B/C

### Option profiles

| Option | Candidate profile | Intent |
|---|---|---|
| **A — keep current AGP/Gradle** | AGP **9.4.1**; Gradle **9.8.2**; KGP/compiler candidates **2.5.0**; KSP **2.3.15**; Room runtime/compiler **2.8.5**; Play Services Location **21.4.0**; Java target/JDK plan **21**; compile/target SDK **37/37**; min SDK **26**. | Most aligned with the current project and Capacitor 9.2.0 source. Gradle 9.8.2 sits one patch above KGP 2.5.0's fully supported Gradle range; Kotlin permits newer Gradle with caveats. |
| **B — stay inside KGP's fully supported Gradle range (conditional)** | Same as A, except Gradle **9.8.1**; keep AGP **9.4.1**, KGP/compiler candidates **2.5.0**, KSP **2.3.15**, Room **2.8.5**, Location **21.4.0**, Java/JDK plan **21**, compile/target **37/37**, min **26**. | Smallest toolchain-only change if policy requires the KGP fully supported Gradle range. Official Kotlin docs do **not** require this downgrade: they explicitly allow newer Gradle with caveats. This option is not selected absent a stricter policy or a reproduced issue. |
| **C — another stable Kotlin/KSP/Room set (not selected)** | No complete alternate tuple is recommended. Shared candidates would remain KSP **2.3.15**, Room runtime/compiler **2.8.5**, Location **21.4.0**, Java/JDK plan **21**, compile/target **37/37**, min **26**. Any KGP/compiler alternative must be checked against Capacitor's AGP **9.4.1** pin. Kotlin's table lists KGP **2.4.20–2.4.21** as fully supported only through AGP **9.3.1** and Gradle **9.7.0**, so it is not an evidence-based drop-in replacement within the fully supported range for this project. | No switch is justified by the evidence. Selecting a KGP 2.4.x set would either leave the published KGP full-support range or require changing the Android plugin baseline; either path would need separate validation. |

### Per-component matrix

Each status below applies only to the stated evidence. A component marked **VERIFIED** individually does not make the whole option verified.

| Component / requirement | Option A | Option B | Option C |
|---|---|---|---|
| **Kotlin Gradle Plugin (KGP)** | **VERIFIED** with AGP 9.4.1: Kotlin's KGP 2.5.0 full-support table includes AGP 9.4.1. **UNVERIFIED** for the full KGP 2.5.0 + Gradle 9.8.2 pairing because 9.8.2 is just outside the fully supported maximum; the newer-Gradle caveat is explicit, not a rejection. | **VERIFIED** for KGP 2.5.0 with AGP 9.4.1 / Gradle 9.8.1 within the published full-support ranges. | **UNVERIFIED** as a project replacement. KGP 2.4.20–2.4.21's published full range ends at AGP 9.3.1 / Gradle 9.7.0, while the current Capacitor 9.2.0 Android source declares AGP 9.4.1. |
| **Kotlin compiler embeddable** | **UNVERIFIED** that the actual KGP-resolved compiler is exactly 2.5.0; the metadata index and Kotlin release notes confirm the candidate release, but its raw KGP/compiler POMs are absent. | **UNVERIFIED** for the same missing POM/resolved-graph reason. | **UNVERIFIED** for any alternate compiler/POM graph; no replacement compiler version is selected. |
| **AGP 9 built-in Kotlin vs `org.jetbrains.kotlin.android` plugin** | **VERIFIED** that AGP 9 built-in Kotlin is the default path. **INCOMPATIBLE** to apply `org.jetbrains.kotlin.android` while retaining AGP 9's new DSL, per Android's AGP 9 migration notes; use built-in Kotlin or deliberately opt out and validate that configuration. Android documents a top-level classpath declaration when overriding AGP's default KGP 2.2.10 with a higher KGP. | Same AGP 9 rule as A. | Same AGP 9 rule if using AGP 9.3.1; this does not resolve the C profile's mismatch with the current Capacitor package. |
| **KSP** | **UNVERIFIED** as an exact KSP 2.3.15 + KGP 2.5.0 + AGP 9.4.1 + Gradle 9.8.2 + Room 2.8.5 integration. The documented minimum KGP/Gradle/AGP floors are met; those floors are not an exact tested matrix. | **UNVERIFIED** as an exact integrated stack. The KGP Gradle range improves, but the Room/KSP POM and build evidence are still missing. | **UNVERIFIED** as a complete alternate stack. KSP 2.3.15's documented floors are met by the reference values, but the exact candidate was not built or inspected transitively. |
| **Room runtime + compiler** | **VERIFIED** as individually listed stable 2.8.5 artifacts; Android's example pairs runtime and compiler at the same Room version and recommends KSP for Kotlin. Room's documented API 23 minimum is below min SDK 26. **UNVERIFIED** for exact POM edges and KSP integration. | Same individual Room/API findings as A; exact resolved graph remains **UNVERIFIED**. | Same Room 2.8.5 candidate and API finding; full combination remains **UNVERIFIED**. |
| **Play Services Location** | **VERIFIED** that 21.4.0 is listed in Google's official dependency example/release notes. **UNVERIFIED** for the artifact's min SDK, POM transitive graph, and complete pairing with this app because raw POM/AAR evidence is unavailable. | Same as A. | Same as A. |
| **AGP** | **VERIFIED** at 9.4.1 in project files and Capacitor 9.2.0 source. AGP 9.4's API 37 ceiling and Gradle 9.6 minimum align with the stated project settings. | Same AGP 9.4.1 evidence as A. | **UNVERIFIED** as a project-wide change: AGP 9.3.1 is inside the KGP 2.4.20 full-support range, but it would diverge from the AGP 9.4.1 declared by the current Capacitor Android package. No mixed-plugin build was run. |
| **Gradle** | **VERIFIED** against AGP 9.4's stated Gradle minimum and Gradle's documented AGP integration range. **UNVERIFIED** only for KGP 2.5.0's *fully supported* range; Kotlin allows later releases with caveats. | **VERIFIED** against the KGP 2.5.0 fully supported maximum (9.8.1) and AGP 9.4 minimum. No build was run. | **UNVERIFIED** as part of the current project due to the Capacitor AGP pin noted above; the standalone KGP 2.4.20 / AGP 9.3.1 / Gradle 9.7.0 limits are documented, but they do not prove the mixed project tuple. |
| **JDK** | **VERIFIED** that Gradle 9.8.2 can run on Java 21 and the project compiles Java at target 21; **UNVERIFIED** that the target machine's Gradle JVM is actually JDK 21. | Same as A. | Same Java 21 requirement; actual runtime JDK remains **UNVERIFIED**. |
| **Compile SDK** | **VERIFIED** at 37: AGP 9.4 supports API 37 and Capacitor 9.2.0 sets compile SDK 37. Local SDK installation is **UNVERIFIED**. | Same as A. | Capacitor still requires the API 37 target; AGP 9.3's API 37 support does not verify this mixed plugin setup. Overall C project setting remains **UNVERIFIED**. |
| **Target SDK** | **VERIFIED** as target 37 in project variables and Capacitor 9.x's target SDK matrix; AGP 9 inference explains the app module's omitted explicit `targetSdkVersion`. | Same as A. | Target 37 remains the requirement for Capacitor 9.x; the altered plugin tuple is **UNVERIFIED**. |
| **Min SDK** | **VERIFIED** that 26 meets Capacitor's API 26+ support and Room 2.8.x's API 23 minimum. **UNVERIFIED** for Location 21.4.0's exact minimum and for every resolved transitive dependency. | Same as A. | Same Room/Capacitor floors; Location and the altered project tuple keep the complete min-SDK result **UNVERIFIED**. |
| **Whole option** | **UNVERIFIED** — best aligned with existing Capacitor pins, but raw POMs, the complete resolved graph, the actual Gradle JVM/SDK, and an Android build are outstanding. | **UNVERIFIED** — removes the documented KGP full-support boundary only; it does not close the POM or build gaps and is not required by the Kotlin documentation. | **UNVERIFIED** — no exact alternative stack is recommended; changing KGP/AGP/Gradle introduces a Capacitor pin mismatch without solving the missing POM/build evidence. |

## 7. Recommendation and decision

1. **Keep Option A's AGP 9.4.1 and Gradle 9.8.2 pins for now.** They are already in the project and align with the inspected Capacitor 9.2.0 Android source. AGP 9.4's documented minimum Gradle is 9.6.0. No official source found here states that Gradle 9.8.2 is incompatible with AGP 9.4.1.
2. **Do not call the complete Kotlin/KSP/Room/Location set compatible yet.** The Kotlin/Gradle full-support boundary is exceeded by one patch, and the six raw POMs plus actual app build evidence are missing. The only defensible overall status is **UNVERIFIED**.
3. **Do not downgrade AGP/Gradle solely because of the 9.8.1 KGP full-support boundary.** Kotlin's docs explicitly allow newer Gradle versions with a warning. Option B is a conditional strict-range choice, not an evidence-required fix.
4. **Do not select an alternate KGP/KSP/Room bundle from artifact availability alone.** No complete Option C set was evidenced as a drop-in for Capacitor 9.2.0. The listed stable KGP 2.4.20–2.4.21 full-support range ends at AGP 9.3.1, below the current Capacitor Android module's AGP 9.4.1 declaration.
5. When native Kotlin is later added under the AGP 9 new DSL, do not apply `org.jetbrains.kotlin.android` unless the project deliberately opts out of the new DSL/built-in Kotlin and validates that route. Follow Android's built-in Kotlin/KGP override instructions and confirm KSP configuration against the exact build.

## 8. Risks and unresolved evidence

- **Raw POMs absent:** all six POM contents are required to complete the requested transitive analysis. The retrieval report/log are not substitutes.
- **No Android build:** no Gradle sync, dependency resolution, `compileDebugKotlin`, or `assembleDebug` result exists. This report does not claim a build passed.
- **Machine JDK/SDK unknown:** Java 21 is a project compile target; actual Gradle JVM and Android API 37 SDK/build tools were not checked.
- **KGP/Gradle range edge:** KGP 2.5.0's full-support maximum is Gradle 9.8.1; 9.8.2 is allowed with caveats but not within that documented full range.
- **AGP 9 Kotlin migration:** the current Android app has no Kotlin plugin or Kotlin source. Adding one must follow the AGP 9 built-in Kotlin/new DSL guidance; plugin application errors are possible if the AGP 8-era plugin pattern is copied unchanged.
- **KSP exact integration:** minimum version checks pass, but the exact KGP 2.5.0/KSP 2.3.15/AGP 9.4.1/Gradle 9.8.2/Room 2.8.5 combination is not certified by the minimum floors.
- **Location floor/runtime:** Google's API 24+ testing requirement does not prove the library's min SDK. Devices without Google Play services may not support the Location feature at runtime; the official setup guide says to check service availability.
- **AAR constraints:** for Android libraries, inspect AAR metadata/manifest as well as POMs; min SDK and compile SDK constraints are not safely inferred from metadata indexes.

## 9. Exact next steps to close the investigation

1. Upload or extract the original `native-metadata-results.zip` / raw run folder, or upload the six raw POMs listed in Section 4. Preserve the original coordinates and filenames. The report/log currently establish only that responses were retrieved, not what they contain.
2. Read each raw POM and relevant Gradle module metadata. Record direct/transitive dependencies, scope, version, exclusions, optional flags, parent/BOM constraints, and any Kotlin compiler/stdlib version selection. Compare Room runtime/compiler and shared Google Play services components for conflicts.
3. Resolve the actual Location AAR and inspect its manifest/AAR metadata for Android requirements. Do not use the API 24 testing statement as a proxy for its min SDK.
4. On the intended development machine, record `java -version`, `android/gradlew.bat --version` (or `./gradlew --version` on Unix), and confirm Android SDK Platform 37/build tools are installed. This confirms the actual Gradle JVM rather than just the Java compile target.
5. After raw dependency evidence is reviewed, run a no-feature Android Gradle sync/dependency report and the smallest appropriate compile using JDK 21 and SDK 37. If dependency declarations are later added under approval, inspect `:app`'s resolved runtime and KSP configurations, then run at least `:app:compileDebugKotlin` and `:app:assembleDebug`. Record exact command output; do not treat a successful metadata fetch as a build result.
6. Revisit Option A versus the conditional Gradle 9.8.1 Option B only if the dependency graph, local build, or a strict support policy requires it. Do not use Option C without a separately evidenced Capacitor-compatible toolchain.
7. Update this report with the POM findings and actual build result. Only then make a Phase 1 decision on whether native Room implementation is safe to begin; obtain explicit approval before any Phase 2 work.

## Sources and local evidence references

Official external sources are linked inline above. The project-side facts are from the repository files listed in Section 3. The retrieval artifacts available for this investigation were `/tmp/arena-coding-uploads/maven-metadata.xml`, `maven-metadata-2.xml` through `maven-metadata-6.xml`, `RETRIEVAL-REPORT.md`, and `RETRIEVAL-LOG.md`; the raw POMs and reported ZIP/run directory were not present in the uploaded set.
