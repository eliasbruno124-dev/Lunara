# Code guide

How the repository is organized, where a change belongs, and what is easy to break.
[CODE_MAP.md](CODE_MAP.md) is a generated index of every file and declaration. It is too
long to read, so search it. How the screens should look is in [DESIGN.md](DESIGN.md), how
to run the tests in [TESTING.md](../TESTING.md).

## Structure

```text
apps/android        Android app, Kotlin and Jetpack Compose
apps/web            web app, TypeScript and Preact
services/api        server, NestJS with Prisma and PostgreSQL
packages/openapi-client   description of the API and a generated Kotlin client
infra, examples     containers and reverse proxy
scripts             operation, tests, code map
```

### Android app

The package root is `apps/android/app/src/main/java/de/lunara/app`.

| Package | What is in it |
| --- | --- |
| `ui/today`, `ui/calendar`, `ui/history`, `ui/period`, `ui/settings`, `ui/onboarding` | Screens. They get a state and an interface with actions, and know neither a repository nor the server |
| `ui/cycle` | How a cycle is read and drawn: strip, bars, month, marks, rules for entries |
| `ui/components`, `ui/theme`, `ui/format` | Controls, colors, type, dates |
| `ui/main` | What connects screens and data. `Account` holds one part per topic, for example `PeriodBook`, `DayLogs`, `Forecasts` or `Invitations`. Files ending in `Routes` hand state and actions to the screens |
| `data/repository` | Access to entries, session and server. The interfaces `EntryStore`, `ForecastSource`, `SharedSource`, `SessionGuard` and `SessionApi` are what `ui/main` and the tests see |
| `data/sync` | Queue of changes and synchronization: `SyncRun` is one visit to the server, `RoomSyncStore` its access to the database, `SyncWorker` and `SyncScheduler` decide when |
| `data/local`, `data/preferences`, `data/remote`, `data/backup` | Encrypted database, settings, HTTP, backup files |
| `core`, `security`, `notifications` | Keys and secrets, sign-in through a provider, reminders |

### Web app

| Folder in `apps/web/src` | What is in it |
| --- | --- |
| `app` | State and actions, one file per topic. `store.ts` holds the state, `lunara.ts` puts the parts together |
| `cycle` | How a cycle is read and which entries are valid |
| `views` | Screens as Preact components. They read the state and call actions |
| `ui` | Controls, strip, bars, month |
| `i18n` | Texts, dates and symptoms in German and English |
| `styles` | Colors and sizes in `tokens.css`, then one file per area |
| files at the top | API access, sessions, encryption, database, queue and prediction |

### Server

One folder per topic in `services/api/src`. A controller describes the endpoints, a service
holds the rules, and rules without a database are functions in files of their own, such as
`prediction.algorithm.ts` or `partner-projection.ts`.

## Where to change something

| Change | Start at | Watch out for |
| --- | --- | --- |
| Text | web `i18n/{de,en}.ts`, Android `res/values{,-en}/strings.xml` | Both languages, and both apps if they share the text |
| Color or size | web `styles/tokens.css`, Android `ui/theme` | Both apps; contrast in both themes |
| Strip, bars, calendar | web `cycle`, `ui/cycle-*.tsx`, `ui/month-grid.tsx`; Android `ui/cycle` | Recorded, assumed and estimated days stay distinguishable without color; text for screen readers |
| Period entries | web `app/period-book.ts`, Android `PeriodBook` and `PeriodRepository`, API `periods/` | Overlaps, open end, undo, waiting changes |
| Assumed end after five days | web `period-end.ts`, Android `PeriodEndPolicy`, API `period-policy.ts`, database constraint; see [PERIOD-ENDS.md](PERIOD-ENDS.md) | The assumption is never saved, exported or used for statistics |
| Daily log | Android `DayLogs` and `ui/today/DayLog*.kt`, API `daily-logs/` | One entry per day and person; notes are encrypted on the server |
| Forecast | API `prediction/`, web `local-prediction.ts`, Android `LocalPredictionEngine`, [ALGORITHM.md](../ALGORITHM.md) | All four together; the tests compare them with the same examples |
| Fertile window | API `fertility-policy.ts`, web `fertility-presentation.ts`, Android `FertilityWindowPolicy` | At most 19 days wide; own switch and own consent |
| Tips | API `tips/catalog/`, then `npm run tips:write`; see [PARTNER_TIPS.md](PARTNER_TIPS.md) | Rules and sources in [TIP_QUALITY.md](TIP_QUALITY.md); permanent numbers |
| What a partner sees | API `partner-projection.ts`, `sharing/` | Every field needs its own consent; a missing value says nothing about the reason |
| Questions | API `check-ins/`, web `app/companion.ts`, Android `Questions` | They expire, are encrypted, and are never stored on a device |
| Invitations | API `household/`, `web/invitation-landing.ts`, web `app/partner-link.ts`, Android `Invitations` | The code stays in the fragment of the link; an account with entries is refused |
| Sessions | API `auth/`, web `session.ts`, `session-store.ts`, `app/server-account.ts`; Android `ConnectionRepository`, `DurableSessionRenewal`, `SessionSecrets` | See below |
| Synchronization | API `sync/`, web `outbox.ts`, `sync.ts`, `account-storage.ts`; Android `data/sync` | See below |
| Files with periods | API `data-management/`, web `period-transfer.ts`, Android `PeriodExportFormat` | Preview before writing; duplicates and overlaps; change of account meanwhile |
| Backup files | web `backup.ts`, `local-vault.ts`; Android `data/backup` | Both apps read the files of both |
| Reminders | Android `notifications/` | No reason without consent, no reminder from an outdated answer |
| What the server deletes | API `retention/`, [PRIVACY.md](../PRIVACY.md) | Both together |
| API | `services/api/src`, then `npm run openapi:generate` | Installed apps are older than the server and must keep working |
| Library in the Android app | `apps/android/app/build.gradle.kts` | Name and license in `res/raw/licenses.txt`; the web build collects its own |

## What is easy to break

### Sessions

Behind Authentik there are two layers: the provider's token opens the proxy, and Lunara has
a session of its own for each device. A valid token for one says nothing about the other.

- Only an explicit rejection ends a session. A timeout, a rate limit, an error of the server
  or an unexpected page of a proxy is an outage, and an outage is repeated.
- Every renewal has an ID that is stored before the request. If the answer is lost, the same
  request brings the same tokens again.
- Renewals run one after another, and the result is stored even if the screen that asked for
  it is gone. The tabs of a browser share one stored session, so a tab first looks whether
  another one has already renewed it.
- Whoever signs out, changes the server or signs in anew starts a new generation. An answer
  that belongs to an older one is dropped.

### Synchronization

- A change is written to the database and to the queue in one transaction before the screen
  says that it is saved.
- Changes to the same entry keep their order, and each names the version it is based on.
- A refused change steps aside with its reason. The others go on.
- What still waits here is never overwritten by an answer of the server.
- The Android app takes its locks in this order: `ProcessSyncGate.run`,
  `ProcessSyncGate.entries`, renewal, `SessionCredentialGate`, database transaction.

### Identities

- Data of one account is never shown, sent or stored for another. Every repository call names
  the account it is for. In the browser, another tab can sign somebody else in at any time.
  Each transaction there makes sure that the account is still the same one.
- The partner's view comes from the server as it is. No app adds to it from elsewhere.

### Estimates

- An estimate that rests on outdated periods is not shown: as long as a change to a period
  waits, after the range has passed, or after the settings changed.
- Nothing calls an estimate certain, and nothing suggests contraception.

## Keep the map current

Run `npm run code-map:write` after a change and `npm run code-map:check` before you push. The
generator parses Kotlin with the compiler of the Gradle wrapper (JDK 17 or newer) and
TypeScript with the installed compiler, so run `npm ci` first. A new, changed or deleted file
makes the check fail until the map is written again.

[code-map-flows.json](code-map-flows.json) describes the main flows by hand. The check proves
that every place named there exists. Whether the description is right is up to the reviewer.
