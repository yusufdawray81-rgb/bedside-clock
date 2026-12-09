# Sheikhi — Product Plan (v1)

Sheikhi is an Android screen-time blocker with a character. Sheikhi is an Emirati
man in a blue kandura with a red-and-white shemagh. He guards your focus, calls you
to prayer, and celebrates when you get real work done.

Order of work: **plan → design → build**. This file is the plan. The design
language lives in [design.md](design.md). Every screen built later reads design.md
first.

## Decisions so far

| Area | Decision |
|---|---|
| Platform | Android only, shipped as a sideloaded APK |
| Genre (Premium App Playbook) | **Character**: a daily habit with a character at its heart |
| What gets blocked | Apps the user chooses (Instagram, TikTok, YouTube…) |
| Prayer time | Hard lock on the chosen apps until the prayer window ends |
| Sessions | Both: a timer you start, and scheduled daily work hours |
| Prayer times | Automatic from GPS, standard calculation method for the region |
| Religious text | Short reminders only. No Quran or hadith quotes in v1 |
| Languages | English + Arabic, full right-to-left layout |
| Tech stack | Flutter UI + a small native Kotlin module for blocking |
| Character art | Vector (SVG) illustration, animated with Rive |
| Data | On the phone only. No account, no server |
| Business | Free, personal use |
| Target phone | Android 13 or newer |

## v1 features

1. **Focus timer.** Start a 25, 50 or custom-minute block. Chosen apps are blocked
   until it ends.
2. **Scheduled work hours.** Daily blocks (for example Sun–Thu, 9:00–17:00) that
   start and stop automatically.
3. **The block screen.** When a blocked app opens, Sheikhi steps in over it with one
   line, like "You set this rule this morning. Morning you was right." This is the
   app's signature moment.
4. **Prayer times.** Five daily prayers calculated from GPS. A notification at each
   adhan time, then a hard lock on the chosen apps for the prayer window. The window
   length is a setting (default 15 minutes).
5. **Emergency exit.** A hard lock needs a way out. Hold for 10 seconds, then type a
   short phrase. Deliberate, never a reflex. Every exit is counted in stats.
6. **Sheikhi's moods.** Focused, proud, worried, sleepy, celebrating, and calm at
   prayer time. He reacts to the streak and to what you just did.
7. **The win.** Finishing a focus block throws a celebration: Sheikhi cheers,
   minutes roll up, the streak grows.
8. **Home-screen widget.** Next prayer, today's focus minutes, Sheikhi's face.
   Designed first (the playbook says the widget is the product).
9. **Streaks and stats.** Daily focus minutes, streak days, blocks resisted,
   emergency exits. Stored only on the phone.
10. **Settings.** App picker, work hours, prayer window length, calculation method
    override, language, emergency-exit phrase.
11. **Onboarding.** Meet Sheikhi, pick apps, then grant permissions one at a time,
    each explained by Sheikhi. Includes the Android 13 "Allow restricted settings"
    walkthrough.

### Out of scope for v1

iOS · accounts and cloud sync · payments · Quran and hadith quotes ·
social features · Play Store release.

## Architecture

```
Flutter app (Dart)
├── UI screens, Rive animations, onboarding, stats, settings
├── Local storage (Drift/SQLite + shared_preferences)
├── Prayer time calculation (adhan package, GPS via geolocator)
└── Platform channel ──► Kotlin module
                          ├── AccessibilityService: detects the foreground app
                          ├── Overlay window: shows Sheikhi over blocked apps
                          ├── AlarmManager exact alarms: prayer + schedule start/stop
                          ├── Foreground service: keeps blocking alive during sessions
                          └── AppWidgetProvider: home-screen widget
```

### Android permissions and the hard parts

| Need | Permission / API | Note |
|---|---|---|
| Know which app is open | Accessibility Service | Android 13+ sideloaded apps must first be unlocked: App info → ⋮ → Allow restricted settings |
| Draw Sheikhi over other apps | `SYSTEM_ALERT_WINDOW` | User grants in settings |
| Prayer reminders on time | `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` | Android 12+ |
| Notifications | `POST_NOTIFICATIONS` | Android 13+ runtime prompt |
| Prayer times | Location (coarse is enough) | Cache last location for offline use |
| Survive battery savers | Ignore battery optimisations prompt | Some phone brands kill background services |
| List installed apps | `QUERY_ALL_PACKAGES` | Fine for sideloading |

### Build and install

- `flutter build apk --release`, signed with a keystore you own (kept out of git).
- Install the APK on the phone, then follow onboarding.

## Build order (from the playbook)

1. **Design** — design.md, Sheikhi character sheet, key screens. ← current phase
2. **Widget** — the home-screen widget with next prayer + focus minutes.
3. **Notification** — prayer and focus notifications, with Sheikhi's voice.
4. **The app** — blocking engine first (native), then focus, prayer lock, block
   screen, win, stats, settings, onboarding.
5. **APK** — release build, install, test on the real phone for a week.

## Before launch

- Have someone who knows Emirati culture and Islam review Sheikhi's design and every
  line he says, in both languages. A native Arabic speaker checks the Arabic copy.
- Run "the cheap test" checklist in design.md on every screen.
