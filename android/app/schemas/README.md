# Room schema exports

`FitnessDatabase` is schema version 1 with `exportSchema = true`. The KSP option in `app/build.gradle` writes generated Room schema snapshots under this directory (package-qualified database directory and versioned JSON). The first snapshot must be generated and committed after a successful Android Gradle/KSP build on the pinned Windows toolchain; the current Arena workspace has no JDK or Android SDK, so it cannot produce or validate Room's generated identity hash here.

Do not hand-edit generated schema JSON. Future database changes must increase the version, add an explicit non-destructive `Migration`, generate/check in the new Room schema file, and add migration tests. Destructive migration fallback is intentionally disabled.
