package me.bmax.apatch.ui.component.bottombar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.bmax.apatch.ui.LocalSelectedPage
import me.bmax.apatch.ui.navigation.LocalNavigator
import me.bmax.apatch.ui.theme.blurEffect
import me.bmax.apatch.ui.theme.getAppBarColor
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.NavigationRailValue
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun BottomBarMiuix(backdrop: LayerBackdrop?) {
    val navigator = LocalNavigator.current
    val selectedPage = LocalSelectedPage.current

    val availablePages = rememberAvailablePages()
    val barColor = backdrop.getAppBarColor()

    NavigationBar(
        modifier = Modifier
            .blurEffect(backdrop)
            .background(barColor)
            .windowInsetsPadding(
                WindowInsets.systemBars.union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal)
            ),
        color = barColor
    ) {
        availablePages.forEachIndexed { index, destination ->
            val isSelected = selectedPage == index

            NavigationBarItem(
                selected = isSelected,
                onClick = { navigator.switchToTab(index) },
                icon = if (isSelected) destination.iconSelected else destination.iconNotSelected,
                label = stringResource(destination.label),
                badge = navigationBadge(destination),
            )
        }
    }
}

@Composable
fun NavigationRailMiuix(modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val selectedPage = LocalSelectedPage.current
    val availablePages = rememberAvailablePages()
    val state = rememberNavigationRailState(NavigationRailValue.Collapsed)

    NavigationRail(
        modifier = modifier,
        state = state,
        color = MiuixTheme.colorScheme.surface,
    ) {
        availablePages.forEachIndexed { index, destination ->
            val isSelected = selectedPage == index
            NavigationRailItem(
                selected = isSelected,
                onClick = { navigator.switchToTab(index) },
                icon = if (isSelected) destination.iconSelected else destination.iconNotSelected,
                label = stringResource(destination.label),
                badge = navigationBadge(destination),
            )
        }
    }
}

@Composable
private fun navigationBadge(destination: BottomBarDestination): (@Composable () -> Unit)? {
    val count = navigationBadgeCount(destination)
    if (count <= 0) return null

    return {
        Badge(
            containerColor = MiuixTheme.colorScheme.primary,
            contentColor = MiuixTheme.colorScheme.onPrimary,
        ) {
            Text(count.toString())
        }
    }
}
