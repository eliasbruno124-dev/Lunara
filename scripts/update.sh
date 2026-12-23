#!/usr/bin/env bash
set -Eeuo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
project_dir="$(cd -- "${script_dir}/.." && pwd -P)"
env_file="${LUNARA_ENV_FILE:-${project_dir}/.env}"
lock_file="${LUNARA_OPERATION_LOCK:-/run/lock/lunara-maintenance.lock}"

lunara_compose() {
  LUNARA_ENV_FILE="${env_file}" "${script_dir}/compose.sh" "$@"
}

exec 9>"${lock_file}"
if ! flock -n 9; then
  echo "Another Lunara backup, update, or restore operation is already running." >&2
  exit 1
fi

if [[ ! -f "${env_file}" ]]; then
  echo "Missing: ${env_file}" >&2
  exit 1
fi

# File descriptor 9 already owns the maintenance lock; use a distinct lock for
# the nested backup while preserving mutual exclusion for external operations.
LUNARA_ENV_FILE="${env_file}" LUNARA_OPERATION_LOCK="${lock_file}.nested.$$" "${script_dir}/backup.sh"
lunara_compose build --pull api

# The running version must not write while the database changes. If the change
# fails, its container is still there and goes on with the database as it was.
# Compose would repeat the failed migration first and then not start it at all.
previous="$(lunara_compose ps --all --quiet api)"
lunara_compose stop api
if ! lunara_compose run --rm migrate; then
  docker start "${previous}" > /dev/null
  echo "The database could not be migrated. The previous version is running again." >&2
  exit 1
fi
lunara_compose up -d --no-deps api

for attempt in {1..20}; do
  if lunara_compose exec -T api \
    node -e "fetch('http://127.0.0.1:3000/ready').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"; then
    echo "Lunara has been updated and is ready."
    exit 0
  fi
  sleep 3
done

echo "Update completed, but readiness checks still failed. Check the logs; a backup is available." >&2
exit 1
