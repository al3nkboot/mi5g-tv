package tv.cleanyour.core.flows

import java.util.Locale
import kotlinx.coroutines.test.runTest
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.spec.LauncherConfigCodec
import tv.cleanyour.core.spec.LauncherConfigDoc
import tv.cleanyour.testing.fixtures.MemoryDocumentStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// RFC-PARENTAL-1 phone side: the window grammar the sheet produces, the choice as config.json
// keys, and its per-TV persistence. The PIN is nowhere in any of it.
class ParentalTest {
    @Test fun windowsEncodeAndParseBack() {
        val cases = mapOf(
            "12345:16:00-18:30" to ParentalWindow(setOf(1, 2, 3, 4, 5), 16 * 60, 18 * 60 + 30),
            "*:20:00-07:00" to ParentalWindow((1..7).toSet(), 20 * 60, 7 * 60),
            "7:00:00-23:45" to ParentalWindow(setOf(7), 0, 23 * 60 + 45),
        )
        for ((text, window) in cases) {
            assertEquals(text, window.encode())
            assertEquals(window, ParentalWindow.parse(text))
        }
        // Every day picked in the sheet is "*", and unsorted days come back in order.
        assertEquals("*:09:00-10:00", ParentalWindow(setOf(7, 1, 2, 3, 4, 5, 6), 540, 600).encode())
        assertEquals("135:09:00-10:00", ParentalWindow(setOf(5, 1, 3), 540, 600).encode())
    }

    @Test fun encodeUsesAsciiDigitsUnderArabicLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar"))
            assertEquals("12345:16:00-18:30", ParentalWindow(setOf(1, 2, 3, 4, 5), 16 * 60, 18 * 60 + 30).encode())
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun windowsTheLauncherWouldSkipDoNotParse() {
        for (text in listOf("", "16:00-18:00", "0:16:00-18:00", "8:16:00-18:00", "1:16:00-16:00",
            "1:24:00-25:00", "1:16:60-18:00", "1:6:00-18:00", "*:16:00", "12345678:16:00-18:00")) {
            assertNull(ParentalWindow.parse(text), text)
        }
    }

    @Test fun choiceBecomesTheFourConfigKeysAndBack() {
        val choice = ParentalChoice(
            enabled = true,
            lockedApps = listOf(PackageName("com.google.android.youtube.tv"), PackageName("com.netflix.ninja")),
            schedule = listOf(ParentalWindow(setOf(1, 2, 3, 4, 5), 960, 1110)),
            lockEveryApp = false,
        )
        val doc = choice.applyTo(LauncherConfigDoc(columns = 6))
        assertEquals(6, doc.columns, "the rest of the look is untouched")
        val bytes = LauncherConfigCodec.encode(doc).decodeToString()
        assertTrue("\"parental_enabled\": true" in bytes, bytes)
        assertTrue("\"parental_locked_apps\": [\"com.google.android.youtube.tv\", \"com.netflix.ninja\"]" in bytes, bytes)
        assertTrue("\"parental_schedule\": [\"12345:16:00-18:30\"]" in bytes, bytes)
        assertTrue("\"parental_lock_launcher\": false" in bytes, bytes)
        assertFalse("pin" in bytes.lowercase(), "no PIN key is ever written: $bytes")
        assertEquals(choice, ParentalChoice.fromDoc(doc))
        // A config with no parental key is no choice at all: the TV's own settings stand.
        assertNull(ParentalChoice.fromDoc(LauncherConfigDoc(columns = 6)))
        assertNull(ParentalChoice.fromDoc(null))
    }

    @Test fun normalizedDedupesAndCapsWindows() {
        val window = ParentalWindow(setOf(1), 600, 660)
        val many = ParentalChoice(
            lockedApps = listOf(PackageName("a.b"), PackageName("a.b")),
            schedule = List(20) { ParentalWindow(setOf(1), 600 + it * 15, 660 + it * 15) } + window,
        ).normalized()
        assertEquals(listOf(PackageName("a.b")), many.lockedApps)
        assertEquals(ParentalChoice.MAX_WINDOWS, many.schedule.size)
    }

    @Test fun homePrefsRoundTripTheChoiceWithoutAnyPin() = runTest {
        val docs = MemoryDocumentStore()
        val prefs = HomePrefs(docs)
        val id = TvId("0123456789abcdef")
        val choice = ParentalChoice(
            enabled = true,
            lockedApps = listOf(PackageName("com.netflix.ninja")),
            schedule = listOf(ParentalWindow((1..7).toSet(), 1200, 420)),
            lockEveryApp = true,
        )
        prefs.save(id, HomeChoice(listOf(PackageName("a.b")), "aurora", cards = true, parental = choice))
        assertEquals(choice, prefs.load(id)?.parental)
        val stored = docs.read("tvs/${id.value}/home.txt") { it.decodeToString() } ?: ""
        assertFalse("pin" in stored.lowercase(), "the stored choice holds no PIN: $stored")
        // No choice kept: nothing parental is stored, and loading says so.
        prefs.save(id, HomeChoice(emptyList(), null))
        assertNull(prefs.load(id)?.parental)
        val bare = docs.read("tvs/${id.value}/home.txt") { it.decodeToString() } ?: ""
        assertFalse("parental" in bare, bare)
    }
}
