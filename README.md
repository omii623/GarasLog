# GarasLog

**Magyar** | [English](README.en.md)

[![CI](https://github.com/omii623/GarasLog/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/omii623/GarasLog/actions/workflows/ci.yml)
[![Legutóbbi kiadás](https://img.shields.io/github/v/release/omii623/GarasLog?label=kiad%C3%A1s)](https://github.com/omii623/GarasLog/releases/latest)
[![Licenc: GPL-3.0](https://img.shields.io/badge/licenc-GPL--3.0-blue.svg)](LICENSE)

Személyes pénzügyi nyilvántartó Android app: bevételek, kiadások, pénzváltás több pénznemben, ismétlődő tételek,
kölcsönök és banki hitelek. (A 2.0 előtti neve cashApp volt.) **Offline működik, az adatok a telefonon vannak**, fiók és saját szerver nélkül.

| Világos téma | Sötét téma |
|:---:|:---:|
| <img src="app/src/test/screenshots/fooldal.png" alt="Főoldal, világos téma" width="260"> | <img src="app/src/test/screenshots/fooldal_sotet.png" alt="Főoldal, sötét téma" width="260"> |

## Funkciók

- **Bevétel, kiadás, pénzváltás**: számlák (pénztárcák) saját pénznemmel, kategóriák és alkategóriák
- **Több pénznem**: árfolyamok automatikus lekérése; egy-egy tételnél saját árfolyam is megadható
- **Ismétlődő tételek**: esedékességkor értesítés, de **könyvelés csak jóváhagyás után** (kihagyható, halasztható)
- **Gyors rögzítés** (a 2.2.0 utáni kiadástól): új kiadás vagy bevétel a kezdőképernyőről, widgettel vagy az app ikonjának
  hosszú nyomásával
- **Widgetek** (a 2.2.0 utáni kiadástól): havi keretek állása, kedvenc tételek, árfolyamok, esedékes tételek és egy számla egyenlege a kezdőképernyőn
- **Egyenleg egyeztetése** egy vagy több számlán: beírod, mennyi van rajta valójában, az app kiszámolja és segít rendezni az
  eltérést
- **Havi költségkeret** kategóriánként, értesítéssel a küszöbnél és túllépéskor
- **Kimutatások**, szűrés, keresés
- **Magánkölcsönök** (tartozások, kölcsönadások), **hitelkalkulátor** (előtörlesztés, infláció) és **banki hitelek** törlesztési
  tervvel
- **Alkalmazászár**: 4–8 jegyű PIN-kód, ujjlenyomattal vagy arccal is feloldható, automatikus zárolással (alapból kikapcsolva)
- **Adatmentés és visszaállítás** fájlba, jelszóval titkosítva is; CSV export
- Magyar és angol nyelv, világos és sötét téma, összegek elrejtése (induláskor is)

Követelmény: **Android 8.0 (API 26)** vagy újabb.

## Telepítés

A kész APK a [Releases](../../releases) oldalon van: letöltés után a telefonon megnyitva telepíthető
(engedélyezni kell az ismeretlen forrásból való telepítést). Az újabb verzió a régi fölé települ, az adatok megmaradnak.

Engedélyek:
- **Internet** – csak az árfolyamok lekéréséhez,
- **Értesítések** – az esedékes ismétlődő tételekhez és a költségkeretekhez (Android 13+ rákérdez).

## Adatvédelem

- **Az adatok a telefonon maradnak.** Az app nem kér fiókot, nincs saját szervere, és nincs benne analitika, reklám,
  hibakövető vagy más követés.
- **Hálózatot csak az árfolyamok lekérése használ** (lásd [Árfolyamok forrása](#árfolyamok-forrása)): egy egyszerű kérés a
  szolgáltatótól az aktuális árfolyamokért, a te adataid nélkül. A szolgáltató – mint minden webszerver – a kérést küldő
  IP-címet látja. A kérés indításkor és a Pénznemek oldalon megy ki; ha kiteszed az Árfolyam widgetet, naponta egyszer a
  háttérben is.
- **A kezdőképernyőt bárki láthatja.** A widgetek ezért alapból nem mutatnak összeget, csak arányt, nevet és dátumot. Összeget
  widgetenként te engedélyezhetsz; bekapcsolt alkalmazászárnál ehhez PIN kell. Ha az appban elrejted az összegeket a
  Beállításokban, a widgeteken sem látszanak.
- **Android rendszermentés:** ha a telefonon be van kapcsolva a Google-fiókba történő biztonsági mentés, az Android az app
  adatbázisát és beállításait is menti (és telefoncserénél átviszi). Ezt az Android végzi, a te Google-fiókodba; kikapcsolni a
  telefon beállításaiban lehet. A PIN-kód ebbe nem kerül bele, az új telefonon újra be kell állítani.
- **Alkalmazászár** (Beállítások → Biztonság): bekapcsolva az app PIN-kóddal vagy biometriával nyílik meg, indításkor és ha a
  beállított időnél (azonnal, 1 vagy 5 perc) tovább volt a háttérben. Több hibás PIN után várni kell, a mentéshez, a
  visszaállításhoz, a CSV exporthoz és az adatok törléséhez pedig újra kéri a megerősítést. Elfelejtett PIN helyett a telefon
  képernyőzárával állítható be új; ha a telefonon nincs képernyőzár, csak az adatok törlése segít. A 2.2.0 utáni kiadástól
  választható, hogy a gyors rögzítés kérjen-e PIN-t: nélküle csak új tétel vehető fel, egyenleg nem látszik.
- **Titkosított mentés:** a mentésfájl jelszóval titkosítható (AES-256). A jelszót az app nem tárolja: ha elfelejted, a fájl nem
  nyitható meg. A jelszó nélküli mentést és a CSV-fájlt bárki elolvashatja, aki hozzáfér.
- **Amit az app nem véd:** az alkalmazászár a felületet védi, **az adatbázist nem titkosítja**. Aki a zárolatlan telefon
  fájljaihoz az appot megkerülve hozzáfér (pl. rootolt telefonon), az adatokat is elolvashatja, ezért a telefon saját zárolása
  továbbra is fontos. Az „Összegek elrejtése” csak elfedi a képernyőn az összegeket (pl. ha valaki a vállad fölött néz).

## Adatmentés

Az adatok egy helyen, a telefonon vannak: ha a telefon elvész vagy tönkremegy, mentés nélkül elvesznek.

- **Mentés:** Továbbiak → Beállítások → Export / import → *Mentés fájlba*. Megadhatsz hozzá jelszót, ekkor a fájl
  titkosított. Egy JSON fájl készül, amit érdemes a telefonon kívül is tárolni (számítógép, felhőtárhely).
- **Visszaállítás** (pl. új telefonon): ugyanott *Mentés kiválasztása…*, titkosított mentésnél a jelszóval. A jelenlegi adatok
  helyére a mentés tartalma kerül. A PIN-kód nincs a mentésben, új telefonon a zárat újra be kell
  állítani.
- A **CSV export** táblázatkezelőhöz való (Excel, Google Táblázatok), abból visszatölteni nem lehet.
- Az Android rendszermentése (lásd fent) kiegészítés, de nem helyettesíti a saját mentést.

## Fejlesztés

Kotlin, Jetpack Compose (Material 3), Room, DataStore, WorkManager; MVVM, kézi függőségkezelés (`di/AppContainer`).
A részletes terv: [terv.md](terv.md).

Kell hozzá: Android Studio (a beépített JDK-val), Android SDK 37, git.

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:installDebug         # telepítés emulátorra / telefonra
./gradlew -q :app:verzio            # a buildből számolt verzió
```

A verziószámot nem kell kézzel írni: a `vX.Y.Z` git címkékből számolódik (címkén `X.Y.Z`, utána `X.Y.Z-dev.N+hash`),
ezért a klónozás után a címkék is kellenek (`git fetch --tags`).

### Projektszerkezet

```
app/src/main/java/io/github/omii623/garaslog/
├── di/              AppContainer: a repositoryk és szolgáltatások létrehozása (kézi DI)
├── data/
│   ├── local/       Room: adatbázis, entitások, DAO-k, kezdő adatok, migrációk
│   ├── repository/  adatelérés és üzleti műveletek a felület felé
│   ├── remote/      árfolyam-lekérés
│   ├── backup/      JSON mentés / visszaállítás, CSV export
│   ├── settings/    beállítások (DataStore)
│   └── session/     csak a futó appra érvényes állapot (pl. utoljára választott számla)
├── domain/          tiszta Kotlin logika: pénz, hitel- és kölcsönszámítás, ismétlődés, kimutatás, költségkeret
├── notifications/   értesítések és a napi háttérfeladat (WorkManager)
└── ui/              Compose képernyők és ViewModelek funkciónként, közös komponensek, téma, navigáció
app/schemas/         Room séma JSON-ok (migrációs tesztekhez, verziókövetve)
app/src/test/        unit és képernyőkép-tesztek (Robolectric, Roborazzi), referencia képek
app/src/androidTest/ műszeres tesztek: DAO-k, migrációk, repositoryk, ViewModelek, mentés
config/detekt/       statikus elemzés beállítása és baseline
.maestro/            Maestro felületi tesztek (végigkattintós flow-k emulátoron, lásd .maestro/README.md)
.github/             CI, Dependabot, CodeQL, kiadási jegyzet
```

### Tesztek és ellenőrzések

```bash
./gradlew :app:ktlintCheck :app:detektDebug   # kódstílus, statikus elemzés
./gradlew :app:verifyRoborazziDebug           # unit tesztek + képernyőkép-összevetés
./gradlew :app:lintDebug                      # Android lint (minden figyelmeztetés hiba)
./gradlew :app:connectedDebugAndroidTest      # műszeres tesztek (emulátor kell; az app adatai törlődnek)
./gradlew :app:recordRoborazziDebug           # képernyőképek újrarögzítése szándékos UI-változásnál
```

Sebességmérés 1 és 10 évnyi (3650 és 36 500) tétellel: külön, kézzel indítható, CI-ben nem fut, mert az idő a készüléktől függ.
Az eredmény a logcatben van (`adb logcat -s GarasLogMeres`). Az app adatai ennél is törlődnek, ezért emulátoron futtasd.

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.meres=true \
  -Pandroid.testInstrumentationRunnerArguments.class=io.github.omii623.garaslog.ui.AccountSpeedMeasurement
```

Adatbázis-változásnál új verzió, migráció, migrációs teszt és a séma JSON (`app/schemas`) is kell – a CI ezt ellenőrzi.

### Ágak és kiadás

- A munka a `develop` ágra megy pull requesttel (squash); a CI-nak zöldnek kell lennie.
- Kiadás: `develop` → `master` pull request. A verziót a PR-ek címkéi adják (`enhancement` → minor, `nagy-verzio` → major,
  egyébként patch), a kiadási jegyzet piszkozata a Releases oldalon készül el.

## Árfolyamok forrása

Az árfolyamokat az app ingyenes, kulcs nélküli szolgáltatásokból kéri le (sorban, ha az egyik nem elérhető):
a *fawazahmed0 currency-api* (jsDelivr / Cloudflare Pages) és a
[Rates By Exchange Rate API](https://www.exchangerate-api.com).

## Licenc

GarasLog – Copyright (C) 2026 omii623

```
This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.
```

Magyarul röviden: a program szabad szoftver, a **GNU General Public License 3-as vagy (választás szerint) bármely későbbi
verziója** szerint terjeszthető és módosítható (GPL-3.0-or-later), **minden garancia nélkül**. Jogilag az angol szöveg és a
[LICENSE](LICENSE) fájl a mérvadó.
