package tv.cleanyour.android.platform

import org.junit.Test
import kotlin.test.assertEquals

class AndroidPairingTlsTest {
    @Test fun labelIsPassedUnchanged() {
        val label = "adb-label\u0000".toByteArray(Charsets.UTF_8)
        assertEquals("adb-label\u0000", AndroidPairingTls.labelAsString(label))
    }
}
