package tv.cleanyour.core.flows

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import tv.cleanyour.core.model.PackageName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

// Batch multi-select in the TV app manager: protected TV-core/streaming apps are excluded
// from disable/uninstall, already-in-state apps are skipped, and a partial failure keeps
// the failed apps checked for a retry.
@OptIn(ExperimentalCoroutinesApi::class)
class TvBatchTest {
    private val kodi = TvInstalledApp(PackageName("org.xbmc.kodi"), "Kodi", system = false)
    private val netflixOff = TvInstalledApp(PackageName("com.netflix.ninja"), "Netflix", system = true, enabled = false)
    private val shahid = TvInstalledApp(PackageName("net.mbc.shahid.tv"), "Shahid", system = false)
    private val settings = TvInstalledApp(PackageName("com.android.tv.settings"), "Settings", system = true)
    private val playServices = TvInstalledApp(PackageName("com.google.android.gms"), "Play services", system = true, enabled = false)
    private val apps = listOf(kodi, netflixOff, shahid, settings, playServices)
    private val all = apps.mapTo(mutableSetOf()) { it.pkg }

    @Test fun disablePlanExcludesProtectedAndAlreadyOff() {
        val plan = TvBatch.plan(apps, all, TvBatchAction.DISABLE)
        assertEquals(listOf("Kodi"), plan.targets.map { it.name })
        assertEquals(listOf("Shahid", "Settings", "Play services"), plan.protectedExcluded.map { it.name })
        assertEquals(listOf("Netflix"), plan.alreadyInState.map { it.name })
    }

    @Test fun uninstallPlanExcludesProtectedWhateverTheirState() {
        val plan = TvBatch.plan(apps, all, TvBatchAction.UNINSTALL)
        assertEquals(listOf("Kodi", "Netflix"), plan.targets.map { it.name })
        assertEquals(listOf("Shahid", "Settings", "Play services"), plan.protectedExcluded.map { it.name })
        assertTrue(plan.alreadyInState.isEmpty())
    }

    @Test fun enablePlanAllowsProtectedAndSkipsAlreadyOn() {
        // Enabling only brings an app back, so even protected ones may be enabled in a batch.
        val plan = TvBatch.plan(apps, all, TvBatchAction.ENABLE)
        assertEquals(listOf("Netflix", "Play services"), plan.targets.map { it.name })
        assertTrue(plan.protectedExcluded.isEmpty())
        assertEquals(listOf("Kodi", "Shahid", "Settings"), plan.alreadyInState.map { it.name })
    }

    @Test fun planIgnoresUncheckedAndUnknownAndKeepsListOrder() {
        val checked = setOf(settings.pkg, kodi.pkg, PackageName("com.example.gone"))
        val plan = TvBatch.plan(apps, checked, TvBatchAction.DISABLE)
        assertEquals(listOf("Kodi"), plan.targets.map { it.name })
        assertEquals(listOf("Settings"), plan.protectedExcluded.map { it.name })
        assertTrue(TvBatch.plan(apps, emptySet(), TvBatchAction.UNINSTALL).targets.isEmpty())
    }

    @Test fun toggleAddsAndRemoves() {
        val once = TvBatch.toggle(emptySet(), kodi.pkg)
        assertEquals(setOf(kodi.pkg), once)
        assertTrue(TvBatch.toggle(once, kodi.pkg).isEmpty())
        assertEquals(setOf(kodi.pkg, shahid.pkg), TvBatch.toggle(once, shahid.pkg))
    }

    // Safety tiers (v3): Select all never ticks an enabled unsafe app; that lock is opened only
    // on the app's own page.
    @Test fun selectAllVisibleSkipsLockedUnsafeApps() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.session.recording.on("pm list packages -3", "")
        h.session.recording.on("pm list packages -s", "package:com.glance.tv\npackage:com.tcl.settings\n")
        h.session.recording.on("pm list packages -d", "")
        val mgr = TvAppManagerMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertFalse(mgr.state.value.loading)
        mgr.dispatch(TvAppManagerIntent.SetFilter(TvAppFilter.SYSTEM))
        mgr.dispatch(TvAppManagerIntent.SetSelectionMode(true))
        mgr.dispatch(TvAppManagerIntent.SelectAllVisible)
        settle()
        assertTrue(PackageName("com.glance.tv") in mgr.state.value.checked)
        assertFalse(PackageName("com.tcl.settings") in mgr.state.value.checked)
    }

    @Test fun batchDisablePartialFailureKeepsFailedCheckedAndNeverTouchesProtected() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.session.recording.on("pm list packages -3", "package:org.xbmc.kodi\npackage:com.example.failapp\npackage:net.mbc.shahid.tv\n")
        h.session.recording.on("pm list packages -s", "package:com.android.tv.settings\n")
        h.session.recording.on("pm list packages -d", "")
        h.session.recording.on(
            "pm disable-user --user 0 org.xbmc.kodi",
            "Package org.xbmc.kodi new state: disabled-user\n",
        )
        // com.example.failapp has no recording: exit 127, like a refused command.
        val mgr = TvAppManagerMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertFalse(mgr.state.value.loading)

        mgr.dispatch(TvAppManagerIntent.SetSelectionMode(true))
        listOf("org.xbmc.kodi", "com.example.failapp", "net.mbc.shahid.tv", "com.android.tv.settings")
            .forEach { mgr.dispatch(TvAppManagerIntent.ToggleChecked(PackageName(it))) }
        settle()
        assertEquals(4, mgr.state.value.checked.size)

        mgr.dispatch(TvAppManagerIntent.AskBatch(TvBatchAction.DISABLE))
        settle()
        val plan = mgr.state.value.pendingPlan
        assertEquals(
            setOf("org.xbmc.kodi", "com.example.failapp"),
            plan?.targets?.map { it.pkg.value }?.toSet(),
        )
        assertEquals(
            setOf("net.mbc.shahid.tv", "com.android.tv.settings"),
            plan?.protectedExcluded?.map { it.pkg.value }?.toSet(),
        )

        mgr.dispatch(TvAppManagerIntent.ConfirmBatch)
        settle()
        val status = assertIs<TvAppActionStatus.BatchFinished>(mgr.state.value.actionStatus)
        assertEquals(listOf("org.xbmc.kodi"), status.result.succeeded.map { it.pkg.value })
        assertEquals(listOf("com.example.failapp"), status.result.failed.map { it.pkg.value })
        assertEquals(2, status.result.protectedExcluded.size)
        // Failed stays checked in selection mode for a retry; succeeded is now off.
        assertEquals(setOf(PackageName("com.example.failapp")), mgr.state.value.checked)
        assertTrue(mgr.state.value.selectionMode)
        assertFalse(mgr.state.value.apps.first { it.pkg.value == "org.xbmc.kodi" }.enabled)
        // No disable line was ever sent for a protected app.
        assertTrue(h.session.execLines.none { "disable-user" in it && ("shahid" in it || "tv.settings" in it) })

        // Batch uninstall keeps the single-app gate: nothing without the typed word.
        mgr.dispatch(TvAppManagerIntent.AskBatch(TvBatchAction.UNINSTALL))
        settle()
        mgr.dispatch(TvAppManagerIntent.ConfirmBatch)
        settle()
        assertTrue(mgr.state.value.apps.any { it.pkg.value == "com.example.failapp" })
        assertTrue(h.session.execLines.none { "uninstall" in it })

        h.session.recording.on("pm uninstall --user 0 com.example.failapp", "Success\n")
        mgr.dispatch(TvAppManagerIntent.UpdateUninstallWord(UNINSTALL_WORD))
        mgr.dispatch(TvAppManagerIntent.ConfirmBatch)
        settle()
        assertFalse(mgr.state.value.apps.any { it.pkg.value == "com.example.failapp" })
        assertTrue(mgr.state.value.checked.isEmpty())
        assertFalse(mgr.state.value.selectionMode)
    }
}
