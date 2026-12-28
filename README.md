# Lattice

| App | Release | Checks | Docs |
|---|---|---|---|
| **Lattice**, a journal | [![Lattice release](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FMasked-Kunsiquat%2Flattice%2Fmain%2Flattice%2FCHANGELOG.md&search=%23%23%20%5C%5B%28%5B0-9.%5D%2B%29%5C%5D&replace=v%241&label=Lattice&color=blue)](https://github.com/Masked-Kunsiquat/lattice/releases/latest) | [![Lattice checks](https://github.com/Masked-Kunsiquat/lattice/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/lattice/actions/workflows/ci.yml) | [![Docs](https://img.shields.io/badge/docs-user%20guide-blue)](https://masked-kunsiquat.github.io/lattice/) |
| **[Hangr](hangr/README.md)**, a wardrobe | [![Hangr release](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FMasked-Kunsiquat%2Flattice%2Fmain%2Fhangr%2FCHANGELOG.md&search=%23%23%20%5C%5B%28%5B0-9.%5D%2B%29%5C%5D&replace=v%241&label=Hangr&color=blue)](https://github.com/Masked-Kunsiquat/lattice/releases?q=hangr-v&expanded=true) | [![Hangr checks](https://github.com/Masked-Kunsiquat/lattice/actions/workflows/hangr.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/lattice/actions/workflows/hangr.yml) | [![README](https://img.shields.io/badge/docs-README-blue)](hangr/README.md) |

Security, both apps: [![CodeQL](https://github.com/Masked-Kunsiquat/lattice/actions/workflows/github-code-scanning/codeql/badge.svg)](https://github.com/Masked-Kunsiquat/lattice/actions/workflows/github-code-scanning/codeql)

A local-first Android journal: moods, words, people and trackers. No account, no cloud, no network permission. Everything stays on the phone, encrypted.

**[Read the user guide](https://masked-kunsiquat.github.io/lattice/)**: installing, getting started, backups, privacy and troubleshooting.

## Features

- **Journal**: a timeline of entries, each with any of a mood, energy, trackers, people, text and photos. `@person`, `~place` and `+context` in the text are picked up on save.
- **Checking in**: tap a face and save. Below it is a board of trackers (toggles, counts and values such as hours of sleep), with "Today so far".
- **Search**: entry text, people, mood range, places, contexts, dates and tracker conditions.
- **People**: who you were with and who you mentioned, plus a photo, dates, gift ideas, notes, likes, dislikes and labels, and a daily Today digest.
- **Insights**: what tends to go with better or worse days, worked out on the phone.
- **Photos**: stripped of metadata and stored encrypted.
- **Suggestions**: optional, on supported phones; Gemini Nano runs on the device and suggests details about people from an entry.
- **Backups**: zip export and import, daily automatic backups to a folder you choose, encrypted with a password if you like, and import from Daylio.

## Privacy

- The database is SQLCipher, with its key wrapped by the Android Keystore.
- Each photo file is encrypted with AES-256-GCM.
- The APK requests no `INTERNET` permission, and CI checks that it doesn't.
- Android's own backup and phone-to-phone transfer get nothing but encrypted backups, and only once you turn encryption on.

## Tech stack

Kotlin Multiplatform and Compose Multiplatform (Android today; JVM and iOS compile in CI), Room KMP with SQLCipher, Koin, Kermit, Coil, WorkManager and ML Kit GenAI (Gemini Nano).

```
lattice/app/                Android entry point, workers, ML Kit
lattice/shared/             App() and navigation
lattice/core/data           database, repositories, backup, search, insights, Daylio import
lattice/core/ui             theme and shared components
lattice/core/ai             what suggestions ask, and how answers are checked
shared/nano/                finding and setting up Gemini Nano, shared with Hangr
lattice/core/sample         debug-only sample data
lattice/features/journal    timeline, entry form, search, photos
lattice/features/people     people, Today digest
lattice/features/insights   the Insights tab
lattice/features/settings   settings, reminders, data
```

[`hangr/`](hangr/README.md) is another app, a digital wardrobe, that shares this repository, its build and the code in `shared/`, but not the data.

## Building

```bash
./gradlew -p lattice assembleDebug    # debug build: com.lattice.debug, a separate app with its own data
./gradlew -p lattice test             # JVM and Android host tests
```

Release builds are signed by `tools/build-release.sh` locally, and by `release.yml` when a `v*` tag is pushed to `main`. See [CHANGELOG.md](lattice/CHANGELOG.md) for releases.
