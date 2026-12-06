package me.bmax.apatch.ui.component.bottombar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import me.bmax.apatch.ui.LocalModuleCounts
import me.bmax.apatch.ui.LocalSelectedPage
import me.bmax.apatch.ui.navigation.LocalNavigator
import me.bmax.apatch.ui.theme.getMaterial3AppBarColor
import me.bmax.apatch.ui.theme.material3BlurEffect
import top.yukonga.miuix.kmp.blur.LayerBackdrop

@Composable
fun BottomBarMaterial(backdrop: LayerBackdrop?) {
    val navigator = LocalNavigator.current
    val selectedPage = LocalSelectedPage.current

    val availablePages = rememberAvailablePages()

    NavigationBar(
        modifier = Modifier.material3BlurEffect(backdrop),
        containerColor = backdrop.getMaterial3AppBarColor(),
        windowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) {
        availablePages.forEachIndexed { index, destination ->
            val selected = selectedPage == index

            NavigationBarItem(
                selected = selected,
                alwaysShowLabel = false,
                onClick = { navigator.switchToTab(index) },
                icon = { DestinationIcon(destination, selected) },
                label = {
                    Text(
                        text = stringResource(destination.label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
fun NavigationRailMaterial() {
    val navigator = LocalNavigator.current
    val selectedPage = LocalSelectedPage.current
    val availablePages = rememberAvailablePages()

    val containerColor = MaterialTheme.colorScheme.surfaceContainer
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .background(containerColor)
            .windowInsetsPadding(
                WindowInsets.systemBars.union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
            )
            .verticalScroll(rememberScrollState()),
        containerColor = containerColor,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        availablePages.forEachIndexed { index, destination ->
            val selected = selectedPage == index
            NavigationRailItem(
                selected = selected,
                alwaysShowLabel = false,
                onClick = { navigator.switchToTab(index) },
                icon = { DestinationIcon(destination, selected) },
                label = {
                    Text(
                        text = stringResource(destination.label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
            )
        }
    }
}

@Composable
private fun DestinationIcon(destination: BottomBarDestination, selected: Boolean) {
    val moduleCounts = LocalModuleCounts.current
    val count = when (destination) {
        BottomBarDestination.AModule -> moduleCounts.apmCount
        BottomBarDestination.KModule -> moduleCounts.kpmCount
        BottomBarDestination.SuperUser -> moduleCounts.suCount
        else -> 0
    }
    BadgedBox(
        badge = {
            if (count > 0) {
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Text(count.toString())
                }
            }
        }
    ) {
        Icon(
            imageVector = if (selected) destination.iconSelected else destination.iconNotSelected,
            contentDescription = stringResource(destination.label)
        )
    }
}
