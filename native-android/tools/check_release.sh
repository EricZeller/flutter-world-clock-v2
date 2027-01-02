#!/usr/bin/env bash
#
# Checks what a new version of the native app needs before it is released, and
# does nothing while the version is the same as in COMMIT.
#
#   check_release.sh COMMIT, e.g. origin/main
#
# Exit code: 0 nothing is missing, 1 something is.

set -euo pipefail
cd "$(dirname "$0")/../.."

readonly GRADLE=native-android/app/build.gradle.kts

# The version in a build.gradle.kts, e.g. 2.0.0+42.
version() {
  local file
  file=$(cat)
  echo "$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' <<< "$file")+$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' <<< "$file")"
}

new=$(version < "$GRADLE")
if git cat-file -e "$1:$GRADLE" 2> /dev/null; then
  old=$(git show "$1:$GRADLE" | version)
else
  # Before the first native version there is only that of the Flutter app.
  old=$(git show "$1:pubspec.yaml" | sed -n 's/^version: *//p')
fi
if [ "$new" = "$old" ]; then
  echo "The version is still $old."
  exit 0
fi

failed=0
fail() {
  echo "::error::$1"
  failed=1
}

code=${new#*+}
if ! [[ $new =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?\+[0-9]+$ ]]; then
  fail "The version $new does not look like 2.0.0+42."
elif [ "$code" -le "${old#*+}" ]; then
  fail "The version code $code must be higher than ${old#*+}, Play takes each only once."
fi

for folder in fastlane/metadata/android/*/; do
  language=$(basename "$folder")
  changelog=${folder}changelogs/$code.txt
  whatsnew=distribution/whatsnew/whatsnew-$language
  if [ ! -s "$changelog" ]; then
    fail "$changelog is missing."
    continue
  fi
  # Play allows 500 characters, which take at least as many bytes.
  length=$(wc -c < "$changelog" | tr -d ' ')
  [ "$length" -le 500 ] || fail "$changelog has $length bytes, IzzyOnDroid allows 500."
  cmp -s "$changelog" "$whatsnew" || fail "$whatsnew differs from $changelog."
done

[ "$failed" = 0 ] && echo "Version $new is ready to be released."
exit "$failed"
