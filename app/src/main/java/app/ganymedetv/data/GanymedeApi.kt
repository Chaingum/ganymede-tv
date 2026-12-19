package app.ganymedetv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.Locale

class ApiException(val code: Int, message: String) : IOException(message)

/**
 * Client for the Ganymede REST API (/api/v1).
 *
 * Reading VODs and chat needs no login. Playback progress is stored per user and
 * Ganymede only accepts the web session cookie for it (not API keys), so we sign in
 * like the web UI does and keep the "session" cookie.
 */
class GanymedeApi(private val prefs: SessionStore, val http: OkHttpClient) {

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    private val loginMutex = Mutex()
    private val jsonType = "application/json".toMediaType()

    val baseUrl: String get() = prefs.serverUrl

    /** URL of a file Ganymede serves itself (videos, thumbnails, channel images). */
    fun mediaUrl(path: String): String {
        if (path.isBlank()) return ""
        if (path.startsWith("http://", true) || path.startsWith("https://", true)) return path
        val rooted = if (path.startsWith("/")) path else "/$path"
        val encoded = rooted.split('/').joinToString("/") { encodeSegment(it) }
        return baseUrl + encoded
    }

    // ---------- Auth ----------

    suspend fun login(server: String, username: String, password: String): User = withContext(Dispatchers.IO) {
        val base = normalizeServer(server)
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
        }.toString().toRequestBody(jsonType)
        val req = Request.Builder().url("$base/api/v1/auth/login").post(body).build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ApiException(resp.code, extractMessage(text) ?: "Connexion refusée (${resp.code})")
            val cookie = sessionCookie(resp) ?: throw ApiException(resp.code, "Ganymede n'a pas renvoyé de session")
            prefs.serverUrl = base
            prefs.username = username
            prefs.password = password
            prefs.session = cookie
            decodeData(text, User.serializer())
        }
    }

    private suspend fun relogin(): Boolean = loginMutex.withLock {
        val user = prefs.username
        val pass = prefs.password
        if (user.isBlank() || pass.isBlank()) return false
        runCatching { login(prefs.serverUrl, user, pass) }.isSuccess
    }

    // ---------- VODs ----------

    suspend fun vods(offset: Int, limit: Int, channelId: String?): VodPage =
        get("vod/paginate", VodPage.serializer()) {
            addQueryParameter("limit", limit.toString())
            addQueryParameter("offset", offset.toString())
            addQueryParameter("status", "completed")
            if (!channelId.isNullOrBlank()) addQueryParameter("channel_id", channelId)
        }

    suspend fun channels(): List<Channel> = get("channel", ListSerializer(Channel.serializer()))

    suspend fun vod(id: String): Vod = get("vod/$id", Vod.serializer())

    // ---------- Playback progress (needs the session) ----------

    suspend fun allProgress(): List<Playback> =
        get("playback", ListSerializer(Playback.serializer()), auth = true)

    suspend fun lastPlaybacks(limit: Int = 12): List<PlaybackWithVod> =
        get("playback/last", LastPlaybacks.serializer(), auth = true) {
            addQueryParameter("limit", limit.toString())
        }.data.orEmpty()

    /** Null when the user never started this video. */
    suspend fun progress(vodId: String): Playback? =
        getOrNull("playback/$vodId", Playback.serializer(), auth = true)

    suspend fun updateProgress(vodId: String, seconds: Int) {
        if (seconds <= 0) return // Ganymede rejects 0 ("required")
        post("playback/progress", buildJsonObject { put("vod_id", vodId); put("time", seconds) })
    }

    suspend fun markFinished(vodId: String) =
        post("playback/status", buildJsonObject { put("vod_id", vodId); put("status", "finished") })

    suspend fun startPlayback(vodId: String) {
        runCatching {
            execute(url("playback/start") { addQueryParameter("video_id", vodId) }, method = "POST", body = "".toRequestBody(null), auth = false)
        }
    }

    // ---------- Chat ----------

    suspend fun chat(vodId: String, start: Double, end: Double): List<Comment> =
        getOrNull("vod/$vodId/chat", ListSerializer(Comment.serializer())) {
            addQueryParameter("start", fmt(start))
            addQueryParameter("end", fmt(end))
        }.orEmpty()

    /** The [count] comments just before [start], to fill the panel after a jump. */
    suspend fun chatBefore(vodId: String, start: Double, count: Int): List<Comment> =
        getOrNull("vod/$vodId/chat/seek", ListSerializer(Comment.serializer())) {
            addQueryParameter("start", fmt(start))
            addQueryParameter("count", count.toString())
        }.orEmpty()

    suspend fun emotes(vodId: String): List<Emote> =
        getOrNull("vod/$vodId/chat/emotes", ListSerializer(Emote.serializer())).orEmpty()

    suspend fun badges(vodId: String): List<Badge> =
        getOrNull("vod/$vodId/chat/badges", ListSerializer(Badge.serializer())).orEmpty()

    // ---------- Plumbing ----------

    private fun url(path: String, query: HttpUrl.Builder.() -> Unit = {}): HttpUrl =
        "$baseUrl/api/v1/$path".toHttpUrl().newBuilder().apply(query).build()

    private suspend fun <T> get(path: String, ser: KSerializer<T>, auth: Boolean = false, query: HttpUrl.Builder.() -> Unit = {}): T {
        val text = execute(url(path, query), "GET", null, auth)
        return decodeData(text, ser)
    }

    private suspend fun <T> getOrNull(path: String, ser: KSerializer<T>, auth: Boolean = false, query: HttpUrl.Builder.() -> Unit = {}): T? {
        val text = execute(url(path, query), "GET", null, auth)
        val root = json.parseToJsonElement(text).jsonObject
        val ok = root["success"]?.jsonPrimitive?.booleanOrNull ?: true
        val data = root["data"]
        if (!ok || data == null || data is JsonNull) return null
        return json.decodeFromJsonElement(ser, data)
    }

    private suspend fun post(path: String, payload: JsonObject) {
        execute(url(path), "POST", payload.toString().toRequestBody(jsonType), auth = true)
    }

    private suspend fun execute(url: HttpUrl, method: String, body: okhttp3.RequestBody?, auth: Boolean): String =
        withContext(Dispatchers.IO) {
            for (attempt in 0..1) {
                val builder = Request.Builder().url(url).method(method, body)
                if (auth && prefs.session.isNotBlank()) builder.header("Cookie", "session=${prefs.session}")
                val (code, text) = http.newCall(builder.build()).execute().use { resp ->
                    sessionCookie(resp)?.let { prefs.session = it }
                    resp.code to resp.body?.string().orEmpty()
                }
                // Session expired: sign in again with the saved credentials, then retry once.
                if (code == 401 && auth && attempt == 0 && relogin()) continue
                if (code !in 200..299) throw ApiException(code, extractMessage(text) ?: "Erreur $code")
                return@withContext text
            }
            throw ApiException(401, "Session expirée, reconnecte-toi")
        }

    private fun <T> decodeData(text: String, ser: KSerializer<T>): T {
        val root = json.parseToJsonElement(text).jsonObject
        val data: JsonElement = root["data"] ?: JsonNull
        if (data is JsonNull) throw ApiException(200, extractMessage(text) ?: "Réponse vide")
        return json.decodeFromJsonElement(ser, data)
    }

    private fun extractMessage(text: String): String? = runCatching {
        json.parseToJsonElement(text).jsonObject["message"]?.jsonPrimitive?.content
    }.getOrNull()

    private fun sessionCookie(resp: Response): String? =
        resp.headers("Set-Cookie").firstNotNullOfOrNull { header ->
            header.split(';').first().trim().takeIf { it.startsWith("session=") }
                ?.removePrefix("session=")?.takeIf { it.isNotBlank() }
        }

    private fun fmt(d: Double) = String.format(Locale.US, "%.3f", d)

    companion object {
        /** Percent-encodes a path segment (UTF-8), keeping only unreserved characters. */
        fun encodeSegment(seg: String): String = buildString {
            for (b in seg.toByteArray(Charsets.UTF_8)) {
                val c = b.toInt() and 0xFF
                if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c.toChar() in "-._~")
                    append(c.toChar())
                else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
            }
        }

        fun normalizeServer(input: String): String {
            var s = input.trim().trimEnd('/')
            if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
            return s
        }
    }
}
