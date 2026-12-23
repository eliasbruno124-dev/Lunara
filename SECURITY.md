# Security

[PRIVACY.md](PRIVACY.md) describes which data exists, where it is kept and when
it is deleted. This document describes how it is protected and where that
protection ends.

## Reporting a vulnerability

Use **Security → Report a vulnerability** on GitHub (private vulnerability
reporting). Describe the steps with made-up data. Configurations, health data,
tokens, keystores and working exploits do not belong in public issues.

## Threat model

Entries, notes, accounts and the connection between two people are protected
against:

- other people who use the same server;
- a partner, for everything that is not shared;
- stolen or reused refresh tokens;
- lost responses and repeated requests while devices synchronize;
- disclosure through logs, source code or ordinary backups;
- loss of a locked Android phone, as far as the Android Keystore and SQLCipher
  protect it.

Whoever runs the server is trusted. Root on the host, the PostgreSQL
administrator and the API process can read everything. Lunara cannot help against
a compromised host, an unlocked and compromised device, a malicious keyboard, or
against somebody who copies what they were allowed to see.

## The server

- PostgreSQL is reachable only in the internal Docker network.
- The API runs as user 10001 with a read-only file system, without Linux
  capabilities and with `no-new-privileges`.
- Responses carry a strict content security policy. Other origins get access only
  if `CORS_ORIGINS` names them. Input is validated, unknown fields are rejected,
  and a request may have at most 1 MiB.
- One address can send 120 requests per minute, 5 of them to sign in or to join, 3
  to set up a server or register, and 10 to renew a session.
- Role and ownership are checked on every request. A role chosen in an app has no
  effect.
- The view of a partner is computed from the current sharing settings on every
  request. A note that is not shared is not even decrypted.
- Changes to the periods of one person run one after another. A PostgreSQL
  exclusion constraint also rules out overlapping periods if two devices write at
  the same moment.
- A synchronized change, its receipt and the new forecast are written in one
  transaction.

### Encrypted fields

Notes and check-ins are encrypted with AES-256-GCM. The key, `APP_MASTER_KEY`,
consists of 32 random bytes in Base64. Check-ins and the receipts of session
renewals use keys that are derived from it for one purpose each, so the code that
reads notes cannot open them. The server recognizes a repeated change by a
fingerprint, which needs such a key as well. Without it, nobody can use a copy of the
database to check a guess about a note.

Keep the master key apart from the database backups. Without it nobody can read
the notes in a backup. It does not protect dates, ratings, symptoms, wishes or
roles, which are not encrypted.

## Accounts and sessions

A password has 8 to 128 characters and needs no particular kinds of characters. It
is stored as an Argon2id hash with 64 MiB of memory and three passes. A wrong
password and an unknown username take the same time and give the same answer.

Access tokens are signed and valid for 15 minutes. Refresh tokens are random, and
the database holds only a hash that also depends on a secret of the server. Every
renewal replaces the token. If a replaced token is used once more, the server ends
the session of that device.

A lost response is the exception. The device repeats its renewal with the same
request ID and gets the same replacement again, for up to 30 days. The server keeps
it encrypted and bound to the request, the session and the account. A late repetition
cannot end a newer session, and it does not work once the session has been revoked.
For the next 30 days the server still recognizes the repetition, so that it refuses
the request without taking it for a stolen token. Then the record is deleted.

Each device has its own session. Changing the password ends all others, and the
operator can end every session of an account with `scripts/lunara-admin.sh`. If a
phone signs out without a connection, its data is deleted, but the server does not
learn about it. The session then stays valid until it expires or is ended in one of
these ways.

The setup code only shows that somebody controls a new server. After the first
account it has no effect, even if all accounts are deleted later. Remove it from
the configuration then.

### Invitations

An invitation works once, can be withdrawn, and is stored as a hash. Whoever has
the link or the QR code can use it, so send it to nobody but the person it is
meant for. Invitations created in the apps do not expire. The code is in the
fragment of the link, which a browser does not send to the server.

An existing account can accept an invitation as long as it has no entries and no
settings of its own. Otherwise the server refuses, because it does not merge two
histories. Afterwards the apps delete the copy of the former connection.

## Ways to run it

### Directly behind a reverse proxy

The proxy, for example Traefik, terminates TLS and forwards to Lunara. The API
documentation is off by default. If you switch it on, it needs a password of its
own with at least 16 characters.

### Behind Authentik

The Authentik proxy protects every path except these three:

- `/api/v1/meta`: name, version and ways to sign in;
- `/.well-known/assetlinks.json`: the association with the Android app;
- `/invite`: a static page that keeps the invitation code from the fragment before
  Authentik takes over.

After linking an account, a request carries two tokens:

```text
Authorization: Bearer <Authentik access token>
X-Lunara-Authorization: Bearer <Lunara access token>
```

The Authentik token opens the proxy and is sent only to the origin of the server.
All permissions depend on the Lunara token. Renewing a session that was started
through Authentik also requires a fresh Authentik token of the same identity.

Both apps use the authorization code flow with PKCE (S256) in the system browser.
There is no client secret in the APK or the web app and no sign-in inside a
WebView. The server checks issuer, audience, authorized party, subject, age and
signature of a token against the configured JWKS address and an explicit list of
asymmetric algorithms.

Lunara links no account because of an email address or a name. Linking requires a
signed-in session and the Lunara password, or an administrator who enters the
exact user ID, issuer and subject.

`scripts/configure-authentik-oidc.sh` creates a public client with exact redirect
addresses, explicit consent, `openid offline_access`, access tokens for 15 minutes
and refresh tokens for 365 days, limited to one group of users. It refuses
configurations it does not know, supports the Authentik version named in
[DEPLOYMENT.md](DEPLOYMENT.md), and dumps the Authentik database before it changes
anything.

### The Android callback

The production app returns from the browser through an HTTPS address that is fixed
when it is built. Android hands this address to Lunara only if
`/.well-known/assetlinks.json` on that host contains the fingerprint of the
certificate that signed the installed app. With Google Play this is the Play
signing key; the upload key does not work here. With a wrong fingerprint nobody can
sign in through the browser, and no other app receives the code.

Custom URL schemes exist only in the `local` build for development, with a client
of its own. PKCE protects an intercepted code, but it does not prove which app
started the sign-in, so the production client must not accept such an address. A
distribution of your own sets `LUNARA_APP_LINK_HOST` to a host you control.

Fingerprints are public. Keystores, aliases and passwords stay on the machine that
signs and reach Gradle only through `LUNARA_UPLOAD_*`.

## The Android app

Entries, waiting changes and copies of the server's answers are in a Room database
encrypted with SQLCipher. Its key, the tokens and the cookies are wrapped with an
AES key in the Android Keystore that cannot be exported. Cloud backup and device
transfer are off for all of the app's files, because without that key a copy would
be useless anyway.

Signing out deletes all of this and gives the empty database a new key. Before
that, the app says whether changes are still waiting. It does the same if you erase
the app's data or connect to another server.

If the server no longer accepts the session, nothing is deleted. The app asks for
the password and continues only with the same server, account and role. Do not
uninstall the app or clear its data to get around this, because the waiting changes
exist only there.

Screenshots and the preview in the list of recent apps are blocked by default. A
reminder does not name its reason until you allow it. Every field asks the keyboard
not to learn from what is typed. Whether a keyboard complies is up to its maker.

### Backup files

A `.lunarabackup` file is encrypted with AES-256-GCM. The key is derived from the
passphrase with PBKDF2-HMAC-SHA256, 310,000 rounds and a random salt. The
passphrase has 12 to 128 characters and is not stored.

Before anything is written, the app checks the size (at most 16 MiB), the
structure, IDs, dates, ranges and overlaps. Entries are replaced in one database
transaction. The settings follow separately, and a journal completes them at the
next start if the app was stopped in between.

## The web app

Without an account, the browser stores one container encrypted with AES-256-GCM.
Its key comes from the passphrase through PBKDF2-HMAC-SHA256 with 600,000 rounds
and exists only in memory. The container locks when the page is hidden or closed
and after 15 minutes without input. While somebody chooses a file, it stays open
for up to five minutes, because the file picker of a phone hides the page. Without
the passphrase nobody can recover it.

With a server, IndexedDB holds a copy of the entries in plain form. It is protected
by the browser profile and the lock of the device, nothing more. The tokens are
wrapped with a Web Crypto key that scripts cannot export. For a device that several
people use, the Android app is the better choice.

If a session ends, the copy is deleted. Changes that never reached the server stay
for the same account and are deleted when another one signs in. All tabs share this
copy, so every transaction makes sure that the account is still the same one. Queued
changes of one account are never sent with the session of another.

The browser's spell check is off in every field, because Chrome and Edge have one
that sends the text to Google or Microsoft.

The service worker handles neither `/api` nor `/health`, `/ready` or `/api-docs`.
Requests to the API go to the same origin, are not cached and follow no redirects.

## Logs and backups

The server does not log requests. Passwords, tokens, notes and other entries appear
neither in its log nor in the security log.

`scripts/backup.sh` writes a dump of the database without the secrets. The dump
contains health data and is not encrypted, so store it encrypted, with file
permissions `0600`, and keep `APP_MASTER_KEY` somewhere else. `scripts/restore.sh`
replaces the database and asks for an explicit switch. Practice restoring on a
separate instance.

## If a device is lost

1. Change the Lunara password in the settings of another device. This ends the
   session of the lost one.
2. Without a Lunara password, ask the operator to end all sessions with
   `scripts/lunara-admin.sh`.
3. With Authentik, end the session there as well and check password and second
   factor.
4. Withdraw open invitations.
5. Erase the phone remotely with the means of the operating system.

A phone that was used without an account has no session on a server. Its entries can
only be restored from a backup file.

## Known limits

- The Android app has no lock of its own. Whoever can unlock the phone can open
  Lunara.
- The copy in the browser is not encrypted if the web app is used with a server.
- The ciphertext of a note is not bound to its account and entry. Somebody with
  write access to the database could swap two notes unnoticed.
- Rate limits are kept in the memory of the API process. Several instances would
  need a shared store.
