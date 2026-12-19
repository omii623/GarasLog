#!/usr/bin/env bash
# Kiadási PR (develop → master) ellenőrzése. A kiadás címkéjét (vX.Y.Z) a Release Drafter próbafuttatása adja.
# Elbukik, ha nincs címke, ha nem vX.Y.Z alakú, ha nem nagyobb a legutóbbi kiadásnál, ha ilyen címke már
# létezik, vagy ha a versionCode képlete (major·10000 + minor·100 + patch) nem bírja.
# A BODY környezeti változóban kapott jegyzetet (ha van) az összefoglalóba írja előnézetnek.
# Használat: check_release_version.sh <vX.Y.Z>
set -euo pipefail

tag="${1:-}"
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"

fail() {
  echo "::error::$1"
  { echo "### Kiadási verzió: hiba"; echo; echo "$1"; } >> "$summary"
  exit 1
}

[ -n "$tag" ] || fail "A Release Drafter nem adott kiadási címkét. Nézd meg a próbafuttatás naplóját."

# Legutóbbi kiadás: a legmagasabb vX.Y.Z git címke (a build is ebből számol).
last_tag="$(git tag --list 'v*' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -n1 || true)"
last_tag="${last_tag:-v0.0.0}"

[[ "$tag" =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || fail "A kiadás címkéje ($tag) nem vX.Y.Z alakú."
minor="${BASH_REMATCH[2]}"
patch="${BASH_REMATCH[3]}"
if [ "$minor" -ge 100 ] || [ "$patch" -ge 100 ]; then
  fail "A $tag verzióban a minor vagy patch szám 99 fölött van, ezt a versionCode képlete nem kezeli."
fi
if git rev-parse -q --verify "refs/tags/$tag" > /dev/null; then
  fail "A $tag címke már létezik: ez a verzió már ki lett adva."
fi
if [ "$(printf '%s\n%s\n' "$last_tag" "$tag" | sort -V | tail -n1)" != "$tag" ]; then
  fail "A kiadás verziója ($tag) nem nagyobb a legutóbbi kiadásnál ($last_tag)."
fi

{
  echo "### Kiadási verzió: ${last_tag#v} → ${tag#v}"
  echo
  echo "Beolvasztás után a master-re futó „Kiadási jegyzet” elkészíti a **$tag** piszkozatát; azt átnézve „Publish release”: ez hozza létre a címkét, és onnantól a build verziója ${tag#v}."
  echo "A verziólépést a PR-ek címkéi adják (nagy-verzio → major, enhancement → minor, egyébként patch)."
  if [ -n "${BODY:-}" ]; then
    echo
    echo "#### A kiadási jegyzet előnézete"
    echo
    echo "$BODY"
  fi
} >> "$summary"
echo "Rendben: $last_tag → $tag"
