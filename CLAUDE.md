# Detour

Personal, sideloaded Android app that blocks social media apps and sites on a schedule and offers an arXiv reading feed instead. Kotlin + Jetpack Compose, fully local.

Read `SPEC.md` before changing behaviour: it is the agreed product decisions. When a change contradicts it, raise it with the user and update `SPEC.md` in the same change.

## Architecture invariants

- **Blocking is computed, never stored.** `blocking(now)` is a pure function of the active group, focus sessions and pauses; it yields the enforcing groups whose blocked lists combine. The AccessibilityService calls it on every event. Alarms only refresh the status notification; enforcement must keep working if every alarm is dropped.
- **`core/` is plain Kotlin** with zero `android.*` imports, so it unit-tests on the JVM. Engine, Matcher, LockPolicy, PausePolicy and Presets live there.
- **Every edit to schedule, blocked list or pause settings goes through `LockPolicy`.** During a block, only stricter edits pass. In the app this means calling `DetourRepository.apply(edit)`, never the DAO directly.
- **The AccessibilityService is the single enforcement point** (apps, browsers, Settings guard). Keep it cheap: return early when not blocking, and inspect address bars only when a browser is in the foreground.
- Per-browser address-bar view IDs live in one file (`BrowserUrlReader.kt`), since browser updates break them.

## Logging

Log through `AppLog` (`system/logging/`), never `android.util.Log` directly, so every line lands in the shareable 24-hour log. Log decisions with their reason (enforcing groups, matching rule), not just outcomes. Log lines carry domains and package names only: never full URLs, page content or typed text.

## Working with the user

The user is new to Kotlin. Write plain, explicit code over clever abstractions, and briefly explain unfamiliar Kotlin/Android idioms when introducing them.

Device: Samsung S24 Ultra, One UI 9, Android 17. The user installs and tests on it; Claude cannot. Say exactly what to check on the device when a change needs on-device verification. When debugging, ask the user to send the shared log file (Settings → Share logs).

## Device workflow

- Build with Android Studio's JDK: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew assembleDebug`. adb is `~/Library/Android/sdk/platform-tools/adb`; the phone's serial is `RZCX70HTRGA`. It disconnects often; wrap adb calls in `timeout`.
- Read logs from Detour's own file, which survives restarts and cleared Logcat: `adb exec-out run-as com.georgedsouza.detour cat files/logs/app.log`.
- `uiautomator dump` stops every accessibility service while it runs, Detour included. Use `screencap` for screenshots during tests.
- After an install, One UI sometimes leaves the service enabled but stuck "binding". Check `dumpsys accessibility` for `Bound services`; if empty, re-toggle with `settings put secure enabled_accessibility_services` (blank, then the component).
- `adb shell input keyevent KEYCODE_HOME` does not make YouTube float in picture-in-picture; only the user's gesture does.

## Testing

Test `core/` first (TDD), especially midnight-crossing time blocks, pause expiry and lock rules. Run with `./gradlew test`.

## Escape hatch

A bad schedule can lock the user out of their own phone. Keep these always working: Safe Mode reboot, and `adb uninstall com.georgedsouza.detour`.
