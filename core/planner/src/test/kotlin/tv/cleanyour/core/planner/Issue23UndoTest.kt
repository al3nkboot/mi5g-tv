package tv.cleanyour.core.planner

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.Prior
import tv.cleanyour.core.planner.PlannerFixtures.artifact
import tv.cleanyour.core.planner.PlannerFixtures.change
import tv.cleanyour.core.planner.PlannerFixtures.installedLauncher
import tv.cleanyour.core.planner.PlannerFixtures.launcher
import tv.cleanyour.core.planner.PlannerFixtures.plan
import tv.cleanyour.core.planner.PlannerFixtures.planner
import tv.cleanyour.core.planner.PlannerFixtures.snapshot
import tv.cleanyour.core.planner.PlannerFixtures.stock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Issue #23 (Xiaomi MiTV-MOOQ0: freezing, no response, "can not get back to basic line, vertical").
// The one read of the report that the code can answer: put back everything the app changed, even
// when one part of it cannot be put back. The undo used to refuse the whole plan in that case, so
// nothing at all was restored, and that TV stayed as it was.
class Issue23UndoTest {
    private fun ops(p: Plan) = p.steps.map { it.op }

    @Test fun undoKeepsOurLauncherAndStillPutsEverythingElseBack() {
        val a = PackageName("com.miui.tv.analytics")
        // Our launcher went on with no SetHome in the journal (the TV already started it), so the
        // undo has no record of the home screen the TV had before us.
        val changes = listOf(
            change(0, Op.Disable(a), Prior(packageState = EnabledState.ENABLED)),
            change(1, Op.InstallStream(artifact().blob, artifact().sha256, launcher.pkg, 1, artifact().signer), Prior(present = false)),
        )
        val now = snapshot(disabled = setOf(a.value), home = launcher, claimants = listOf(launcher), extra = mapOf(installedLauncher()))
        val p = plan(PlanRequest.UndoEverything(changes, removeLauncher = true), now, changes, planner())
        assertEquals(PlanKind.UNDO_EVERYTHING, p.kind)
        assertEquals(listOf(Op.Enable(a)), ops(p))   // the package comes back; the launcher stays
        assertTrue(ops(p).none { it is Op.Uninstall }, ops(p).toString())
        assertTrue(p.summary.keepNames.any { it.isNotEmpty() }, p.summary.keepNames.toString())
    }

    @Test fun undoStillRemovesOurLauncherWhenTheTvsOwnHomeIsKnown() {
        val changes = listOf(
            change(0, Op.Disable(stock.pkg), Prior(packageState = EnabledState.ENABLED)),
            change(1, Op.InstallStream(artifact().blob, artifact().sha256, launcher.pkg, 1, artifact().signer), Prior(present = false)),
            change(2, Op.SetHome(launcher), Prior(home = stock)),
        )
        val now = snapshot(disabled = setOf(stock.pkg.value), home = launcher, claimants = listOf(launcher, stock), extra = mapOf(installedLauncher()))
        val got = ops(plan(PlanRequest.UndoEverything(changes, removeLauncher = true), now, changes, planner()))
        assertTrue(Op.Uninstall(launcher.pkg) in got, got.toString())
        assertTrue(got.indexOf(Op.SetHome(stock)) < got.indexOf(Op.Uninstall(launcher.pkg)), got.toString())
    }
}
