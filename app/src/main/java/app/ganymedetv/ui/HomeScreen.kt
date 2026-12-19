@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)

package app.ganymedetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.Card
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Text
import app.ganymedetv.BuildConfig
import app.ganymedetv.R
import app.ganymedetv.data.Channel
import app.ganymedetv.data.GanymedeApi
import app.ganymedetv.data.Playback
import app.ganymedetv.data.Vod
import app.ganymedetv.player.PlayerActivity
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val PAGE = 40

@Composable
fun HomeScreen(api: GanymedeApi, refreshKey: Int, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var channelId by remember { mutableStateOf<String?>(null) }
    val vods = remember { mutableStateListOf<Vod>() }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    var progress by remember { mutableStateOf<Map<String, Playback>>(emptyMap()) }
    var resume by remember { mutableStateOf<List<Pair<Vod, Playback>>>(emptyList()) }
    val firstFocus = remember { FocusRequester() }
    var focusedOnce by remember { mutableStateOf(false) }

    fun loadMore() {
        if (loading) return
        loading = true
        val channel = channelId
        scope.launch {
            runCatching { api.vods(vods.size, PAGE, channel) }
                .onSuccess { page ->
                    if (channel == channelId) {
                        vods.addAll(page.data.orEmpty())
                        total = page.totalCount
                        error = null
                    }
                }
                .onFailure { error = it.message ?: it.javaClass.simpleName }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        channels = runCatching { api.channels() }.getOrDefault(emptyList()).sortedBy { it.displayName.lowercase() }
    }
    LaunchedEffect(channelId) {
        vods.clear()
        total = 0
        loading = false
        loadMore()
    }
    LaunchedEffect(refreshKey) {
        progress = runCatching { api.allProgress() }.getOrDefault(emptyList()).associateBy { it.vodId }
        resume = runCatching { api.lastPlaybacks() }.getOrDefault(emptyList())
            .mapNotNull { p -> if (p.vod != null && p.playback != null) p.vod to p.playback else null }
    }
    LaunchedEffect(vods.size, resume.size) {
        if (!focusedOnce && (vods.isNotEmpty() || resume.isNotEmpty())) {
            focusedOnce = runCatching { firstFocus.requestFocus() }.isSuccess
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxSize().background(Background),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.app_name), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Accent)
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    fontSize = 13.sp,
                    color = TextMuted.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 10.dp, top = 8.dp),
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.home_settings))
                }
            }
        }

        if (resume.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle(stringResource(R.string.home_continue))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(resume, key = { "r" + it.first.id }) { (vod, pb) ->
                            val mod = if (vod.id == resume.first().first.id) Modifier.focusRequester(firstFocus) else Modifier
                            VodCard(api, vod, pb, locale, mod.width(300.dp)) { PlayerActivity.start(ctx, vod.id) }
                        }
                    }
                }
            }
        }

        if (channels.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    item {
                        FilterChip(selected = channelId == null, onClick = { channelId = null }) { Text(stringResource(R.string.home_all_channels)) }
                    }
                    items(channels, key = { it.id }) { ch ->
                        FilterChip(selected = channelId == ch.id, onClick = { channelId = ch.id }) {
                            Text(ch.displayName.ifBlank { ch.name })
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionTitle(if (total > 0) pluralStringResource(R.plurals.home_videos_count, total, total) else stringResource(R.string.home_videos_title))
        }

        error?.let { msg ->
            item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.home_load_error, msg), color = Color(0xFFFF6B6B)) }
        }

        itemsIndexed(vods, key = { _, v -> v.id }) { index, vod ->
            if (index >= vods.size - 8 && vods.size < total) LaunchedEffect(vods.size) { loadMore() }
            val mod = if (index == 0 && resume.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier
            VodCard(api, vod, progress[vod.id], locale, mod) { PlayerActivity.start(ctx, vod.id) }
        }

        if (!loading && vods.isEmpty() && error == null) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.home_empty), color = TextMuted) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFEFEFF1))
}

@Composable
private fun VodCard(api: GanymedeApi, vod: Vod, playback: Playback?, locale: Locale, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF26262C))) {
            AsyncImage(
                model = api.mediaUrl(vod.thumbnail),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (vod.duration > 0) {
                Text(
                    PlayerActivity.formatTime(vod.duration * 1000L),
                    fontSize = 12.sp,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (playback?.status == "finished") {
                Text(
                    stringResource(R.string.home_watched),
                    fontSize = 12.sp,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Accent, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            } else if (playback != null && vod.duration > 0 && playback.time > 0) {
                val fraction = (playback.time.toFloat() / vod.duration).coerceIn(0f, 1f)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(Accent))
                }
            }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                vod.title.ifBlank { stringResource(R.string.home_untitled) },
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = Color(0xFFEFEFF1),
            )
            Text(
                listOf(vod.channelName, formatDate(vod.streamedAt, locale)).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 12.sp,
                maxLines = 1,
                color = TextMuted,
            )
        }
    }
}

/** Medium date in the app's language: "Dec 18, 2026" / "18 déc. 2026". */
private fun formatDate(iso: String, locale: Locale): String = runCatching {
    OffsetDateTime.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
}.getOrDefault("")
