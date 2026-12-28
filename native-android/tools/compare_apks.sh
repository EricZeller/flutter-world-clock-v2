#!/usr/bin/env bash
#
# Compares two APKs of World Clock v2 and fails when Google Play or
# IzzyOnDroid would complain about NEW as an update of OLD.
#
#   compare_apks.sh [--unreleased] OLD.apk NEW.apk
#
# --unreleased is for a build between two releases, which nobody gets as an
# update: another certificate and the version code of OLD are only warnings.
#
# Exit code: 0 nothing to complain about (warnings are possible), 1 at least
# one FAIL, 2 the comparison could not be made.
#
# Needs ANDROID_HOME (or ANDROID_SDK_ROOT) with build-tools 35 or newer, Java
# for apksigner, and unzip. The rules and their sources: ../docs/STORES.md

set -euo pipefail
export LC_ALL=C

readonly SIZE_LIMIT=10485760
readonly PAGE_SIZE=16384

# The certificate IzzyOnDroid pins as AllowedAPKSigningKeys, which is also the
# upload key of Google Play.
readonly RELEASE_CERT=9ae87f0ce86c9ee8318b56d5636d9d29110100e2e7387da5f2e57d6857090bcc

# Launchers and placed widgets refer to these class names.
readonly KEPT_COMPONENTS='activity de.ericz.worldclockv2.MainActivity
receiver de.ericz.worldclockv2.WorldClockWidgetProvider
receiver de.ericz.worldclockv2.WorldClockListWidgetProvider'

die() {
  echo "compare_apks: $*" >&2
  exit 2
}

update_level=FAIL
if [ "${1:-}" = --unreleased ]; then
  update_level=warn
  shift
fi
[ $# -eq 2 ] || die "usage: compare_apks.sh [--unreleased] OLD.apk NEW.apk"
for apk in "$1" "$2"; do
  [ -f "$apk" ] || die "no such file: $apk"
done

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[ -d "$sdk/build-tools" ] || die "ANDROID_HOME does not point to an SDK with build-tools"
version=$(cd "$sdk/build-tools" && printf '%s\n' * | grep -E '^[0-9]+(\.[0-9]+)*$' | sort -t. -k1,1n -k2,2n -k3,3n | tail -n 1)
[ -n "$version" ] || die "no build-tools in $sdk/build-tools"
[ "${version%%.*}" -ge 35 ] || die "build-tools $version are too old to check the 16 KB alignment"
tools=$sdk/build-tools/$version
for tool in aapt2 apksigner zipalign; do
  [ -x "$tools/$tool" ] || die "missing $tools/$tool"
done
command -v unzip >/dev/null || die "unzip is missing"

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

failures=0
warnings=0

report() {
  printf '%-4s  %-21s %s\n' "$1" "$2" "$3"
  case $1 in
    FAIL) failures=$((failures + 1)) ;;
    warn) warnings=$((warnings + 1)) ;;
  esac
}

show_list() {
  sed "s/^/          $1 /" "$2"
}

# Turns the tree of `aapt2 dump xmltree` into "kind<TAB>value" lines.
flatten_manifest() {
  awk '
    function get(name) { return attr[id[depth], name] }
    function put(kind, value) { printf "%s\t%s\n", kind, value }
    function is_true(value) { return value == "true" || value == "0xffffffff" }
    function leave(   t, parent, guard, value) {
      t = tag[depth]
      parent = tag[depth - 1]
      if (t == "manifest") {
        put("package", get("package"))
        put("versionCode", get("versionCode"))
        put("versionName", get("versionName"))
      } else if (t == "uses-sdk") {
        put("minSdk", get("minSdkVersion"))
        put("targetSdk", get("targetSdkVersion"))
      } else if (t ~ /^uses-permission/) {
        value = get("name")
        if (t != "uses-permission") value = value " (" t ")"
        if (get("maxSdkVersion") != "") value = value " (maxSdkVersion=" get("maxSdkVersion") ")"
        put("permission", value)
      } else if (t == "application") {
        if (is_true(get("debuggable"))) put("flag", "debuggable")
        if (is_true(get("testOnly"))) put("flag", "testOnly")
        if (is_true(get("usesCleartextTraffic"))) put("flag", "usesCleartextTraffic")
      } else if (t == "uses-library" || t == "uses-native-library") {
        put(get("required") == "false" ? "optionalLibrary" : "requiredLibrary", get("name"))
      } else if (parent == "queries") {
        if (t == "intent") put("query", "intent" detail[depth])
        else put("query", t " " get(t == "provider" ? "authorities" : "name"))
      } else if (parent == "intent") {
        value = get("name") get("mimeType") get("scheme")
        if (get("host") != "") value = value "://" get("host")
        detail[depth - 1] = detail[depth - 1] " " t "=" value
      } else if (t ~ /^(activity|activity-alias|service|receiver|provider)$/) {
        if (get("exported") != "" && get("exported") != "false") {
          guard = get("permission")
          if (guard == "") guard = get("readPermission")
          put("exported", t " " get("name") (guard == "" ? "" : " (guarded by " guard ")"))
        }
      }
      depth--
    }
    { match($0, /^ */); indent = RLENGTH }
    $1 == "E:" {
      while (depth && level[depth] >= indent) leave()
      depth++
      level[depth] = indent
      tag[depth] = $2
      id[depth] = ++elements
      detail[depth] = ""
    }
    $1 == "A:" {
      line = substr($0, indent + 4)
      sub(/^http:\/\/schemas\.android\.com\/apk\/res\/android:/, "", line)
      name = line
      sub(/[(=].*/, "", name)
      value = substr(line, index(line, "=") + 1)
      sub(/ \(Raw: .*/, "", value)
      gsub(/^"|"$/, "", value)
      attr[id[depth], name] = value
    }
    END { while (depth) leave() }
  '
}

list_from_manifest() {
  awk -F '\t' -v kind="$2" '$1 == kind { print $2 }' "$tmp/$1.manifest" | sort -u >"$tmp/$1.$2"
}

# An APK without native code runs on every ABI.
list_abis() {
  list_from_badging "$1" '\(alt-\)\{0,1\}native-code' abis
  [ -s "$tmp/$1.abis" ] || printf '%s\n' arm64-v8a armeabi-v7a x86 x86_64 >"$tmp/$1.abis"
}

list_from_badging() {
  sed -n "s/^$2: *//p" "$tmp/$1.badging" | tr ' ' '\n' | tr -d "'" | sed '/^$/d' | sort -u >"$tmp/$1.$3"
}

read_facts() {
  local side=$1 apk=$2 kind
  "$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk" >"$tmp/$side.tree" ||
    die "aapt2 cannot read the manifest of $apk"
  "$tools/aapt2" dump badging "$apk" >"$tmp/$side.badging" || die "aapt2 cannot read $apk"
  flatten_manifest <"$tmp/$side.tree" >"$tmp/$side.manifest"
  for kind in package versionCode versionName minSdk targetSdk permission flag \
    requiredLibrary optionalLibrary query exported; do
    list_from_manifest "$side" "$kind"
  done
  for kind in package versionCode minSdk targetSdk; do
    grep -q . "$tmp/$side.$kind" || die "$apk has no $kind"
  done

  list_from_badging "$side" locales locales
  list_from_badging "$side" supports-screens screens
  list_abis "$side"
  sed -n -e "s/^ *uses-feature: name='\([^']*\)'.*/\1/p" \
    -e "s/^ *uses-gl-es: '\([^']*\)'.*/OpenGL ES \1/p" "$tmp/$side.badging" |
    sort -u >"$tmp/$side.features"
  grep -q . "$tmp/$side.locales" || die "aapt2 lists no locales for $apk"

  "$tools/apksigner" verify --print-certs "$apk" >"$tmp/$side.signature" 2>&1 ||
    die "$apk is unsigned or its signature is invalid: $(head -n 1 "$tmp/$side.signature")"
  sed -n 's/.*certificate SHA-256 digest: *//p' "$tmp/$side.signature" | sort -u >"$tmp/$side.certs"
  grep -q . "$tmp/$side.certs" || die "apksigner prints no certificate for $apk"
}

value() {
  head -n 1 "$tmp/$1.$2"
}

# title, list, level and reason of additions, level and reason of removals
compare_lists() {
  local title=$1 list=$2 added_level=$3 added_why=$4 removed_level=$5 removed_why=$6
  comm -13 "$tmp/old.$list" "$tmp/new.$list" >"$tmp/added"
  comm -23 "$tmp/old.$list" "$tmp/new.$list" >"$tmp/removed"
  if [ ! -s "$tmp/added" ] && [ ! -s "$tmp/removed" ]; then
    report ok "$title" "unchanged ($(grep -c . "$tmp/new.$list" || true))"
    return
  fi
  if [ -s "$tmp/added" ]; then
    report "$added_level" "$title" "added: $added_why"
    show_list + "$tmp/added"
  fi
  if [ -s "$tmp/removed" ]; then
    report "$removed_level" "$title" "removed: $removed_why"
    show_list - "$tmp/removed"
  fi
}

unsigned_at() {
  od -An -v -t "u$3" -j "$2" -N "$3" "$1" | tr -d ' \n'
}

# Prints the ids of the APK Signing Block, which sits right before the central
# directory of the zip file.
signing_block_ids() {
  local apk=$1 hex directory size position end length
  hex=$(tail -c 65557 "$apk" | od -An -v -t x1 | tr -d ' \n' | awk '
    { for (i = length($0) - 43; i > 0; i -= 2)
        if (substr($0, i, 8) == "504b0506") { print substr($0, i + 32, 8); exit } }')
  [ -n "$hex" ] || die "$apk is no zip file"
  directory=$((16#${hex:6:2}${hex:4:2}${hex:2:2}${hex:0:2}))
  [ "$(od -An -v -t x1 -j $((directory - 16)) -N 16 "$apk" | tr -d ' \n')" = 41504b2053696720426c6f636b203432 ] ||
    die "$apk has no APK Signing Block"
  size=$(unsigned_at "$apk" $((directory - 24)) 8)
  position=$((directory - size))
  end=$((directory - 24))
  while [ "$position" -lt "$end" ]; do
    length=$(unsigned_at "$apk" "$position" 8)
    printf '%08x\n' "$(unsigned_at "$apk" $((position + 8)) 4)"
    position=$((position + 8 + length))
  done
}

# Prints "load" for a segment that is not aligned to 16 KB and "relro" for a
# RELRO segment that ends inside a 16 KB page with writable data behind it.
elf_problems() {
  local headers count
  headers=$(unsigned_at "$1" 32 8)
  count=$(unsigned_at "$1" 56 2)
  od -An -v -t u8 -j "$headers" -N $((count * 56)) "$1" | tr -s ' ' '\n' | sed '/^$/d' |
    awk -v page="$PAGE_SIZE" '
      { word[(NR - 1) % 7] = $1 }
      NR % 7 == 0 {
        type = word[0] % 4294967296
        if (type == 1) {
          loads++
          start[loads] = word[2]
          stop[loads] = word[2] + word[5]
          if (word[6] < page || word[6] % page) bad = 1
        }
        if (type == 1685382482) { relro_start = word[2]; relro_stop = word[2] + word[5] }
      }
      END {
        if (bad || !loads) print "load"
        if (relro_stop && relro_stop % page)
          for (i = 1; i <= loads; i++)
            if (relro_start >= start[i] && relro_start < stop[i] && relro_stop < stop[i]) print "relro"
      }'
}

check_native_libraries() {
  local apk=$1 library problems unaligned='' relro='' count=0
  mkdir "$tmp/libs"
  unzip -qq -o "$apk" 'lib/arm64-v8a/*' 'lib/x86_64/*' -d "$tmp/libs" 2>/dev/null || true
  while IFS= read -r library; do
    count=$((count + 1))
    problems=$(elf_problems "$library")
    case $problems in *load*) unaligned="$unaligned ${library#"$tmp/libs/"}" ;; esac
    case $problems in *relro*) relro="$relro ${library#"$tmp/libs/"}" ;; esac
  done < <(find "$tmp/libs" -type f -name '*.so' | sort)

  if [ -n "$unaligned" ]; then
    report FAIL "16 KB pages" "ELF segments not aligned:$unaligned"
  elif ! "$tools/zipalign" -c -P 16 4 "$apk" >/dev/null; then
    report FAIL "16 KB pages" "zipalign -c -P 16 4 fails, an uncompressed library is not aligned in the APK"
  else
    report ok "16 KB pages" "$count 64-bit libraries aligned"
  fi
  if [ -n "$relro" ]; then
    report warn "16 KB pages" "RELRO ends inside a page, may crash on 16 KB devices (whether Play checks it is not documented):$relro"
  fi
}

old_apk=$1
new_apk=$2
read_facts old "$old_apk"
read_facts new "$new_apk"

echo "old: $old_apk ($(value old versionName))"
echo "new: $new_apk ($(value new versionName))"
echo

if [ "$(value old package)" = "$(value new package)" ]; then
  report ok "package" "$(value new package)"
else
  report FAIL "package" "$(value old package) -> $(value new package): a different app"
fi

change="$(value old versionCode) -> $(value new versionCode)"
if [ "$(value new versionCode)" -gt "$(value old versionCode)" ]; then
  report ok "version code" "$change"
elif [ "$(value new versionCode)" -eq "$(value old versionCode)" ]; then
  report "$update_level" "version code" "$change: an update needs a higher one"
else
  report FAIL "version code" "$change: an update needs a higher one"
fi

change="$(value old minSdk) -> $(value new minSdk)"
if [ "$(value new minSdk)" -gt "$(value old minSdk)" ]; then
  report FAIL "minSdk" "$change: drops devices that have the app"
else
  report ok "minSdk" "$change"
fi

change="$(value old targetSdk) -> $(value new targetSdk)"
if [ "$(value new targetSdk)" -lt "$(value old targetSdk)" ]; then
  report FAIL "targetSdk" "$change: must not go down"
elif [ "$(value new targetSdk)" -gt "$(value old targetSdk)" ]; then
  report warn "targetSdk" "$change: allowed, but changes behavior (37: local network permission, widget bitmap limit)"
else
  report ok "targetSdk" "$change"
fi

compare_lists "permissions" permission \
  FAIL "users and both stores see new permissions" \
  info "no store objects, and the native app needs none of those WorkManager brought along"

compare_lists "required features" features \
  FAIL "Play hides the app from devices without them" \
  info "more devices can install the app"

compare_lists "required libraries" requiredLibrary \
  FAIL "devices without them cannot install the app" \
  info "more devices can install the app"

compare_lists "optional libraries" optionalLibrary \
  warn "android:required=\"false\" excludes no device, usually from an AndroidX library" \
  info "nothing to complain about"

compare_lists "queries" query \
  FAIL "the app sees more of the other apps" \
  info "the app sees less of the other apps"

grep ' (guarded by ' "$tmp/new.exported" | grep -vE 'BIND_(ACCESSIBILITY_SERVICE|VPN_SERVICE|INPUT_METHOD)\)$' |
  comm -13 "$tmp/old.exported" - >"$tmp/guarded" || true
echo "$KEPT_COMPONENTS" | sort | comm -12 - "$tmp/new.exported" | comm -13 "$tmp/old.exported" - >"$tmp/widgets"
comm -13 "$tmp/old.exported" "$tmp/new.exported" | comm -23 - "$tmp/guarded" | comm -23 - "$tmp/widgets" >"$tmp/open"
comm -23 "$tmp/old.exported" "$tmp/new.exported" >"$tmp/removed"
if [ -s "$tmp/open" ]; then
  report FAIL "exported components" "added: every app can start them, or IzzyOnDroid screens their type"
  show_list + "$tmp/open"
fi
if [ -s "$tmp/widgets" ]; then
  report info "exported components" "added: Android has to reach the activity and the widgets of the app"
  show_list + "$tmp/widgets"
fi
if [ -s "$tmp/guarded" ]; then
  report warn "exported components" "added: a permission guards them, usually from an AndroidX library"
  show_list + "$tmp/guarded"
fi
if [ -s "$tmp/removed" ]; then
  report info "exported components" "removed: fine unless listed as kept component"
  show_list - "$tmp/removed"
fi
if [ ! -s "$tmp/open" ] && [ ! -s "$tmp/widgets" ] && [ ! -s "$tmp/guarded" ] && [ ! -s "$tmp/removed" ]; then
  report ok "exported components" "unchanged ($(grep -c . "$tmp/new.exported" || true))"
fi

echo "$KEPT_COMPONENTS" | sort | comm -23 - "$tmp/new.exported" >"$tmp/lost"
if [ -s "$tmp/lost" ]; then
  report FAIL "kept components" "missing, not exported or guarded: shortcuts and placed widgets break"
  show_list - "$tmp/lost"
else
  report ok "kept components" "launcher activity and both widget providers"
fi

compare_lists "locales" locales \
  FAIL "check androidResources.localeFilters" \
  FAIL "users lose a language, check androidResources.localeFilters"

compare_lists "screen sizes" screens \
  info "more devices can install the app" \
  FAIL "drops devices that have the app"

compare_lists "ABIs" abis \
  warn "more devices, but IzzyOnDroid picks the APK by \"arm64\" in its file name" \
  FAIL "drops devices that have the app"

for flag in debuggable testOnly usesCleartextTraffic; do
  if ! grep -qx "$flag" "$tmp/new.flag"; then
    report ok "$flag" "not set"
  elif [ "$flag" = usesCleartextTraffic ] && grep -qx "$flag" "$tmp/old.flag"; then
    report warn "$flag" "set, as in the old APK"
  else
    report FAIL "$flag" "set"
  fi
done

signing_block_ids "$new_apk" >"$tmp/new.blocks"
if grep -qx 504b4453 "$tmp/new.blocks"; then
  report FAIL "dependency info" "in the signing block, set dependenciesInfo.includeInApk = false"
else
  report ok "dependency info" "not in the signing block"
fi

vcs_file=META-INF/version-control-info.textproto
if unzip -p "$new_apk" "$vcs_file" >"$tmp/vcs" 2>/dev/null; then
  revision=$(sed -n 's/.*revision: *"\([^"]*\)".*/\1/p' "$tmp/vcs")
  if grep -q NO_SUPPORTED_VCS_FOUND "$tmp/vcs"; then
    report info "VCS info" "$vcs_file names no commit, as always here: the Gradle project is in a subfolder"
  else
    report warn "VCS info" "$vcs_file names ${revision:-no commit}: IzzyOnDroid recommends to keep the file, but it must name the tagged commit"
  fi
else
  report ok "VCS info" "no $vcs_file"
fi

if cmp -s "$tmp/old.certs" "$tmp/new.certs"; then
  report ok "certificate" "same, SHA-256 $(value new certs)"
else
  report "$update_level" "certificate" "differs: Android and both stores reject the update"
  show_list - "$tmp/old.certs"
  show_list + "$tmp/new.certs"
fi
if ! grep -qx "$RELEASE_CERT" "$tmp/new.certs"; then
  report warn "certificate" "not the release key: fine for a local build, but this APK cannot be published"
fi

size=$(($(wc -c <"$new_apk")))
change="$(($(wc -c <"$old_apk"))) -> $size bytes"
if [ "$size" -ge "$SIZE_LIMIT" ]; then
  report FAIL "size" "$change: the limit is below $SIZE_LIMIT"
else
  report ok "size" "$change"
fi

check_native_libraries "$new_apk"

echo
echo "$failures failed, $warnings warnings"
[ "$failures" -eq 0 ]
