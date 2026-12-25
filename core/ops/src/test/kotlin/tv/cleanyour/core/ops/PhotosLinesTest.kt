package tv.cleanyour.core.ops

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** سطور منح الأذونات لشاشة توقف الصور: الوسائط الثلاثة ومفتاحا الحلم. */
class PhotosLinesTest {
    @Test
    fun photosGrantLinesCoverMediaAndTheDream() {
        val lines = ShellRenderer.photosGrantLines().map { it.text }
        assertEquals(5, lines.size)
        assertTrue(lines[0].endsWith("'grant' 'com.midroid.mi5gtv.photos' 'android.permission.READ_MEDIA_IMAGES'"))
        assertTrue(lines[1].endsWith("'grant' 'com.midroid.mi5gtv.photos' 'android.permission.READ_MEDIA_VIDEO'"))
        assertTrue(lines[2].endsWith("'grant' 'com.midroid.mi5gtv.photos' 'android.permission.READ_EXTERNAL_STORAGE'"))
        assertTrue(lines[3].endsWith("'screensaver_components' 'com.midroid.mi5gtv.photos/.PhotosDream'"))
        assertTrue(lines[4].endsWith("'screensaver_enabled' '1'"))
    }
}
