# Testing

What is tested where, how to run it, and what no test covers. Results belong to a
commit, so look at the GitHub Actions runs of that commit instead of expecting them
here.

All tests use made-up entries and servers of their own. Never point one at a server
with real accounts.

## Overview

| What | Tool | Where |
| --- | --- | --- |
| API, unit tests | Jest | `services/api/src/**/*.spec.ts` |
| API with a real PostgreSQL 18 | Jest | `services/api/test/*.e2e-spec.ts` |
| Web app, logic and screens | Vitest | `apps/web/src/__tests__` |
| Same texts, colors, symptoms and tip sources in both apps | Vitest | `apps/web/src/__tests__/android.test.ts` |
| Android, everything that works without a device | JUnit | `apps/android/app/src/test` |
| Android, every screen | Compose UI tests | `apps/android/app/src/androidTest/.../ui` |
| Android, database, migrations and notifications | JUnit on a device | `apps/android/app/src/androidTest/.../{data,notifications}` |
| Android, whole journeys with and without a server | Compose UI tests | `apps/android/app/src/androidTest/.../journey` |

## API and web app

You need Node.js 24 and, for the end-to-end tests, Docker.

```bash
npm ci
npm run prisma:generate
npm run lint
npm test
npm run build
npm run openapi:check
npm run tips:check
./scripts/e2e.sh
```

- `npm run lint` checks the API with ESLint and the web app with the TypeScript
  compiler.
- `openapi:check` fails if the API and its checked-in description or the generated
  Kotlin client differ. `npm run openapi:generate` updates both.
- `tips:check` compares `docs/partner-tips.seed.json` with the tips in the code. It
  needs a built API.
- `scripts/e2e.sh` starts a PostgreSQL container under a random name, applies all
  migrations, runs the tests and removes the container. The tests check the name of
  the database and refuse to touch any other.

The four end-to-end suites follow two people from setup to synchronized entries,
repeat lost session renewals, check what is deleted when, and check how sessions
through an identity provider survive an outage.

## Android without a device

You need a JDK (17 or newer), the Android SDK platform `android-37.0` and Build Tools
36.0.0.

```bash
cd apps/android
./gradlew testLocalDebugUnitTest testProductionDebugUnitTest
./gradlew lintLocalDebug lintProductionDebug
./gradlew assembleLocalDebug assembleProductionDebug
```

`local` is the flavor for development. It accepts servers without HTTPS, so tests can
use one on your own machine. `production` is the app that people install.

A signed release needs all four `LUNARA_UPLOAD_*` variables. Without any of them the
build is unsigned, with only some of them it fails.

## Android on a device

The workflow **Android CI** can run the app on emulators with Android 8, the oldest
version it supports, and Android 16. Start it under **Actions → Android CI → Run
workflow** and tick **ui_only**. Five emulators then work side by side, each with one of
the runs of `scripts/android-ui-ci.sh`:

| Run | What | Android 8 | Android 16 |
| --- | --- | --- | --- |
| `everything` | all device tests | English | German |
| `journeys` | the journeys once more in the other language | – | English |
| `journeys-large-text` | the journeys on a screen of 360 × 640 dp with text at 200 percent | English | German |

Android 8 keeps no language for a single app, so the tests always see English there.

Each run starts with an empty app and an empty server from the image that this commit
builds. The journeys use the real app: one person records cycles, writes the daily log
and changes the settings without an account. In the second journey somebody sets up the
server and invites a partner, who then sees what is shared and asks a question.

The artifacts `android-<version>-<run>` contain the logs and a picture of every step.
Look at the pictures. A test finds a missing text, but not a crooked one.

The script erases the app and changes settings of the phone, so it refuses to run
anywhere but on GitHub's machines. To run the tests on your own emulator, install both
APKs and start them by hand:

```bash
docker compose -p lunara-journey -f infra/docker/docker-compose.test.yml up -d --wait postgres-test
docker compose -p lunara-journey -f infra/docker/docker-compose.test.yml run --rm --build api-test \
  ./node_modules/.bin/prisma migrate deploy --config services/api/prisma/prisma.config.ts
docker compose -p lunara-journey -f infra/docker/docker-compose.test.yml up -d api-test

cd apps/android
./gradlew installLocalDebug installLocalDebugAndroidTest
adb shell am instrument -w \
  -e server http://10.0.2.2:55433 -e setupCode integration-only-bootstrap-token \
  de.lunara.app.local.debug.test/androidx.test.runner.AndroidJUnitRunner
```

Without `server` and `setupCode` the journey with a server is skipped. `-e package
de.lunara.app.journey` selects the journeys alone, and `-e pictures true` saves the
pictures in the app's files.

## Updates and backups

**Backend CI** also installs the last release, creates an account with entries, updates to
the current commit and restores the backup from before the update. It does this once with
the published image and the commands from [docs/INSTALL.md](docs/INSTALL.md), and once
from source with `scripts/update.sh` and `scripts/restore.sh`. From source it first lets
the migration fail and expects the old version to be running again. `scripts/update-ci.sh`
replaces every Lunara on the computer, so it only runs on GitHub's machines too.

## The server image

**Container and dependency security** builds the image, scans it for known
vulnerabilities, lists its contents and searches the Git history for secrets. Two of its
checks also run without it. The first reads the current files and looks for keys and
random values, the second checks the Compose configuration without starting anything:

```bash
npm run secrets:scan
./scripts/compose.sh config --quiet
```

## What no test covers

Try these on real devices before a release:

- scanning an invitation with the camera;
- signing in with Authentik and returning to the signed app;
- reminders on a phone whose manufacturer restricts work in the background;
- a complete round with TalkBack or VoiceOver;
- the web app on an iPhone, installed on the home screen;
- installing the signed app over the previous version, with existing entries.

The tests check that all three implementations calculate the same forecast. They do not
show how often a forecast is right. [ALGORITHM.md](ALGORITHM.md) describes what is known
about that.

Practice restoring a backup on a separate server from time to time. A backup that nobody
has ever restored is a guess.
