package shared.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import shared.ui.icons.AppIcons
import shared.ui.resources.Res
import shared.ui.resources.back

/**
 * The frame of every sub-page: a top bar with a ← Back icon button (read aloud as "Back"), the [title] and [actions],
 * over [content]. The app's outer Scaffold already applies the system bar insets, so neither this
 * Scaffold nor its top bar adds them again. [backColor] colors the arrow (the photo viewer's white);
 * [backTag] tags it for tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backEnabled: Boolean = true,
    backTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
    barColors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(),
    backColor: Color = Color.Unspecified,
    content: @Composable (PaddingValues) -> Unit,
) {
    SubPageScaffold(
        title = { Text(title) },
        onBack = onBack,
        modifier = modifier,
        backEnabled = backEnabled,
        backTag = backTag,
        actions = actions,
        snackbarHost = snackbarHost,
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        containerColor = containerColor,
        barColors = barColors,
        backColor = backColor,
        content = content,
    )
}

/**
 * [SubPageScaffold] with any [title] content: a search field, or nothing (`{}`) for a bare bar.
 * The frame applies no insets: a screen with a text field in it adds `imePadding()` itself, unless the
 * app already does around its screens (Hangr does).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubPageScaffold(
    title: @Composable () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backEnabled: Boolean = true,
    backTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
    barColors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(),
    backColor: Color = Color.Unspecified,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        containerColor = containerColor,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = snackbarHost,
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        topBar = {
            TopAppBar(
                title = title,
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = backEnabled,
                        modifier = if (backTag != null) Modifier.testTag(backTag) else Modifier,
                        colors = if (backColor ==
                            Color.Unspecified
                        ) {
                            IconButtonDefaults.iconButtonColors()
                        } else {
                            IconButtonDefaults.iconButtonColors(contentColor = backColor)
                        },
                    ) { Icon(AppIcons.Back, contentDescription = stringResource(Res.string.back)) }
                },
                actions = actions,
                colors = barColors,
                windowInsets = WindowInsets(0),
            )
        },
        content = content,
    )
}
