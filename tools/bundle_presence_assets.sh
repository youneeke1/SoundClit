#!/usr/bin/env bash
# Разложить модуль Discord Rich Presence по assets и собрать каталог (без Python).
set -euo pipefail
cd "$(dirname "$0")/.."

BUNDLE=distribution/SoundCloud-Discord.zip
OUT=app/src/discord/assets/discord
CATALOG=app/src/main/assets/discord-presence.json
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

mkdir -p "$OUT"
rm -f "$OUT"/*.zip
unzip -q -o "$BUNDLE" -d "$TMP"

ENTRIES=""
for path in "$TMP"/*.zip; do
  abi=$(basename "$path" .zip)
  cp "$path" "$OUT/$abi.zip"
  mkdir -p "$TMP/$abi"
  unzip -q -o "$path" -d "$TMP/$abi"
  files=$( {
    for f in presence.jar libdiscord_partner_sdk.so libscd_presence.so NOTICE.txt; do
      [ -f "$TMP/$abi/$f" ] || { echo "missing $f in $abi" >&2; exit 1; }
      printf '%s\n' "$f $(stat -c %s "$TMP/$abi/$f") $(sha256sum "$TMP/$abi/$f" | cut -d' ' -f1)"
    done
  } )
  entries+="$abi|$(stat -c %s "$OUT/$abi.zip")|$(sha256sum "$OUT/$abi.zip" | cut -d' ' -f1)|$(echo "$files" | tr '\n' ';')"$'\n'
done

printf '%s' "$entries" > "$TMP/entries.txt"
bun tools/presence-catalog.ts "$TMP/entries.txt" > "$CATALOG"
echo "catalog: $(grep -c 'sha256' "$CATALOG") digests, assets: $(ls "$OUT" | wc -l) zips"
