package tv.cleanyour.core.planner

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.model.Quirk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Issue #21, Vestel 17MB171 (My Android TV, tokyo, Android 11): the shipped profile keeps the TV's
// own home screen on (STOCK_LAUNCHER_KEEP_ENABLED), because switching it off made the set boot
// into its internal receiver. Its com.google.android.tvlauncher claims HOME at priority 2 while
// our launcher's claim is 0 (a normal app is capped at 0), so set-home-activity never wins: HOME
// resolved to tvlauncher, VerifyHome failed and the switch rolled back every time. A switch that
// cannot hold is refused up front; the same plan with the stock home off (or tied at 0, as the
// HiDPT reporter read his) still runs.
class Issue21HomePriorityTest {
    private val keepStock = PlannerFixtures.profile(quirks = setOf(Quirk.STOCK_LAUNCHER_KEEP_ENABLED))

    @Test fun stockHomeKeptOnAtHigherPriorityRefusesTheSwitch() {
        // The reporter's facts: tvlauncher claims HOME at 2 and resolves it; ours claims at 0.
        val snap = PlannerFixtures.withPriorities(
            PlannerFixtures.snapshot(
                home = PlannerFixtures.stock,
                claimants = listOf(PlannerFixtures.stock, PlannerFixtures.launcher),
                extra = mapOf(PlannerFixtures.installedLauncher()),
            ),
            PlannerFixtures.stock to 2, PlannerFixtures.launcher to 0,
        )
        assertEquals(listOf(2, 0), snap.home.claimants.map { it.priority })
        val reasons = PlannerFixtures.refused(
            PlannerFixtures.setup(profile = keepStock, choices = PlannerFixtures.choices(kept = keepStock.groups.flatMap { it.packages }.map { it.name }.toSet(), installLauncher = false, takeover = true)),
            snapshot = snap,
        )
        assertEquals(listOf(DefaultPlanner.REASON_STOCK_HOME_PRIORITY), reasons)
    }

    @Test fun stockHomeKeptOnAtTheSamePriorityPlansTheSwitch() {
        // The HiDPT (#57) shape: the stock home is kept on but both claims are at 0, so the
        // preference alone decides and the switch is planned (set-home-activity with no Disable).
        val snap = PlannerFixtures.withPriorities(
            PlannerFixtures.snapshot(
                home = PlannerFixtures.stock, claimants = listOf(PlannerFixtures.stock, PlannerFixtures.launcher),
                extra = mapOf(PlannerFixtures.installedLauncher()),
            ),
            PlannerFixtures.stock to 0, PlannerFixtures.launcher to 0,
        )
        val kept = keepStock.groups.flatMap { it.packages }.map { it.name }.toSet()
        val p = PlannerFixtures.plan(
            PlannerFixtures.setup(profile = keepStock, choices = PlannerFixtures.choices(kept = kept, installLauncher = false, takeover = true)),
            snapshot = snap,
        )
        assertTrue(p.steps.any { it.op == Op.SetHome(PlannerFixtures.launcher) })
        assertTrue(p.steps.any { it.op == Op.VerifyHome(PlannerFixtures.launcher) })
        assertTrue(p.steps.map { it.op }.filterIsInstance<Op.Disable>().none { it.pkg == PlannerFixtures.stock.pkg })
        assertTrue(Op.Enable(PlannerFixtures.stock.pkg) !in p.sections.single().rollback)
    }

    @Test fun stockHomeSwitchedOffFirstPlansTheSwitch() {
        // No keep-enabled quirk: the stock home is switched off before SetHome, as upstream #3578
        // decided, so its priority 2 never stands in the way and the switch is planned.
        val snap = PlannerFixtures.withPriorities(
            PlannerFixtures.snapshot(
                home = PlannerFixtures.stock,
                claimants = listOf(PlannerFixtures.stock, PlannerFixtures.launcher),
                extra = mapOf(
                    PlannerFixtures.installedLauncher(),
                    PlannerFixtures.stock.pkg to PackageState(EnabledState.ENABLED, true, 1, null, false, false, "Android TV Home", false),
                ),
            ),
            PlannerFixtures.stock to 2, PlannerFixtures.launcher to 0,
        )
        val profile = PlannerFixtures.profile()
        val kept = profile.groups.flatMap { it.packages }.map { it.name }.toSet()
        val p = PlannerFixtures.plan(
            PlannerFixtures.setup(profile = profile, choices = PlannerFixtures.choices(kept = kept, installLauncher = false, takeover = true)),
            snapshot = snap,
        )
        val ops = p.steps.map { it.op }
        val off = ops.indexOfFirst { it is Op.Disable && it.pkg == PlannerFixtures.stock.pkg }
        val set = ops.indexOfFirst { it == Op.SetHome(PlannerFixtures.launcher) }
        assertTrue(off >= 0 && set > off, "stock home is not turned off before SetHome: off=$off set=$set")
        assertTrue(Op.VerifyHome(PlannerFixtures.launcher) in ops)
    }
}
