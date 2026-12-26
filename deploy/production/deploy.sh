#!/bin/bash
# Deploys one tested commit of main: deploy.sh <commit SHA>. The pipeline runs it over SSH with a key that can run
# nothing else, so the SHA arrives in SSH_ORIGINAL_COMMAND. If the new version is not healthy, the old one comes back.
set -euo pipefail
export COMPOSE_FILE=docker-compose.yml:deploy/production/docker-compose.prod.yml

start() {
    git checkout -qf "$1" &&
        sed -i "s/^\(IMAGE=.*:\).*/\1$1/" .env &&
        docker compose pull -q web &&
        docker compose up -d --quiet-pull &&
        healthy
}

healthy() {
    local domain
    domain=$(sed -n 's/^DOMAIN=//p' .env)
    for _ in $(seq 40); do
        sleep 3
        curl -fsS -m 5 "https://$domain/actuator/health" 2>/dev/null | grep -q '"UP"' && return 0
    done
    return 1
}

# A function, so that bash has read the whole file before the checkout replaces it.
main() {
    cd "$(dirname "$0")/../.."
    local sha=${SSH_ORIGINAL_COMMAND:-${1:-}} previous
    [[ $sha =~ ^[0-9a-f]{40}$ ]] || { echo "Not a full commit SHA"; exit 2; }
    git fetch -q origin main
    git merge-base --is-ancestor "$sha" origin/main || { echo "Not a commit of main"; exit 2; }

    previous=$(sed -n 's/^IMAGE=.*://p' .env)
    mkdir -p ~/backups
    git checkout -qf "$sha"
    if ! docker compose run --rm -T --no-deps backup sh /scripts/backup.sh </dev/null; then
        git checkout -qf "$previous"
        echo "The backup failed, so nothing was deployed"
        exit 1
    fi
    if start "$sha"; then
        echo "Running $sha"
        docker images --format '{{.Repository}}:{{.Tag}}' | grep '/intermond:' | grep -v -e "$sha" -e "$previous" |
            xargs -r docker rmi >/dev/null || true
        exit 0
    fi
    docker compose logs --tail 40 web || true
    echo "$sha is not healthy, going back to $previous"
    start "$previous" && echo "Running $previous again"
    exit 1
}

main "$@"
