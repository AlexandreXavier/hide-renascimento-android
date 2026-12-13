package uk.hideapp.hide

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import uk.hideapp.hide.contacts.ContactsScreen
import uk.hideapp.hide.extract.ExtractScreen
import uk.hideapp.hide.hide.HideScreen
import uk.hideapp.hide.theme.HideTheme

/** The three things the app does, one tab each (RootView of HIDE para iPhone e iPad). */
enum class Tab(
    val route: String,
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
) {
    Hide("hide", R.string.hide, R.drawable.ic_visibility_off, R.drawable.ic_visibility_off_filled),
    Extract("extract", R.string.reveal, R.drawable.ic_visibility, R.drawable.ic_visibility_filled),
    Contacts("contacts", R.string.contacts, R.drawable.ic_group, R.drawable.ic_group_filled),
}

/**
 * The app: a navigation bar with Ocultar, Extrair and Contactos. Each tab keeps its state while
 * another is shown, as on the iPhone.
 */
@Composable
fun Root() {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    Scaffold(
        // The bar takes the bottom inset; each tab takes the top one with its own app bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    val selected = entry?.destination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), contentDescription = null)
                        },
                        label = { Text(stringResource(tab.title)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.Hide.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.Hide.route) { HideScreen() }
            composable(Tab.Extract.route) { ExtractScreen() }
            composable(Tab.Contacts.route) { ContactsScreen() }
        }
    }
}

@Preview
@Composable
private fun RootPreview() {
    HideTheme { Root() }
}
