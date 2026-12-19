package app.ganymedetv

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Imitates the parts of Ganymede's API the app uses, with the same JSON shapes,
 * status codes and session-cookie behaviour as the Go server.
 */
class FakeGanymede : Dispatcher() {
    var sessionToken = "tok-1"
    var loginCount = 0
    val progressPosts = CopyOnWriteArrayList<String>()
    val statusPosts = CopyOnWriteArrayList<String>()
    val chatRequests = CopyOnWriteArrayList<String>()
    var storedProgress: String? = """{"id":"p1","vod_id":"$VOD","user_id":"u1","time":1234,"status":"in_progress"}"""

    // One comment per second for 10 minutes.
    private val comments = (0 until 600).map { i -> comment(i) }

    private fun comment(i: Int): Pair<Double, String> {
        val off = i + 0.5
        val fragments = when (i % 3) {
            0 -> """[{"text":"salut chat catJAM ok","emoticon":null}]"""
            1 -> """[{"text":"Kappa","emoticon":{"emoticon_id":"25","emoticon_set_id":""}},{"text":" lol","emoticon":null}]"""
            else -> """[{"text":"message $i","emoticon":null}]"""
        }
        val badges = if (i % 2 == 0) """[{"_id":"subscriber","version":"12"},{"_id":"no_audio","version":"1"}]""" else "[]"
        return off to """{"_id":"c$i","created_at":"","updated_at":"","channel_id":"1","content_type":"video","content_id":"9",
            "content_offset_seconds":$off,"commenter":{"display_name":"User$i","_id":"$i","name":"user$i","type":"user","bio":null,"created_at":"","updated_at":"","logo":""},
            "source":"chat","state":"published","message":{"body":"x","bits_spent":0,"fragments":$fragments,"is_action":false,
            "user_badges":$badges,"user_color":${if (i % 4 == 0) "null" else "\"#0000FF\""},"user_notice_params":{"msg_id":null},"emoticons":[]},"more_replies":false}"""
    }

    private fun ok(data: String, msg: String = "ok") =
        MockResponse().setHeader("Content-Type", "application/json").setBody("""{"success":true,"data":$data,"message":"$msg"}""")

    private fun err(code: Int, msg: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody("""{"success":false,"data":null,"message":"$msg"}""")

    private fun authed(r: RecordedRequest) = r.getHeader("Cookie")?.contains("session=$sessionToken") == true

    override fun dispatch(request: RecordedRequest): MockResponse {
        val url = request.requestUrl!!
        val path = url.encodedPath
        return when {
            path == "/api/v1/auth/login" -> {
                val body = request.body.readUtf8()
                if (body.contains("\"admin\"") && body.contains("\"ganymede\"")) {
                    loginCount++
                    sessionToken = "tok-${loginCount + 1}"
                    ok("""{"id":"u1","username":"admin","role":"admin"}""", "successfully logged in")
                        .addHeader("Set-Cookie", "session=$sessionToken; Path=/; Expires=Mon, 18 Jan 2027 00:00:00 GMT; HttpOnly; SameSite=Lax")
                } else err(400, "invalid username or password")
            }
            path == "/api/v1/vod/paginate" -> ok(
                """{"offset":0,"limit":40,"total_count":1,"pages":1,"data":[{"id":"$VOD","title":"Stream de test","type":"archive","duration":600,
                "video_path":"/data/videos/ma chaîne/vid #1.mp4","web_thumbnail_path":"/data/videos/x/thumb.webp","status":"completed",
                "streamed_at":"2026-12-18T20:01:02-06:00","edges":{"channel":{"id":"ch1","name":"streamer","display_name":"Streamer"}}}]}"""
            )
            path == "/api/v1/vod/$VOD" -> ok("""{"id":"$VOD","title":"Stream de test","duration":600,"video_path":"/data/videos/a.mp4","edges":{}}""")
            path == "/api/v1/playback/$VOD" -> when {
                !authed(request) -> err(401, "Unauthorized")
                storedProgress == null -> err(200, "playback not found")
                else -> ok(storedProgress!!)
            }
            path == "/api/v1/playback/progress" -> if (!authed(request)) err(401, "Unauthorized") else {
                progressPosts += request.body.readUtf8(); ok("\"\"")
            }
            path == "/api/v1/playback/status" -> if (!authed(request)) err(401, "Unauthorized") else {
                statusPosts += request.body.readUtf8(); ok("\"\"")
            }
            path == "/api/v1/vod/$VOD/chat/emotes" -> {
                val png = Base64.getEncoder().encodeToString(byteArrayOf(-119, 80, 78, 71))
                ok(
                    """[{"id":"25","name":"","url":"https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/1.0","type":"twitch","source":"twitch","width":28,"height":28},
                    {"id":"7tv1","name":"catJAM","url":"$png","type":"embed","width":112,"height":28}]"""
                )
            }
            path == "/api/v1/vod/$VOD/chat/badges" -> ok(
                """[{"version":"12","name":"subscriber","image_url_1x":"data:image/png;base64,iVBORw==","title":"1-Year Subscriber"},
                {"version":"1","name":"moderator","image_url_1x":"https://static-cdn.jtvnw.net/badges/v1/mod/1","title":"Moderator"}]"""
            )
            path == "/api/v1/vod/$VOD/chat" -> {
                val start = url.queryParameter("start")!!.toDouble()
                val end = url.queryParameter("end")!!.toDouble()
                chatRequests += "range $start-$end"
                ok(comments.filter { it.first >= start && it.first <= end }.joinToString(",", "[", "]") { it.second })
            }
            path == "/api/v1/vod/$VOD/chat/seek" -> {
                val start = url.queryParameter("start")!!.toDouble()
                val count = url.queryParameter("count")!!.toInt()
                chatRequests += "seek $start"
                // Same as Ganymede: first index >= start, then walk backwards.
                val i = comments.indexOfFirst { it.first >= start }.let { if (it < 0) comments.size - 1 else it }
                val out = (i downTo 0).take(count).map { comments[it].second }
                ok(out.joinToString(",", "[", "]"))
            }
            else -> err(404, "not found: $path")
        }
    }

    companion object {
        const val VOD = "0b8f6c3e-1111-4222-8333-944455556666"
    }
}
