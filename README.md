# Bowerbird

A small family of Android apps that keep your things on your phone. No account, no ads, no usage tracking.

A bowerbird collects what it likes and arranges it with care. Each app here does that for one part of your life.

| App | What it is | Release | Checks | Docs |
|---|---|---|---|---|
| **[Lattice](lattice/README.md)** | A journal: moods, words, people and trackers | [![Lattice release](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FMasked-Kunsiquat%2Fbowerbird%2Fmain%2Flattice%2FCHANGELOG.md&search=%23%23%20%5C%5B%28%5B0-9.%5D%2B%29%5C%5D&replace=v%241&label=Lattice&color=blue)](https://github.com/Masked-Kunsiquat/bowerbird/releases/latest) | [![Lattice checks](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/ci.yml) | [![Docs](https://img.shields.io/badge/docs-user%20guide-blue)](https://masked-kunsiquat.github.io/bowerbird/lattice/) |
| **[Hangr](hangr/README.md)** | A digital wardrobe: clothes, outfits and what you wore | [![Hangr release](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FMasked-Kunsiquat%2Fbowerbird%2Fmain%2Fhangr%2FCHANGELOG.md&search=%23%23%20%5C%5B%28%5B0-9.%5D%2B%29%5C%5D&replace=v%241&label=Hangr&color=blue)](https://github.com/Masked-Kunsiquat/bowerbird/releases?q=hangr-v&expanded=true) | [![Hangr checks](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/hangr.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/hangr.yml) | [![Docs](https://img.shields.io/badge/docs-user%20guide-blue)](https://masked-kunsiquat.github.io/bowerbird/hangr/) |

Security, all apps: [![CodeQL](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/codeql.yml)

They are separate apps, each with its own data, version and releases. Lattice asks for no internet permission at all. Hangr uses it for the weather, a cloud AI if you set one up, and, in its `full` version, to download Google's on-device models.

## What's where

| Folder | Holds |
|---|---|
| [`lattice/`](lattice/README.md) | Lattice, with its [changelog](lattice/CHANGELOG.md) |
| [`hangr/`](hangr/README.md) | Hangr, with its [changelog](hangr/CHANGELOG.md) |
| `shared/` | Code both apps use: the clock, the result type, the encryption of backups, the look of the screens (theme, components, icons, spacing), and finding and setting up Gemini Nano on the phone |
| `docs/site/` | [Lattice's user guide](https://masked-kunsiquat.github.io/bowerbird/lattice/) |
| `hangr/docs/site/` | [Hangr's user guide](https://masked-kunsiquat.github.io/bowerbird/hangr/) |
| `docs/home/` | [The front page](https://masked-kunsiquat.github.io/bowerbird/) for both guides |
| `tools/` | Scripts for releases, checks and tests |

## Building

Both apps are in one Gradle build, written in Kotlin Multiplatform and Compose Multiplatform. Pick one with `-p`:

```bash
./gradlew -p lattice assembleDebug
./gradlew -p hangr assembleFullDebug
./gradlew -p lattice test               # one app's tests, with shared/
```

A debug build installs beside the real app, with its own data.
