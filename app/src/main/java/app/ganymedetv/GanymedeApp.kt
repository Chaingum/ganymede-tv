package app.ganymedetv

import android.app.Application
import android.os.Build
import app.ganymedetv.data.GanymedeApi
import app.ganymedetv.data.Prefs
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class GanymedeApp : Application(), ImageLoaderFactory {

    lateinit var prefs: Prefs
        private set
    lateinit var api: GanymedeApi
        private set

    /** For saves that must finish even after a screen is closed (playback progress). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            // The first chat request makes Ganymede load the whole chat file: allow time on a slow NAS.
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        api = GanymedeApi(prefs, http)
    }

    // Animated emotes (7TV, BTTV, FFZ, Twitch) are GIF or animated WebP.
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(http)
        .components {
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.20).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(150L * 1024 * 1024).build() }
        .crossfade(false)
        .build()
}
