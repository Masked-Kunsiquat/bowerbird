package com.lattice.core.ui.photos

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import coil3.BitmapImage
import coil3.Image

internal actual fun Image.hasGainMap(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && (this as? BitmapImage)?.bitmap?.hasGainmap() == true

@Composable
actual fun HdrWindow(on: Boolean) {
    val view = LocalView.current
    if (!on || view.isInEditMode || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        window.colorMode = ActivityInfo.COLOR_MODE_HDR
        onDispose { window.colorMode = ActivityInfo.COLOR_MODE_DEFAULT }
    }
}
