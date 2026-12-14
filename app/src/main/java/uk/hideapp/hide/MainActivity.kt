package uk.hideapp.hide

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uk.hideapp.hide.core.Identity
import uk.hideapp.hide.theme.HideTheme

/** The one activity of the app (issue #1): everything else is Compose. */
class MainActivity : ComponentActivity() {
    /** A contact link the app was opened with, until Contactos asks for a name for it. */
    private var openedLink by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Once: a screen rebuilt after a turn already took the link it was opened with.
        if (savedInstanceState == null) take(intent)
        setContent {
            HideTheme {
                Root(openedLink, onLinkTaken = { openedLink = null })
            }
        }
    }

    // A link tapped while the app is open comes here (launchMode singleTask): a second one replaces
    // the first.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        val link = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        if (Identity.isContactLink(link)) openedLink = link
    }
}
