<div align="center">

<img src="apps/web/public/icons/lunara-192.png" width="88" alt="">

# Lunara

A period tracker for Android and the browser.<br>
The data stays on your phone or on your own server.

[![Latest release](https://img.shields.io/github/v/release/eliasbruno124-dev/Lunara?label=release)](https://github.com/eliasbruno124-dev/Lunara/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/overview-dark.png">
  <img src="docs/screenshots/overview-light.png" width="820" alt="Four screens of Lunara: today with the estimated start of the next period, the calendar, the history of cycle lengths and the view of a partner with a tip for the day">
</picture>

</div>

You record when a period starts and ends. Lunara estimates from that when the next one
will start, and shows a range of days together with what it is based on. If you like, a
second person can follow along. You decide with one switch per item what they see.

Lunara is not a medical device and not a contraceptive.

## With or without a server

The Android app works by itself: no account, no server, no internet. Everything is stored
encrypted on the phone.

With a small server of your own, the same entries are available on several devices and in
the browser, also on an iPhone, and you can invite a second person. One app does both, and
you can move to a server later.

| | On one phone | With your own server |
| --- | --- | --- |
| You need | the Android app | a computer with Docker and a domain |
| Your data | on the phone | on your server, with a copy on your devices |
| Second person | no | yes, with their own account |
| Start | [download the app](https://github.com/eliasbruno124-dev/Lunara/releases/latest), choose **Only on this device** | [three steps](#installing-the-server) |

## What it does

- Recording the start takes one tap. Other days and the last day can be added or
  corrected at any time. The Android app also has a daily entry for bleeding, pain, mood,
  energy, sleep, symptoms and a note.
- The estimate says what it knows: "Based on 6 cycles of 27 to 29 days". If the cycles
  differ too much for a useful range, Lunara says so instead of guessing.
  [How it is calculated](ALGORITHM.md)
- Sharing starts with the estimate only. Period days, phase, fertile window and each
  part of the daily entry have their own switch, and one switch pauses everything.
- Tips for the second person are concrete suggestions for the day, 99 in German and
  English. Your own wishes come first. 62 tips name the source they rest on.
  [What a tip has to meet](docs/TIP_QUALITY.md)
- Offline, both apps keep working and send new entries later.
- Leaving is easy: periods are exported as CSV or JSON.

## Installing the server

You need a computer with [Docker](https://docs.docker.com/engine/install/) and a domain
that points to it. Lunara creates its passwords, keys and the HTTPS certificate itself.

1. Download the installation file into an empty folder:

   ```bash
   mkdir lunara && cd lunara
   curl -fsSLO https://raw.githubusercontent.com/eliasbruno124-dev/Lunara/main/examples/docker-compose.yml
   ```

2. Enter your domain and start:

   ```bash
   echo "LUNARA_DOMAIN=lunara.example.com" > .env
   docker compose up -d
   ```

3. Read the setup code from the log, open your domain in the browser and create the first
   account with it:

   ```bash
   docker compose logs lunara
   ```

The [installation guide](docs/INSTALL.md) covers each step in detail, also for Portainer,
for an existing reverse proxy and for updates and backups. People who already use
Authentik can [sign in with it](docs/AUTHENTIK.md).

## Getting the apps

- Android: `lunara-release.apk` from the
  [latest release](https://github.com/eliasbruno124-dev/Lunara/releases/latest), or from
  your own server under **Settings → About Lunara**.
- iPhone: open your Lunara address in Safari, then **Share → Add to Home Screen**.
- Computer: open the address in the browser. It can also be installed from there.

German and English are included.

## Privacy

Lunara has no operator who receives data. There are no ads, no analytics and no Google
services. The database on the phone is encrypted. On the server, notes and messages are
encrypted as well, the rest of the database is readable for whoever runs the server. Which
data is stored where and for how long is written down in [PRIVACY.md](PRIVACY.md), the
technical protection in [SECURITY.md](SECURITY.md).

## Questions

<details><summary><b>Do I need a domain?</b></summary>

Only for the server, because the apps insist on HTTPS. A free name from a dynamic DNS
service is enough. On a single Android phone you need neither.
</details>

<details><summary><b>Does it run on a Raspberry Pi?</b></summary>

Yes, on a 64-bit system, for example on a Raspberry Pi 4 or 5. The image is built for amd64
and arm64.
</details>

<details><summary><b>How do I update?</b></summary>

Make a [backup](docs/INSTALL.md#6-updates-backup-and-restore), then run
`docker compose pull && docker compose up -d` in the folder of the installation. On
Android, install the new APK over the old one without deleting the app.
</details>

<details><summary><b>I forgot my password.</b></summary>

Lunara knows no e-mail address of yours, so it cannot send a link. Keep the password in a
password manager. On a phone that is still signed in, the entries can at least be exported
under **Settings → Data**.
</details>

## Documentation

- [Installing the server](docs/INSTALL.md)
- [Using Lunara](docs/SETUP.md): inviting, sharing, backups, a new phone
- [Signing in with Authentik](docs/AUTHENTIK.md)
- [Running it from source](DEPLOYMENT.md), with Traefik or access control in front
- [Changelog](CHANGELOG.md)
- For development: [code guide](docs/CODE_GUIDE.md), [design](docs/DESIGN.md),
  [testing](TESTING.md)

Bugs and ideas belong in the [issues](https://github.com/eliasbruno124-dev/Lunara/issues).
Please report security problems privately, see [SECURITY.md](SECURITY.md).

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.

## Support the Developer

This app is free and open-source, maintained with a lot of love in my spare time. If it brings value to you and your partner, a small donation would mean the world to me.

<p align="center">
  <a href="https://paypal.me/eliasbruno123">
    <img src="https://img.shields.io/badge/Donate%20with-PayPal-0070BA?style=for-the-badge&logo=paypal&logoColor=white" alt="Donate with PayPal">
  </a>
</p>
