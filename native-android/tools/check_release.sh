#!/usr/bin/env bash
#
# Checks that both apps have the same version, as one release tag stands for
# both, and what a new one needs before it is released. While the version is the
# same as in COMMIT there is nothing else to check.
#
#   check_release.sh COMMIT    e.g. origin/main
#   check_release.sh --name    only prints the version, e.g. 2.0.0
#   check_release.sh --code    only checks the version code against the tags
#
# The version code has to be higher than that of every other v* tag, betas
# included, so the tags have to be fetched.
#
# Exit code: 0 nothing is missing, 1 something is.

set -euo pipefail
cd "$(dirname "$0")/../.."

readonly GRADLE=native-android/app/build.gradle.kts

# The version in a build.gradle.kts, e.g. 2.0.0+43, whatever spaces, comments and
# line ends are around it.
version() {
  local file name code
  file=$(tr -d '\r')
  name=$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' <<< "$file" | head -n 1)
  code=$(sed -n 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*\([^[:space:]/]*\).*/\1/p' <<< "$file" | head -n 1)
  echo "$name+$code"
}

# The version of the Flutter app in a pubspec.yaml.
flutter_version() {
  tr -d '\r' | sed -n 's/^version:[[:space:]]*\([^[:space:]#]*\).*/\1/p' | head -n 1
}

# The version of a commit, before the first native one that of the Flutter app.
version_of() {
  if git cat-file -e "$1:$GRADLE" 2> /dev/null; then
    git show "$1:$GRADLE" | version
  else
    git show "$1:pubspec.yaml" 2> /dev/null | flutter_version
  fi
}

failed=0
fail() {
  echo "::error::$1"
  failed=1
}

# Play takes each code only once, also if it went to the open test.
check_code() {
  local tag used
  for tag in $(git tag --list 'v*'); do
    [ "$tag" != "v${new%+*}" ] || continue
    used=$(version_of "$tag" || true)
    used=${used#*+}
    if [[ $used =~ ^[0-9]+$ ]] && [ "${new#*+}" -le "$used" ]; then
      fail "The version code ${new#*+} must be higher than $used, which $tag has."
    fi
  done
}

new=$(version < "$GRADLE")
if [ "$1" = --name ]; then
  echo "${new%+*}"
  exit 0
fi
flutter=$(flutter_version < pubspec.yaml)
if [ "$flutter" != "$new" ]; then
  echo "::error::pubspec.yaml has the version $flutter, $GRADLE has $new."
  exit 1
fi
if [ "$1" = --code ]; then
  check_code
  [ "$failed" = 0 ] && echo "The version code ${new#*+} is higher than all before."
  exit "$failed"
fi
old=$(version_of "$1")
if [ "$new" = "$old" ]; then
  echo "The version is still $old."
  exit 0
fi

if ! [[ $new =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?\+[0-9]+$ ]]; then
  fail "The version $new does not look like 2.0.0+43."
  exit 1
fi
code=${new#*+}
old_code=${old#*+}
if ! [[ $old_code =~ ^[0-9]+$ ]]; then
  fail "The version $old of $1 has no number as its code."
  exit 1
fi
if [ "$code" -le "$old_code" ]; then
  fail "The version code $code must be higher than $old_code, Play takes each only once."
fi
check_code

for folder in fastlane/metadata/android/*/; do
  language=$(basename "$folder")
  changelog=${folder}changelogs/$code.txt
  whatsnew=distribution/whatsnew/whatsnew-$language
  if [ ! -s "$whatsnew" ]; then
    fail "$whatsnew is missing."
    continue
  fi
  # Play allows 500 characters, which take at least as many bytes.
  length=$(wc -c < "$whatsnew" | tr -d ' ')
  [ "$length" -le 500 ] || fail "$whatsnew has $length bytes, IzzyOnDroid allows 500."
  # A beta only goes to Play, which does not read the changelogs.
  [[ $new == *-* ]] || cmp -s "$whatsnew" "$changelog" || fail "$changelog is missing or differs from $whatsnew."
done

[ "$failed" = 0 ] && echo "Version $new is ready to be released."
exit "$failed"
