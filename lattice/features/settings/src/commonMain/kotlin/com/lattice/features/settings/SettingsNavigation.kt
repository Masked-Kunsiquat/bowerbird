package com.lattice.features.settings

import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.lattice.core.data.daylio.ZipWalker
import com.lattice.core.data.settings.AppearanceSettings
import com.lattice.core.data.settings.OldNamesSettings
import com.lattice.core.data.time.AppClock
import com.lattice.core.ui.platform.NotificationAccess
import com.lattice.features.settings.daylio.DaylioImportDestination
import com.lattice.features.settings.daylio.DaylioImportScreen
import com.lattice.features.settings.encryption.EncryptionPurpose
import com.lattice.features.settings.encryption.EncryptionResult
import com.lattice.features.settings.encryption.EncryptionScreen
import com.lattice.features.settings.faces.MoodFacesScreen
import com.lattice.features.settings.home.SettingsHomeViewModel
import com.lattice.features.settings.licenses.LicenseScreen
import com.lattice.features.settings.licenses.LicenseSource
import com.lattice.features.settings.licenses.LicensesScreen
import com.lattice.features.settings.names.IgnoredNamesScreen
import com.lattice.features.settings.names.NewNameScreen
import com.lattice.features.settings.names.OldNamesScreen
import com.lattice.features.settings.names.PersonOldNamesScreen
import kotlinx.serialization.Serializable
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import shared.ui.navigation.leave

/** The Settings tab. */
@Serializable
object SettingsDestination

/** The tracker board editor. */
@Serializable
object TrackerBoardDestination

/** Reminders (digest and check-in). */
@Serializable
object RemindersDestination

/** The mood face style (#132). */
@Serializable
object MoodFacesDestination

/** People an old entry names without a link (#48). */
@Serializable
object OldNamesDestination

/** The entries that may name one of them, ticked at first where they say [ticked]. */
@Serializable
data class PersonOldNamesDestination(val personId: Long, val ticked: String? = null)

/** A name in the entries that nobody was added for (#419). */
@Serializable
data class NewNameDestination(val name: String)

/** The names that were said to be no people. */
@Serializable
object IgnoredNamesDestination

/** Gemini Nano suggestions. */
@Serializable
object SuggestionsDestination

/** Export and import. [openArrived]: start with restoring the backup that came from another phone. */
@Serializable
data class DataDestination(val openArrived: Boolean = false)

/** A backup came along from another phone: open it, or start without (#195). */
@Serializable
object ArrivedBackupDestination

/** The encryption pages (#195), opened for an [EncryptionPurpose] by its name. */
@Serializable
data class EncryptionDestination(val purpose: String)

/** Where the backup page finds what those pages came to: an [EncryptionResult] by its name, nothing that was typed. */
private const val ENCRYPTION_RESULT = "encryption_result"

/** The open-source licenses (#134). */
@Serializable
object LicensesDestination

/** One library's license texts, by its id in the license list. */
@Serializable
data class LicenseDestination(val id: String)

/**
 * The Settings tab and its pages. [documents] is null where there are no file pickers (export and
 * import are then disabled). [onImportCompleted] runs after the database was replaced; the
 * platform must restart the app there (Android restarts the process). [notifications] is null where
 * there is no permission to ask. [onLabelsAndCategories] opens the people page "Labels & categories" (wired by App).
 */
fun NavGraphBuilder.settingsGraph(
    navController: NavController,
    documents: DocumentActions?,
    onImportCompleted: () -> Unit,
    notifications: NotificationAccess? = null,
    onLabelsAndCategories: () -> Unit = {},
) {
    composable<SettingsDestination> {
        // Read again on each resume: days can pass with the settings unchanged.
        val home = koinViewModel<SettingsHomeViewModel>()
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { home.refresh() }
        // The license list is generated into the Android build; elsewhere the row is hidden.
        val licenses = getKoin().getOrNull<LicenseSource>() != null
        // The mood face choice is stored by the Android app; elsewhere the row is hidden.
        val faces = getKoin().getOrNull<AppearanceSettings>() != null
        // So are the names turned down in old entries.
        val oldNames = getKoin().getOrNull<OldNamesSettings>() != null
        SettingsScreen(
            viewModel = home,
            onTrackerBoard = { navController.navigate(TrackerBoardDestination) },
            onLabelsAndCategories = onLabelsAndCategories,
            onMoodFaces = if (faces) ({ navController.navigate(MoodFacesDestination) }) else null,
            onOldNames = if (oldNames) ({ navController.navigate(OldNamesDestination) }) else null,
            onReminders = { navController.navigate(RemindersDestination) },
            onSuggestions = { navController.navigate(SuggestionsDestination) },
            onData = { navController.navigate(DataDestination()) },
            onLicenses = if (licenses) ({ navController.navigate(LicensesDestination) }) else null,
        )
    }
    composable<RemindersDestination> {
        RemindersScreen(notifications = notifications, onBack = { navController.leave<RemindersDestination>() })
    }
    composable<MoodFacesDestination> {
        MoodFacesScreen(onBack = { navController.leave<MoodFacesDestination>() })
    }
    composable<OldNamesDestination> {
        OldNamesScreen(
            onPerson = { navController.navigate(PersonOldNamesDestination(it)) { launchSingleTop = true } },
            onName = { navController.navigate(NewNameDestination(it)) { launchSingleTop = true } },
            onIgnored = { navController.navigate(IgnoredNamesDestination) { launchSingleTop = true } },
            onBack = { navController.leave<OldNamesDestination>() },
        )
    }
    composable<NewNameDestination> { entry ->
        val name = entry.toRoute<NewNameDestination>().name
        NewNameScreen(
            name = name,
            // In this page's place: Back leads to the list.
            onPerson = {
                // Not once the owner has left: saving may end while this page is on its way out.
                if (navController.currentBackStackEntry?.destination?.hasRoute<NewNameDestination>() == true) {
                    navController.navigate(PersonOldNamesDestination(it, ticked = name)) {
                        launchSingleTop = true
                        popUpTo<NewNameDestination> { inclusive = true }
                    }
                }
            },
            onBack = { navController.leave<NewNameDestination>() },
        )
    }
    composable<IgnoredNamesDestination> {
        IgnoredNamesScreen(onBack = { navController.leave<IgnoredNamesDestination>() })
    }
    composable<PersonOldNamesDestination> { entry ->
        val page = entry.toRoute<PersonOldNamesDestination>()
        PersonOldNamesScreen(page.personId, page.ticked, onBack = { navController.leave<PersonOldNamesDestination>() })
    }
    composable<SuggestionsDestination> {
        SuggestionsScreen(onBack = { navController.leave<SuggestionsDestination>() })
    }
    composable<TrackerBoardDestination> {
        TrackerBoardEditor(onBack = { navController.leave<TrackerBoardDestination>() })
    }
    composable<DataDestination> { entry ->
        val result by entry.savedStateHandle.getStateFlow<String?>(ENCRYPTION_RESULT, null).collectAsStateWithLifecycle()
        // The Daylio import needs a zip reader, bound on Android only.
        val daylio = getKoin().getOrNull<ZipWalker>() != null
        DataScreen(
            documents = documents,
            onImportCompleted = onImportCompleted,
            onBack = { navController.leave<DataDestination>() },
            onDaylioImport = if (daylio) ({ navController.navigate(DaylioImportDestination) }) else null,
            onEncryption = { navController.navigate(EncryptionDestination(it.name)) { launchSingleTop = true } },
            encryptionResult = result?.let(EncryptionResult::valueOf),
            onEncryptionResultShown = { entry.savedStateHandle[ENCRYPTION_RESULT] = null },
            openArrived = entry.toRoute<DataDestination>().openArrived,
        )
    }
    // Part of starting up: it is there at once, not slid in over an empty journal.
    composable<ArrivedBackupDestination>(enterTransition = { EnterTransition.None }) {
        val phoneBackup = getKoin().getOrNull<PhoneBackup>()
        ArrivedBackupScreen(
            phoneBackup = phoneBackup,
            today = koinInject<AppClock>().today(),
            onOpen = { navController.navigate(DataDestination(openArrived = true)) { launchSingleTop = true } },
            onDone = { navController.popBackStack(ArrivedBackupDestination, inclusive = true) },
        )
    }
    composable<EncryptionDestination> { entry ->
        val purpose = EncryptionPurpose.valueOf(entry.toRoute<EncryptionDestination>().purpose)
        EncryptionScreen(
            viewModel = koinViewModel { parametersOf(purpose) },
            onDone = {
                navController.previousBackStackEntry?.savedStateHandle?.set(ENCRYPTION_RESULT, it.name)
                navController.leave<EncryptionDestination>()
            },
            onBack = { navController.leave<EncryptionDestination>() },
        )
    }
    composable<LicensesDestination> {
        LicensesScreen(onOpen = { navController.navigate(LicenseDestination(it)) }, onBack = { navController.leave<LicensesDestination>() })
    }
    composable<LicenseDestination> { entry ->
        LicenseScreen(id = entry.toRoute<LicenseDestination>().id, onBack = { navController.leave<LicenseDestination>() })
    }
    composable<DaylioImportDestination> {
        DaylioImportScreen(
            documents = documents,
            onImportCompleted = onImportCompleted,
            onBack = { navController.leave<DaylioImportDestination>() },
        )
    }
}
