#!/usr/bin/env bash
# Updates from the last release with entries that have to survive it, and then brings back the backup
# from before the update:
#   published   with the published image, as docs/INSTALL.md describes it
#   source      with the scripts next to this one, as DEPLOYMENT.md describes it, also when a
#               migration fails
# Usage: update-ci.sh published|source
set -Eeuo pipefail

if [[ "${GITHUB_ACTIONS:-}" != true || "${RUNNER_ENVIRONMENT:-}" != github-hosted ]]; then
  echo 'These tests replace every Lunara on this computer, so they only run on disposable GitHub-hosted machines.' >&2
  exit 1
fi

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
way="$1"
# The commit of a release already has its own tag, which is not the one to update from.
release="$(git describe --tags --abbrev=0 HEAD^)"
work="$(mktemp -d)"
image=ghcr.io/eliasbruno124-dev/lunara
password='Synthetic password 1!'
note='Written before the update.'

# compose [<arguments>...]: whatever runs the installation of this test.
# locate: finds the server after it was started.
case "${way}" in
  published)
    compose() { docker compose --project-directory "${work}" "$@"; }
    locate() { server=http://127.0.0.1:3000; }
    ;;
  source)
    export COMPOSE_PROJECT_NAME=lunara-update LUNARA_ENV_FILE="${work}/.env" LUNARA_OPERATION_LOCK="${work}/lock"
    export LUNARA_BACKUP_DIR="${work}/backups" LUNARA_RESTORE_TMP_DIR="${work}/backups"
    compose() { scripts/compose.sh "$@"; }
    # Only the reverse proxy can reach the port, and this machine through the address of the container.
    locate() { server="http://$(docker inspect --format '{{.NetworkSettings.Networks.proxy.IPAddress}}' "$(compose ps --quiet api)"):3000"; }
    ;;
  *)
    echo "Unknown way: ${way}" >&2
    exit 2
    ;;
esac

fail() {
  echo "$1" >&2
  compose logs --tail 60 >&2 || true
  exit 1
}

database() {
  compose exec -T postgres \
    psql --username=lunara --dbname=lunara --set=ON_ERROR_STOP=1 --tuples-only --no-align --command="$1"
}

wait_for_server() {
  locate
  curl --silent --show-error --fail --output /dev/null --retry 30 --retry-delay 1 --retry-all-errors "${server}/ready"
}

# api <method> <path> [<body>]
api() {
  curl --silent --show-error --fail-with-body --request "$1" "${server}/api/v1/$2" \
    --header 'Content-Type: application/json' --header "Authorization: Bearer ${token:-}" ${3:+--data "$3"}
}

# record <entity type> <payload>: the way the apps do it.
record() {
  api POST sync "$(jq --null-input --arg id "$(uuidgen)" --arg type "$1" --argjson payload "$2" \
    '{cursor: "0", mutations: [{clientMutationId: $id, entityType: $type, operation: "UPSERT", $payload}]}')" > /dev/null
}

entries() {
  api GET periods | jq --sort-keys 'map({id, startDate, endDate})'
  api GET 'daily-logs?from=2026-08-01&to=2026-08-31' | jq --sort-keys 'map({id, localDate, painLevel, note})'
}

# set_up <setup code>: the first account with a period and a daily entry.
set_up() {
  local session
  session="$(api POST setup "$(jq --null-input --arg bootstrapToken "$1" --arg password "${password}" \
    '{$bootstrapToken, username: "alex", $password, displayName: "Alex", deviceName: "Update test", preferredLanguage: "EN"}')")"
  token="$(jq --raw-output .accessToken <<< "${session}")"
  refresh_token="$(jq --raw-output .refreshToken <<< "${session}")"
  record PERIOD "{\"id\": \"$(uuidgen)\", \"startDate\": \"2026-08-01\", \"endDate\": \"2026-08-05\"}"
  record DAILY_LOG "$(jq --null-input --arg id "$(uuidgen)" --arg note "${note}" \
    '{$id, localDate: "2026-08-02", painLevel: 4, customSymptoms: ["CRAMPS"], $note}')"
  before="$(entries)"
  [[ "${before}" == *"${note}"* && "${before}" == *2026-08-05* ]] || fail 'The entries of the test were not saved.'
}

# check <what has happened>
check() {
  wait_for_server
  token="$(api POST auth/login "$(jq --null-input --arg password "${password}" \
    '{username: "alex", $password, deviceName: "Update test"}')" | jq --raw-output .accessToken)"
  local found
  found="$(entries)"
  [[ "${found}" == "${before}" ]] || fail "$1, the entries are different: $(diff <(echo "${before}") <(echo "${found}"))"
  [[ "$(database "SELECT count(*) FROM \"IdempotencyKey\" WHERE \"responseBody\"::text LIKE '%${note}%'")" == 0 ]] ||
    fail "$1, the note can still be read in the database."
  echo "$1, every entry is there and can be read."
}

still_signed_in() {
  api POST auth/refresh "$(jq --null-input --arg refreshToken "${refresh_token}" --arg refreshRequestId "$(uuidgen)" \
    '{$refreshToken, $refreshRequestId}')" > /dev/null || fail 'The update has signed people out.'
}

echo "Updating from ${release}, ${way}."
docker build --quiet --file infra/docker/api.Dockerfile --tag "${image}:next" .

if [[ "${way}" == published ]]; then
  # Whoever updates keeps the file from back then.
  git show "${release}:examples/docker-compose.yml" > "${work}/docker-compose.yml"
  echo 'LUNARA_DOMAIN=lunara.example.com' > "${work}/.env"
  export LUNARA_VERSION="${release#v}"
  compose up --detach --wait lunara
  wait_for_server
  set_up "$(compose exec -T lunara cat /secrets/bootstrap_token)"
  compose exec -T postgres pg_dump -U lunara -Fc lunara > "${work}/lunara.dump"
  docker run --rm -v lunara_secrets:/s:ro alpine tar czf - -C /s . > "${work}/lunara-secrets.tgz"

  export LUNARA_VERSION=next
  compose up --detach --wait lunara
  check 'After the update'
  still_signed_in

  # A new computer, with the file of today.
  compose down --volumes
  cp examples/docker-compose.yml "${work}/docker-compose.yml"
  docker volume create lunara_secrets
  docker run --rm -v lunara_secrets:/s -v "${work}:/b:ro" alpine sh -ec 'tar xzf /b/lunara-secrets.tgz -C /s && chown -R 10001:10001 /s'
  compose up --detach --wait postgres
  compose exec -T postgres pg_restore -U lunara -d lunara --clean --if-exists --single-transaction --exit-on-error < "${work}/lunara.dump"
  compose up --detach --wait lunara
  check 'After restoring the backup'
else
  git worktree add --detach "${work}/release" "${release}"
  docker network create proxy
  "${work}/release/scripts/generate-secrets.sh" "${LUNARA_ENV_FILE}"
  "${work}/release/scripts/compose.sh" up --build --detach --wait api
  wait_for_server
  set_up "$(sed -n 's/^BOOTSTRAP_TOKEN=//p' "${LUNARA_ENV_FILE}")"

  # What Prisma leaves behind when a migration fails. This also works when there is no new one.
  database "INSERT INTO _prisma_migrations (id, checksum, migration_name) VALUES ('test', '', 'failed')"
  previous="$(compose ps --quiet api)"
  if scripts/update.sh; then fail 'The update succeeded although a migration had failed.'; fi
  [[ "$(compose ps --quiet api)" == "${previous}" ]] || fail 'The previous version is not running again.'
  wait_for_server
  [[ "$(entries)" == "${before}" ]] || fail 'The previous version does not show the entries any more.'
  database "DELETE FROM _prisma_migrations WHERE id = 'test'"

  scripts/update.sh | tee "${work}/update.log"
  check 'After the update'
  still_signed_in
  [[ "$(docker inspect --format '{{.Config.Image}}' "$(compose ps --quiet postgres)")" == "$(compose config --images postgres)" ]] ||
    fail 'The previous version of PostgreSQL is still running.'

  record PERIOD "{\"id\": \"$(uuidgen)\", \"startDate\": \"2026-09-01\", \"endDate\": \"2026-09-05\"}"
  scripts/restore.sh --confirm-replace-lunara-database "$(sed -n 's/^Backup created: //p' "${work}/update.log")"
  check 'After restoring the backup'
fi
