package tv.cleanyour.core.flows

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenShelfTest {

    @Test
    fun urlConstantPointsAtOwnGitHubRelease() {
        assertEquals(
            "https://github.com/wingedpanther/openshelf/releases/latest/download/OpenShelf.apk",
            OpenShelf.RELEASE_URL,
        )
        assertEquals("OpenShelf.apk", OpenShelf.FILE_NAME)
        assertEquals("https://github.com/wingedpanther/openshelf", OpenShelf.PROJECT_URL)
    }

    @Test
    fun magicByteCheckAcceptsZipApk() {
        assertTrue(OpenShelf.hasZipMagic(byteArrayOf(0x50.toByte(), 0x4B.toByte(), 0x03.toByte(), 0x04.toByte())))
        assertTrue(OpenShelf.hasZipMagic(byteArrayOf(0x50.toByte(), 0x4B.toByte())))
        assertFalse(OpenShelf.hasZipMagic(byteArrayOf(0x50.toByte())))
        assertFalse(OpenShelf.hasZipMagic(ByteArray(0)))
        assertFalse(OpenShelf.hasZipMagic(byteArrayOf(0x1F.toByte(), 0x8B.toByte()))) // gzip, not an apk
    }

    @Test
    fun sizeCapEnforcesRange() {
        assertFalse(OpenShelf.withinSizeCap(0))
        assertFalse(OpenShelf.withinSizeCap(-1))
        assertTrue(OpenShelf.withinSizeCap(1))
        assertTrue(OpenShelf.withinSizeCap(OpenShelf.MAX_BYTES))
        assertFalse(OpenShelf.withinSizeCap(OpenShelf.MAX_BYTES + 1))
        assertEquals(60L * 1024L * 1024L, OpenShelf.MAX_BYTES)
    }
}
