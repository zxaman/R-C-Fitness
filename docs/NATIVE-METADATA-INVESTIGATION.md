# Native metadata retrieval — status and reproducibility

**Updated:** 2026-12-13
**Purpose:** Record which artifact metadata was inspected, distinguish publication from compatibility, and preserve the optional Windows raw-archive workflow.

## Retrieval status

The supplied attachment set included a retrieval report/log and six Maven `maven-metadata.xml` indexes, but did not include the raw POM files or ZIP. The PowerShell retrieval script was **not** run in this Linux workspace.

Separately, official artifact endpoints were fetched through the page-retrieval tool and the returned POM text inspected on 2026-12-13 for:

- `org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0`
- `org.jetbrains.kotlin:kotlin-compiler-embeddable:2.5.0`
- `com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15`
- `androidx.room:room-runtime:2.8.5`
- `androidx.room:room-compiler:2.8.5`
- `com.google.android.gms:play-services-location:21.4.0`

Gradle module metadata was also fetched for KGP `2.5.0`, KSP `2.3.15`, Room runtime `2.8.5`, and Room compiler `2.8.5`. The direct URLs and relevant dependency edges are recorded in [the native compatibility investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md). The page-tool responses are not persisted as raw files in the repository.

**Important boundary:** POM/module retrieval establishes published coordinates, variants and declared dependency edges. It does **not** establish KGP/KSP/AGP integration, the final conflict-resolved app graph, Room source generation, an Android build, or runtime behavior. Do not infer compatibility from artifact availability alone.

## Pinned project baseline

| Component | Existing value; unchanged |
|---|---:|
| Capacitor Android | `9.2.0` |
| Android Gradle Plugin | `9.4.1` |
| Gradle wrapper | `9.8.2` |
| JDK / Java source target | `21` |
| Compile / target SDK | `37` / `37` |
| Minimum SDK | `26` |

## Script and optional raw archive

`scripts/check-native-metadata.ps1` remains a retrieval aid. It requests official Maven Central and Google Maven metadata and candidate POMs, writes response bodies and a per-run log, then packages the report and one timestamped run directory into an ignored ZIP. It does not install dependencies, run Gradle/npm, change project configuration, or prove compatibility. The PowerShell runtime/parser and the script itself have not been exercised on this Linux host.

If byte-for-byte local raw responses are required for an audit, run this from the repository root on Windows PowerShell:

```powershell
.\scripts\check-native-metadata.ps1
```

The default output is under `investigation/native-metadata/`; the script's output ZIP is `investigation/native-metadata/native-metadata-results.zip`. The script can be rerun for provenance, but rerunning it is not necessary to correct the former claim that no POMs were retrieved: the direct POM inspections are already recorded above.

## Compatibility-document corrections

Older drafts said KGP `2.5.0`'s official compatibility row was unresolved, Room stable availability had not been established, and no current Location POM/version was checked. Those claims are superseded by the official sources and artifact inspection recorded in [NATIVE-COMPATIBILITY-INVESTIGATION.md](NATIVE-COMPATIBILITY-INVESTIGATION.md):

- Kotlin's current compatibility table lists KGP `2.5.0`, with fully supported Gradle through `9.8.1` and AGP through `9.4.1`.
- AndroidX lists stable Room `2.8.5`; its current Kotlin dependency example uses KSP.
- Google's current Play Services setup guide lists `play-services-location:21.4.0`, and the candidate POM has been inspected.

These findings establish published coordinates and declared dependency edges, **not** proof that the project's complete native dependency graph resolves or compiles. Following the user's Phase 1 authorization, the repository now integrates built-in Kotlin (KGP `2.2.10` default), KSP `2.3.15`, Room `2.8.5`, schema v1 source/export, repositories and the Capacitor bridge. The exported schema JSON is present from main commit `74ec845` and matches the updated archive entry, but no KSP task was run in this workspace. Play Services Location remains unselected. The workspace still has no local JDK or Android SDK, and no Gradle resolution/build, Room instrumentation test or device test has run. Published constraints support implementation; Windows build verification remains open.
