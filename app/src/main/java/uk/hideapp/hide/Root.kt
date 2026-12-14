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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import uk.hideapp.hide.contacts.AddContactSheet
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

/** Shows [tab], as it was left: each tab keeps its state while another is shown. */
private fun NavHostController.show(tab: Tab) =
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

/**
 * The app: a navigation bar with Ocultar, Extrair and Contactos. Each tab keeps its state while
 * another is shown, as on the iPhone.
 *
 * [openedLink] is a contact link the app was opened with: Contactos shows «Adicionar contacto» with
 * it, and [onLinkTaken] is called once it has.
 */
@Composable
fun Root(openedLink: String? = null, onLinkTaken: () -> Unit = {}) {
    val navController = rememberNavController()
    // The identity of this device, one for every tab, as RootView gives it to them on the iPhone.
    val identity: IdentityModel = viewModel()
    // And its contacts, likewise.
    val contacts: ContactsModel = viewModel()
    val entry by navController.currentBackStackEntryAsState()
    // A contact link tapped anywhere: to Contactos, with the code filled in. Ocultar and Extrair
    // keep what they had. Each link is a new opening of the sheet, so that a second one replaces the
    // first.
    var linkToAdd by rememberSaveable { mutableStateOf<String?>(null) }
    var linkOpenings by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(openedLink) {
        val link = openedLink ?: return@LaunchedEffect
        navController.show(Tab.Contacts)
        linkToAdd = link
        linkOpenings++
        onLinkTaken()
    }
    Scaffold(
        // The bar takes the bottom inset; each tab takes the top one with its own app bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    val selected = entry?.destination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navController.show(tab) },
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
        linkToAdd?.let { link ->
            key(linkOpenings) { AddContactSheet(contacts, onClose = { linkToAdd = null }, initialCode = link) }
        }
    }
}

@Preview
@Composable
private fun RootPreview() {
    HideTheme { Root() }
}
