## Rejected: Gradle configuration cache

Gradle suggests it on every build. **Tested 2026-09-12 and not adopted.** It works — no
incompatibility errors — but the gain is irrelevant here:

| Build | Time |
|---|---|
| incremental, no config cache | 881 ms |
| incremental, cache reused | 401 ms |

It only speeds up the *configuration* phase. Our costs are elsewhere: a clean build is ~90 s
(compile + dex) and `installDebug` ~27 s (pushing the APK). Enabling it persistently also
means editing `gradle.properties`, an upstream file, adding a merge conflict for half a
second — and it is still `[Incubating]`, failing in confusing serialization errors that a
student has no way to interpret. Use `./gradlew --configuration-cache` ad hoc if ever needed.
