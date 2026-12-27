package tv.cleanyour.core.planner

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.spec.BundledProfileSource
import tv.cleanyour.core.spec.KnownLaunchers
import kotlin.test.Test
import kotlin.test.assertTrue

// Issue #60: on the Amlogic t950s_be30ak the Zeasn home (com.zeasn.launcher) is tied to the
// inputs (com.cultraview.livetv) and boot, and the set has no Accessibility menu. The safe
// profile must switch Home by set-home-activity alone: the plan holds no Op.Disable for the
// Zeasn home, the inputs app, or any system package, even when the person asks for the
// profile's optional groups.
class T950sSafeProfile60Test {
    @Test fun theT950sHomeSwitchDisablesNoSystemPackage() {
        val t950s = BundledProfileSource.bundled.profiles.first { it.id == "amlogic-t950s-be30ak" }
        val zeasn = KnownLaunchers.ZEASN
        val livetv = PackageName("com.cultraview.livetv")
        fun system(label: String) = PackageState(EnabledState.ENABLED, true, 1, null, false, false, label, false)
        val snap = PlannerFixtures.snapshot(
            home = zeasn,
            claimants = listOf(zeasn, PlannerFixtures.launcher),
            extra = mapOf(
                PlannerFixtures.installedLauncher(),
                zeasn.pkg to system("Zeasn Home"),
                livetv to system("Live TV"),
            ) + t950s.groups.flatMap { it.packages }.associate { it.name to system(it.name.value) },
        )
        // Everything the profile lists is kept, so the only switch-off the plan could still hold
        // is the home switch's own; the launcher is already installed, so no install steps either.
        val kept = t950s.groups.flatMap { it.packages }.map { it.name }.toSet()
        val p = PlannerFixtures.plan(
            PlannerFixtures.setup(
                profile = t950s,
                choices = PlannerFixtures.choices(kept = kept, installLauncher = false, takeover = true),
            ),
            snapshot = PlannerFixtures.withPriorities(snap, zeasn to 0, PlannerFixtures.launcher to 0),   // Issue #21: both claims at 0, as on the TV
        )
        val systemPkgs = snap.packages.filterValues { it.system }.keys
        val off = p.steps.map { it.op }.filterIsInstance<Op.Disable>().map { it.pkg }
        assertTrue(off.none { it in systemPkgs }, "the t950s plan switches off system packages: $off")
        assertTrue(zeasn.pkg !in off && livetv !in off, "the t950s plan switches off its home or inputs: $off")
        assertTrue(p.steps.any { it.op == Op.SetHome(PlannerFixtures.launcher) }, p.steps.map { it.op }.toString())
        assertTrue(p.steps.any { it.op == Op.VerifyHome(PlannerFixtures.launcher) })
        val section = p.sections.single()
        assertTrue(Op.SetHome(zeasn) in section.rollback && Op.Enable(zeasn.pkg) !in section.rollback)
    }
}
