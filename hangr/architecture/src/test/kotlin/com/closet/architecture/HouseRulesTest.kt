package com.closet.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The rules in Hangr's CLAUDE.md that a program can check (#324), over every module's shipped and debug
 * code. A rule that needs an exception names it here, with the reason. Lattice has its own, in
 * `lattice/architecture`; the shared Nano code is checked there.
 */
class HouseRulesTest {
    private val files: List<KoFileDeclaration> = Konsist.scopeFromProduction().files
        .filter { it.place.startsWith("hangr/") && !it.place.startsWith("hangr/tools/") }

    private val KoFileDeclaration.place: String get() = projectPath.replace('\\', '/').trimStart('/')

    /** Fails naming each place, so the message says what to fix. */
    private fun assertNone(rule: String, broken: List<String>) = assertTrue(broken.isEmpty(), "$rule\n" + broken.joinToString("\n") { "  $it" })

    /** `file:line: text` for each line of these files that [pattern] matches. */
    private fun List<KoFileDeclaration>.linesWith(pattern: Regex): List<String> = flatMap { file ->
        file.text.lines().withIndex().filter { pattern.containsMatchIn(it.value) }.map { "${file.place}:${it.index + 1}: ${it.value.trim()}" }
    }

    /** Whether this is the file [name] says: its package below `com.closet`, and its name. */
    private fun KoFileDeclaration.isOneOf(names: Set<String>) = names.any { place.endsWith("/com/closet/$it.kt") }

    /** Without this, a rule over files that were never found would pass. */
    @Test fun everyModuleIsRead() {
        val modules = listOf("app", "core/data", "core/ui", "platform/gms", "shared") +
            listOf("chat", "outfits", "recommendations", "settings", "stats", "wardrobe").map { "features/$it" }
        assertEquals(emptyList(), modules.filter { m -> files.none { it.place.startsWith("hangr/$m/src/") } })
    }

    private val readsTheClock = setOf(
        "core/data/time/AppClock", // the clock itself
        "core/data/model/ClothingItemEntity", // the default of a new row's created_at and updated_at
        "core/data/model/OutfitEntities", // the same
    )

    @Test fun onlyAppClockReadsTheSystemClock() {
        val reads = Regex(
            """Clock\.[Ss]ystem|currentSystemDefault\(|currentTimeZone\(|currentTimeMillis\b|""" +
                """\b(Instant|LocalDate|LocalTime|LocalDateTime|ZonedDateTime|OffsetDateTime|Year|YearMonth|MonthDay)\.now\(|""" +
                """ZoneId\.systemDefault|TimeZone\.getDefault|java\.util\.Date\b|Calendar\.getInstance|GregorianCalendar\(|SystemClock\.|""" +
                """NSDate\(\)|NSDate\.(now|date)\b|NSTimeZone\.""",
        )
        assertNone("Read now and today through AppClock:", files.filterNot { it.isOneOf(readsTheClock) }.linesWith(reads))
        val stale = readsTheClock.filter { name -> files.none { it.isOneOf(setOf(name)) && reads.containsMatchIn(it.text) } }
        assertEquals(emptyList(), stale, "These no longer need an exception:")
    }

    private val usesTheDatabase = setOf(
        "backup/BackupRepository", // copies the whole database file into a backup
        "backup/RestoreRepository", // opens and upgrades the database in a backup before it replaces this one
        "debug/FeatureTasks", // debug builds: the Nano lab's rounds over the demo wardrobe
        // Older code that still reads a DAO itself. Nothing new belongs here.
        "features/wardrobe/BatchSegmentationWorker",
        "features/chat/ChatRepository",
        "features/chat/ChatViewModel",
        "features/wardrobe/ColorRedetectWorker",
        "platform/gms/wardrobe/MlKitImageCaptioner",
        "features/chat/PatternChatRouter",
        "features/settings/SettingsViewModel",
    )

    // The rows a query answers with live beside the DAOs, and any screen may show those.
    // A star import counts, because it could bring in either.
    private val databaseUse = Regex(
        """com\.closet\.core\.data\.(\*|dao\.\*|dao\.\w+Dao\b|(ClothingDatabase|getDatabase|builderFor|openOnce|closeAndReset|checkedSchemaVersion)\b)""",
    )

    @Test fun onlyTheDataLayerTouchesTheDatabase() {
        val outside = files.filterNot { it.place.startsWith("hangr/core/data/") }
        assertNone("Go through a repository:", outside.filterNot { it.isOneOf(usesTheDatabase) }.linesWith(databaseUse))
        val stale = usesTheDatabase.filter { name -> outside.none { it.isOneOf(setOf(name)) && databaseUse.containsMatchIn(it.text) } }
        assertEquals(emptyList(), stale, "These no longer need an exception:")
    }

    private val notOverTheDatabase = setOf(
        "AiPreferencesRepository", // settings
        "WeatherPreferencesRepository", // settings
        "ModelDiscoveryRepository", // answers from the internet, in a Result of its own
        "WeatherRepository", // the same
        "StorageRepository", // photo files
    )

    /** The repositories that read and write the wardrobe: a new one counts, until it is named above. */
    private val repositories = files.filter { it.place.startsWith("hangr/core/data/src/") }
        .flatMap { it.classes() }
        .filter { it.name.endsWith("Repository") && it.name !in notOverTheDatabase }

    private val answersWithoutAResult = setOf(
        "ClothingRepository.revectorizeItem", // search only: a failure is logged, and the item's next save writes it again
    )

    @Test fun repositoriesAnswerWithAResultOrAFlow() {
        assertTrue(repositories.size >= 7, "found only ${repositories.map { it.name }}")
        val without = repositories.flatMap { repository ->
            repository.functions(includeNested = false, includeLocal = false)
                .filter { !it.hasPrivateModifier && !it.hasInternalModifier }
                .filter { function ->
                    val type = function.returnType?.text.orEmpty()
                    !type.startsWith("DataResult<") && (function.hasSuspendModifier || !type.startsWith("Flow<"))
                }
                .map { "${repository.name}.${it.name}" }
        }.toSet()
        assertNone("A one-shot call returns a DataResult, an observed read a Flow:", (without - answersWithoutAResult).sorted())
        assertEquals(emptySet(), answersWithoutAResult - without, "These no longer need an exception:")
    }

    /** With it, the compiler fails a caller that ignores the DataResult (`-Xreturn-value-checker`, root build file). */
    @Test fun ignoringARepositoryResultIsACompileError() = assertNone(
        "Mark the class @MustUseReturnValues:",
        repositories.filterNot { it.hasAnnotationWithName("MustUseReturnValues") }.map { it.name },
    )

    /**
     * Release builds log nowhere, which keeps names, chats and keys out of the phone's log. That holds as
     * long as everything goes through Kermit or Timber, and only these two files switch them on.
     */
    @Test fun nothingLogsAroundTheSwitch() {
        assertNone(
            "Log through Kermit (Timber in app and platform/gms), which release builds switch off:",
            files.linesWith(Regex("""\bandroid\.util\.(Log\b|\*)|printStackTrace\(|\bprint(ln)?\(|\bSystem\.(out|err)\b|\bNSLog\(""")),
        )
        assertNone(
            "Only Logging.kt and ClosetApp switch logging on:",
            files.filterNot { it.isOneOf(setOf("core/data/logging/Logging", "ClosetApp")) }.linesWith(Regex("""Timber\.plant|(set|add)LogWriters?\(""")),
        )
        val app = files.single { it.name == "ClosetApp" }.text
        assertTrue(Regex("""if \(BuildConfig\.DEBUG\) \{\s*Timber\.plant\(""").containsMatchIn(app), "Timber is planted in debug builds only")
        assertTrue("configureLogging(BuildFlags(BuildConfig.DEBUG))" in app, "Kermit is told which build this is")
        val logging = files.single { it.name == "Logging" }.text
        assertTrue(Regex("""else \{\s*Logger\.setLogWriters\(emptyList\(\)\)""").containsMatchIn(logging), "release builds have no log writer")
    }

    private val storesLeftOutOfTheBackup = setOf(
        "weather_cache", // holds a location, and is fetched again
    )

    /**
     * A backup holds the whole database file, so a new table is always in it. The settings files are
     * named one by one: a new one that is forgotten would be lost on the next restore, without a word.
     */
    @Test fun everySettingsFileIsInTheBackup() {
        val code = files.map { file -> file to file.text.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") } }
        val opensOneItself = Regex("""PreferenceDataStoreFactory\.|\bpreferencesDataStore\(|getSharedPreferences\(|EncryptedSharedPreferences\.create\(""")
        val openers = setOf(
            "core/data/repository/PreferencesDataStores", // createPreferencesDataStore, which every store goes through
            "core/data/repository/EncryptedKeyStore", // the keys: no backup takes them
        )
        assertNone(
            "Open a settings file with createPreferencesDataStore:",
            code.filterNot { it.first.isOneOf(openers) }.filter { (_, lines) -> lines.any { opensOneItself.containsMatchIn(it) } }.map { it.first.place },
        )
        val opens = code.flatMap { (_, lines) -> lines.filter { "createPreferencesDataStore(" in it && "fun createPreferencesDataStore(" !in it } }
        val constant = Regex("""\b\w+_(PREFS|CACHE)_NAME\b""")
        assertNone("Name the file with a …_PREFS_NAME or …_CACHE_NAME constant, on the same line:", opens.filterNot { constant.containsMatchIn(it) })
        val stores = opens.map { constant.find(it)!!.value }.toSet().map { name ->
            code.firstNotNullOf { (_, lines) -> lines.firstNotNullOfOrNull { Regex("""\bval $name\b.*= "([^"]+)"""").find(it)?.groupValues?.get(1) } }
        }.toSet()
        assertTrue(stores.size >= 4, "found only $stores")
        assertEquals(emptySet(), storesLeftOutOfTheBackup - stores, "These no longer need an exception:")
        val backup = files.single { it.isOneOf(setOf("backup/BackupRepository")) }.text
        val backedUp = Regex("""PREF_STORE_NAMES = listOf\(([^)]*)\)""").find(backup)!!.groupValues[1]
            .split(',').map { it.trim().trim('"') }.filter { it.isNotEmpty() }.toSet()
        assertEquals(stores - storesLeftOutOfTheBackup, backedUp, "Back it up, or name it in storesLeftOutOfTheBackup with the reason")
        val restore = files.single { it.isOneOf(setOf("backup/RestoreSwap")) }.text
        assertTrue("in BackupRepository.PREF_STORE_NAMES" in restore, "a restore puts back what a backup took: one list for both")
    }

    /** Strings, the guide, the README and the changelog (the owner's rule). Not code: a comment is nobody's screen. */
    @Test fun everythingToReadIsAmerican() {
        val root = File(Konsist.projectRootPath)
        val hangr = root.resolve("hangr")
        val words = hangr.walkTopDown().onEnter { it.name !in setOf("build", "superpowers") }.filter { file ->
            val place = file.relativeTo(hangr).invariantSeparatorsPath
            file.name == "strings.xml" || place == "README.md" || place == "CHANGELOG.md" || (place.startsWith("docs/site/") && file.extension == "md")
        }.toList()
        assertTrue(words.size >= 15, "found only ${words.map { it.name }}")
        val british = Regex(
            """licence|colour|favour|flavour|labell|modell(ed|ing)|cancelling|analysing|""" +
                """behaviour|neighbour|honour|judgement|catalogue|dialogue|\bcentre|\bgrey|cancelled|travelling|""" +
                """(organ|recogn|summar|custom|personal|synchron|optim|minim|maxim|normal|initial|apolog|emphas|real|sanit|""" +
                """serial|token|categor|priorit|visual|final|util|general|standard)is(e|es|ed|ing|ation)\b|""" +
                """analyse|whilst|learnt""",
            RegexOption.IGNORE_CASE,
        )
        assertNone(
            "Write it the American way:",
            words.flatMap { file ->
                // Code in backticks and a string's own name keep the names the code has.
                file.readLines().map { it.replace(Regex("`[^`]*`|name=\"[^\"]*\""), "") }.withIndex()
                    .filter { british.containsMatchIn(it.value) }
                    .map { "${file.relativeTo(root).invariantSeparatorsPath}:${it.index + 1}: ${it.value.trim()}" }
            },
        )
    }
}
