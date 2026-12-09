# Sheikhi — Feature Spec (v1)

Every v1 feature in detail: what it does, how it behaves, its defaults, its edge
cases, and how it is built on Android. Items marked **DECIDE** need the owner's
call before building; each has a recommended default.

---

## 1. Onboarding (first launch)

One job per screen, Sheikhi on every screen.

1. **Welcome.** Sheikhi waves: "I'm Sheikhi. I'll guard your focus and walk you to
   prayer."
2. **Language.** English / العربية. Defaults to the phone's language.
3. **Pick apps to guard.** Installed apps, searchable. Social, video and game apps
   shown first as suggestions. Nothing pre-selected.
4. **Work hours (optional).** Days and times, or Skip.
5. **Location for prayer times.** Ask for approximate location. If refused: pick a
   city from a list.
6. **Permissions, one per screen, each explained by Sheikhi:**
   - Notifications.
   - Accessibility service, with the Android 13+ "Allow restricted settings"
     walkthrough (App info → ⋮ → Allow restricted settings → then turn on the
     service).
   - Display over other apps.
   - Alarms & reminders (exact alarms).
   - Ignore battery optimisation.
7. **Done.** "I'll keep watch." Goes to Home.

**Edge cases.** A permission refused → onboarding continues; Home shows the
designed "Android took my post" card with a button straight to the right settings
page. Onboarding can be reopened from Settings.

**Built with:** Flutter screens; `permission_handler`; platform channel to open
the exact Android settings pages.

---

## 2. Guarded apps

- One list of guarded apps, shared by focus sessions, work hours and prayer locks.
- Add/remove any time from Settings or the empty state.
- **Never guardable:** Sheikhi itself, phone/dialer, emergency, Settings, the
  default SMS app. (Guarding Settings would trap you; calls must always work.)

**Built with:** `PackageManager` query of launchable apps (with
`QUERY_ALL_PACKAGES`), icons cached.

---

## 3. Focus timer

- Start from Home or the widget: **25**, **50**, or **custom (5–180 min)**.
- **Running screen:** countdown ring, Sheikhi `focused`, "3 apps guarded".
- **Ongoing notification** (required for a foreground service): "Focus on.
  23 min left." Tapping it opens the running screen.
- **End early:** hold the button 3 s. Minutes so far still count toward today; the
  block doesn't count as completed and gives no celebration.
- **Finish:** the Win screen (or a notification + vibration if the phone is
  elsewhere). Offers "Take five" (a 5-minute break timer) or "Another 25?".
- **Restart-safe:** the end time is saved; after a reboot or app kill the session
  resumes.

**DECIDE — prayer during a session.** Recommended: the session **pauses** during
the prayer lock and resumes after, so prayer is a real break and focus minutes
stay honest. (Alternative: the clock keeps running.)

**Built with:** Kotlin foreground service holding the session; Flutter UI.

---

## 4. Scheduled work hours

- Weekly schedule with one or more blocks per day (e.g. 9:00–12:30, 13:30–17:00).
- **DECIDE — default week.** Recommended: **Mon–Fri 9:00–17:00** (UAE work week);
  editable.
- Starts and stops by itself. Notification 5 minutes before: "Work hours start in
  5 minutes. Finish that scroll."
- Guarding during work hours works exactly like a focus session, and the minutes
  count toward focus and the streak.
- **Day off** toggle on Home: skips today's schedule, Sheikhi goes `sleepy`, and
  the streak is not broken.

**Built with:** `AlarmManager` exact alarms for each start/stop; boot receiver
re-arms them after a restart.

---

## 5. The block screen (signature moment)

- Appears the instant a guarded app comes to the front while any guard is active
  (focus, work hours or prayer).
- Full-screen overlay: the app blurred behind navy, Sheikhi `guarding` steps in,
  one line, time left, **Back to work** (closes the app and goes home).
- **Lines rotate:** a bank of about 20 lines per mode (focus, work hours, prayer)
  in both languages, so it never feels repetitive. Example: "You set this rule this
  morning. Morning you was right."
- Every block counts as a **block resisted** in stats.
- **Not in v1:** silencing notifications from guarded apps (they still arrive;
  opening them hits the block screen).

**Built with:** `AccessibilityService` listens for window changes → if the package
is guarded and a guard is active, show a `TYPE_ACCESSIBILITY_OVERLAY` window with
the block screen, and send the user home.

---

## 6. Prayer times

- Calculated **on the phone, offline** (no prayer-time API) with the `adhan`
  library.
- **Method:** chosen automatically from the country (UAE → UAE/Dubai method; Saudi
  → Umm al-Qura; and so on). Can be changed in Settings.
- **Asr:** standard (Shafi'i/Maliki/Hanbali) by default, Hanafi optional.
- **Offsets:** ±minutes per prayer, to match your local mosque.
- Shows Fajr, Sunrise (info only), Dhuhr, Asr, Maghrib, Isha. On Fridays Dhuhr
  shows as **Jumu'ah**.
- Location refreshed when the app opens and once a day; last location cached, so it
  works offline and when travelling.

**DECIDE — adhan sound.** Recommended for v1: a **soft chime** with the
notification. Full adhan audio later (needs a properly licensed recording).

---

## 7. Prayer lock

- At each adhan time: notification ("Asr is in. I've locked Instagram, TikTok and
  YouTube for 15 minutes.") and the guarded apps lock.
- **Lock length:** 15 minutes by default, editable.
  **DECIDE — Jumu'ah.** Recommended: **45 minutes** on Friday Dhuhr.
- **Which prayers lock:** all five by default; each can be switched off.
- **Optional heads-up** 10 minutes before (off by default).
- **Prayer lock screen:** crescent, prayer name, countdown ring, Sheikhi in his
  `prayer` pose, one line.
- **DECIDE — "I've prayed".** Recommended: after 5 minutes an **"I've prayed"**
  button appears and ends the lock early; Sheikhi looks `proud`. **No prayer
  history is kept**: Sheikhi doesn't keep score of anyone's prayers.
- **Pause prayer reminders:** for 1–7 days from Settings, with no reason asked
  (travel, illness, or any personal reason). Focus features keep working.

**Built with:** exact alarms per prayer, recalculated daily at midnight and on
location/time-zone change; the same overlay as the block screen in prayer mode.

---

## 8. Emergency exit

- Hidden on purpose: long-press the time on the block or prayer screen for
  **10 seconds**, then type a phrase ("I choose to open this" / Arabic
  equivalent; the phrase can be changed in Settings).
- **DECIDE — what it unlocks.** Recommended: **all guarded apps for 5 minutes**,
  then the guard resumes. The session itself is not cancelled.
- Sheikhi turns `worried`: "Okay. It's your call. I'll be here when you're back."
- Every exit is counted in stats. No limit, no punishment.

---

## 9. Sheikhi's moods (what decides his face)

| Situation | Mood |
|---|---|
| Default | `calm` |
| Focus or work hours running | `focused` |
| Block screen | `guarding` |
| Prayer lock / prayer notification | `prayer` |
| Block finished, "I've prayed", block resisted | `proud` |
| Win screen, streak milestones | `celebrating` |
| Workday after 18:00 with under 25 focus minutes; emergency exit used | `worried` |
| After Isha + 1 h, or day off | `sleepy` |

---

## 10. Streaks and the win

- **DECIDE — streak rule.** Recommended: a streak day = **at least 25 focus
  minutes on a workday**. Days off and non-work days don't break it.
- Every completed focus block → the Win screen.
- **Milestones** at 7, 30, 100 and 365 days → a bigger celebration and a special
  Sheikhi line.

---

## 11. Stats

One screen, one hero number: **this week's focus hours**. Under it: 7 bars (one per
day), blocks resisted, emergency exits, current and longest streak. No prayer
statistics. All data stays on the phone.

---

## 12. Home-screen widgets

- **2×2:** Sheikhi's face, next prayer + time, today's focus minutes. During a
  session the time becomes a red countdown.
- **4×1:** Sheikhi · next prayer · focus minutes · ▶ start 25 minutes.
- Countdown uses Android's native `Chronometer` so it ticks without draining
  battery; the widget refreshes on every state change.

**Built with:** `AppWidgetProvider` + `RemoteViews` in Kotlin, data shared from
Flutter via `home_widget`.

---

## 13. Notifications (all of them)

| When | Text (EN) | Channel |
|---|---|---|
| Focus running | "Focus on. 23 min left." | Ongoing, silent |
| Focus done | "50 minutes done. Kafo. Take five." | Default |
| Work hours in 5 min | "Work hours start in 5 minutes. Finish that scroll." | Default |
| Adhan time | "Asr is in. I've locked 3 apps for 15 minutes." | Prayer (chime) |
| Prayer heads-up (opt-in) | "Asr in 10 minutes." | Prayer |
| Streak at risk (workday 20:00, <25 min) | "No focus today yet. Twenty-five minutes. That's all I'm asking." | Default |
| After 3 ignored nudges | "These reminders don't seem to help today. I'll stay quiet until tomorrow." | Default |
| Access lost | "Android took my post. Tap to let me back in." | High |

Each channel can be silenced from Android settings.

---

## 14. Settings

Guarded apps · Work hours · Focus defaults (25/50) · Prayer: method, Asr
calculation, offsets, which prayers lock, lock length, Jumu'ah length, heads-up,
pause reminders · Emergency phrase · Language · Sounds & vibration · Permission
check (green/red per permission, with fix buttons) · Re-run onboarding · Erase all
data.

---

## 15. Language and layout

English and Arabic, chosen at onboarding, switchable in Settings. Full RTL in
Arabic; Eastern Arabic numerals in Arabic. All Arabic copy reviewed by a native
Gulf Arabic speaker before launch.

---

## 16. Reliability on a real phone

- Boot receiver restores sessions, schedules and prayer alarms after a restart.
- Battery-optimisation exemption requested at onboarding; per-brand tips for
  Samsung, Xiaomi, Oppo, Huawei and others that kill background apps.
- The permission check (Settings) and the "Android took my post" card catch it
  when Android switches the service off.

---

## 17. Privacy

**DECIDE — no internet.** Recommended: the app ships **without the INTERNET
permission**. Prayer times are calculated offline, nothing is uploaded, and there
are no ads or analytics. Android itself guarantees it.

---

## Not in v1

iOS · accounts/sync · silencing guarded apps' notifications · website blocking ·
adhan audio · Quran/hadith content · prayer history · payments · Play Store.
