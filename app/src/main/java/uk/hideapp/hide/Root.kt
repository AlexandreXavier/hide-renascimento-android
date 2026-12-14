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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import uk.hideapp.hide.contacts.ContactDetailScreen
import uk.hideapp.hide.contacts.ContactsModel
import uk.hideapp.hide.contacts.ContactsScreen
import uk.hideapp.hide.contacts.IdentityModel
import uk.hideapp.hide.contacts.MyCodeScreen
import uk.hideapp.hide.extract.ExtractScreen
import uk.hideapp.hide.hide.HiddenResultScreen
import uk.hideapp.hide.hide.HideModel
import uk.hideapp.hide.hide.HideScreen
import uk.hideapp.hide.hide.ResultScreenLeaving
import uk.hideapp.hide.theme.HideTheme

private const val HIDE_COMPOSE = "hide/compose"
private const val HIDE_RESULT = "hide/result"
private const val CONTACTS_LIST = "contacts/list"
private const val MY_CODE = "contacts/my-code"
private const val CONTACT = "contacts/contact"

/** The model of Ocultar, which lives as long as its tab's graph; [entry] is one of its screens. */
@Composable
private fun hideModel(navController: NavHostController, entry: NavBackStackEntry): HideModel {
    val graph = remember(entry) { navController.getBackStackEntry(Tab.Hide.route) }
    return viewModel(graph)
}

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
    // The identity of this device, one for every tab, as RootView gives it to them on the iPhone.
    val identity: IdentityModel = viewModel()
    // And its contacts, likewise.
    val contacts: ContactsModel = viewModel()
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
            // Ocultar and its result, two screens of one tab that share its model.
            navigation(route = Tab.Hide.route, startDestination = HIDE_COMPOSE) {
                composable(HIDE_COMPOSE) { entry ->
                    HideScreen(hideModel(navController, entry), contacts, identity, onHidden = { navController.navigate(HIDE_RESULT) })
                }
                composable(HIDE_RESULT) { entry ->
                    val model = hideModel(navController, entry)
                    viewModel<ResultScreenLeaving>().left = model::resultClosed
                    HiddenResultScreen(model, onBack = { navController.popBackStack(HIDE_COMPOSE, inclusive = false) })
                }
            }
            composable(Tab.Extract.route) { ExtractScreen(contacts) }
            // Contactos, «O meu código» and each contact, the screens of one tab.
            navigation(route = Tab.Contacts.route, startDestination = CONTACTS_LIST) {
                composable(CONTACTS_LIST) {
                    ContactsScreen(
                        contacts,
                        onMyCode = { navController.navigate(MY_CODE) },
                        onContact = { code -> navController.navigate("$CONTACT/$code") },
                    )
                }
                composable(MY_CODE) { MyCodeScreen(identity, onBack = { navController.popBackStack() }) }
                composable("$CONTACT/{code}") { entry ->
                    ContactDetailScreen(
                        code = entry.arguments?.getString("code").orEmpty(),
                        contacts = contacts,
                        identity = identity,
                        // Only while it is the screen on top, so that leaving it twice leaves it once.
                        onBack = { if (navController.currentBackStackEntry == entry) navController.popBackStack() },
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun RootPreview() {
    HideTheme { Root() }
}
