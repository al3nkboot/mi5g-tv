package tv.cleanyour.core.flows

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.spec.PackageFacts
import tv.cleanyour.testing.fixtures.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PostUpdateAuditTest {
    private fun state(enabled: EnabledState, version: Long = 1) = PackageState(
        enabled, system = true, versionCode = version, signer = null,
        persistent = false, tvInput = false, label = null, installedByUs = false,
    )

    private val acr = PackageName("tv.anoki.acr.controller")
    private val ads = PackageName("com.example.ads")
    private val gone = PackageName("com.example.removed")
    private val same = PackageName("com.example.same")
    private val bumped = PackageName("com.example.bumped")
    private val shahid = PackageName("net.mbc.shahid")

    @Test fun detectsReEnabledRemovedVersionAndUnchanged() {
        val before = Samples.snapshot(packages = mapOf(
            acr to state(EnabledState.DISABLED_USER), ads to state(EnabledState.DISABLED_USER),
            gone to state(EnabledState.DISABLED_USER), same to state(EnabledState.DISABLED_USER, 3),
            bumped to state(EnabledState.DISABLED_USER, 3),
        ))
        val now = Samples.snapshot(packages = mapOf(
            acr to state(EnabledState.ENABLED), ads to state(EnabledState.DEFAULT),
            same to state(EnabledState.DISABLED_USER, 3), bumped to state(EnabledState.DISABLED, 4),
        ))
        val rows = PostUpdateAudit.changes(setOf(acr, ads, gone, same, bumped), before, now, null) { it.value }
            .associateBy { it.pkg }
        assertEquals(AuditChange.RE_ENABLED, rows.getValue(acr).change)
        assertEquals(AuditChange.RE_ENABLED, rows.getValue(ads).change)
        assertEquals(AuditChange.REMOVED, rows.getValue(gone).change)
        assertEquals(AuditChange.UNCHANGED, rows.getValue(same).change)
        assertEquals(AuditChange.VERSION_CHANGED, rows.getValue(bumped).change)
        assertEquals("3 → 4", rows.getValue(bumped).detail)
    }

    @Test fun protectedPackageIsReportedNeverOffered() {
        val now = Samples.snapshot(packages = mapOf(shahid to state(EnabledState.ENABLED)))
        val row = PostUpdateAudit.changes(setOf(shahid), null, now, null) { it.value }.single()
        assertEquals(AuditChange.PROTECTED, row.change)
        val privacy = PostUpdateAudit.privacyRows(now, null, { PackageFacts("Shahid", "Voice assistant", "voice") }, { it.value })
        assertFalse(privacy.single().canSwitchOff)
    }

    @Test fun classifiesAcrMicrophoneCameraAndIgnoresPlainTracking() {
        assertEquals(setOf(PrivacyKind.ACR),
            PostUpdateAudit.kindsOf(acr, PackageFacts("Anoki ACR", "Recognises what is on screen", "tracking")))
        assertTrue(PrivacyKind.MICROPHONE in PostUpdateAudit.kindsOf(
            PackageName("com.example.assistant"), PackageFacts("Assistant", "Voice assistant", "voice")))
        assertTrue(PrivacyKind.CAMERA in PostUpdateAudit.kindsOf(
            PackageName("com.example.camera"), PackageFacts("Camera", "TV camera", "other")))
        assertEquals(emptySet(), PostUpdateAudit.kindsOf(
            PackageName("com.example.metrics"), PackageFacts("Metrics", "Usage analytics", "tracking")))
    }

    @Test fun grantedPermissionsParsedFromDump() {
        val dump = """
            runtime permissions:
              android.permission.RECORD_AUDIO: granted=true, flags=[ USER_SET ]
              android.permission.CAMERA: granted=false, flags=[ USER_SET ]
              android.permission.ACCESS_FINE_LOCATION: granted=true
        """.trimIndent()
        assertEquals(setOf(PrivacyKind.MICROPHONE, PrivacyKind.LOCATION), PostUpdateAudit.grantedFromDump(dump))
        assertEquals(emptySet(), PostUpdateAudit.grantedFromDump("no permissions here"))
    }

    @Test fun privacyRowsShowStateAndOnlyEnabledUnprotectedCanSwitchOff() {
        val now = Samples.snapshot(packages = mapOf(
            acr to state(EnabledState.ENABLED),
            PackageName("com.example.voice") to state(EnabledState.DISABLED_USER),
            ads to state(EnabledState.ENABLED),
        ))
        val rows = PostUpdateAudit.privacyRows(now, null, { pkg ->
            when (pkg) {
                acr -> PackageFacts("Anoki ACR", "Recognises what is on screen", "tracking")
                ads -> PackageFacts("Ads", "Adverts", "ads")
                else -> PackageFacts("Voice", "Voice assistant", "voice")
            }
        }, { it.value })
        assertEquals(2, rows.size)
        assertTrue(rows.first { it.pkg == acr }.canSwitchOff)
        assertFalse(rows.first { it.pkg != acr }.enabled)
        assertFalse(rows.first { it.pkg != acr }.canSwitchOff)
    }
}
