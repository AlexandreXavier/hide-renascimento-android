package uk.hideapp.hide

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.theme.HideTheme

/** The three tabs, in the device's language, starting on Ocultar. */
@RunWith(AndroidJUnit4::class)
class RootTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theAppOpensOnOcultarWithTheThreeTabs() {
        compose.setContent { HideTheme { Root() } }
        compose.onNode(tab(R.string.hide)).assertIsSelected()
        compose.onNode(tab(R.string.reveal)).assertExists()
        compose.onNode(tab(R.string.contacts)).assertExists()
        compose.onAllNodes(title(R.string.hide)).onFirst().assertIsDisplayed()
    }

    @Test
    fun eachTabShowsItsScreen() {
        compose.setContent { HideTheme { Root() } }
        for (name in listOf(R.string.reveal, R.string.contacts, R.string.hide)) {
            compose.onNode(tab(name)).performClick()
            compose.onNode(tab(name)).assertIsSelected()
            compose.onAllNodes(title(name)).onFirst().assertIsDisplayed()
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    /** The tab in the navigation bar. */
    private fun tab(name: Int): SemanticsMatcher = hasText(text(name)) and isSelectable()

    /** The title of the tab's screen. */
    private fun title(name: Int): SemanticsMatcher = hasText(text(name)) and !isSelectable()
}
