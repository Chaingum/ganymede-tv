package app.ganymedetv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import app.ganymedetv.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PanelColor = Color(0xFF18181B)

@Composable
fun ChatPanel(chat: ChatController, settings: ChatSettings) {
    val overlay = settings.mode == ChatMode.OVERLAY
    val alpha = settings.backgroundAlpha
    // Over a see-through background, an outline keeps the text readable on any picture.
    val shadow = if (alpha < 0.75f) Shadow(Color.Black, Offset(1.5f, 1.5f), 4f) else null
    // Glued to the screen edges: only the corners facing the picture are rounded.
    val r = 10.dp
    val c = if (overlay) settings.roundedCorners() else BooleanArray(4)
    val shape = RoundedCornerShape(
        topStart = if (c[0]) r else 0.dp, topEnd = if (c[1]) r else 0.dp,
        bottomEnd = if (c[2]) r else 0.dp, bottomStart = if (c[3]) r else 0.dp,
    )

    Column(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(PanelColor.copy(alpha = alpha))
    ) {
        if (!overlay) {
            Text(
                stringResource(R.string.chat_title),
                color = Color(0xFFEFEFF1),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        chat.status?.let {
            Text(
                it.get(), color = Color(0xFFADADB8), fontSize = 13.sp,
                style = TextStyle(shadow = shadow),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        // The newest message is always laid out in full at the bottom; older ones
        // overflow upwards and are cut at the top edge only.
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                    .padding(bottom = 4.dp)
            ) {
                val lines = chat.lines
                for (i in maxOf(0, lines.size - VISIBLE_LINES) until lines.size) {
                    val line = lines[i]
                    key(line.id) {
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
    }
}

/** More than fit on a full-height panel with the smallest text. */
private const val VISIBLE_LINES = 60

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
            stringResource(R.string.chat_menu_title), color = Color(0xFFBF94FF), fontWeight = FontWeight.Bold, fontSize = 16.sp,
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
                Text(stringResource(row.title), color = Color(0xFFADADB8), fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    row.value(settings).get().let { if (on) "‹  $it  ›" else it },
                    color = Color.White, fontSize = 15.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        Text(
            stringResource(R.string.chat_menu_hint),
            color = Color(0xFF8A8A93), fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
    }
}
