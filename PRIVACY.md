# Privacy

Lunara has no advertising, no telemetry and no usage analytics. The apps contain
no marketing SDK and need neither Firebase nor Google Play Services. There is no
central Lunara server: entries stay on your device or go to a server that you, or
somebody you know, runs.

This document describes what the software does. A reverse proxy, Authentik, a DNS
or CDN provider, the app store, the operating system and the place where you keep
a backup file follow their own rules. Whoever runs a Lunara server should
describe those for the people who use it.

## Where entries are kept

| You use | Entries are kept | What leaves the device |
| --- | --- | --- |
| Android without an account | in an encrypted database on the phone | Nothing. A backup file goes where you save it |
| Android with a server | on the server, with an encrypted copy on the phone | Requests to your server over HTTPS |
| The web app without an account | in the browser, encrypted with your passphrase | Nothing |
| The web app with a server | on the server, with a copy in the browser | Requests to your server over HTTPS, and to its Authentik sign-in page if it has one |

Some tips name their source, and the settings link to the source code and to a
donation page. These pages open in your browser once you tap them. Lunara loads
nothing from them before that.

## Without an account

### On Android

Periods, daily logs and settings are in a database encrypted with SQLCipher. The
Android Keystore protects its key, and the key cannot leave the phone. Cloud
backup and device transfer are switched off for Lunara, so Android copies nothing
to a Google account.

To move to another phone, save a backup in the settings. It is a file named
`lunara-<date>.lunarabackup`, encrypted with a passphrase you choose. Android's
file picker offers every storage location on the phone, for example a folder, a
USB stick, Nextcloud or Google Drive. Lunara gets access to the file you pick and
to nothing else there. The provider cannot read the contents, but handles the
file under its own terms.

The passphrase is not stored anywhere. Without it nobody can open the file.
Restoring a backup replaces what is on the phone, and finishes at the next start
if the app is stopped halfway. Check periods, daily logs and settings on the new
phone before you erase the old one.

### In the browser

The browser keeps one encrypted container with everything in it. Its key is
derived from your passphrase, and neither of them is stored. The container locks
when you switch to another tab, when the page is reloaded and after 15 minutes
without input. Only while you choose a file it stays open, for five minutes at
most. If you delete the browser's site data, the container is gone.
Backup files work here as well and can be exchanged with the Android app.

## With a server

### What the server stores

- Account: username, display name, language, role, a hash of the password, and
  the devices that are signed in, with their model name and the time they were
  last used.
- Connection: who is connected to whom, what is shared, and invitation codes as a
  hash.
- Cycle: start and end of each period, the daily log (flow, pain, mood, energy,
  sleep, symptoms and a note), and cycle settings such as a pregnancy or
  hormonal contraception. Both apps also send the time zone of the device,
  because the server has to know what day it is there.
- Calculated from these: the forecast, its statistics and, if switched on, the
  estimated fertile window.
- Between two people: wishes and preferences for tips, ratings of tips, and the
  questions and answers of check-ins.
- Synchronization: which entry was changed or deleted and when, but not what was
  changed. A device that was offline for months still learns from this that an
  entry is gone.
- Security log: sign-ins, failed sign-ins, new devices, revoked sessions and
  invitations, password changes, linked identity providers, changes to sharing,
  exports and deleted accounts. It contains no entries and no IP addresses, and
  a failed sign-in is recorded without the username.

The API also has fields for body temperature and ovulation tests. The apps do not
ask for either.

### What is encrypted

Notes and check-ins are encrypted with the server's master key before they are
written. Everything else is readable in the PostgreSQL database, including dates,
ratings, symptoms and wishes. Whoever administers the server can read it, and can
also get hold of the master key. Use a server that is run by somebody you trust
with this.

The server writes no request log. Its log contains start-up messages, the number
of records removed by the clean-up below, and unexpected errors. IP addresses
stay in memory to limit the number of requests. A proxy in front of the server
can keep its own log.

### How long it is kept

At start-up and every six hours the server deletes what is no longer needed:

| Record | Deleted |
| --- | --- |
| A period you deleted | after 30 days. Until then a phone that was offline can still learn about it |
| A daily log you deleted | its contents at once, the empty record after 30 days |
| A check-in | 12 hours after the question, or 24 hours after the answer |
| Receipt of a synchronized change | after 30 days. It holds the ID and type of the entry and whether it was deleted |
| Which entry was changed, and when | together with the account |
| Receipt of a renewed session | after 60 days at the latest |
| A device that was signed out | after 30 days |
| A device that is still signed in | after 30 days without use. With an identity provider it stays until it is signed out |
| Security log | together with the account. Failed sign-ins belong to no account and are deleted after 90 days |

The operator can change the 30 days for devices with `REFRESH_TOKEN_TTL_DAYS`.

Before version 1.7.0 the receipts contained the whole entry, including the text
of a note. The update removes this from the database. Database backups from
before the update still contain it until the operator deletes them.

In general, whatever you delete remains in the operator's backups for as long as
those are kept.

## Signing in with Authentik

Authentik is optional. After you link your account, Lunara stores the address of
the identity provider, your identifier there, and when you linked and last used
it. Name, email address and password are not taken over, and Lunara does not link
accounts because names or addresses match. The provider's access token is checked
and not stored on the server. Authentik keeps its own log of sign-ins, IP
addresses and security events.

Three addresses work without signing in. `/api/v1/meta` returns the product name,
the version and the ways to sign in, `/.well-known/assetlinks.json` the app's ID
and public certificate fingerprint, and `/invite` is a static page that opens an
invitation. None of them contains account data.

## What a partner sees

Once somebody is connected, the partner sees when the next period is expected to
start, gets tips and can ask a check-in question. Recorded periods, the cycle
phase, flow, pain, mood, energy, sleep, symptoms, notes and the fertile window are
off until you switch each of them on.

The server applies these switches to every request:

- If you switch something off or pause sharing, it is missing from the next
  response, and the partner's device deletes its copy with that response. What
  somebody has already read or photographed cannot be taken back.
- While sharing is paused, nobody can ask or answer a question, and questions
  that are still open are hidden on both sides.
- The daily log is shared for the current day only.
- If there is no forecast, the partner learns only that. The reason, for example
  a pregnancy, is not passed on.
- Tips take a symptom into account only if you share symptoms and also allow tips
  based on them.
- The fertile window has to be switched on for yourself before it can be shared.
  It is a rough estimate, does not confirm ovulation and is not contraception.

## Copies on your devices

### The Android app

The copy is in the same kind of encrypted database as without an account. Signing
out, erasing the app's data or changing the server deletes entries, waiting
changes, settings, cookies, tokens and notifications, and replaces the encryption
key. Changes that have not reached the server are lost with it. The app tells you
beforehand if there are any.

Screenshots and the preview in the list of recent apps are blocked until you
allow them in the settings.

### The web app

With a server, the copy in the browser is not encrypted. The sign-in tokens are,
with a key that the browser does not hand out. Use the web app in a browser
profile that nobody else can open, and sign out on a shared computer.

Signing out deletes the copy and all waiting changes. If the server ends the
session, the copy is deleted too, and only changes that never arrived stay. They
are sent once the same account signs in again, and deleted if somebody else does.

The service worker stores the program files of the app and no response of the
server. A web page can neither block screenshots nor, in this app, send
notifications.

## Reminders

Reminders are off until you switch them on, and Android creates them on the phone.
They can announce the expected period, the fertile window, the daily log and, for
a partner, the tip of the day. You set the time, quiet hours and the largest
number per day. The notification says nothing about the cycle unless you allow it.

A partner's phone asks the server before it shows a reminder. Without an answer
there is no reminder, so nothing appears that is no longer shared. Android can
deliver reminders late to save power.

## Export and deletion

Both apps save the periods as a CSV or JSON file and read such files. These files
are not encrypted. Without an account, a complete encrypted backup is available as
well.

The server's API also exports the periods, the daily logs, the cycle settings, the
sharing choices and the preferences for tips of the person who tracks, as JSON or as
an encrypted file. Wishes, own symptoms, ratings of tips, questions, devices and the
security log are not part of it, and there is no export for a partner.

It deletes an account after the password, or a fresh sign-in with the identity
provider, has been checked. All entries and settings are deleted with the account.
What remains is one line in the security log saying that an account was deleted,
without naming it. While a partner is connected, the account that tracks the cycle can
only be deleted after the partner's account. The apps have no button for these two
functions yet.

## Responsibilities

- Whoever publishes the app is responsible for the package, the libraries in it,
  the details in the app store and the updates.
- Whoever runs a server is responsible for its location, domain and TLS, the logs
  of Authentik and the proxy, backups and how long they are kept, and for who has
  access to it.
- The person who tracks the cycle decides what is shared.

This is a technical description. An app in a store, or a server for other people,
also needs a privacy policy by its publisher or operator. Google Play requires a
public page for it and one that explains how to delete an account.
