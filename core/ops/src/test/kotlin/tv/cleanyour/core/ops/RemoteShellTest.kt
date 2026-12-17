package tv.cleanyour.core.ops

import org.junit.Assert.*
import org.junit.Test

class RemoteShellTest {
    @Test fun packageListAndLeanbackLaunch() {
        assertEquals(listOf("pm", "list", "packages", "-3"), ShellTokens.tokenize(ShellRenderer.listThirdPartyPackagesLine().text))
        assertEquals(listOf("com.one.app", "net.two.app"), ShellRenderer.parsePackageList("package:com.one.app\npackage:net.two.app\nnot a package"))
        assertEquals(listOf("monkey", "-p", "com.one.app", "-c", "android.intent.category.LEANBACK_LAUNCHER", "1"), ShellTokens.tokenize(ShellRenderer.launchPackageLine("com.one.app").text))
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.launchPackageLine("-x;reboot") }
    }

    @Test fun mouseLinesUseTheMouseSourceAndRejectBadCoordinates() {
        assertEquals(listOf("input", "mouse", "motionevent", "MOVE", "960", "540"), ShellTokens.tokenize(ShellRenderer.mouseMoveLine(960, 540).text))
        assertEquals(listOf("input", "mouse", "tap", "840", "260"), ShellTokens.tokenize(ShellRenderer.mouseTapLine(840, 260).text))
        assertEquals(
            listOf("input", "mouse", "draganddrop", "840", "260", "940", "310", "355"),
            ShellTokens.tokenize(ShellRenderer.mouseDragLine(840, 260, 940, 310, 355).text),
        )
        assertEquals(listOf("input", "mouse", "swipe", "10", "20", "10", "20", "600"), ShellTokens.tokenize(ShellRenderer.mouseLongPressLine(10, 20).text))
        assertEquals(listOf("wm", "size"), ShellTokens.tokenize(ShellRenderer.displaySizeLine().text))
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.mouseTapLine(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.mouseMoveLine(0, 99_999) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.mouseDragLine(0, 0, 1, 1, 10) }
    }

    @Test fun displaySizeParsingPrefersTheOverrideAndRejectsGarbage() {
        assertEquals(1920 to 1080, ShellRenderer.parseDisplaySize("Physical size: 1920x1080\n"))
        assertEquals(1280 to 720, ShellRenderer.parseDisplaySize("Physical size: 1920x1080\nOverride size: 1280x720\n"))
        assertEquals(null, ShellRenderer.parseDisplaySize(""))
        assertEquals(null, ShellRenderer.parseDisplaySize("Physical size: 12x9"))
        assertEquals(null, ShellRenderer.parseDisplaySize("error: no display"))
    }
}
