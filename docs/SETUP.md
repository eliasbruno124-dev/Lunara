# Using Lunara

> The screenshots in this guide show version 1.7.0; the steps still apply, although the colors and styling have since changed.

This guide is for the people who use the apps: starting with or without a server,
inviting a second person, choosing what they see, keeping a backup and moving to a new
phone. Setting up the server is described in [INSTALL.md](INSTALL.md).

The pictures show made-up people and entries.

1. [On one phone, without a server](#1-on-one-phone-without-a-server)
2. [With your own server](#2-with-your-own-server)
3. [Inviting a second person](#3-inviting-a-second-person)
4. [What the second person sees](#4-what-the-second-person-sees)
5. [Reading the calendar and the estimate](#5-reading-the-calendar-and-the-estimate)
6. [Backup and moving to another device](#6-backup-and-moving-to-another-device)
7. [Import and export](#7-import-and-export)
8. [Questions](#8-questions)

## 1. On one phone, without a server

You need a phone with Android 8 or newer and `lunara-release.apk` from the
[latest release](https://github.com/eliasbruno124-dev/Lunara/releases/latest). Open the
file. Android asks once whether the browser may install apps.

<img src="screenshots/android-start.png" width="280" align="right" alt="First page of the Android app: only on this device, on your own server, I have an invitation">

Then choose **Only on this device** and **Start**. Periods, the calendar, daily entries
and reminders work without an account and without internet. What is missing is a second
person and use on several devices.

The entries are encrypted and exist only on this phone. If it gets lost or you delete the
app, they are gone. A [backup](#6-backup-and-moving-to-another-device) protects you from
that.

The browser offers something similar: under **Use in this browser only** the web app
encrypts everything with a passphrase and stores it in the browser. It has no daily
entries and no reminders, and browsers delete stored data when space runs out. On a
phone, the Android app is the better choice.

<br clear="right">

## 2. With your own server

On Android choose **On your own server** and enter the address that also opens Lunara in
the browser. In the browser just open it. On an iPhone, open it in Safari and choose
**Share → Add to Home Screen**, then Lunara starts like any other app.

What comes next depends on the server:

| You see | It means |
| --- | --- |
| **Create the first account** | The server is new. The setup code is in its log, see [INSTALL.md](INSTALL.md#3-create-your-account) |
| **Sign in** | Use your username and password |
| **Sign in with Authentik** | The operator has connected Authentik, see [AUTHENTIK.md](AUTHENTIK.md) |

If somebody invited you, do not create an account of your own first. Follow the
invitation, it leads to the right kind of account.

Both apps keep a copy of the data and work offline. New entries are sent when there is a
connection again. A line at the top of the screen says when something is still waiting or
the server refused a change.

Daily entries and reminders exist only in the Android app. Everything else is available
in both.

## 3. Inviting a second person

The person who records the cycle opens **Settings → Partner → Create invitation** and
passes on the link, the QR code or the code. The other person either opens the link in
the browser or chooses **I have an invitation** in the Android app and scans the QR code.
Then they create their own account, and both are connected.

An invitation works once. It stays valid until it is used or until you withdraw it on the
same page. Its code is shown only once, a new invitation replaces the old one.

Somebody who already has an account can enter the code under **Settings → Partner →
Accept an invitation**. That turns the account into a partner account and only works
while it has no entries. Lunara never moves or deletes existing entries for this.

## 4. What the second person sees

<img src="screenshots/android-sharing.png" width="280" align="right" alt="Settings, Partner: switches for everything that can be shared">

At first only the estimated start of the next period is shared. The other person also
gets a daily tip and can ask you a short question. Everything else has its own switch under
**Settings → Partner**: period days, the approximate phase, the fertile window and each
part of the daily entry. Of the daily entries only the current day is shared.

**Pause sharing** hides everything at once. The other person then only sees that sharing
is paused.

The other person can look up what is shared under **Settings → Sharing** but cannot
change it. In the calendar, "not shared" is written out, so that nobody takes a missing
entry for a deleted one.

Under **Settings → Wishes** you can tell Lunara what is good for you, or write down
your own wishes. They come before all other tips.

The apps cannot end a connection yet. Pausing has the same effect for what the other
person sees, but it keeps the place taken: nobody else can be invited as long as the
other account exists. How an account is deleted is described in
[PRIVACY.md](../PRIVACY.md#export-and-deletion).

<br clear="right">

## 5. Reading the calendar and the estimate

<img src="screenshots/android-calendar.png" width="280" align="right" alt="Calendar with a recorded period, the legend and the entry of the chosen day">

Recorded days are filled, estimated days are hatched. If a period has no last day yet,
Lunara assumes five days and draws the assumed ones lighter
([details](PERIOD-ENDS.md)). The legend below the calendar explains every pattern that
appears in the month.

The estimate is a range, never a single day. It needs two recorded periods or your usual
cycle length from **Settings → Cycle and estimate**. Below the dates Lunara says what
they are based on, for example "Based on 6 cycles of 27 to 29 days". The more the cycles
differ, the wider the range. If it would exceed four weeks, Lunara shows none and says
why. The calculation is described in [ALGORITHM.md](../ALGORITHM.md).

Under **Special phase** you can select a pregnancy, hormonal contraception and similar
situations. Earlier cycles say nothing about them, so Lunara stops estimating until you
change it back.

The fertile window is switched off at first. It is a rough estimate from the calendar.
It does not show ovulation and does not work as contraception.

<br clear="right">

## 6. Backup and moving to another device

### With a server

Your entries are on the server. Install the app on the new device and sign in. The
operator backs up the server, see
[INSTALL.md](INSTALL.md#6-updates-backup-and-restore).

### Without a server

Open **Settings → Data**, enter a passphrase twice and choose **Save backup**. Android
asks where the file should go, for example to a USB stick or into the folder of a cloud
app you trust. The file is encrypted. It contains periods, daily entries and settings.

Lunara does not store the passphrase and nobody can reset it. Write it down and keep it
apart from the file.

On the new device install Lunara, choose **Only on this device**, open the same page and
choose **Restore backup**. It replaces everything on that device. Backups from the
Android app also open in the web app and the other way round.

### From one phone to a server

Export your periods as described below. Then choose **Delete everything on this device**
at the bottom of the same page, sign in to the server and import the file. Save a backup
first: daily entries are not part of the export.

## 7. Import and export

Under **Settings → Data** you can save your periods as CSV or JSON and import them from a
file, for example from another app. Lunara shows first what it would add. If an entry
overlaps with an existing one or a date is unclear, it imports nothing until the file is
corrected. Entries that already exist are skipped.

An exported file is not encrypted. It contains what you recorded, without estimates and
daily entries. A last day that you never entered stays empty.

For the import a file needs one line per period with the first day and, if known, the
last day:

```csv
startDate,endDate
2026-01-04,2026-01-08
2026-02-02,
```

The same as JSON:

```json
{
  "format": "lunara-periods",
  "formatVersion": 1,
  "periods": [
    { "startDate": "2026-01-04", "endDate": "2026-01-08" },
    { "startDate": "2026-02-02", "endDate": null }
  ]
}
```

- CSV may be separated by comma, semicolon or tab. Common German and English column names
  are recognized.
- JSON may also be a plain list or an object with `periods` or `data.periods`.
- Dates are read as `2026-01-04`, `2026/01/04` or `04.01.2026`. With slashes and the
  year at the end, such as `01/04/2026`, a date is only accepted if day and month cannot
  be mixed up.
- The limit is 2 MiB and 5,000 periods.

## 8. Questions

### How do I update the Android app?

Install the new APK over the old one. Do not delete the app first, that would delete the
entries on the phone. An app you built yourself cannot replace the official one, because
its signature differs.

### Why does the second person see nothing?

First look at the line at the top, it says whether there is a connection. Then compare
the switches under **Settings → Partner**. If a switch is on and the part is still empty,
there is no entry or no estimate for it. Creating a new account or reinstalling the app
does not help.

### Why do I have to sign in again?

Without use, a sign-in ends after 30 days. It also ends if the password was changed on
another device or the identity provider withdrew the access. Sign in with the same
account. Unsent entries stay on the device until then.

### Nothing happens after signing in with Authentik on Android

Android has to hand the result to the app. That works if the redirect address is
registered exactly as described in [AUTHENTIK.md](AUTHENTIK.md) and Android could check
it, which needs an internet connection during the installation.
