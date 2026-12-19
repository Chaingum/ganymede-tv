package app.ganymedetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import app.ganymedetv.data.GanymedeApi
import app.ganymedetv.data.Prefs
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(api: GanymedeApi, prefs: Prefs, onDone: () -> Unit) {
    var server by remember { mutableStateOf(prefs.serverUrl.ifBlank { "http://" }) }
    var user by remember { mutableStateOf(prefs.username) }
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Ganymede TV", fontSize = 32.sp, color = Accent)
            Text(
                "Adresse de ton serveur Ganymede (par ex. http://192.168.1.20:4800) et ton compte Ganymede.",
                color = TextMuted, fontSize = 15.sp,
            )
            OutlinedTextField(
                value = server, onValueChange = { server = it },
                label = { androidx.compose.material3.Text("Adresse du serveur") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.focusRequester(first).width(520.dp),
            )
            OutlinedTextField(
                value = user, onValueChange = { user = it },
                label = { androidx.compose.material3.Text("Utilisateur") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.width(520.dp),
            )
            OutlinedTextField(
                value = pass, onValueChange = { pass = it },
                label = { androidx.compose.material3.Text("Mot de passe") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.width(520.dp),
            )
            error?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 15.sp) }
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        runCatching { api.login(server, user.trim(), pass) }
                            .onSuccess { onDone() }
                            .onFailure { error = friendlyError(it) }
                        busy = false
                    }
                },
            ) { Text(if (busy) "Connexion…" else "Se connecter") }
        }
    }
}

private fun friendlyError(t: Throwable): String = when (t) {
    is java.net.UnknownHostException -> "Adresse introuvable : vérifie l'adresse du serveur"
    is java.net.ConnectException -> "Serveur injoignable : vérifie l'adresse et le port"
    is java.net.SocketTimeoutException -> "Le serveur ne répond pas"
    is app.ganymedetv.data.ApiException -> if (t.code == 400 || t.code == 401) "Utilisateur ou mot de passe incorrect" else t.message ?: "Erreur ${t.code}"
    else -> t.message ?: "Connexion impossible"
}
