package tv.cleanyour.core.ops

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.model.Platform
import tv.cleanyour.core.model.Profile
import tv.cleanyour.core.model.ProfileMatch
import tv.cleanyour.core.model.Sha256
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class TvCoreProtectionTest {
    private val enabled = PackageState(EnabledState.ENABLED, true, 1, null, false, false, null, false)

    private fun profile(liveTv: PackageName? = null, neverDisable: Set<PackageName> = emptySet()) = Profile(
        id = "tv-core-test",
        match = ProfileMatch(emptyList(), emptyList(), null, null, null, null),
        platform = Platform.ANDROID_TV,
        stockLaunchers = emptyList(),
        liveTv = liveTv,
        setupWraith = null,
        quirks = emptySet(),
        groups = emptyList(),
        neverDisable = neverDisable,
        suggestedDock = emptyList(),
        tested = null,
        sourceSha256 = Sha256("0".repeat(64)),
    )

    // Mi5G 2.5 (UrTV idea): the MediaTek setup wizard is already kept by curated profiles.
    @Test fun staticTvCoreNamesFailClosedWithKnownOrUnknownState() {
        val names = listOf(
            "com.android.tv.settings",
            "com.android.tv.settings.system",
            "com.google.android.tvsettings",
            "com.google.android.tvsettings.foo",
            "com.google.android.tvsettingsdemo",
            "com.android.tvsettings",
            "com.mediatek.wwtv.tvcenter",
            "com.mediatek.wwtv.tvcenter.plus",
            "com.mediatek.wwtv.setupwizard",
            "com.android.tv",
            "com.google.android.tv",
            "com.android.providers.tv",
            "com.droidlogic.tvinput",
            "com.android.tv.inputsetup",
            "com.android.tv.inputsetup.vendor",
        )
        val renderer = ShellRenderer()
        for (name in names) {
            val pkg = PackageName(name)
            assertEquals(Denylist.REASON_TV_CORE, Denylist.staticReason(name), name)
            assertEquals(Denylist.REASON_TV_CORE, Protected.isProtected(pkg, null, null), name)
            assertEquals(Denylist.REASON_TV_CORE, Protected.isProtected(pkg, enabled, null), name)
            assertEquals(Denylist.REASON_TV_CORE, Denylist.reason(pkg, null, null, null), name)
            assertFailsWith<RenderRefused>(name) { renderer.render(Op.Disable(pkg)) }
            assertFailsWith<RenderRefused>(name) { renderer.render(Op.Uninstall(pkg)) }
        }
    }

    @Test fun theProfilesLiveTvIsProtectedWithoutNeedingPackageState() {
        val liveTv = PackageName("com.vendor.livetv")
        val prof = profile(liveTv = liveTv)
        assertEquals(Denylist.REASON_TV_CORE, Denylist.tvCoreReason(liveTv, prof))
        assertEquals(Denylist.REASON_TV_CORE, Protected.isProtected(liveTv, null, prof))
        assertEquals(Denylist.REASON_TV_CORE, Denylist.reason(liveTv, null, prof, null))
        assertEquals(Denylist.REASON_TV_CORE, Protected.isProtected(liveTv, enabled, prof))
        assertNull(Protected.isProtected(liveTv, null, profile(liveTv = PackageName("com.vendor.othertv"))))
    }

    @Test fun unknownStateIsNotABlanketRefusalAndTheExplicitSafeListStillWins() {
        val ordinary = PackageName("com.vendor.unknown")
        assertNull(Protected.isProtected(ordinary, null, profile()))
        assertEquals(Denylist.REASON_PROFILE, Protected.isProtected(ordinary, null, profile(neverDisable = setOf(ordinary))))
    }

    @Test fun theExactGoogleTvNameDoesNotProtectItsUnrelatedServices() {
        for (name in listOf(
            "com.google.android.tv.remote.service",
            "com.google.android.tv.bugreportsender",
            "com.android.tv.feedbackconsent",
            "com.android.tv.inputplayer",
            "com.android.tv.settingslike",
            "com.android.tvsettings.extra",
            "com.mediatek.wwtv.tvcenterlike",
        )) {
            assertNull(Protected.isProtected(PackageName(name), null, null), name)
        }
    }
}
