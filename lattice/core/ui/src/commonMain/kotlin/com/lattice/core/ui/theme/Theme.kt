package com.lattice.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.lattice.core.data.mood.MoodFaceStyle
import shared.ui.theme.SharedTheme
import shared.ui.theme.goldColors

/** Lattice's theme: the look both apps share ([SharedTheme]) and the colors of the moods and their faces. */
@Composable
fun LatticeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    moodFaces: MoodFaceStyle = MoodFaceStyle.DEFAULT,
    content: @Composable () -> Unit,
) {
    SharedTheme(goldColors, darkTheme = darkTheme, dynamicColor = dynamicColor) {
        CompositionLocalProvider(
            LocalMoodColors provides if (darkTheme) darkMoodColors else lightMoodColors,
            LocalMoodFaceColors provides if (darkTheme) darkMoodFaceColors else lightMoodFaceColors,
            LocalMoodFaceStyle provides moodFaces,
            content = content,
        )
    }
}
