#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
apk=app/build/outputs/apk/release/app-release.apk
dm=app/build/outputs/dexmetadata/release/app-release.dm

[ "$(unzip -Z1 "$dm" | sort | tr '\n' ' ')" = "primary.prof primary.profm " ] || { echo "::error::app-release.dm must hold primary.prof and primary.profm only"; exit 1; }
cmp <(unzip -p "$dm" primary.profm) <(unzip -p "$apk" assets/dexopt/baseline.profm)
