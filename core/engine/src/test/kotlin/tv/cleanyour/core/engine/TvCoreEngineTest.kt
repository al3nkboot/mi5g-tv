package tv.cleanyour.core.engine

import kotlinx.coroutines.test.runTest
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.ops.Denylist
import tv.cleanyour.core.spec.ProfileResolution
import tv.cleanyour.core.session.ExecResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TvCoreEngineTest {
    // Mi5G 2.5 (UrTV idea): even an old/tampered plan cannot disable the current profile's Live TV
    // when the package is absent from the snapshot and its live dump has no readable state.
    @Test fun theLiveCheckFailsClosedForProfileLiveTvWithUnknownState() = runTest(timeout = TEST_TIMEOUT) {
        val h = Harness(this)
        val liveTv = PackageName("com.vendor.livetv")
        val plan = h.opsPlan(Op.Disable(liveTv))   // prior state is unknown; the package is not on this scripted TV
        val prof = h.profile().copy(liveTv = liveTv)
        h.profiles.resolver = { _, _ -> ProfileResolution.Exact(prof) }
        h.tv.answer = { line -> if (line == "dumpsys package ${liveTv.value}") ExecResult(0, "", "", false, 1) else null }
        val engine = h.engine()
        engine.start(plan, h.tv, plan.hash, h.pass())
        val finished = assertIs<RunState.Finished>(h.settle(engine))
        assertEquals(RunStatus.COMPLETED_WITH_SKIPS, finished.status)
        assertEquals(listOf(plan.steps.single()), finished.skipped)
        assertEquals(0, h.tv.execs("pm disable-user"), "the protected line was never sent")
        val failed = h.records(plan).filterIsInstance<JournalRecord.Failed>().single()
        assertEquals(DefaultEngine.PROTECTED + Denylist.REASON_TV_CORE, failed.error)
        assertTrue(ChangeRecords.fromJournal(h.records(plan)).isEmpty())
    }
}
