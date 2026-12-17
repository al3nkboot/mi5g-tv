package tv.cleanyour.core.flows

import tv.cleanyour.core.ops.ShellTokens as OpsTokens
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import tv.cleanyour.core.engine.DefaultEngine
import tv.cleanyour.core.engine.JournalRecord
import tv.cleanyour.core.engine.PauseReason
import tv.cleanyour.core.engine.RunState
import tv.cleanyour.core.model.AdbError
import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.engine.RunStatus
import tv.cleanyour.core.engine.StartRefusal
import tv.cleanyour.core.engine.StartResult
import tv.cleanyour.core.model.ArtifactRef
import tv.cleanyour.core.model.ApkInfo
import tv.cleanyour.core.model.LauncherState
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.model.SnapshotReason
import tv.cleanyour.testing.fixtures.FakeLauncherPin
import tv.cleanyour.core.model.Level
import tv.cleanyour.core.model.Module
import tv.cleanyour.core.model.ModuleVersion
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PermissionStatement
import tv.cleanyour.core.model.PlanId
import tv.cleanyour.core.model.Tier
import tv.cleanyour.core.model.Tv
import tv.cleanyour.core.model.TvAnimationScale
import tv.cleanyour.core.model.TvKeyEvent
import tv.cleanyour.testing.fixtures.FakeTvSession
import tv.cleanyour.core.model.WizardDraft
import tv.cleanyour.core.planner.PlanKind
import tv.cleanyour.core.planner.PlanRequest
import tv.cleanyour.core.planner.PlanResult
import tv.cleanyour.core.registry.FetchFailure
import tv.cleanyour.core.spec.DecodeResult
import tv.cleanyour.core.spec.LauncherConfigCodec
import tv.cleanyour.core.spec.LauncherConfigDoc
import tv.cleanyour.testing.fixtures.FakeThemeSource
import tv.cleanyour.core.spec.Theme
import tv.cleanyour.core.registry.IndexState
import tv.cleanyour.core.trust.VerifiedIndex
import tv.cleanyour.testing.fixtures.FakeApkInspector
import tv.cleanyour.testing.fixtures.FakeArtifactFetcher
import tv.cleanyour.testing.fixtures.FakeCredentialGate
import tv.cleanyour.testing.fixtures.FakeEngine
import tv.cleanyour.testing.fixtures.Samples
import tv.cleanyour.testing.fixtures.sha256Of
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ManageMachinesTest {

    // The journal of a finished run that switched `pkgs` off, recorded the way the engine writes it.
    private suspend fun Harness.ranDisable(tv: Tv, pkgs: List<PackageName>, id: String = "01FAKERUN0000000000000001") {
        val plan = plan(pkgs.map { Op.Disable(it) }, id = id)
        ledger.record(plan)
        journal.append(JournalRecord.PlanStart(plan.id, tv.id, Samples.zeroHash, pkgs.size, plan.hash, "0.1.0", 0))
        pkgs.forEachIndexed { i, p ->
            journal.append(JournalRecord.Begin(plan.id, i, Op.Disable(p), listOf("fake"), null, 10L + i))
            journal.append(JournalRecord.Done(plan.id, i, 0, true, 5))
        }
        journal.append(JournalRecord.End(plan.id, RunStatus.COMPLETED))
    }

    private fun Harness.respond(kind: PlanKind, ops: List<Op>) {
        val previous = planner.respond
        planner.respond = { r, snap ->
            val k = when (r) { is PlanRequest.PutBack -> PlanKind.PUT_BACK; is PlanRequest.SwitchOff -> PlanKind.SWITCH_OFF
                is PlanRequest.Leftovers -> PlanKind.LEFTOVERS; is PlanRequest.UndoEverything -> PlanKind.UNDO_EVERYTHING
                is PlanRequest.AddModule -> PlanKind.ADD_MODULE; is PlanRequest.RemoveModule -> PlanKind.REMOVE_MODULE; else -> null }
            if (k == kind) PlanResult.Ok(plan(ops, kind = kind, id = "01FAKE" + kind.name.take(4) + "00000000000000001")) else previous(r, snap)
        }
    }

    @Test fun ledgerDerivesChangesAndWhatIsStillOff() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg, promoPkg))
        assertEquals(2, h.ledger.changes(tv.id).size)
        assertEquals(listOf(adPkg, promoPkg), h.ledger.switchedOffByUs(tv.id))
        val back = h.plan(listOf(Op.Enable(adPkg)), id = "01FAKERUN0000000000000002")
        h.ledger.record(back)
        h.journal.append(JournalRecord.Begin(back.id, 0, Op.Enable(adPkg), listOf("fake"), null, 99))
        h.journal.append(JournalRecord.Done(back.id, 0, 0, true, 5))
        assertEquals(listOf(promoPkg), h.ledger.switchedOffByUs(tv.id))
        val p = h.ledger.progress(PlanId("01FAKERUN0000000000000001"))
        assertEquals(2, p.doneDisables)
        assertTrue(p.ended)
    }

    @Test fun putBackRunsOnePlanWithTheGateAndOffersUndo() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        val m = SwitchedOffMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertEquals(listOf(adPkg), m.state.value.groups.flatMap { g -> g.rows.map { it.pkg } })
        m.effects.test {
            m.dispatch(SwitchedOffIntent.PutBack(adPkg))
            settle()
            val snack = assertIs<ManageEffect.Snackbar>(drain().single())
            assertEquals(SnackKind.PUT_BACK, snack.kind)
            assertTrue(snack.undo)
            assertEquals(adPkg, snack.pkg)
        }
        assertEquals(1, h.credential.prompts.size)
        assertTrue(h.planner.requests.any { it == PlanRequest.PutBack(adPkg) })
        assertTrue(h.planner.requests.any { it is PlanRequest.WriteRestorePoint })   // D44 after every plan
        assertNull(m.state.value.busy)
    }

    // RF-LAUNCHER-250 F1: a switch-off the TV's live check kept, because the package runs the TV's
    // inputs, ends the run with a skip (no open-run card, no Carry on loop) and says so in its own line.
    @Test fun aSwitchOffKeptForTheTvInputsSaysSoAndLeavesNoOpenRun() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.SWITCH_OFF, listOf(Op.Disable(adPkg)))
        h.engine.onStart = { p ->
            if (p.kind != PlanKind.SWITCH_OFF) finish(p, RunStatus.COMPLETED) else {
                h.journal.append(JournalRecord.Begin(p.id, 0, p.steps[0].op, listOf("fake"), null, 20))
                h.journal.append(JournalRecord.Failed(p.id, 0, null, DefaultEngine.KEPT_TV_INPUT, ""))
                emit(p.tvId, RunState.Finished(p, RunStatus.COMPLETED_WITH_SKIPS, listOf(p.steps[0]), null))
            }
        }
        val deps = h.manageDeps()
        val m = SwitchedOffMachine(deps, backgroundScope, tv.id)
        settle()
        m.effects.test {
            m.dispatch(SwitchedOffIntent.Undo(adPkg))
            settle()
            val snack = assertIs<ManageEffect.Snackbar>(drain().single())
            assertEquals(SnackKind.KEPT_TV_INPUT, snack.kind)
            assertFalse(snack.undo)
        }
        assertIs<RunState.Finished>(h.engine.runState(tv.id).value)
        assertTrue(h.engine.calls.none { it is FakeEngine.Call.ContinueRun })
        assertNull(deps.openWrites.current.value, "no open-run card")
        assertNull(m.state.value.busy)
        // A switch-off that went through is the usual line.
        h.engine.onStart = { p -> finish(p, RunStatus.COMPLETED) }
        m.effects.test {
            m.dispatch(SwitchedOffIntent.Undo(adPkg))
            settle()
            assertEquals(SnackKind.SWITCHED_OFF, assertIs<ManageEffect.Snackbar>(drain().single()).kind)
        }
    }

    // Issue #10 in Manage: "Switch off" of a package the TV keeps on (the engine skips it, nothing
    // changed) never says it was switched off. It says Done's "wouldn't switch off" line, with no Undo.
    @Test fun aSwitchOffTheTvKeptOnSaysItWouldNotSwitchOff() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.SWITCH_OFF, listOf(Op.Disable(adPkg)))
        h.engine.onStart = { p ->
            if (p.kind != PlanKind.SWITCH_OFF) finish(p, RunStatus.COMPLETED) else {
                h.journal.append(JournalRecord.Begin(p.id, 0, p.steps[0].op, listOf("fake"), null, 20))
                h.journal.append(JournalRecord.Failed(p.id, 0, null, "verify: expected package:${adPkg.value} listed by pm list packages -d, got ", ""))
                emit(p.tvId, RunState.Finished(p, RunStatus.COMPLETED_WITH_SKIPS, listOf(p.steps[0]), null))
            }
        }
        val m = SwitchedOffMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.effects.test {
            m.dispatch(SwitchedOffIntent.Undo(adPkg))
            settle()
            val snack = assertIs<ManageEffect.Snackbar>(drain().single())
            assertEquals(SnackKind.KEPT_ON, snack.kind)
            assertFalse(snack.undo)
        }
        // A put back is never read as a kept-on switch-off.
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        h.engine.onStart = { p -> finish(p, RunStatus.COMPLETED) }
        m.effects.test {
            m.dispatch(SwitchedOffIntent.PutBack(adPkg))
            settle()
            assertEquals(SnackKind.PUT_BACK, assertIs<ManageEffect.Snackbar>(drain().single()).kind)
        }
    }

    @Test fun putBackCancelledAtTheGateChangesNothing() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        h.credential.mode = FakeCredentialGate.Mode.FAIL
        val m = SwitchedOffMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(SwitchedOffIntent.PutBack(adPkg)); settle()
        assertTrue(h.engine.calls.none { it is FakeEngine.Call.Start })
    }

    // R5, D7: a write cancelled at the gate is not a write, so the background rule leaves the TV
    // alone; closing the session after a real write (Forget this TV) switches debugging off first.
    @Test fun debuggingGoesOffOnlyAfterAWriteAndBeforeTheSessionCloses() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        h.credential.mode = FakeCredentialGate.Mode.FAIL
        h.sessionEnd.watch(backgroundScope)
        val m = SwitchedOffMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(SwitchedOffIntent.PutBack(adPkg)); settle()
        h.foreground.set(false); settle(10 * 60_000L + 100)
        assertFalse(h.planner.requests.any { it == PlanRequest.DebugOff }, "a cancelled gate is not a write")
        h.foreground.set(true); settle()
        h.credential.mode = FakeCredentialGate.Mode.PASS
        m.dispatch(SwitchedOffIntent.PutBack(adPkg)); settle()
        assertTrue(h.engine.calls.any { it is FakeEngine.Call.Start && it.plan.kind == PlanKind.PUT_BACK })
        val s = TvSettingsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        s.dispatch(TvSettingsIntent.Forget); settle()
        assertTrue(h.planner.requests.any { it == PlanRequest.DebugOff }, "Forget closes the session, debug_off first")
        assertTrue(h.tvs.tvs.value.isEmpty())
    }

    @Test fun leftoversFindsWhatCameBackAndSwitchesItOff() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.LEFTOVERS, listOf(Op.Disable(adPkg)))
        val m = LeftoversMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        val found = assertIs<LeftoversState.Found>(m.state.value)
        // No facts and no label: the name is read from the package, never the raw package (round 3).
        assertEquals(listOf("Miui Analytics"), found.names)
        assertEquals(PlanRequest.Leftovers(setOf(adPkg)), h.planner.requests.filterIsInstance<PlanRequest.Leftovers>().first())
        m.dispatch(LeftoversIntent.SwitchOff); settle()
        assertEquals(LeftoversState.Done(1), m.state.value)
    }

    @Test fun leftoversWithNothingBack() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        val m = LeftoversMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertEquals(LeftoversState.Nothing, m.state.value)
    }

    @Test fun undoEverythingPreviewsThenConfirmsThenRuns() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg, promoPkg))
        h.respond(PlanKind.UNDO_EVERYTHING, listOf(Op.Enable(promoPkg), Op.Enable(adPkg)))
        val m = RestorePointMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(RestorePointIntent.PreviewUndo); settle()
        val p = assertIs<RestorePhase.Preview>(m.state.value.phase)
        assertEquals(2, p.preview.thingsBack)
        assertFalse(p.confirming)
        m.dispatch(RestorePointIntent.PutEverythingBack); settle()   // not before the confirmation sheet
        assertTrue(h.engine.calls.none { it is FakeEngine.Call.Start })
        m.dispatch(RestorePointIntent.Confirm); settle()
        assertTrue(assertIs<RestorePhase.Preview>(m.state.value.phase).confirming)
        m.dispatch(RestorePointIntent.PutEverythingBack); settle()
        assertIs<RestorePhase.Finished>(m.state.value.phase)
        val undo = h.planner.requests.filterIsInstance<PlanRequest.UndoEverything>().last()
        assertEquals(2, undo.changes.size)
        assertFalse(undo.removeLauncher)
    }

    @Test fun oneTapReSetupSwitchesOffWhatCameBackWithoutASecondTap() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.LEFTOVERS, listOf(Op.Disable(adPkg)))
        val m = LeftoversMachine(h.manageDeps(), backgroundScope, tv.id, auto = true)
        settle()
        assertEquals(LeftoversState.Done(1), m.state.value)
    }

    @Test fun oneTapFullRestoreOpensOnTheConfirmationAndRunsOnlyAfterIt() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.UNDO_EVERYTHING, listOf(Op.Enable(adPkg)))
        val m = RestorePointMachine(h.manageDeps(), backgroundScope, tv.id, auto = true)
        settle()
        assertTrue(assertIs<RestorePhase.Preview>(m.state.value.phase).confirming)
        assertTrue(h.engine.calls.none { it is FakeEngine.Call.Start })
        m.dispatch(RestorePointIntent.PutEverythingBack); settle()
        assertIs<RestorePhase.Finished>(m.state.value.phase)
    }

    @Test fun saveACopyAsksForADocumentAndWritesTheBundle() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        val m = RestorePointMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.effects.test {
            m.dispatch(RestorePointIntent.SaveCopy); settle()
            val doc = assertIs<ManageEffect.CreateDocument>(drain().single())
            assertTrue(doc.suggestedName.startsWith("cleanyourtv-restore-") && doc.suggestedName.endsWith(".zip"))
        }
        val out = java.io.ByteArrayOutputStream()
        assertTrue(m.writeBundle(out))
        assertEquals(1, h.bundleWriter.written.size)
    }

    @Test fun forgetThisTvAsksForTheCredentialAndDeletesItsRecords() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        val m = TvSettingsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(TvSettingsIntent.Rename("Lounge TV", "Lounge")); settle()
        assertEquals("Lounge TV", h.tvs.tvs.value.single().nickname)
        m.dispatch(TvSettingsIntent.SetLevel(Level.CUSTOM)); settle()
        assertEquals(Level.CUSTOM, h.tvs.tvs.value.single().level)
        m.dispatch(TvSettingsIntent.Forget); settle()
        assertEquals(1, h.credential.prompts.size)
        assertTrue(h.tvs.tvs.value.isEmpty())
        assertTrue(h.documents.paths().none { it.startsWith("tvs/${tv.id.value}") })
    }

    // Issue #2 (A5): "Forget this TV" also ends the engine's paused run for that TV, after its records
    // and journals are gone, so a stuck setup needs no force stop and a new Setup is not RUN_OPEN.
    @Test fun forgetThisTvClearsTheOpenRunSoANewSetupIsNotRunOpen() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        val stuck = h.plan(listOf(Op.Disable(adPkg)), takeover = true)
        h.engine.emit(tv.id, RunState.Paused(stuck, 1, PauseReason.STEP_FAILED, AdbError.NonZeroExit(1, "refused")))
        var goneFirst = false
        h.engine.onAbandon = { id ->
            goneFirst = h.tvs.tvs.value.none { it.id == id } && h.documents.paths().none { it.startsWith("tvs/${id.value}") }
            emit(id, RunState.Idle)
        }
        val m = TvSettingsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(TvSettingsIntent.Forget); settle()
        assertTrue(h.engine.calls.any { it is FakeEngine.Call.Abandon && it.tvId == tv.id })
        assertTrue(goneFirst, "the engine is told after the record and the journals are gone")
        assertEquals(RunState.Idle, h.engine.runState(tv.id).value)
        val fresh = h.plan(listOf(Op.Disable(adPkg)), id = "01FAKEPLAN0000000000000002")
        val result = h.engine.start(fresh, h.session, fresh.hash, h.credential.mint(tv.id))
        assertTrue(result != StartResult.Refused(StartRefusal.RUN_OPEN), "$result")
    }

    // S6: while a run is at work on the TV (running, on the check screen, in step R), Forget this TV
    // and Delete everything are refused with a message; nothing is asked, deleted or abandoned.
    @Test fun forgetAndDeleteEverythingWaitForARunAtWork() = runTest(timeout = 30.seconds) {
        val plan = Harness().plan(listOf(Op.Disable(adPkg)), takeover = true)
        val working = listOf(
            RunState.Running(plan, 0, emptyList(), 10, null),
            RunState.AwaitingConfirm(plan, plan.sections.single(), Samples.NOW_MS + 60_000, null, null),
            RunState.RollingBack(plan, 1),
        )
        for (state in working) {
            val h = Harness()
            val tv = h.knownTv()
            h.engine.emit(tv.id, state)
            val forget = TvSettingsMachine(h.manageDeps(), backgroundScope, tv.id)
            val app = AppSettingsMachine(h.manageDeps(), backgroundScope)
            settle()
            forget.effects.test {
                forget.dispatch(TvSettingsIntent.AskForget)
                forget.dispatch(TvSettingsIntent.Forget); settle()
                assertEquals(ManageEffect.Snackbar(SnackKind.RUN_BUSY, tv.nickname, undo = false), drain().single(), "$state")
            }
            assertFalse(forget.state.value.forgetting || forget.state.value.confirmingForget)
            app.effects.test {
                app.dispatch(AppSettingsIntent.Ask(AppConfirm.DELETE_EVERYTHING))
                app.dispatch(AppSettingsIntent.DeleteEverything); settle()
                assertEquals(ManageEffect.Snackbar(SnackKind.RUN_BUSY_ANY, tv.nickname, undo = false), drain().single(), "$state")
            }
            assertNull(app.state.value.confirm)
            assertTrue(h.credential.prompts.isEmpty(), "$state: nothing asked")
            assertEquals(listOf(tv.id), h.tvs.tvs.value.map { it.id }, "$state: nothing deleted")
            assertTrue(h.engine.calls.none { it is FakeEngine.Call.Abandon }, "$state: the run is not abandoned")
            assertEquals(0, h.diagnosticsClears)
            assertEquals(state, h.engine.runState(tv.id).value)
        }
    }

    // S3: Delete everything deletes the app's diagnostics log too.
    @Test fun deleteEverythingClearsTheDiagnosticsLog() = runTest(timeout = 30.seconds) {
        val h = Harness()
        h.knownTv()
        val m = AppSettingsMachine(h.manageDeps(), backgroundScope)
        settle()
        m.dispatch(AppSettingsIntent.Ask(AppConfirm.DELETE_EVERYTHING))
        m.dispatch(AppSettingsIntent.DeleteEverything); settle()
        assertTrue(h.tvs.tvs.value.isEmpty())
        assertEquals(1, h.diagnosticsClears)
    }

    @Test fun resetMyKeyAlwaysPromptsAndClearsPasses() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.gate.remember(h.credential.mint(tv.id))
        val m = AppSettingsMachine(h.manageDeps(), backgroundScope)
        settle()
        assertEquals("TEE", m.state.value.keyBacking)
        m.dispatch(AppSettingsIntent.Ask(AppConfirm.RESET_KEY)); settle()
        assertEquals(AppConfirm.RESET_KEY, m.state.value.confirm)
        m.dispatch(AppSettingsIntent.ResetKey); settle()
        assertEquals(1, h.keyInfo.resets)
        assertEquals("GATE_SUBTITLE_RESET_KEY", h.credential.prompts.single().subtitle)
        assertNull(h.gate.cached(tv.id))
        m.dispatch(AppSettingsIntent.CheckUpdates); settle()
        assertEquals(UpdateCheck.Available("0.2.0"), m.state.value.update)
    }

    @Test fun manageShowsTheTvAndOpensSections() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        val m = ManageMachine(h.manageDeps(), backgroundScope, null)
        settle()
        val card = assertNotNull(m.state.value.current)
        assertEquals(1, card.switchedOff)
        assertTrue(card.clean)
        assertEquals(ChipState.CONNECTED, card.chip)
        m.effects.test {
            m.dispatch(ManageIntent.Open(ManageSection.SWITCHED_OFF)); settle()
            assertEquals(ManageEffect.Navigate("switchedoff/${tv.id.value}"), drain().single())
        }
    }

    @Test fun addModuleFetchesChecksTheSignerInstallsAndMirrorsTheKey() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val apk = "retro apk bytes".encodeToByteArray()
        val signer = sha256Of("signer".encodeToByteArray())
        val ref = ArtifactRef("https://github.com/x/retro.apk", apk.size.toLong(), sha256Of(apk), signer)
        val version = ModuleVersion(1, "0.1.0", "2026-10-03", ref, listOf(PermissionStatement("INTERNET", "Uses the internet")), "Fetches game files", 21, emptyList(), emptyList())
        val retro = Module("retro", "Retro", "NES games on the TV", "A card", PackageName("io.github.example.retro"), "card", Tier.COMMUNITY,
            "example", "https://github.com/example/retro", "MIT", null, null, listOf(version))
        h.registry.onRefresh = { IndexState.Ready(VerifiedIndex(1, Long.MAX_VALUE, listOf(retro), emptyList()), stale = false, fetchedAtMs = 0) }
        h.inspector = FakeApkInspector(mapOf(sha256Of(apk) to ApkInfo(retro.pkg, 1, "0.1.0", signer, sha256Of(apk), apk.size.toLong(), "test")))
        h.respond(PlanKind.ADD_MODULE, listOf(Op.Disable(adPkg)))
        val tv = h.knownTv()
        val m = ModulesMachine(h.manageDeps(FakeArtifactFetcher(h.blobs, mapOf(ref.url to apk))), backgroundScope, tv.id, pollMs = 1_000)
        settle()
        assertEquals(listOf("retro"), m.state.value.available.map { it.id })
        m.dispatch(ModulesIntent.Open("retro")); settle()
        assertEquals("${signer.hex.substring(0, 4)} ${signer.hex.substring(4, 8)} ${signer.hex.substring(8, 12)}", m.state.value.detail?.key12)
        m.dispatch(ModulesIntent.Add("retro")); settle()
        val asking = assertIs<InstallStep.Asking>(m.state.value.install)
        assertEquals(keyDigest12(signer), asking.key12)
        assertTrue(h.planner.requests.any { it is PlanRequest.AddModule })
        h.cardAnswer = CardAnswer.SHOWN
        settle(1_100)
        assertIs<InstallStep.Shown>(m.state.value.install)
    }

    @Test fun aReSignedApkNeverReachesThePlanner() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val apk = "retro apk bytes".encodeToByteArray()
        val signer = sha256Of("signer".encodeToByteArray())
        val ref = ArtifactRef("https://github.com/x/retro.apk", apk.size.toLong(), sha256Of(apk), signer)
        val version = ModuleVersion(1, "0.1.0", "2026-10-03", ref, emptyList(), "", 21, emptyList(), emptyList())
        val retro = Module("retro", "Retro", "NES", "A card", PackageName("io.github.example.retro"), "card", Tier.COMMUNITY,
            "example", "https://github.com/example/retro", "MIT", null, null, listOf(version))
        h.registry.onRefresh = { IndexState.Ready(VerifiedIndex(1, Long.MAX_VALUE, listOf(retro), emptyList()), stale = false, fetchedAtMs = 0) }
        val other = sha256Of("someone else".encodeToByteArray())
        h.inspector = FakeApkInspector(mapOf(sha256Of(apk) to ApkInfo(retro.pkg, 1, "0.1.0", other, sha256Of(apk), apk.size.toLong(), "test")))
        val tv = h.knownTv()
        val m = ModulesMachine(h.manageDeps(FakeArtifactFetcher(h.blobs, mapOf(ref.url to apk))), backgroundScope, tv.id)
        settle()
        m.dispatch(ModulesIntent.Add("retro")); settle()
        assertEquals(FetchFailure.SIGNER_MISMATCH, assertIs<InstallStep.Failed>(m.state.value.install).fetch)
        assertTrue(h.planner.requests.none { it is PlanRequest.AddModule })
    }

    // 1.6.1 repro of "can't add a modules card, I don't know why": a refused AddModule plan showed
    // InstallStep.Failed(name, null), i.e. "couldn't be installed" with an empty reason.
    @Test fun aRefusedAddSaysWhy() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val apk = "retro apk bytes".encodeToByteArray()
        val signer = sha256Of("signer".encodeToByteArray())
        val ref = ArtifactRef("https://github.com/x/retro.apk", apk.size.toLong(), sha256Of(apk), signer)
        val version = ModuleVersion(1, "0.1.0", "2026-10-03", ref, emptyList(), "", 21, emptyList(), emptyList())
        val retro = Module("retro", "Retro", "NES", "A card", PackageName("io.github.example.retro"), "card", Tier.COMMUNITY,
            "example", "https://github.com/example/retro", "MIT", null, null, listOf(version))
        h.registry.onRefresh = { IndexState.Ready(VerifiedIndex(1, Long.MAX_VALUE, listOf(retro), emptyList()), stale = false, fetchedAtMs = 0) }
        h.inspector = FakeApkInspector(mapOf(sha256Of(apk) to ApkInfo(retro.pkg, 1, "0.1.0", signer, sha256Of(apk), apk.size.toLong(), "test")))
        h.planner.respond = { _, _ -> PlanResult.Refused(listOf("Retro is already on the TV, installed with another key")) }
        val tv = h.knownTv()
        val m = ModulesMachine(h.manageDeps(FakeArtifactFetcher(h.blobs, mapOf(ref.url to apk))), backgroundScope, tv.id)
        settle()
        m.dispatch(ModulesIntent.Add("retro")); settle()
        val failed = assertIs<InstallStep.Failed>(m.state.value.install)
        assertEquals(InstallBlock.REFUSED, failed.why)
        assertTrue(failed.detail!!.contains("another key"))
    }

    @Test fun aModuleTheTvCannotRunSaysWhyInsteadOfOpeningNothing() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val ref = ArtifactRef("https://github.com/x/retro.apk", 3, sha256Of("abc".encodeToByteArray()), sha256Of("s".encodeToByteArray()))
        val version = ModuleVersion(1, "0.1.0", "2026-10-03", ref, emptyList(), "", 99, emptyList(), emptyList())
        val retro = Module("retro", "Retro", "NES", "A card", PackageName("io.github.example.retro"), "card", Tier.COMMUNITY,
            "example", "https://github.com/example/retro", "MIT", null, null, listOf(version))
        h.registry.onRefresh = { IndexState.Ready(VerifiedIndex(1, Long.MAX_VALUE, listOf(retro), emptyList()), stale = false, fetchedAtMs = 0) }
        val tv = h.knownTv()
        val m = ModulesMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(ModulesIntent.Open("retro")); settle()
        assertEquals(InstallBlock.NOT_COMPATIBLE, assertIs<InstallStep.Failed>(m.state.value.install).why)
        m.dispatch(ModulesIntent.Add("retro")); settle()
        assertEquals(InstallBlock.NOT_COMPATIBLE, assertIs<InstallStep.Failed>(m.state.value.install).why)
    }

    @Test fun gateKeeperCachesForTenMinutesPerTv() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val id = Samples.miTvId()
        assertNotNull(h.gate.pass(id, "Mi TV 4A"))
        assertNotNull(h.gate.pass(id, "Mi TV 4A"))
        assertEquals(1, h.credential.prompts.size)
        h.clock.advance(10 * 60_000 + 1)
        assertNull(h.gate.cached(id))
        assertNotNull(h.gate.pass(id, "Mi TV 4A"))
        assertEquals(2, h.credential.prompts.size)
    }

    // RFC-W8-4: the app-level pass ("Reset my key", "Delete everything") is never cached.
    @Test fun theAppLevelPassIsNeverCached() = runTest(timeout = 30.seconds) {
        val h = Harness()
        assertNotNull(h.gate.passWithSubtitle(APP_GATE_ID, "Reset my key", forcePrompt = true))
        assertNull(h.gate.cached(APP_GATE_ID))
        assertNotNull(h.gate.passWithSubtitle(APP_GATE_ID, "Delete everything"))
        assertEquals(2, h.credential.prompts.size)
        assertNull(h.gate.cached(APP_GATE_ID))
    }

    @Test fun tvAccessShowsTheDebuggingStepUntilThePortOpens() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = Samples.tv()
        h.tvs.upsert(tv)
        var result: AccessResult? = null
        backgroundScope.launchAccess(h, tv) { result = it }
        settle()
        assertIs<Reach.NeedsDebugging>(h.access.reach.value)
        h.discovery.open5555[HOST] = true
        settle(2_100)
        assertIs<AccessResult.Ok>(result)
        assertEquals(Reach.Idle, h.access.reach.value)
    }

    @Test fun tvJsonRoundTrips() {
        val record = Samples.tv().copy(wizard = WizardDraft(3, Level.CUSTOM, setOf(adPkg), setOf(promoPkg), listOf(promoPkg), "aurora", true, PlanId("p1"), 5))
        assertEquals(record, TvJson.decode(TvJson.encode(record)))
        assertEquals("0000 0000 0000", keyDigest12(Samples.zeroHash))
    }

    @Test fun operationNoticesFollowTheRun() {
        val plan = Harness().plan(listOf(Op.Disable(adPkg)), takeover = true)
        val running = tv.cleanyour.core.engine.RunState.Running(plan, 1, emptyList(), 58, null)
        assertEquals("NOTIFY_PROGRESS{percent=58,tv=Mi TV 4A}", OperationNotices.of(plan.tvId, "Mi TV 4A", running, KeyCopy)?.text)
        assertTrue(OperationNotices.needsForeground(plan))
        assertFalse(OperationNotices.needsForeground(Harness().plan(listOf(Op.Enable(adPkg)))))
    }

    // R5-W8 O2: a Manage write paused by a lost connection shows the open-run card, not the generic
    // "failed" snackbar; the next write on that TV shows the same card without a new plan or prompt;
    // "Carry on" continues the run with the pass and the card goes once it finishes.
    @Test fun aPausedWriteShowsTheOpenRunCardAndCarryOnFinishesIt() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg, promoPkg))
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        h.engine.onStart = { p -> if (p.kind == PlanKind.PUT_BACK) emit(p.tvId, RunState.Paused(p, 0, PauseReason.CONNECTION_LOST, AdbError.Transport.Closed)) else finish(p, RunStatus.COMPLETED) }
        val d = h.manageDeps()
        val m = SwitchedOffMachine(d, backgroundScope, tv.id)
        settle()
        m.effects.test {
            m.dispatch(SwitchedOffIntent.PutBack(adPkg)); settle()
            assertTrue(drain().none { it is ManageEffect.Snackbar }, "no generic failed snackbar")
            val card = assertNotNull(d.openWrites.current.value)
            assertEquals(PlanKind.PUT_BACK, card.kind)
            assertEquals(PauseReason.CONNECTION_LOST, card.reason)
            assertEquals(tv.nickname, card.tvName)
            val starts = h.engine.calls.count { it is FakeEngine.Call.Start }
            d.openWrites.dismiss()
            m.dispatch(SwitchedOffIntent.PutBack(promoPkg)); settle()
            assertTrue(drain().none { it is ManageEffect.Snackbar })
            assertEquals(starts, h.engine.calls.count { it is FakeEngine.Call.Start }, "no new run while one is open")
            assertNotNull(d.openWrites.current.value, "the card is back for the next write")
        }
        val paused = h.engine.runState(tv.id).value as RunState.Paused
        var result: WriteResult? = null
        backgroundScope.launch { result = TvWriter(d).resolveOpen(tv.id, OpenWriteAction.CARRY_ON) }
        settle()
        val cont = h.engine.calls.filterIsInstance<FakeEngine.Call.ContinueRun>().single()
        assertNotNull(cont.pass)
        assertNull(cont.refused)
        assertEquals(1, h.credential.prompts.size)   // one prompt for the TV (D17)
        assertTrue(assertNotNull(d.openWrites.current.value).busy)
        h.engine.emit(tv.id, RunState.Running(paused.plan, 0, emptyList(), 50, null)); settle()
        h.engine.finish(paused.plan, RunStatus.COMPLETED); settle()
        assertIs<WriteResult.Done>(result)
        assertNull(d.openWrites.current.value)
        assertTrue(h.planner.requests.any { it is PlanRequest.WriteRestorePoint })   // D44 once the run is over
    }

    // O2: "Undo what we did" undoes the open run; "Stop here" ends it; an action the engine does
    // not take (the session went away again) leaves the card with the reconnect line.
    @Test fun theOpenRunCardUndoesStopsAndSaysWhenTheTvDidNotAnswer() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        h.engine.onStart = { p -> if (p.kind == PlanKind.PUT_BACK) emit(p.tvId, RunState.Paused(p, 0, PauseReason.STEP_FAILED, null)) else finish(p, RunStatus.COMPLETED) }
        val d = h.manageDeps()
        assertIs<WriteResult.Paused>(TvWriter(d).write(tv.id, PlanRequest.PutBack(adPkg)))
        val paused = h.engine.runState(tv.id).value as RunState.Paused
        var result: WriteResult? = null
        backgroundScope.launch { result = TvWriter(d).resolveOpen(tv.id, OpenWriteAction.UNDO) }
        settle(TvWriter.MOVE_WAIT_MS + 100)
        assertTrue(h.engine.calls.any { it is FakeEngine.Call.UndoRun })
        assertIs<WriteResult.Paused>(result)
        assertTrue(assertNotNull(d.openWrites.current.value).notTaken)
        assertEquals(paused, h.engine.runState(tv.id).value)
        result = null
        backgroundScope.launch { result = TvWriter(d).resolveOpen(tv.id, OpenWriteAction.STOP_HERE) }
        settle()
        assertTrue(h.engine.calls.any { it is FakeEngine.Call.Abandon })
        assertEquals(RunStatus.ABANDONED, assertIs<WriteResult.Done>(result).finished.status)
        assertNull(d.openWrites.current.value)
    }

    // O2 after process death: the engine has not loaded the open run, so start says RUN_OPEN; the
    // writer resumes it (safety only) and shows its card instead of the failed snackbar.
    @Test fun aRunOpenRefusalLoadsTheRunThroughResumeAndShowsItsCard() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        h.ranDisable(tv, listOf(adPkg))
        h.respond(PlanKind.PUT_BACK, listOf(Op.Enable(adPkg)))
        val open = h.plan(listOf(Op.Disable(promoPkg)), kind = PlanKind.LEFTOVERS, id = "01FAKEOPENRUN000000000001")
        h.engine.emit(tv.id, RunState.Running(open, 0, emptyList(), 0, null))   // the engine says RUN_OPEN
        val d = h.manageDeps()
        backgroundScope.launch { TvWriter(d).write(tv.id, PlanRequest.PutBack(adPkg)) }
        settle()
        assertTrue(h.engine.calls.any { it is FakeEngine.Call.Resume })
        h.engine.emit(tv.id, RunState.Paused(open, 0, PauseReason.IN_DOUBT, null))
        assertNotNull(TvWriter(d).openRun(tv, h.session))
        assertEquals(PlanKind.LEFTOVERS, assertNotNull(d.openWrites.current.value).kind)
    }

    // W3 R-12: the typed name is trimmed before it is kept.
    // The dock sheet with a row under the dock: the config.json Manage pushes carries the six apps
    // in order (the dock, then Row 2) and rows_below_dock 1, nothing else of ours; Manage reads the
    // choice back the way the TV shows it, so an app switched off since then is skipped.
    @Test fun dockRowsGoToTheTvAsOneListAndComeBackAsTheTvShowsThem() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv().copy(launcher = LauncherState(1, Samples.zeroHash, Samples.zeroHash, Samples.zeroHash)).also { h.tvs.upsert(it) }
        val six = List(6) { PackageName("com.example.app$it") }
        fun state(on: Boolean) = PackageState(if (on) EnabledState.ENABLED else EnabledState.DISABLED_USER, false, 0, null, false, false, null, false)
        h.snapshots.save(Samples.snapshot(packages = Samples.miTvPackages() + six.associateWith { state(true) }, takenAtMs = Samples.NOW_MS + 1))
        val m = HomeScreenMachine(h.manageDeps(encoder = ConfigEncoder.Codec), backgroundScope, tv.id)
        settle()
        assertEquals(4, m.state.value.columns)
        m.dispatch(HomeScreenIntent.SetDock(six + six.first())); settle()
        val apply = h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().single()
        assertEquals(six, apply.doc.dockApps)
        assertEquals(1, apply.doc.rowsBelowDock)
        // The blob the plan pushes is exactly these bytes, and the launcher reads them back the same.
        val bytes = LauncherConfigCodec.encode(apply.doc)
        assertEquals(sha256Of(bytes), apply.config.sha256)
        val back = assertIs<DecodeResult.Ok>(LauncherConfigCodec.decode(bytes)).doc
        // RFC-CARDS-1: no kept choice and no overlay on the TV: Manage keeps the launcher's default, on.
        assertEquals(LauncherConfigDoc(dockApps = six, rowsBelowDock = 1, moduleCards = true), back)
        assertEquals(six, m.state.value.dock.map { it.pkg })
        // Later the second app is switched off on the TV: the rest move up a slot, as on the TV.
        h.snapshots.save(Samples.snapshot(packages = Samples.miTvPackages() + six.associateWith { state(it != six[1]) }, takenAtMs = Samples.NOW_MS + 2))
        val again = HomeScreenMachine(h.manageDeps(encoder = ConfigEncoder.Codec), backgroundScope, tv.id)
        settle()
        assertEquals(six - six[1], again.state.value.dock.map { it.pkg })
    }


    // RFC-PARENTAL-1: saving parental control on the phone pushes the four parental keys with
    // the saved dock and look, keeps the choice per TV, and a later theme push carries the same
    // set (so the TV, which imports a set once, keeps any edits made on the TV itself).
    @Test fun parentalChoicePushesWithTheLookAndIsKept() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv().copy(launcher = LauncherState(1, Samples.zeroHash, Samples.zeroHash, Samples.zeroHash)).also { h.tvs.upsert(it) }
        val dock = listOf(PackageName("com.netflix.ninja"), PackageName("com.google.android.youtube.tv"))
        HomePrefs(h.documents).save(tv.id, HomeChoice(dock, "aurora", cards = false))
        val m = HomeScreenMachine(h.manageDeps(encoder = ConfigEncoder.Codec), backgroundScope, tv.id)
        settle()
        assertEquals(ParentalChoice(), m.state.value.parental, "off until the phone sets it")
        val choice = ParentalChoice(
            enabled = true,
            lockedApps = listOf(PackageName("com.google.android.youtube.tv")),
            schedule = listOf(ParentalWindow(setOf(1, 2, 3, 4, 5), 16 * 60, 18 * 60 + 30)),
        )
        m.dispatch(HomeScreenIntent.SetParental(choice)); settle()
        val doc = h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc
        assertEquals(dock, doc.dockApps)
        assertEquals(true, doc.parentalEnabled)
        assertEquals(choice.lockedApps, doc.parentalLockedApps)
        assertEquals(listOf("12345:16:00-18:30"), doc.parentalSchedule)
        assertEquals(false, doc.parentalLockLauncher)
        assertEquals(choice, HomePrefs(h.documents).load(tv.id)?.parental)
        assertEquals(choice, m.state.value.parental)
        // A later look carries the same parental set and keeps the choice.
        m.dispatch(HomeScreenIntent.SetTheme("aurora")); settle()
        val again = h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc
        assertEquals(true, again.parentalEnabled)
        assertEquals(listOf("12345:16:00-18:30"), again.parentalSchedule)
        assertEquals(choice, HomePrefs(h.documents).load(tv.id)?.parental)
        // Turning it off pushes parental_enabled false, so the TV switches it off too.
        m.dispatch(HomeScreenIntent.SetParental(choice.copy(enabled = false))); settle()
        assertEquals(false, h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc.parentalEnabled)
    }

    // RF-LAUNCHER-250 F4: a new look, and "Restore mine", push the dock as it was saved, even with an
    // app of it switched off on the TV since (the sheet shows it without), so dock_apps stays the same
    // and the TV's own dock edit keeps applying (upstream #340). Up to 18 apps under Six columns.
    @Test fun aNewLookPushesTheSavedDockUnchanged() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv().copy(launcher = LauncherState(1, Samples.zeroHash, Samples.zeroHash, Samples.zeroHash))
        h.tvs.upsert(tv)
        val apps = List(18) { PackageName("com.example.app$it") }
        fun state(on: Boolean) = PackageState(if (on) EnabledState.ENABLED else EnabledState.DISABLED_USER, false, 0, null, false, false, null, false)
        h.snapshots.save(Samples.snapshot(packages = Samples.miTvPackages() + apps.associateWith { state(it != apps[1]) }, takenAtMs = Samples.NOW_MS + 1))
        val sixColumns = Theme("six-columns", "Six columns", "Six smaller tiles", LauncherConfigDoc(columns = 6), null)
        val themes = FakeThemeSource(listOf(Theme("aurora", "Aurora", "Navy", LauncherConfigDoc(), null), sixColumns))
        val deps = h.manageDeps(encoder = ConfigEncoder.Codec, themes = themes)
        HomePrefs(h.documents).save(tv.id, HomeChoice(apps, "six-columns", cards = false))
        val m = HomeScreenMachine(deps, backgroundScope, tv.id)
        settle()
        assertEquals(apps - apps[1], m.state.value.dock.map { it.pkg }, "the sheet shows the dock as the TV does")
        m.dispatch(HomeScreenIntent.SetTheme("six-columns")); settle()
        assertEquals(apps, h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc.dockApps)
        m.dispatch(HomeScreenIntent.RestoreMine); settle()
        assertEquals(apps, h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc.dockApps)
        // A four-tile look holds 12: the saved dock is cut to its first 12 there, the stated limit.
        m.dispatch(HomeScreenIntent.SetTheme("aurora")); settle()
        assertEquals(apps.take(12), h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc.dockApps)
        assertEquals(apps.take(12), HomePrefs(h.documents).load(tv.id)?.dock)
    }

    // RFC-CARDS-1: a TV set up with the new home screen and module cards off, Retro in the index.
    private suspend fun Harness.cardsOffTv(dock: List<PackageName>): Pair<Tv, Module> {
        val apk = "retro apk bytes".encodeToByteArray()
        val signer = sha256Of("signer".encodeToByteArray())
        val ref = ArtifactRef("https://github.com/x/retro.apk", apk.size.toLong(), sha256Of(apk), signer)
        val version = ModuleVersion(1, "0.1.0", "2026-10-03", ref, emptyList(), "", 21, emptyList(), emptyList())
        val retro = Module("retro", "Retro", "NES games on the TV", "A card", PackageName("io.github.example.retro"), "card", Tier.COMMUNITY,
            "example", "https://github.com/example/retro", "MIT", null, null, listOf(version))
        registry.onRefresh = { IndexState.Ready(VerifiedIndex(1, Long.MAX_VALUE, listOf(retro), emptyList()), stale = false, fetchedAtMs = 0) }
        inspector = FakeApkInspector(mapOf(sha256Of(apk) to ApkInfo(retro.pkg, 1, "0.1.0", signer, sha256Of(apk), apk.size.toLong(), "test")))
        retroFetcher = FakeArtifactFetcher(blobs, mapOf(ref.url to apk))
        val tv = knownTv().copy(launcher = LauncherState(1, Samples.zeroHash, Samples.zeroHash, Samples.zeroHash))
        tvs.upsert(tv)
        HomePrefs(documents).save(tv.id, HomeChoice(dock, "aurora", cards = false))
        return tv to retro
    }
    private var retroFetcher: tv.cleanyour.core.registry.ArtifactFetcher? = null
    private fun Harness.cardsDeps() = manageDeps(retroFetcher ?: fetcher, encoder = ConfigEncoder.Codec)
    private fun Harness.pushedDoc(config: tv.cleanyour.core.model.BlobRef?): LauncherConfigDoc =
        assertIs<DecodeResult.Ok>(LauncherConfigCodec.decode(blobs.bytes(assertNotNull(config)))).doc

    // Adding a card is the person asking for cards: the AddModule plan itself carries the look with
    // module_cards on (the dock and theme kept for the TV), the choice is kept, and a later theme
    // change keeps it on.
    @Test fun addingACardTurnsModuleCardsOnInTheSamePlanAndALaterLookKeepsThem() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val dock = listOf(PackageName("com.netflix.ninja"), PackageName("com.google.android.youtube.tv"))
        val (tv, _) = h.cardsOffTv(dock)
        h.respond(PlanKind.ADD_MODULE, listOf(Op.Disable(adPkg)))
        val m = ModulesMachine(h.cardsDeps(), backgroundScope, tv.id, pollMs = 1_000)
        settle()
        assertTrue(m.state.value.cardsOff)
        m.dispatch(ModulesIntent.Add("retro")); settle()
        assertIs<InstallStep.Asking>(m.state.value.install)
        val add = h.planner.requests.filterIsInstance<PlanRequest.AddModule>().single()
        val doc = h.pushedDoc(add.config)
        assertEquals(true, doc.moduleCards)
        assertEquals(dock, doc.dockApps)
        assertEquals(h.themes.bundled().single { it.id == "aurora" }.wallpaper, add.wallpaper)
        assertEquals(HomeChoice(dock, "aurora", cards = true), HomePrefs(h.documents).load(tv.id))
        assertEquals(add.config?.sha256, h.tvs.tvs.value.single().launcher?.ourOverlayDigest)
        assertFalse(m.state.value.cardsOff)
        // A new look later keeps the cards on.
        val home = HomeScreenMachine(h.cardsDeps(), backgroundScope, tv.id)
        settle()
        home.dispatch(HomeScreenIntent.SetTheme("aurora")); settle()
        assertEquals(true, h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().last().doc.moduleCards)
        assertEquals(true, HomePrefs(h.documents).load(tv.id)?.cards)
        // With the cards already on, the next add sends no look.
        m.dispatch(ModulesIntent.DismissInstall); settle()
        m.dispatch(ModulesIntent.Add("retro")); settle()
        assertNull(h.planner.requests.filterIsInstance<PlanRequest.AddModule>().last().config)
    }

    // A card module already on the TV while the cards are off: "Show its card" sends the look with
    // module_cards on as an ApplyTheme plan, then mirrors the TV's question.
    @Test fun showItsCardTurnsModuleCardsOnAndMirrorsTheQuestion() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val (tv, retro) = h.cardsOffTv(emptyList())
        val m = ModulesMachine(h.cardsDeps(), backgroundScope, tv.id, pollMs = 1_000)
        settle()
        m.dispatch(ModulesIntent.ShowCard(retro.id)); settle()
        val apply = h.planner.requests.filterIsInstance<PlanRequest.ApplyTheme>().single()
        assertEquals(true, apply.doc.moduleCards)
        assertEquals(true, h.pushedDoc(apply.config).moduleCards)
        assertEquals(retro.pkg.value, assertIs<InstallStep.Asking>(m.state.value.install).pkg)
        assertEquals(true, HomePrefs(h.documents).load(tv.id)?.cards)
        assertFalse(m.state.value.cardsOff)
        assertNull(m.state.value.showing)
    }

    // Existing TVs: a kept choice wins; without one, the TV's overlay decides when it says
    // module_cards outright, whoever wrote it; otherwise the caller's default (Setup off, Manage on).
    @Test fun aTvWithoutAKeptChoiceKeepsWhatItsOverlaySays() {
        val dock = listOf(PackageName("com.netflix.ninja"))
        val noKey = LauncherConfigCodec.encode(LauncherConfigDoc(dockApps = dock))      // an older build's push, the owner's TV
        val otherOff = LauncherConfigCodec.encode(LauncherConfigDoc(dockApps = dock, moduleCards = false))
        val otherOn = LauncherConfigCodec.encode(LauncherConfigDoc(dockApps = dock, moduleCards = true))
        val garbage = "not json".encodeToByteArray()
        for ((name, default) in listOf("setup" to Cards.SETUP_DEFAULT, "manage" to Cards.MANAGE_DEFAULT)) {
            // A TV set up before RFC-DOCK-1, or never given a look: no overlay, the caller's default.
            assertEquals(default, Cards.of(null, null, default), "$name, no overlay")
            // Another phone's overlay with an explicit value, whatever the digest this phone remembers.
            assertFalse(Cards.of(null, otherOff, default), "$name, another phone's overlay with false")
            assertTrue(Cards.of(null, otherOn, default), "$name, another phone's overlay with true")
            // The owner's TV: the overlay Setup pushed before this change has no key, so the default.
            assertEquals(default, Cards.of(null, noKey, default), "$name, an overlay without the key")
            assertEquals(default, Cards.of(null, garbage, default), "$name, an unreadable overlay")
            // A kept choice wins over the overlay.
            assertFalse(Cards.of(false, otherOn, default), "$name, kept off")
            assertTrue(Cards.of(true, otherOff, default), "$name, kept on")
        }
        assertFalse(Cards.SETUP_DEFAULT, "a re-run Setup on the owner's TV stays off")
        assertTrue(Cards.MANAGE_DEFAULT, "a Manage look change never takes away a card the launcher shows")
    }

    @Test fun renameTrimsTheTypedName() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        val m = TvSettingsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        m.dispatch(TvSettingsIntent.Rename("  Lounge TV  ", "  Lounge ")); settle()
        assertEquals("Lounge TV", h.tvs.tvs.value.single().nickname)
        assertEquals("Lounge", h.tvs.tvs.value.single().room)
    }

    // D4 (RFC-LAUNCHER-1): "Update the home screen" is offered while the TV has an older build of
    // ours, previews the plan from a fresh look at the TV, runs it, and pushes no look again: the
    // dock and look stay on the TV through an in-place update.
    @Test fun updateTheHomeScreenOffersPreviewsAndRunsInPlace() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv().copy(launcher = LauncherState(2, Samples.zeroHash, null, null))
        h.tvs.upsert(tv)
        val pin = Samples.launcherArtifact().copy(versionCode = 5, versionName = "2.4")
        fun launcher(vc: Long, signer: Sha256?) = PackageState(EnabledState.ENABLED, false, vc, signer, false, false, null, true)
        fun snapWith(vc: Long, signer: Sha256?, at: Long = Samples.NOW_MS + 1) =
            Samples.snapshot(packages = Samples.miTvPackages() + (pin.pkg to launcher(vc, signer)), takenAtMs = at)
        h.snapshots.save(snapWith(2, Samples.zeroHash))
        h.prober.snapshotFor = { snapWith(2, Samples.zeroHash, Samples.NOW_MS + 5) }
        val updatePlan = h.plan(listOf(Op.InstallStream(pin.blob, pin.sha256, pin.pkg, 5, pin.signer)), kind = PlanKind.UPDATE_LAUNCHER, id = "01FAKEUPDA0000000000000001")
        val previous = h.planner.respond
        h.planner.respond = { r, s -> if (r is PlanRequest.UpdateLauncher) PlanResult.Ok(updatePlan) else previous(r, s) }
        val deps = h.manageDeps(launcherPin = FakeLauncherPin(pin))
        val m = HomeScreenMachine(deps, backgroundScope, tv.id)
        settle()
        assertEquals("2.4", m.state.value.updateTo)
        assertFalse(m.state.value.tvSideSettings, "launcher 2.0 has no Launcher settings on the TV (RF-LAUNCHER-240 F16)")
        m.dispatch(HomeScreenIntent.PreviewUpdate); settle()
        assertEquals(updatePlan, m.state.value.updatePreview)
        assertTrue(h.prober.calls.any { it == "snapshot ${SnapshotReason.MANUAL}" }, "the preview reads the TV afresh")
        m.effects.test {
            m.dispatch(HomeScreenIntent.UpdateHomeScreen)
            settle()
            val snack = assertIs<ManageEffect.Snackbar>(drain().single())
            assertEquals(SnackKind.HOME_UPDATED, snack.kind)
            assertEquals("2.4", snack.name)
        }
        assertEquals(pin, h.planner.requests.filterIsInstance<PlanRequest.UpdateLauncher>().last().launcher)
        assertTrue(h.planner.requests.none { it is PlanRequest.ApplyTheme }, "the look is not pushed again")
        assertNull(m.state.value.updatePreview)
        assertNull(m.state.value.updateTo)
        assertEquals(5L, h.tvs.tvs.value.single { it.id == tv.id }.launcher?.versionCode)

        // Not offered: the pin itself, another key, or a key nobody knows.
        for (snap in listOf(snapWith(5, Samples.zeroHash, Samples.NOW_MS + 10), snapWith(2, Sha256("e".repeat(64)), Samples.NOW_MS + 11))) {
            h.snapshots.save(snap)
            val state = HomeScreenMachine(deps, backgroundScope, tv.id).also { settle() }.state.value
            assertNull(state.updateTo)
            assertEquals(snap.packages.getValue(pin.pkg).versionCode >= 5, state.tvSideSettings)
        }
        h.tvs.upsert(tv.copy(launcher = null))
        h.snapshots.save(snapWith(2, null, Samples.NOW_MS + 20))
        assertNull(HomeScreenMachine(deps, backgroundScope, tv.id).also { settle() }.state.value.updateTo)
        // An older snapshot without the signer, but Setup recorded our key for this TV: offered.
        h.tvs.upsert(tv)
        assertEquals("2.4", HomeScreenMachine(deps, backgroundScope, tv.id).also { settle() }.state.value.updateTo)
    }

    // 0.3.3 D2 (issue #3, Hisense 32A4200G): Setup blocked the home switch, so the new home screen was
    // never installed. 0.3.2 still offered Dock and Look; DefaultPlanner.applyTheme refuses ApplyTheme
    // without the launcher ("the new home screen is not installed"), TvWriter turned that into
    // WriteResult.Refused and HomeScreenMachine.apply into SnackKind.FAILED, which the app shows as
    // "We stopped". Now the screen says why, from the stored decision, and sends nothing.
    @Test fun withoutTheNewHomeScreenTheScreenSaysWhyAndSendsNothing() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv().copy(profileId = null).also { h.tvs.upsert(it) }   // the miTv snapshot has no com.gathin.tvhome
        HomeDecisions(h.documents).save(tv.id, HomeDecision(false, "WIZARD_STAYS_ON"))
        val previous = h.planner.respond
        h.planner.respond = { r, snap -> if (r is PlanRequest.ApplyTheme) PlanResult.Refused(listOf("the new home screen is not installed")) else previous(r, snap) }
        val m = HomeScreenMachine(h.manageDeps(encoder = ConfigEncoder.Codec), backgroundScope, tv.id)
        settle()
        val n = assertNotNull(m.state.value.notOnTv)
        assertEquals(HomeBlock.WIZARD_STAYS_ON, n.reason)
        assertTrue(n.unlisted && n.helpAddTv)
        assertFalse(n.setupAgain)
        m.effects.test {
            m.dispatch(HomeScreenIntent.SetTheme("aurora")); settle()
            m.dispatch(HomeScreenIntent.SetDock(listOf(PackageName("com.netflix.ninja")))); settle()
            m.dispatch(HomeScreenIntent.RestoreMine); settle()
            assertTrue(drain().isEmpty(), "no We stopped, no write")
        }
        m.effects.test {
            m.dispatch(HomeScreenIntent.RunSetupAgain); settle()
            assertTrue(drain().isEmpty(), "Setup again is not the next step here")
        }
        m.effects.test {
            m.dispatch(HomeScreenIntent.HelpAddTv); settle()
            assertEquals(listOf<ManageEffect>(ManageEffect.Navigate("report/tv/${tv.id.value}")), drain())
        }
        assertTrue(h.planner.requests.none { it is PlanRequest.ApplyTheme })
        // Manage's Home screen row says the TV keeps its own.
        val manage = ManageMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertTrue(assertNotNull(manage.state.value.current).ownHome)
    }

    // 0.3.3 D2: the reason and the next step for each stored decision. WIZARD_WIFI can change by
    // forgetting and adding the network again only on a TV an exact profile knows; on an unlisted TV
    // the wizard has to stay on anyway (HomeSwitchRisk), so the next step is a list.
    @Test fun theReasonAndTheNextStepFollowTheStoredDecision() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val listed = h.knownTv()   // exact profile xiaomi-mitv-axso0
        suspend fun notOnTv(decision: HomeDecision?, profileId: String? = listed.profileId): NotOnTv? {
            h.tvs.upsert(listed.copy(profileId = profileId))
            if (decision != null) HomeDecisions(h.documents).save(listed.id, decision) else h.documents.delete("tvs/${listed.id.value}/decision.txt")
            return HomeScreenMachine(h.manageDeps(), backgroundScope, listed.id).also { settle() }.state.value.notOnTv
        }
        assertEquals(NotOnTv(HomeBlock.WIZARD_WIFI, "Xiaomi", setupAgain = true), notOnTv(HomeDecision(false, "WIZARD_WIFI")))
        assertEquals(NotOnTv(HomeBlock.WIZARD_WIFI, "Xiaomi", unlisted = true, helpAddTv = true), notOnTv(HomeDecision(false, "WIZARD_WIFI"), profileId = null))
        assertEquals(NotOnTv(HomeBlock.WIZARD_WIFI_UNKNOWN, "Xiaomi", setupAgain = true), notOnTv(HomeDecision(false, "WIZARD_WIFI_UNKNOWN")))
        assertEquals(NotOnTv(HomeBlock.UNKNOWN_HOME, "Xiaomi", unlisted = true, helpAddTv = true), notOnTv(HomeDecision(false, "UNKNOWN_HOME"), profileId = null))
        assertEquals(NotOnTv(HomeBlock.UNKNOWN_HOME, "Xiaomi"), notOnTv(HomeDecision(false, "UNKNOWN_HOME")))
        assertEquals(NotOnTv(HomeBlock.TV_REFUSES, "Xiaomi"), notOnTv(HomeDecision(false, "TV_REFUSES")))
        assertEquals(NotOnTv(HomeBlock.OLD_ANDROID, "Xiaomi"), notOnTv(HomeDecision(false, "OLD_ANDROID")))
        // Issue #8: the home screen was already changed; making the TV's own Home again is the person's
        // choice, and on a TV with an exact list Setup then offers the switch.
        assertEquals(NotOnTv(HomeBlock.HOME_CHANGED, "Xiaomi", setupAgain = true), notOnTv(HomeDecision(false, "HOME_CHANGED")))
        assertEquals(NotOnTv(HomeBlock.HOME_CHANGED, "Xiaomi", unlisted = true), notOnTv(HomeDecision(false, "HOME_CHANGED"), profileId = null))
        // Planned, but the launcher is gone since (removed): Setup again adds it. No decision (a TV set
        // up before 0.3.2): the same.
        assertEquals(NotOnTv(null, "Xiaomi", setupAgain = true), notOnTv(HomeDecision(true)))
        assertEquals(NotOnTv(null, "Xiaomi", setupAgain = true), notOnTv(null))
        val m = HomeScreenMachine(h.manageDeps(), backgroundScope, listed.id).also { settle() }
        m.effects.test {
            m.dispatch(HomeScreenIntent.RunSetupAgain); settle()
            assertEquals(listOf<ManageEffect>(ManageEffect.Navigate("setup/${listed.id.value}")), drain())
        }
        // Fire TV is named for Fire OS, not the panel's brand (issue #2).
        h.snapshots.save(Samples.snapshot(facts = Samples.miTvFacts().copy(brand = "Insignia", manufacturer = "Amazon"), takenAtMs = Samples.NOW_MS + 1))
        assertEquals(NotOnTv(HomeBlock.TV_REFUSES, "Insignia", fireTv = true), notOnTv(HomeDecision(false, "TV_REFUSES")))
        // The new home screen on the TV: Setup recorded it, or the newest snapshot lists it (installed,
        // perhaps not the home screen now): the dock and the look are there as before.
        h.tvs.upsert(listed.copy(launcher = LauncherState(1, Samples.zeroHash, Samples.zeroHash, Samples.zeroHash)))
        assertNull(HomeScreenMachine(h.manageDeps(), backgroundScope, listed.id).also { settle() }.state.value.notOnTv)
        h.tvs.upsert(listed)
        val ours = PackageState(EnabledState.ENABLED, false, 1, null, false, false, null, true)
        h.snapshots.save(Samples.snapshot(packages = Samples.miTvPackages() + (Launcher.pkg to ours), takenAtMs = Samples.NOW_MS + 2))
        assertNull(HomeScreenMachine(h.manageDeps(), backgroundScope, listed.id).also { settle() }.state.value.notOnTv)
        assertFalse(assertNotNull(ManageMachine(h.manageDeps(), backgroundScope, listed.id).also { settle() }.state.value.current).ownHome)
    }

    @Test fun tvToolsMachineRemoteTextScreenshotAndApkSideloader() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        val manage = ManageMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        manage.effects.test {
            manage.dispatch(ManageIntent.Open(ManageSection.TV_TOOLS))
            settle()
            assertEquals(ManageEffect.Navigate("tools/${tv.id.value}"), drain().single())
        }

        // System-installed Arabic streaming apps are always included in DockCandidates
        val shahid = PackageName("net.mbc.shahid.tv")
        val tod = PackageName("tv.tod.android")
        val sysState = PackageState(EnabledState.ENABLED, system = true, versionCode = 1, signer = null, persistent = false, tvInput = false, label = null, installedByUs = false)
        val snapWithArabic = Samples.snapshot(packages = Samples.miTvPackages() + mapOf(shahid to sysState, tod to sysState))
        val candidates = DockCandidates.of(snapWithArabic, launchable = null, profile = null, facts = h.facts)
        assertTrue(shahid in candidates && tod in candidates)

        // TvToolsMachine: remote keyevents, open settings, send text, screenshot, and APK sideload
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        h.prober.screenshotPng = png
        h.session.recording.on("'input' 'keyevent' '23'", "")
        h.session.recording.on("'am' 'start' '-a' 'android.settings.SETTINGS'", "")
        h.session.recording.on("'input' 'text' 'Shahid%sVIP'", "")
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertEquals(tv.nickname, tools.state.value.tvName)

        tools.dispatch(TvToolsIntent.PressKey(TvKeyEvent.DPAD_CENTER))
        settle()
        assertEquals(RemoteStatus.Sent, tools.state.value.remoteStatus)
        assertTrue("'input' 'keyevent' '23'" in h.session.execLines)

        tools.dispatch(TvToolsIntent.OpenTvSettings)
        settle()
        assertTrue("'am' 'start' '-a' 'android.settings.SETTINGS'" in h.session.execLines)

        tools.dispatch(TvToolsIntent.UpdateText("Shahid VIP"))
        tools.dispatch(TvToolsIntent.SendText)
        settle()
        assertEquals("", tools.state.value.textInput)
        assertEquals(RemoteStatus.Sent, tools.state.value.remoteStatus)
        assertTrue("'input' 'text' 'Shahid%sVIP'" in h.session.execLines)

        tools.effects.test {
            tools.dispatch(TvToolsIntent.TakeScreenshot)
            settle()
            val effs = drain()
            assertTrue(effs.any { it is ManageEffect.SharePng && (it as ManageEffect.SharePng).png.contentEquals(png) })
        }
        assertIs<ScreenshotStatus.Captured>(tools.state.value.screenshotStatus)

        tools.effects.test {
            tools.dispatch(TvToolsIntent.PickApk)
            settle()
            assertEquals(listOf<ManageEffect>(ManageEffect.PickApk), drain())
        }
        val apkBytes = "fake apk payload".encodeToByteArray()
        val apkSha = sha256Of(apkBytes)
        val blob = h.blobs.put(apkSha, apkBytes.inputStream(), apkBytes.size.toLong())
        tools.dispatch(TvToolsIntent.ApkPicked("shahid-tv.apk", blob.size, blob))
        settle()
        assertEquals(SideloadStatus.Ready("shahid-tv.apk", blob.size, blob), tools.state.value.sideloadStatus)

        tools.dispatch(TvToolsIntent.InstallApk)
        settle()
        assertEquals(SideloadStatus.Installed("shahid-tv.apk"), tools.state.value.sideloadStatus)
        assertTrue(h.session.calls.any { it is FakeTvSession.Call.InstallStream })
    }

    @Test fun installHomeScreenFromNotOnTvInstallsAndActivatesTheLauncher() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv().copy(nickname = "AndroidTV", profileId = null).also { h.tvs.upsert(it) }
        val shahid = PackageName("net.mbc.shahid.tv")
        val tod = PackageName("tv.tod.android")
        val sysState = PackageState(EnabledState.ENABLED, system = false, versionCode = 1, signer = null, persistent = false, tvInput = false, label = "Shahid", installedByUs = false)
        h.snapshots.save(Samples.snapshot(packages = Samples.miTvPackages() + mapOf(shahid to sysState, tod to sysState.copy(label = "TOD")), takenAtMs = Samples.NOW_MS + 1))
        HomeDecisions(h.documents).save(tv.id, HomeDecision(false, "HOME_CHANGED"))
        val pin = Samples.launcherArtifact()
        val installPlan = h.plan(
            listOf(Op.InstallStream(pin.blob, pin.sha256, pin.pkg, pin.versionCode, pin.signer), Op.SetHome(Launcher.home), Op.PressHome),
            kind = PlanKind.UPDATE_LAUNCHER,
            id = "01FAKEINST0000000000000001",
        )
        val previous = h.planner.respond
        h.planner.respond = { r, snap -> if (r is PlanRequest.UpdateLauncher && r.installFresh) PlanResult.Ok(installPlan) else previous(r, snap) }
        val m = HomeScreenMachine(h.manageDeps(encoder = ConfigEncoder.Codec), backgroundScope, tv.id)
        settle()
        val notOnTv = assertNotNull(m.state.value.notOnTv)
        assertEquals(HomeBlock.HOME_CHANGED, notOnTv.reason)
        assertTrue(notOnTv.unlisted)
        assertTrue(notOnTv.canInstall)
        m.effects.test {
            m.dispatch(HomeScreenIntent.InstallHomeScreen)
            settle()
            val snack = assertIs<ManageEffect.Snackbar>(drain().single())
            assertEquals(SnackKind.HOME_SAVED, snack.kind)
        }
        val req = h.planner.requests.filterIsInstance<PlanRequest.UpdateLauncher>().single()
        assertTrue(req.installFresh)
        assertNotNull(req.config)
        assertNull(m.state.value.notOnTv, "after installation, notOnTv is null and Dock/Look are active")
        assertTrue(m.state.value.homeScreenOurs)
        assertNotNull(h.tvs.tvs.value.single { it.id == tv.id }.launcher)
    }

    @Test fun installAllSkipsWhatIsThereAndSaysWhenAnApkIsMissing() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()
        for ((_, pkg) in MI5G_TV_APPS) h.session.recording.on("'pm' 'path' '$pkg'", "package:/data/app/$pkg/base.apk\n")
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        tools.dispatch(TvToolsIntent.InstallAllMi5gApps)
        settle()
        assertEquals(PowerToolStatus.Done("@install_all"), tools.state.value.powerToolStatus)
        assertTrue(h.session.execLines.none { "'install'" in it })

        val h2 = Harness()
        val tv2 = h2.knownTv()
        val t2 = TvToolsMachine(h2.manageDeps(), backgroundScope, tv2.id)
        settle()
        t2.dispatch(TvToolsIntent.InstallAllMi5gApps)
        settle()
        val st = t2.state.value.powerToolStatus
        assertTrue(st is PowerToolStatus.Failed && st.label == "@install_all", "$st")
    }

    @Test fun speedBoostQuickCastAndTvAppManagerWorkEndToEnd() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val tv = h.knownTv()

        // 1. SpeedBoost, RAM/Storage stats & Animation Scale 0.5x
        h.session.recording.on(
            "cat /proc/meminfo",
            "MemTotal:        2097152 kB\nMemFree:          300000 kB\nMemAvailable:     838860 kB\n",
        )
        h.session.recording.on(
            "df -k /data",
            "Filesystem     1K-blocks    Used Available Use% Mounted on\n/dev/block/dm-0  8388608 4194304   4194304  50% /data\n",
        )
        h.session.recording.on("settings get global window_animation_scale", "1.0\n")
        h.session.recording.on("pm trim-caches 999999999G", "")
        h.session.recording.on("pm list packages -3", "package:org.xbmc.kodi\npackage:com.gathin.tvhome\n")
        h.session.recording.on("am force-stop org.xbmc.kodi", "")
        h.session.recording.on("am force-stop in.startv.hotstar", "")
        h.session.recording.on("settings put global window_animation_scale 0.5", "")
        h.session.recording.on("settings put global transition_animation_scale 0.5", "")
        h.session.recording.on("settings put global animator_duration_scale 0.5", "")

        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        val perf = assertNotNull(tools.state.value.performanceStats)
        assertEquals("1.2", perf.ramUsedGb)
        assertEquals("2.0", perf.ramTotalGb)
        assertEquals("4.0", perf.storageFreeGb)
        assertEquals("8.0", perf.storageTotalGb)
        assertEquals(TvAnimationScale.DEFAULT_1X, tools.state.value.animationScale)

        tools.dispatch(TvToolsIntent.SetAnimationScale(TvAnimationScale.FAST_0_5X))
        settle()
        assertEquals(TvAnimationScale.FAST_0_5X, tools.state.value.animationScale)
        assertEquals(AnimationScaleStatus.Applied(TvAnimationScale.FAST_0_5X), tools.state.value.animationScaleStatus)

        tools.dispatch(TvToolsIntent.RunSpeedBoost)
        settle()
        val boosted = assertIs<SpeedBoostStatus.Boosted>(tools.state.value.speedBoostStatus)
        assertEquals(2, boosted.stoppedApps)
        assertTrue(h.session.execLines.none { "com.gathin.tvhome" in it && "force-stop" in it })

        // 2. QuickCast (URL & Media to TV)
        tools.dispatch(TvToolsIntent.UpdateCastUrl("not-a-url"))
        tools.dispatch(TvToolsIntent.OpenUrlOnTv)
        settle()
        assertEquals(CastUrlStatus.InvalidUrl, tools.state.value.castUrlStatus)

        val ytUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        h.session.recording.on("am start -a android.intent.action.VIEW -d $ytUrl", "Starting: Intent { act=android.intent.action.VIEW }\n")
        tools.dispatch(TvToolsIntent.UpdateCastUrl(ytUrl))
        tools.dispatch(TvToolsIntent.OpenUrlOnTv)
        settle()
        assertEquals(CastUrlStatus.Opened(ytUrl), tools.state.value.castUrlStatus)
        assertEquals("", tools.state.value.castUrlInput)

        tools.effects.test {
            tools.dispatch(TvToolsIntent.PickCastMedia)
            settle()
            assertTrue(ManageEffect.PickCastMedia in drain())
        }
        h.session.recording.on("mkdir -p /sdcard/cleanyourtv", "")
        h.session.recording.on("mkdir -p /sdcard/Download", "")
        h.session.recording.on("cp /sdcard/cleanyourtv/mi5g_cast.jpg /sdcard/Download/mi5g_cast.jpg", "")
        h.session.recording.on("am start -a android.intent.action.VIEW -d file:///sdcard/Download/mi5g_cast.jpg -t image/jpeg", "Starting: Intent\n")
        h.session.recording.on("rm -f /sdcard/cleanyourtv/mi5g_cast.jpg", "")
        val mediaBytes = "fake-jpeg-bytes".encodeToByteArray()
        val mediaBlob = h.blobs.put(sha256Of(mediaBytes), mediaBytes.inputStream(), mediaBytes.size.toLong())
        tools.dispatch(TvToolsIntent.MediaPicked("family_photo.jpg", "image/jpeg", "jpg", mediaBlob.size, mediaBlob))
        settle()
        assertEquals(CastMediaStatus.CastDone("family_photo.jpg"), tools.state.value.castMediaStatus)

        // 3. TvAppManagerMachine (Launch, Force Stop, Clear Data, Pull APK, Uninstall)
        h.session.recording.on("pm list packages -d", "")
        val appMgr = TvAppManagerMachine(h.manageDeps(), backgroundScope, tv.id)
        settle()
        assertFalse(appMgr.state.value.loading)
        assertTrue(appMgr.state.value.filteredApps.any { it.pkg.value == "org.xbmc.kodi" })

        val kodiApp = appMgr.state.value.filteredApps.first { it.pkg.value == "org.xbmc.kodi" }
        appMgr.dispatch(TvAppManagerIntent.SelectApp(kodiApp))
        settle()
        assertEquals(kodiApp.pkg, appMgr.state.value.selectedApp?.pkg)

        h.session.recording.on("monkey -p org.xbmc.kodi -c android.intent.category.LAUNCHER 1", "Events injected: 1\n")
        appMgr.dispatch(TvAppManagerIntent.LaunchApp(kodiApp.pkg))
        settle()
        assertEquals(TvAppActionStatus.Done(kodiApp.pkg, kodiApp.name, TvAppActionKind.LAUNCH), appMgr.state.value.actionStatus)

        appMgr.dispatch(TvAppManagerIntent.ForceStopApp(kodiApp.pkg))
        settle()
        assertEquals(TvAppActionStatus.Done(kodiApp.pkg, kodiApp.name, TvAppActionKind.FORCE_STOP), appMgr.state.value.actionStatus)

        h.session.recording.on("pm clear --user 0 org.xbmc.kodi", "Success\n")
        appMgr.dispatch(TvAppManagerIntent.ClearAppData(kodiApp.pkg))
        settle()
        assertEquals(TvAppActionStatus.Done(kodiApp.pkg, kodiApp.name, TvAppActionKind.CLEAR_DATA), appMgr.state.value.actionStatus)

        val fakeExtractedApk = "PK-extracted-kodi-apk".encodeToByteArray()
        h.session.recording.on("pm path org.xbmc.kodi", "package:/data/app/org.xbmc.kodi-1/base.apk\n")
        h.session.recording.on("mkdir -p /data/local/tmp/cleanyourtv", "")
        h.session.recording.on("cp /data/app/org.xbmc.kodi-1/base.apk /data/local/tmp/cleanyourtv/pulled-app.apk", "")
        h.session.recording.on("rm -f /data/local/tmp/cleanyourtv/pulled-app.apk", "")
        h.session.files["/data/local/tmp/cleanyourtv/pulled-app.apk"] = fakeExtractedApk
        appMgr.effects.test {
            appMgr.dispatch(TvAppManagerIntent.PullApk(kodiApp.pkg))
            settle()
            val effs = drain()
            assertTrue(effs.any { it is ManageEffect.ShareApk && (it as ManageEffect.ShareApk).fileName == "org.xbmc.kodi.apk" && it.apkBytes.contentEquals(fakeExtractedApk) })
        }
        assertEquals(TvAppActionStatus.Done(kodiApp.pkg, kodiApp.name, TvAppActionKind.PULL_APK), appMgr.state.value.actionStatus)

        appMgr.dispatch(TvAppManagerIntent.AskUninstall)
        settle()
        assertTrue(appMgr.state.value.confirmingUninstall)
        // 1.6 item 3: nothing happens until the word is typed (this TV has a restore point).
        appMgr.dispatch(TvAppManagerIntent.UninstallApp(kodiApp.pkg))
        settle()
        assertTrue(appMgr.state.value.apps.any { it.pkg == kodiApp.pkg })
        appMgr.dispatch(TvAppManagerIntent.UpdateUninstallWord(UNINSTALL_WORD))
        settle()
        h.session.recording.on("pm uninstall --user 0 org.xbmc.kodi", "Success\n")
        appMgr.dispatch(TvAppManagerIntent.UninstallApp(kodiApp.pkg))
        settle()
        assertFalse(appMgr.state.value.apps.any { it.pkg == kodiApp.pkg })
        assertNull(appMgr.state.value.selectedApp)
    }

    @Test fun unreachableTvInTvToolsReportsClearUnreachableError() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val unreachableTv = h.knownTv().copy(id = tv.cleanyour.core.model.TvId("0123456789abcdef"), nickname = "Unreachable TV").also { h.tvs.upsert(it) }
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, unreachableTv.id)
        settle()

        // 1. Power lines (ArrangeHomeFromPhone)
        tools.dispatch(TvToolsIntent.ArrangeHomeFromPhone)
        settle()
        h.access.cancelWaiting()
        settle(2_500)
        val powerStatus = tools.state.value.powerToolStatus
        assertIs<PowerToolStatus.Failed>(powerStatus)
        assertEquals(PowerFailStep.UNREACHABLE, powerStatus.step)

        val apkBytes = "fake apk".encodeToByteArray()
        val blob = h.blobs.put(sha256Of(apkBytes), apkBytes.inputStream(), apkBytes.size.toLong())
        tools.dispatch(TvToolsIntent.ApkPicked("app.apk", blob.size, blob))
        settle()
        tools.dispatch(TvToolsIntent.InstallApk)
        settle()
        h.access.cancelWaiting()
        settle(2_500)
        val sideloadStatus = tools.state.value.sideloadStatus
        assertIs<SideloadStatus.Failed>(sideloadStatus)
        assertEquals("UNREACHABLE", sideloadStatus.detail)
    }

    // 2.4 (v1.7 item 5): TV tools keep the Play Store from running in the background, and let it again.
    @Test fun playStoreBackgroundRunsOnlyItsAppopsLines() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val known = h.knownTv()
        for (op in listOf("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND")) for (mode in listOf("ignore", "default")) {
            h.session.recording.on("'cmd' 'appops' 'set' 'com.android.vending' '$op' '$mode'", "")
        }
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, known.id)
        settle()
        tools.dispatch(TvToolsIntent.PlayStoreBackground(stop = true))
        settle(2_500)
        assertIs<PowerToolStatus.Done>(tools.state.value.powerToolStatus)
        val lines = h.session.execLines.map { tv.cleanyour.core.ops.ShellTokens.tokenize(it) }
        assertTrue(lines.contains(listOf("cmd", "appops", "set", "com.android.vending", "RUN_ANY_IN_BACKGROUND", "ignore")))
        assertTrue(lines.none { "disable-user" in it || "uninstall" in it })
        tools.dispatch(TvToolsIntent.PlayStoreBackground(stop = false))
        settle(2_500)
        val after = h.session.execLines.map { tv.cleanyour.core.ops.ShellTokens.tokenize(it) }
        assertTrue(after.contains(listOf("cmd", "appops", "set", "com.android.vending", "RUN_ANY_IN_BACKGROUND", "default")))
    }

    // 2.4 M3 (backlog 17 and 32): the mini store opens a store page; the live board draws and closes on the TV.
    @Test fun miniStoreAndLiveBoardRunTheirLines() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val known = h.knownTv()
        h.session.recording.on("'am' 'start' '-a' 'android.intent.action.VIEW' '-d' 'market://details?id=org.videolan.vlc' '-p' 'com.android.vending'", "Starting: Intent")
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, known.id)
        settle()
        tools.dispatch(TvToolsIntent.OpenStorePage("org.videolan.vlc"))
        settle()
        assertEquals(PowerToolStatus.Done("@store_open"), tools.state.value.powerToolStatus)
        tools.dispatch(TvToolsIntent.OpenStorePage("bad pkg; reboot"))
        settle()
        assertEquals(PowerToolStatus.Failed("@store_open"), tools.state.value.powerToolStatus)
        assertTrue(h.session.execLines.none { "reboot" in it })

        tools.dispatch(TvToolsIntent.SendLiveBoard(listOf(listOf(0f to 0f, 1f to 1f)), "مرحبا"))
        settle()
        val line = OpsTokens.tokenize(h.session.execLines.last())
        assertEquals(listOf("am", "start", "-n", "com.gathin.tvhome/.LiveBoardActivity", "--es", "strokes", "000000999999", "--es", "hex"), line.take(9))
        tools.dispatch(TvToolsIntent.SendLiveBoard(emptyList(), "  "))
        settle()
        assertEquals(PowerToolStatus.Failed("@live_board"), tools.state.value.powerToolStatus)
        tools.dispatch(TvToolsIntent.CloseLiveBoard)
        settle()
        assertEquals(listOf("am", "start", "-n", "com.gathin.tvhome/.LiveBoardActivity", "--ez", "close", "true"),
            OpsTokens.tokenize(h.session.execLines.last()))
    }

    // 2.4 M5: the prayer settings push carries the per-prayer offsets and alerts and, when chosen, the phone's
    // recordings for the main and the Fajr adhan, moved into the module's files before the RELOAD.
    @Test fun prayerPushSendsOffsetsAndAdhanRecordings() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val known = h.knownTv()
        h.session.recording.on("pm path com.midroid.mi5gtv.prayer", "package:/data/app/p/base.apk\n")
        val files = "/sdcard/Android/data/com.midroid.mi5gtv.prayer/files"
        for (line in listOf("mkdir -p /sdcard/cleanyourtv", "mkdir -p $files",
                "cp /sdcard/cleanyourtv/mi5g_adhan.audio $files/adhan_custom.audio", "rm -f /sdcard/cleanyourtv/mi5g_adhan.audio",
                "cp /sdcard/cleanyourtv/mi5g_adhan_fajr.audio $files/adhan_fajr.audio", "rm -f /sdcard/cleanyourtv/mi5g_adhan_fajr.audio",
                "cp /sdcard/cleanyourtv/mi5g_prayer.json $files/settings.json",
                "appops set com.midroid.mi5gtv.prayer SYSTEM_ALERT_WINDOW allow", "appops set com.midroid.mi5gtv.prayer SCHEDULE_EXACT_ALARM allow",
                "cmd deviceidle whitelist +com.midroid.mi5gtv.prayer", "pm grant com.midroid.mi5gtv.prayer android.permission.POST_NOTIFICATIONS",
                "am broadcast -a com.midroid.mi5gtv.prayer.RELOAD -p com.midroid.mi5gtv.prayer", "rm -f /sdcard/cleanyourtv/mi5g_prayer.json")) {
            h.session.recording.on(line, "")
        }
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, known.id)
        settle()
        tools.effects.test {
            tools.dispatch(TvToolsIntent.PickPrayerSound(fajr = true))
            settle()
            assertTrue(ManageEffect.PickPrayerSound(true) in drain())
        }
        val main = "main-adhan".encodeToByteArray()
        val fajr = "fajr-adhan".encodeToByteArray()
        val mainBlob = h.blobs.put(sha256Of(main), main.inputStream(), main.size.toLong())
        val fajrBlob = h.blobs.put(sha256Of(fajr), fajr.inputStream(), fajr.size.toLong())
        tools.dispatch(TvToolsIntent.PrayerSoundPicked(false, PrayerSoundFile("adhan.mp3", main.size.toLong(), mainBlob)))
        tools.dispatch(TvToolsIntent.PrayerSoundPicked(true, PrayerSoundFile("fajr.mp3", fajr.size.toLong(), fajrBlob)))
        settle()
        assertEquals(PrayerSound.CUSTOM, tools.state.value.prayer.adhanSound)
        assertEquals(FajrSound.CUSTOM, tools.state.value.prayer.fajrSound)
        tools.dispatch(TvToolsIntent.UpdatePrayer(tools.state.value.prayer.withNextOffset(0).withNextAlert(4)))
        settle()
        tools.dispatch(TvToolsIntent.SendPrayerSettings)
        settle(5_000)
        assertEquals(PowerToolStatus.Done("@prayer"), tools.state.value.powerToolStatus)
        val lines = h.session.execLines
        val fajrCp = lines.indexOfFirst { "adhan_fajr.audio" in it && it.contains("cp") }
        val reload = lines.indexOfFirst { "RELOAD" in it }
        assertTrue(fajrCp in 0 until reload, "recordings go in before the reload")
        val json = assertNotNull(h.session.files["/sdcard/cleanyourtv/mi5g_prayer.json"]).decodeToString()
        assertTrue("\"adjust\":[1,0,0,0,0,0]" in json, json)
        assertTrue("\"modes\":[2,0,2,2,0,2]" in json, json)
        assertTrue("\"fajr_sound\":\"custom\"" in json, json)
        assertTrue(h.session.files["/sdcard/cleanyourtv/mi5g_adhan_fajr.audio"]!!.contentEquals(fajr))
        assertTrue(h.session.files["/sdcard/cleanyourtv/mi5g_adhan.audio"]!!.contentEquals(main))
        tools.dispatch(TvToolsIntent.ClearPrayerSound(fajr = true))
        settle()
        assertEquals(FajrSound.SAME, tools.state.value.prayer.fajrSound)
        assertEquals(null, tools.state.value.prayerFajrFile)
    }

    // 2.4 M6: opening Mi5G Score from the phone also gives it the overlay, exact-alarm and notification grants
    // its kick-off reminders and pinned corner score need; other bundled apps get nothing extra.
    @Test fun openingScoreGrantsItsOverlay() = runTest(timeout = 30.seconds) {
        val h = Harness()
        val known = h.knownTv()
        val grants = listOf("appops set com.midroid.mi5gtv.matches SYSTEM_ALERT_WINDOW allow",
            "appops set com.midroid.mi5gtv.matches SCHEDULE_EXACT_ALARM allow",
            "pm grant com.midroid.mi5gtv.matches android.permission.POST_NOTIFICATIONS")
        for (line in listOf("am start -n com.midroid.mi5gtv.matches/.MainActivity", "am start -n com.midroid.mi5gtv.quran/.MainActivity") + grants) {
            h.session.recording.on(line, "")
        }
        val tools = TvToolsMachine(h.manageDeps(), backgroundScope, known.id)
        settle()
        tools.dispatch(TvToolsIntent.LaunchBundledCard("tv-matches", "com.midroid.mi5gtv.matches", "@score"))
        settle(5_000)
        assertEquals(PowerToolStatus.Done("@score"), tools.state.value.powerToolStatus)
        val lines = h.session.execLines.map { OpsTokens.tokenize(it).joinToString(" ") }
        val start = lines.indexOf("am start -n com.midroid.mi5gtv.matches/.MainActivity")
        assertTrue(start >= 0, lines.toString())
        assertEquals(grants, lines.drop(start + 1))
        tools.dispatch(TvToolsIntent.LaunchBundledCard("tv-quran", "com.midroid.mi5gtv.quran", "@quran"))
        settle(5_000)
        assertEquals("am start -n com.midroid.mi5gtv.quran/.MainActivity", OpsTokens.tokenize(h.session.execLines.last()).joinToString(" "))
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchAccess(h: Harness, tv: Tv, done: (AccessResult) -> Unit) =
    launch { done(h.access.session(tv.id)) }
