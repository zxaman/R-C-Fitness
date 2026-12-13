# Native metadata retrieval and Phase 1 evidence status

**Prepared:** 2026-12-13

**Retrieval status:** Pending Windows execution. The PowerShell script was created but has **not** been run; no Maven metadata or POMs were retrieved by this task.

## 1. Objective

Retrieve official Maven version indexes and raw POMs from Maven Central and Google Maven using the user's Windows network, then use those files to complete—not assume—the Phase 1 Kotlin/KGP, KSP, stable Room 2.x and Play Services Location compatibility review.

A successful HTTP download only proves that a server returned a response. It does not by itself prove a dependency combination is compatible with this application.

## 2. Pinned project baseline

| Component | Approved value (unchanged) |
|---|---:|
| Capacitor Android | `9.2.0` |
| Android Gradle Plugin | `9.4.1` |
| Gradle wrapper | `9.8.2` |
| JDK / Java source and target | `21` |
| Android compile / target SDK | `37` / `37` |
| Android minimum SDK | `26` |
| Workout database | AndroidX Room only |

No Gradle, Capacitor, SDK, JDK, Angular, TypeScript or dependency configuration was changed. No alternate database was added.

## 3. Artifacts the script will retrieve

The script is [`scripts/check-native-metadata.ps1`](../scripts/check-native-metadata.ps1). It queries the official repository roots:

- Maven Central: `https://repo.maven.apache.org/maven2`
- Google Maven: `https://dl.google.com/dl/android/maven2`

It downloads `maven-metadata.xml` for:

| Repository | Coordinate | Version handling |
|---|---|---|
| Maven Central | `org.jetbrains.kotlin:kotlin-gradle-plugin` | Index plus candidate POM `2.5.0` |
| Maven Central | `org.jetbrains.kotlin:kotlin-compiler-embeddable` | Index plus candidate POM `2.5.0` |
| Maven Central | `com.google.devtools.ksp:symbol-processing-gradle-plugin` | Index plus candidate POM `2.3.15` |
| Google Maven | `androidx.room:room-runtime` | Select latest numeric stable `2.x` version common with compiler metadata, then download its POM |
| Google Maven | `androidx.room:room-compiler` | Select the same common stable `2.x` version, then download its POM |
| Google Maven | `com.google.android.gms:play-services-location` | Select latest numeric non-prerelease version listed, then download its POM |

Kotlin `2.5.0` and KSP `2.3.15` are investigation candidates only, not approved dependencies. The script filters Room to stable numeric `2.x` releases and does not query or use Room3.

The script records version indexes, fixed-candidate POM attempts, stable-version selection outcomes, HTTP codes, timestamps, source URLs, byte counts, response paths and errors. It saves raw successful responses and raw HTTP error bodies. Network or artifact failures are recorded per request and do not stop later artifact requests. Every run also writes a `RETRIEVAL-LOG.md` inside its timestamped run folder and creates/overwrites `native-metadata-results.zip` containing the root report and that complete run folder. ZIP creation failures are recorded in the report when possible. The script does not install dependencies, invoke Gradle/npm, read or print environment variables, or change project configuration. For older Windows PowerShell/.NET Framework defaults, it enables TLS 1.2 only in the script's PowerShell process; this is not a persistent system setting.

## 4. Official evidence available before the Windows retrieval

The prior GitHub-only compatibility review is documented in [the native compatibility investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md). Its key findings, checked 2026-12-13, remain:

- **Kotlin/KGP:** the official table gives KGP `2.4.20–2.4.21` full-support maxima of Gradle `9.7.0` / AGP `9.3.1`, below the pinned pair. The KGP `2.5.0` row in the checked official docs source still has placeholders; an authoritative `2.5.0` statement for AGP `9.4.1` / Gradle `9.8.2` was not found.
- **KSP:** release `2.3.15` states minimums of KGP `2.2.10+` and Gradle `8.13+`. This is not a full compatibility matrix for KGP `2.5.0` and the pinned project.
- **Stable Room 2.x:** its current stable version, runtime/compiler POMs, processor mode, transitive dependencies and SDK requirements were not verified. Room3 `3.1.0-rc01` was observed in AndroidX mainline but is not used as a stable substitute.
- **Play Services Location:** no current version, POM, dependency graph or Android requirements were verified.

No complete dependency combination is established by those sources. No compatibility claim is made here pending retrieval and review of the Maven files.

## 5. Compatibility matrix status before retrieval

| Component / relationship | Candidate or evidence | Official guarantee for pinned stack | Status |
|---|---|---|---|
| Kotlin compiler / KGP | `2.5.0` candidate; `2.4.21` has published bounds | `2.4.21` does not cover AGP `9.4.1` / Gradle `9.8.2`; `2.5.0` exact bounds are unavailable | **Unverified** |
| KSP plugin | `com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15` candidate | Minimum versions only; exact KGP `2.5.0` + AGP `9.4.1` integration is not guaranteed | **Unverified** |
| Stable Room runtime | Version to be selected from stable Room 2.x metadata | No POM/metadata retrieved; SDK and transitive requirements unknown | **Blocked** |
| Stable Room compiler | Same stable version as runtime, if metadata confirms availability | No POM or KSP/KAPT integration statement retrieved | **Blocked** |
| Play Services Location | Version to be selected from Google Maven metadata | No POM/metadata retrieved; Android and transitive requirements unknown | **Blocked** |
| Complete combination | Must be assessed together | No complete dependency graph or exact-target compatibility statement | **Not verified** |

This matrix distinguishes official compatibility documentation from artifact existence. No experimental Android build was run in the Linux workspace.

## 6. One-command Windows workflow

After pulling/checking out the updated branch, open Windows PowerShell at the project root and run this single command:

```powershell
.\scripts\check-native-metadata.ps1
```

That is the only command needed to perform retrieval, write the report and per-run log, and build the ZIP. The script creates its output folders automatically and records failed requests instead of stopping the remaining requests. It does not require Node/npm, an Android SDK, JDK, emulator, device, dependency install or Gradle invocation. The per-request timeout defaults to 30 seconds.

## 7. Output locations and the one ZIP to upload

The default output root is:

```text
investigation/native-metadata/
```

Every run creates a UTC timestamped folder with milliseconds, for example `run-20261213T101530123Z/`. After the script finishes, the output layout is:

```text
investigation/native-metadata/
  RETRIEVAL-REPORT.md
  native-metadata-results.zip
  run-<UTC timestamp>/
    RETRIEVAL-LOG.md
    maven-central/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml
    maven-central/org/jetbrains/kotlin/kotlin-gradle-plugin/2.5.0/kotlin-gradle-plugin-2.5.0.pom
    maven-central/org/jetbrains/kotlin/kotlin-compiler-embeddable/...
    maven-central/com/google/devtools/ksp/symbol-processing-gradle-plugin/...
    google-maven/androidx/room/room-runtime/...
    google-maven/androidx/room/room-compiler/...
    google-maven/com/google/android/gms/play-services-location/...
```

Upload **only** `investigation/native-metadata/native-metadata-results.zip`. It contains the root `RETRIEVAL-REPORT.md` plus the complete run folder for that execution (including its `RETRIEVAL-LOG.md`, all downloaded files, and any saved HTTP error bodies). The ZIP is recreated on each execution and includes only that run, not older timestamped runs. The root report records actual UTC retrieval times, URLs, HTTP statuses, paths and errors; its file paths are relative so they do not expose the local Windows profile path. The PowerShell console prints the full local paths when the run finishes. If a request gets a non-2xx response, its response body is saved with an `.http-<status>.body` suffix. A network failure with no HTTP response is recorded without inventing a status code.

The entire `/investigation/native-metadata/` directory, including the ZIP, is ignored by Git. The script has not been run in this workspace: no Maven metadata, POM, retrieval report, or ZIP has been generated here. Those results must be created by running the command on your Windows machine.

## 8. Exact changes made in this task

- **Modified:** `scripts/check-native-metadata.ps1` to write both the root report and per-run log, then create `native-metadata-results.zip` containing the report and current run folder. Archive failures are added to the report when possible.
- **Modified:** this document, `docs/NATIVE-METADATA-INVESTIGATION.md`, with the one-command workflow and exact report, run-folder, log and ZIP paths.
- **Unchanged:** `.gitignore` already ignores `/investigation/native-metadata/` from the preceding merged change; no generated outputs are committed.
- **Not modified:** `README.md`, `docs/ARCHITECTURE.md`, `docs/PHASE1-REQUIREMENT-MAP.md`, package manifests/lockfiles, Capacitor configuration, Gradle files, Android source and dependency versions.

## 9. Commands executed and actual results

- Inspected the current branch, project pins, prior compatibility report, `.gitignore` and existing script/output paths.
- A local Python whitespace scan of `.gitignore`, the script and this report — **passed**; `git diff --check` and staged `git diff --cached --check` — **passed**.
- Confirmed the local workspace has no `pwsh` or `powershell` executable. Therefore the PowerShell parser/syntax check could not be run on this Linux host.
- `scripts/check-native-metadata.ps1` — **not run**. No Maven metadata or POM was retrieved; no retrieval timestamp or HTTP status exists yet.
- No dependency installation, Android build, Room build, database test, or Windows SDK access was performed.

## 10. Remaining blockers and recommendation

The script is a retrieval aid, not a compatibility validator. After Windows output is shared, inspect each POM's dependencies/variants and compare release metadata with the official KGP/KSP/Room/Android compatibility statements. Evaluate the full combined matrix against Capacitor `9.2.0`, AGP `9.4.1`, Gradle `9.8.2`, JDK `21`, SDK `37` and min SDK `26` before selecting or installing anything.

Stable Room availability and requirements, the exact KGP `2.5.0` support range, KSP's full compatibility with that candidate, and Play Services Location's transitive/Android requirements remain **blocked** until the user runs the script and shares its report and raw files. Phase 1 remains **incomplete**. No toolchain change or implementation is approved by this document; wait for the metadata review and explicit user approval.
