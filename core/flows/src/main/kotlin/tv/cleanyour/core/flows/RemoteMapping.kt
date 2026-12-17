package tv.cleanyour.core.flows

import tv.cleanyour.core.model.TvKeyEvent
import tv.cleanyour.core.ops.ShellRenderer

enum class RemoteButton { UP, DOWN, LEFT, RIGHT, OK, BACK, HOME, MUTE, PLAY_PAUSE, VOL_UP, VOL_DOWN, CH_UP, CH_DOWN, MENU, SETTINGS, POWER, SLEEP, INPUT, REWIND, FAST_FORWARD, BACKSPACE, DIGIT_0, DIGIT_1, DIGIT_2, DIGIT_3, DIGIT_4, DIGIT_5, DIGIT_6, DIGIT_7, DIGIT_8, DIGIT_9 }

fun keyFor(button: RemoteButton): TvKeyEvent = when (button) {
    RemoteButton.UP -> TvKeyEvent.DPAD_UP; RemoteButton.DOWN -> TvKeyEvent.DPAD_DOWN
    RemoteButton.LEFT -> TvKeyEvent.DPAD_LEFT; RemoteButton.RIGHT -> TvKeyEvent.DPAD_RIGHT
    RemoteButton.OK -> TvKeyEvent.DPAD_CENTER; RemoteButton.BACK -> TvKeyEvent.BACK
    RemoteButton.HOME -> TvKeyEvent.HOME; RemoteButton.MUTE -> TvKeyEvent.VOLUME_MUTE
    RemoteButton.PLAY_PAUSE -> TvKeyEvent.PLAY_PAUSE; RemoteButton.VOL_UP -> TvKeyEvent.VOLUME_UP
    RemoteButton.VOL_DOWN -> TvKeyEvent.VOLUME_DOWN; RemoteButton.CH_UP -> TvKeyEvent.CHANNEL_UP
    RemoteButton.CH_DOWN -> TvKeyEvent.CHANNEL_DOWN; RemoteButton.MENU -> TvKeyEvent.MENU
    RemoteButton.SETTINGS -> TvKeyEvent.SETTINGS; RemoteButton.POWER -> TvKeyEvent.POWER
    RemoteButton.SLEEP -> TvKeyEvent.SLEEP; RemoteButton.INPUT -> TvKeyEvent.TV_INPUT
    RemoteButton.REWIND -> TvKeyEvent.MEDIA_REWIND; RemoteButton.FAST_FORWARD -> TvKeyEvent.MEDIA_FAST_FORWARD
    RemoteButton.BACKSPACE -> TvKeyEvent.DEL
    RemoteButton.DIGIT_0 -> TvKeyEvent.DIGIT_0; RemoteButton.DIGIT_1 -> TvKeyEvent.DIGIT_1
    RemoteButton.DIGIT_2 -> TvKeyEvent.DIGIT_2; RemoteButton.DIGIT_3 -> TvKeyEvent.DIGIT_3
    RemoteButton.DIGIT_4 -> TvKeyEvent.DIGIT_4; RemoteButton.DIGIT_5 -> TvKeyEvent.DIGIT_5
    RemoteButton.DIGIT_6 -> TvKeyEvent.DIGIT_6; RemoteButton.DIGIT_7 -> TvKeyEvent.DIGIT_7
    RemoteButton.DIGIT_8 -> TvKeyEvent.DIGIT_8; RemoteButton.DIGIT_9 -> TvKeyEvent.DIGIT_9
}

fun repeats(button: RemoteButton): Boolean = button in setOf(RemoteButton.UP, RemoteButton.DOWN, RemoteButton.LEFT, RemoteButton.RIGHT, RemoteButton.VOL_UP, RemoteButton.VOL_DOWN, RemoteButton.CH_UP, RemoteButton.CH_DOWN)

object TrackpadMapper {
    fun swipe(dx: Float, dy: Float, thresholdPx: Float): RemoteButton? {
        if (kotlin.math.abs(dx) < thresholdPx && kotlin.math.abs(dy) < thresholdPx) return null
        return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) if (dx > 0) RemoteButton.RIGHT else RemoteButton.LEFT
        else if (dy > 0) RemoteButton.DOWN else RemoteButton.UP
    }
    fun tap(): RemoteButton = RemoteButton.OK
}

/** A point in TV display pixels, where the mouse-mode pointer currently sits. */
data class MousePoint(val x: Int, val y: Int)

/** The TV display size mouse coordinates are clamped to (from `wm size`, or the 1080p default). */
data class MouseScreen(val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) { "mouse screen must be positive" } }
    val center: MousePoint get() = MousePoint(width / 2, height / 2)
    fun clamp(point: MousePoint): MousePoint =
        MousePoint(point.x.coerceIn(0, width - 1), point.y.coerceIn(0, height - 1))
}

object MouseMapper {
    val DEFAULT_SCREEN = MouseScreen(1920, 1080)
    // Phone drag pixels to TV pixels: one full swipe across the pad crosses most of a 1080p TV.
    const val SCALE = 2f
    // A press-and-hold drag shorter than this (TV px) counts as a long press, not a drag.
    const val DRAG_MIN_PX = 24

    fun move(point: MousePoint, dx: Float, dy: Float, screen: MouseScreen): MousePoint {
        if (!dx.isFinite() || !dy.isFinite()) return screen.clamp(point)
        return screen.clamp(
            MousePoint(
                point.x + kotlin.math.round(dx * SCALE).toInt(),
                point.y + kotlin.math.round(dy * SCALE).toInt(),
            ),
        )
    }

    // Keep the pointer at the same fraction of the screen when the real size arrives after the
    // 1080p default was already in use (or the TV changes resolution).
    fun rescale(point: MousePoint, from: MouseScreen, to: MouseScreen): MousePoint =
        if (from == to) to.clamp(point) else to.clamp(
            MousePoint(
                kotlin.math.round(point.x.toFloat() * (to.width - 1) / (from.width - 1)).toInt(),
                kotlin.math.round(point.y.toFloat() * (to.height - 1) / (from.height - 1)).toInt(),
            ),
        )

    fun isDrag(from: MousePoint, to: MousePoint): Boolean =
        kotlin.math.hypot((to.x - from.x).toDouble(), (to.y - from.y).toDouble()) >= DRAG_MIN_PX

    // Longer drags get more time so the TV app can follow, bounded so it never feels stuck.
    fun dragDurationMs(from: MousePoint, to: MousePoint): Int {
        val distance = kotlin.math.hypot((to.x - from.x).toDouble(), (to.y - from.y).toDouble())
        return (300 + (distance / 2).toInt()).coerceIn(300, 900)
    }
}

/**
 * How typed remote text reaches the TV: pure ASCII is typed with `input text` as before; anything
 * else (Arabic, mixed) goes whole through the TV clipboard, which needs the prayer module on the
 * TV to receive it — the caller checks that before sending [lines].
 */
data class TextSendPlan(val lines: List<tv.cleanyour.core.model.ShellLine>, val needsPrayerModule: Boolean)
fun planTextSend(text: String): TextSendPlan {
    require(text.trim('\r', '\n').length <= ShellRenderer.MAX_INPUT_TEXT_LEN) { "text too long" }
    return if (ShellRenderer.needsClipboardText(text)) {
        TextSendPlan(ShellRenderer.clipboardTextLines(text), needsPrayerModule = true)
    } else {
        TextSendPlan(listOf(ShellRenderer.inputTextLine(text)), needsPrayerModule = false)
    }
}
