# GarasLog

[Magyar](README.md) | **English**

[![CI](https://github.com/omii623/GarasLog/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/omii623/GarasLog/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/omii623/GarasLog?label=release)](https://github.com/omii623/GarasLog/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)

A personal finance tracker for Android: income, expenses, currency exchange in multiple currencies, recurring transactions,
personal loans and bank loans. (Before version 2.0 it was called cashApp.) **It works offline and your data stays on your
phone**, with no account and no server of its own.

| Light theme | Dark theme |
|:---:|:---:|
| <img src="app/src/test/screenshots/fooldal.png" alt="Home screen, light theme" width="260"> | <img src="app/src/test/screenshots/fooldal_sotet.png" alt="Home screen, dark theme" width="260"> |

The screenshots show the Hungarian interface; the app is also available in English.

## Features

- **Income, expenses, currency exchange**: accounts (wallets) with their own currency, categories and subcategories
- **Multiple currencies**: exchange rates are fetched automatically; you can also enter your own rate for a single transaction
- **Recurring transactions**: you are notified when one is due, but it is **only recorded after you approve it** (you can skip or
  postpone it)
- **Quick entry** (from the release after 2.2.0): add an expense or income from the home screen, using a widget or by
  long-pressing the app icon
- **Widgets** (from the release after 2.3.0): monthly budgets, favorite items, exchange rates, due items and the balance of an account on the home screen
- **Balance check** for one or more accounts: enter how much is really there, and the app calculates the difference and helps you
  settle it
- **Monthly budget** per category, with notifications when you reach the threshold and when you go over
- **Reports**, filtering, search
- **Personal loans** (money you owe or have lent), a **loan calculator** (prepayment, inflation) and **bank loans** with a
  repayment schedule
- **App lock**: a 4–8 digit PIN that can also be unlocked with a fingerprint or face, with automatic locking (off by default)
- **Backup and restore** to a file, optionally encrypted with a password; CSV export
- Hungarian and English, light and dark theme, hidden amounts (also on startup)

Requires **Android 8.0 (API 26)** or later.

## Installation

The APK is on the [Releases](../../releases) page: download it and open it on your phone to install it (you need to allow
installing from unknown sources). A newer version installs over the old one and keeps your data.

Permissions:
- **Internet** – only for fetching exchange rates,
- **Notifications** – for due recurring transactions and budgets (Android 13+ asks for permission).

## Privacy

- **Your data stays on your phone.** The app needs no account, has no server of its own, and contains no analytics, ads, crash
  reporting or other tracking.
- **The network is only used to fetch exchange rates** (see [Exchange rate sources](#exchange-rate-sources)): a simple request to
  the provider for the current rates, without any of your data. Like any web server, the provider sees the IP address the
  request comes from. The request is sent on startup and on the Currencies page; if you place the Exchange rates widget, also
  once a day in the background.
- **Anyone can see your home screen.** By default the widgets therefore show no amounts, only percentages, names and dates. You
  can allow amounts for each widget; with the app lock on, this requires the PIN. If you hide amounts in the app's Settings, the
  widgets do not show them either.
- **Android system backup:** if backup to your Google account is turned on, Android also backs up the app's database and settings
  (and transfers them when you switch phones). This is done by Android, to your own Google account; you can turn it off in the
  phone's settings. The PIN is not included, so you need to set it again on a new phone.
- **App lock** (Settings → Security): when turned on, the app opens with a PIN or biometrics, both on startup and after it has
  been in the background for longer than the time you set (immediately, 1 or 5 minutes). After several wrong PINs you have to
  wait, and the app asks you to confirm again before a backup, a restore, a CSV export or deleting your data. If you forget your
  PIN, you can set a new one using the phone's screen lock; if the phone has no screen lock, the only way in is to delete the
  data. From the release after 2.2.0 you can choose whether quick entry asks for the PIN: without it, only new transactions can
  be added and no balance is shown.
- **Encrypted backup:** the backup file can be encrypted with a password (AES-256). The app does not store the password: if you
  forget it, the file cannot be opened. A backup without a password and the CSV file can be read by anyone who has access to
  them.
- **What the app does not protect:** the app lock protects the interface, **it does not encrypt the database**. Anyone who can
  reach the files of the unlocked phone without going through the app (e.g. on a rooted phone) can read the data too, so the
  phone's own lock still matters. “Hide amounts” only covers the amounts on the screen (e.g. when someone is looking over your
  shoulder).

## Backup

Your data is in one place, on your phone: if the phone is lost or breaks, the data is gone unless you have a backup.

- **Back up:** More → Settings → Export / import → *Save to file*. You can add a password, in which case the file is encrypted.
  This creates a JSON file, which is worth keeping outside the phone too (computer, cloud storage).
- **Restore** (e.g. on a new phone): *Choose backup…* in the same place, with the password if the backup is encrypted. The
  contents of the backup replace the current data. The PIN is not in the backup, so you need to set up the lock again on a new
  phone.
- The **CSV export** is meant for spreadsheets (Excel, Google Sheets) and cannot be restored.
- Android's system backup (see above) is an addition to your own backup, not a replacement for it.

## Development

Kotlin, Jetpack Compose (Material 3), Room, DataStore, WorkManager; MVVM with manual dependency injection (`di/AppContainer`).
The detailed plan is in Hungarian: [terv.md](terv.md). Code comments, commit messages and issues are in Hungarian too.

You need Android Studio (with its bundled JDK), Android SDK 37 and git.

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:installDebug         # install on an emulator / phone
./gradlew -q :app:verzio            # the version calculated by the build
```

The version number is never written by hand: it is calculated from the `vX.Y.Z` git tags (`X.Y.Z` on a tag,
`X.Y.Z-dev.N+hash` after it), so you also need the tags after cloning (`git fetch --tags`).

### Project structure

```
app/src/main/java/io/github/omii623/garaslog/
├── di/              AppContainer: creates the repositories and services (manual DI)
├── data/
│   ├── local/       Room: database, entities, DAOs, initial data, migrations
│   ├── repository/  data access and business operations for the UI
│   ├── remote/      fetching exchange rates
│   ├── backup/      JSON backup / restore, CSV export
│   ├── settings/    settings (DataStore)
│   └── session/     state that only lives while the app is running (e.g. last selected account)
├── domain/          pure Kotlin logic: money, loan calculations, recurrence, reports, budgets
├── notifications/   notifications and the daily background job (WorkManager)
└── ui/              Compose screens and ViewModels by feature, shared components, theme, navigation
app/schemas/         Room schema JSON files (for migration tests, under version control)
app/src/test/        unit and screenshot tests (Robolectric, Roborazzi), reference images
app/src/androidTest/ instrumented tests: DAOs, migrations, repositories, ViewModels, backup
config/detekt/       static analysis configuration and baseline
.maestro/            Maestro UI tests (click-through flows on an emulator, see .maestro/README.md)
.github/             CI, Dependabot, CodeQL, release notes
```

### Tests and checks

```bash
./gradlew :app:ktlintCheck :app:detektDebug   # code style, static analysis
./gradlew :app:verifyRoborazziDebug           # unit tests + screenshot comparison
./gradlew :app:lintDebug                      # Android lint (every warning is an error)
./gradlew :app:connectedDebugAndroidTest      # instrumented tests (needs an emulator; deletes the app's data)
./gradlew :app:recordRoborazziDebug           # re-record the screenshots after an intentional UI change
```

The speed measurement with 1 and 10 years of transactions (3650 and 36,500) is started separately by hand and does not run in CI,
because the timing depends on the device. The result is in logcat (`adb logcat -s GarasLogMeres`). It also deletes the app's data,
so run it on an emulator.

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.meres=true \
  -Pandroid.testInstrumentationRunnerArguments.class=io.github.omii623.garaslog.ui.AccountSpeedMeasurement
```

A database change needs a new version, a migration, a migration test and the schema JSON (`app/schemas`); CI checks this.

### Branches and releases

- Work goes to the `develop` branch through pull requests (squash); CI must be green.
- Release: a `develop` → `master` pull request. The version comes from the labels of the PRs (`enhancement` → minor,
  `nagy-verzio` → major, otherwise patch), and the draft release notes are prepared on the Releases page.

## Exchange rate sources

The app fetches exchange rates from free services that need no key (in this order, if one is unavailable): the
*fawazahmed0 currency-api* (jsDelivr / Cloudflare Pages) and
[Rates By Exchange Rate API](https://www.exchangerate-api.com).

## License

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

The full text is in the [LICENSE](LICENSE) file.
