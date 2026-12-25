# Design

What the screens of Lunara follow, for everybody who changes one. The Android app and
the web app show the same screens with the same words, and use the same colors and sizes
under the same names.

## Screens

Every screen answers one question. The answer is the largest text on it, and what
explains it follows below.

| Screen | Question | Order |
| --- | --- | --- |
| Today | Where am I in my cycle? | Fixed current date and cycle status, action for today, explicitly labelled estimate, shortcuts to Calendar and History |
| Today, for a partner | What has been shared with me? | Only the current shared status, estimate, optional tip and question; no edit action |
| Calendar | On which days? | One month, date exploration, selected day, date-specific status and action, legend |
| History | How regular is it? | Usual length of cycle and period, chart legend and edit hint for trackers, every cycle as a bar to scale |
| Settings | Where do I change this? | A list of pages, one topic each |

Sections are separated by space and a thin line. Quiet raised surfaces give Today, the selected calendar day, the history summary, settings groups and tips a clear focal point; the account-free web entry option is another contained choice. Avoid a dashboard of competing cards, shadows and gradients. At most one
filled button is visible at a time. Everything else that can
be tapped is an outlined button or an underlined link.

## Colors

Warm paper, soft stone and deep evergreen give the interface a calm, grounded feeling.
Dark mode uses a warmer charcoal green rather than pure black. Red and blue are reserved for data: red is
bleeding, blue is the estimate of the fertile days. No button, link or heading uses
them, so a colored area always carries information.

| Name | Light | Dark | Used for |
| --- | --- | --- | --- |
| `paper` | `#faf6ef` | `#202821` | background |
| `raised` | `#fffdf8` | `#29342c` | dialogs, text fields and quiet focal surfaces |
| `well` | `#ebe6da` | `#333e34` | quiet areas, for example the rest of a cycle |
| `line` | `#d8d1c3` | `#485347` | lines between sections |
| `edge` | `#777e71` | `#899589` | borders of controls |
| `ink` | `#273d31` | `#ebefe7` | text, filled buttons |
| `ink-soft` | `#4c6052` | `#c1cbbd` | explanations |
| `ink-faint` | `#606d61` | `#a9b5a7` | labels beside a chart |
| `period` | `#b3203c` | `#e5536f` | bleeding |
| `period-soft` | `#ecc3ca` | `#6a3040` | a period with an assumed end |
| `fertile` | `#25619e` | `#5b9be6` | fertile days, estimated |
| `alert` | `#9a3412` | `#f5a27a` | errors and actions that delete something |

The values are in `apps/web/src/styles/tokens.css` and
`apps/android/app/src/main/java/de/lunara/app/ui/theme/LunaraColors.kt`. Tests compare
both files. They also check the contrast in both themes: at least 4.5:1 for text and
3:1 for marks and the borders of controls.

## Marks for days

A day uses the same mark in the calendar, the history and the legend. Calendar is the sole date-exploration screen; it aligns with real weekdays, frames today and the selected date, and has one keyboard tab stop with arrow and week navigation. Today stays anchored to the actual day, so a historical selection cannot redirect its primary action. History retains proportional bars because it compares actual durations; the legend and tracker edit hint explain the chart.

| Mark | Meaning |
| --- | --- |
| filled red | recorded bleeding |
| pale red | a period without a recorded end; five days are assumed |
| hatched red | the range in which the next period is expected to start |
| hatched blue | estimated fertile days |

Hatching always means "estimated". Whether something was recorded or calculated can
therefore be seen without color, on a printed page and with any kind of color vision.
Screen readers get the same information in words.

An estimate is always a range. No screen reduces it to a single day, and every forecast
says how many cycles it rests on. If there is none, the screen names the reason and what
would change it.

## Type

Schibsted Grotesk, with five sizes and three weights. The font is part of both apps, so
nothing is loaded from a font service. All sizes follow the text size of the browser or
of Android, and digits in columns have the same width.

| Size | Used for |
| --- | --- |
| 38 (48 on a wide screen) | the title, once per screen |
| 26 | the number or date a section is about |
| 19 | a smaller value, a heading in a dialog |
| 16 | text, labels and buttons |
| 14 | dates below a chart, notes |

## Words

- A button says what it does: "Save", "Period ends today".
- An error says what is wrong and what helps. It shows no codes.
- An estimate is called an estimate. No sentence explains how somebody feels by the
  phase of a cycle.
- The same thing has the same name on every screen.
- German uses "du" and avoids gendered words. English is written for readers in several
  countries, so dates name the month.
- No exclamation marks, no praise, no emoji.
- Invite an entry when someone is ready. Avoid pressure, streaks, aesthetic assumptions or judgments about a person’s body.

The texts are in `apps/web/src/i18n/{de,en}.ts` and in `res/values/strings.xml` (German)
and `res/values-en/strings.xml` of the Android app. A test compares the ones that both
apps share. Tips have rules of their own, see [TIP_QUALITY.md](TIP_QUALITY.md).

## Behavior

- A change is visible at once, with a way to take it back. Only what cannot be taken back
  asks beforehand.
- While something loads or the server is away, the last known state stays on the screen,
  with a note about its age. A screen says that there are no entries only if there really
  are none.
- Controls are at least 48 pixels high. Everything works with a keyboard, a screen reader
  and text at 200 percent, on a screen from 320 pixels in width.
- Transitions take 120 milliseconds and disappear if the system asks for less motion.

## The mark

Two open arcs and a dot. It shows neither a phase of the moon nor progress through a
cycle. The files `lunara.svg` and `lunara-maskable.svg` in `apps/web/public/icons` are the
source of the PNG files, which `npm run icons:generate --workspace @lunara/web` creates.
