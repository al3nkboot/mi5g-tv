package tv.cleanyour.core.backup

import tv.cleanyour.core.model.Level
import tv.cleanyour.core.model.PackageName
import kotlinx.serialization.json.JsonPrimitive
import tv.cleanyour.core.spec.LauncherConfigDoc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    // RFC-PARENTAL-1: the parental switches, locked apps and windows ride in the export's
    // config, but a PIN never does: a secret-named key in the config read from the TV is
    // dropped on encode, and an import file carrying one is rejected whole (the codec warns
    // on the unknown key, and warnings are corrupt here).
    @Test fun parentalSettingsExportWithoutAnyPin() {
        val export = SettingsExport(
            launcherConfig = LauncherConfigDoc(
                parentalEnabled = true,
                parentalLockedApps = listOf(PackageName("com.netflix.ninja")),
                parentalSchedule = listOf("12345:16:00-18:30"),
                parentalLockLauncher = true,
                unknown = mapOf(
                    "parental_pin" to JsonPrimitive("1234"),
                    "kids_password" to JsonPrimitive("secret"),
                    "shipping" to JsonPrimitive("kept"),
                ),
            ),
        )
        val text = SettingsExportCodec.encode(export).decodeToString()
        assertTrue("\"parental_enabled\": true" in text, text)
        assertTrue("\"parental_schedule\"" in text, text)
        assertFalse("parental_pin" in text, text)
        assertFalse("kids_password" in text, text)
        assertFalse("\"1234\"" in text, text)
        assertTrue("\"shipping\": \"kept\"" in text, "an innocent key containing 'pin' stays: $text")
        // Without the unknown key, the export imports back with the parental settings intact.
        val clean = export.copy(launcherConfig = export.launcherConfig?.copy(unknown = emptyMap()))
        val cleanText = SettingsExportCodec.encode(clean).decodeToString()
        val back = (SettingsExportCodec.decode(cleanText.encodeToByteArray()) as SettingsDecode.Ok).export
        assertEquals(true, back.launcherConfig?.parentalEnabled)
        assertEquals(listOf("12345:16:00-18:30"), back.launcherConfig?.parentalSchedule)
        // The same file with a PIN key added by hand is refused, not half-applied.
        val withPin = cleanText.replace("\"parental_enabled\"", "\"parental_pin\": \"1234\", \"parental_enabled\"")
        val r = SettingsExportCodec.decode(withPin.encodeToByteArray())
        assertTrue(r is SettingsDecode.Rejected && r.error == SettingsImportError.CORRUPT, withPin)
    }
}
