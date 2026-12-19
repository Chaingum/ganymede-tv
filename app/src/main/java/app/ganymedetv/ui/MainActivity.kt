package app.ganymedetv.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.ganymedetv.AppLanguage
import app.ganymedetv.GanymedeApp

class MainActivity : ComponentActivity() {

    /** Bumped each time we come back from the player, to refresh progress bars. */
    private var refresh by mutableIntStateOf(0)
    private var loggedIn by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GanymedeApp
        loggedIn = app.prefs.isConfigured && app.prefs.session.isNotBlank()
        setContent {
            AppTheme {
                // Kept across the restart that applies a new language.
                var inSettings by rememberSaveable { mutableStateOf(false) }
                when {
                    !loggedIn -> LoginScreen(app.api, app.prefs) { loggedIn = true }
                    inSettings -> {
                        BackHandler { inSettings = false }
                        SettingsScreen(
                            language = AppLanguage.get(this),
                            username = app.prefs.username,
                            server = app.prefs.serverUrl,
                            onLanguage = { tag ->
                                AppLanguage.set(this, tag)
                                recreate()
                            },
                            onLogout = {
                                app.prefs.logout()
                                inSettings = false
                                loggedIn = false
                            },
                        )
                    }
                    else -> HomeScreen(api = app.api, refreshKey = refresh, onSettings = { inSettings = true })
                }
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        refresh++
    }
}
