package tv.cleanyour.core.flows

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.ops.ShellTokens
import tv.cleanyour.core.session.ExecResult

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteMachineTest {
    @Test fun sendsPhysicalKeyAndPersistsFavorites() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        val favorites = InMemoryRemoteFavoritesStore()
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, favorites)
        runCurrent()

        machine.dispatch(RemoteIntent.Press(RemoteButton.LEFT))
        runCurrent()
        assertEquals(RemoteConnection.Connected, machine.state.value.connection)
        assertEquals(listOf("input", "keyevent", "21"), ShellTokens.tokenize(h.session.execLines.last()))

        machine.dispatch(RemoteIntent.ToggleFavorite("com.netflix.ninja"))
        runCurrent()
        assertTrue("com.netflix.ninja" in machine.state.value.favorites)
        assertEquals(setOf("com.netflix.ninja"), favorites.load(tv.id))
    }

    // 2.3: Connect on the remote opens the re-pair route, not "setup/<id>" (the clean-up screen).
    @Test fun connectOpensThePairRoute() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, InMemoryRemoteFavoritesStore())
        runCurrent()
        val seen = mutableListOf<ManageEffect>()
        backgroundScope.launch { machine.effects.collect { seen += it } }
        runCurrent()
        machine.dispatch(RemoteIntent.OpenPairing)
        runCurrent()
        assertEquals(ManageEffect.Navigate("pair/${tv.id.value}"), seen.last())
    }

    // 2.4: the Play Store button opens the store on the TV through its APP_MARKET category.
    @Test fun playStoreButtonOpensTheStore() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, InMemoryRemoteFavoritesStore())
        runCurrent()
        machine.dispatch(RemoteIntent.OpenPlayStore)
        runCurrent()
        assertTrue(h.session.execLines.any { ShellTokens.tokenize(it).containsAll(listOf("am", "start", "android.intent.category.APP_MARKET")) })
    }

    // 2.4 M3 (backlog 20): every other saved TV is offered, and picking one opens its remote in place.
    @Test fun remoteSwitchesBetweenSavedTvs() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        val other = tv.copy(id = TvId("fedcba9876543210"), nickname = "Bedroom")
        h.tvs.upsert(other)
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, InMemoryRemoteFavoritesStore())
        runCurrent()
        assertEquals(listOf(RemoteTvChoice("fedcba9876543210", "Bedroom")), machine.state.value.otherTvs)
        val seen = mutableListOf<ManageEffect>()
        backgroundScope.launch { machine.effects.collect { seen += it } }
        runCurrent()
        machine.dispatch(RemoteIntent.SwitchTv("fedcba9876543210"))
        runCurrent()
        assertEquals(ManageEffect.Navigate("remoteswitch/fedcba9876543210"), seen.last())
        val count = seen.size
        machine.dispatch(RemoteIntent.SwitchTv("not-saved"))
        machine.dispatch(RemoteIntent.SwitchTv(tv.id.value))
        runCurrent()
        assertEquals(count, seen.size)
    }

    // Mouse mode: enabling reads the TV size and centers the pointer; drag moves, tap clicks,
    // press-and-hold drags (or long-presses when still); off again ignores mouse intents.
    @Test fun mouseModeMovesClicksDragsAndClamps() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        h.session.recording.on("wm size", "Physical size: 1280x720\n")
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, InMemoryRemoteFavoritesStore())
        runCurrent()
        fun lines() = h.session.execLines.map { ShellTokens.tokenize(it) }

        machine.dispatch(RemoteIntent.SetMouseMode(true))
        runCurrent()
        assertTrue(machine.state.value.mouseMode)
        assertEquals(MouseScreen(1280, 720), machine.state.value.mouseScreen)
        assertEquals(MousePoint(640, 360), machine.state.value.cursor)
        assertTrue(lines().contains(listOf("wm", "size")))
        assertTrue(lines().contains(listOf("input", "mouse", "motionevent", "MOVE", "640", "360")))

        machine.dispatch(RemoteIntent.MouseMove(100f, -50f))
        machine.dispatch(RemoteIntent.MouseClick)
        runCurrent()
        assertEquals(MousePoint(840, 260), machine.state.value.cursor)
        assertEquals(listOf("input", "mouse", "tap", "840", "260"), lines().last())

        machine.dispatch(RemoteIntent.MouseDragStart)
        machine.dispatch(RemoteIntent.MouseMove(50f, 25f))
        machine.dispatch(RemoteIntent.MouseDragEnd)
        runCurrent()
        assertEquals(listOf("input", "mouse", "draganddrop", "840", "260", "940", "310", "355"), lines().last())

        machine.dispatch(RemoteIntent.MouseDragStart)
        machine.dispatch(RemoteIntent.MouseDragEnd)
        runCurrent()
        assertEquals(listOf("input", "mouse", "swipe", "940", "310", "940", "310", "600"), lines().last())

        machine.dispatch(RemoteIntent.MouseMove(100_000f, 100_000f))
        runCurrent()
        assertEquals(MousePoint(1279, 719), machine.state.value.cursor)

        machine.dispatch(RemoteIntent.SetMouseMode(false))
        val count = lines().size
        machine.dispatch(RemoteIntent.MouseMove(-100f, -100f))
        machine.dispatch(RemoteIntent.MouseClick)
        runCurrent()
        assertEquals(MousePoint(1279, 719), machine.state.value.cursor)
        assertEquals(count, lines().size)
    }

    // 2.4 M3 (backlog 4): the TV's All apps grid with search opens from the remote.
    @Test fun allAppsButtonOpensTheLaunchersSearchGrid() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, InMemoryRemoteFavoritesStore())
        runCurrent()
        machine.dispatch(RemoteIntent.OpenTvAllApps)
        runCurrent()
        assertEquals(listOf("am", "start", "-n", "com.gathin.tvhome/.AllAppsActivity"), ShellTokens.tokenize(h.session.execLines.last()))
    }

    @Test fun failedClipboardBroadcastKeepsTextAndDoesNotPaste() = runTest {
        val h = Harness()
        val tv = h.knownTv()
        h.session.recording.on("dumpsys package com.midroid.mi5gtv.prayer", "Package [com.midroid.mi5gtv.prayer] versionCode=9\n")
        h.session.recording.on(Regex("am broadcast -a com\\.midroid\\.mi5gtv\\.prayer\\.CLIP .*")) {
            ExecResult(1, "Broadcast failed\n", "", false, 1)
        }
        val machine = RemoteMachine(h.manageDeps(), backgroundScope, tv.id, InMemoryRemoteFavoritesStore())
        runCurrent()
        machine.dispatch(RemoteIntent.UpdateText("مرحبا"))
        machine.dispatch(RemoteIntent.SendText)
        runCurrent()
        assertTrue(h.session.execLines.none { ShellTokens.tokenize(it) == listOf("input", "keyevent", "279") })
        assertEquals("مرحبا", machine.state.value.textInput)
    }
}
