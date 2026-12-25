<div align="center">

<img src="apps/web/public/icons/lunara-192.png" width="88" alt="Lunara logo">

# Lunara

A quiet, private place to keep track of your cycle.<br>
At your own pace, on your own or with someone you trust.

[Download for Android](https://github.com/eliasbruno124-dev/Lunara/releases/latest) · [Install your own server](docs/INSTALL.md) · [Learn how it works](docs/SETUP.md)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/warm-dark-today-recorded.png">
  <img src="docs/screenshots/warm-light-today-recorded.png" width="198" alt="Today showing the cycle and the estimated next period">
</picture>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/warm-dark-calendar.png">
  <img src="docs/screenshots/warm-light-calendar.png" width="198" alt="Calendar with recorded and estimated days">
</picture>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/warm-dark-history.png">
  <img src="docs/screenshots/warm-light-history.png" width="198" alt="History of cycle lengths">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/warm-dark-partner-tip.png">
  <img src="docs/screenshots/warm-light-partner-tip.png" width="198" alt="Partner view with a shared estimate and a sourced tip">
</picture>

<sub>Actual browser screens with invented sample entries, in light and dark mode.</sub>

</div>

## Your cycle, at your pace

Lunara helps you record your period and see patterns over time. There is no need to have a perfect cycle or a perfect record.

- **Keep track:** Record period dates, see your history and get an estimated range for your next period. The Android app also offers a daily log for symptoms, mood, sleep and notes.
- **Share on your terms:** Invite a trusted person if you want to. Choose which information they can see and pause sharing whenever you need to.
- **Practical support:** Optional partner tips in German and English, with sources for factual claims. Personal wishes come first.
- **Stay in control:** Use Android offline, without an account. Or host Lunara yourself to sync across devices and use the browser app.

Lunara is not a medical device or a method of contraception. It estimates dates, not ovulation.

## Getting started

| Just for yourself | Across devices or with a partner |
| --- | --- |
| [Download the Android app](https://github.com/eliasbruno124-dev/Lunara/releases/latest), then choose **Only on this device**. No account or internet required. | [Set up a Lunara server](docs/INSTALL.md) with Docker and a domain. Use the Android app or open your server in a browser, including Safari on iPhone. |

The browser also offers an account-free encrypted vault if you already have access to a Lunara web installation.

## Privacy matters

No central Lunara service, ads or analytics. The Android database and account-free browser vault are encrypted. With a server, its operator can access stored data and the connected browser keeps an unencrypted local copy. Pick a server and device you trust.

Sharing can be paused, but cannot undo information someone has already seen. A connection between accounts cannot currently be removed independently of account deletion. Period dates can be exported from the apps; full account export and deletion are available through the server API.

[Privacy](PRIVACY.md) · [Security](SECURITY.md) · [How estimates work](ALGORITHM.md) · [Tip sources](docs/TIP_QUALITY.md)

## More information

- [Install, update and back up your server](docs/INSTALL.md)
- [Use Lunara, share and move to a new device](docs/SETUP.md)
- [Sign in with Authentik](docs/AUTHENTIK.md) · [Advanced deployment](DEPLOYMENT.md)
- [What's new](CHANGELOG.md) · [Code guide](docs/CODE_GUIDE.md) · [Design](docs/DESIGN.md) · [Testing](TESTING.md)

Have an idea or found a bug? [Open an issue](https://github.com/eliasbruno124-dev/Lunara/issues). For security issues, please follow [SECURITY.md](SECURITY.md).

Released under the [MIT license](LICENSE).

## Support the Developer

This app is free and open-source, maintained with a lot of love in my spare time. If it brings value to you and your partner, a small donation would mean the world to me.

<p align="center">
  <a href="https://paypal.me/eliasbruno123">
    <img src="https://img.shields.io/badge/Donate%20with-PayPal-0070BA?style=for-the-badge&logo=paypal&logoColor=white" alt="Donate with PayPal">
  </a>
</p>
