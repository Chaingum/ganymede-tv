package app.ganymedetv.player

import android.content.Context
import androidx.annotation.StringRes
import app.ganymedetv.R
import app.ganymedetv.Txt

enum class ChatMode(@StringRes val label: Int) {
    SIDE(R.string.chat_mode_side), OVERLAY(R.string.chat_mode_overlay), HIDDEN(R.string.chat_mode_hidden)
}

/**
 * How the chat is shown. Positions and sizes follow SmartTwitchTV:
 * CH+ walks around the screen starting bottom-right, CH- steps through the heights.
 */
data class ChatSettings(
    val mode: ChatMode = ChatMode.SIDE,
    val sideRight: Boolean = true,
    val sideWidth: Int = 1,
    val position: Int = 0,
    val size: Int = 2,
    val opacity: Int = 2,
    val textSize: Int = 2,
) {
    val sideFraction get() = SIDE_WIDTHS[sideWidth]
    val heightFraction get() = HEIGHTS[size]
    /** Background alpha: always opaque beside the video, adjustable over it. */
    val backgroundAlpha get() = if (mode == ChatMode.OVERLAY) OPACITIES[opacity] else 1f
    val textSp get() = TEXT_SIZES[textSize]

    /** Column (0 left, 1 centre, 2 right) and row (0 top, 1 middle, 2 bottom). */
    val cell get() = POSITIONS[position]

    /** Chat box over the video, in pixels: left, top, width, height. Glued to the screen edges. */
    fun overlayRect(w: Int, h: Int): IntArray {
        val cw = (w * OVERLAY_WIDTH).toInt()
        val ch = minOf((h * heightFraction).toInt(), h)
        val (col, row) = cell
        val left = when (col) { 0 -> 0; 1 -> (w - cw) / 2; else -> w - cw }
        val top = when (row) { 0 -> 0; 1 -> (h - ch) / 2; else -> h - ch }
        return intArrayOf(left, top, cw, ch)
    }

    /**
     * Which corners to round (top-left, top-right, bottom-right, bottom-left):
     * only those away from both screen edges they could touch.
     */
    fun roundedCorners(): BooleanArray {
        val (col, row) = cell
        val full = heightFraction >= 1f
        val left = col == 0
        val right = col == 2
        val top = row == 0 || full
        val bottom = row == 2 || full
        return booleanArrayOf(!top && !left, !top && !right, !bottom && !right, !bottom && !left)
    }

    fun nextPosition() = copy(position = (position + 1) % POSITIONS.size)
    fun nextSize() = copy(size = (size + 1) % HEIGHTS.size)

    @StringRes
    fun positionLabel(): Int = POSITION_LABELS[position]

    fun save(context: Context) {
        context.getSharedPreferences("chat", Context.MODE_PRIVATE).edit()
            .putString("mode", mode.name)
            .putBoolean("side_right", sideRight)
            .putInt("side_width", sideWidth)
            .putInt("position", position)
            .putInt("size", size)
            .putInt("opacity", opacity)
            .putInt("text", textSize)
            .apply()
    }

    companion object {
        val SIDE_WIDTHS = listOf(0.20f, 0.26f, 0.33f)
        val HEIGHTS = listOf(0.20f, 0.33f, 0.50f, 0.75f, 1.0f)
        val OPACITIES = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val TEXT_SIZES = listOf(12f, 13.5f, 15f, 17f, 19f)
        const val OVERLAY_WIDTH = 0.25f
        val POSITIONS = listOf(2 to 2, 2 to 1, 2 to 0, 1 to 0, 0 to 0, 0 to 1, 0 to 2, 1 to 2)
        val POSITION_LABELS = listOf(
            R.string.pos_bottom_right, R.string.pos_middle_right, R.string.pos_top_right, R.string.pos_top_center,
            R.string.pos_top_left, R.string.pos_middle_left, R.string.pos_bottom_left, R.string.pos_bottom_center,
        )
        val TEXT_SIZE_LABELS = listOf(
            R.string.text_size_xs, R.string.text_size_s, R.string.text_size_m, R.string.text_size_l, R.string.text_size_xl,
        )

        fun load(context: Context): ChatSettings {
            val sp = context.getSharedPreferences("chat", Context.MODE_PRIVATE)
            val d = ChatSettings()
            return ChatSettings(
                mode = runCatching { ChatMode.valueOf(sp.getString("mode", d.mode.name)!!) }.getOrDefault(d.mode),
                sideRight = sp.getBoolean("side_right", d.sideRight),
                sideWidth = sp.getInt("side_width", d.sideWidth).coerceIn(SIDE_WIDTHS.indices),
                position = sp.getInt("position", d.position).coerceIn(POSITIONS.indices),
                size = sp.getInt("size", d.size).coerceIn(HEIGHTS.indices),
                opacity = sp.getInt("opacity", d.opacity).coerceIn(OPACITIES.indices),
                textSize = sp.getInt("text", d.textSize).coerceIn(TEXT_SIZES.indices),
            )
        }
    }
}

/** Rows of the chat menu opened with the Down key. */
enum class ChatMenuRow(@StringRes val title: Int) {
    MODE(R.string.menu_mode), POSITION(R.string.menu_position), SIZE(R.string.menu_height), OPACITY(R.string.menu_background),
    SIDE(R.string.menu_side), WIDTH(R.string.menu_width), TEXT(R.string.menu_text);

    fun visibleFor(s: ChatSettings) = when (this) {
        MODE, TEXT -> true
        POSITION, SIZE, OPACITY -> s.mode == ChatMode.OVERLAY
        SIDE, WIDTH -> s.mode == ChatMode.SIDE
    }

    fun value(s: ChatSettings): Txt = when (this) {
        MODE -> Txt(s.mode.label)
        POSITION -> Txt(s.positionLabel())
        SIZE -> Txt(R.string.value_screen_percent, (s.heightFraction * 100).toInt())
        OPACITY -> if (s.opacity == 0) Txt(R.string.value_transparent)
        else Txt(R.string.value_opaque, (ChatSettings.OPACITIES[s.opacity] * 100).toInt())
        SIDE -> Txt(if (s.sideRight) R.string.value_right else R.string.value_left)
        WIDTH -> Txt(R.string.value_screen_percent, (s.sideFraction * 100).toInt())
        TEXT -> Txt(ChatSettings.TEXT_SIZE_LABELS[s.textSize])
    }

    fun change(s: ChatSettings, d: Int): ChatSettings {
        fun step(v: Int, n: Int) = (v + d + n) % n
        return when (this) {
            MODE -> s.copy(mode = ChatMode.entries[step(s.mode.ordinal, ChatMode.entries.size)])
            POSITION -> s.copy(position = step(s.position, ChatSettings.POSITIONS.size))
            SIZE -> s.copy(size = (s.size + d).coerceIn(ChatSettings.HEIGHTS.indices))
            OPACITY -> s.copy(opacity = (s.opacity + d).coerceIn(ChatSettings.OPACITIES.indices))
            SIDE -> s.copy(sideRight = !s.sideRight)
            WIDTH -> s.copy(sideWidth = (s.sideWidth + d).coerceIn(ChatSettings.SIDE_WIDTHS.indices))
            TEXT -> s.copy(textSize = (s.textSize + d).coerceIn(ChatSettings.TEXT_SIZES.indices))
        }
    }
}
