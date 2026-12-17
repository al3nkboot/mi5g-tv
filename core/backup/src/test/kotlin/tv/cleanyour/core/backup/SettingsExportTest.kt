package tv.cleanyour.core.backup

import tv.cleanyour.core.model.Level
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.spec.LauncherConfigDoc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsExportTest {
    private val sample = SettingsExport(
        kept = listOf(PackageName("com.example.keep")),
        extraOff = listOf(PackageName("com.example.ads"), PackageName("com.example.tracker")),
        dock = listOf(PackageName("com.example.keep"), PackageName("com.example.player")),
        themeId = "midnight",
        cards = true,
        level = Level.CUSTOM,
        curtain = false,
        launcherConfig = LauncherConfigDoc(
            dockApps = listOf(PackageName("com.example.keep")),
            hiddenApps = listOf(PackageName("com.example.ads")),
            columns = 5,
            backgroundColor = "#101418",
            moduleCards = true,
            greetingName = "Home",
        ),
    )

    @Test fun roundTrips() {
        val bytes = SettingsExportCodec.encode(sample)
        val back = (SettingsExportCodec.decode(bytes) as SettingsDecode.Ok).export
        assertEquals(sample, back)
        assertEquals(bytes.decodeToString(), SettingsExportCodec.encode(back).decodeToString())
    }

    @Test fun emptyExportRoundTrips() {
        val back = (SettingsExportCodec.decode(SettingsExportCodec.encode(SettingsExport())) as SettingsDecode.Ok).export
        assertEquals(SettingsExport(), back)
    }

    @Test fun foreignFileIsRejected() {
        for (bytes in listOf("not json", "{}", """{"magic":"other","version":1}""", "[]")) {
            val r = SettingsExportCodec.decode(bytes.encodeToByteArray()) as SettingsDecode.Rejected
            assertEquals(SettingsImportError.NOT_SETTINGS_FILE, r.error, bytes)
        }
    }

    @Test fun newerVersionIsRejected() {
        val text = SettingsExportCodec.encode(sample).decodeToString().replace("\"version\": 1", "\"version\": 2")
        val r = SettingsExportCodec.decode(text.encodeToByteArray()) as SettingsDecode.Rejected
        assertEquals(SettingsImportError.UNSUPPORTED_VERSION, r.error)
    }

    @Test fun corruptFilesAreRejected() {
        val good = SettingsExportCodec.encode(sample).decodeToString()
        val cases = listOf(
            good.dropLast(20),                                                            // truncated
            good.replace("com.example.ads", "not a package!"),                            // bad package grammar
            good.replace("\"themeId\": \"midnight\"", "\"themeId\": 7"),                   // wrong type
            good.replace("\"curtain\": false", "\"curtain\": false, \"surprise\": 1"),     // unknown key
            good.replace("\"columns\": 5", "\"columns\": 99"),                             // launcher would ignore it
            good.replace("\"com.example.keep\"", "\"com.example.ads\""),                  // kept and extraOff overlap (first hit: kept)
        )
        for (text in cases) {
            val r = SettingsExportCodec.decode(text.encodeToByteArray())
            assertTrue(r is SettingsDecode.Rejected && r.error == SettingsImportError.CORRUPT, text)
        }
        val big = SettingsExportCodec.decode(ByteArray(SettingsExportCodec.MAX_BYTES + 1) { ' '.code.toByte() })
        assertTrue(big is SettingsDecode.Rejected && big.error == SettingsImportError.CORRUPT)
    }
}
