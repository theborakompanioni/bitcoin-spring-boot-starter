#!/usr/bin/env bash
# Updates dependency locks and verification metadata.
#
# `--export-keys` exports every key of the local Gradle key cache into the keyring (including keys of
# unrelated projects), hence only keys referenced by verification-metadata.xml are kept.
#
# Additional arguments are passed to gradle, e.g. `--refresh-keys`.
set -euo pipefail

cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

cp gradle/verification-keyring.keys "$tmp/keyring-before.keys"
./gradlew dependencies buildEnvironment --write-locks --write-verification-metadata pgp,sha256 --export-keys -q "$@"
cp gradle/verification-keyring.keys "$tmp/keyring-exported.keys"
python3 -I gradle/filter-verification-keyring.py \
  "$tmp/keyring-before.keys" "$tmp/keyring-exported.keys" gradle/verification-metadata.xml gradle/verification-keyring.keys
rm -f gradle/verification-keyring.gpg
