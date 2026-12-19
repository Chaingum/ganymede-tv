package app.ganymedetv.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// Shapes follow Ganymede's Go structs (ent.Vod, chat.Comment, platform.Emote, ...).
// Every field has a default because Go omits empty values (omitempty).

@Serializable
data class Channel(
    val id: String = "",
    val name: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("image_path") val imagePath: String = "",
)

@Serializable
data class VodEdges(val channel: Channel? = null)

@Serializable
data class Vod(
    val id: String = "",
    val title: String = "",
    val type: String = "",
    val status: String = "",
    val duration: Int = 0,
    @SerialName("thumbnail_path") val thumbnailPath: String = "",
    @SerialName("web_thumbnail_path") val webThumbnailPath: String = "",
    @SerialName("video_path") val videoPath: String = "",
    @SerialName("streamed_at") val streamedAt: String = "",
    val edges: VodEdges = VodEdges(),
) {
    val channelName: String get() = edges.channel?.displayName?.ifBlank { null } ?: edges.channel?.name ?: ""
    val thumbnail: String get() = webThumbnailPath.ifBlank { thumbnailPath }
}

@Serializable
data class VodPage(
    @SerialName("total_count") val totalCount: Int = 0,
    val pages: Int = 0,
    val data: List<Vod>? = null,
)

@Serializable
data class Playback(
    @SerialName("vod_id") val vodId: String = "",
    val time: Int = 0,
    val status: String = "",
)

@Serializable
data class PlaybackWithVod(val playback: Playback? = null, val vod: Vod? = null)

@Serializable
data class LastPlaybacks(val data: List<PlaybackWithVod>? = null)

@Serializable
data class User(val id: String = "", val username: String = "")

// ---- Chat ----

@Serializable
data class Commenter(
    @SerialName("_id") val id: String = "",
    @SerialName("display_name") val displayName: String = "",
    val name: String = "",
)

@Serializable
data class FragmentEmoticon(@SerialName("emoticon_id") val emoticonId: String = "")

@Serializable
data class Fragment(val text: String = "", val emoticon: FragmentEmoticon? = null)

@Serializable
data class UserBadge(
    @SerialName("_id") val id: String = "",
    val version: JsonElement? = null,
) {
    val versionString: String get() = (version as? JsonPrimitive)?.contentOrNull ?: ""
}

@Serializable
data class UserNoticeParams(
    @SerialName("msg_id") val msgId: JsonElement? = null,
    @SerialName("system_msg") val systemMsg: String? = null,
) {
    val msgIdString: String get() = (msgId as? JsonPrimitive)?.contentOrNull ?: ""
}

@Serializable
data class Reply(
    @SerialName("parent_display_name") val parentDisplayName: String = "",
    @SerialName("parent_msg_body") val parentMsgBody: String = "",
)

@Serializable
data class Message(
    val body: String = "",
    val fragments: List<Fragment>? = null,
    @SerialName("user_badges") val userBadges: List<UserBadge>? = null,
    @SerialName("user_color") val userColor: String? = null,
    @SerialName("is_action") val isAction: Boolean = false,
    @SerialName("bits_spent") val bitsSpent: Long = 0,
    @SerialName("user_notice_params") val userNoticeParams: UserNoticeParams? = null,
    val reply: Reply? = null,
)

@Serializable
data class Comment(
    @SerialName("_id") val id: String = "",
    @SerialName("content_offset_seconds") val offset: Double = 0.0,
    val commenter: Commenter? = null,
    val message: Message = Message(),
)

@Serializable
data class Emote(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val type: String = "",
    val source: String = "",
    val width: Long = 0,
    val height: Long = 0,
)

@Serializable
data class Badge(
    val name: String = "",
    val version: String = "",
    val title: String = "",
    @SerialName("image_url_1x") val imageUrl1x: String = "",
    @SerialName("image_url_2x") val imageUrl2x: String = "",
)
