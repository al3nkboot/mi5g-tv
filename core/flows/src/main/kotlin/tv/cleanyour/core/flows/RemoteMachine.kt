package tv.cleanyour.core.flows

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.model.TvKeyEvent
import tv.cleanyour.core.ops.ShellRenderer
import tv.cleanyour.core.probe.TvShellRunner

interface RemoteFavoritesStore {
    fun load(tvId: TvId): Set<String>
    suspend fun save(tvId: TvId, favorites: Set<String>)
}

class InMemoryRemoteFavoritesStore : RemoteFavoritesStore {
    private val values = mutableMapOf<TvId, Set<String>>()
    override fun load(tvId: TvId): Set<String> = values[tvId].orEmpty()
    override suspend fun save(tvId: TvId, favorites: Set<String>) { values[tvId] = favorites.toSet() }
}

sealed interface RemoteConnection { data object Connected : RemoteConnection; data object Connecting : RemoteConnection; data object NotConnected : RemoteConnection }
enum class RemoteMode { Buttons, Trackpad, Keyboard }
enum class RemoteTab { Remote, Apps, Cast, Settings }
data class RemoteApp(val pkg: String, val label: String = pkg)
/** 2.4 M3 (backlog 20): another saved TV the remote can switch to. */
data class RemoteTvChoice(val id: String, val name: String)
data class RemoteState(
    val tvName: String = "", val connection: RemoteConnection = RemoteConnection.Connecting,
    val lastStatus: String? = null, val textInput: String = "", val mode: RemoteMode = RemoteMode.Buttons,
    val tab: RemoteTab = RemoteTab.Remote, val installedApps: List<RemoteApp> = emptyList(),
    val favorites: Set<String> = emptySet(), val appsLoading: Boolean = false, val unicodeModuleWarning: Boolean = false, val showMoreSheet: Boolean = false,
    val otherTvs: List<RemoteTvChoice> = emptyList(),
    // Mouse mode inside the trackpad: pointer position on the TV, clamped to its display size.
    val mouseMode: Boolean = false, val mouseScreen: MouseScreen = MouseMapper.DEFAULT_SCREEN,
    val cursor: MousePoint = MouseMapper.DEFAULT_SCREEN.center,
)
sealed interface RemoteIntent {
    data class Press(val button: RemoteButton) : RemoteIntent
    data class SetMode(val mode: RemoteMode) : RemoteIntent
    data class SelectTab(val tab: RemoteTab) : RemoteIntent
    data class UpdateText(val text: String) : RemoteIntent
    data object SendText : RemoteIntent; data object Backspace : RemoteIntent; data object RefreshApps : RemoteIntent
    data class ToggleFavorite(val pkg: String) : RemoteIntent; data class LaunchApp(val pkg: String) : RemoteIntent
    data object Reconnect : RemoteIntent; data object OpenPairing : RemoteIntent
    data object OpenPlayStore : RemoteIntent   // 2.4: open the Play Store on the TV (also where it hides from the app list)
    data object OpenTvAllApps : RemoteIntent   // 2.4 M3 (backlog 4): the launcher's All apps grid with search
    data class SwitchTv(val tvId: String) : RemoteIntent   // 2.4 M3 (backlog 20): the remote for another saved TV
    // Mouse mode: toggle inside the trackpad, drag to move, tap to click, press-and-hold then
    // drag to drag (executed as one draganddrop on release), press-and-hold still = long press.
    data class SetMouseMode(val enabled: Boolean) : RemoteIntent
    data class MouseMove(val dx: Float, val dy: Float) : RemoteIntent
    data object MouseClick : RemoteIntent
    data object MouseDragStart : RemoteIntent; data object MouseDragEnd : RemoteIntent; data object MouseDragCancel : RemoteIntent
}

class RemoteMachine(private val d: ManageDeps, scope: CoroutineScope, private val tvId: TvId, private val favoritesStore: RemoteFavoritesStore = InMemoryRemoteFavoritesStore()) : Machine<RemoteState, RemoteIntent, ManageEffect>(RemoteState(favorites = favoritesStore.load(tvId)), scope) {
    private val scopeRef = scope
    private val known = listOf("com.google.android.youtube.tv", "com.netflix.ninja", "net.mbc.shahidTV", "com.teamsmart.videomanager.tv", "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus")
    private val knownLabels = mapOf("com.google.android.youtube.tv" to "YouTube", "com.netflix.ninja" to "Netflix", "net.mbc.shahidTV" to "Shahid", "com.teamsmart.videomanager.tv" to "SmartTube", "com.amazon.amazonvideo.livingroom" to "Prime Video", "com.disney.disneyplus" to "Disney Plus")
    init {
        scope.launch { d.tvs.tvs.collect { tvs ->
            tvs.firstOrNull { it.id == tvId }?.let { send(NameUpdate(it.nickname)) }
            send(OthersUpdate(tvs.filter { it.id != tvId }.map { RemoteTvChoice(it.id.value, it.nickname) }))
        } }
        dispatch(RemoteIntent.Reconnect)
    }
    override fun reduce(state: RemoteState, event: Any): RemoteState = when (event) {
        is RemoteIntent.SetMode -> state.copy(mode = event.mode)
        is RemoteIntent.SelectTab -> state.copy(tab = event.tab)
        is RemoteIntent.UpdateText -> state.copy(textInput = event.text.take(ShellRenderer.MAX_INPUT_TEXT_LEN), unicodeModuleWarning = false)
        is RemoteIntent.SendText -> state
        is RemoteIntent.ToggleFavorite -> state
        is ConnectionUpdate -> state.copy(connection = event.connection, lastStatus = event.status)
        is AppsUpdate -> state.copy(appsLoading = false, installedApps = event.apps)
        is FavoritesUpdate -> state.copy(favorites = event.values)
        is NameUpdate -> state.copy(tvName = event.name)
        is OthersUpdate -> state.copy(otherTvs = event.tvs)
        is WarningUpdate -> state.copy(unicodeModuleWarning = event.warning)
        is RemoteIntent.SetMouseMode -> state.copy(mouseMode = event.enabled)
        is RemoteIntent.MouseMove ->
            if (state.mouseMode) state.copy(cursor = MouseMapper.move(state.cursor, event.dx, event.dy, state.mouseScreen)) else state
        is DisplaySizeUpdate -> state.copy(
            mouseScreen = event.screen,
            cursor = MouseMapper.rescale(state.cursor, state.mouseScreen, event.screen),
        )
        is LoadingApps -> state.copy(appsLoading = true)
        is TextSent -> state.copy(textInput = "", unicodeModuleWarning = false)
        else -> state
    }
    override fun handle(event: Any, before: RemoteState, state: RemoteState) {
        val intent = event as? RemoteIntent ?: return
        when (intent) {
            is RemoteIntent.Press -> key(intent.button)
            RemoteIntent.Backspace -> key(RemoteButton.BACKSPACE)
            RemoteIntent.SendText -> scopeRef.launch {
                val plan = runCatching { planTextSend(state.textInput) }.getOrNull() ?: return@launch
                // Arabic rides the TV clipboard via the prayer module; without it nothing is
                // sent (never a partial Latin-only text) and the warning explains what to install.
                if (plan.needsPrayerModule && !prayerModuleInstalled()) {
                    send(WarningUpdate(true)); return@launch
                }
                send(WarningUpdate(false))
                for (line in plan.lines) {
                    if (!send(line)) return@launch
                }
                send(TextSent)
            }
            RemoteIntent.Reconnect -> probe()
            RemoteIntent.OpenPairing -> effect(ManageEffect.Navigate("pair/${tvId.value}"))   // 2.3: pair, then Manage
            RemoteIntent.RefreshApps -> refreshApps()
            is RemoteIntent.ToggleFavorite -> scopeRef.launch { val next = if (intent.pkg in before.favorites) before.favorites - intent.pkg else before.favorites + intent.pkg; favoritesStore.save(tvId, next); send(FavoritesUpdate(next)) }
            is RemoteIntent.LaunchApp -> scopeRef.launch { accessRun { TvShellRunner.run(it, ShellRenderer.launchPackageLine(intent.pkg)) } }
            RemoteIntent.OpenPlayStore -> scopeRef.launch {
                effect(ManageEffect.HapticLight)
                accessRun { session ->
                    // The store's own category first; its TV entry when the TV has no default store for it.
                    for (line in ShellRenderer.openPlayStoreLines()) {
                        val r = TvShellRunner.run(session, line)
                        if (r.exit == 0 && !r.stdout.contains("Error", ignoreCase = true) && !r.stderr.contains("Error", ignoreCase = true)
                            && !r.stdout.contains("No activities found", ignoreCase = true)) break
                    }
                }
            }
            RemoteIntent.OpenTvAllApps -> scopeRef.launch { effect(ManageEffect.HapticLight); send(ShellRenderer.tvAllAppsLine()) }
            is RemoteIntent.SwitchTv -> if (intent.tvId != tvId.value && before.otherTvs.any { it.id == intent.tvId }) effect(ManageEffect.Navigate("remoteswitch/${intent.tvId}"))
            is RemoteIntent.SetMouseMode -> if (intent.enabled) {
                effect(ManageEffect.HapticLight)
                enqueueMouse(MouseCommand.Move(state.cursor))
                if (!displaySizeKnown) scopeRef.launch {
                    var parsed: Pair<Int, Int>? = null
                    accessRun { parsed = ShellRenderer.parseDisplaySize(TvShellRunner.run(it, ShellRenderer.displaySizeLine()).stdout) }
                    parsed?.let { (w, h) ->
                        displaySizeKnown = true; send(DisplaySizeUpdate(MouseScreen(w, h)))
                        val now = this@RemoteMachine.state.value
                        if (now.mouseMode) enqueueMouse(MouseCommand.Move(now.cursor))
                    }
                }
            } else {
                dragStart = null
                synchronized(mouseQueue) { mouseQueue.removeAll { it is MouseCommand.Move } }
            }
            is RemoteIntent.MouseMove -> if (state.mouseMode) enqueueMouse(MouseCommand.Move(state.cursor))
            RemoteIntent.MouseClick -> if (state.mouseMode) { effect(ManageEffect.HapticLight); enqueueMouse(MouseCommand.Tap(state.cursor)) }
            RemoteIntent.MouseDragStart -> if (state.mouseMode) { effect(ManageEffect.HapticLight); dragStart = state.cursor }
            RemoteIntent.MouseDragEnd -> {
                val from = dragStart; dragStart = null
                if (state.mouseMode && from != null) enqueueMouse(
                    if (MouseMapper.isDrag(from, state.cursor)) MouseCommand.Drag(from, state.cursor)
                    else MouseCommand.LongPress(state.cursor),
                )
            }
            RemoteIntent.MouseDragCancel -> dragStart = null
            else -> Unit
        }
    }
    // Mouse commands go through one ordered queue: each is an ADB shell call (tens to hundreds of
    // ms), so pointer moves coalesce to the latest position instead of queueing every drag event,
    // while taps/drags are never dropped and stay behind the move that positioned the pointer.
    private sealed interface MouseCommand {
        data class Move(val at: MousePoint) : MouseCommand
        data class Tap(val at: MousePoint) : MouseCommand
        data class Drag(val from: MousePoint, val to: MousePoint) : MouseCommand
        data class LongPress(val at: MousePoint) : MouseCommand
    }
    private val mouseQueue = ArrayDeque<MouseCommand>()
    private var mouseJob: kotlinx.coroutines.Job? = null
    private var dragStart: MousePoint? = null
    private var displaySizeKnown = false
    private fun enqueueMouse(command: MouseCommand) {
        synchronized(mouseQueue) {
            if (command is MouseCommand.Move && mouseQueue.lastOrNull() is MouseCommand.Move) mouseQueue.removeLast()
            mouseQueue.addLast(command)
            if (mouseJob?.isActive == true) return
            mouseJob = scopeRef.launch {
                while (true) {
                    val next = synchronized(mouseQueue) { mouseQueue.removeFirstOrNull() } ?: break
                    val line = when (next) {
                        is MouseCommand.Move -> ShellRenderer.mouseMoveLine(next.at.x, next.at.y)
                        is MouseCommand.Tap -> ShellRenderer.mouseTapLine(next.at.x, next.at.y)
                        is MouseCommand.Drag -> ShellRenderer.mouseDragLine(next.from.x, next.from.y, next.to.x, next.to.y, MouseMapper.dragDurationMs(next.from, next.to))
                        is MouseCommand.LongPress -> ShellRenderer.mouseLongPressLine(next.at.x, next.at.y)
                    }
                    accessRun { TvShellRunner.run(it, line) }
                }
                synchronized(mouseQueue) { mouseJob = null }
            }
        }
    }
    private fun key(button: RemoteButton) { effect(ManageEffect.HapticLight); scopeRef.launch { accessRun { TvShellRunner.run(it, ShellRenderer.keyEventLine(keyFor(button))) } } }
    private suspend fun send(line: tv.cleanyour.core.model.ShellLine): Boolean {
        var ok = false
        accessRun {
            val r = TvShellRunner.run(it, line)
            if (r.exit != 0) error("shell exit ${r.exit}")
            ok = true
        }
        return ok
    }
    private suspend fun prayerModuleInstalled(): Boolean {
        var ready = false
        accessRun { session ->
            val r = TvShellRunner.run(session, ShellRenderer.packageDumpLine(tv.cleanyour.core.model.PackageName(ShellRenderer.MI5G_PRAYER)))
            ready = r.exit == 0 && ShellRenderer.prayerClipReady(r.stdout)
        }
        return ready
    }
    private suspend fun accessRun(block: suspend (tv.cleanyour.core.session.TvSession) -> Unit) {
        when (val result = d.access.session(tvId)) {
            is AccessResult.Ok -> { runCatching { block(result.session) }.onSuccess { send(ConnectionUpdate(RemoteConnection.Connected, null)) }.onFailure { send(ConnectionUpdate(RemoteConnection.NotConnected, "failed")) } }
            else -> send(ConnectionUpdate(RemoteConnection.NotConnected, null))
        }
    }
    private fun probe() { scopeRef.launch { send(ConnectionUpdate(RemoteConnection.Connecting, null)); accessRun { }; } }
    private fun refreshApps() { scopeRef.launch {
        send(LoadingApps)
        val out = runCatching { var result = emptyList<String>(); accessRun { session -> result = ShellRenderer.parsePackageList(TvShellRunner.run(session, ShellRenderer.listThirdPartyPackagesLine()).stdout) }; result }.getOrDefault(emptyList()).toSet()
        send(AppsUpdate((out + known.filter { it in out }).map { RemoteApp(it, knownLabels[it] ?: it) }.sortedBy { it.label.lowercase() }))
    } }
    private data class ConnectionUpdate(val connection: RemoteConnection, val status: String?)
    private data class AppsUpdate(val apps: List<RemoteApp>); private data object LoadingApps; private data object TextSent; private data class FavoritesUpdate(val values: Set<String>); private data class NameUpdate(val name: String); private data class WarningUpdate(val warning: Boolean); private data class OthersUpdate(val tvs: List<RemoteTvChoice>); private data class DisplaySizeUpdate(val screen: MouseScreen)
}
