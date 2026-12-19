package app.ganymedetv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PanelColor = Color(0xFF18181B)

@Composable
fun ChatPanel(chat: ChatController, settings: ChatSettings) {
    val listState = rememberLazyListState()
    val overlay = settings.mode == ChatMode.OVERLAY
    val alpha = settings.backgroundAlpha
    // Over a see-through background, an outline keeps the text readable on any picture.
    val shadow = if (alpha < 0.75f) Shadow(Color.Black, Offset(1.5f, 1.5f), 4f) else null
    val shape = if (overlay) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp)

    Column(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(PanelColor.copy(alpha = alpha))
    ) {
        if (!overlay) {
            Text(
                "Chat",
                color = Color(0xFFEFEFF1),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        chat.status?.let {
            Text(
                it, color = Color(0xFFADADB8), fontSize = 13.sp,
                style = TextStyle(shadow = shadow),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        // Newest message at the bottom: reverseLayout keeps the list anchored there.
        LazyColumn(
            state = listState,
            reverseLayout = true,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            val lines = chat.lines
            items(count = lines.size, key = { lines[lines.size - 1 - it].id }) { i ->
                val line = lines[lines.size - 1 - i]
                Text(
                    text = line.text,
                    inlineContent = chat.assets.inline,
                    style = TextStyle(
                        color = Color(0xFFEFEFF1),
                        fontSize = settings.textSp.sp,
                        lineHeight = (settings.textSp * 1.6f).sp,
                        shadow = shadow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (line.highlighted) Color(0x33A970FF) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** Small menu opened with the Down key: Up/Down to choose, Left/Right to change. */
@Composable
fun ChatMenu(settings: ChatSettings, selected: ChatMenuRow) {
    Column(
        Modifier
            .width(420.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xEE18181B))
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            "Réglages du chat", color = Color(0xFFBF94FF), fontWeight = FontWeight.Bold, fontSize = 16.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        ChatMenuRow.entries.filter { it.visibleFor(settings) }.forEach { row ->
            val on = row == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (on) Color(0x55A970FF) else Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(row.title, color = Color(0xFFADADB8), fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    if (on) "‹  ${row.value(settings)}  ›" else row.value(settings),
                    color = Color.White, fontSize = 15.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        Text(
            "Haut/Bas : choisir · Gauche/Droite : changer · Retour : fermer",
            color = Color(0xFF8A8A93), fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
    }
}
