package tv.cleanyour.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import tv.cleanyour.core.flows.AppConfirm
import tv.cleanyour.core.flows.DoorPhase
import tv.cleanyour.core.flows.ManageEffect
import tv.cleanyour.core.flows.ReportKind
import tv.cleanyour.core.flows.Reach
import tv.cleanyour.core.flows.SetupActions
import tv.cleanyour.core.flows.SetupEffect
import tv.cleanyour.core.flows.SetupIntent
import tv.cleanyour.core.flows.SetupStart
import tv.cleanyour.core.flows.SetupState
import tv.cleanyour.core.flows.SnackKind
import tv.cleanyour.core.flows.StartDestination
import tv.cleanyour.core.flows.LocalInstallFile
import tv.cleanyour.core.flows.TvInstallFilesIntent
import tv.cleanyour.core.flows.TvToolsIntent
import tv.cleanyour.core.flows.TvWriter
import tv.cleanyour.core.flows.CardSize
import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.PlanId
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.model.TvId
import tv.cleanyour.feature.backup.RestoreScreen
import tv.cleanyour.feature.connect.ConnectFlow
import tv.cleanyour.feature.connect.isConnectState
import tv.cleanyour.feature.launcher.HomeScreen
import tv.cleanyour.feature.manage.AppSettingsScreen
import tv.cleanyour.feature.manage.DebugStepSheet
import tv.cleanyour.feature.manage.AuditScreen
import tv.cleanyour.feature.manage.LeftoversScreen
import tv.cleanyour.feature.manage.ManageScreen
import tv.cleanyour.feature.manage.OpenWriteSheet
import tv.cleanyour.feature.manage.ReportScreen
import tv.cleanyour.feature.manage.SwitchedOffScreen
import tv.cleanyour.feature.manage.TvSettingsScreen
import tv.cleanyour.feature.manage.TvAppManagerScreen
import tv.cleanyour.feature.manage.TvInstallFilesScreen
import tv.cleanyour.feature.manage.TvToolsScreen
import tv.cleanyour.core.flows.Releases
import tv.cleanyour.feature.manage.RemoteScreen
import tv.cleanyour.feature.manage.ThemeCredit
import tv.cleanyour.core.flows.RemoteIntent
import tv.cleanyour.feature.modules.ModulesFlow
import tv.cleanyour.feature.setup.SetupFlow
import tv.cleanyour.feature.setup.themeNameRes
import tv.cleanyour.ui.design.theme.LocalCardScale

// Navigation 3 keys (ARCHITECTURE 2.2): serializable, ids only, never payloads, so the back stack
// itself survives process death and every screen rebuilds its state from disk.
@Serializable sealed interface Dest : NavKey {
    @Serializable data class Setup(val tvId: String? = null, val planId: String? = null, val repair: Boolean = false) : Dest
    @Serializable data class Manage(val tvId: String? = null) : Dest
    @Serializable data class SwitchedOff(val tvId: String) : Dest
    @Serializable data class Leftovers(val tvId: String, val auto: Boolean = false) : Dest
    @Serializable data class Audit(val tvId: String) : Dest
    @Serializable data class Home(val tvId: String) : Dest
    @Serializable data class Modules(val tvId: String) : Dest
    @Serializable data class Restore(val tvId: String, val auto: Boolean = false) : Dest
    @Serializable data class TvSettings(val tvId: String) : Dest
    @Serializable data class TvTools(val tvId: String) : Dest
    @Serializable data class TvInstallFiles(val tvId: String) : Dest
    @Serializable data class Remote(val tvId: String) : Dest
    @Serializable data class TvApps(val tvId: String) : Dest
    @Serializable data object AppSettings : Dest
    // 0.3.2 B1, B2: the report preview; kind is ReportKind.key ("tv" or "problem").
    @Serializable data class Report(val kind: String, val tvId: String? = null) : Dest
}

fun startKey(d: StartDestination): Dest = when (d) {
    StartDestination.Welcome -> Dest.Setup()
    is StartDestination.ResumeRun -> Dest.Setup(d.tvId.value, d.planId.value)
    is StartDestination.ContinueSetup -> Dest.Setup(d.tvId.value)
    is StartDestination.Manage -> Dest.Manage(d.tvId.value)
}

// The back stack after a navigation route (ARCHITECTURE 2.2), pure so the rules are unit tested.
// Returns false when the app should be left instead. "returning" ("I've set up a TV before" on
// Welcome) opens Manage on top of Welcome, so Back returns to Welcome; every other Manage route
// (the wizard finished, a TV forgotten) replaces the stack.
// `addOns` false (the Play build, STORES-PLAN 1): "modules" leads nowhere, as no screen offers it.
internal fun applyRoute(stack: MutableList<NavKey>, route: String, noTvs: Boolean, addOns: Boolean = Store.rules.addOns): Boolean {
    val parts = route.split('/')
    val id = parts.getOrNull(1)
    val dest: Dest? = when (parts[0]) {
        "manage" -> Dest.Manage(id)
        "returning" -> { stack.add(Dest.Manage(null)); return true }
        "setup" -> Dest.Setup(id)
        "pair" -> id?.let { Dest.Setup(it, repair = true) }   // 2.3: the remote's re-pair, back to Manage after
        "resume" -> id?.let { t -> parts.getOrNull(2)?.let { p -> Dest.Setup(t, p) } }
        "modules" -> if (addOns) id?.let { Dest.Modules(it) } else null
        "home" -> if (id != null) Dest.Home(id) else null
        "switchedoff" -> id?.let { Dest.SwitchedOff(it) }
        "leftovers" -> id?.let { Dest.Leftovers(it) }
        "audit" -> id?.let { Dest.Audit(it) }
        "restore" -> id?.let { Dest.Restore(it) }
        "fullrestore" -> id?.let { Dest.Restore(it, auto = true) }
        "resetup" -> id?.let { Dest.Leftovers(it, auto = true) }
        "tvsettings" -> id?.let { Dest.TvSettings(it) }
        "tools" -> id?.let { Dest.TvTools(it) }
        "installfiles" -> id?.let { Dest.TvInstallFiles(it) }
        "remote" -> id?.let { Dest.Remote(it) }
        // 2.4: "Use as a remote only": the TV's Manage under its remote, so Back lands where the full setup is.
        // 2.4 M3 (backlog 20): the remote for another saved TV replaces the current remote, so Back still leaves it.
        "remoteswitch" -> id?.let { if (stack.lastOrNull() is Dest.Remote) stack.removeAt(stack.lastIndex); stack.add(Dest.Remote(it)); return true }
        "remoteonly" -> id?.let { stack.clear(); stack.add(Dest.Manage(it)); stack.add(Dest.Remote(it)); return true }
        "apps" -> id?.let { Dest.TvApps(it) }
        "appsettings" -> Dest.AppSettings
        "report" -> id?.let { k -> ReportKind.of(k) }?.let { k -> if (k == ReportKind.TV && parts.getOrNull(2) == null) null else Dest.Report(k.key, parts.getOrNull(2)) }
        "back" -> return if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
        else -> null
    }
    when {
        route == "home" || route == "welcome" -> { stack.clear(); stack.add(if (noTvs) Dest.Setup() else Dest.Manage(null)) }
        dest is Dest.Manage -> { stack.clear(); stack.add(dest) }
        dest != null -> stack.add(dest)
    }
    return true
}

// The ViewModel only owns the machine's scope (ARCHITECTURE 2.1).
class MachineHost<M : Any>(make: (CoroutineScope) -> M) : ViewModel() {
    val machine: M = make(viewModelScope)
}

@Composable
private inline fun <reified M : Any> rememberMachine(key: String, noinline make: (CoroutineScope) -> M): M =
    viewModel<MachineHost<M>>(key = key) { MachineHost(make) }.machine

// Screens that show a key fingerprint or the reset of the key are FLAG_SECURE and data-sensitive
// for accessibility services (D35). Nothing else is: plan review, progress and the check screen
// may need a screenshot to ask for help.
@Composable
fun SecureWindow(active: Boolean) {
    val view = LocalView.current
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(active) {
        if (active) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= 34) view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
        }
        onDispose {
            if (active) {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (Build.VERSION.SDK_INT >= 34) view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_AUTO)
            }
        }
    }
}

@Composable
fun AppRoot(graph: AppGraph, start: Dest, onExit: () -> Unit) {
    val backStack = rememberNavBackStack(start)
    val snack = remember { SnackbarHostState() }
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var cardScale by remember { mutableStateOf(CardSize.MEDIUM.scale) }
    // Re-read on every navigation so a size picked in Settings applies when the person goes back.
    LaunchedEffect(graph, backStack.size) { cardScale = graph.manageDeps.appPrefs.load().cardSize.scale }
    // Home-screen shortcut/widget: open the most recently seen saved TV's remote in one tap.
    // With no TV saved the normal start screen (Welcome/setup) stays, so a TV can be added first.
    LaunchedEffect(graph) {
        PendingRemote.requested.collect { wanted ->
            if (wanted) {
                PendingRemote.requested.value = false
                graph.tvs.load()
                applyRemote(backStack, RemoteEntry.targetTvId(graph.tvs.tvs.value.map { it.id.value to it.lastSeenAt }))
            }
        }
    }

    fun go(route: String) { if (!applyRoute(backStack, route, noTvs = graph.tvs.tvs.value.isEmpty(), addOns = graph.store.rules.addOns)) onExit() }

    fun haptic(kind: Int) { view.performHapticFeedback(kind) }
    fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null))
    }

    val undoLabel = androidx.compose.ui.res.stringResource(tv.cleanyour.feature.manage.R.string.action_undo)
    suspend fun onSetupEffect(e: SetupEffect) = when (e) {
        SetupEffect.HapticLight -> haptic(HapticFeedbackConstants.CLOCK_TICK)
        SetupEffect.HapticDouble -> haptic(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        SetupEffect.HapticFirm -> haptic(HapticFeedbackConstants.LONG_PRESS)
        SetupEffect.RequestCredential -> {}     // AndroidCredentialGate raises the system prompt itself
        is SetupEffect.Share -> share(e.text)
        is SetupEffect.Navigate -> go(e.key)
        is SetupEffect.Notify -> {}            // the foreground service's notification carries it (D18)
        // Asked from the Found screen before MakeItClean, so a denial cannot start a run
        // under a paused or recreated Activity.
        SetupEffect.RequestNotificationPermission -> Unit
    }

    suspend fun onManageEffect(
        e: ManageEffect,
        onDocument: (String) -> Unit = {},
        onUndo: (ManageEffect.Snackbar) -> Unit = {},
        onPickApk: () -> Unit = {},
        onSettingsDocument: (String) -> Unit = {},
        onPickSettings: () -> Unit = {},
        onPickCastMedia: () -> Unit = {},
        onPickPrayerSound: (Boolean) -> Unit = {},
        onDownloadUrlApk: (String, String) -> Unit = { _, _ -> },
    ) {
        when (e) {
            is ManageEffect.Navigate -> go(e.key)
            is ManageEffect.Share -> share(e.text)
            is ManageEffect.OpenUrl -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url))) }
            is ManageEffect.Copy -> copyText(context, e.text, label = "report")
            ManageEffect.HapticLight -> haptic(HapticFeedbackConstants.CLOCK_TICK)
            ManageEffect.HapticDouble -> haptic(HapticFeedbackConstants.LONG_PRESS)
            is ManageEffect.CreateDocument -> onDocument(e.suggestedName)
            is ManageEffect.CreateSettingsDocument -> onSettingsDocument(e.suggestedName)
            ManageEffect.PickSettingsDocument -> onPickSettings()
            ManageEffect.PickApk -> onPickApk()
            ManageEffect.PickCastMedia -> onPickCastMedia()
            is ManageEffect.PickPrayerSound -> onPickPrayerSound(e.fajr)
            is ManageEffect.SharePng -> sharePng(context, e.png, e.fileName)
            is ManageEffect.ShareApk -> shareApk(context, e.apkBytes, e.fileName)
            is ManageEffect.DownloadUrlApk -> onDownloadUrlApk(e.url, e.fileName)
            is ManageEffect.Snackbar -> {
                val (id, args) = SnackText.of(e)
                val r = snack.showSnackbar(ResourceFlowCopy.format(context, id, args), actionLabel = if (e.undo) undoLabel else null,
                    duration = androidx.compose.material3.SnackbarDuration.Short)
                if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo(e)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(LocalCardScale provides cardScale) { NavDisplay(
            backStack = backStack,
            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onExit() },
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            entryProvider = entryProvider {
                entry<Dest.Setup> { key ->
                    val start = when {
                        key.planId != null && key.tvId != null -> SetupStart.Resume(TvId(key.tvId), PlanId(key.planId))
                        key.repair && key.tvId != null -> SetupStart.Repair(TvId(key.tvId))
                        key.tvId != null -> SetupStart.Continue(TvId(key.tvId))
                        else -> SetupStart.Fresh
                    }
                    val m = rememberMachine("setup:${key.tvId}:${key.planId}:${key.repair}") { graph.setup(it, start) }
                    if (key.tvId == null && key.planId == null) LaunchedEffect(m) {
                        // 2.4 M3: the address from the TV's QR, after the person's yes.
                        PendingConnect.confirmed.collect { t ->
                            if (t != null) { PendingConnect.confirmed.value = null; m.dispatch(SetupIntent.EnterAddress(t.host, t.port)) }
                        }
                    }
                    val state by m.state.collectAsStateWithLifecycle()
                    val extras by m.extras.collectAsStateWithLifecycle()
                    var pendingStartClean by rememberSaveable { mutableStateOf(false) }
                    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                        if (pendingStartClean) {
                            pendingStartClean = false
                            m.dispatch(SetupIntent.NotificationPermissionSettled)
                            m.dispatch(SetupIntent.MakeItClean)
                        }
                    }
                    val gated = NotificationGatedSetupActions(m) {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                        if (shouldAskPostNotifications(Build.VERSION.SDK_INT, granted)) {
                            pendingStartClean = true
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            m.dispatch(SetupIntent.NotificationPermissionSettled)
                            m.dispatch(SetupIntent.MakeItClean)
                        }
                    }
                    LaunchedEffect(m) { m.effects.collect { onSetupEffect(it) } }
                    BackHandler { if (!m.back()) { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onExit() } }
                    SecureWindow((state as? SetupState.OpenDoor)?.phase == DoorPhase.ALLOW)
                    if (isConnectState(state)) ConnectFlow(state, extras, gated, onReturning = { go("returning") })
                    else SetupFlow(state, extras, gated, onCopyCommands = { copyText(context, it) }, onRoute = { go(it) })
                }
                entry<Dest.Manage> { key ->
                    val m = rememberMachine("manage:${key.tvId}") { graph.manage(it, key.tvId?.let(::TvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    ManageScreen(state, m::dispatch)
                }
                entry<Dest.SwitchedOff> { key ->
                    val m = rememberMachine("off:${key.tvId}") { graph.switchedOff(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    // UX 4.13: "Put back" ends with a 5 s snackbar whose Undo switches the app off again.
                    LaunchedEffect(m) {
                        m.effects.collect { e -> onManageEffect(e, onUndo = { s -> s.pkg?.let { m.dispatch(tv.cleanyour.core.flows.SwitchedOffIntent.Undo(it)) } }) }
                    }
                    SwitchedOffScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.Leftovers> { key ->
                    val m = rememberMachine("left:${key.tvId}:${key.auto}") { graph.leftovers(it, TvId(key.tvId), key.auto) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    LeftoversScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.Audit> { key ->
                    val m = rememberMachine("audit:${key.tvId}") { graph.audit(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    AuditScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.Home> { key ->
                    val m = rememberMachine("home:${key.tvId}") { graph.homeScreen(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    HomeScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.Modules> { key ->
                    val m = rememberMachine("modules:${key.tvId}") { graph.modules(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    ModulesFlow(state, m::dispatch, onBack = { go("back") }, onOpenUrl = { url -> scope.launch { onManageEffect(ManageEffect.OpenUrl(url)) } })
                }
                entry<Dest.Restore> { key ->
                    val m = rememberMachine("restore:${key.tvId}:${key.auto}") { graph.restorePoint(it, TvId(key.tvId), key.auto) }
                    val state by m.state.collectAsStateWithLifecycle()
                    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                        if (uri != null) scope.launch {
                            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri) }?.use { out -> m.writeBundle(out) }
                        }
                    }
                    val createSettings = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                        if (uri != null) scope.launch {
                            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri) }?.use { out -> m.writeSettings(out) }
                        }
                    }
                    val pickSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) scope.launch {
                            val bytes = withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    val cap = tv.cleanyour.core.backup.SettingsExportCodec.MAX_BYTES + 1
                                    val out = java.io.ByteArrayOutputStream()
                                    val buf = ByteArray(16 * 1024)
                                    while (out.size() < cap) {
                                        val n = input.read(buf, 0, minOf(buf.size, cap - out.size()))
                                        if (n < 0) break
                                        out.write(buf, 0, n)
                                    }
                                    out.toByteArray()
                                }
                            }
                            if (bytes != null) m.importSettings(bytes)
                        }
                    }
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it, onDocument = { name -> create.launch(name) },
                        onSettingsDocument = { name -> createSettings.launch(name) },
                        onPickSettings = { pickSettings.launch(arrayOf("application/json", "text/plain", "*/*")) }) } }
                    // D35: the backup export is FLAG_SECURE while it is written.
                    SecureWindow(state.exporting)
                    RestoreScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.TvSettings> { key ->
                    val m = rememberMachine("tvsettings:${key.tvId}") { graph.tvSettings(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    TvSettingsScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.TvTools> { key ->
                    val m = rememberMachine("tools:${key.tvId}") { graph.tvTools(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    val pickApk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) scope.launch {
                            val picked = withContext(Dispatchers.IO) { readPickedApk(context, graph, uri) }
                            if (picked != null) m.dispatch(picked)
                        }
                    }
                    val pickCastMedia = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) scope.launch {
                            val picked = withContext(Dispatchers.IO) { readPickedCastMedia(context, graph, uri) }
                            if (picked != null) m.dispatch(picked)
                        }
                    }
                    // 2.4 M5: an adhan recording for the TV's prayer module (the main adhan or the Fajr adhan).
                    var pickingFajr by rememberSaveable { mutableStateOf(false) }
                    val pickPrayerSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) scope.launch {
                            val file = withContext(Dispatchers.IO) { readPickedPrayerSound(context, graph, uri) }
                            if (file != null) m.dispatch(TvToolsIntent.PrayerSoundPicked(pickingFajr, file))
                        }
                    }
                    LaunchedEffect(m) {
                        m.effects.collect { e ->
                            onManageEffect(
                                e,
                                onPickApk = { pickApk.launch(arrayOf("application/vnd.android.package-archive")) },
                                onPickCastMedia = { pickCastMedia.launch(arrayOf("image/*", "video/*")) },
                                onPickPrayerSound = { fajr -> pickingFajr = fajr; pickPrayerSound.launch(arrayOf("audio/*")) },
                                onDownloadUrlApk = { url, fileName ->
                                    scope.launch {
                                        val downloaded = withContext(Dispatchers.IO) { downloadUrlApkToBlob(context, graph, url, fileName) }
                                        if (downloaded != null) {
                                            m.dispatch(downloaded)
                                            m.dispatch(TvToolsIntent.InstallApk)
                                        } else {
                                            onManageEffect(ManageEffect.OpenUrl(url))
                                        }
                                    }
                                },
                            )
                        }
                    }
                    TvToolsScreen(
                        state,
                        m::dispatch,
                        onBack = { go("back") },
                        onRemote = { go("remote/${key.tvId}") },
                        onInstallFiles = { go("installfiles/${key.tvId}") },
                    )
                }
                entry<Dest.TvInstallFiles> { key ->
                    val m = rememberMachine("installfiles:${key.tvId}") { graph.tvInstallFiles(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    val pickInstallFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                        if (uris.isNotEmpty()) scope.launch {
                            val files = withContext(Dispatchers.IO) { uris.mapNotNull { readPickedInstallFile(context, it) } }
                            if (files.isNotEmpty()) m.dispatch(TvInstallFilesIntent.EnqueueFiles(files))
                        }
                    }
                    val pickUploadFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) scope.launch {
                            val picked = withContext(Dispatchers.IO) { readPickedUploadFile(context, graph, uri) }
                            if (picked != null) m.dispatch(TvInstallFilesIntent.UploadFile(picked.first, picked.second))
                        }
                    }
                    val saveDownloaded = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
                        val file = state.downloadedFile
                        if (uri != null && file != null) scope.launch {
                            val written = withContext(Dispatchers.IO) {
                                runCatching {
                                    context.contentResolver.openOutputStream(uri)?.use { it.write(file.bytes) } != null
                                }.getOrDefault(false)
                            }
                            if (written) m.dispatch(TvInstallFilesIntent.ClearDownloadedFile)
                        }
                    }
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    TvInstallFilesScreen(
                        state = state,
                        onIntent = m::dispatch,
                        onBack = { go("back") },
                        onPickInstallFiles = { pickInstallFiles.launch(arrayOf("*/*")) },
                        onPickUploadFile = { pickUploadFile.launch(arrayOf("*/*")) },
                        onSaveDownloaded = { file -> saveDownloaded.launch(file.name) },
                    )
                }
                entry<Dest.Remote> { key ->
                    val m = rememberMachine("remote:${key.tvId}") { graph.remote(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    RemoteScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.TvApps> { key ->
                    val m = rememberMachine("apps:${key.tvId}") { graph.tvApps(it, TvId(key.tvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    TvAppManagerScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.Report> { key ->
                    val kind = ReportKind.of(key.kind) ?: ReportKind.PROBLEM
                    val m = rememberMachine("report:${key.kind}:${key.tvId}") { graph.report(it, kind, key.tvId?.let(::TvId)) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    ReportScreen(state, m::dispatch, onBack = { go("back") })
                }
                entry<Dest.AppSettings> {
                    val m = rememberMachine("appsettings") { graph.appSettings(it) }
                    val state by m.state.collectAsStateWithLifecycle()
                    LaunchedEffect(m) { m.effects.collect { onManageEffect(it) } }
                    SecureWindow(state.confirm == AppConfirm.RESET_KEY)
                    var updateInstallBlocked by remember { mutableStateOf(false) }
                    AppSettingsScreen(
                        state, m::dispatch, onBack = { go("back") },
                        onOpenRelease = { graph.store.releasePage?.let { url -> scope.launch { onManageEffect(ManageEffect.OpenUrl(url)) } } },
                        onSupportPayPal = { scope.launch { onManageEffect(ManageEffect.OpenUrl("https://paypal.me/Midroid5G")) } },
                        onOpenDeveloper = { scope.launch { onManageEffect(ManageEffect.OpenUrl("https://x.com/midroid5G")) } },
                        onUpdateNow = graph.store.releasePage?.let { _ ->
                            { v: String ->
                                // 2.0.2: no install screen on this device (many TV boxes): say so instead of silence.
                                if (!UpdateInstall.possible(context)) updateInstallBlocked = true
                                else scope.launch { onManageEffect(ManageEffect.OpenUrl(Releases.apkUrlFor(v))) }
                            }
                        },
                        updateInstallBlocked = updateInstallBlocked,
                        // 2.6.1: each theme's own CREDITS.md, under the name the picker shows.
                        themeCredits = remember(context) { themeCredits(context) },
                        language = ArabicLocale.choice(context),
                        onLanguage = { lang ->
                            if (lang != ArabicLocale.choice(context)) {
                                ArabicLocale.save(context, lang)
                                ArabicLocale.apply(context.applicationContext)
                                (context as? android.app.Activity)?.recreate()
                            }
                        },
                    )
                }
            },
        ) }
        // R5-W8 O2: a Manage write that paused left its run open; carry on, undo or stop it here.
        val open by graph.manageDeps.openWrites.current.collectAsStateWithLifecycle()
        open?.let { w ->
            OpenWriteSheet(w,
                onAction = { a -> graph.scope.launch { TvWriter(graph.manageDeps).resolveOpen(w.tvId, a) } },
                onOpenSetup = { graph.manageDeps.openWrites.dismiss(); go("resume/${w.tvId.value}/${w.planId.value}") },
                onDismiss = { graph.manageDeps.openWrites.dismiss() },
                onReport = { graph.manageDeps.openWrites.dismiss(); go("report/problem/${w.tvId.value}") })
        }
        // M1a: any returning write that finds port 5555 closed shows the debugging step here.
        val reach by graph.access.reach.collectAsStateWithLifecycle()
        if (reach !is Reach.Idle) DebugStepSheet(reach) { graph.access.cancelWaiting() }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        // 2.4 M3 (backlog 15): a TV from the launcher's "Connect a phone" QR; nothing connects before the yes.
        val offered by PendingConnect.offered.collectAsStateWithLifecycle()
        offered?.let { t ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { PendingConnect.offered.value = null },
                title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.app_connect_link_title)) },
                text = {
                    androidx.compose.material3.Text(
                        ResourceFlowCopy.format(context, R.string.app_connect_link_body, mapOf("name" to t.name.ifBlank { t.host }, "ip" to t.host)),
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton({
                        PendingConnect.offered.value = null
                        PendingConnect.confirmed.value = t
                        applyConnect(backStack)
                    }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.app_connect_link_yes)) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton({ PendingConnect.offered.value = null }) {
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.app_connect_link_no))
                    }
                },
            )
        }
    }
}


internal fun shouldAskPostNotifications(sdkInt: Int, granted: Boolean): Boolean = sdkInt >= 33 && !granted

internal class NotificationGatedSetupActions(
    private val inner: SetupActions,
    private val askThenStart: () -> Unit,
) : SetupActions by inner {
    override fun intent(intent: SetupIntent) {
        if (intent == SetupIntent.MakeItClean) askThenStart() else inner.intent(intent)
    }
}

fun copyText(context: android.content.Context, text: String, label: String = "commands") {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
}

// Snackbar sentences for the Manage family (the screens own the copy, the app only formats it).
object SnackText {
    fun of(e: ManageEffect.Snackbar): Pair<Int, Map<String, Any>> = when (e.kind) {
        SnackKind.PUT_BACK -> tv.cleanyour.feature.manage.R.string.switchedoff_snackbar to mapOf("name" to e.name)
        SnackKind.SWITCHED_OFF -> tv.cleanyour.feature.setup.R.string.customise_snackbar_off to mapOf("name" to e.name)
        SnackKind.HOME_SAVED -> tv.cleanyour.feature.launcher.R.string.home_snackbar_done to emptyMap()
        SnackKind.MODULE_REMOVED -> tv.cleanyour.feature.modules.R.string.modules_removed to mapOf("name" to e.name)
        SnackKind.EXPORT_SAVED -> tv.cleanyour.feature.backup.R.string.restore_export_saved to emptyMap()
        SnackKind.EXPORT_FAILED -> tv.cleanyour.feature.backup.R.string.restore_export_failed to emptyMap()
        SnackKind.SETTINGS_EXPORTED -> tv.cleanyour.feature.backup.R.string.settings_export_saved to emptyMap()
        SnackKind.SETTINGS_EXPORT_FAILED -> tv.cleanyour.feature.backup.R.string.settings_export_failed to emptyMap()
        SnackKind.FAILED -> tv.cleanyour.feature.setup.R.string.stop_step_failed_title to emptyMap()
        SnackKind.HOME_UPDATED -> tv.cleanyour.feature.launcher.R.string.home_update_done to mapOf("version" to e.name)
        SnackKind.KEPT_TV_INPUT -> tv.cleanyour.feature.setup.R.string.kept_tv_input to mapOf("name" to e.name)
        SnackKind.KEPT_ON -> tv.cleanyour.feature.setup.R.string.done_skipped to mapOf("name" to e.name)
        SnackKind.RUN_BUSY -> tv.cleanyour.feature.manage.R.string.tvsettings_forget_busy to emptyMap()
        SnackKind.RUN_BUSY_ANY -> tv.cleanyour.feature.manage.R.string.appsettings_delete_all_busy to mapOf("tv" to e.name)
        SnackKind.UNREACHABLE -> tv.cleanyour.feature.manage.R.string.manage_unreachable_title to emptyMap()
    }
}

private suspend fun readPickedApk(context: android.content.Context, graph: AppGraph, uri: Uri): TvToolsIntent.ApkPicked? = runCatching {
    val cr = context.contentResolver
    var displayName = "app.apk"
    cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
        }
    }
    val tmp = java.io.File.createTempFile("sideload-", ".apk", context.cacheDir)
    try {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var total = 0L
        cr.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > tv.cleanyour.core.ops.ShellRenderer.MAX_APK_BYTES) error("APK exceeds max size")
                    md.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        } ?: return@runCatching null
        if (total <= 0L) return@runCatching null
        val sha = tv.cleanyour.core.model.Sha256(md.digest().joinToString("") { "%02x".format(it) })
        val blob = tmp.inputStream().use { graph.blobs.put(sha, it, total) }
        TvToolsIntent.ApkPicked(displayName, blob.size, blob)
    } finally {
        tmp.delete()
    }
}.getOrNull()

private suspend fun readPickedInstallFile(context: android.content.Context, uri: Uri): LocalInstallFile? = runCatching {
    val cr = context.contentResolver
    var displayName = "bundle.apk"
    cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
        }
    }
    val ext = displayName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(8)
    val dir = java.io.File(context.cacheDir, "install-files").apply { mkdirs() }
    val tmp = java.io.File.createTempFile("bundle-", if (ext.isEmpty()) ".bin" else ".$ext", dir)
    var kept = false
    try {
        var total = 0L
        cr.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > tv.cleanyour.core.ops.SplitBundleParser.MAX_BUNDLE_BYTES) error("bundle exceeds max size")
                    out.write(buf, 0, n)
                }
            }
        } ?: return@runCatching null
        if (total <= 0L) return@runCatching null
        kept = true
        LocalInstallFile(java.util.UUID.randomUUID().toString(), displayName, tmp.absolutePath, total)
    } finally {
        if (!kept) tmp.delete()
    }
}.getOrNull()

private suspend fun readPickedUploadFile(context: android.content.Context, graph: AppGraph, uri: Uri): Pair<String, BlobRef>? = runCatching {
    val cr = context.contentResolver
    var displayName = "file"
    cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
        }
    }
    val tmp = java.io.File.createTempFile("upload-", ".tmp", context.cacheDir)
    try {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var total = 0L
        cr.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    md.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        } ?: return@runCatching null
        if (total <= 0L) return@runCatching null
        val sha = Sha256(md.digest().joinToString("") { "%02x".format(it) })
        val blob = tmp.inputStream().use { graph.blobs.put(sha, it, total) }
        displayName to blob
    } finally {
        tmp.delete()
    }
}.getOrNull()

private fun sharePng(context: android.content.Context, png: ByteArray, fileName: String) {
    runCatching {
        val cacheDir = java.io.File(context.cacheDir, "screenshots").apply { mkdirs() }
        java.io.File(cacheDir, fileName).writeBytes(png)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Mi5G TV")
            }
            val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(png) }
                val send = Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, null))
            }
        }
    }
}

/** 2.4 M5: copies a picked audio file (at most 12 MB) into the blob store for the next prayer settings push. */
private suspend fun readPickedPrayerSound(context: android.content.Context, graph: AppGraph, uri: Uri): tv.cleanyour.core.flows.PrayerSoundFile? = runCatching {
    val cr = context.contentResolver
    var displayName = "adhan"
    cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it.take(80) }
        }
    }
    val tmp = java.io.File.createTempFile("adhan-", ".audio", context.cacheDir)
    try {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var total = 0L
        cr.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > tv.cleanyour.core.ops.ShellRenderer.MAX_PRAYER_SOUND_BYTES) error("adhan file too large")
                    md.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        } ?: return@runCatching null
        if (total <= 0L) return@runCatching null
        val sha = tv.cleanyour.core.model.Sha256(md.digest().joinToString("") { "%02x".format(it) })
        val blob = tmp.inputStream().use { graph.blobs.put(sha, it, total) }
        tv.cleanyour.core.flows.PrayerSoundFile(displayName, blob.size, blob)
    } finally {
        tmp.delete()
    }
}.getOrNull()

private suspend fun readPickedCastMedia(context: android.content.Context, graph: AppGraph, uri: Uri): TvToolsIntent.MediaPicked? = runCatching {
    val cr = context.contentResolver
    var displayName = "media"
    cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
        }
    }
    val rawMime = cr.getType(uri)?.lowercase().orEmpty()
    val isVideo = rawMime.startsWith("video/") || displayName.lowercase().endsWith(".mp4") || displayName.lowercase().endsWith(".mkv") || displayName.lowercase().endsWith(".webm")
    val mimeType = when {
        rawMime.matches(Regex("^(image|video)/[a-z0-9.+_-]{1,32}$")) -> rawMime
        isVideo -> "video/mp4"
        else -> "image/jpeg"
    }
    val ext = when {
        displayName.lowercase().endsWith(".png") || mimeType == "image/png" -> "png"
        displayName.lowercase().endsWith(".webp") || mimeType == "image/webp" -> "webp"
        displayName.lowercase().endsWith(".mkv") -> "mkv"
        displayName.lowercase().endsWith(".webm") || mimeType == "video/webm" -> "webm"
        isVideo -> "mp4"
        else -> "jpg"
    }
    val tmp = java.io.File.createTempFile("cast-", ".$ext", context.cacheDir)
    try {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var total = 0L
        cr.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > tv.cleanyour.core.ops.ShellRenderer.MAX_CAST_BYTES) error("Cast file exceeds max size")
                    md.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        } ?: return@runCatching null
        if (total <= 0L) return@runCatching null
        val sha = tv.cleanyour.core.model.Sha256(md.digest().joinToString("") { "%02x".format(it) })
        val blob = tmp.inputStream().use { graph.blobs.put(sha, it, total) }
        TvToolsIntent.MediaPicked(displayName, mimeType, ext, blob.size, blob)
    } finally {
        tmp.delete()
    }
}.getOrNull()

private fun shareApk(context: android.content.Context, apkBytes: ByteArray, fileName: String) {
    runCatching {
        val cacheDir = java.io.File(context.cacheDir, "apks").apply { mkdirs() }
        java.io.File(cacheDir, fileName).writeBytes(apkBytes)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/Mi5G TV")
            }
            val uri = context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(apkBytes) }
                val send = Intent(Intent.ACTION_SEND)
                    .setType("application/vnd.android.package-archive")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, null))
            }
        }
    }
}

private suspend fun downloadUrlApkToBlob(
    context: android.content.Context,
    graph: AppGraph,
    urlStr: String,
    fileName: String,
): TvToolsIntent.ApkPicked? = runCatching {
    val tmp = java.io.File.createTempFile("dl-url-", ".apk", context.cacheDir)
    try {
        var currentUrl = urlStr
        var redirects = 0
        var conn: java.net.HttpURLConnection? = null
        while (redirects < 6) {
            val c = (java.net.URL(currentUrl).openConnection() as java.net.HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", userAgent(context))
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: break
                currentUrl = java.net.URL(java.net.URL(currentUrl), loc).toString()
                c.disconnect()
                redirects++
            } else {
                conn = c
                break
            }
        }
        val active = conn ?: return@runCatching null
        if (active.responseCode != 200) {
            active.disconnect()
            return@runCatching null
        }
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var total = 0L
        active.inputStream.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > tv.cleanyour.core.ops.ShellRenderer.MAX_APK_BYTES) error("APK exceeds max size")
                    md.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        }
        active.disconnect()
        if (total < 4096L) return@runCatching null
        // Verify PK zip magic header so we don't try to pm install an HTML page
        val header = ByteArray(4)
        tmp.inputStream().use { it.read(header) }
        if (header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) return@runCatching null
        val sha = tv.cleanyour.core.model.Sha256(md.digest().joinToString("") { "%02x".format(it) })
        val blob = tmp.inputStream().use { graph.blobs.put(sha, it, total) }
        TvToolsIntent.ApkPicked(fileName, blob.size, blob)
    } finally {
        tmp.delete()
    }
}.getOrNull()


// 2.6.1: the pictures the bundle ships and, for each theme that has one, the author's own
// CREDITS.md unchanged. Read once: it is twenty-one small files, and the sheet only shows them.
internal fun themeCredits(context: android.content.Context): List<ThemeCredit> =
    tv.cleanyour.core.spec.BundledThemeSource().bundled().mapNotNull { theme ->
        tv.cleanyour.core.spec.BundledThemeSource.credits(theme.id)?.let { text ->
            ThemeCredit(themeNameRes(theme.id)?.let { context.getString(it) } ?: theme.name, text)
        }
    }

/** The app's real version, so we never hand a server a version we outgrew. */
private fun userAgent(context: android.content.Context): String {
    val v = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()
    return "Mi5G-TV/$v (Android)"
}
