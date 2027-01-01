package com.closet.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import shared.ui.theme.SharedTheme
import shared.ui.theme.violetColors

/** Hangr's theme: the look it shares with Lattice (#323), with the colors from the wallpaper or, before Android 12, of its icon. */
@Composable
fun ClosetTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    SharedTheme(violetColors, darkTheme = darkTheme, content = content)
}
