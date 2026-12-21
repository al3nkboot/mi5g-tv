package tv.cleanyour.core.planner

import org.junit.Test
import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.GroupDefault
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageEntry
import tv.cleanyour.core.model.PackageGroup
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.spec.SafetyTier
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Safety tiers (v3): an UNSAFE package is locked by default in every plan kind that
// switches packages off, and only an explicit per-package unlock lets it go off.
// com.tcl.settings is unsafe (the TV's Settings app, rule U5) and is not otherwise
// protected on the reference Xiaomi profile, so the tier lock is what holds it.
class SafetyTierPlanTest {
    private val unsafe = PackageName("com.tcl.settings")
    private val on = PackageState(EnabledState.ENABLED, true, 1, null, false, false, "TCL settings", false)
    private val snapshot = PlannerFixtures.snapshot(extra = mapOf(unsafe to on))

    private fun profileWithUnsafeGroup() = PlannerFixtures.profile(extraGroups = listOf(
        PackageGroup("other", "Other background services", GroupDefault.DISABLE, listOf(PackageEntry(unsafe, null))),
    ))

    private fun choices(unlocked: Set<PackageName> = emptySet(), extraOff: Set<PackageName> = emptySet()) =
        PlannerFixtures.choices(extraOff = extraOff, installLauncher = false, takeover = false)
            .copy(unlockedUnsafe = unlocked)

    @Test fun unsafeIsNotSwitchedOffByDefaultInSetup() {
        val plan = PlannerFixtures.plan(
            PlannerFixtures.setup(profileWithUnsafeGroup(), choices()), snapshot)
        assertTrue(plan.steps.none { it.op == Op.Disable(unsafe) }, "locked unsafe package in the steps")
        val row = plan.summary.groups.flatMap { it.rows }.single { it.pkg == unsafe }
        assertEquals(SafetyTier.UNSAFE, row.safetyTier)
        assertTrue(row.unsafeLocked && row.protected && !row.off, row.toString())
        assertEquals(DefaultPlanner.REASON_UNSAFE_LOCKED, row.whyProtected)
    }

    @Test fun explicitUnlockLetsSetupSwitchUnsafeOff() {
        val plan = PlannerFixtures.plan(
            PlannerFixtures.setup(profileWithUnsafeGroup(), choices(unlocked = setOf(unsafe))), snapshot)
        assertTrue(plan.steps.any { it.op == Op.Disable(unsafe) }, "unlocked unsafe package not switched off")
        val row = plan.summary.groups.flatMap { it.rows }.single { it.pkg == unsafe }
        assertEquals(SafetyTier.UNSAFE, row.safetyTier)
        assertTrue(!row.unsafeLocked && row.off, row.toString())
    }

    @Test fun unsafeExtraOffIsRefusedWhileLocked() {
        val reasons = PlannerFixtures.refused(
            PlannerFixtures.setup(PlannerFixtures.profile(), choices(extraOff = setOf(unsafe))), snapshot)
        assertTrue(reasons.any { DefaultPlanner.REASON_UNSAFE_LOCKED in it }, reasons.toString())
    }

    @Test fun switchOffRefusesLockedUnsafeAndAcceptsUnlocked() {
        val reasons = PlannerFixtures.refused(PlanRequest.SwitchOff(setOf(unsafe)), snapshot)
        assertTrue(reasons.any { DefaultPlanner.REASON_UNSAFE_LOCKED in it }, reasons.toString())
        val plan = PlannerFixtures.plan(PlanRequest.SwitchOff(setOf(unsafe), unlockedUnsafe = setOf(unsafe)), snapshot)
        assertTrue(plan.steps.any { it.op == Op.Disable(unsafe) })
        val row = plan.summary.groups.flatMap { it.rows }.single { it.pkg == unsafe }
        assertEquals(SafetyTier.UNSAFE, row.safetyTier)
    }

    @Test fun everyRowCarriesItsTier() {
        val plan = PlannerFixtures.plan(PlannerFixtures.setup(), PlannerFixtures.snapshot())
        val rows = plan.summary.groups.flatMap { it.rows }
        assertTrue(rows.isNotEmpty())
        // The reference profile's rows are all in facts.tsv, so all carry a tier.
        assertTrue(rows.all { it.safetyTier != null }, rows.filter { it.safetyTier == null }.toString())
        assertTrue(rows.none { it.unsafeLocked && it.off }, "a locked unsafe row is off")
    }
}
