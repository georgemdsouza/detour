# Detour — Spec

A personal Android app that blocks social media apps and sites on a schedule, and offers a curated paper-reading feed as the alternative to doom scrolling.

## Platform

- Personal use, sideloaded APK. Not designed for Play Store distribution.
- Target device: Samsung Galaxy S24 Ultra, One UI 9, Android 17.
- Kotlin + Jetpack Compose. `minSdk 26`, latest `targetSdk`.
- Fully local: no backend, no accounts, no API keys. Persistence via Room.

## Blocking engine

A single **AccessibilityService** is responsible for all enforcement:

- **App blocking** — detects when a blocked app comes to the foreground, pauses its media, and shows the block screen **on top of it** (no Home press: leaving a video app via Home makes it float in picture-in-picture).
  - Repeated events per launch are collapsed with a short cooldown; an event during the cooldown schedules a re-check instead of being dropped, so reopening an app straight away is still caught.
  - The block screen counts as the foreground app, so a covered app isn't blocked twice.
- **Browser blocking** — reads the address bar of supported browsers and matches against blocked domains. Ignored while the bar has focus (typing). On match: open a neutral page (google.com) in that browser, reusing one tab, then show the block screen. Pressing Back is not enough: sites like Facebook leave several redirects in the history.
  - Supported browsers (in priority order): Chrome, Samsung Internet, Firefox, Brave, Edge. Chrome's New Tab page counts as "no site".
  - Any other installed browser is treated as a blocked app while a block is active.
- **Picture-in-picture** — during a block, a blocked app's floating window is paused (when it reports playback) and closed with the accessibility "dismiss" action. Checked on window changes, when the block state changes, and at most once a second on other events; retried every 2 s while the window exists. Never expanded back to full screen (that loops).
- **Media pausing** — via `MediaSessionManager`, which requires **Notification access**. A notification listener exists only for this; notification content is never read. Apps that don't report playback state (e.g. YouTube Shorts) can't be paused and rely on the dismiss action.
- **Settings guard** — while a block is active (including while paused), bounces the user out of this app's own Accessibility settings page, App info page, and the uninstall dialog (`packageinstaller`, used when uninstalling from the home screen).

Escape hatch (documented, not built): reboot into Safe Mode, or `adb uninstall` from a computer.

## Groups

A **group** is a full profile: a name, its own time blocks, its own blocked list and its own pause rules.

- **Exactly one group is active** at any time. Its time blocks and blocked list drive scheduled blocking.
- The active group can be switched **only when no block is active**.
- The active group can't be deleted; make another group active first. Renaming a group is always allowed.
- First launch creates one group, "Default", with the Instagram, Facebook and YouTube presets.

## Schedule

- Each group has multiple **time blocks**, each with a set of days, a start time and an end time.
- Scheduled blocking is active if any time block **in the active group** is active.
- Windows may cross midnight (e.g. 23:00–07:00). A crossing window belongs to the day it starts.
- **Focus now** — manual session (30m / 1h / 2h / custom) starting immediately, using a chosen group (defaults to the active group). Same rules and locks as a scheduled block. Cannot be cancelled; only pauses apply. Only one Focus now session runs at a time: starting another is refused until it ends.
- **Enforcing groups** — the groups whose block is active right now: the active group (if one of its time blocks covers now) plus the Focus now group (if a session covers now). When both apply, their blocked lists **combine**: anything blocked by either stays blocked.

## Blocked list

Each group has its own blocked list:

- **Presets** — Instagram, Facebook, YouTube, X, Reddit, TikTok, Snapchat, LinkedIn. Each preset blocks both its app package(s) and its domains (e.g. YouTube → `com.google.android.youtube`, `youtube.com`, `m.youtube.com`, `youtu.be`).
- **Any installed app** — app-only blocking, chosen from an installed-apps picker.
- **Custom domains** — free-text domains, matched including subdomains.

## Locks

While a block is active (scheduled or Focus now), for each **enforcing group**:

- Time blocks, apps, presets and domains can be **added** but not removed, shortened or disabled. An edited time block counts as "not shortened" only if it still covers every minute of the week the old one did (e.g. Mon–Fri 09–18 → Mon–Sat 08–19 is fine; 09–17 or dropping a day is refused).
- Pause settings cannot be loosened.
- The group cannot be deleted.

Also while a block is active:

- The active group cannot be switched.

Groups that are not enforcing can be edited freely at any time.

## Pause

- Pause rules are per group. Defaults: 5, 15 or 30 minutes; **20-second countdown**; maximum **3 pauses per day**.
- Starting a pause requires the countdown screen first. Leaving the countdown screen cancels it.
- Pause is offered on the block screen and on the home screen while blocking.
- A pause suspends all blocking (every enforcing group).
- When two groups are enforcing, the **stricter** pause rules apply (fewer pauses, longer countdown, shorter durations).
- The daily pause count is **shared across all groups** and resets at local midnight.
- Blocking resumes automatically when the pause ends.
- All values configurable per group (subject to the lock rules above).

## Block screen

Full-screen activity shown when a blocked app or domain is hit, styled as a yellow diversion sign (yellow is used only while a block is in force):

- Time remaining in the current block.
- **Pause** → countdown flow (if pauses remain).
- **Go to home screen** → home screen.
- **Read something useful** → opens the feed.

## Feed

Two sources, saved links listed first:

1. **Saved links** — user-added URLs, via paste or Android share sheet into the app.
   An arXiv abstract, PDF or HTML link is saved as that paper's HTML page, so it opens like a feed paper (falling back to the PDF) and isn't saved twice.
2. **Topics** — user-defined keywords searched against the **arXiv API**, newest first.

Behaviour:

- Paper cards show title, authors, date and an abstract snippet; tap to expand the abstract.
- arXiv results cached locally; refreshed on open if older than 1 hour, plus pull-to-refresh.
- **Read tracking** — opened items are dimmed and sink to the bottom.
- **Swipe to dismiss** — removes an arXiv result permanently.
- **Star** — promotes an arXiv result into saved links.
- **Done** — saved links can be marked done and move to an archive.
- Feed is usable at any time, not only during blocks.

Reading:

- Items open in an **in-app WebView reader** (no address bar).
- arXiv items prefer the HTML version (`arxiv.org/html/<id>`), falling back to PDF.
- Overflow menu: **Open in browser**.
- The reader is a browser the blocker can't see into, so it checks for itself: while a block is in force it won't load a site the enforcing groups block, including links followed inside it.
- When arXiv has no HTML version (404), the PDF is downloaded once and drawn page by page inside the reader.

Paper source is behind an interface so Semantic Scholar etc. can be added later.

## Visited sites history

- The AccessibilityService records **domains only** (never full URLs) from every supported browser, at all times — inside and outside blocks.
- Stored per domain per day: visit count and last-visited time.
- Local only. Auto-deleted after **30 days**; a **Clear history** button wipes it.
- History screen lists domains sorted by visits this week. Each row shows **"Already blocked in: …"** for the groups that block it.
- Tapping ➕ on a row opens a **group picker** (checkboxes, active group ticked by default) to add the domain to one or more groups. Allowed at any time, including mid-block, since adding is always stricter.

## Stats

Local, per day:

- Blocked attempts per app / domain.
- Pauses used and minutes paused.
- Papers / links opened.

Shown as a **Today / This week** card on the home screen, with the most-blocked apps and sites this week. Stats and pause records are kept for **60 days**.

## Logging & crash reports

**What is logged** (default level):

- Crashes (uncaught exceptions, captured by a process-wide handler and written before the process dies).
- Accessibility service connected / disconnected.
- Block decisions: app or domain, blocked or allowed, and why (enforcing groups, matching rule).
- Pauses started / ended, group switches, Focus now sessions.
- Alarms fired.
- arXiv fetch errors.
- Browser address bar not found (e.g. a browser renamed its view ID).

**Detailed logging** switch in settings adds every accessibility event and address-bar read. It turns itself off after **1 hour**.

**Line format**: `timestamp LEVEL Component message`, with levels INFO / WARN / ERROR.

**Privacy**:

- Only domains and package names. Never full URLs, page content or typed text.
- Sharing offers a **"Hide sites and apps"** toggle (off by default) that replaces names with stable placeholders (`site#3`, `app#7`) in the shared copy only.

**Retention**:

- Rolling **24 hours** of log lines, capped at **5 MB** (oldest dropped first, whichever limit hits first).
- The **last 3 crash reports** are kept separately, regardless of age.
- Stored in app-private storage. Writes happen off the main thread.

**Log viewer**: a screen in settings showing the last 24 hours, newest first, filterable by level.

**Share logs**: Android share sheet with one plain `.txt` file containing:

1. Header — app version, device model, Android and One UI versions, Accessibility / battery / Never sleeping / notifications status, active group, enforcing groups, pauses used today, detailed logging state, time span covered.
2. Crash reports.
3. Log lines.

## Onboarding & reliability

First-run checklist (✅/❌ with a button deep-linking to the right settings page for each):

- Accessibility service enabled **and actually running**. One UI sometimes leaves the service enabled but stuck "binding" after an app update or a change to its capabilities; detect this and ask the user to toggle it off and on.
- **Notification access** granted (pauses blocked videos).
- "Allow restricted settings" granted (required for sideloaded Accessibility apps).
- Battery usage set to **Unrestricted**.
- App added to Samsung **Never sleeping apps**.
- Notifications permission granted.
- Advanced Protection mode off (it can disable non-accessibility AccessibilityService use).
- Samsung **Auto Blocker** off (it blocks sideloaded installs and USB debugging).

The checklist lives at the top of **Settings**. On first run, the app opens Settings while any item is still to do; Home shows "N to set up" on the Settings row. Items Android won't let an app read (Never sleeping apps, Auto Blocker, and Advanced Protection before Android 16) show **?** with a "Done" tick box the user sets themselves.

Ongoing notification showing current state, e.g. "Blocking until 18:00", "Paused" with a live countdown, or "Not blocking · next block Mon 09:00". Exact alarms at each boundary (block start/end, pause end) keep it current, and are set again after a reboot.

## Out of scope (for now)

- Play Store distribution.
- Recording full URLs or in-app (non-browser) web views.
- Device Admin uninstall protection.
- Sources beyond arXiv (Semantic Scholar, HN, Reddit, RSS).
- LLM summaries.
- History charts and streaks.
- iOS.
