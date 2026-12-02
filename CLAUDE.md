# Detour

Personal, sideloaded Android app that blocks social media apps and sites on a schedule and offers an arXiv reading feed instead. Kotlin + Jetpack Compose, fully local.

Read `SPEC.md` before changing behaviour: it is the agreed product decisions. When a change contradicts it, raise it with the user and update `SPEC.md` in the same change.

## Architecture invariants

- **Blocking is computed, never stored.** `blocking(now)` is a pure function of the active group, focus sessions and pauses; it yields the enforcing groups whose blocked lists combine. The AccessibilityService calls it on every event. Alarms only refresh the status notification; enforcement must keep working if every alarm is dropped.
- **`core/` is plain Kotlin** with zero `android.*` imports, so it unit-tests on the JVM. Engine, Matcher, LockPolicy, PausePolicy and Presets live there.
- **Every edit to schedule, blocked list or pause settings goes through `LockPolicy`.** During a block, only stricter edits pass.
- **The AccessibilityService is the single enforcement point** (apps, browsers, Settings guard). Keep it cheap: return early when not blocking, and inspect address bars only when a browser is in the foreground.
- Per-browser address-bar view IDs live in one file (`BrowserUrlReader.kt`), since browser updates break them.

## Logging

Log through `AppLog` (`system/logging/`), never `android.util.Log` directly, so every line lands in the shareable 24-hour log. Log decisions with their reason (enforcing groups, matching rule), not just outcomes. Log lines carry domains and package names only: never full URLs, page content or typed text.

## Working with the user

The user is new to Kotlin. Write plain, explicit code over clever abstractions, and briefly explain unfamiliar Kotlin/Android idioms when introducing them.

Device: Samsung S24 Ultra, One UI 9, Android 17. The user installs and tests on it; Claude cannot. Say exactly what to check on the device when a change needs on-device verification. When debugging, ask the user to send the shared log file (Settings → Share logs).

## Testing

Test `core/` first (TDD), especially midnight-crossing time blocks, pause expiry and lock rules. Run with `./gradlew test`.

## Escape hatch

A bad schedule can lock the user out of their own phone. Keep these always working: Safe Mode reboot, and `adb uninstall com.georgedsouza.detour`.
