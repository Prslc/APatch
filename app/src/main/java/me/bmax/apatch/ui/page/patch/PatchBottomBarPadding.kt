package me.bmax.apatch.ui.page.patch

import android.os.Build
import android.view.RoundedCorner
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

@Composable
internal fun Modifier.patchBottomBarPadding(): Modifier {
    val horizontalPadding = 16.dp
    val verticalPadding = 10.dp
    val safeDrawing = WindowInsets.safeDrawing
    val insets = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val view = LocalView.current
        val windowInfo = LocalWindowInfo.current
        val roundedCorners = remember(view, windowInfo, safeDrawing) {
            object : WindowInsets {
                override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
                override fun getTop(density: Density) = 0
                override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0

                @RequiresApi(Build.VERSION_CODES.S)
                override fun getBottom(density: Density): Int = with(density) {
                    val windowInsets = view.rootWindowInsets ?: return 0
                    val (width, height) = windowInfo.containerSize
                    if (width <= 0 || height <= 0) return 0

                    // The left and right insets are physical edges in either layout direction.
                    val left = safeDrawing.getLeft(density, LayoutDirection.Ltr) +
                        horizontalPadding.roundToPx()
                    val right = width - safeDrawing.getRight(density, LayoutDirection.Ltr) -
                        horizontalPadding.roundToPx()
                    val leftCorner = windowInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)
                    val rightCorner = windowInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)
                    val safeBottom = minOf(
                        leftCorner?.bottomAt(left) ?: height,
                        rightCorner?.bottomAt(right) ?: height,
                    )
                    (height - safeBottom - verticalPadding.roundToPx()).coerceAtLeast(0)
                }
            }
        }
        safeDrawing.union(roundedCorners)
    } else {
        safeDrawing
    }

    return windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun RoundedCorner.bottomAt(x: Int): Int {
    val center = center
    // Each corner cuts into the window only on its outer side.
    val distance = if (position == RoundedCorner.POSITION_BOTTOM_LEFT) center.x - x else x - center.x
    val dx = distance.coerceIn(0, radius).toDouble()
    val dy = sqrt(radius.toDouble() * radius - dx * dx)
    return center.y + dy.toInt()
}
