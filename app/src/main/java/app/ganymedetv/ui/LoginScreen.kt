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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import app.ganymedetv.R
import app.ganymedetv.Txt
import app.ganymedetv.data.GanymedeApi
import app.ganymedetv.data.Prefs
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(api: GanymedeApi, prefs: Prefs, onDone: () -> Unit) {
    var server by remember { mutableStateOf(prefs.serverUrl.ifBlank { "http://" }) }
    var user by remember { mutableStateOf(prefs.username) }
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Txt?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.app_name), fontSize = 32.sp, color = Accent)
            Text(
                stringResource(R.string.login_intro),
                color = TextMuted, fontSize = 15.sp,
            )
            OutlinedTextField(
                value = server, onValueChange = { server = it },
                label = { androidx.compose.material3.Text(stringResource(R.string.login_server)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.focusRequester(first).width(520.dp),
            )
            OutlinedTextField(
                value = user, onValueChange = { user = it },
                label = { androidx.compose.material3.Text(stringResource(R.string.login_user)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.width(520.dp),
            )
            OutlinedTextField(
                value = pass, onValueChange = { pass = it },
                label = { androidx.compose.material3.Text(stringResource(R.string.login_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.width(520.dp),
            )
            error?.let { Text(it.get(), color = Color(0xFFFF6B6B), fontSize = 15.sp) }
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
            ) { Text(stringResource(if (busy) R.string.login_busy else R.string.login_submit)) }
        }
    }
}

private fun friendlyError(t: Throwable): Txt = when (t) {
    is java.net.UnknownHostException -> Txt(R.string.error_host_not_found)
    is java.net.ConnectException -> Txt(R.string.error_unreachable)
    is java.net.SocketTimeoutException -> Txt(R.string.error_timeout)
    is app.ganymedetv.data.ApiException ->
        if (t.code == 400 || t.code == 401) Txt(R.string.error_credentials) else Txt(R.string.error_code, t.code)
    else -> Txt(R.string.error_sign_in)
}
