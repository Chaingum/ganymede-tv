package app.ganymedetv.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ganymedetv.GanymedeApp

class MainActivity : ComponentActivity() {

    /** Bumped each time we come back from the player, to refresh progress bars. */
    private var refresh by mutableIntStateOf(0)
    private var loggedIn by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GanymedeApp
        loggedIn = app.prefs.isConfigured && app.prefs.session.isNotBlank()
        setContent {
            AppTheme {
                if (loggedIn) {
                    HomeScreen(
                        api = app.api,
                        refreshKey = refresh,
                        onLogout = {
                            app.prefs.logout()
                            loggedIn = false
                        },
                    )
                } else {
                    LoginScreen(app.api, app.prefs) { loggedIn = true }
                }
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        refresh++
    }
}
