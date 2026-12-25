# Running Lunara from source

Most installations do not need this page. [docs/INSTALL.md](docs/INSTALL.md) sets up a
server with one Compose file and the published image, creates every key by itself and
also covers an existing reverse proxy and Authentik.

This page is for operators who build the image themselves, keep the keys in an
environment file, run Traefik through the supplied wrapper or put access control in
front of Lunara. The commands were written for Debian 12 with Docker Engine, the Compose
plugin and Traefik 3.

## 1. What the stack looks like

| `GATEWAY_MODE` | Way to the server | Sign-in |
| --- | --- | --- |
| `direct` | Traefik → Lunara | Lunara password, optionally an OIDC provider |
| `authentik` | Reverse proxy → Authentik proxy → Lunara | OIDC, optionally also the Lunara password |

`docker-compose.yml` starts three services. `postgres` holds the data and is only
reachable on the internal network. `migrate` brings the database up to date and stops.
`api` serves the API, the web app and the APK. None of them publishes a port: HTTPS ends
at your reverse proxy, which reaches `api` through an external Docker network.

You need a domain with a valid certificate, the reverse proxy with its network, a place
for backups and the signed APK that belongs to the source revision you build.

If Portainer or another tool manages your stacks, let it do the starting and updating
described below. Two owners of the same stack overwrite each other's configuration.

## 2. Source code and Android app

```bash
git clone https://github.com/eliasbruno124-dev/Lunara.git
cd Lunara
git checkout v1.7.1
```

The image contains the APK, so the build needs `artifacts/lunara-release.apk`. A release
tag brings it along. Otherwise download the APK and `SHA256SUMS` from the same
[release](https://github.com/eliasbruno124-dev/Lunara/releases) into `artifacts/`. Check
it before you build:

```bash
(cd artifacts && sha256sum --check --ignore-missing SHA256SUMS)
```

Do not hand out a debug or unsigned APK. If you build the app yourself, sign it with
your own key, keep the key outside the source directory and read
[the section about the callback host](#the-android-app-returns-to-a-fixed-host) first.

## 3. Configuration and keys

For a new installation:

```bash
./scripts/generate-secrets.sh "$(pwd)/.env"
```

The script copies [.env.example](.env.example), fills in random values for
`POSTGRES_PASSWORD`, `APP_MASTER_KEY`, `AUTH_SIGNING_KEY`, `REFRESH_TOKEN_PEPPER` and
`BOOTSTRAP_TOKEN` and makes the file readable for its owner only. It refuses to touch an
existing file. Then set the public values:

```dotenv
PUBLIC_BASE_URL=https://lunara.example.com
PUBLIC_HOST=lunara.example.com
GATEWAY_MODE=direct
PROXY_NETWORK=proxy
TRAEFIK_ENTRYPOINT=websecure
TRAEFIK_CERT_RESOLVER=letsencrypt
```

The network, the entry point and the certificate resolver are names from your Traefik
configuration. The network has to exist, the stack does not create it:

```bash
docker network inspect proxy >/dev/null
```

`APP_MASTER_KEY` encrypts the notes in the database. It consists of exactly 32 random
bytes in Base64. Store a copy away from the server, because a backup of the database
cannot be read without it. The `.env` file stays out of Git, tickets and chats.

The one-file installation handles the same values differently: its entry point
([infra/docker/entrypoint.sh](infra/docker/entrypoint.sh)) creates them once in the
volume `lunara_secrets` and reads them from there. A variable that you set yourself wins,
even if it is empty.

## 4. Starting behind Traefik

[scripts/compose.sh](scripts/compose.sh) reads `GATEWAY_MODE` from `.env`. In direct mode
it adds [docker-compose.direct.yml](infra/docker/docker-compose.direct.yml) with the
labels for Traefik.

```bash
./scripts/compose.sh config --quiet
./scripts/compose.sh build api
./scripts/compose.sh up -d
./scripts/compose.sh ps --all
./scripts/compose.sh logs --tail=100 migrate api
```

`config --quiet` checks the configuration without printing the keys. Afterwards `migrate`
has exited with code 0, and `postgres` and `api` are healthy. This is the outside view:

```bash
curl --fail --silent --show-error https://lunara.example.com/api/v1/meta
```

The answer names the version, the supported ways to sign in and whether the server still
waits for its first account (`setupRequired`). It is public and contains nothing about
the people who use the server.

If you prefer a file over labels, use
[dynamic-direct.example.yml](infra/traefik/dynamic-direct.example.yml). Do not configure
the same host in both places.

## 5. First account

As long as `setupRequired` is `true`, both the web app and the Android app offer the form
**Create the first account**. The setup code is the value of `BOOTSTRAP_TOKEN` in your
`.env`. The account belongs to the person who records their cycle; they invite the second
person later, see [docs/SETUP.md](docs/SETUP.md#3-inviting-a-second-person).

The setup works once. Deleting all accounts does not open it again. Afterwards remove the
code and recreate the container:

```bash
./scripts/remove-bootstrap-token.sh
./scripts/compose.sh up -d api
```

The script keeps a copy of the old `.env` next to it. Delete the copy once the server
runs.

`REGISTRATION_ENABLED=true` lets more people create their own cycle profile on the same
server. Two people who share one cycle do not need it.

## 6. Signing in with Authentik or another provider

The one-file installation only needs the two variables from
[docs/AUTHENTIK.md](docs/AUTHENTIK.md). This stack passes the individual values, for an
Authentik application with the slug `lunara` these:

```dotenv
OIDC_ENABLED=true
OIDC_PROVIDER_NAME=Authentik
OIDC_ISSUER=https://auth.example.com/application/o/lunara/
OIDC_JWKS_URL=https://auth.example.com/application/o/lunara/jwks/
OIDC_CLIENT_ID=<client ID>
OIDC_AUDIENCE=<client ID>
```

Register these two redirect addresses exactly:

- `https://lunara.example.com/auth/callback` for the browser
- `https://<callback host of the app>/auth/android-callback` for the Android app

Lunara is a public client: authorization code with PKCE and no client secret. It is
tested with Authentik. Another OpenID Connect provider works if it

- issues access tokens as JWTs with an asymmetric signature, `RS256` unless
  `OIDC_ALLOWED_ALGORITHMS` names another one,
- writes the value of `OIDC_AUDIENCE` into `aud`, which some products only do after you
  add a mapping for it,
- keeps access tokens valid for no longer than an hour (`OIDC_MAX_TOKEN_AGE_SECONDS`),
- issues refresh tokens for the scopes in `OIDC_SCOPES`.

### The Android app returns to a fixed host

After signing in at the provider, Android has to hand the result to the Lunara app. That
only works through an address that Android has verified, and this address is compiled into
the app. In the official APK it is `https://lunara.3li361.de/auth/android-callback`, no
matter where your server runs. Android opens the app for it and sends nothing to that
host.

If you distribute your own build, you need your own host:

1. Set `LUNARA_APP_LINK_HOST` when you build the app
   ([build.gradle.kts](apps/android/app/build.gradle.kts)).
2. Publish `https://<host>/.well-known/assetlinks.json` with the package name and the
   SHA-256 fingerprint of your signing certificate. A Lunara server does that for its own
   address if `ANDROID_APP_LINK_ENABLED=true` and `ANDROID_APP_LINK_CERT_SHA256` are set.
   With Play App Signing the fingerprint is that of Google's certificate.
3. Register the redirect address with your host at the provider.

Custom schemes instead of HTTPS are only accepted by the `local` build for development.

### Accounts are not matched by name

An existing Lunara account is never connected with a provider account because the name or
the e-mail address is the same. The person connects them in the settings and confirms it
with their Lunara password. A new cycle profile through the provider needs
`REGISTRATION_ENABLED=true`, the second person needs an invitation.

## 7. Access control in front of Lunara

With `GATEWAY_MODE=authentik` an Authentik proxy provider sits in front of the whole
server, and only people who are signed in there reach it. Lunara still checks the account,
the role and what is shared. The apps send both proofs separately:

```text
Authorization: Bearer <token of Authentik>
X-Lunara-Authorization: Bearer <token of Lunara>
```

Three addresses have to stay reachable without signing in, because the apps, Android and
an invitation need them before anybody can sign in:

```text
^/(?:api/v1/meta|\.well-known/assetlinks\.json|invite)$
```

Do not open more than these, in particular not `/api` or the download of the APK. The
invitation code is part of the fragment (`/invite#invite=CODE`), so the browser never
sends it to the server or the provider.

### Provisioning scripts

Four scripts set up and check exactly one such environment: Pangolin 1.21.1 in front of
Authentik 2026.5.3 with its embedded outpost. They compare what exists with what they
expect and stop at the first difference. For any other environment create the provider by
hand; [dynamic.example.yml](infra/traefik/dynamic.example.yml) shows the route for
Traefik.

| Script | Task |
| --- | --- |
| `configure-pangolin.sh` | Resource that leads to Authentik |
| `configure-authentik.sh` | Proxy provider and the technical account for access |
| `configure-authentik-oidc.sh` | OIDC provider for personal sign-in |
| `verify-gateway.sh` | Checks from outside which addresses answer without signing in |

The first three know `--check`, which changes nothing:

```bash
sudo LUNARA_RUNTIME_DIR=/docker/lunara \
  LUNARA_PUBLIC_HOST=lunara.example.com \
  AUTHENTIK_PUBLIC_URL=https://auth.example.com \
  LUNARA_AUTHENTIK_ACCESS_GROUP=lunara-users \
  AUTHENTIK_CONTAINER=authentik-server \
  AUTHENTIK_DB_CONTAINER=postgresql \
  ./scripts/configure-authentik-oidc.sh --check
```

Without `--check` it additionally needs `LUNARA_ANDROID_CERT_SHA256` with the fingerprint
of the app's certificate. It dumps the Authentik database first, creates the provider for
the members of the group and writes the public settings to `authentik-oidc.env`, which
`compose.sh` reads in Authentik mode. Recreate the `api` container afterwards and sign in
once in the browser and once in the app.

### How long a sign-in lasts

The provisioned provider issues access tokens for 15 minutes and refresh tokens for 365
days. Lunara renews an OIDC session as long as the provider confirms the same identity.
A session with a Lunara password ends after 30 days without use
(`REFRESH_TOKEN_TTL_DAYS`). If the provider revokes the access, the app asks for a new
sign-in and keeps unsent entries until then.

## 8. The Android app from your own server

The APK in the image is served at `/api/v1/downloads/lunara.apk`. In the browser it is
under **Settings → About Lunara → Download APK**. With access control in front, the
download needs a sign-in there.

Replacing the file on the host changes nothing, because the APK is part of the image.
Build a new image after every update of the app.

## 9. Backup, update, restore

The paths assume an installation in `/docker/lunara`.

```bash
sudo LUNARA_ENV_FILE=/docker/lunara/.env /docker/lunara/scripts/backup.sh
```

This writes an archive to `/var/backups/lunara` with the database, the Compose file, the
public settings and checksums. The archive is not encrypted and contains health data, so
move it to an encrypted place. The keys are left out on purpose. Keep them separately.

To update, check out the new revision with its APK and run:

```bash
sudo LUNARA_ENV_FILE=/docker/lunara/.env ./scripts/update.sh
```

The script makes a backup, builds the image, stops the `api` container, migrates the
database, starts the new version and waits until it is ready. If the migration fails, the
old version starts again. The script fetches neither source code nor APK.

To put a backup back:

```bash
sudo LUNARA_ENV_FILE=/docker/lunara/.env \
  ./scripts/restore.sh --confirm-replace-lunara-database /var/backups/lunara/<archive>.tar.gz
```

This replaces the whole database. The script backs up the current state first, and it
migrates the restored database to the version of the image that is built. Try it once on
a separate installation before you need it.

An older version cannot be trusted with a database that a newer one has migrated. Going
back therefore takes both, the old image and the backup from before the update. Check out
the old revision and build it before you restore:

```bash
git checkout <old revision>
sudo LUNARA_ENV_FILE=/docker/lunara/.env ./scripts/compose.sh build api
```

What was recorded after the backup is no longer on the server. The devices still have it,
but do not send it again.

## 10. Operation

| Address | Meaning |
| --- | --- |
| `/health` | the process answers |
| `/ready` | the database answers as well |
| `/api/v1/meta` | version and ways to sign in, public |

[scripts/lunara-admin.sh](scripts/lunara-admin.sh) lists accounts and invitations, ends
all sessions of an account and disables accounts. Run it without arguments to see the
commands. Everything that changes something asks for a confirmation with the ID.

The container runs as user 10001 without Linux capabilities and with a read-only file
system. Leave it that way when you look for an error, and do not publish the port of the
database.

What the server stores and how long is described in [PRIVACY.md](PRIVACY.md), the
protection measures in [SECURITY.md](SECURITY.md).
