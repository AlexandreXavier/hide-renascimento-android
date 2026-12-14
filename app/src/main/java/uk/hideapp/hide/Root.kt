package uk.hideapp.hide

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import uk.hideapp.hide.contacts.ContactsModel
import uk.hideapp.hide.contacts.ContactsTab
import uk.hideapp.hide.contacts.IdentityModel
import uk.hideapp.hide.extract.ExtractScreen
import uk.hideapp.hide.hide.HiddenResultScreen
import uk.hideapp.hide.hide.HideModel
import uk.hideapp.hide.hide.HideScreen
import uk.hideapp.hide.hide.ResultScreenLeaving
import uk.hideapp.hide.theme.HideTheme

private const val HIDE_COMPOSE = "hide/compose"
private const val HIDE_RESULT = "hide/result"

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
 * The app: a navigation bar with Ocultar, Extrair and Contactos, or a rail at the side where the
 * window is wide enough for two columns. Each tab keeps its state while another is shown, as on the
 * iPhone, and as the window changes width.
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
    val twoColumns = hasTwoColumns()
    // Read here, not in the bar or the rail, so that both follow the tab shown from the start.
    val shown = Tab.entries.firstOrNull { tab -> entry?.destination?.hierarchy?.any { it.route == tab.route } == true }
    val isShown = { tab: Tab -> tab == shown }
    val icon =
        @Composable { tab: Tab ->
            Icon(painterResource(if (isShown(tab)) tab.selectedIcon else tab.icon), contentDescription = null)
        }
    Scaffold(
        // The bar takes the bottom inset; each tab takes the top one with its own app bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (!twoColumns) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = isShown(tab),
                            onClick = { navController.show(tab) },
                            icon = { icon(tab) },
                            label = { Text(stringResource(tab.title)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Row(Modifier.padding(padding).consumeWindowInsets(padding)) {
            if (twoColumns) {
                // The iPad's tab bar, at the side: the rail takes the inset of its edge.
                NavigationRail {
                    Spacer(Modifier.weight(1f))
                    Tab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = isShown(tab),
                            onClick = { navController.show(tab) },
                            icon = { icon(tab) },
                            label = { Text(stringResource(tab.title)) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            Tabs(navController, identity, contacts, Modifier.weight(1f).consumeWindowInsets(railSide(twoColumns)))
        }
        linkToAdd?.let { link ->
            key(linkOpenings) { AddContactSheet(contacts, onClose = { linkToAdd = null }, initialCode = link) }
        }
    }
}

/** The inset the rail has taken, none without it. */
@Composable
private fun railSide(twoColumns: Boolean): WindowInsets =
    if (twoColumns) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else WindowInsets(0)

/** The screens of the three tabs. */
@Composable
private fun Tabs(navController: NavHostController, identity: IdentityModel, contacts: ContactsModel, modifier: Modifier) {
    NavHost(
        navController = navController,
        startDestination = Tab.Hide.route,
        modifier = modifier,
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
        // Contactos, with «O meu código» and each contact: the list and what was chosen in it.
        composable(Tab.Contacts.route) { ContactsTab(contacts, identity) }
    }
}

@Preview
@Composable
private fun RootPreview() {
    HideTheme { Root() }
}
