package app.ganymedetv.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.sp
import app.ganymedetv.data.Badge
import app.ganymedetv.data.Emote
import app.ganymedetv.data.GanymedeApi
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.nio.ByteBuffer

/** An emote or badge picture: a URL, or bytes embedded in the chat file at archive time. */
class ChatImage(val key: String, private val url: String?, private val bytes: ByteArray?, val ratio: Float) {
    fun model(): Any = bytes?.let { ByteBuffer.wrap(it) } ?: url.orEmpty()
}

/**
 * Emotes (Twitch + 7TV/BTTV/FFZ) and badges for one video, as Ganymede returns them.
 * Ganymede either reads them from the archived chat file or fetches them from the
 * providers, so third-party emotes work without any extra work here.
 */
class ChatAssets(private val api: GanymedeApi) {
    private val byId = HashMap<String, ChatImage>()
    private val byName = HashMap<String, ChatImage>()
    private val badges = HashMap<String, ChatImage>()

    /** Shared inline-content table used by every chat line. */
    val inline = HashMap<String, InlineTextContent>()

    fun load(emotes: List<Emote>, badgeList: List<Badge>) {
        for (e in emotes) {
            val embedded = e.type == "embed"
            val img = image("e:${e.id.ifBlank { e.name }}", e.url, embedded, e.width, e.height) ?: continue
            if (e.id.isNotBlank()) byId[e.id] = img
            // Same rule as the web player: Twitch emotes are matched by id (message fragments),
            // the others by the word typed in the message.
            if (e.name.isNotBlank() && e.type != "twitch") {
                byName[e.name] = img
                byId.putIfAbsent(e.name, img)
            }
        }
        for (b in badgeList) {
            val src = b.imageUrl2x.ifBlank { b.imageUrl1x }
            val img = image("b:${b.name}/${b.version}", src, false, 1, 1) ?: continue
            badges["${b.name}/${b.version}"] = img
            badges.putIfAbsent(b.name, img)
        }
    }

    fun emoteById(id: String): ChatImage? = byId[id]
    fun emoteByName(word: String): ChatImage? = if (word.isEmpty()) null else byName[word]
    fun badge(name: String, version: String): ChatImage? = badges["$name/$version"] ?: badges[name]

    /** Registers the inline picture once and returns its key. */
    fun inlineKey(img: ChatImage, heightSp: Float): String {
        inline.getOrPut(img.key) {
            InlineTextContent(
                Placeholder((heightSp * img.ratio).sp, heightSp.sp, PlaceholderVerticalAlign.TextCenter)
            ) { InlineImage(img) }
        }
        return img.key
    }

    private fun image(key: String, src: String, embedded: Boolean, w: Long, h: Long): ChatImage? {
        if (src.isBlank()) return null
        val ratio = if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.5f, 4f) else 1f
        return when {
            src.startsWith("data:") -> decode(src.substringAfter(','))?.let { ChatImage(key, null, it, ratio) }
            embedded -> decode(src)?.let { ChatImage(key, null, it, ratio) }
            src.startsWith("http", ignoreCase = true) -> ChatImage(key, src, null, ratio)
            else -> ChatImage(key, api.mediaUrl(src), null, ratio)
        }
    }

    private fun decode(b64: String): ByteArray? = runCatching { java.util.Base64.getMimeDecoder().decode(b64) }.getOrNull()
}

@Composable
private fun InlineImage(img: ChatImage) {
    val ctx = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(ctx).data(img.model()).memoryCacheKey(img.key).build(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )
}
