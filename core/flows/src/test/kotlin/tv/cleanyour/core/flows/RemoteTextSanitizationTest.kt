package tv.cleanyour.core.flows

import org.junit.Assert.*
import org.junit.Test
import tv.cleanyour.core.ops.ShellTokens

class RemoteTextSanitizationTest {
    private fun hexExtra(line: String): String {
        val argv = ShellTokens.tokenize(line)
        return argv[argv.indexOf("hex") + 1]
    }

    private fun decodeHex(hex: String): String =
        String(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), Charsets.UTF_8)

    @Test fun asciiIsTypedAsBefore() {
        val plan = planTextSend("hello world")
        assertFalse(plan.needsPrayerModule)
        assertEquals(listOf("'input' 'text' 'hello%sworld'"), plan.lines.map { it.text })
        assertEquals(listOf("'input' 'text' 'helloworld'"), planTextSend("hello'world").lines.map { it.text })
    }

    @Test fun arabicAndMixedGoWholeThroughTheClipboard() {
        for (text in listOf("مرحبا", "Hi مرحبا", "شاهد VIP 2026", "it's مرحبا; rm -rf /")) {
            val plan = planTextSend(text)
            assertTrue(text, plan.needsPrayerModule)
            assertEquals(text, 2, plan.lines.size)
            plan.lines.forEach { ShellTokens.assertLine(it.text) }
            assertEquals(text, text, decodeHex(hexExtra(plan.lines[0].text)))
            assertEquals("'input' 'keyevent' '279'", plan.lines[1].text)
        }
    }

    @Test fun textBeyondRendererLimitIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { planTextSend("x".repeat(501)) }
        assertThrows(IllegalArgumentException::class.java) { planTextSend("م".repeat(501)) }
        assertThrows(IllegalArgumentException::class.java) { planTextSend("   ") }
    }
}
