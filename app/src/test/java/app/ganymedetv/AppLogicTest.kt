package app.ganymedetv

import app.ganymedetv.data.GanymedeApi
import app.ganymedetv.data.SessionStore
import app.ganymedetv.player.ChatController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class MemoryStore : SessionStore {
    override var serverUrl = ""
    override var username = ""
    override var password = ""
    override var session = ""
}

class AppLogicTest {
    /** Plays the role of Android's main thread. */
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var fake: FakeGanymede
    private lateinit var prefs: MemoryStore
    private lateinit var api: GanymedeApi

    @Before
    fun setUp() {
        fake = FakeGanymede()
        server = MockWebServer().apply { dispatcher = fake; start() }
        prefs = MemoryStore()
        api = GanymedeApi(prefs, OkHttpClient())
    }

    @After
    fun tearDown() = server.shutdown()

    private val base get() = server.url("/").toString().trimEnd('/')

    @Test
    fun loginKeepsSessionAndCredentials() = runBlocking {
        val user = api.login(base.removePrefix("http://"), "admin", "ganymede")
        assertEquals("admin", user.username)
        assertEquals(base, prefs.serverUrl)          // http:// added automatically
        assertEquals(fake.sessionToken, prefs.session)
        assertEquals("ganymede", prefs.password)
    }

    @Test
    fun wrongPasswordIsRejected() = runBlocking {
        val e = runCatching { api.login(base, "admin", "nope") }.exceptionOrNull()
        assertEquals(400, (e as app.ganymedetv.data.ApiException).code)
        assertEquals("", prefs.session)
    }

    @Test
    fun progressIsReadAndWrittenWithSession() = runBlocking {
        api.login(base, "admin", "ganymede")
        assertEquals(1234, api.progress(FakeGanymede.VOD)!!.time)
        api.updateProgress(FakeGanymede.VOD, 1500)
        api.updateProgress(FakeGanymede.VOD, 0) // never sent: Ganymede rejects 0
        assertEquals(1, fake.progressPosts.size)
        assertTrue(fake.progressPosts[0].contains("\"time\":1500"))
        fake.storedProgress = null
        assertNull(api.progress(FakeGanymede.VOD)) // "playback not found" comes back as success:false
    }

    @Test
    fun expiredSessionLogsInAgainByItself() = runBlocking {
        api.login(base, "admin", "ganymede")
        fake.sessionToken = "server-forgot-it"   // session expired on the server
        api.markFinished(FakeGanymede.VOD)
        assertEquals(2, fake.loginCount)
        assertEquals(1, fake.statusPosts.size)
        assertEquals(fake.sessionToken, prefs.session)
    }

    @Test
    fun vodListAndMediaUrls() = runBlocking {
        prefs.serverUrl = base
        val page = api.vods(0, 40, null)
        val vod = page.data!!.single()
        assertEquals(1, page.totalCount)
        assertEquals("Streamer", vod.channelName)
        assertEquals("$base/data/videos/ma%20cha%C3%AEne/vid%20%231.mp4", api.mediaUrl(vod.videoPath))
        assertEquals("$base/data/videos/x/thumb.webp", api.mediaUrl(vod.thumbnail))
    }

    // ---------- Chat sync ----------

    /** Waits until the controller has no request in flight, however slow the machine (up to 10 s). */
    private fun ChatController.awaitIdle() {
        val deadline = System.currentTimeMillis() + 10_000
        while (!runBlocking(main) { isIdle }) {
            check(System.currentTimeMillis() < deadline) { "chat still loading after 10 s" }
            Thread.sleep(10)
        }
    }

    /** One tick at time t, then until what it asked for has arrived and been shown. */
    private fun ChatController.at(t: Double) {
        runBlocking(main) { tick(t) }
        awaitIdle()
        runBlocking(main) { tick(t) }
        awaitIdle()
    }

    private fun chat(): ChatController {
        prefs.serverUrl = base
        val c = ChatController(api, FakeGanymede.VOD, CoroutineScope(main))
        runBlocking(main) { c.start() }
        c.awaitIdle()
        return c
    }

    private fun ChatController.texts() = runBlocking(main) { lines.toList() }.map { Regex("User\\d+").find(it.text.text)!!.value }

    @Test
    fun chatFollowsVideoTime() {
        val c = chat()
        assertNull(c.status)
        // Start at 100 s: the panel is filled with the messages just before.
        c.at(100.0)
        val firstBatch = c.texts().size
        assertTrue("backfill expected, got $firstBatch", firstBatch in 20..31)
        assertEquals("User99", c.texts().last())
        // Normal playback: only messages up to the current time appear, in order, without duplicates.
        var t = 100.0
        repeat(40) { t += 0.25; c.at(t) }
        assertEquals("User109", c.texts().last())
        val names = c.texts()
        assertEquals(names.size, names.toSet().size)
        assertFalse("User110" in names)
    }

    @Test
    fun jumpingInTheVideoResetsTheChat() {
        val c = chat()
        c.at(10.0)
        c.at(10.25)
        c.at(400.0)   // seek forward
        assertEquals("User399", c.texts().last())
        assertFalse("User9" in c.texts() || "User10" in c.texts())
        assertTrue(fake.chatRequests.any { it.startsWith("seek 400") })
        c.at(50.0)    // seek back
        assertEquals("User49", c.texts().last())
        assertFalse("User399" in c.texts())
    }

    @Test
    fun emotesAndBadgesBecomePictures() {
        val c = chat()
        c.at(20.0)
        val withThirdParty = c.lines.first { it.text.text.contains("catJAM") }
        val withTwitch = c.lines.first { it.text.text.contains("Kappa") }
        fun inlineIds(l: app.ganymedetv.player.ChatLine) =
            l.text.getStringAnnotations(0, l.text.length).filter { it.tag == "androidx.compose.foundation.text.inlineContent" }.map { it.item }
        assertTrue(inlineIds(withThirdParty).contains("e:7tv1"))
        assertTrue(inlineIds(withTwitch).contains("e:25"))
        // Subscriber badge shown, no_audio ignored.
        assertTrue(inlineIds(withThirdParty).contains("b:subscriber/12"))
        assertFalse(inlineIds(withThirdParty).any { it.contains("no_audio") })
        assertTrue(c.assets.inline.keys.containsAll(listOf("e:7tv1", "e:25", "b:subscriber/12")))
    }
}
