package app.ganymedetv

import app.ganymedetv.player.ChatMenuRow
import app.ganymedetv.player.ChatMode
import app.ganymedetv.player.ChatSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatSettingsTest {
    private val W = 1920
    private val H = 1080

    @Test
    fun channelUpWalksAroundTheScreen() {
        var s = ChatSettings(mode = ChatMode.OVERLAY)
        val labels = (0 until 9).map { s.positionLabel().also { _ -> s = s.nextPosition() } }
        assertEquals(
            listOf(R.string.pos_bottom_right, R.string.pos_middle_right, R.string.pos_top_right, R.string.pos_top_center,
                R.string.pos_top_left, R.string.pos_middle_left, R.string.pos_bottom_left, R.string.pos_bottom_center,
                R.string.pos_bottom_right),
            labels,
        )
    }

    @Test
    fun channelDownCyclesHeights() {
        var s = ChatSettings(mode = ChatMode.OVERLAY, size = 0)
        val h = (0 until 6).map { s.heightFraction.also { _ -> s = s.nextSize() } }
        assertEquals(listOf(0.20f, 0.33f, 0.50f, 0.75f, 1.0f, 0.20f), h)
    }

    @Test
    fun overlayBoxStaysOnScreen() {
        for (size in ChatSettings.HEIGHTS.indices) for (pos in ChatSettings.POSITIONS.indices) {
            val (l, t, w, h) = ChatSettings(mode = ChatMode.OVERLAY, size = size, position = pos).overlayRect(W, H)
            assert(l >= 0 && t >= 0 && l + w <= W && t + h <= H) { "size $size pos $pos out of screen" }
        }
        // Bottom-right, half height, 25 % wide, glued to the edges.
        assertArrayEquals(intArrayOf(1920 - 480, 1080 - 540, 480, 540),
            ChatSettings(mode = ChatMode.OVERLAY, size = 2, position = 0).overlayRect(W, H))
        // Top-centre, full height: whole height of the screen.
        assertArrayEquals(intArrayOf((1920 - 480) / 2, 0, 480, 1080),
            ChatSettings(mode = ChatMode.OVERLAY, size = 4, position = 3).overlayRect(W, H))
    }

    @Test
    fun onlyCornersFacingThePictureAreRounded() {
        fun corners(pos: Int, size: Int = 2) =
            ChatSettings(mode = ChatMode.OVERLAY, position = pos, size = size).roundedCorners().toList()
        // [top-left, top-right, bottom-right, bottom-left]
        assertEquals(listOf(true, false, false, false), corners(0))   // bottom right
        assertEquals(listOf(true, false, false, true), corners(1))    // middle right
        assertEquals(listOf(false, false, false, true), corners(2))   // top right
        assertEquals(listOf(false, false, true, true), corners(3))    // top centre
        assertEquals(listOf(true, true, false, false), corners(7))    // bottom centre
        assertEquals(listOf(false, false, false, false), corners(0, size = 4)) // full height on the right
    }

    @Test
    fun menuChangesAndLimits() {
        var s = ChatSettings()
        s = ChatMenuRow.MODE.change(s, +1)
        assertEquals(ChatMode.OVERLAY, s.mode)
        assertEquals(0.5f, s.backgroundAlpha)
        repeat(10) { s = ChatMenuRow.OPACITY.change(s, -1) }
        assertEquals(0f, s.backgroundAlpha)
        assertEquals(Txt(R.string.value_transparent), ChatMenuRow.OPACITY.value(s))
        assertEquals(Txt(R.string.value_opaque, 50), ChatMenuRow.OPACITY.value(s.copy(opacity = 2)))
        s = ChatMenuRow.MODE.change(s, +1)
        assertEquals(ChatMode.HIDDEN, s.mode)
        s = ChatMenuRow.MODE.change(s, +1)
        assertEquals(ChatMode.SIDE, s.mode)
        assertEquals(1f, s.backgroundAlpha) // always opaque beside the video
    }
}
