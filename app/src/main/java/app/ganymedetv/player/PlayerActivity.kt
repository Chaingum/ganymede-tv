package app.ganymedetv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
 *  Down / Menu      show or hide the chat
 *  Back             leave (progress is saved)
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private val app get() = application as GanymedeApp
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var chatView: ComposeView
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)
        vodId = intent.getStringExtra(EXTRA_ID).orEmpty()

        playerView = findViewById(R.id.player_view)
        chatView = findViewById(R.id.chat_view)
        overlay = findViewById(R.id.seek_overlay)

        // Chat takes about a quarter of the screen.
        chatView.layoutParams = chatView.layoutParams.apply {
            width = (resources.displayMetrics.widthPixels * 0.26f).toInt()
        }
        chatView.visibility = if (app.prefs.chatVisible) View.VISIBLE else View.GONE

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
                showOverlay("Lecture impossible : ${error.errorCodeName}", 8_000)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveProgress()
            }
        })

        chat = ChatController(app.api, vodId, lifecycleScope)
        chatView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        chatView.setContent { ChatPanel(chat) }

        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val v = runCatching { app.api.vod(vodId) }.getOrElse {
            Toast.makeText(this, "Vidéo introuvable : ${it.message}", Toast.LENGTH_LONG).show()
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
            showOverlay("Reprise à ${formatTime(startMs)}", 2_500)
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
        if (playerView.isControllerFullyVisible) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) playerView.hideController()
                return true
            }
            if (code == KeyEvent.KEYCODE_MENU) return handleChatToggle(event)
            return super.dispatchKeyEvent(event)
        }

        when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) togglePlay()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (event.action == KeyEvent.ACTION_DOWN) player.play(); return true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (event.action == KeyEvent.ACTION_DOWN) player.pause(); return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                if (event.action == KeyEvent.ACTION_DOWN) seekBy(-step(event.repeatCount)); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                if (event.action == KeyEvent.ACTION_DOWN) seekBy(step(event.repeatCount)); return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (event.action == KeyEvent.ACTION_DOWN) playerView.showController(); return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU -> return handleChatToggle(event)
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleChatToggle(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val show = chatView.visibility != View.VISIBLE
            chatView.visibility = if (show) View.VISIBLE else View.GONE
            app.prefs.chatVisible = show
            showOverlay(if (show) "Chat affiché" else "Chat masqué", 1_000)
        }
        return true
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
