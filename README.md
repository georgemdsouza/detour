# Detour

An Android app that blocks social media apps and websites on a schedule, and offers a feed of research papers as the alternative to doom scrolling.

> **Status:** feature-complete against [`SPEC.md`](SPEC.md) and tested on a Galaxy S24 Ultra (One UI 9, Android 17). Personal project, sideloaded only.

## Features

- **Groups**: profiles with their own schedule, blocked list and pause rules. One group is active at a time.
- **Scheduled blocking**: multiple time blocks per group, including windows that cross midnight, plus an uncancellable **Focus now** session.
- **Apps and websites**: blocks apps like Instagram, Facebook and YouTube, and their sites in Chrome, Samsung Internet, Firefox, Brave and Edge.
- **Hard to cheat**: settings can only get stricter during a block; pauses are timed, limited per day and start after a countdown.
- **Visited sites history**: domains you visit, sorted by frequency, with one tap to block any of them.
- **Reading feed**: your saved links plus new arXiv papers on topics you choose, opened in a distraction-free reader.
- **Shareable logs**: a rolling 24-hour log and crash reports, exportable as one text file.

Everything runs on the device. No accounts, no servers, no tracking.

## How it works

A single Android `AccessibilityService` is notified by the system whenever the foreground app or a browser's address bar changes. On each event it calculates whether a block is active from the clock and your groups, without relying on timers, and shows a block screen if the app or domain is on the list.

See [`SPEC.md`](SPEC.md) for the full product spec.

## Tech

Kotlin · Jetpack Compose · Room · AccessibilityService · arXiv API

## Building

Requires Android Studio. Open the project, let Gradle sync, and run on a device with USB debugging enabled. The app is meant to be sideloaded; it is not distributed through the Play Store.

After installing, enable the service under **Settings → Accessibility**. On Android 13+ you may first need **App info → ⋮ → Allow restricted settings**.

If a schedule ever locks you out, reboot into Safe Mode or run `adb uninstall com.georgedsouza.detour`.

## License

[MIT](LICENSE)
