package com.lattice.core.ui.photos

import androidx.compose.runtime.Composable
import coil3.Image

/** True when this loaded photo carries a gain map: the layer that makes its bright parts brighter on an HDR screen (#370). */
internal expect fun Image.hasGainMap(): Boolean

/**
 * While [on], the window shows HDR (Android 14 and newer, on a screen that can), and it goes back when [on] turns false or
 * this leaves. For one photo full screen only: in a list, one glowing photo would make everything beside it look dim.
 */
@Composable
expect fun HdrWindow(on: Boolean)
