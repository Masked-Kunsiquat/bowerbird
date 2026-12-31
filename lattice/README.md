# Lattice

[![Lattice release](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FMasked-Kunsiquat%2Fbowerbird%2Fmain%2Flattice%2FCHANGELOG.md&search=%23%23%20%5C%5B%28%5B0-9.%5D%2B%29%5C%5D&replace=v%241&label=Lattice&color=blue)](https://github.com/Masked-Kunsiquat/bowerbird/releases/latest) [![Lattice checks](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/ci.yml) [![Docs](https://img.shields.io/badge/docs-user%20guide-blue)](https://masked-kunsiquat.github.io/bowerbird/lattice/)

A local-first Android journal: moods, words, people and trackers. No account, no cloud, no network permission. Everything stays on the phone, encrypted.

**[Read the user guide](https://masked-kunsiquat.github.io/bowerbird/lattice/)**: installing, getting started, backups, privacy and troubleshooting.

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
app/                Android entry point, workers, ML Kit
shared/             App() and navigation
core/data           database, repositories, backup, search, insights, Daylio import
core/ui             theme and shared components
core/ai             what suggestions ask, and how answers are checked
../shared/base/     the clock and the result type, shared with Hangr
../shared/backup/   encrypted backups: the lock, its settings and its file
../shared/ui/       the look of the screens (theme, components, icons, spacing), for both apps
../shared/nano/     finding and setting up Gemini Nano, shared with Hangr
core/sample         debug-only sample data
features/journal    timeline, entry form, search, photos
features/people     people, Today digest
features/insights   the Insights tab
features/settings   settings, reminders, data
```

## Building

Run these from the root of the repository:

```bash
./gradlew -p lattice assembleDebug    # debug build: com.lattice.debug, a separate app with its own data
./gradlew -p lattice test             # JVM and Android host tests
```

Release builds are signed by `tools/build-release.sh` locally, and by `release.yml` when a `lattice-v*` tag is pushed to `main`. See [CHANGELOG.md](CHANGELOG.md) for releases.
