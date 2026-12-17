package tv.cleanyour.core.flows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseMapperTest {
    private val screen = MouseScreen(1920, 1080)

    @Test fun dragMovesPointerScaledFromTheCenter() {
        assertEquals(MousePoint(960, 540), screen.center)
        assertEquals(MousePoint(1160, 440), MouseMapper.move(screen.center, 100f, -50f, screen))
        assertEquals(MousePoint(960, 540), MouseMapper.move(screen.center, 0f, 0f, screen))
    }

    @Test fun pointerClampsToEveryScreenEdge() {
        assertEquals(MousePoint(1919, 1079), MouseMapper.move(screen.center, 100_000f, 100_000f, screen))
        assertEquals(MousePoint(0, 0), MouseMapper.move(screen.center, -100_000f, -100_000f, screen))
        assertEquals(MousePoint(1919, 0), MouseMapper.move(MousePoint(5000, -5), Float.NaN, Float.POSITIVE_INFINITY, screen))
    }

    @Test fun rescaleKeepsTheSameFractionWhenTheRealSizeArrives() {
        assertEquals(MousePoint(640, 360), MouseMapper.rescale(MousePoint(960, 540), screen, MouseScreen(1280, 720)))
        assertEquals(MousePoint(1919, 1079), MouseMapper.rescale(MousePoint(1279, 719), MouseScreen(1280, 720), screen))
        assertEquals(MousePoint(10, 10), MouseMapper.rescale(MousePoint(10, 10), screen, screen))
    }

    @Test fun dragNeedsRealTravelAndDurationIsBounded() {
        assertFalse(MouseMapper.isDrag(MousePoint(100, 100), MousePoint(110, 105)))
        assertTrue(MouseMapper.isDrag(MousePoint(100, 100), MousePoint(200, 100)))
        assertEquals(300, MouseMapper.dragDurationMs(MousePoint(0, 0), MousePoint(0, 0)))
        assertEquals(355, MouseMapper.dragDurationMs(MousePoint(840, 260), MousePoint(940, 310)))
        assertEquals(900, MouseMapper.dragDurationMs(MousePoint(0, 0), MousePoint(1919, 1079)))
    }
}
