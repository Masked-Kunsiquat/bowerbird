# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

**Hangr (Android)** — a native Android port of the Hangr personal digital wardrobe app. Kotlin, Jetpack Compose, Room/SQLite on-device. Local-first, no accounts, no cloud.

Hangr has shared a repository with Lattice since 2026-12-26, and one Gradle build since 2026-12-28. Run all Gradle commands from the root of the repository, one folder up; paths here are relative to `hangr/`. Lattice's `CLAUDE.md`, one folder up, doesn't apply here, except for how a PR and its CI work.

**User guide** (#332): `hangr/docs/site`, built by Zensical like Lattice's (`hangr/zensical.toml`; preview with `zensical serve -f hangr/zensical.toml`). It goes online with a `hangr-v*` release, beside Lattice's (root `CLAUDE.md`, "Docs site"), and describes that release: a change to what the app does or says updates its page in the same PR. Screenshots show only an invented closet with drawn clothes, never dataset photos or a real wardrobe, and no status bar.

**Older issue numbers:** `#N` in this folder's code, changelog, plans and specs means an issue or PR of the old repository, [closet](https://github.com/Masked-Kunsiquat/closet); in commit messages from before the move it reads `hangr-N`. New issues are in this repository.

**Releases:** push a tag `hangr-v<version>` (`.github/workflows/hangr-release.yml`). `lattice-v*` tags are Lattice's.

**Debug builds are a separate app:** `com.closet.debug`, "Hangr debug" on the launcher, with its own data, so installing one never touches the real wardrobe. `src/debug` has its own `app_name` and `res/xml/shortcuts.xml`; change both copies of the shortcuts together (`DebugShortcutsTest` compares them).

**Git note:** paths in git commands are relative to where you run them: from `hangr/`, `git add CLAUDE.md`, not `git add hangr/CLAUDE.md`.

## Commands

```bash
./gradlew -p hangr assembleDebug          # Build debug APK (all flavors)
./gradlew -p hangr assembleFullDebug      # Build full-flavor debug APK (GMS features)
./gradlew -p hangr assembleFossDebug      # Build FOSS-flavor debug APK (no GMS)
./gradlew -p hangr installFullDebug       # Install full flavor on connected device/emulator
./gradlew -p hangr installFossDebug       # Install FOSS flavor on connected device/emulator
./gradlew -p hangr clean build            # Full clean rebuild
./gradlew spotlessApply                   # Format all Kotlin (ktlint, both apps); run before committing
./gradlew -p hangr lint                   # Lint all modules
./gradlew :hangr:app:lint              # Lint specific module
./gradlew :hangr:features:wardrobe:lint
./gradlew :hangr:core:data:kspAndroidMain        # Run Room KSP (generates the schema in core/data/schemas/)
./gradlew -p hangr test                             # Unit tests (all modules; core/data's `test` runs testAndroidHostTest + jvmTest)
./gradlew -p hangr connectedAndroidTest             # Instrumented tests
./gradlew :hangr:core:data:testAndroidHostTest   # core/data unit tests (Android host)
./gradlew :hangr:core:data:jvmTest               # core/data JVM tests: schema, DAO, repository (no device needed)
./gradlew :hangr:core:data:connectedAndroidDeviceTest   # core/data instrumented tests (database path, existing-install upgrade, bitmap decode color space)
./gradlew :hangr:core:data:compileCommonMainKotlinMetadata  # local stand-in for the iOS compile (CI only)
./gradlew :hangr:core:ui:jvmTest                 # core/ui JVM tests (preferences, Koin module; commonTest runs here too)
./gradlew :hangr:core:ui:compileCommonMainKotlinMetadata  # local stand-in for the iOS compile of core/ui (CI only)
./gradlew :hangr:features:recommendations:scoreboard  # recommendation scoreboard: simulated persona years scored by common-sense checks; report in features/recommendations/build/reports/scoreboard/scoreboard.md
```

`core/data` is a Kotlin Multiplatform module (targets `android`, `jvm`, `iosArm64`, `iosSimulatorArm64`). Its source sets are `commonMain`, `androidMain`, `jvmMain`, `iosMain`, `commonTest`, `jvmTest`, `androidHostTest` and `androidDeviceTest`; it has no `BuildConfig` (the debug flag is `BuildFlags`, bound in `appModule`).

- **`commonMain`:** Room (database, entities, DAOs), the repositories, `ai/*`, the Ktor clients and weather, preferences, `EmbeddingIndex`, the work constants, and the platform interfaces. Nothing platform-specific: no `android.*`, `java.*` or WorkManager imports (`compileCommonMainKotlinMetadata` catches leaks).
- **`androidMain`:** the platform implementations (`EncryptedKeyStore`, `AndroidLocationProvider`, `OnnxEmbeddingEncoder`, the WorkManager schedulers in `androidDataModule`, `WorkInfo.toWorkStatus()`), the workers, the Android database/DataStore builders, and code still built on `Uri`/`Bitmap`/`Context` (`StorageRepository`, `CaptionEnrichmentProvider`, `BitmapUtils`, `toArgbPixels`, `WordPieceTokenizer`).
- **Platform interfaces** (common; Android binds the real one, `jvmDataModule`/`iosDataModule` bind honest stubs): `SecretStore` (`InMemorySecretStore`), `LocationProvider` (`NoLocationProvider`), `EmbeddingEncoder` (`UnavailableEmbeddingEncoder`; `modelVersion` is the stored `model_version`), and `EmbeddingScheduler` / `ImageCompressionScheduler` / `BatchSegmentationScheduler` / `ColorRedetectScheduler` (`NoOp*Scheduler`), and `ShortcutUsageReporter` in `com.closet.core.data.shortcuts` (`NoOpShortcutUsageReporter`; Android binds `AndroidShortcutUsageReporter` in `androidDataModule`). `AppClock` (`com.closet.core.data.time`, a name for the one in `../shared/base`, which Lattice uses too; `SystemAppClock` in production, `FixedAppClock` in tests) is bound in `commonDataModule` on every platform, not one of the per-platform stubs — read now/today through it, never `Clock.System`, `currentTimeZone()`, `currentSystemDefault()`, `System.currentTimeMillis()` or a java.time `now()`. The only exceptions are the entity timestamp defaults (`ClothingItemEntity`, `OutfitEntities`); the house rules fail on a direct read anywhere else. Schedulers expose `workStatus: Flow<WorkStatus?>` — never `WorkInfo` — so feature code reads `WorkStatus`/`WorkState`. Android's `BatchSegmentationScheduler` and `ColorRedetectScheduler` (both flavors; colour extraction needs no GMS) are bound by `wardrobeModule`.
- **Colour extraction:** `com.closet.core.data.color` (commonMain) holds `ColorExtractor` (alpha-mask or border background removal, Oklab k-means, linear-RGB representative hexes), `ColorNamer`, `Oklab` and `ReferenceShade`. Photos are named against the reference shades in `color_shades`, and each tag keeps its measured hex and share. AndroidX Palette is gone, along with `PaletteUtil` and `ColorMatcher`. `./gradlew :hangr:tools:demo-backup:run --args="color-check <datasetDir> [--limit N] [--seed S] [--merge <deltaE>] [--min-share <s>]"` reports extraction accuracy against the demo dataset and a legacy-HSL baseline.
- **Logging:** `core/data` logs with Kermit (`Logger.withTag(...)`), not Timber.

`core/ui` is also a Kotlin/Compose Multiplatform module (targets `android`, `jvm`, `iosArm64`, `iosSimulatorArm64`). Its source sets are `commonMain`, `androidMain`, `jvmMain`, `iosMain`, `commonTest`, `jvmTest` and `androidHostTest`.

- **`commonMain`:** theme, shared components (including `ResErrorSnackbarEffect`), mappers (`asUserMessage`, an error as a `UiText` of `shared/ui`; icon mapping), `PreferencesRepository` and `composeResources`. **`androidMain`:** `androidUiModule`. `jvmMain`/`iosMain` hold their Koin modules. The platform theme is in `shared/ui`.
- **Koin:** `uiModule = commonUiModule + androidUiModule` (androidMain); `jvmUiModule(dataDirectory: File)` and `iosUiModule` build the DataStore themselves. `PreferencesRepository` takes the `named("closet_prefs")` `DataStore<Preferences>`.
- **Platform-neutral helpers:** `com.closet.core.ui.format` holds localized date labels (`formatDayMonthLong`, `formatDateLong`, `formatMonthDay`, `formatMonthYear`, `formatWeekdayDay`, `weekdayNarrow`), `formatCurrency` (the device locale's currency format) and `parseHexColor` (`#RRGGBB`/`#AARRGGBB` to `Color?`) — never `java.time` formatters in common code.
- **Previews:** KMP feature modules (e.g. `features/stats`) have no `debugImplementation`; add `androidx.compose.ui:ui-tooling` through the runtime-only `"androidRuntimeClasspath"(libs.androidx.ui.tooling)` configuration (with the Compose BOM) so `@Preview`s render.

Full verification before a PR:

```bash
./gradlew -p hangr test :hangr:core:data:jvmTest :hangr:core:data:testAndroidHostTest :hangr:core:data:compileCommonMainKotlinMetadata :hangr:core:ui:jvmTest :hangr:core:ui:compileCommonMainKotlinMetadata :hangr:features:stats:jvmTest :hangr:features:stats:compileCommonMainKotlinMetadata :hangr:features:settings:jvmTest :hangr:features:settings:compileCommonMainKotlinMetadata :hangr:features:outfits:jvmTest :hangr:features:outfits:compileCommonMainKotlinMetadata :hangr:features:recommendations:jvmTest :hangr:features:recommendations:scoreboard :hangr:features:recommendations:compileCommonMainKotlinMetadata :hangr:features:chat:jvmTest :hangr:features:chat:compileCommonMainKotlinMetadata :hangr:features:wardrobe:jvmTest :hangr:features:wardrobe:compileCommonMainKotlinMetadata :hangr:shared:jvmTest :hangr:shared:compileCommonMainKotlinMetadata iosCompileCheck lint assembleFullDebug assembleFossDebug
```

CI runs a subset of that on every push to `main` and every PR that changes Hangr, in the repository's `.github/workflows/hangr.yml`: `-p hangr test scoreboard` (`test` includes every KMP module's `jvmTest`; the scoreboard package is excluded from `jvmTest` and runs only under `scoreboard`), `lint`, and `assembleFullDebug assembleFossDebug` on Ubuntu, and `iosCompileCheck` (iOS main and test sources, klib cross-compilation, no linking). Nothing in CI links the `:shared` framework: on a Mac, run `:hangr:shared:linkDebugFrameworkIosSimulatorArm64` when the iOS export changes. The `compileCommonMainKotlinMetadata` tasks run only locally and cover **main** sources only; `iosCompileCheck` (in the command above, and in CI) is the only check that compiles `commonTest` for iOS, which rejects some characters JVM accepts, such as a comma in a backticked test name. Run the full command above before a PR. Instrumented tests don't run in CI; run them on a device.

Unit and instrumented tests exist for the stats feature. Room tests (`FreshInstallSchemaTest`, `StatsDaoTest`, the repository tests) live in `core/data/src/jvmTest/` and run on the JVM against the bundled SQLite driver with `./gradlew :hangr:core:data:jvmTest` (no device needed); run them before any PR that touches the schema. `core/data/src/androidDeviceTest/` keeps only the Android-only checks (`DatabasePathTest`, `ExistingInstallUpgradeTest`, `BitmapDecodeColorSpaceTest`); run `./gradlew :hangr:core:data:connectedAndroidDeviceTest` when changing the database builder or driver.

## Architecture

### Module structure

```
app/                   — Android start-up (Application, MainActivity), flavors, launcher shortcuts, backup/restore
shared/                — KMP/CMP root: `App()` (theme, bottom bar, `NavHost`), `AppShortcut`; iOS framework export
architecture/          — JVM, tests only: the house rules as tests (`HouseRulesTest`); nothing of it ships
core/data/             — Database, DAOs, Repositories, entities, Koin data module
core/ui/               — KMP/CMP module: Material 3 theme, shared Composable components, Compose resources, preferences
features/wardrobe/     — KMP module: Closet screen, item detail, add/edit form, bulk wash, brand management (commonMain UI, ViewModels, routes, navigation and Koin; androidMain previews, the photo processor and shortcut pinner, `BatchSegmentationWorker`, `ColorRedetectWorker`, the `expect` UI hooks' actuals and the `Bitmap`-typed flavor stubs)
features/outfits/      — KMP module: Outfits screen, outfit builder, OOTD journal, wardrobe picker (commonMain UI, ViewModels, routes, navigation and Koin)
features/stats/        — KMP module: Stats tab, its full-list pages, StatsViewModel (commonMain UI, ViewModel and navigation; androidMain previews, Koin module)
features/recommendations/ — KMP module: outfit recommendations (commonMain engine, no AI, UI, ViewModel, navigation and Koin; androidMain previews)
features/settings/     — KMP module: Settings screen, AI settings sub-screen, SettingsViewModel (commonMain UI, ViewModel, navigation and Koin; androidMain previews and the permission / keep-screen-on actuals)
features/chat/         — KMP module: wardrobe chat (commonMain repository, providers, routers, UI, ViewModel, navigation and Koin; androidMain previews)
platform/gms/          — GMS/ML Kit implementations of feature capability interfaces (full flavor only)
../shared/base/               — KMP, shared with Lattice: the clock (`AppClock`, `days()`; package `shared.base.time`) and `DataResult` (`shared.base.result`)
../shared/ui/                 — KMP/CMP, shared with Lattice (#323): `SharedTheme`, the components (`SubPageScaffold`, `ConfirmDialog`, `EmptyState`, cards, status lines; Hangr's screens move to them one group at a time), `leave()`, `AppIcons`, `Spacing`, `StatusColors`, `reducedMotion`, `UiText` (a view model's message; package `shared.ui`; the screens reach it through `core/ui`)
../shared/nano/core/          — KMP, shared with Lattice: `NanoInitializer`, `NanoInitResult`, `NanoSetupProblem`, `OnDeviceAiException` (codes only)
../shared/nano/mlkit/         — Android, shared with Lattice: `MlKitNanoInitializer`, `GenAiErrors` (full flavor only, through platform/gms)
../shared/nano/lab/           — Android, shared with Lattice, full debug builds only: rounds of invented questions against Nano (../tools/nano/README.md)
```

Module dependencies: `app` → `shared` → `features/*` → `core/ui` → `core/data`; `app (full)` → `platform/gms` → `features/*`. `shared/base/`, `shared/ui/` and `shared/nano/` lie at the repository's root and are in both apps: they know neither, and a change there runs both apps' checks. Both apps are in one Gradle build: `settings.gradle.kts`, `gradle.properties` and `gradle/libs.versions.toml` are at the repository's root, Hangr's modules are `:hangr:…`, and commands run from the root. Hangr words its codes in `core/data/ai/OnDeviceAiText.kt` and the settings strings.

### MVVM + Clean Architecture

- **ViewModels** are registered in their module's Koin module with `viewModelOf(::X)` and obtained with `koinViewModel()`. They expose `StateFlow<UiState>` built from `combine()` on repository `Flow`s. Use `SharingStarted.WhileSubscribed(5_000)`.
- **Repositories** over the wardrobe return `DataResult<T>` from one-shot calls (`revectorizeItem` is the exception the tests name) and re-throw `CancellationException`; an observed read returns a `Flow`. Never let raw exceptions escape one. Ignoring the answer is a compile error (`@MustUseReturnValues`, `-Xreturn-value-checker` in the root build file); `val _ = …` says it is meant.
- **House rules as tests** (#324): `architecture/` reads the source of every module that ships with Konsist and fails on a direct clock read, a DAO used outside `core/data`, a wardrobe repository that answers without a `DataResult` or a `Flow` or isn't marked `@MustUseReturnValues`, logging around Kermit and Timber, a settings file missing from the backup, and British spelling in strings, the guide, the README and the changelog. An exception is named in the test with its reason, and the test says when one is no longer needed. Run it with `./gradlew :hangr:architecture:test`.
- **Screens** (Composables ending in `Screen`) collect ViewModel state and pass only lambdas down to child composables.

### Product flavors

Two flavors on the `distribution` dimension. Only `app/` declares flavors; every other module is single-variant.

- **`full`** — includes GMS-backed features (MLKit GenAI Prompt API / Gemini Nano). Use for local dev, GitHub releases, sideload APKs. Android Studio defaults to `fullDebug`.
- **`foss`** — no Google Play Services dependencies. GMS features are stubbed to no-ops. Target: F-Droid distribution.

GMS code lives in `platform/gms` and is bound by its `gmsModule`; the part shared with Lattice (Nano's setup and errors) is in `../shared/nano/mlkit`, which only `platform/gms` depends on. Pure-Kotlin no-op stubs live in each feature's main code (`commonMain` for the KMP features; `features/wardrobe`'s stubs stay in `androidMain` because they are `Bitmap`-typed), bound by a `<feature>NoOpModule` (`chatNoOpModule`, `wardrobeNoOpModule`). `app/src/full` and `app/src/foss` each define `flavorModule` (full includes `gmsModule`; foss includes the two `*NoOpModule`s and binds `UnavailableNanoInitializer`), so the active source set decides the bindings at compile time — no runtime conditionals needed. `"fullImplementation"(project(":hangr:platform:gms"))` in `app/build.gradle.kts` is the only GMS scoping; ML Kit / Play Services deps are declared only in `platform/gms/build.gradle.kts` and, for the Prompt API, `../shared/nano/mlkit/build.gradle.kts`.

### Dependency injection

Koin throughout (`koin-bom` in `gradle/libs.versions.toml`). No annotations, no code generation.

- **One module per Gradle module.** Each module declares a top-level `val <name>Module` in its `di/*KoinModule.kt` (e.g. `dataModule` in `core/data/di/DataKoinModule.kt`, which includes `commonDataModule` (commonMain) and `androidDataModule` (androidMain); `wardrobeModule` in `features/wardrobe/di/WardrobeKoinModule.kt`). `appModule` and `allModules` (every module, in dependency order) live in `app/di/AppKoinModule.kt`.
- **Flavor modules.** A feature exposes each GMS-backed capability as an interface with a no-op stub in its main code (`commonMain`, or `src/main` in a non-KMP module), bound in a `<feature>NoOpModule`. The GMS implementations are bound in `gmsModule` (`platform/gms/di/GmsKoinModule.kt`). `app` picks one set via `flavorModule` (`app/src/full` → `includes(gmsModule)`, `app/src/foss` → `includes(<feature>NoOpModule…)`), listed in `allModules`. Never bind a GMS class outside `platform/gms`, and never include a `*NoOpModule` or `gmsModule` from a feature's main module.
- **Startup.** `ClosetApp.onCreate()` first finishes a restore (`RestoreSwap.finish`), because nothing may have the database, photos or preferences open then. Next comes `startKoin { androidLogger(...); androidContext(this@ClosetApp); workManagerFactory(); modules(allModules) }`, before anything else.
- **Restore.** `RestoreRepository` only unpacks a `.hangr` file, checks it (`checkBackup`) and commits it with one folder rename; `RestoreSwap` moves the files in place at the next start. Every move can be repeated, and `RestoreSwapTest` cuts it off at each step. A new kind of file in the backup needs its move there.
- **Koin access.** Framework classes (`ClosetApp`, `MainActivity`, `BackupForegroundService`) use `by inject()`.
- **ViewModels** are registered with `viewModelOf(::X)` and obtained in Composables with `koinViewModel()` (`org.koin.compose.viewmodel.koinViewModel`). To share a ViewModel with a previous back-stack entry, pass `viewModelStoreOwner = entry`.
- **Workers** are registered with `workerOf(::X)`; their constructors are plain `(context: Context, params: WorkerParameters, …)`. `workManagerFactory()` supplies the factory, so the manifest removes `androidx.work.WorkManagerInitializer` — keep that removal.
- **Scope.** DAOs, repositories and providers are `single`.
- **AI HTTP client.** AI inference calls need 120 s timeouts; everything else uses the bare `HttpClient` (30 s). A class that makes AI calls takes an `AiHttpClient` constructor parameter (`core/data/di/AiHttpClient.kt`), never a bare `HttpClient`, so plain `singleOf` resolution gives it the right client. Both clients are built by `buildHttpClient(engine, ...)` in `commonMain/.../di/HttpClients.kt` (the engine is bound per platform: OkHttp on Android and JVM, Darwin on iOS); add any new secret-bearing header to its `SENSITIVE_HEADERS`.
- **Feature modules in KMP.** A KMP feature module declares its Koin module in commonMain (`features/settings` `settingsModule`) and verifies it with a jvmTest graph `verify()`. `BatchCaptioner` is the common batch half of `CaptionEnrichmentProvider`; JVM and iOS bind `UnavailableNanoInitializer` and `NoOpBatchCaptioner`.
- **Verification.** Every module that declares a Koin module has a `verify()` unit test (`platform/gms` has `GmsKoinTest`), and `app/src/test/.../di/AppKoinGraphTest.kt` verifies the whole graph in both flavors. Add new definitions' dependencies to the module, not to `extraTypes`. The one exception: a module test may whitelist a type bound by a *sibling* module it can't depend on (e.g. `SettingsKoinModuleTest`); `AppKoinGraphTest` has no such whitelist and covers it.

### Database (Room)

- **Room KMP.** `ClothingDatabase`, entities, DAOs, `DatabaseSeeder` and the DAO-only repositories live in `commonMain`; `configureClosetDatabase()` (in `ClothingDatabase.kt`) applies the shared settings: the bundled SQLite driver on every platform, `Dispatchers.IO`, and the `onCreate`/`onOpen` callbacks. Per-platform builders: `ClothingDatabase.getDatabase(context)` / `closeAndReset()` in `androidMain/DatabaseBuilder.android.kt` (companion extensions — import them), `getDatabaseBuilder(file)` in `jvmMain`, `getDatabaseBuilder()` in `iosMain`. Raw SQL goes through `useWriterConnection`/`useReaderConnection` on an `androidx.sqlite.SQLiteConnection`; there is no `openHelper`.
- **File:** `closet.db`, current version **5**. Version 1 is a squashed baseline (the old 1→6 chain was reset on 2026-11-15); `MIGRATION_1_2` (colour v2) is the first real migration, `MIGRATION_2_3` adds `clothing_items.colors_curated`, `MIGRATION_3_4` re-picks ten base colour hexes and makes Navy Cool, and `MIGRATION_4_5` adds the nullable item overrides `warmth_override` and `rain_ready_override`. Every schema change needs a real migration.
- **Initialization order:** `PRAGMA foreign_keys = ON` → create tables → `DatabaseSeeder` seeds lookup data on `onCreate`.
- **Migrations** go in `core/data/src/commonMain/.../migrations/`, take an `SQLiteConnection` (`migrate(connection)`), and are registered with `.addMigrations(...)` in `configureClosetDatabase()`, and tested in `core/data/src/jvmTest/.../MigrationTest.kt` with Room's `MigrationTestHelper`. Never edit an applied migration — add a new one. Room schema JSON is exported to `core/data/schemas/`.
- **Junction tables** (`clothing_item_colors`, `_materials`, `_seasons`, `_occasions`, `_patterns`) use delete-then-insert helpers in `ClothingRepository`. Never append.
- **Computed fields** — `wear_count` (`COUNT(DISTINCT outfit_logs.id)` joined via the `outfit_log_items` snapshot, not the live `outfit_items`; log wears with `LogDao.insertLogAndSnapshot`, including in tests) and `cost_per_wear` (`purchase_price / wear_count`, `null` when wears = 0 or price is null) are never columns; always computed in queries.
- **OOTD partial index** — `one_ootd_per_day` lives in the `onOpen` callback in `configureClosetDatabase()` via `CREATE … IF NOT EXISTS`, **not** `onCreate` or migrations. Room can't represent partial indexes in `@Entity` and crashes if it finds an unexpected index during migration validation.
- Every migration and its test must drop `one_ootd_per_day` first; `AGENTS.md` has the pattern.
- Full migration conventions and checklist: `core/data/src/commonMain/kotlin/com/closet/core/data/migrations/AGENTS.md`.

### Navigation

Type-safe navigation on JetBrains `navigation-compose` (`libs.jetbrains.navigation.compose`, which resolves to androidx 2.9.7 on Android). Destinations are `@Serializable` data classes/objects in each feature's commonMain (backup's are in `app`). Most are registered via extension functions in the feature's `*Navigation.kt`; the wardrobe item screens (`ClosetDestination`, `ClothingDetailDestination`, `AddClothingDestination`, `EditClothingDestination`, `BrandManagementDestination`) are registered directly with `composable<…>` in `shared`'s `App.kt`, so a change to their screen wiring goes there, while their route classes stay in `features/wardrobe`'s `WardrobeNavigation.kt`. The root `NavHost`, bottom bar and theme live in `shared` (`App()`); `app` supplies Android-only destinations (backup) and launcher-shortcut intents through `App`'s parameters.

### Error handling

`DataResult<T>` sealed interface (`Success | Error`, from `../shared/base`) for one-shot repository calls. `AppError` sealed class hierarchy (`DatabaseError`, `ValidationError`, `Unexpected`) for domain errors. ViewModels map errors to UI state; never surface raw exceptions in UI.

### Design system

Material 3, the look shared with Lattice (#323): `ClosetTheme` is `SharedTheme` (`shared/ui`), whose colors come from the wallpaper on Android 12+ and are its default colors before that. Hangr has no colors of its own; to give it some, pass `ThemeColors` (and `dynamicColor = false`) there. Never hardcode colors; use the theme.

**Resources.** Shared drawables and strings live in `core/ui/src/commonMain/composeResources/` and are referenced through the generated `com.closet.core.ui.resources.Res` (e.g. `Res.drawable.ic_icon_sun`, `Res.string.error_unexpected`; import each accessor from `com.closet.core.ui.resources`). Use `org.jetbrains.compose.resources.painterResource`/`stringResource`/`getString` for them; string placeholders are positional (`%1$s`). `core/ui` exposes `components-resources` as `api`. A feature's own strings live in its `composeResources` with an internal generated `Res` (`com.closet.features.<name>.resources`; `features/stats`, `features/settings`, `features/outfits`, `features/recommendations`, `features/chat` and `features/wardrobe`). Shared icons are Material Symbols named `ic_symbol_*` in `core/ui` (e.g. `Res.drawable.ic_symbol_checkroom`); every feature module uses Compose resources (no feature keeps its own Android `R` strings). JVM tests that call Compose resources (`getString`) need a Skiko native runtime: apply `gradle/skiko-jvm-test-runtime.gradle.kts` after the `kotlin { }` block (it adds the host's catalog `skiko-awt-runtime-*` to `jvmTestImplementation`), never the `compose.*` accessors. Launcher shortcut icons are copies in `app/` and `features/wardrobe` `res/drawable/` (the shortcut XMLs reference `@drawable/...`).

### Image handling

Store only **relative paths** in the DB. Copy picked images into app-owned storage via `StorageRepository`, then store the relative path. Reconstruct full URI at display time in the repository/ViewModel layer before passing to Coil 3 (`coil3.compose.AsyncImage`). Common ViewModels resolve paths through `ImagePathResolver` rather than Android `Context`.

### Charts

No chart library: Stats draws its bars itself (`CountBar`, `SegmentedBar`). A list that grows with the wardrobe shows its first `FIRST_ITEMS` rows on Stats and opens the rest as a lazy list on its own page (`StatsListScreens.kt`), so Stats never becomes an endless scroll.

### Logging

Timber only in `app` and `platform/gms`. Debug tree planted in `ClosetApp.onCreate()` under `BuildConfig.DEBUG` only. `core/data` and the KMP features (`features/stats`, `features/settings`, `features/outfits`, `features/recommendations`, `features/chat`, `features/wardrobe`) use Kermit (multiplatform).

### Destructive actions

Every destructive user action (delete item, delete outfit, delete log entry) must be guarded by an `AlertDialog` confirmation. Pattern: local `var showDeleteDialog by remember { mutableStateOf(false) }` → button sets it true → dialog calls the ViewModel. Never call a delete ViewModel function directly from a button click.

### Chat pipeline

`ChatRepository` selects the provider via `ChatAiProviderSelector.current()` on every query, then picks a path. `OutfitAnswerer` and `ChatRouter` are asked before any of that, so their answers need no provider:

- **Outfits.** `OutfitQuestion` reads a plain question for an outfit (occasion, day, weather); any word it doesn't know leaves the question to the assistant. The outfit comes from Hangr's own engine through `OutfitSuggester` (contract in core/data, implemented in recommendations), in every flavor.
- **Tool path.** If the provider implements `ToolCallingChatProvider` and `supportsTools()` is true (checked per query after selection; a throwing `supportsTools()` counts as false), `ToolChatRunner.run(...)` drives the model: at most 4 tool rounds, then a final answer with tools disabled. RAG does not run. The system prompt ends with today's date. The final reply uses the usual JSON contract (`ChatResponseParser`), and the runner drops any `item_id` that did not appear in a tool result during that turn ("item_ids only from tool results"); an `items`/`outfit` reply left with no ids becomes `Text`.
- **Instant answers.** `PatternChatRouter` asks `ChatIntentClassifier` what kind of question it is (a linear layer on the search embeddings, `composeResources/files/chat_intents.bin`; text patterns only where the encoder is missing), then strict rules read the item, date or period. Anything uncertain is `Unrouted`: a wrong instant answer is worse than none. The weights fit one embedding model: a new `MODEL_VERSION` or `ChatIntent` needs `tools/chat-intents/train.py` again.
- **RAG path** (providers without tool support, and the fallback). Queries encode via `EmbeddingEncoder` (`OnnxEmbeddingEncoder` on Android, same model as `EmbeddingWorker`) -> cosine search via `EmbeddingIndex` (top-5) -> fetch `ClothingItemDetail` -> build context block (name, category, colours, materials, `semanticDescription`, `imageCaption`) -> `provider.chat(...)`.

The tool layer lives in `core/data/.../ai/tools/` (`ToolRegistry`, the read-only wardrobe tools, `ToolChatRunner`). Tools are read-only, names are `snake_case`, every tool description must be at most 180 characters, results are compact JSON with item lists capped at 20, and an unknown filter value returns an error with `valid_values`. Plurals and everyday words ("handbags", "wedding") are read through `LookupWords.kt`; a `note` in a result tells the model what the items alone don't show (nothing has every word, or only the wider category matched). `outfits_worn_on` takes `MM-DD` for a date without a year and works out the year itself.

Provider details:

- **Nano** offers tools only when `FUNCTION_CALLING` is available. Availability is persisted as `NanoAvailability` (`READY` / `DOWNLOADING` / `NOT_SUPPORTED` / `FAILED` / `UNKNOWN`) and written by Settings, so opening Settings -> AI refreshes it.
- **Forced tools-off final step:** Nano and Gemini flatten tool history to text; Anthropic keeps `tools` with `tool_choice: none`; OpenAI omits tools.
- **OpenAI-compatible rejection** of tools is remembered per base URL + model, and that message is retried on the RAG path.
- **Malformed arguments** (unparseable, or not a JSON object) carry `ARGS_PARSE_ERROR_KEY`, so the runner returns an error without running the tool. Absent or null arguments mean `{}`.
- **Color matching** in `search_items` uses tagged colors or whole-word mentions in `semanticDescription` / `imageCaption`; each item carries `match: "tagged" | "description"` and tagged matches come first. Basic terms resolve as tagged matches ("blue" covers Navy, Royal Blue, Sky Blue, Denim, Teal; "grey" is treated as "gray"), and item results carry `colors: [{name, share}]` (share omitted when null, shared colours first by descending share).

`CancellationException` must be rethrown at every `getOrElse` / `Result` unwrap point - never swallow it.

### MLKit namespaces

Two distinct MLKit namespaces — do not confuse them. Both are used only from `platform/gms` and `../shared/nano/mlkit` (full flavor); no feature module may import either:
- `com.google.mlkit:genai-*` — AICore-backed GenAI APIs (Gemini Nano Prompt API, Image Description, etc.). Not available on all devices. Full flavor only.
- `com.google.android.gms:play-services-mlkit-*` — traditional Vision ML APIs (Subject Segmentation, Barcode Scanning, etc.). Work on all devices via Play Services. No AICore required.

## Key files

| File | Purpose |
|------|---------|
| `shared/src/commonMain/.../App.kt` | Root `App()` — theme, bottom bar and `NavHost`; all routes registered here |
| `app/src/.../shortcuts/ShortcutActions.kt` | App shortcut constants (IDs, actions, extras) — shared hub for `shortcuts.xml`, `MainActivity` and `ClosetViewModel`; `ShortcutIntents.kt` maps an `Intent` to `AppShortcut` |
| `core/data/src/commonMain/.../ClothingDatabase.kt` | Room DB, `configureClosetDatabase()` (driver, callbacks, migrations), `DatabaseSeeder` invocation |
| `core/data/src/.../dao/ClothingDao.kt` | Clothing queries with `wear_count` join |
| `core/data/src/.../repository/ClothingRepository.kt` | CRUD, junction helpers, `DataResult` wrapping |
| `core/data/src/.../util/AppError.kt` | Domain error hierarchy |
| `core/data/src/.../di/DataKoinModule.kt` | `dataModule` = `commonDataModule` (DAOs, repositories, HTTP clients, weather) + `androidDataModule` (DB, WorkManager, schedulers, workers, OkHttp engine, `OnnxEmbeddingEncoder`, `AndroidLocationProvider`, DataStores, `EncryptedKeyStore`) |
| `app/src/.../di/AppKoinModule.kt` | `appModule` and `allModules` (the list passed to `startKoin`) |
| `gradle/libs.versions.toml` (repository root) | Centralized version catalog (all deps here) |
| `core/data/src/.../migrations/AGENTS.md` | Full migration conventions and checklist |
| `core/data/src/.../dao/StatsDao.kt` | Stats queries (wear counts, breakdowns by category/color/occasion) |
| `features/stats/src/.../StatsViewModel.kt` | Stats state with `StatPeriod` filter |
| `features/chat/src/.../ChatRepository.kt` | Chat entry point (router, then the tool path, or encode → search → context → provider) |
| `core/data/src/commonMain/.../util/EmbeddingIndex.kt` | In-memory FAISS-style flat index; `search(vec, topK)` returns item IDs by cosine similarity |
| `core/data/src/commonMain/.../util/EmbeddingEncoder.kt` | Encoder interface (`HIDDEN_SIZE`, `modelVersion`); Android impl is `androidMain/.../OnnxEmbeddingEncoder.kt` |
| `core/data/src/commonMain/.../worker/EmbeddingWork.kt` | `EmbeddingScheduler` interface + work name constants (`WorkStatus.kt` beside it) |
| `core/data/src/.../repository/AiPreferencesRepository.kt` | Encrypted storage for AI provider keys and model selections |

## What is deferred — do not build

Collage builder, outfit planning for future dates, packing lists, goals/missions, cloud backup.
