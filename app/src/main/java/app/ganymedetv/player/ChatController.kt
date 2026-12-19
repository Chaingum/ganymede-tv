package app.ganymedetv.player

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import app.ganymedetv.R
import app.ganymedetv.Txt
import app.ganymedetv.data.Comment
import app.ganymedetv.data.GanymedeApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlin.math.abs

class ChatLine(val id: Long, val text: AnnotatedString, val highlighted: Boolean)

/**
 * Keeps the chat panel in step with the video, like Ganymede's web player:
 * comments are fetched a few seconds ahead in small windows and shown once the
 * video reaches their timestamp. A jump in the video clears the panel and
 * reloads the last messages before the new position.
 */
class ChatController(
    private val api: GanymedeApi,
    private val vodId: String,
    private val scope: CoroutineScope,
) {
    val assets = ChatAssets(api)
    val lines = mutableStateListOf<ChatLine>()
    var status by mutableStateOf<Txt?>(Txt(R.string.chat_loading))
        private set

    private var ready = false
    private val queue = ArrayList<Comment>()
    private val seen = LinkedHashSet<String>()
    private var generation = 0
    private var fetchedUntil = 0.0
    private var loading = false
    private var retryAt = 0L
    private var lastTime = -1.0
    private var hasChat = true
    private var lineCounter = 0L

    /** True when no chat request is in flight (lets tests wait for the fake server instead of sleeping). */
    internal val isIdle: Boolean get() = !loading && (ready || !hasChat)

    fun start() {
        scope.launch {
            val emotes = async { runCatching { api.emotes(vodId) }.getOrDefault(emptyList()) }
            val badges = async { runCatching { api.badges(vodId) }.getOrDefault(emptyList()) }
            assets.load(emotes.await(), badges.await())
            ready = true
            status = null
        }
    }

    /** Called about 4 times per second with the video position in seconds. */
    fun tick(time: Double) {
        if (!ready || !hasChat) return
        if (lastTime < 0 || abs(time - lastTime) > SKIP_THRESHOLD) jumpTo(time)
        lastTime = time

        // Show every queued message whose time has come.
        var added = false
        while (queue.isNotEmpty() && queue[0].offset <= time) {
            val c = queue.removeAt(0)
            if (remember(c.id)) {
                lines.add(build(c))
                added = true
            }
        }
        if (added && lines.size > MAX_LINES) lines.removeRange(0, lines.size - MAX_LINES)

        // Fetch the next window ahead of time.
        if (!loading && fetchedUntil < time + LOOKAHEAD && System.currentTimeMillis() >= retryAt) {
            val from = maxOf(fetchedUntil, time - 1)
            fetch(from, from + WINDOW)
        }
    }

    private fun jumpTo(time: Double) {
        val gen = ++generation
        queue.clear()
        seen.clear()
        lines.clear()
        fetchedUntil = time
        loading = true
        scope.launch {
            val before = runCatching { api.chatBefore(vodId, time, BACKFILL) }
            if (gen != generation) return@launch
            before.onSuccess { list ->
                list.sortedBy { it.offset }.filter { it.offset <= time }.forEach { c ->
                    if (remember(c.id)) lines.add(build(c))
                }
            }.onFailure { onError(it) }
            loading = false
        }
    }

    private fun fetch(from: Double, to: Double) {
        val gen = generation
        loading = true
        scope.launch {
            val result = runCatching { api.chat(vodId, from, to) }
            if (gen != generation) return@launch
            result.onSuccess { list ->
                val queued = queue.mapTo(HashSet()) { it.id }
                list.filter { it.id !in seen && it.id !in queued }.let { queue.addAll(it) }
                queue.sortBy { it.offset }
                fetchedUntil = to
                status = null
            }.onFailure { onError(it) }
            loading = false
        }
    }

    private fun onError(t: Throwable) {
        val code = (t as? app.ganymedetv.data.ApiException)?.code
        if (code == 500 || code == 404) {
            // No chat file for this video.
            hasChat = false
            status = Txt(R.string.chat_none)
        } else {
            status = Txt(R.string.chat_retry)
            retryAt = System.currentTimeMillis() + 5_000
        }
    }

    private fun remember(id: String): Boolean {
        if (id.isBlank()) return true
        if (!seen.add(id)) return false
        if (seen.size > 5_000) seen.remove(seen.first())
        return true
    }

    // ---------- Formatting ----------

    private fun build(c: Comment): ChatLine {
        val m = c.message
        val notice = m.userNoticeParams
        val isNotice = notice != null && notice.msgIdString.isNotBlank() && notice.msgIdString != "highlighted-message"
        val nameColor = userColor(m.userColor, c.commenter?.name ?: "")
        val text = AnnotatedString.Builder().apply {
            if (isNotice && !notice?.systemMsg.isNullOrBlank()) {
                withStyle(SpanStyle(color = Color(0xFFBF94FF), fontStyle = FontStyle.Italic)) {
                    append(notice!!.systemMsg!!)
                }
                if (m.body.isBlank()) return@apply
                append("\n")
            }
            m.reply?.takeIf { it.parentDisplayName.isNotBlank() }?.let { r ->
                withStyle(SpanStyle(color = Color(0xFF9A9AA3), fontSize = 12.sp)) {
                    append("↪ @${r.parentDisplayName}: ${r.parentMsgBody.take(80)}\n")
                }
            }
            m.userBadges.orEmpty().forEach { b ->
                if (b.id in IGNORED_BADGES) return@forEach
                assets.badge(b.id, b.versionString)?.let {
                    appendInlineContent(assets.inlineKey(it, BADGE_SIZE), b.id)
                    append(" ")
                }
            }
            withStyle(SpanStyle(color = nameColor, fontWeight = FontWeight.Bold)) {
                append(c.commenter?.displayName?.ifBlank { null } ?: c.commenter?.name ?: "?")
            }
            append(if (m.isAction) " " else ": ")
            if (m.isAction) pushStyle(SpanStyle(color = nameColor, fontStyle = FontStyle.Italic))
            val fragments = m.fragments.orEmpty()
            if (fragments.isEmpty()) appendWords(m.body) else fragments.forEach { f ->
                val emote = f.emoticon?.emoticonId?.let { assets.emoteById(it) }
                if (emote != null) appendInlineContent(assets.inlineKey(emote, EMOTE_SIZE), f.text)
                else appendWords(f.text)
            }
            if (m.isAction) pop()
        }.toAnnotatedString()
        return ChatLine(lineCounter++, text, isNotice || m.bitsSpent > 0)
    }

    /** Plain text with 7TV / BTTV / FFZ emotes replaced by their picture. */
    private fun AnnotatedString.Builder.appendWords(text: String) {
        val words = text.split(' ')
        words.forEachIndexed { i, w ->
            val emote = assets.emoteByName(w)
            if (emote != null) appendInlineContent(assets.inlineKey(emote, EMOTE_SIZE), w) else append(w)
            if (i < words.lastIndex) append(' ')
        }
    }

    private fun userColor(hex: String?, name: String): Color {
        val parsed = hex?.takeIf { it.startsWith("#") && it.length == 7 }
            ?.substring(1)?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
        val base = parsed ?: FALLBACK_COLORS[abs(name.hashCode()) % FALLBACK_COLORS.size]
        // Lighten colours that would be unreadable on the dark panel.
        val lum = 0.2126f * base.red + 0.7152f * base.green + 0.0722f * base.blue
        if (lum >= 0.35f) return base
        val k = 0.5f
        return Color(base.red + (1 - base.red) * k, base.green + (1 - base.green) * k, base.blue + (1 - base.blue) * k)
    }

    companion object {
        const val SKIP_THRESHOLD = 3.0
        const val LOOKAHEAD = 15.0
        const val WINDOW = 30.0
        const val BACKFILL = 30
        const val MAX_LINES = 150
        const val EMOTE_SIZE = 26f
        const val BADGE_SIZE = 16f
        val IGNORED_BADGES = setOf("no_audio", "no_video", "predictions")
        val FALLBACK_COLORS = listOf(
            Color(0xFFFF4A4A), Color(0xFF4A8CFF), Color(0xFF2ECC71), Color(0xFFFF9F43),
            Color(0xFFB66DFF), Color(0xFF1ABC9C), Color(0xFFFF6BCB), Color(0xFFF1C40F),
        )
    }
}
