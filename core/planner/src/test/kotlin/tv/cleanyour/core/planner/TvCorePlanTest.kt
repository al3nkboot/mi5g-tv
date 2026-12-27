package tv.cleanyour.core.planner

import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.GroupDefault
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageEntry
import tv.cleanyour.core.model.PackageGroup
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.model.Quirk
import tv.cleanyour.core.ops.Denylist
import tv.cleanyour.testing.fixtures.FakeProfileSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TvCorePlanTest {
    private val liveTv = PackageName("com.vendor.livetv")
    private val enabled = PackageState(EnabledState.ENABLED, true, 1, null, false, false, null, false)
    private val snap = PlannerFixtures.snapshot(extra = mapOf(liveTv to enabled))

    private fun profile() = PlannerFixtures.profile().copy(liveTv = liveTv)

    @Test fun setupShowsTheProfilesLiveTvAsProtectedInsteadOfDisablingIt() {
        val group = PackageGroup("tv", "Live TV", GroupDefault.DISABLE, listOf(PackageEntry(liveTv, null)))
        val prof = PlannerFixtures.profile(extraGroups = listOf(group)).copy(liveTv = liveTv)
        val plan = PlannerFixtures.plan(PlannerFixtures.setup(profile = prof), snap)
        val row = plan.summary.groups.single { it.id == group.id }.rows.single()
        assertEquals(Denylist.REASON_TV_CORE, row.whyProtected)
        assertTrue(row.protected && !row.off)
        assertTrue(plan.steps.none { it.op is Op.Disable && it.op.pkg == liveTv })
    }

    @Test fun customAndManageRequestsRefuseTheProfilesLiveTv() {
        val custom = PlannerFixtures.refused(
            PlannerFixtures.setup(profile = profile(), choices = PlannerFixtures.choices(extraOff = setOf(liveTv))),
            snap,
        )
        assertTrue(custom.single().contains(Denylist.REASON_TV_CORE), custom.toString())

        val planner = PlannerFixtures.planner(profiles = FakeProfileSource(listOf(profile())))
        for (request in listOf(PlanRequest.SwitchOff(setOf(liveTv)), PlanRequest.Leftovers(setOf(liveTv)))) {
            val result = planner.plan(request, snap, PlannerFixtures.facts, emptyList())
            val refused = assertIs<PlanResult.Refused>(result)
            assertTrue(refused.reasons.single().contains(Denylist.REASON_TV_CORE), refused.toString())
        }
    }

    @Test fun theHomeSwitchDoesNotDisableAStockLauncherNamedAsLiveTv() {
        val prof = PlannerFixtures.profile().copy(liveTv = PlannerFixtures.stock.pkg)
        // Issue #21: the stock home claims HOME at 0 here, so keeping it on does not outrank ours.
        val plan = PlannerFixtures.plan(PlannerFixtures.setup(profile = prof), PlannerFixtures.withPriorities(PlannerFixtures.snapshot(), PlannerFixtures.stock to 0))
        assertTrue(plan.steps.none { it.op is Op.Disable && it.op.pkg == PlannerFixtures.stock.pkg })
    }

    @Test fun theHomeSwitchDoesNotDisableTheMediaTekInputSetupWizard() {
        val wizard = PackageName("com.mediatek.wwtv.setupwizard")
        val prof = PlannerFixtures.profile(quirks = setOf(Quirk.HOME_TAKEOVER_SETUPWRAITH), setupWraith = wizard)
        val snapshot = PlannerFixtures.snapshot(extra = mapOf(wizard to enabled))
        val plan = PlannerFixtures.plan(PlannerFixtures.setup(profile = prof), snapshot)
        assertTrue(plan.steps.none { it.op is Op.Disable && it.op.pkg == wizard })
    }
}
