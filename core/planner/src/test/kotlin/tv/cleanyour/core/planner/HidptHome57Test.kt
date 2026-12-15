package tv.cleanyour.core.planner

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.spec.BundledProfileSource
import tv.cleanyour.core.spec.KnownLaunchers
import kotlin.test.Test
import kotlin.test.assertTrue

// Issue #57, reopened on 2.7.3: on the HiDPT SMART_TV (Hi3751V350, CVTE firmware) setup worked
// in-session but a full reboot handed Home back to com.cvte.tv.launcher.mars, with it and
// com.gathin.tvhome both active HOME claimants at priority 0. The reporter warns that switching
// the stock home off boot-loops this board and the set has no Accessibility menu, so the only
// safe switch is set-home-activity with the CVTE home left enabled. The shipped profile named
// the CVTE home (the first #57 fix) but carried no keep-enabled quirk, so the takeover plan
// still held an Op.Disable for it. This plan must hold none, for it or any system package.
class HidptHome57Test {
    @Test fun theHidptHomeSwitchDisablesNoSystemPackage() {
        val hidpt = BundledProfileSource.bundled.profiles.first { it.id == "hidpt-smart-tv" }
        val cvte = KnownLaunchers.CVTE_MARS
        val snap = PlannerFixtures.snapshot(
            home = cvte,
            claimants = listOf(cvte, PlannerFixtures.launcher),
            extra = mapOf(
                PlannerFixtures.installedLauncher(),
                cvte.pkg to PackageState(EnabledState.ENABLED, true, 1, null, false, false, "CVTE Home", false),
            ),
        )
        // Everything the profile lists is kept, so the only switch-off the plan could still hold
        // is the home switch's own; the launcher is already installed, so no install steps either.
        val kept = hidpt.groups.flatMap { it.packages }.map { it.name }.toSet()
        val p = PlannerFixtures.plan(
            PlannerFixtures.setup(
                profile = hidpt,
                choices = PlannerFixtures.choices(kept = kept, installLauncher = false, takeover = true),
            ),
            snapshot = snap,
        )
        val system = snap.packages.filterValues { it.system }.keys
        val off = p.steps.map { it.op }.filterIsInstance<Op.Disable>().map { it.pkg }
        assertTrue(off.none { it in system }, "the HiDPT plan switches off system packages: $off")
        assertTrue(cvte.pkg !in off, "the HiDPT plan switches off the CVTE home: $off")
        // The switch itself still runs, by set-home-activity alone, inside its guarded section,
        // and the rollback needs no Enable for a home that was never switched off.
        assertTrue(p.steps.any { it.op == Op.SetHome(PlannerFixtures.launcher) }, p.steps.map { it.op }.toString())
        assertTrue(p.steps.any { it.op == Op.VerifyHome(PlannerFixtures.launcher) })
        val section = p.sections.single()
        assertTrue(Op.SetHome(cvte) in section.rollback && Op.Enable(cvte.pkg) !in section.rollback)
    }
}
