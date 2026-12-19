package app.ganymedetv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import app.ganymedetv.AppLanguage
import app.ganymedetv.GanymedeApp
import app.ganymedetv.R
import app.ganymedetv.data.Vod
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Video on the left, synced chat on the right.
 *
 * Remote (controls hidden):
 *  OK / Play-Pause  pause or resume
 *  Left / Right     back / forward 10 s (hold to go faster)
 *  Up               show the controls (progress bar)
 *  Down / Menu      chat settings (side, over the video, hidden, background, text size)
 *  CH+ / CH-        chat over the video: position / height (like SmartTwitchTV)
 *                   chat beside the video: left-right side / width
 *  Back             leave (progress is saved)
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private val app get() = application as GanymedeApp
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var chatView: ComposeView
    private lateinit var menuView: ComposeView
    private lateinit var root: FrameLayout
    private lateinit var playerFrame: FrameLayout

    private var settings by mutableStateOf(ChatSettings())
    private var menuOpen = false
    private var menuRow by mutableStateOf(ChatMenuRow.MODE)
    private val closeMenu = Runnable { setMenu(false) }
    private lateinit var overlay: TextView
    private lateinit var chat: ChatController

    private var vod: Vod? = null
    private var vodId = ""
    private var finishedSent = false
    private var lastSaved = -1

    private val ui = Handler(Looper.getMainLooper())
    private val hideOverlay = Runnable { overlay.visibility = View.GONE }
    private var seekTarget = -1L
    private val endSeek = Runnable { seekTarget = -1L }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)
        vodId = intent.getStringExtra(EXTRA_ID).orEmpty()

        root = findViewById(R.id.root)
        playerFrame = findViewById(R.id.player_frame)
        playerView = findViewById(R.id.player_view)
        chatView = findViewById(R.id.chat_view)
        menuView = findViewById(R.id.menu_view)
        overlay = findViewById(R.id.seek_overlay)

        settings = ChatSettings.load(this)
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) root.post { applyLayout() }
        }

        player = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        playerView.player = player
        playerView.controllerAutoShow = false
        playerView.controllerShowTimeoutMs = 4_000
        playerView.setShowNextButton(false)
        playerView.setShowPreviousButton(false)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                showOverlay(getString(R.string.player_error, error.errorCodeName), 8_000)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveProgress()
            }
        })

        chat = ChatController(app.api, vodId, lifecycleScope)
        chatView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        chatView.setContent { ChatPanel(chat, settings) }
        menuView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        menuView.setContent { ChatMenu(settings, menuRow) }

        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val v = runCatching { app.api.vod(vodId) }.getOrElse {
            Toast.makeText(this, getString(R.string.player_not_found, it.message ?: ""), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        vod = v

        // Resume where this user stopped, on the TV or in the web player.
        val progress = runCatching { app.api.progress(vodId) }.getOrNull()
        var startMs = 0L
        if (progress != null && progress.status != "finished" && progress.time > 0 &&
            (v.duration == 0 || progress.time < v.duration - 20)
        ) {
            startMs = progress.time * 1000L
            showOverlay(getString(R.string.player_resume, formatTime(startMs)), 2_500)
        }

        player.setMediaItem(MediaItem.fromUri(app.api.mediaUrl(v.videoPath)), startMs)
        player.prepare()
        player.playWhenReady = true
        app.api.startPlayback(vodId)

        chat.start()
        lifecycleScope.launch {
            while (isActive) {
                if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
                    chat.tick(player.currentPosition / 1000.0)
                }
                delay(250)
            }
        }
        // Same rhythm as the web player: progress every 10 s while playing.
        lifecycleScope.launch {
            while (isActive) {
                delay(10_000)
                if (player.isPlaying) saveProgress()
            }
        }
    }

    private fun saveProgress() {
        val v = vod ?: return
        val seconds = (player.currentPosition / 1000).toInt()
        if (seconds <= 0 || seconds == lastSaved) return
        lastSaved = seconds
        val done = v.duration > 0 && seconds.toDouble() / v.duration >= 0.98
        val api = app.api
        app.appScope.launch {
            runCatching { api.updateProgress(v.id, seconds) }
            if (done && !finishedSent) {
                finishedSent = true
                runCatching { api.markFinished(v.id) }
            }
        }
    }

    // ---------- Remote control ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN

        if (menuOpen) {
            if (down) menuKey(code)
            return true
        }

        // Chat shortcuts work whether the controls are shown or not.
        when (code) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                if (down && event.repeatCount == 0) channelKey(up = true); return true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                if (down && event.repeatCount == 0) channelKey(up = false); return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (down && event.repeatCount == 0) { playerView.hideController(); setMenu(true) }
                return true
            }
        }

        if (playerView.isControllerFullyVisible) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) playerView.hideController()
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                if (down && event.repeatCount == 0) togglePlay()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (down) player.play(); return true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (down) player.pause(); return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                if (down) seekBy(-step(event.repeatCount)); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                if (down) seekBy(step(event.repeatCount)); return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (down) playerView.showController(); return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down && event.repeatCount == 0) setMenu(true); return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // ---------- Chat layout ----------

    private fun channelKey(up: Boolean) {
        val s = settings
        when (s.mode) {
            ChatMode.OVERLAY -> {
                val n = if (up) s.nextPosition() else s.nextSize()
                updateSettings(n)
                showOverlay(
                    if (up) getString(R.string.player_chat_position, getString(n.positionLabel()))
                    else getString(R.string.player_chat_height, (n.heightFraction * 100).toInt()),
                    1_200,
                )
            }
            ChatMode.SIDE -> {
                val n = if (up) s.copy(sideRight = !s.sideRight)
                else s.copy(sideWidth = (s.sideWidth + 1) % ChatSettings.SIDE_WIDTHS.size)
                updateSettings(n)
                showOverlay(
                    if (up) getString(if (n.sideRight) R.string.player_chat_right else R.string.player_chat_left)
                    else getString(R.string.player_chat_width, (n.sideFraction * 100).toInt()),
                    1_200,
                )
            }
            ChatMode.HIDDEN -> showOverlay(getString(R.string.player_chat_hidden), 1_500)
        }
    }

    private fun menuKey(code: Int) {
        val rows = ChatMenuRow.entries.filter { it.visibleFor(settings) }
        val i = rows.indexOf(menuRow).coerceAtLeast(0)
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> menuRow = rows[(i - 1 + rows.size) % rows.size]
            KeyEvent.KEYCODE_DPAD_DOWN -> menuRow = rows[(i + 1) % rows.size]
            KeyEvent.KEYCODE_DPAD_LEFT -> updateSettings(menuRow.change(settings, -1))
            KeyEvent.KEYCODE_DPAD_RIGHT -> updateSettings(menuRow.change(settings, +1))
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> channelKey(up = true)
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> channelKey(up = false)
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> setMenu(false)
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> togglePlay()
        }
        // Rows depend on the mode: keep the selection on a visible one.
        if (!menuRow.visibleFor(settings)) menuRow = ChatMenuRow.MODE
        ui.removeCallbacks(closeMenu)
        ui.postDelayed(closeMenu, MENU_TIMEOUT)
    }

    private fun setMenu(open: Boolean) {
        menuOpen = open
        ui.removeCallbacks(closeMenu)
        if (open) {
            if (!menuRow.visibleFor(settings)) menuRow = ChatMenuRow.MODE
            ui.postDelayed(closeMenu, MENU_TIMEOUT)
        }
        menuView.visibility = if (open) View.VISIBLE else View.GONE
        placeMenu()
    }

    private fun updateSettings(s: ChatSettings) {
        if (s == settings) return
        settings = s
        s.save(this)
        applyLayout()
    }

    /** Places the player and the chat: side by side, or the chat floating over the video. */
    private fun applyLayout() {
        val w = root.width
        val h = root.height
        if (w == 0 || h == 0) return
        val s = settings
        val pp = playerFrame.layoutParams as FrameLayout.LayoutParams
        val cp = chatView.layoutParams as FrameLayout.LayoutParams
        pp.leftMargin = 0; pp.rightMargin = 0
        cp.leftMargin = 0; cp.topMargin = 0; cp.rightMargin = 0; cp.bottomMargin = 0

        when (s.mode) {
            ChatMode.HIDDEN -> chatView.visibility = View.GONE
            ChatMode.SIDE -> {
                val cw = (w * s.sideFraction).toInt()
                cp.width = cw
                cp.height = FrameLayout.LayoutParams.MATCH_PARENT
                cp.gravity = if (s.sideRight) Gravity.END or Gravity.TOP else Gravity.START or Gravity.TOP
                if (s.sideRight) pp.rightMargin = cw else pp.leftMargin = cw
                chatView.visibility = View.VISIBLE
            }
            ChatMode.OVERLAY -> {
                val (left, top, cw, ch) = s.overlayRect(w, h)
                cp.width = cw
                cp.height = ch
                cp.gravity = Gravity.START or Gravity.TOP
                cp.leftMargin = left
                cp.topMargin = top
                chatView.visibility = View.VISIBLE
            }
        }
        playerFrame.layoutParams = pp
        chatView.layoutParams = cp
        placeMenu()
    }

    /** The menu goes on the side away from the chat. */
    private fun placeMenu() {
        val s = settings
        val chatOnLeft = (s.mode == ChatMode.SIDE && !s.sideRight) || (s.mode == ChatMode.OVERLAY && s.cell.first == 0)
        val mp = menuView.layoutParams as FrameLayout.LayoutParams
        val margin = (40 * resources.displayMetrics.density).toInt()
        mp.gravity = Gravity.CENTER_VERTICAL or (if (chatOnLeft) Gravity.END else Gravity.START)
        mp.marginStart = margin
        mp.marginEnd = margin
        menuView.layoutParams = mp
    }

    private fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
            playerView.showController()
        } else {
            player.play()
            showOverlay("▶", 600)
        }
    }

    private fun step(repeat: Int): Long = when {
        repeat < 10 -> 10_000L
        repeat < 30 -> 30_000L
        else -> 60_000L
    }

    private fun seekBy(delta: Long) {
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val from = if (seekTarget >= 0) seekTarget else player.currentPosition
        seekTarget = (from + delta).coerceIn(0, duration)
        player.seekTo(seekTarget)
        val sign = if (delta < 0) "⏪" else "⏩"
        val total = if (duration != Long.MAX_VALUE) " / ${formatTime(duration)}" else ""
        showOverlay("$sign  ${formatTime(seekTarget)}$total", 1_200)
        ui.removeCallbacks(endSeek)
        ui.postDelayed(endSeek, 800)
    }

    private fun showOverlay(text: String, durationMs: Long) {
        overlay.text = text
        overlay.visibility = View.VISIBLE
        ui.removeCallbacks(hideOverlay)
        ui.postDelayed(hideOverlay, durationMs)
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        player.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        ui.removeCallbacksAndMessages(null)
        player.release()
    }

    companion object {
        private const val EXTRA_ID = "vod_id"
        private const val MENU_TIMEOUT = 8_000L

        fun start(context: Context, vodId: String) {
            context.startActivity(Intent(context, PlayerActivity::class.java).putExtra(EXTRA_ID, vodId))
        }

        fun formatTime(ms: Long): String {
            val s = ms / 1000
            val h = s / 3600
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
        }
    }
}
