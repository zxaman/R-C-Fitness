# Room schema exports

`FitnessDatabase` is schema version 1 with `exportSchema = true`. The KSP option in `app/build.gradle` writes generated Room schema snapshots under this directory (package-qualified database directory and versioned JSON). The supplied Windows test archive does not contain the expected version 1 snapshot, and no generated schema JSON is in this checkout. Obtain the actual Room processor output and commit it; the Arena workspace has no JDK or Android SDK and cannot independently reproduce or validate the schema identity hash.

Do not hand-edit generated schema JSON. Future database changes must increase the version, add an explicit non-destructive `Migration`, generate/check in the new Room schema file, and add migration tests. Destructive migration fallback is intentionally disabled.
