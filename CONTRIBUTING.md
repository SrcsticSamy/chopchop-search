# Contributing to ChopChop Search

Thank you for helping improve ChopChop Search!

## Prerequisites

- **JDK 17**
- **Android SDK 35** (`minSdk` 29, `targetSdk` 35) configured via `ANDROID_HOME` or `local.properties` (`sdk.dir=...`)

## Local Verification

Run formatting checks, Android lint, and unit/UI tests before opening a pull request:

```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
```

You can auto-format Kotlin code with:

```bash
./gradlew ktlintFormat
```

## Code & Architecture Guidelines

- **Offline guarantee:** Never add `INTERNET`, `ACCESS_NETWORK_STATE`, analytics, or network-capable libraries.
- **File size discipline:** Keep every Jetpack Compose UI file and `ViewModel` file at **<= 380 LOC** after `./gradlew ktlintFormat`. Split sub-components or effect helpers into cohesive files in the same package when needed.
- **Manual DI:** Dependencies live in `AppContainer` (`app/src/main/java/dev/chopchop/search/`) without code-generation DI frameworks.
- **Tests:** Add or update JUnit / Robolectric tests under `app/src/test/` for any behavioral change or bug fix.

## Commit Style

Use [Conventional Commits](https://www.conventionalcommits.org/):

- `feat(scope): ...` — new user-facing capability
- `fix(scope): ...` — bug fix
- `refactor(scope): ...` — internal restructure without behavior change
- `docs(scope): ...` — documentation updates
- `test(scope): ...` — test additions or fixes
- `chore(scope): ...` — build, release, or maintenance tasks
