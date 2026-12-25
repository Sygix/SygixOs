#!/usr/bin/env bash
set -euo pipefail

scope_of() {
  local path scope=''
  while IFS= read -r -d '' path; do
    case "$path" in
      openspec/* | .github/ISSUE_TEMPLATE/* | .github/assets/*) ;;
      app/src/main/java/* | app/src/main/res/* | app/src/test/*) [ "$scope" = full ] || scope=code ;;
      */*) scope=full ;;
      *.md) ;;
      *) scope=full ;;
    esac
    scope=${scope:-docs}
  done
  echo "${scope:-full}"
}

git diff -z --name-only --no-renames "$1...${2:-HEAD}" | scope_of
