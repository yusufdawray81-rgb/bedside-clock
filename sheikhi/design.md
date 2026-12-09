# Sheikhi — Design Language

Read this file before building any screen. Build the screen with one job, then
check it against this file and fix anything that breaks it.

## 1. Genre: Character

Sheikhi lives or dies on a daily habit: focus every workday, pray five times a day.
That makes it a **Character** app (Duolingo, Finch), not a Quiet tool.

Rules we follow from the genre:

1. **A character with real emotions.** Sheikhi is focused, proud, worried, sleepy,
   celebrating, calm. He reacts to what you just did.
2. **Rounded shapes.** Curves everywhere: the character, the cards, the buttons.
3. **One bold colour we own.** Red. Used the same way everywhere.
4. **Big celebrations.** Finishing a focus block throws a party.

**The test:** if you deleted Sheikhi, the app should stop working. He is the block
screen, the prayer call, the win and the widget. He is never a corner decoration.

## 2. The gap we own

Every screen-time blocker (Opal, one sec, ScreenZen, Freedom) is either a calm gem,
a grey system dialog or a breathing exercise. None of them have **a person on your
side**, and none of them treat **prayer** as the natural break in a working day.

Sheikhi is an older brother from the Gulf who keeps watch while you work and walks
you to prayer. That is the material nobody else owns.

## 3. Colour

One background, one accent. Every other colour has a meaning.

| Token | Hex | Use |
|---|---|---|
| `navy-900` | `#0B1630` | App background, prayer-lock background |
| `navy-800` | `#13234A` | Cards, sheets, widget background |
| `navy-700` | `#1D3263` | Raised elements, inactive ring track, dividers |
| `red-500` | `#D22B3A` | **The accent.** Primary button, active ring, "blocked" state, the one thing that matters now |
| `red-300` | `#F0828B` | Red text on navy at small sizes (pressed states, links) |
| `white` | `#FFFFFF` | Primary text, hero numbers, icons |
| `mist` | `#B8C2D9` | Secondary text, labels |
| `kandura` | `#3D74D9` | **Character only.** Sheikhi's kandura. Never used in UI |
| `sand` | `#E9DCC3` | **Character only.** Skin highlight / prayer mat. Never used in UI |

Rules:

- The screen is navy. Red marks the **one** thing that matters now. If two things
  are red, one of them is wrong.
- Red on navy is for large text (24+), icons and fills only. Small red text uses
  `red-300`.
- White on red passes AA (5.1:1). White on navy is 16.5:1. Mist on navy is 9.2:1.
- No gradients for decoration. One allowed gradient: the prayer-lock sky (navy-900
  to navy-800, top to bottom), because it says "evening is coming".
- No green. Success is said by Sheikhi celebrating, not by a colour.

## 4. Type

One family for both scripts: **Rubik** (Google Fonts, Latin + Arabic). Its rounded
corners match the Character genre.

| Style | Size / line height | Weight | Use |
|---|---|---|---|
| `hero` | 72 / 76 | 700 | The one number on a screen (minutes, countdown) |
| `display` | 32 / 38 | 700 | Screen title, Sheikhi's line on the block screen |
| `title` | 24 / 30 | 600 | Card titles, prayer name |
| `body` | 16 / 24 | 400 | Body text |
| `label` | 14 / 20 | 500 | Buttons, chips, list rows |
| `caption` | 12 / 16 | 500 | Small labels under hero numbers, uppercase in Latin only |

- Numbers use tabular figures so countdowns don't jitter.
- Arabic uses the same sizes, with line height +4.
- Arabic UI uses Eastern Arabic numerals (٠١٢٣) for prayer times and minutes;
  English uses Western numerals.

## 5. Spacing, radius, layout

- **Spacing scale:** 4 / 8 / 16 / 24 / 32 (and 48 for screen top padding). Nothing
  else.
- **Radius:** 24 everywhere (cards, sheets, buttons, widget). Chips and the primary
  button are full pills (height 56 → radius 28 reads as the same curve).
- **Screen padding:** 24 left/right.
- **One job per screen.** One hero element per screen. If a screen needs a second
  headline, it needs a second screen.
- **RTL:** layouts mirror in Arabic. Sheikhi does not mirror (he is a person, not an
  arrow). Progress rings still fill clockwise.

## 6. Icons

One set: **Phosphor Icons, Regular weight**, 24px, white or mist. Filled weight only
for the active tab. No emoji anywhere in the UI.

## 7. Motion

Springs, not linear slides. Things overshoot a touch and settle.

| Token | Spring (Flutter `SpringDescription`) | Use |
|---|---|---|
| `spring-snappy` | mass 1, stiffness 400, damping 28 | Buttons, chips, toggles |
| `spring-settle` | mass 1, stiffness 220, damping 18 | Cards entering, sheets, Sheikhi stepping in |
| `spring-party` | mass 1, stiffness 180, damping 10 | The win: Sheikhi jumps, numbers land |

- Sheikhi always has an idle loop: a slow float up and down (3 s), the cape sways, and a blink every 4–7 s. He
  never freezes.
- Numbers roll (count up) when they change.
- Nothing pops in from nowhere: every element enters from where it logically comes
  from (Sheikhi steps in from the side; the lock sheet rises from the bottom).
- Respect "Remove animations" in Android settings: springs become 150 ms fades.

## 8. Sheikhi, the character

**Who he is:** a floating cartoon character, drawn flat like Duolingo's owl or
Finch's bird. Inspired by the spirit of the Gulf's mascot tradition (a headdress
that comes alive), but entirely our own design: no FIFA/La'eeb shapes, marks or
embroidery.

- **Head:** a white sphere with soft bottom-right shading and one highlight. Big
  cartoon eyes (white with navy pupils and a glint), short navy brows, pink cheeks,
  a small navy mouth. No nose, no beard.
- **Shemagh:** red-and-white, draped over the sphere and flowing down both sides
  like a cape, with a white hem. The front flaps are bright red (`#D22B3A`), the back
  of the cape a darker red (`#A51E2C`) for depth. A navy agal sits on top.
- **Kandura:** blue (`#3D74D9`), seen between the shemagh flaps, with the tarboosha
  tassel down the front. Blue sleeves end in small white sphere hands.
- **Floats:** no legs. A soft shadow below him, and he bobs gently in his idle loop.

The reference drawing is `Sheikhi.dc.html` on the design board; every mood is a
state of that one drawing.

**Moods (each is a Rive state):**

| Mood | When | Pose |
|---|---|---|
| `calm` | Default, home screen | Standing, gentle smile, idle breath |
| `focused` | Focus session running | Arms folded, nodding slowly, eyes on the timer |
| `guarding` | Block screen | One hand raised, palm out, friendly but firm |
| `worried` | Streak at risk, emergency exit used | Eyebrows up, hand on chin |
| `proud` | Block finished, blocks resisted | Hand on chest, big smile |
| `celebrating` | The win | Jumps, shemagh flies, arms up |
| `prayer` | Prayer lock | Calm, prayer mat rolled under his arm, looking ahead |
| `sleepy` | Late night, after Isha | Eyes half closed, yawning |

**Respect rules (non-negotiable):**

- Sheikhi is never shown performing salah, never in prostration, never mid-prayer.
  At prayer time he is walking to pray, mat under his arm.
- He never mocks prayer, religion or anyone's level of practice. No guilt, no
  shaming.
- No caricature of people: he is a friendly headdress-and-kandura character, never a mocking human face. Keep him the way an
  Emirati would draw a friend.
- Before launch, someone who knows Emirati culture and Islam reviews his design and
  every line he says.

## 9. Voice

**Three words:** warm, firm, brotherly.

He talks like an older brother who is on your side: short, specific, a little dry
humour, never preachy. He uses "you", not "users". He never says "Access denied",
"Error" or "Oops".

| Moment | English | Arabic |
|---|---|---|
| Block screen | You set this rule this morning. Morning you was right. | أنت حطّيت هالقاعدة الصبح، وكنت على حق. |
| Prayer lock | Asr is in. Phone down, prayer first. The feed will wait. | دخل وقت العصر. خلّ التلفون، الصلاة أول. |
| Focus starts | Focus on. I'll keep watch. | ركّز، وأنا أحرس. |
| The win | 50 minutes, no scrolling. Kafo. | ٥٠ دقيقة بدون تصفّح. كفو! |
| Streak at risk | No focus today yet. Twenty-five minutes. That's all I'm asking. | ما ركّزت اليوم للحين. ٢٥ دقيقة بس. |
| Emergency exit | Okay. It's your call. I'll be here when you're back. | تمام، القرار قرارك. أنا هني لين ترجع. |

All Arabic copy is checked by a native Gulf Arabic speaker before launch.

## 10. The moments AI skips

### The empty screen (no apps chosen yet)
Sheikhi stands alone, looking around. "Nothing to guard yet. Pick the apps that
steal your time." One red button: **Choose apps**. No grey box.

### The error (accessibility access lost)
Android sometimes switches off the service. Sheikhi looks worried, standing outside
a closed door. "Android took my post. Tap here and let me back in." One red button
opens the right settings page directly.

### The win (focus block finished)
Full screen. Sheikhi celebrates (`spring-party`), the minutes roll up in `hero`
type, the streak chip grows by one. One line: "50 minutes, no scrolling. Kafo."
One button: **Done**. Second option is text only: "Another 25?".

### The block screen (signature moment)
The blocked app fades and blurs behind navy-900 at 92%. Sheikhi steps in from the
side (`spring-settle`), raises his hand (`guarding`). His line in `display` type.
Under it, small in mist: time left in the session. One button: **Back to work**
(closes the app, returns home). No "open anyway" button: the emergency exit lives
behind a long-press on the time-left text.

### The prayer lock
Screen fades to the prayer sky. A thin white crescent at the top. Prayer name in
`title`, the countdown in `hero` inside a white ring on a navy-700 track. Sheikhi in
`prayer` pose. Line: "Asr is in. Phone down, prayer first." No buttons except the
hidden emergency exit (long-press on the countdown).

## 11. The widget (designed first)

**2×2 (main):** navy-800, radius 24. Top: Sheikhi's face (current mood). Middle:
next prayer name in `title`, time in `display`. Bottom: today's focus minutes in
`label`, mist. Tap opens the app. During a focus session the time becomes a red
countdown.

**4×1 (strip):** Sheikhi's face · "Maghrib 18:02" · "95 min focused" · a red play
button to start a 25-minute block.

## 12. Notifications

Specific, well-timed, human. Never "Don't forget to…".

- Adhan time: "Asr is in. I've locked Instagram and TikTok for 15 minutes."
- Focus done: "50 minutes done. Kafo. Take five."
- Schedule starting: "Work hours start in 5 minutes. Finish that scroll."
- After three ignored nudges in a row, he backs off: "These reminders don't seem to
  help today. I'll stay quiet until tomorrow."

## 13. The cheap test (run before shipping any screen)

- [ ] Character genre, and Sheikhi has a job on this screen (or the screen is
      settings).
- [ ] Navy background, red marks only the one thing that matters now.
- [ ] Rubik only, Phosphor Regular only, 4/8/16/24/32 spacing only, radius 24.
- [ ] One job, one hero element.
- [ ] No emoji doing a designer's job. No decorative gradient.
- [ ] Motion settles (springs); nothing pops in from nowhere.
- [ ] Empty, error and win states are designed, not default.
- [ ] Every line sounds like Sheikhi, in both languages.
- [ ] Works in RTL (Arabic) and with large font sizes.
- [ ] If Sheikhi were deleted, this screen would feel generic.
