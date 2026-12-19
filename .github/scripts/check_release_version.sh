#!/usr/bin/env bash
# Kiadási PR (develop → master) ellenőrzése: a Release Drafter piszkozata adja a kiadás verzióját.
# Elbukik, ha nincs piszkozat, ha a címkéje nem vX.Y.Z alakú, ha nem nagyobb a legutóbbi kiadásnál,
# ha ilyen címke már létezik, vagy ha a versionCode képlete (major·10000 + minor·100 + patch) nem bírja.
# Használat: check_release_version.sh <tulajdonos/repó>   (GH_TOKEN kell, a piszkozatokhoz írási joggal)
set -euo pipefail

repo="$1"
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"

fail() {
  echo "::error::$1"
  { echo "### Kiadási verzió: hiba"; echo; echo "$1"; } >> "$summary"
  exit 1
}

# Legutóbbi kiadás: a legmagasabb vX.Y.Z git címke (a build is ebből számol).
last_tag="$(git tag --list 'v*' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -n1 || true)"
last_tag="${last_tag:-v0.0.0}"

drafts="$(gh api "repos/$repo/releases" --paginate --jq '.[] | select(.draft) | [.tag_name, .target_commitish] | @tsv')"
count="$(printf '%s' "$drafts" | grep -c . || true)"
if [ "$count" -eq 0 ]; then
  fail "Nincs kiadási jegyzet piszkozat. A develop-ra futó „Kiadási jegyzet” workflow készíti el; nézd meg, lefutott-e."
fi
if [ "$count" -gt 1 ]; then
  fail "Több kiadási piszkozat is van ($(printf '%s' "$drafts" | cut -f1 | tr '\n' ' ')). Töröld a felesleges piszkozatokat, hogy egyértelmű legyen a verzió."
fi

tag="$(printf '%s' "$drafts" | cut -f1)"
target="$(printf '%s' "$drafts" | cut -f2)"

[[ "$tag" =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || fail "A piszkozat címkéje ($tag) nem vX.Y.Z alakú."
minor="${BASH_REMATCH[2]}"
patch="${BASH_REMATCH[3]}"
if [ "$minor" -ge 100 ] || [ "$patch" -ge 100 ]; then
  fail "A $tag verzióban a minor vagy patch szám 99 fölött van, ezt a versionCode képlete nem kezeli."
fi
if git rev-parse -q --verify "refs/tags/$tag" > /dev/null; then
  fail "A $tag címke már létezik: ez a verzió már ki lett adva."
fi
if [ "$(printf '%s\n%s\n' "$last_tag" "$tag" | sort -V | tail -n1)" != "$tag" ]; then
  fail "A piszkozat verziója ($tag) nem nagyobb a legutóbbi kiadásnál ($last_tag)."
fi
if [ "$target" != "master" ]; then
  fail "A piszkozat célága „$target”, de a kiadás a master ágról készül (.github/release-drafter.yml: commitish)."
fi

{
  echo "### Kiadási verzió: ${last_tag#v} → ${tag#v}"
  echo
  echo "Beolvasztás után a Releases oldalon a **$tag** piszkozatot átnézve „Publish release”: ez hozza létre a címkét a master ágon, és onnantól a build verziója ${tag#v}."
  echo "A verziólépést a develop-ba került PR-ek címkéi adják (nagy-verzio → major, enhancement → minor, egyébként patch)."
} >> "$summary"
echo "Rendben: $last_tag → $tag"
