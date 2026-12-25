# Signing in with Authentik

> The screenshots in this guide show version 1.7.0; the steps still apply, although the colors and styling have since changed.

If you already run [Authentik](https://goauthentik.io) for other applications, you and
your partner can sign in to Lunara with those accounts, in the browser and in the Android
app. This is optional. The Lunara password keeps working.

You create one application in Authentik, add two lines to `.env` and connect each account
once. The steps were tested with Authentik 2026.8, the pictures come from a test
installation.

## 1. Create the application in Authentik

Open the admin interface, then *Applications → Applications → New Application*. A wizard
with five steps opens.

**Application.** Enter `Lunara` as the name. The slug has to be `lunara`.

<img src="screenshots/authentik/1-application.png" width="720" alt="Authentik, step 1: application name Lunara, slug lunara">

**Choose a Provider.** Select *OAuth2/OpenID Provider*.

<img src="screenshots/authentik/2-provider-type.png" width="720" alt="Authentik, step 2: OAuth2/OpenID Provider">

**Configure Provider.** Only these fields matter:

| Field | Value |
| --- | --- |
| *Authorization Flow* | `default-provider-authorization-implicit-consent` |
| *Client Type* | *Public* |
| *Client ID* | leave it as it is and copy it for section 2 |
| *Grant Types* | *Authorization Code* and *Refresh token* are ticked |
| *Redirect URIs/Origins* | two entries, both *Strict*:<br>`https://lunara.example.com/auth/callback` with your own Lunara address<br>`https://lunara.3li361.de/auth/android-callback` exactly like this, for the Android app |
| *Signing Key* | `authentik Self-signed Certificate` |

<img src="screenshots/authentik/3-provider.png" width="720" alt="Authentik, step 3: implicit consent, client type Public and the client ID">

<img src="screenshots/authentik/4-redirect.png" width="720" alt="Authentik, step 3: redirect address and signing key">

Stay on this page and open *Advanced protocol settings*. Under *Scopes*, search for
`offline`, select *authentik default OAuth Mapping: OpenID 'offline_access'* and move it to
the right with the arrow. The list on the right now has four entries. Without this scope
the sign-in fails.

<img src="screenshots/authentik/5-scopes.png" width="720" alt="Authentik, step 3: the scope offline_access is among the four selected ones">

**Configure Bindings.** Nothing to do here. Without a binding, everybody with an account in
your Authentik may use the application. They still only get into a Lunara account that they
have connected themselves. Add a binding if you want to limit it further.

**Review and Submit Application.** Check the client type and the redirect addresses, then
create the application.

<img src="screenshots/authentik/6-review.png" width="720" alt="Authentik, step 5: summary with OAuth2, Public and the redirect address">

## 2. Tell Lunara about it

Add the address of Authentik and the client ID to `.env` in the folder of your Lunara
installation:

```ini
AUTHENTIK_URL=https://auth.example.com
AUTHENTIK_CLIENT_ID=the-client-id-you-copied
```

Then restart:

```bash
docker compose up -d
```

In Portainer, add both to the environment variables of the stack and update it.

If your installation is older than version 1.5.0, download the Compose file again first,
because the old one does not pass these settings on. `.env` stays as it is:

```bash
curl -fsSLO https://raw.githubusercontent.com/eliasbruno124-dev/Lunara/main/examples/docker-compose.yml
```

With your own reverse proxy it is
`examples/docker-compose.proxy.yml`, saved as `docker-compose.yml`.

## 3. Connect the accounts

Each person does this once, in the browser or in the Android app:

1. Sign in to Lunara with the Lunara password.
2. Open **Settings → Account** and choose **Connect with Authentik**.
3. Sign in to Authentik. It leads you back to Lunara.
4. Enter the Lunara password again. This shows that the Lunara account is yours too.

<img src="screenshots/web-authentik-connect.png" width="340" alt="Lunara, Settings, Account: Connect with Authentik"> <img src="screenshots/web-authentik-confirm.png" width="340" alt="Lunara asks for its own password to confirm the connection">

From then on the first page also offers **Sign in with Authentik**.

A new partner does not need a Lunara password at all. When they follow the invitation, they
can choose **Join with Authentik**.

## The address for the Android app

After signing in, Android has to hand the result to the Lunara app. It only does that for an
address it has verified, and the official app has one compiled in:
`https://lunara.3li361.de/auth/android-callback`. It is the same for every installation.
Android recognizes it on the phone and opens the app. The result of the sign-in is not sent
to that host or to anybody else.

If you prefer an address of your own, you have to build and sign the app yourself, see
[DEPLOYMENT.md](../DEPLOYMENT.md#the-android-app-returns-to-a-fixed-host). The browser never
uses this address.

## Other settings

If the slug in Authentik is not `lunara`, add `AUTHENTIK_SLUG=your-slug` to `.env`. How to
use a different OpenID Connect provider is described in
[DEPLOYMENT.md](../DEPLOYMENT.md#6-signing-in-with-authentik-or-another-provider).

## When something does not work

| What you see | What to do |
| --- | --- |
| No **Connect with Authentik** in the settings | The two lines are missing in `.env`, or Lunara was not restarted |
| Authentik says that the redirect URI is not allowed | Compare both addresses in Authentik with the table above, character by character |
| "The sign-in was not completed" | Add the scope `offline_access` and tick *Refresh token* under *Grant Types* |
| "That did not work. Check the password." | Lunara asks for its own password here. An Authentik account can only be connected with one Lunara account |
| Android stays in the browser after signing in | Android checks the address when the app is installed and needs an internet connection for it. Install the current version again, then try once more |
