package tv.cleanyour.core.spec

import org.junit.Test
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.testing.fixtures.Fixtures
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// Safety tiers (v3): the table covers facts.tsv exactly, the critical names are
// unsafe, the deliberate choice rows stay expert, and the generator's Denylist
// copy cannot drift from core/ops Denylist.
class SafetyTiersTest {
    private fun p(s: String) = PackageName(s)
    private val tiers = BundledSafetyTiers()

    @Test fun tableCoversFactsExactly() {
        assertTrue(BundledSafetyTiers.bundled.keys.containsAll(BundledFactsTable.bundled.keys))
        // 1590 facts rows plus 25 stock-launcher/Live TV names facts.tsv does not describe.
        assertEquals(1618, tiers.size)
        val counts = BundledSafetyTiers.bundled.values.groupingBy { it }.eachCount()
        assertEquals(
            mapOf(
                SafetyTier.RECOMMENDED to 778, SafetyTier.ADVANCED to 412,
                SafetyTier.EXPERT to 283, SafetyTier.UNSAFE to 145,
            ), counts,
        )
    }

    @Test fun criticalPackagesAreUnsafe() {
        for (pkg in listOf(
            "com.google.android.tvlauncher",          // stock home
            "com.google.android.apps.tv.launcherx",   // stock home
            "com.cvte.tv.launcher.mars",              // stock home (issue #57)
            "com.zeasn.launcher",                     // stock home (issue #60)
            "com.android.tv",                         // Live TV / inputs
            "com.tcl.tvinput",                        // tuner and HDMI inputs
            "com.mediatek.dtv.tvinput.atsctuner",     // tuner driver
            "com.android.tv.settings",                // Settings
            "com.tcl.settings",                       // Settings
            "com.cvte.tv.setting",                    // source/HDMI panel (issue #60)
            "com.google.android.tungsten.setupwraith",// setup wizard
            "com.android.packageinstaller",           // installs and removes apps
            "com.google.android.inputmethod.latin",   // keyboard
        )) assertEquals(SafetyTier.UNSAFE, tiers.tier(p(pkg)), pkg)
    }

    @Test fun choiceRowsAndLookalikesAreNotUnsafe() {
        // Explicit exceptions (scripts/generate-safety-tiers.py X1): voice/casting
        // ask-group choices and name lookalikes must not be locked unsafe.
        assertEquals(SafetyTier.EXPERT, tiers.tier(p("com.google.android.katniss")))
        assertEquals(SafetyTier.EXPERT, tiers.tier(p("com.google.android.apps.mediashell")))
        assertEquals(SafetyTier.RECOMMENDED, tiers.tier(p("com.appgeneration.itunerfree")))
        assertEquals(SafetyTier.RECOMMENDED, tiers.tier(p("com.glance.tv")))
        assertEquals(SafetyTier.EXPERT, tiers.tier(p("com.google.android.marvin.talkback")))
    }

    @Test fun labelsAreArabicAndEnglish() {
        assertEquals("موصى به", SafetyTier.RECOMMENDED.labelAr)
        assertEquals("متقدم", SafetyTier.ADVANCED.labelAr)
        assertEquals("خبير", SafetyTier.EXPERT.labelAr)
        assertEquals("غير آمن", SafetyTier.UNSAFE.labelAr)
        assertEquals("Unsafe", SafetyTier.UNSAFE.labelEn)
        assertEquals(SafetyTier.UNSAFE, SafetyTier.of("unsafe"))
        assertFailsWith<IllegalArgumentException> { SafetyTier.of("safe") }
    }

    @Test fun parseRejectsBadRows() {
        assertFailsWith<IllegalArgumentException> { BundledSafetyTiers.parse("com.a.b\tunsafe\n") }
        assertFailsWith<IllegalArgumentException> {
            BundledSafetyTiers.parse("com.a.b\tunsafe\tU1\ncom.a.b\texpert\tE1\n")
        }
        assertEquals(
            mapOf(p("com.a.b") to SafetyTier.UNSAFE),
            BundledSafetyTiers.parse("# package\ttier\trule\ncom.a.b\tunsafe\tU1-denylist-core\n"),
        )
    }

    // The generator hardcodes the Denylist core names (it cannot import Kotlin);
    // read Denylist.kt and prove every name it protects that facts.tsv knows is
    // unsafe here, or one of the three documented X1 exceptions.
    @Test fun denylistCoreNamesAreUnsafeOrDocumentedExceptions() {
        val denylist = File(Fixtures.repoRoot, "core/ops/src/main/kotlin/tv/cleanyour/core/ops/Denylist.kt").readText()
        val exact = denylist.substringAfter("val exact").substringBefore("val prefixes")
        val names = Regex(""""([a-z][a-z0-9_.]+)" to """).findAll(exact).map { it.groupValues[1] }.toSet()
        assertTrue(names.size >= 40, names.toString())
        val exceptions = setOf(
            "com.google.android.katniss", "com.google.android.apps.mediashell", "com.tcl.exhibit",
        )
        val offenders = names.filter { it in BundledFactsTable.bundled.keys.map { k -> k.value } }
            .filter { tiers.tier(p(it)) != SafetyTier.UNSAFE && it !in exceptions }
        assertEquals(emptyList(), offenders)
    }
}
