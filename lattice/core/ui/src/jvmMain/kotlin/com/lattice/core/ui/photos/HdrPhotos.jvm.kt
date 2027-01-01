package com.lattice.core.ui.photos

import androidx.compose.runtime.Composable
import coil3.Image

internal actual fun Image.hasGainMap(): Boolean = false

@Composable
actual fun HdrWindow(on: Boolean) = Unit
