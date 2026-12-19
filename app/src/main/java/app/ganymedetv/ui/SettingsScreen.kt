@file:OptIn(ExperimentalTvMaterial3Api::class)

package app.ganymedetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.ListItem
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Text
import app.ganymedetv.AppLanguage
import app.ganymedetv.BuildConfig
import app.ganymedetv.R

/**
 * Opened with the gear on the home screen. Language for now; other settings go here later.
 * Back returns to the home screen.
 */
@Composable
fun SettingsScreen(
    language: String,
    username: String,
    server: String,
    onLanguage: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 48.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.settings_title), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Accent)
        Spacer(Modifier.height(8.dp))

        SectionLabel(stringResource(R.string.settings_language))
        val options = listOf("") + AppLanguage.AVAILABLE
        options.forEachIndexed { i, tag ->
            val label = if (tag.isEmpty()) stringResource(R.string.settings_language_auto) else AppLanguage.displayName(tag)
            ListItem(
                selected = language == tag,
                onClick = { if (language != tag) onLanguage(tag) },
                headlineContent = { Text(label) },
                leadingContent = { RadioButton(selected = language == tag, onClick = null) },
                modifier = Modifier
                    .width(520.dp)
                    .then(if (i == 0) Modifier.focusRequester(first) else Modifier),
            )
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel(stringResource(R.string.settings_account))
        Text(stringResource(R.string.settings_signed_in, username, server), color = TextMuted, fontSize = 15.sp)
        Button(onClick = onLogout) { Text(stringResource(R.string.settings_logout)) }

        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            color = TextMuted.copy(alpha = 0.7f),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFEFEFF1))
}
