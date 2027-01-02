package com.lattice.shared

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.NavOptions
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navOptions
import com.lattice.core.data.mood.MoodFaceStyle
import com.lattice.core.ui.components.ProvidePersonPhotos
import com.lattice.core.ui.photos.LocalPhotoPicker
import com.lattice.core.ui.photos.PhotoPicker
import com.lattice.core.ui.platform.NotificationAccess
import com.lattice.core.ui.platform.systemUses24HourClock
import com.lattice.core.ui.text.LocalUses24HourClock
import com.lattice.core.ui.theme.LatticeTheme
import com.lattice.features.insights.InsightsDestination
import com.lattice.features.insights.insightsScreen
import com.lattice.features.journal.EntryDestination
import com.lattice.features.journal.EntryFormDestination
import com.lattice.features.journal.SearchDestination
import com.lattice.features.journal.TimelineDestination
import com.lattice.features.journal.entryFormScreen
import com.lattice.features.journal.entryScreen
import com.lattice.features.journal.leaveMoreFilters
import com.lattice.features.journal.leavePhotoViewer
import com.lattice.features.journal.moreFiltersScreen
import com.lattice.features.journal.navigateToCheckIn
import com.lattice.features.journal.onFormDeleted
import com.lattice.features.journal.onFormSaved
import com.lattice.features.journal.openEditor
import com.lattice.features.journal.openMoreFilters
import com.lattice.features.journal.openPhotoViewer
import com.lattice.features.journal.openSearch
import com.lattice.features.journal.photoViewerScreen
import com.lattice.features.journal.returnMoreFilters
import com.lattice.features.journal.returnPickedPeople
import com.lattice.features.journal.searchScreen
import com.lattice.features.journal.timelineScreen
import com.lattice.features.people.LabelsAndCategoriesDestination
import com.lattice.features.people.PeopleDestination
import com.lattice.features.people.PersonDestination
import com.lattice.features.people.TodayDestination
import com.lattice.features.people.openPeoplePicker
import com.lattice.features.people.peopleGraph
import com.lattice.features.settings.ArrivedBackupDestination
import com.lattice.features.settings.DocumentActions
import com.lattice.features.settings.PersonOldNamesDestination
import com.lattice.features.settings.PhotoRecoveryNoticeDialog
import com.lattice.features.settings.SettingsDestination
import com.lattice.features.settings.faces.rememberMoodFaceStyle
import com.lattice.features.settings.settingsGraph
import com.lattice.shared.resources.Res
import com.lattice.shared.resources.tab_insights
import com.lattice.shared.resources.tab_journal
import com.lattice.shared.resources.tab_people
import com.lattice.shared.resources.tab_settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource
import shared.ui.icons.AppIcons
import shared.ui.navigation.LocalTabTaps
import shared.ui.navigation.TabTaps
import shared.ui.navigation.leave

/**
 * The shared root: theme, a [Scaffold] with the bottom bar (shown on top-level tabs only) and the
 * [NavHost]. [pendingShortcut] is routed once and then [onShortcutConsumed] clears it.
 *
 * Platform-only behavior comes in as parameters: [documents] are the file pickers for export and
 * import (null disables them), and [onImportCompleted] runs after an import replaced the
 * database; the platform must restart the app there so no stale database handle survives.
 * [photoPicker] is the platform photo picker for the entry form (null hides "Add photos").
 * [backupArrived] opens the page about a backup that came along from another phone (#195), above the timeline.
 * [initialMoodFaces] is the stored mood face style, read before the first draw so the app never flicks from one style to another.
 */
@Composable
fun App(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    pendingShortcut: StateFlow<ShortcutRequest?> = MutableStateFlow(null),
    onShortcutConsumed: () -> Unit = {},
    documents: DocumentActions? = null,
    onImportCompleted: () -> Unit = {},
    notifications: NotificationAccess? = null,
    photoPicker: PhotoPicker? = null,
    initialMoodFaces: MoodFaceStyle = MoodFaceStyle.DEFAULT,
    backupArrived: Boolean = false,
) {
    LatticeTheme(moodFaces = rememberMoodFaceStyle(initialMoodFaces)) {
        var askAboutBackup by rememberSaveable { mutableStateOf(backupArrived) }
        LaunchedEffect(Unit) {
            if (askAboutBackup) navController.navigate(ArrivedBackupDestination) { launchSingleTop = true }
            askAboutBackup = false
        }

        // A shortcut waits until that is answered: what it opens would cover the question, or a restore.
        val entry by navController.currentBackStackEntryAsState()
        val answered = remember(entry, askAboutBackup) {
            !askAboutBackup && runCatching { navController.getBackStackEntry(ArrivedBackupDestination) }.isFailure
        }
        val request by pendingShortcut.collectAsStateWithLifecycle()
        LaunchedEffect(request, answered) {
            val r = request?.takeIf { answered } ?: return@LaunchedEffect
            when (r.shortcut) {
                AppShortcut.CHECK_IN -> navController.navigateToCheckIn()
                AppShortcut.TODAY -> navController.navigate(TodayDestination) { launchSingleTop = true }
            }
            onShortcutConsumed()
        }

        // Start-up photo recovery that could not finish an import is said once, on any screen.
        PhotoRecoveryNoticeDialog()

        val backStack by navController.currentBackStackEntryAsState()
        val destination = backStack?.destination
        val tabTaps = remember { TabTaps() }
        val onJournalTab = destination?.hasRoute(TimelineDestination::class) == true
        val onPeopleTab = destination?.hasRoute(PeopleDestination::class) == true
        val onInsightsTab = destination?.hasRoute(InsightsDestination::class) == true
        val onSettingsTab = destination?.hasRoute(SettingsDestination::class) == true

        Scaffold(
            modifier = modifier,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                // Sub-pages hide the bar. So does a tab opened above a sub-page: a tab switch there
                // pops to the timeline and would drop a draft below.
                val atTabRoot = onJournalTab ||
                    navController.previousBackStackEntry?.destination?.hasRoute(TimelineDestination::class) == true
                if ((onJournalTab || onPeopleTab || onInsightsTab || onSettingsTab) && atTabRoot) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = onJournalTab,
                            onClick = { if (onJournalTab) tabTaps.tappedAgain(backStack) else navController.navigate(TimelineDestination, tabOptions()) },
                            icon = { Icon(if (onJournalTab) AppIcons.JournalFilled else AppIcons.Journal, contentDescription = null) },
                            label = { Text(stringResource(Res.string.tab_journal)) },
                        )
                        NavigationBarItem(
                            selected = onPeopleTab,
                            onClick = { if (onPeopleTab) tabTaps.tappedAgain(backStack) else navController.navigate(PeopleDestination, tabOptions()) },
                            icon = { Icon(if (onPeopleTab) AppIcons.PeopleFilled else AppIcons.People, contentDescription = null) },
                            label = { Text(stringResource(Res.string.tab_people)) },
                        )
                        NavigationBarItem(
                            selected = onInsightsTab,
                            onClick = { if (onInsightsTab) tabTaps.tappedAgain(backStack) else navController.navigate(InsightsDestination, tabOptions()) },
                            icon = { Icon(if (onInsightsTab) AppIcons.InsightsFilled else AppIcons.Insights, contentDescription = null) },
                            label = { Text(stringResource(Res.string.tab_insights)) },
                        )
                        NavigationBarItem(
                            selected = onSettingsTab,
                            onClick = { if (onSettingsTab) tabTaps.tappedAgain(backStack) else navController.navigate(SettingsDestination, tabOptions()) },
                            icon = { Icon(if (onSettingsTab) AppIcons.SettingsFilled else AppIcons.Settings, contentDescription = null) },
                            label = { Text(stringResource(Res.string.tab_settings)) },
                        )
                    }
                }
            },
        ) { padding ->
            CompositionLocalProvider(
                LocalPhotoPicker provides photoPicker,
                LocalUses24HourClock provides systemUses24HourClock(),
                LocalTabTaps provides tabTaps,
            ) {
                ProvidePersonPhotos {
                    NavHost(
                        navController = navController,
                        startDestination = TimelineDestination,
                        modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                    ) {
                        timelineScreen(
                            onFace = { navController.navigateToCheckIn(it) },
                            onOpenEditor = { text, face -> navController.navigate(EntryFormDestination.write(text, face)) },
                            onOpen = { navController.navigate(EntryDestination(it)) },
                            onSearch = { navController.navigate(SearchDestination()) { launchSingleTop = true } },
                            notifications = notifications,
                        )
                        searchScreen(
                            onOpen = { navController.navigate(EntryDestination(it)) },
                            onMoreFilters = { navController.openMoreFilters(it) },
                            onBack = { navController.leave<SearchDestination>() },
                        )
                        moreFiltersScreen(
                            onShow = { navController.returnMoreFilters(it) },
                            onBack = { navController.leaveMoreFilters() },
                        )
                        entryScreen(
                            onEdit = { navController.openEditor(it) },
                            onOpenPerson = { navController.navigate(PersonDestination(it)) },
                            onOpenPhoto = { id, index -> navController.openPhotoViewer(id, index) },
                            onBack = { navController.leave<EntryDestination>() },
                        )
                        photoViewerScreen(onBack = { navController.leavePhotoViewer() })
                        entryFormScreen(
                            onSaved = { form, id -> navController.onFormSaved(form, id) },
                            onDone = { navController.leave<EntryFormDestination>() },
                            onDeleted = { navController.onFormDeleted(it) },
                            onPickPeople = { navController.openPeoplePicker(it) },
                            notifications = notifications,
                        )
                        peopleGraph(
                            onOpenEntry = { navController.navigate(EntryDestination(it)) },
                            onSearch = { navController.openSearch(it, from = PersonDestination::class) },
                            onCheckIn = { navController.navigateToCheckIn(withPerson = it) },
                            onPicked = { navController.returnPickedPeople(it) },
                            onOldNames = { navController.navigate(PersonOldNamesDestination(it)) { launchSingleTop = true } },
                            navController = navController,
                        )
                        insightsScreen(onSearch = { navController.openSearch(it, from = InsightsDestination::class) })
                        settingsGraph(
                            navController = navController,
                            documents = documents,
                            onImportCompleted = onImportCompleted,
                            notifications = notifications,
                            onLabelsAndCategories = { navController.navigate(LabelsAndCategoriesDestination()) },
                        )
                    }
                }
            }
        }
    }
}

/** Top-level tab switch: the timeline stays at the bottom of the stack and a tab is never stacked twice. */
private fun tabOptions(): NavOptions = navOptions {
    launchSingleTop = true
    popUpTo<TimelineDestination> { inclusive = false }
}
