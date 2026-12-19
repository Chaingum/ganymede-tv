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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
private val ROW_BLEED = 24.dp

/**
 * A selectable card: its focus requester, its presence on screen (kept in [composed], so the
 * screen never sends the focus to a card that is not laid out) and a callback when it gains or loses the focus.
 */
private fun Modifier.card(key: String, requester: FocusRequester, composed: MutableSet<String>, onFocus: (String, Boolean) -> Unit) =
    focusRequester(requester)
        .onFocusChanged { onFocus(key, it.hasFocus) }
        .then(DisposeTracker(key, composed))

/** Keeps [composed] up to date: a card is in it while it is laid out. */
private class DisposeTracker(val key: String, val composed: MutableSet<String>) : ModifierNodeElement<DisposeTrackerNode>() {
    override fun create() = DisposeTrackerNode(key, composed)
    override fun update(node: DisposeTrackerNode) { node.key = key; node.composed = composed }
    override fun equals(other: Any?) = other is DisposeTracker && other.key == key
    override fun hashCode() = key.hashCode()
}

private class DisposeTrackerNode(var key: String, var composed: MutableSet<String>) : Modifier.Node() {
    override fun onAttach() { composed += key }
    override fun onDetach() { composed -= key }
}

/** Lets a row reach [amount] beyond its parent on both sides (into the screen margin). */
private fun Modifier.bleed(amount: Dp) = layout { measurable, constraints ->
    val extra = (amount * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra)
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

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
    // ---- Selection ------------------------------------------------------------------------
    // Like SmartTwitchTV, the screen decides where the selection goes instead of letting Android
    // pick the first element (the gear). `selected` is the card to select whenever the focus
    // enters this screen: at start-up, and when the window gets the focus back after the player.
    // It follows the remote, so coming back from a video lands on the card that was opened.
    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val composed = remember { HashSet<String>() } // cards currently laid out
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var resumeLoaded by remember { mutableStateOf(false) }
    var firstPageLoaded by remember { mutableStateOf(false) }
    val ready = resumeLoaded && firstPageLoaded

    /** Where the focus goes when it enters the screen. */
    fun entryPoint(): FocusRequester {
        val key = selected
        return when {
            key != null && key in composed -> requester(key)
            !ready -> FocusRequester.Cancel // nothing selected while loading, rather than the gear
            else -> FocusRequester.Default
        }
    }

    // Safety net: when the window gets the focus back, if after two frames no card holds it,
    // put it back on the selected card (too short to undo a move made on the remote).
    var cardFocused by remember { mutableStateOf<String?>(null) }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(Unit) {
        snapshotFlow { windowInfo.isWindowFocused }.collect { focused ->
            val key = selected
            if (!focused || !ready || key == null || key !in composed) return@collect
            withFrameNanos { }
            withFrameNanos { }
            if (cardFocused == null) runCatching { requester(key).requestFocus() }
        }
    }

    fun play(vod: Vod) = PlayerActivity.start(ctx, vod.id)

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
            firstPageLoaded = true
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
        if (!resumeLoaded) {
            // "Continue watching" is built once, when the app starts.
            resume = runCatching { api.lastPlaybacks() }.getOrDefault(emptyList())
                .mapNotNull { p -> if (p.vod != null && p.playback != null) p.vod to p.playback else null }
            resumeLoaded = true
        } else {
            // Back from the player: same cards in the same order, only the progress bars move.
            resume = resume.map { (vod, pb) -> vod to (progress[vod.id] ?: pb) }
        }
    }
    // First selection, once both lists are there: the most recently watched video (top left),
    // or the newest video when there is nothing to continue.
    LaunchedEffect(ready) {
        if (!ready || selected != null) return@LaunchedEffect
        val key = resume.firstOrNull()?.let { "r:${it.first.id}" } ?: vods.firstOrNull()?.let { "g:${it.id}" }
            ?: return@LaunchedEffect
        selected = key
        repeat(20) {
            withFrameNanos { }
            if (runCatching { requester(key).requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .focusProperties { enter = { entryPoint() } }
            .focusGroup(),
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
                    // The focused card grows by 10 %: the row is widened into the screen margin and padded,
                    // so the card has room to grow without being cut, while staying aligned with the grid.
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(horizontal = ROW_BLEED, vertical = 16.dp),
                        modifier = Modifier.bleed(ROW_BLEED),
                    ) {
                        items(resume, key = { "r" + it.first.id }) { (vod, pb) ->
                            VodCard(api, vod, pb, locale, Modifier.card("r:${vod.id}", requester("r:${vod.id}"), composed) { k, on -> if (on) selected = k; cardFocused = if (on) k else cardFocused.takeUnless { it == k } }.width(300.dp)) { play(vod) }
                        }
                    }
                }
            }
        }

        if (channels.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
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
            VodCard(api, vod, progress[vod.id], locale, Modifier.card("g:${vod.id}", requester("g:${vod.id}"), composed) { k, on -> if (on) selected = k; cardFocused = if (on) k else cardFocused.takeUnless { it == k } }) { play(vod) }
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
