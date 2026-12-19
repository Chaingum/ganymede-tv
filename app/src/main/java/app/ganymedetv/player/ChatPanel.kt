package app.ganymedetv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ChatPanel(chat: ChatController) {
    val listState = rememberLazyListState()
    Column(Modifier.fillMaxSize().background(Color(0xFF18181B))) {
        Text(
            "Chat",
            color = Color(0xFFEFEFF1),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        chat.status?.let {
            Text(it, color = Color(0xFFADADB8), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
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
                    style = TextStyle(color = Color(0xFFEFEFF1), fontSize = 15.sp, lineHeight = 24.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (line.highlighted) Color(0x33A970FF) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 3.dp),
                )
            }
        }
    }
}
