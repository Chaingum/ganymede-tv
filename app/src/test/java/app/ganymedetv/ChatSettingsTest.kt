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
            listOf("en bas à droite", "au milieu à droite", "en haut à droite", "en haut au centre",
                "en haut à gauche", "au milieu à gauche", "en bas à gauche", "en bas au centre", "en bas à droite"),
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
        // Bottom-right, half height: 25 % wide, 2.5 % margin.
        assertArrayEquals(intArrayOf(1920 - 480 - 27, 1080 - 540 - 27, 480, 540),
            ChatSettings(mode = ChatMode.OVERLAY, size = 2, position = 0).overlayRect(W, H))
    }

    @Test
    fun menuChangesAndLimits() {
        var s = ChatSettings()
        s = ChatMenuRow.MODE.change(s, +1)
        assertEquals(ChatMode.OVERLAY, s.mode)
        assertEquals(0.5f, s.backgroundAlpha)
        repeat(10) { s = ChatMenuRow.OPACITY.change(s, -1) }
        assertEquals(0f, s.backgroundAlpha)
        assertEquals("Transparent", ChatMenuRow.OPACITY.value(s))
        s = ChatMenuRow.MODE.change(s, +1)
        assertEquals(ChatMode.HIDDEN, s.mode)
        s = ChatMenuRow.MODE.change(s, +1)
        assertEquals(ChatMode.SIDE, s.mode)
        assertEquals(1f, s.backgroundAlpha) // always opaque beside the video
    }
}
