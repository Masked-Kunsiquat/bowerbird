package com.closet.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import shared.ui.theme.SharedTheme

/** Hangr's theme: the look it shares with Lattice (#323), with the colors from the wallpaper. */
@Composable
fun ClosetTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    SharedTheme(darkTheme = darkTheme, content = content)
}
