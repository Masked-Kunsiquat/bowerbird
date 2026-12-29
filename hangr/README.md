# Hangr

[![Hangr release](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FMasked-Kunsiquat%2Fbowerbird%2Fmain%2Fhangr%2FCHANGELOG.md&search=%23%23%20%5C%5B%28%5B0-9.%5D%2B%29%5C%5D&replace=v%241&label=Hangr&color=blue)](https://github.com/Masked-Kunsiquat/bowerbird/releases?q=hangr-v&expanded=true) [![Hangr checks](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/hangr.yml/badge.svg?branch=main)](https://github.com/Masked-Kunsiquat/bowerbird/actions/workflows/hangr.yml)

A native Android personal digital wardrobe app. Built with Kotlin and Jetpack Compose, emphasizing a local-first, privacy-focused experience.

**[Read the user guide](https://masked-kunsiquat.github.io/bowerbird/hangr/)**: installing, getting started, backups, privacy and troubleshooting.

## Features

- **Digital Wardrobe**: Manage your clothing items with detailed metadata (colors, materials, seasons, etc.).
- **Outfit Builder**: Create and save outfits from your wardrobe.
- **OOTD Journal**: Log your daily outfits and track wear history.
- **Statistics**: Insightful breakdowns of your wardrobe usage, costs, and habits.
- **Outfit Suggestions**: Worked out on your phone, without AI, from the weather, the occasion and what you wear. Each says why it was chosen, and one tap logs it as today's outfit.
- **Assistant**: Ask about your wardrobe or what to wear. Counts, dates and outfits are answered on the phone at once; for the rest you can use Gemini Nano or a cloud AI.
- **Privacy First**: No accounts, no sync of its own, no telemetry. Your data stays on your phone in a Room/SQLite database, unless you turn on the weather or a cloud AI provider. If Android's own backup is on for your phone, it can also copy your wardrobe, without API keys, to your Google account. The `full` flavor uses Google's ML Kit on the phone, with its usage reports removed; it downloads its models from Google.

## Install

Download an APK from [the releases](https://github.com/Masked-Kunsiquat/bowerbird/releases?q=hangr-v&expanded=true) (tags `hangr-v*`): `full`, or `foss` without anything from Google. It updates an older Hangr in place; export a backup first. Versions up to 0.10.0 are in [the old repository](https://github.com/Masked-Kunsiquat/closet/releases).

## Architecture & Tech Stack

The project follows **MVVM + Clean Architecture** principles and is modularized by feature.

- **Language**: [Kotlin](https://kotlinlang.org/)
- **UI Framework**: [Jetpack Compose](https://developer.android.com/jetpack/compose) with Material 3
- **Dependency Injection**: [Koin](https://insert-koin.io/)
- **Database**: [Room](https://developer.android.com/training/data-storage/room)
- **Navigation**: [Type-safe Compose Navigation](https://developer.android.com/guide/navigation/design/type-safety)
- **Image Loading**: [Coil](https://coil-kt.github.io/coil/)
- **Charts**: [Vico](https://patrykandpatrick.com/vico/)
- **Logging**: [Kermit](https://github.com/touchlab/Kermit), and [Timber](https://github.com/JakeWharton/timber) in the Android app

### Module Structure

Hangr lives in the `hangr/` folder of the Lattice repository, and builds from the root of the repository.

- `:hangr:app`: Application entry point and navigation graph.
- `:hangr:core:data`: Database, repositories, entities, and data models.
- `:hangr:core:ui`: Shared design system, theme, and reusable UI components.
- `:hangr:features:wardrobe`: Wardrobe management and item details.
- `:hangr:features:outfits`: Outfit creation and daily logging.
- `:hangr:features:stats`: Wardrobe analytics and statistics.
- `:hangr:features:recommendations`: Outfit suggestions.
- `:hangr:features:settings`: App configuration and AI provider management.
- `:hangr:features:chat`: RAG-based wardrobe chat with intent routing.

## Product Flavors

The app supports two distribution flavors:
- **`full`**: Includes Google Mobile Services (GMS) features like Gemini Nano (via AICore).
- **`foss`**: Completely free of GMS dependencies, suitable for F-Droid distribution. AI features are stubbed or restricted to non-GMS providers.

## Getting Started

### Prerequisites
- A recent Android Studio
- Android SDK 37
- JDK 17

### Building

Run all Gradle commands from the root of the repository.

```bash
./gradlew -p hangr assembleFullDebug   # full-flavor debug APK
./gradlew -p hangr assembleFossDebug   # FOSS-flavor debug APK
./gradlew -p hangr test                # unit tests
```

### Database Migrations

Database migrations are strictly tracked. If you modify the schema, follow the checklist in `core/data/src/commonMain/kotlin/com/closet/core/data/migrations/AGENTS.md` and run migration tests:

```bash
./gradlew -p hangr connectedAndroidTest
```

## Contributing

Refer to `CLAUDE.md` for development guidelines, coding standards, and architectural patterns.