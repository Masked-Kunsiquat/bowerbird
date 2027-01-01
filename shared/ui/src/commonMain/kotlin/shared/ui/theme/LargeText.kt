package shared.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Whether text is at least about one and a half times its usual size. Then two buttons side by side
 * on a phone break inside their words, so they go below each other.
 */
@Composable
fun isLargeText(): Boolean = with(LocalDensity.current) { 14.sp.toPx() >= 21.dp.toPx() }
