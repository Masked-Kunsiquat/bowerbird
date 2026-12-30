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

    /** Without this, a rule over files that were never found would pass. */
    @Test fun everyModuleIsRead() {
        val modules = listOf("app", "core/data", "core/ui", "platform/gms", "shared") +
            listOf("chat", "outfits", "recommendations", "settings", "stats", "wardrobe").map { "features/$it" }
        assertEquals(emptyList(), modules.filter { m -> files.none { it.place.startsWith("hangr/$m/src/") } })
    }

    private val readsTheClock = setOf(
        "AppClock", // the clock itself
        "ClothingItemEntity", // the default of a new row's created_at and updated_at
        "OutfitEntities", // the same
    )

    @Test fun onlyAppClockReadsTheSystemClock() {
        val reads = Regex(
            """Clock\.System|currentSystemDefault\(\)|currentTimeZone\(\)|System\.currentTimeMillis\(\)|Instant\.now\(\)|LocalDate(Time)?\.now\(\)|""" +
                """java\.util\.Date\(|Calendar\.getInstance|SystemClock\.""",
        )
        assertNone("Read now and today through AppClock:", files.filterNot { it.name in readsTheClock }.linesWith(reads))
    }

    private val usesTheDatabase = setOf(
        "BackupRepository", // copies the whole database file into a backup
        "RestoreRepository", // reads the version a backup may have
        "FeatureTasks", // debug builds: the Nano lab's rounds over the demo wardrobe
        // Older code that still reads a DAO itself. Nothing new belongs here.
        "BatchSegmentationWorker",
        "ChatRepository",
        "ChatViewModel",
        "ColorRedetectWorker",
        "MlKitImageCaptioner",
        "PatternChatRouter",
        "SettingsViewModel",
    )

    // The rows a query answers with live beside the DAOs, and any screen may show those.
    private val databaseImport = Regex("""^import com\.closet\.core\.data\.(ClothingDatabase|dao\.\w+Dao)\b""")

    @Test fun onlyTheDataLayerTouchesTheDatabase() {
        val outside = files.filterNot { it.place.startsWith("hangr/core/data/") }
        assertNone("Go through a repository:", outside.filterNot { it.name in usesTheDatabase }.linesWith(databaseImport))
        val using = outside.filter { file -> file.text.lines().any { databaseImport.containsMatchIn(it) } }.map { it.name }
        assertEquals(emptySet(), usesTheDatabase - using.toSet(), "These no longer need an exception:")
    }

    /** The repositories that read and write the wardrobe. The others keep settings, files or answers from the internet. */
    private val repositories = files.filter { it.place.startsWith("hangr/core/data/src/commonMain/") }
        .flatMap { it.classes() }
        .filter { it.name in setOf("Brand", "Clothing", "Log", "Lookup", "Outfit", "Recommendation", "Stats").map { name -> "${name}Repository" } }

    private val answersWithoutAResult = setOf(
        // Older writes that throw instead; next in #324, with ignored results.
        "LogRepository.insertLog",
        "LogRepository.updateNotesAndCondition",
        "LogRepository.deleteLog",
        "LogRepository.setOotd",
        "LogRepository.clearOotd",
        "ClothingRepository.revectorizeItem", // search only: a failure is logged and tried again later
    )

    @Test fun repositoriesAnswerWithAResultOrAFlow() {
        assertEquals(7, repositories.size, "found ${repositories.map { it.name }}")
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

    /**
     * Release builds log nowhere, which keeps names, chats and keys out of the phone's log. That holds as
     * long as everything goes through Kermit or Timber, and only these two files switch them on.
     */
    @Test fun nothingLogsAroundTheSwitch() {
        assertNone(
            "Log through Kermit (Timber in app and platform/gms), which release builds switch off:",
            files.linesWith(Regex("""\bandroid\.util\.Log\b|printStackTrace\(|\bprintln?\(|\bSystem\.(out|err)\b|\bNSLog\(""")),
        )
        assertNone(
            "Only Logging.kt and ClosetApp switch logging on:",
            files.filterNot { it.name == "Logging" || it.name == "ClosetApp" }.linesWith(Regex("""Timber\.plant|(set|add)LogWriters?\(""")),
        )
        val app = files.single { it.name == "ClosetApp" }.text
        assertTrue(Regex("""if \(BuildConfig\.DEBUG\) \{\s*Timber\.plant\(""").containsMatchIn(app), "Timber is planted in debug builds only")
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
        val named = Regex("""const val \w+_(?:PREFS|CACHE)_NAME = "([a-z_]+)"""")
        val stores = files.flatMap { file -> named.findAll(file.text).map { it.groupValues[1] } }.toSet()
        assertTrue(stores.size >= 4, "found only $stores")
        val opened = Regex("""PreferencesPath\((?:[^()]|\([^()]*\))*?(\w+)\)""")
        val names = files.filter { it.place.contains("KoinModule") }.flatMap { file -> opened.findAll(file.text).map { it.groupValues[1] } }.toSet()
        assertNone(
            "Name a settings file with a …_PREFS_NAME or …_CACHE_NAME constant:",
            names.filterNot {
                it.endsWith("_PREFS_NAME") ||
                    it.endsWith("_CACHE_NAME")
            },
        )
        val backup = files.single { it.name == "BackupRepository" }.text
        val backedUp = Regex("""PREF_STORE_NAMES = listOf\(([^)]*)\)""").find(backup)!!.groupValues[1]
            .split(',').map { it.trim().trim('"') }.toSet()
        assertEquals(stores - storesLeftOutOfTheBackup, backedUp, "Back it up, or name it in storesLeftOutOfTheBackup with the reason")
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
            """licence|colour|favourite|behaviour|neighbour|honour|judgement|catalogue|dialogue|\bcentre|\bgrey|cancelled|travelling|""" +
                """(organ|recogn|summar|custom|personal|synchron|optim|minim|maxim|normal|initial|apolog|emphas|real|sanit)is(e|es|ed|ing|ation)\b|""" +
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
