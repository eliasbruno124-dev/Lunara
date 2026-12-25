# Installing the server

> The screenshots in this guide show version 1.7.0; the steps still apply, although the colors and styling have since changed.

This guide leads from an empty computer to a running Lunara server with two connected
people. For a single Android phone you do not need any of it, see
[Using Lunara](SETUP.md#1-on-one-phone-without-a-server).

1. [What you need](#1-what-you-need)
2. [Start Lunara](#2-start-lunara)
3. [Create your account](#3-create-your-account)
4. [Invite the second person, set up the phones](#4-invite-the-second-person-set-up-the-phones)
5. [An existing reverse proxy or Portainer](#5-an-existing-reverse-proxy-or-portainer)
6. [Updates, backup and restore](#6-updates-backup-and-restore)
7. [How the parts work together](#7-how-the-parts-work-together)
8. [When something does not work](#8-when-something-does-not-work)

## 1. What you need

- A computer that is always on, with [Docker](https://docs.docker.com/engine/install/)
  and its Compose plugin. A home server, a Raspberry Pi 4 or 5 with a 64-bit system or a
  small rented server is enough.
- A domain such as `lunara.example.com` that points to this computer. The apps only
  accept encrypted connections, and the certificate is issued for a domain.
- Ports 80 and 443, reachable from the internet. Lunara gets and renews its certificate
  through them. If another web server already uses them, read
  [section 5](#5-an-existing-reverse-proxy-or-portainer) first.

<details>
<summary><b>Getting a domain and opening the ports</b></summary>

A rented server already has a fixed address. At your domain provider, create an A record
for `lunara.your-domain.com` with the IP address of the server. The ports are usually open.

At home the address changes from time to time, so a dynamic DNS service has to keep track
of it:

1. Create a name at such a service, for example
   [DuckDNS](https://www.duckdns.org), and let your router or the computer report its
   address there. On a FRITZ!Box this is under *Internet → Permit Access → DynDNS*.
2. Forward TCP ports 80 and 443 in the router to the computer that runs Lunara. On a
   FRITZ!Box: *Internet → Permit Access → Port Sharing → Add Device for Sharing*.
3. Use the name as `LUNARA_DOMAIN` in the next section.

Only the HTTPS service of Lunara is reachable this way. The database is not.
</details>

## 2. Start Lunara

```bash
mkdir lunara && cd lunara
curl -fsSLO https://raw.githubusercontent.com/eliasbruno124-dev/Lunara/main/examples/docker-compose.yml
echo "LUNARA_DOMAIN=lunara.example.com" > .env
docker compose up -d
```

Enter your own domain. On the first start Lunara creates its keys in the volume
`lunara_secrets`, prepares the database in the volume `lunara_database` and requests a
certificate. After about a minute `https://lunara.example.com/health` answers
`{"status":"ok"}`.

## 3. Create your account

<img src="screenshots/web-setup.png" width="280" align="right" alt="The form Create the first account with name, username, password and setup code">

The first account belongs to the person who records their cycle. So that nobody else can
take it, the server prints a setup code to its log:

```bash
docker compose logs lunara
```

Open your domain in the browser. As long as there is no account, it shows the form
**Create the first account**. Enter the code there and choose a name, a username and a
password of at least 8 characters.

The code works once. Afterwards the server no longer prints it.

<br clear="right">

## 4. Invite the second person, set up the phones

These steps happen in the apps and are described in [Using Lunara](SETUP.md):

- [Connecting a phone or a browser](SETUP.md#2-with-your-own-server). The Android app is
  on your server under **Settings → About Lunara → Download APK**.
- [Inviting a second person](SETUP.md#3-inviting-a-second-person)
- [Choosing what they see](SETUP.md#4-what-the-second-person-sees)

If you use Authentik, you can also [sign in with it](AUTHENTIK.md).

## 5. An existing reverse proxy or Portainer

If Traefik, Nginx Proxy Manager, Caddy or another proxy already uses ports 80 and 443,
take the second file. It leaves out the built-in HTTPS service. Save it under the usual
name, then all commands in this guide stay the same:

```bash
mkdir lunara && cd lunara
curl -fsSL https://raw.githubusercontent.com/eliasbruno124-dev/Lunara/main/examples/docker-compose.proxy.yml -o docker-compose.yml
echo "LUNARA_DOMAIN=lunara.example.com" > .env
docker compose up -d
```

Lunara now listens on `127.0.0.1:3000` of the computer and, for other containers, on
`lunara:3000` in the network `lunara_web`. Put exactly one proxy in front of it. If port
3000 is taken, add `LUNARA_PORT=3100` or another free port to `.env`.

<details>
<summary><b>Nginx Proxy Manager</b></summary>

1. Connect its container to the network. `docker ps` shows the name:

   ```bash
   docker network connect lunara_web nginx-proxy-manager
   ```

2. Under *Hosts → Proxy Hosts* add a host with the domain, scheme `http`, host name
   `lunara` and port `3000`.
3. On the tab *SSL* request a certificate and tick *Force SSL*.
4. On the tab *Advanced* add this line. Without it, changes from the other person appear
   later:

   ```nginx
   proxy_buffering off;
   ```
</details>

<details>
<summary><b>Traefik</b></summary>

1. Connect its container to the network:

   ```bash
   docker network connect lunara_web traefik
   ```

2. Add these labels to the service `lunara` in `docker-compose.yml` and run
   `docker compose up -d` again. Entry point and certificate resolver carry the names from
   your own configuration:

   ```yaml
       labels:
         traefik.enable: "true"
         traefik.docker.network: lunara_web
         traefik.http.routers.lunara.rule: Host(`lunara.example.com`)
         traefik.http.routers.lunara.entrypoints: websecure
         traefik.http.routers.lunara.tls.certresolver: letsencrypt
         traefik.http.services.lunara.loadbalancer.server.port: "3000"
   ```
</details>

<details>
<summary><b>A proxy without Docker</b></summary>

Forward the domain to `http://127.0.0.1:3000`. For nginx:

```nginx
location / {
    proxy_pass http://127.0.0.1:3000;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto https;
    proxy_buffering off;
}
```
</details>

<details>
<summary><b>Portainer</b></summary>

This works with standalone Docker, not with Swarm.

1. *Stacks → Add stack*, name `lunara`.
2. Paste [docker-compose.yml](../examples/docker-compose.yml) or
   [docker-compose.proxy.yml](../examples/docker-compose.proxy.yml) into the web editor.
3. Add the environment variable `LUNARA_DOMAIN` with your domain.
4. *Deploy the stack*.

The setup code is in the log of the container `lunara-lunara-1`.
</details>

To build the image yourself, to manage the keys in your own way or to put access control
in front of the whole server, read [DEPLOYMENT.md](../DEPLOYMENT.md).

## 6. Updates, backup and restore

### Backup

The database and the keys belong together. Without the keys the notes in the database
cannot be read. Run this in the folder of the installation:

```bash
umask 077
docker compose exec -T postgres pg_dump -U lunara -Fc lunara > lunara-$(date +%F).dump
docker run --rm -v lunara_secrets:/s:ro alpine tar czf - -C /s . > lunara-secrets-$(date +%F).tgz
```

Keep both files on another computer. They are not encrypted.

### Update

Read the [release notes](https://github.com/eliasbruno124-dev/Lunara/releases), make a
backup, then:

```bash
docker compose pull
docker compose up -d
```

This installs the newest version. To stay on one version, add for example
`LUNARA_VERSION=1.7.1` to `.env`. Each start adapts the database to the installed
version. An older version cannot be trusted with it afterwards. To go back, enter the old
version in `.env` and restore the backup from before the update.

### Restore

Put both files, `docker-compose.yml` and `.env` into an empty folder on the new computer.
Then, with the names of your files:

```bash
docker volume create lunara_secrets
docker run --rm -v lunara_secrets:/s -v "$PWD":/b:ro alpine sh -ec '
  tar xzf /b/lunara-secrets-2026-12-01.tgz -C /s
  for f in postgres_password app_master_key auth_signing_key refresh_token_pepper bootstrap_token; do
    test -s /s/$f || { echo "missing key: $f"; exit 1; }
  done
  chown -R 10001:10001 /s'
docker compose up -d --wait postgres
docker compose exec -T postgres pg_restore -U lunara -d lunara \
    --clean --if-exists --single-transaction --exit-on-error < lunara-2026-12-01.dump \
  && docker compose up -d
```

If a key is missing, stop and look for the right file. New keys cannot read the existing
data.

## 7. How the parts work together

```text
phone, browser ── HTTPS ──> caddy ──> lunara ──> postgres
                                        │
                                   lunara_secrets
```

| Service | Task |
| --- | --- |
| `init` | creates the keys once. If some are missing later, it refuses to create new ones |
| `postgres` | holds the data, reachable only for the other services |
| `migrate` | adapts the database at every start. Lunara waits until it is done |
| `lunara` | server, web app and the signed Android app |
| `caddy` | HTTPS for your domain |

What is stored and for how long: [PRIVACY.md](../PRIVACY.md). How it is protected:
[SECURITY.md](../SECURITY.md).

## 8. When something does not work

| What you see | What to do |
| --- | --- |
| `Set LUNARA_DOMAIN …` | The file `.env` with your domain is missing in this folder |
| No setup code in the log | Wait a minute and look again. If an account already exists, no code is printed |
| "The setup code is wrong" | Copy the whole code from the log, without spaces |
| A certificate error in the browser | The domain does not point to this computer yet, or port 80 or 443 is closed |
| `caddy` does not start, port in use | Another web server is running, see [section 5](#5-an-existing-reverse-proxy-or-portainer) |
| `the secrets volume is incomplete` | Restore `lunara_secrets` from the backup. Do not delete the volume |
| "Too many attempts" | Wait a minute |
| Android refuses the update | The installed app has a different signature, for example because you built it yourself |

`docker compose logs -f lunara` shows the log while you try again. If you are stuck, open
an [issue](https://github.com/eliasbruno124-dev/Lunara/issues) and leave out codes,
passwords and entries.
