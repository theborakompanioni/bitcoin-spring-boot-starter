#!/usr/bin/env bash
# Pulls all docker images used by tests, one after another.
#
# Tests run in parallel and would otherwise pull images concurrently on a fresh CI runner, which has been observed
# to fail inside docker ("failed to prepare extraction snapshot ... lease does not exist").
# Images are found by their pinned digest in the sources, e.g. "polarlightning/bitcoind:27.0@sha256:...".
set -euo pipefail

cd "$(dirname "$0")/.."

images="$(git grep -hoE '[a-z0-9.-]+(/[a-z0-9._-]+)+:[A-Za-z0-9._-]+@sha256:[0-9a-f]{64}' -- '*/src/**' | sort -u)"
if [ -z "$images" ]; then
  echo "::error::No docker images found in sources"
  exit 1
fi

for image in $images; do
  for attempt in 1 2 3; do
    echo "Pulling $image (attempt $attempt)"
    if docker pull --quiet "$image"; then
      break
    fi
    if [ "$attempt" -eq 3 ]; then
      echo "::error::Could not pull $image"
      exit 1
    fi
    sleep 10
  done
done
