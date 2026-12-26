#!/usr/bin/env bash
# Checks what a new version needs before it is released. Usage:
#   tool/check_release.sh <version of main>, e.g. 1.14.1+41
# Does nothing while the version is that of main.
set -euo pipefail
cd "$(dirname "$0")/.."

strip_version() {
  printf '%s' "$1" | tr -d '\r' | sed -e 's/#.*//' -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//'
}

old=$(strip_version "$1")
new=$(strip_version "$(sed -n 's/^version: *//p' pubspec.yaml | head -n 1)")
if [ "$new" = "$old" ]; then
  echo "The version is still $old."
  exit 0
fi

failed=0
fail() {
  echo "::error::$1"
  failed=1
}

if ! [[ $new =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?\+[0-9]+$ ]]; then
  fail "The version $new does not look like 1.15.0+42."
  exit 1
fi
code=${new#*+}
old_code=${old#*+}
if ! [[ $old_code =~ ^[0-9]+$ ]]; then
  fail "The base version $old does not have a numeric version code."
  exit 1
fi
if [ "$code" -le "$old_code" ]; then
  fail "The version code $code must be higher than $old_code, Play takes each only once."
fi

for folder in fastlane/metadata/android/*/; do
  language=$(basename "$folder")
  changelog=${folder}changelogs/$code.txt
  whatsnew=distribution/whatsnew/whatsnew-$language
  if [ ! -s "$changelog" ]; then
    fail "$changelog is missing."
    continue
  fi
  # Play counts characters, not bytes.
  length=$(LC_ALL=C.UTF-8 wc -m < "$changelog" | tr -d ' ')
  [ "$length" -le 500 ] || fail "$changelog has $length characters, Play allows 500."
  cmp -s "$changelog" "$whatsnew" || fail "$whatsnew differs from $changelog."
done

[ "$failed" = 0 ] && echo "Version $new is ready to be released."
exit "$failed"
