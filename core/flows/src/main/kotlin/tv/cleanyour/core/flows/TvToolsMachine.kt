package tv.cleanyour.core.flows

import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.Component
import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PACKAGE_RE
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.RemoteDir
import tv.cleanyour.core.model.RemotePath
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.model.TvAnimationScale
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.model.TvKeyEvent
import tv.cleanyour.core.ops.Denylist
import tv.cleanyour.core.ops.ShellRenderer
import tv.cleanyour.core.probe.TvShellRunner
import tv.cleanyour.core.session.InstallOutcome
import tv.cleanyour.core.spec.DecodeResult
import tv.cleanyour.core.spec.LauncherConfigCodec
import tv.cleanyour.core.spec.LauncherConfigDoc

sealed interface RemoteStatus {
    data object Idle : RemoteStatus
    data object Sending : RemoteStatus
    data object Sent : RemoteStatus
    data object Failed : RemoteStatus
}

sealed interface ScreenshotStatus {
    data object Idle : ScreenshotStatus
    data object Capturing : ScreenshotStatus
    data class Captured(val png: ByteArray) : ScreenshotStatus
    data object Failed : ScreenshotStatus
}

sealed interface SideloadStatus {
    data object Idle : SideloadStatus
    data class Ready(val fileName: String, val sizeBytes: Long, val blob: BlobRef) : SideloadStatus
    /** M7: the phone is fetching the APK (Open Shelf) before it can be sent to the TV. */
    data class Downloading(val fileName: String, val percent: Int) : SideloadStatus
    data class Installing(val fileName: String, val percent: Int) : SideloadStatus
    data class Installed(val fileName: String) : SideloadStatus
    data class Failed(val fileName: String, val detail: String? = null) : SideloadStatus
}

data class TvPerformanceStats(
    val ramUsedGb: String,
    val ramTotalGb: String,
    val ramFraction: Float,
    val storageFreeGb: String,
    val storageTotalGb: String,
    val storageUsedFraction: Float,
) {
    companion object {
        private val MEM_TOTAL_RE = Regex("^MemTotal:\\s+(\\d+)\\s+kB", RegexOption.MULTILINE)
        private val MEM_AVAIL_RE = Regex("^MemAvailable:\\s+(\\d+)\\s+kB", RegexOption.MULTILINE)
        private val MEM_FREE_RE = Regex("^MemFree:\\s+(\\d+)\\s+kB", RegexOption.MULTILINE)

        fun parse(memInfoOut: String, dfOut: String): TvPerformanceStats? {
            val totalKb = MEM_TOTAL_RE.find(memInfoOut)?.groupValues?.get(1)?.toLongOrNull() ?: return null
            if (totalKb <= 0L) return null
            val availKb = MEM_AVAIL_RE.find(memInfoOut)?.groupValues?.get(1)?.toLongOrNull()
                ?: MEM_FREE_RE.find(memInfoOut)?.groupValues?.get(1)?.toLongOrNull()
                ?: return null
            val usedKb = (totalKb - availKb).coerceIn(0L, totalKb)

            val dfRows = dfOut.lineSequence()
                .map { it.trim().split(Regex("\\s+")) }
                .filter { it.size >= 6 && it[1].toLongOrNull() != null && it[3].toLongOrNull() != null }
                .toList()
            val dataRow = dfRows.lastOrNull { it.last() == "/data" } ?: dfRows.lastOrNull() ?: return null
            val totalDataKb = dataRow[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
            val availDataKb = dataRow[3].toLongOrNull()?.coerceIn(0L, totalDataKb) ?: return null
            val usedDataKb = (totalDataKb - availDataKb).coerceIn(0L, totalDataKb)

            fun gb(kb: Long): String = String.format(Locale.US, "%.1f", kb / (1024.0 * 1024.0))
            return TvPerformanceStats(
                ramUsedGb = gb(usedKb),
                ramTotalGb = gb(totalKb),
                ramFraction = (usedKb.toFloat() / totalKb.toFloat()).coerceIn(0f, 1f),
                storageFreeGb = gb(availDataKb),
                storageTotalGb = gb(totalDataKb),
                storageUsedFraction = (usedDataKb.toFloat() / totalDataKb.toFloat()).coerceIn(0f, 1f),
            )
        }
    }
}

sealed interface SpeedBoostStatus {
    data object Idle : SpeedBoostStatus
    data object Boosting : SpeedBoostStatus
    data class Boosted(val stoppedApps: Int) : SpeedBoostStatus
    data object Failed : SpeedBoostStatus
}

sealed interface AnimationScaleStatus {
    data object Idle : AnimationScaleStatus
    data object Applying : AnimationScaleStatus
    data class Applied(val scale: TvAnimationScale) : AnimationScaleStatus
    data object Failed : AnimationScaleStatus
}

sealed interface CastUrlStatus {
    data object Idle : CastUrlStatus
    data object Opening : CastUrlStatus
    data class Opened(val url: String) : CastUrlStatus
    data object InvalidUrl : CastUrlStatus
    data object Failed : CastUrlStatus
}

sealed interface CastMediaStatus {
    data object Idle : CastMediaStatus
    data class Casting(val fileName: String, val percent: Int) : CastMediaStatus
    data class CastDone(val fileName: String) : CastMediaStatus
    data class Failed(val fileName: String) : CastMediaStatus
}

enum class PowerFailStep { UNREACHABLE, NO_APK, INSTALL, LAUNCH;
    companion object { fun of(apkFound: Boolean, installed: Boolean) = when { !apkFound -> NO_APK; !installed -> INSTALL; else -> LAUNCH } }
}

sealed interface PowerToolStatus {
    data object Idle : PowerToolStatus // labels starting with "@" are ids the screen localizes
    data class Working(val label: String) : PowerToolStatus
    data class Done(val label: String) : PowerToolStatus
    data class Failed(val label: String, val step: PowerFailStep? = null, val tvSaid: String? = null) : PowerToolStatus
}

data class TvToolsState(
    val tvName: String = "",
    val textInput: String = "",
    val remoteStatus: RemoteStatus = RemoteStatus.Idle,
    val screenshotStatus: ScreenshotStatus = ScreenshotStatus.Idle,
    val sideloadStatus: SideloadStatus = SideloadStatus.Idle,
    val performanceStats: TvPerformanceStats? = null,
    val speedBoostStatus: SpeedBoostStatus = SpeedBoostStatus.Idle,
    val animationScale: TvAnimationScale = TvAnimationScale.DEFAULT_1X,
    val animationScaleStatus: AnimationScaleStatus = AnimationScaleStatus.Idle,
    val castUrlInput: String = "",
    val castUrlStatus: CastUrlStatus = CastUrlStatus.Idle,
    val castMediaStatus: CastMediaStatus = CastMediaStatus.Idle,
    val downloaderInput: String = "",
    val tvBannerInput: String = "",
    val powerToolStatus: PowerToolStatus = PowerToolStatus.Idle,
    val prayer: PrayerTvSettings = PrayerTvSettings(),
    /** 2.4 M5: adhan recordings picked on the phone, sent with the next settings push. */
    val prayerAdhanFile: PrayerSoundFile? = null,
    val prayerFajrFile: PrayerSoundFile? = null,
)

/** 2.4 M5: an audio file picked on the phone for the main or the Fajr adhan (in the phone's blob store). */
data class PrayerSoundFile(val fileName: String, val sizeBytes: Long, val blob: BlobRef)

sealed interface TvToolsIntent {
    data class PressKey(val key: TvKeyEvent) : TvToolsIntent
    data object OpenTvSettings : TvToolsIntent
    data class UpdateText(val text: String) : TvToolsIntent
    data object SendText : TvToolsIntent
    data object TakeScreenshot : TvToolsIntent
    data object ShareScreenshot : TvToolsIntent
    data object PickApk : TvToolsIntent
    data class ApkPicked(val fileName: String, val sizeBytes: Long, val blob: BlobRef) : TvToolsIntent
    data object ClearApk : TvToolsIntent
    data object InstallApk : TvToolsIntent
    /** M7: download Open Shelf from its own GitHub release and install it over the existing ADB connection. */
    data object InstallOpenShelf : TvToolsIntent
    /** M7: open the Open Shelf project page on the phone (credit line), never a download. */
    data object OpenOpenShelfPage : TvToolsIntent
    data object RefreshPerformance : TvToolsIntent
    data object RunSpeedBoost : TvToolsIntent
    data class SetAnimationScale(val scale: TvAnimationScale) : TvToolsIntent
    data class UpdateCastUrl(val url: String) : TvToolsIntent
    data object OpenUrlOnTv : TvToolsIntent
    data object PickCastMedia : TvToolsIntent
    data class MediaPicked(
        val fileName: String,
        val mimeType: String,
        val ext: String,
        val sizeBytes: Long,
        val blob: BlobRef,
    ) : TvToolsIntent
    data object OpenAppManager : TvToolsIntent
    // v1.5.0 Power Tools
    data class LaunchBundledCard(val moduleId: String, val pkg: String, val label: String) : TvToolsIntent
    data class UpdateDownloaderInput(val input: String) : TvToolsIntent
    data class OpenInDownloader(val input: String? = null) : TvToolsIntent
    data class DownloadAndInstallUrlApk(val url: String, val fileName: String) : TvToolsIntent
    data object QuickSettingsOverlay : TvToolsIntent
    data object KeepMi5gHome : TvToolsIntent
    data object ReturnToStockHome : TvToolsIntent
    /** Mi5G 2.0.1: open the launcher's arrange-from-phone QR screen on the TV. */
    data object ArrangeHomeFromPhone : TvToolsIntent
    /** 2.4: Keep Alive (Xiaomi): make Mi5G the default Home again and put its Home-key helper back. */
    data object ReapplyHome : TvToolsIntent
    /** 2.4 (v1.7 item 5): keep the Play Store from running in the background, or let it again. Nothing is disabled. */
    data class PlayStoreBackground(val stop: Boolean) : TvToolsIntent
    /** 2.4 M3 (backlog 17): the mini store, an app's Play Store page opened on the TV. */
    data class OpenStorePage(val pkg: String) : TvToolsIntent
    /** 2.4 M3 (backlog 32): a drawing (LiveBoard token) and/or a short message shown on the TV now; Close takes it off. */
    data class SendLiveBoard(val strokes: List<List<Pair<Float, Float>>>, val text: String) : TvToolsIntent
    data object CloseLiveBoard : TvToolsIntent
    data class MapRemoteKey(val keyCode: Int, val targetPkg: String, val label: String) : TvToolsIntent
    data class SetForceLandscape(val landscape: Boolean) : TvToolsIntent
    data object StartClockScreensaver : TvToolsIntent
    data object ApplyQuietNightVolume : TvToolsIntent
    data object SwitchHdmiInput : TvToolsIntent
    data class UpdateTvBannerInput(val text: String) : TvToolsIntent
    data class SendTvBanner(val text: String? = null) : TvToolsIntent
    // M3 item 27: مواقيتي settings, edited on the phone and pushed to the TV module.
    data class UpdatePrayer(val settings: PrayerTvSettings) : TvToolsIntent
    data object SendPrayerSettings : TvToolsIntent
    /** 2.4 M5: pick, hold and drop the recording for the main adhan or the separate Fajr adhan. */
    data class PickPrayerSound(val fajr: Boolean) : TvToolsIntent
    data class PrayerSoundPicked(val fajr: Boolean, val file: PrayerSoundFile) : TvToolsIntent
    data class ClearPrayerSound(val fajr: Boolean) : TvToolsIntent
    // M4 item 32: push every bundled Mi5G TV app over Wi-Fi in one go (skips the ones already there).
    data object InstallAllMi5gApps : TvToolsIntent
}

/** M4 item 32: the bundled TV apps the phone can push, as (module id, package). */
val MI5G_TV_APPS: List<Pair<String, String>> = listOf(
    "tv-matches" to "com.midroid.mi5gtv.matches",
    "prayer-weather" to "com.midroid.mi5gtv.prayer",
    "adguard-dns" to "com.midroid.mi5gtv.dns",
    "tv-files" to "com.midroid.mi5gtv.files",
    "tv-speedtest" to "com.midroid.mi5gtv.speedtest",
    "tv-photos" to "com.midroid.mi5gtv.photos",
)

class TvToolsMachine(
    private val d: ManageDeps,
    scope: CoroutineScope,
    private val tvId: TvId,
) : Machine<TvToolsState, TvToolsIntent, ManageEffect>(TvToolsState(), scope) {

    private data class Loaded(val tvName: String)
    private data class RemoteUpdate(val status: RemoteStatus, val clearText: Boolean = false)
    private data class ScreenshotUpdate(val status: ScreenshotStatus)
    private data class SideloadUpdate(val status: SideloadStatus)
    private data class PerformanceLoaded(val stats: TvPerformanceStats?, val scale: TvAnimationScale?)
    private data class SpeedBoostUpdate(val status: SpeedBoostStatus)
    private data class AnimationScaleUpdate(val scale: TvAnimationScale, val status: AnimationScaleStatus)
    private data class CastUrlUpdate(val status: CastUrlStatus, val clearInput: Boolean = false)
    private data class CastMediaUpdate(val status: CastMediaStatus)
    private data class PowerToolUpdate(val status: PowerToolStatus, val clearBanner: Boolean = false)

    init {
        scope.launch {
            d.tvs.tvs.collect { list ->
                list.firstOrNull { it.id == tvId }?.let { tv -> send(Loaded(tv.nickname)) }
            }
        }
        scope.launch { loadPerformance(liveOnly = true) }
    }

    override fun reduce(state: TvToolsState, event: Any): TvToolsState = when (event) {
        is Loaded -> state.copy(tvName = event.tvName)
        is TvToolsIntent.UpdateText -> state.copy(textInput = event.text.take(ShellRenderer.MAX_INPUT_TEXT_LEN))
        is RemoteUpdate -> state.copy(
            remoteStatus = event.status,
            textInput = if (event.clearText) "" else state.textInput,
        )
        is ScreenshotUpdate -> state.copy(screenshotStatus = event.status)
        is TvToolsIntent.ApkPicked -> state.copy(
            sideloadStatus = SideloadStatus.Ready(event.fileName, event.sizeBytes, event.blob),
        )
        TvToolsIntent.ClearApk -> state.copy(sideloadStatus = SideloadStatus.Idle)
        // M7: mark the card busy at once, so a second tap cannot start a second download.
        TvToolsIntent.InstallOpenShelf -> if (state.sideloadStatus is SideloadStatus.Downloading || state.sideloadStatus is SideloadStatus.Installing) {
            state
        } else {
            state.copy(sideloadStatus = SideloadStatus.Downloading(OpenShelf.FILE_NAME, 0))
        }
        is SideloadUpdate -> state.copy(sideloadStatus = event.status)
        is PerformanceLoaded -> state.copy(
            performanceStats = event.stats ?: state.performanceStats,
            animationScale = event.scale ?: state.animationScale,
        )
        is SpeedBoostUpdate -> state.copy(speedBoostStatus = event.status)
        is AnimationScaleUpdate -> state.copy(
            animationScale = event.scale,
            animationScaleStatus = event.status,
        )
        is TvToolsIntent.UpdateCastUrl -> state.copy(
            castUrlInput = event.url.take(ShellRenderer.MAX_URL_LEN),
            castUrlStatus = if (state.castUrlStatus is CastUrlStatus.InvalidUrl) CastUrlStatus.Idle else state.castUrlStatus,
        )
        is CastUrlUpdate -> state.copy(
            castUrlStatus = event.status,
            castUrlInput = if (event.clearInput) "" else state.castUrlInput,
        )
        is CastMediaUpdate -> state.copy(castMediaStatus = event.status)
        is TvToolsIntent.UpdateDownloaderInput -> state.copy(downloaderInput = event.input.take(ShellRenderer.MAX_URL_LEN))
        is TvToolsIntent.UpdateTvBannerInput -> state.copy(tvBannerInput = event.text.take(160))
        is TvToolsIntent.UpdatePrayer -> state.copy(prayer = event.settings)
        is TvToolsIntent.PrayerSoundPicked -> if (event.fajr) {
            state.copy(prayerFajrFile = event.file, prayer = state.prayer.copy(fajrSound = FajrSound.CUSTOM))
        } else {
            state.copy(prayerAdhanFile = event.file, prayer = state.prayer.copy(adhanSound = PrayerSound.CUSTOM))
        }
        is TvToolsIntent.ClearPrayerSound -> if (event.fajr) {
            state.copy(prayerFajrFile = null, prayer = state.prayer.copy(fajrSound = if (state.prayer.fajrSound == FajrSound.CUSTOM) FajrSound.SAME else state.prayer.fajrSound))
        } else {
            state.copy(prayerAdhanFile = null, prayer = state.prayer.copy(adhanSound = PrayerSound.DEFAULT))
        }
        is PowerToolUpdate -> state.copy(
            powerToolStatus = event.status,
            tvBannerInput = if (event.clearBanner) "" else state.tvBannerInput,
        )
        else -> state
    }

    override fun handle(event: Any, before: TvToolsState, after: TvToolsState) {
        when (event) {
            is TvToolsIntent.PressKey -> scope.launch { runRemoteLine(ShellRenderer.keyEventLine(event.key), clearText = false) }
            TvToolsIntent.OpenTvSettings -> scope.launch { runRemoteLine(ShellRenderer.openSettingsLine(), clearText = false) }
            TvToolsIntent.SendText -> {
                val raw = before.textInput
                if (raw.isNotBlank()) scope.launch {
                    // Same plan as the remote keyboard: ASCII typed, Arabic via the TV clipboard
                    // (needs the prayer module; without it the send fails, text is kept).
                    val plan = runCatching { planTextSend(raw) }.getOrNull()
                    val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
                    if (plan == null || session == null || (plan.needsPrayerModule && !prayerClipReady(session))) {
                        send(RemoteUpdate(RemoteStatus.Failed))
                    } else {
                        runRemoteLines(plan.lines, clearText = true)
                    }
                }
            }
            TvToolsIntent.TakeScreenshot -> if (before.screenshotStatus !is ScreenshotStatus.Capturing) {
                scope.launch { captureScreenshot() }
            }
            TvToolsIntent.ShareScreenshot -> {
                val captured = before.screenshotStatus as? ScreenshotStatus.Captured ?: return
                effect(ManageEffect.SharePng(captured.png, "mi5g-tv-screenshot-${d.clock.nowMs()}.png"))
            }
            TvToolsIntent.PickApk -> if (before.sideloadStatus !is SideloadStatus.Installing && before.sideloadStatus !is SideloadStatus.Downloading) {
                effect(ManageEffect.PickApk)
            }
            TvToolsIntent.ClearApk -> {
                val prev = before.sideloadStatus as? SideloadStatus.Ready
                if (prev != null) scope.launch { attempt { d.blobs.delete(prev.blob.sha256) } }
            }
            TvToolsIntent.InstallApk -> {
                val ready = before.sideloadStatus as? SideloadStatus.Ready
                if (ready != null) scope.launch { installApk(ready) }
            }
            // M7: the only path to Open Shelf. Nothing downloads until this tap.
            TvToolsIntent.InstallOpenShelf -> if (before.sideloadStatus !is SideloadStatus.Installing && before.sideloadStatus !is SideloadStatus.Downloading) {
                scope.launch { installOpenShelf() }
            }
            TvToolsIntent.OpenOpenShelfPage -> effect(ManageEffect.OpenUrl(OpenShelf.PROJECT_URL))
            TvToolsIntent.RefreshPerformance -> scope.launch { loadPerformance(liveOnly = false) }
            TvToolsIntent.RunSpeedBoost -> if (before.speedBoostStatus !is SpeedBoostStatus.Boosting) {
                scope.launch { runSpeedBoost() }
            }
            is TvToolsIntent.SetAnimationScale -> if (before.animationScaleStatus !is AnimationScaleStatus.Applying) {
                scope.launch { applyAnimationScale(event.scale, before.animationScale) }
            }
            TvToolsIntent.OpenUrlOnTv -> if (before.castUrlStatus !is CastUrlStatus.Opening) {
                val raw = before.castUrlInput
                val line = runCatching { ShellRenderer.openUrlOnTvLine(raw) }.getOrNull()
                if (line == null) {
                    send(CastUrlUpdate(CastUrlStatus.InvalidUrl))
                } else {
                    scope.launch { openUrlOnTv(line, raw.trim()) }
                }
            }
            TvToolsIntent.PickCastMedia -> if (before.castMediaStatus !is CastMediaStatus.Casting) {
                effect(ManageEffect.PickCastMedia)
            }
            is TvToolsIntent.MediaPicked -> scope.launch { castMedia(event) }
            TvToolsIntent.OpenAppManager -> effect(ManageEffect.Navigate("apps/${tvId.value}"))
            TvToolsIntent.InstallAllMi5gApps -> if (before.powerToolStatus !is PowerToolStatus.Working) {
                scope.launch { installAllMi5gApps() }
            }
            is TvToolsIntent.LaunchBundledCard -> scope.launch {
                launchOrInstallBundledCard(event.moduleId, event.pkg, event.label)
            }
            is TvToolsIntent.OpenInDownloader -> {
                val raw = (event.input ?: before.downloaderInput).trim()
                if (raw.isNotEmpty()) scope.launch { openInDownloader(raw) }
            }
            is TvToolsIntent.DownloadAndInstallUrlApk -> {
                val rawUrl = ShellRenderer.normalizeDownloaderUrl(event.url)
                if (rawUrl.isNotBlank()) {
                    send(PowerToolUpdate(PowerToolStatus.Working(event.fileName)))
                    effect(ManageEffect.DownloadUrlApk(rawUrl, event.fileName))
                }
            }
            TvToolsIntent.QuickSettingsOverlay -> scope.launch {
                runPowerLines(ShellRenderer.quickSettingsOverlayLines(), "@settings_overlay")
            }
            TvToolsIntent.KeepMi5gHome -> scope.launch { keepMi5gHome() }
            TvToolsIntent.ReturnToStockHome -> scope.launch { returnToStockHome() }
            TvToolsIntent.ArrangeHomeFromPhone -> scope.launch { runPowerLines(ShellRenderer.arrangeHomeLines(), "@arrange_home") }
            TvToolsIntent.ReapplyHome -> scope.launch { keepMi5gHome(reapply = true) }
            is TvToolsIntent.PlayStoreBackground -> scope.launch { runPowerLines(ShellRenderer.playStoreBackgroundLines(event.stop), if (event.stop) "@play_store_bg_stop" else "@play_store_bg_allow") }
            is TvToolsIntent.OpenStorePage -> scope.launch {
                val line = runCatching { ShellRenderer.playStorePageLine(event.pkg) }.getOrNull()
                if (line != null) runPowerLines(listOf(line), "@store_open") else send(PowerToolUpdate(PowerToolStatus.Failed("@store_open")))
            }
            is TvToolsIntent.SendLiveBoard -> scope.launch {
                val line = runCatching { ShellRenderer.liveBoardLine(tv.cleanyour.core.ops.LiveBoard.encode(event.strokes), event.text) }.getOrNull()
                if (line != null) runPowerLines(listOf(line), "@live_board") else send(PowerToolUpdate(PowerToolStatus.Failed("@live_board")))
            }
            TvToolsIntent.CloseLiveBoard -> scope.launch { runPowerLines(listOf(ShellRenderer.liveBoardCloseLine()), "@live_board_close") }
            is TvToolsIntent.MapRemoteKey -> scope.launch {
                mapRemoteKey(event.keyCode, event.targetPkg, event.label)
            }
            is TvToolsIntent.SetForceLandscape -> scope.launch {
                val lines = if (event.landscape) ShellRenderer.forceLandscapeLines() else ShellRenderer.autoRotationLines()
                val label = if (event.landscape) "@landscape" else "@rotation_auto"
                runPowerLines(lines, label)
            }
            TvToolsIntent.StartClockScreensaver -> scope.launch {
                runPowerLines(ShellRenderer.startScreensaverLines(), "@screensaver")
            }
            TvToolsIntent.ApplyQuietNightVolume -> scope.launch {
                runPowerLines(listOf(ShellRenderer.quietNightVolumeLine()), "@quiet_hours")
            }
            TvToolsIntent.SwitchHdmiInput -> scope.launch {
                runPowerLines(ShellRenderer.switchHdmiInputLines(), "@hdmi")
            }
            is TvToolsIntent.SendTvBanner -> {
                val msgText = (event.text ?: before.tvBannerInput).trim()
                if (msgText.isNotEmpty()) scope.launch {
                    val line = runCatching { bannerLine(msgText) }.getOrNull()
                    if (line != null) {
                        runPowerLines(listOf(line), "@banner", clearBanner = true)
                    } else {
                        send(PowerToolUpdate(PowerToolStatus.Failed("@banner")))
                    }
                }
            }
            TvToolsIntent.SendPrayerSettings -> scope.launch { sendPrayerSettings(before.prayer, before.prayerAdhanFile, before.prayerFajrFile) }
            is TvToolsIntent.PickPrayerSound -> effect(ManageEffect.PickPrayerSound(event.fajr))
            is TvToolsIntent.PrayerSoundPicked -> {
                val prev = if (event.fajr) before.prayerFajrFile else before.prayerAdhanFile
                if (prev != null && prev.blob.sha256 != event.file.blob.sha256) scope.launch { attempt { d.blobs.delete(prev.blob.sha256) } }
            }
            is TvToolsIntent.ClearPrayerSound -> {
                val prev = if (event.fajr) before.prayerFajrFile else before.prayerAdhanFile
                if (prev != null) scope.launch { attempt { d.blobs.delete(prev.blob.sha256) } }
            }
            else -> {}
        }
    }

    // Arabic text cannot ride an adb shell line (ASCII only); it goes as hex to the prayer module's banner.
    // Without that module the old notification banner stays the fallback (it keeps only the ASCII part).
    private suspend fun bannerLine(text: String): tv.cleanyour.core.model.ShellLine {
        if (ShellRenderer.isAsciiBanner(text)) return ShellRenderer.tvNotificationBannerLine(text)
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        return if (session != null && installed(session, ShellRenderer.MI5G_PRAYER)) ShellRenderer.arabicBannerLine(text)
        else ShellRenderer.tvNotificationBannerLine(text)
    }

    private suspend fun sendPrayerSettings(settings: PrayerTvSettings, adhanFile: PrayerSoundFile?, fajrFile: PrayerSoundFile?) {
        val label = "@prayer"
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        if (!installed(session, ShellRenderer.MI5G_PRAYER)) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.NO_APK)))
            return
        }
        val blob = d.blobs.putBytes(settings.toJson().toByteArray(Charsets.UTF_8))
        try {
            attempt { TvShellRunner.run(session, ShellRenderer.mkdirRestoreLine()) }
            val pushed = attempt { session.push(blob, ShellRenderer.PRAYER_STAGE) {} }.getOrNull()
            if (pushed == null) {
                send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.INSTALL)))
                return
            }
            // 2.4 M5: the recordings first, so the module finds them when the RELOAD below re-arms it.
            for ((fajr, file) in listOf(false to adhanFile.takeIf { settings.needsAdhanFile }, true to fajrFile.takeIf { settings.needsFajrFile })) {
                if (file == null) continue
                val sent = attempt { session.push(file.blob, ShellRenderer.prayerSoundStage(fajr)) {} }.getOrNull()
                val moved = sent != null && ShellRenderer.prayerSoundLines(fajr).all { line ->
                    attempt { TvShellRunner.run(session, line) }.getOrNull()?.exit == 0
                }
                if (!moved) {
                    send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.INSTALL)))
                    return
                }
            }
            val grants = ShellRenderer.prayerGrantLines().toSet()
            var ok = true
            for (line in ShellRenderer.prayerSettingsLines()) {
                val r = attempt { TvShellRunner.run(session, line) }.getOrNull()
                if ((r == null || r.exit != 0) && line !in grants) ok = false
            }
            if (ok) {
                send(PowerToolUpdate(PowerToolStatus.Done(label)))
                effect(ManageEffect.HapticDouble)
            } else {
                send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.LAUNCH)))
            }
        } finally {
            withContext(NonCancellable) { attempt { d.blobs.delete(blob.sha256) } }
        }
    }

    private suspend fun runPowerLines(
        lines: List<tv.cleanyour.core.model.ShellLine>,
        label: String,
        clearBanner: Boolean = false,
    ) {
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        var anyOk = false
        for (line in lines) {
            val r = attempt { TvShellRunner.run(session, line) }.getOrNull()
            if (r != null && r.exit == 0) anyOk = true
        }
        if (anyOk) {
            send(PowerToolUpdate(PowerToolStatus.Done(label), clearBanner = clearBanner))
            effect(ManageEffect.HapticDouble)
        } else {
            val unreachable = d.access.live(tvId) == null
            send(PowerToolUpdate(PowerToolStatus.Failed(label, if (unreachable) PowerFailStep.UNREACHABLE else null)))
        }
    }

    private suspend fun prayerClipReady(session: tv.cleanyour.core.session.TvSession): Boolean {
        val r = attempt { TvShellRunner.run(session, ShellRenderer.packageDumpLine(tv.cleanyour.core.model.PackageName(ShellRenderer.MI5G_PRAYER))) }.getOrNull()
        return r != null && r.exit == 0 && ShellRenderer.prayerClipReady(r.stdout)
    }

    private suspend fun installed(session: tv.cleanyour.core.session.TvSession, pkg: String): Boolean {
        val r = attempt { TvShellRunner.run(session, ShellRenderer.packagePathLine(pkg)) }.getOrNull()
        return r != null && r.exit == 0 && "package:" in r.stdout
    }

    // Item 25: Home, the remote services and media access for the Mi5G launcher, re-applied on demand.
    // Every step persists across Home presses and reboots (default Home, secure settings, pm state).
    // 2.4: reapply = "Re-apply home screen" (Keep Alive): the same checks, ShellRenderer.reapplyHomeLines instead
    // of the lock, so the stock home is never switched off from here.
    private suspend fun keepMi5gHome(reapply: Boolean = false) {
        val label = if (reapply) "@reapply_home" else "@keep_home"
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        // Without our launcher on the TV nothing may be switched off: the TV would have no Home.
        if (!installed(session, ShellRenderer.MI5G_HOME)) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.NO_APK)))
            return
        }
        val current = attempt { TvShellRunner.run(session, ShellRenderer.getSecureLine("enabled_accessibility_services")) }
            .getOrNull()?.stdout
        val lines = ShellRenderer.putAccessibilityLines(ShellRenderer.mergeAccessibility(current, ShellRenderer.MI5G_ACCESSIBILITY)) +
            if (reapply) ShellRenderer.reapplyHomeLines()
            else ShellRenderer.keepMi5gHomeLines(disableXiaomiHome = ShellRenderer.XIAOMI_HOMES.any { installed(session, it) })
        var ok = true
        for (line in lines) {
            val r = attempt { TvShellRunner.run(session, line) }.getOrNull()
            if (r == null || r.exit != 0) ok = false
        }
        if (ok) {
            send(PowerToolUpdate(PowerToolStatus.Done(label)))
            effect(ManageEffect.HapticDouble)
        } else {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.LAUNCH)))
        }
    }

    // Item 26: back to the TV's own launcher. Re-enables, never uninstalls anything.
    private suspend fun returnToStockHome() {
        val label = "@stock_home"
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        val stock = ShellRenderer.STOCK_HOMES.filter { installed(session, it) }
        if (stock.isEmpty()) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.NO_APK)))
            return
        }
        val current = attempt { TvShellRunner.run(session, ShellRenderer.getSecureLine("enabled_accessibility_services")) }
            .getOrNull()?.stdout
        var homeComponent: String? = null
        for (line in ShellRenderer.returnToStockLines(stock)) {
            val r = attempt { TvShellRunner.run(session, line) }.getOrNull() ?: continue
            r.stdout.lines().map { it.trim() }.lastOrNull { it.startsWith(stock.first() + "/") }?.let { homeComponent = it }
        }
        val home = homeComponent ?: run {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.LAUNCH)))
            return
        }
        val tail = listOf(ShellRenderer.setHomeActivityLine(home)) +
            ShellRenderer.putAccessibilityLines(ShellRenderer.mergeAccessibility(current, emptyList(), ShellRenderer.MI5G_ACCESSIBILITY)) +
            ShellRenderer.startHomeLine()
        var ok = true
        for (line in tail) {
            val r = attempt { TvShellRunner.run(session, line) }.getOrNull()
            if (r == null || r.exit != 0) ok = false
        }
        if (ok) {
            send(PowerToolUpdate(PowerToolStatus.Done(label)))
            effect(ManageEffect.HapticDouble)
        } else {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.LAUNCH)))
        }
    }

    private suspend fun openInDownloader(rawInput: String) {
        val label = "@open:$rawInput"
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val lines = runCatching { ShellRenderer.openInDownloaderLines(rawInput) }.getOrNull()
        if (lines == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label)))
            return
        }
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        // Try Downloader package first; if not installed, open in TV browser
        val r0 = attempt { TvShellRunner.run(session, lines[0]) }.getOrNull()
        val out0 = (r0?.stdout.orEmpty() + "\n" + r0?.stderr.orEmpty())
        if (r0 != null && r0.exit == 0 && "Error:" !in out0 && "unable to resolve" !in out0.lowercase()) {
            send(PowerToolUpdate(PowerToolStatus.Done(label)))
            effect(ManageEffect.HapticDouble)
            return
        }
        val r1 = attempt { TvShellRunner.run(session, lines[1]) }.getOrNull()
        val out1 = (r1?.stdout.orEmpty() + "\n" + r1?.stderr.orEmpty())
        if (r1 != null && r1.exit == 0 && "Error:" !in out1) {
            send(PowerToolUpdate(PowerToolStatus.Done(label)))
            effect(ManageEffect.HapticDouble)
        } else {
            send(PowerToolUpdate(PowerToolStatus.Failed(label)))
        }
    }

    private suspend fun launchOrInstallBundledCard(moduleId: String, pkgStr: String, label: String) {
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        val pkg = runCatching { PackageName(pkgStr) }.getOrNull()
        if (session == null || pkg == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, if (session == null) PowerFailStep.UNREACHABLE else null)))
            return
        }
        val launchLine = ShellRenderer.launchMainActivityLine(pkg)
        val r0 = attempt { TvShellRunner.run(session, launchLine) }.getOrNull()
        val out0 = (r0?.stdout.orEmpty() + "\n" + r0?.stderr.orEmpty())
        if (r0 != null && r0.exit == 0 && "Error:" !in out0 && "does not exist" !in out0) {
            afterBundledLaunch(session, pkgStr)
            send(PowerToolUpdate(PowerToolStatus.Done(label)))
            effect(ManageEffect.HapticDouble)
            return
        }
        // Not installed on TV yet: install from bundled asset and then launch!
        val mod = d.registry.module(moduleId)
        val ver = mod?.versions?.firstOrNull()
        val bundledAssetName = ver?.let { "mod-${it.artifact.sha256.hex.take(40)}.apk" }
        val blob = bundledAssetName?.let { name -> runCatching { d.blobs.bundled(name) }.getOrNull() }
        var installed = false
        var launchOut: String? = null
        if (blob != null) {
            installed = installBlobOnSession(session, blob)
            if (installed) {
                afterBundledLaunch(session, pkgStr)
                val r1 = attempt { TvShellRunner.run(session, launchLine) }.getOrNull()
                launchOut = r1?.let { it.stdout + "\n" + it.stderr }
                if (r1 != null && r1.exit == 0) {
                    send(PowerToolUpdate(PowerToolStatus.Done(label)))
                    effect(ManageEffect.HapticDouble)
                    return
                }
            }
        }
        // 2.0 item 7: say which step failed ("paired but nothing installs") instead of failing silently.
        send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.of(blob != null, installed), launchOut?.trim()?.take(240)?.ifBlank { null })))
    }

    /** Per-app follow-up when a bundled TV app is opened: DNS applies AdGuard; Score (2.4 M6) gets its overlay grants. */
    private suspend fun afterBundledLaunch(session: tv.cleanyour.core.session.TvSession, pkgStr: String) {
        val lines = when (pkgStr) {
            "com.midroid.mi5gtv.dns" -> ShellRenderer.applyAdGuardDnsLines().take(1)
            ShellRenderer.MI5G_SCORE -> ShellRenderer.scoreGrantLines()
            ShellRenderer.MI5G_PHOTOS -> ShellRenderer.photosGrantLines()
            else -> emptyList()
        }
        for (l in lines) attempt { TvShellRunner.run(session, l) }
    }

    private suspend fun installAllMi5gApps() {
        val label = "@install_all"
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        var failed = 0
        var noApk = 0
        var anyInstalled = false
        for ((moduleId, pkg) in MI5G_TV_APPS) {
            if (installed(session, pkg)) continue
            val ver = d.registry.module(moduleId)?.versions?.firstOrNull()
            val blob = ver?.let { v -> runCatching { d.blobs.bundled("mod-${v.artifact.sha256.hex.take(40)}.apk") }.getOrNull() }
            if (blob == null) { noApk++; continue }
            if (!installBlobOnSession(session, blob)) failed++ else anyInstalled = true
        }
        // 2.0.2: TVs that reopen the last app after an install (TCL) were left in the updated app;
        // go back to the TV's Home (the Mi5G launcher where it is the Home app).
        if (anyInstalled) attempt { TvShellRunner.run(session, ShellRenderer.backToHomeLine()) }
        when {
            failed == 0 && noApk == 0 -> { send(PowerToolUpdate(PowerToolStatus.Done(label))); effect(ManageEffect.HapticDouble) }
            failed > 0 -> send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.INSTALL)))
            else -> send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.NO_APK)))
        }
    }

    private suspend fun installBlobOnSession(session: tv.cleanyour.core.session.TvSession, blob: BlobRef): Boolean {
        if ("cmd" in session.identity.features) {
            val outcome = attempt { session.installStream(blob, blob.size) {} }.getOrNull()
            if (outcome is InstallOutcome.Installed) return true
        }
        val remoteApk = RemotePath(RemoteDir.TMP, listOf(blob.sha256.hex.take(40) + ".apk"))
        return try {
            attempt { TvShellRunner.run(session, ShellRenderer.mkdirTmpLine()) }
            val pushed = attempt { session.push(blob, remoteApk) {} }.getOrNull()
            if (pushed == null) return false
            val res = attempt { TvShellRunner.run(session, ShellRenderer.pmInstallLine(remoteApk), timeoutMs = ShellRenderer.T_INSTALL) }.getOrNull()
            val out = (res?.stdout.orEmpty() + "\n" + res?.stderr.orEmpty())
            res != null && res.exit == 0 && "Success" in out
        } finally {
            withContext(NonCancellable) {
                attempt { TvShellRunner.run(session, ShellRenderer.removeTmpLine(remoteApk)) }
            }
        }
    }

    private suspend fun mapRemoteKey(keyCode: Int, targetPkg: String, label: String) {
        send(PowerToolUpdate(PowerToolStatus.Working(label)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label, PowerFailStep.UNREACHABLE)))
            return
        }
        if (!PACKAGE_RE.matches(targetPkg)) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label)))
            return
        }
        val existingBytes = d.snapshots.latest(tvId)?.launcherOverlay
        val baseDoc = existingBytes?.let { (LauncherConfigCodec.decode(it) as? DecodeResult.Ok)?.doc } ?: LauncherConfigDoc()
        val currentKeys = baseDoc.appKeys.orEmpty().toMutableList()
        val relatedCodes = when (keyCode) {
            190 -> listOf(190, 4065)
            191 -> listOf(191, 4062)
            else -> listOf(keyCode)
        }
        currentKeys.removeAll { entry ->
            val prefix = entry.substringBefore(':').trim().toIntOrNull()
            prefix != null && prefix in relatedCodes
        }
        for (c in relatedCodes) {
            currentKeys += "$c:$targetPkg"
        }
        val updatedSettingsKeys = ((baseDoc.settingsKeyKeycodes ?: emptyList()) + 176).distinct()
        val updatedDoc = baseDoc.copy(
            settingsKeyKeycodes = updatedSettingsKeys,
            settingsKeyPanel = true,
            appKeys = currentKeys,
        )
        val encoded = runCatching { d.encoder.encode(updatedDoc) }.getOrNull()
        if (encoded == null) {
            send(PowerToolUpdate(PowerToolStatus.Failed(label)))
            return
        }
        val blob = d.blobs.putBytes(encoded)
        try {
            val ops = d.configTransport.writePlanSteps(blob, null)
            for (op in ops) {
                when (op) {
                    is Op.PushAsset -> attempt { session.push(op.src, op.dest) {} }
                    else -> {
                        val rendered = runCatching { ShellRenderer().render(op) }.getOrNull()
                        if (rendered != null) {
                            for (line in rendered.lines) {
                                attempt { TvShellRunner.run(session, line) }
                            }
                        }
                    }
                }
            }
            if (keyCode == 176) {
                for (l in ShellRenderer.quickSettingsOverlayLines()) {
                    attempt { TvShellRunner.run(session, l) }
                }
            }
            send(PowerToolUpdate(PowerToolStatus.Done(label)))
            effect(ManageEffect.HapticDouble)
        } finally {
            withContext(NonCancellable) {
                attempt { d.blobs.delete(blob.sha256) }
            }
        }
    }

    private suspend fun loadPerformance(liveOnly: Boolean) {
        val session = if (liveOnly) {
            d.access.live(tvId)
        } else {
            (d.access.session(tvId) as? AccessResult.Ok)?.session
        } ?: return
        val memRes = attempt { TvShellRunner.run(session, ShellRenderer.memInfoLine()) }.getOrNull()
        val dfRes = attempt { TvShellRunner.run(session, ShellRenderer.dfDataLine()) }.getOrNull()
        val scaleRes = attempt { TvShellRunner.run(session, ShellRenderer.getWindowAnimationScaleLine()) }.getOrNull()
        val stats = if (memRes != null && memRes.exit == 0 && dfRes != null && dfRes.exit == 0) {
            TvPerformanceStats.parse(memRes.stdout, dfRes.stdout)
        } else {
            null
        }
        val scale = if (scaleRes != null && scaleRes.exit == 0) {
            TvAnimationScale.fromSetting(scaleRes.stdout)
        } else {
            null
        }
        if (stats != null || scale != null) {
            send(PerformanceLoaded(stats, scale))
        }
    }

    private suspend fun runSpeedBoost() {
        send(SpeedBoostUpdate(SpeedBoostStatus.Boosting))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(SpeedBoostUpdate(SpeedBoostStatus.Failed))
            effect(ManageEffect.Snackbar(SnackKind.UNREACHABLE, "", false))
            return
        }
        val trimRes = attempt { TvShellRunner.run(session, ShellRenderer.trimCachesLine()) }.getOrNull()
        if (trimRes == null || trimRes.exit != 0) {
            send(SpeedBoostUpdate(SpeedBoostStatus.Failed))
            return
        }
        val listedRes = attempt { TvShellRunner.run(session, ShellRenderer.listThirdPartyPackagesLine()) }.getOrNull()
        val candidates = LinkedHashSet<PackageName>()
        if (listedRes != null && listedRes.exit == 0) {
            listedRes.stdout.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("package:") }
                .map { it.removePrefix("package:").trim() }
                .filter { PACKAGE_RE.matches(it) }
                .map { PackageName(it) }
                .filter { !ShellRenderer.isForceStopProtected(it) }
                .forEach { candidates += it }
        }
        d.snapshots.latest(tvId)?.packages?.forEach { (pkg, pkgState) ->
            if (!pkgState.system &&
                (pkgState.enabled == EnabledState.ENABLED || pkgState.enabled == EnabledState.DEFAULT) &&
                !ShellRenderer.isForceStopProtected(pkg) &&
                Denylist.staticReason(pkg.value) == null
            ) {
                candidates += pkg
            }
        }
        var stopped = 0
        for (pkg in candidates.take(25)) {
            val line = runCatching { ShellRenderer.forceStopLine(pkg) }.getOrNull() ?: continue
            val r = attempt { TvShellRunner.run(session, line) }.getOrNull()
            if (r != null && r.exit == 0) stopped++
        }
        loadPerformance(liveOnly = true)
        send(SpeedBoostUpdate(SpeedBoostStatus.Boosted(stopped)))
        effect(ManageEffect.HapticDouble)
    }

    private suspend fun applyAnimationScale(scale: TvAnimationScale, fallback: TvAnimationScale) {
        send(AnimationScaleUpdate(scale, AnimationScaleStatus.Applying))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(AnimationScaleUpdate(fallback, AnimationScaleStatus.Failed))
            effect(ManageEffect.Snackbar(SnackKind.UNREACHABLE, "", false))
            return
        }
        val lines = ShellRenderer.setAnimationScaleLines(scale)
        var allOk = true
        for (line in lines) {
            val r = attempt { TvShellRunner.run(session, line) }.getOrNull()
            if (r == null || r.exit != 0) {
                allOk = false
                break
            }
        }
        if (allOk) {
            send(AnimationScaleUpdate(scale, AnimationScaleStatus.Applied(scale)))
            effect(ManageEffect.HapticLight)
        } else {
            send(AnimationScaleUpdate(fallback, AnimationScaleStatus.Failed))
        }
    }

    private suspend fun openUrlOnTv(line: tv.cleanyour.core.model.ShellLine, url: String) {
        send(CastUrlUpdate(CastUrlStatus.Opening))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(CastUrlUpdate(CastUrlStatus.Failed))
            effect(ManageEffect.Snackbar(SnackKind.UNREACHABLE, "", false))
            return
        }
        val res = attempt { TvShellRunner.run(session, line) }.getOrNull()
        val out = (res?.stdout.orEmpty() + "\n" + res?.stderr.orEmpty())
        if (res != null && res.exit == 0 && "Error:" !in out) {
            send(CastUrlUpdate(CastUrlStatus.Opened(url), clearInput = true))
            effect(ManageEffect.HapticDouble)
        } else {
            send(CastUrlUpdate(CastUrlStatus.Failed))
        }
    }

    private suspend fun castMedia(media: TvToolsIntent.MediaPicked) {
        send(CastMediaUpdate(CastMediaStatus.Casting(media.fileName, 0)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            attempt { d.blobs.delete(media.blob.sha256) }
            send(CastMediaUpdate(CastMediaStatus.Failed(media.fileName)))
            effect(ManageEffect.Snackbar(SnackKind.UNREACHABLE, "", false))
            return
        }
        val cleanExt = media.ext.lowercase()
        val staging = RemotePath(RemoteDir.RESTORE, listOf("mi5g_cast.$cleanExt"))
        val total = media.sizeBytes.coerceAtLeast(1L)
        try {
            attempt { TvShellRunner.run(session, ShellRenderer.mkdirRestoreLine()) }
            attempt { TvShellRunner.run(session, ShellRenderer.mkdirDownloadLine()) }
            val pushed = attempt {
                session.push(media.blob, staging) { sent ->
                    val pct = ((sent * 85L) / total).toInt().coerceIn(0, 85)
                    send(CastMediaUpdate(CastMediaStatus.Casting(media.fileName, pct)))
                }
            }.getOrNull()
            if (pushed == null) {
                send(CastMediaUpdate(CastMediaStatus.Failed(media.fileName)))
                return
            }
            send(CastMediaUpdate(CastMediaStatus.Casting(media.fileName, 92)))
            val cpRes = attempt {
                TvShellRunner.run(session, ShellRenderer.copyCastMediaToDownloadLine(staging, cleanExt))
            }.getOrNull()
            if (cpRes == null || cpRes.exit != 0) {
                send(CastMediaUpdate(CastMediaStatus.Failed(media.fileName)))
                return
            }
            val viewRes = attempt {
                TvShellRunner.run(session, ShellRenderer.viewCastMediaLine(cleanExt, media.mimeType))
            }.getOrNull()
            val out = (viewRes?.stdout.orEmpty() + "\n" + viewRes?.stderr.orEmpty())
            if (viewRes != null && viewRes.exit == 0 && "Error:" !in out) {
                send(CastMediaUpdate(CastMediaStatus.CastDone(media.fileName)))
                effect(ManageEffect.HapticDouble)
            } else {
                send(CastMediaUpdate(CastMediaStatus.Failed(media.fileName)))
            }
        } finally {
            withContext(NonCancellable) {
                attempt { TvShellRunner.run(session, ShellRenderer.removeRestoreLine(staging)) }
                attempt { d.blobs.delete(media.blob.sha256) }
            }
        }
    }

    private suspend fun runRemoteLine(line: tv.cleanyour.core.model.ShellLine, clearText: Boolean) =
        runRemoteLines(listOf(line), clearText)

    private suspend fun runRemoteLines(lines: List<tv.cleanyour.core.model.ShellLine>, clearText: Boolean) {
        send(RemoteUpdate(RemoteStatus.Sending))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(RemoteUpdate(RemoteStatus.Failed))
            effect(ManageEffect.Snackbar(SnackKind.UNREACHABLE, "", false))
            return
        }
        var ok = true
        for (line in lines) {
            val res = attempt { TvShellRunner.run(session, line) }.getOrNull()
            if (res == null || res.exit != 0) { ok = false; break }
        }
        if (ok) {
            send(RemoteUpdate(RemoteStatus.Sent, clearText = clearText))
            effect(if (clearText) ManageEffect.HapticDouble else ManageEffect.HapticLight)
        } else {
            send(RemoteUpdate(RemoteStatus.Failed))
        }
    }

    private suspend fun captureScreenshot() {
        send(ScreenshotUpdate(ScreenshotStatus.Capturing))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(ScreenshotUpdate(ScreenshotStatus.Failed))
            effect(ManageEffect.Snackbar(SnackKind.UNREACHABLE, "", false))
            return
        }
        val png = attempt { d.prober.screenshot(session) }.getOrNull()
        if (png != null) {
            send(ScreenshotUpdate(ScreenshotStatus.Captured(png)))
            effect(ManageEffect.HapticDouble)
            effect(ManageEffect.SharePng(png, "mi5g-tv-screenshot-${d.clock.nowMs()}.png"))
        } else {
            send(ScreenshotUpdate(ScreenshotStatus.Failed))
        }
    }

    // M7: Open Shelf is downloaded from its own GitHub release only on the person's tap, checked by
    // ZIP magic bytes and a ~60 MB cap, stored as a blob, then installed by the same path as a
    // picked APK. Nothing is bundled, and nothing happens until this is called.
    private suspend fun installOpenShelf() {
        val name = OpenShelf.FILE_NAME
        val blob = downloadOpenShelf(name)
        if (blob == null) {
            send(SideloadUpdate(SideloadStatus.Failed(name)))
            return
        }
        installApk(SideloadStatus.Ready(name, blob.size, blob))
    }

    private suspend fun downloadOpenShelf(name: String): BlobRef? {
        val response = attempt { d.http.get(OpenShelf.RELEASE_URL, null, null) }.getOrNull() ?: return null
        val body = response.body ?: return null
        if (response.code !in 200..299) {
            body.close()
            return null
        }
        // Refuse a body the server already says is too large before reading it.
        val declaredLen = response.length
        if (declaredLen != null && declaredLen > OpenShelf.MAX_BYTES) {
            body.close()
            return null
        }
        val tmp = runCatching { File.createTempFile("openshelf-", ".apk") }.getOrNull()
        if (tmp == null) {
            body.close()
            return null
        }
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var tooBig = false
            var lastPercent = -1
            body.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        read += n
                        if (read > OpenShelf.MAX_BYTES) {
                            tooBig = true
                            break
                        }
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                        val total = response.length
                        if (total != null && total > 0) {
                            val percent = ((read * 100L) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                send(SideloadUpdate(SideloadStatus.Downloading(name, percent)))
                            }
                        }
                    }
                }
            }
            if (tooBig || !OpenShelf.withinSizeCap(read)) return null
            val header = ByteArray(4)
            val got = tmp.inputStream().use { it.read(header) }
            if (got < 2 || !OpenShelf.hasZipMagic(header)) return null
            val sha = Sha256(digest.digest().joinToString("") { "%02x".format(it) })
            return attempt { d.blobs.put(sha, tmp.inputStream(), read) }.getOrNull()
        } finally {
            tmp.delete()
        }
    }

    private suspend fun installApk(ready: SideloadStatus.Ready) {
        send(SideloadUpdate(SideloadStatus.Installing(ready.fileName, 0)))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(SideloadUpdate(SideloadStatus.Failed(ready.fileName, "UNREACHABLE")))
            return
        }
        d.sessionEnd.touched(tvId)
        val total = ready.sizeBytes.coerceAtLeast(1L)
        try {
            if ("cmd" in session.identity.features) {
                val outcome = attempt {
                    session.installStream(ready.blob, ready.sizeBytes) { sent ->
                        val pct = ((sent * 95L) / total).toInt().coerceIn(0, 95)
                        send(SideloadUpdate(SideloadStatus.Installing(ready.fileName, pct)))
                    }
                }.getOrNull()
                when (outcome) {
                    InstallOutcome.Installed -> {
                        attempt { TvShellRunner.run(session, ShellRenderer.backToHomeLine()) }
                        send(SideloadUpdate(SideloadStatus.Installed(ready.fileName)))
                        effect(ManageEffect.HapticDouble)
                    }
                    is InstallOutcome.Failed -> {
                        send(SideloadUpdate(SideloadStatus.Failed(ready.fileName, outcome.code)))
                    }
                    null -> send(SideloadUpdate(SideloadStatus.Failed(ready.fileName)))
                }
            } else {
                val remoteApk = RemotePath(RemoteDir.TMP, listOf(ready.blob.sha256.hex.take(40) + ".apk"))
                try {
                    attempt { TvShellRunner.run(session, ShellRenderer.mkdirTmpLine()) }
                    val pushed = attempt {
                        session.push(ready.blob, remoteApk) { sent ->
                            val pct = ((sent * 80L) / total).toInt().coerceIn(0, 80)
                            send(SideloadUpdate(SideloadStatus.Installing(ready.fileName, pct)))
                        }
                    }.getOrNull()
                    if (pushed == null) {
                        send(SideloadUpdate(SideloadStatus.Failed(ready.fileName)))
                        return
                    }
                    send(SideloadUpdate(SideloadStatus.Installing(ready.fileName, 90)))
                    val res = attempt {
                        TvShellRunner.run(session, ShellRenderer.pmInstallLine(remoteApk), timeoutMs = ShellRenderer.T_INSTALL)
                    }.getOrNull()
                    val out = (res?.stdout.orEmpty() + "\n" + res?.stderr.orEmpty())
                    if (res != null && res.exit == 0 && "Success" in out) {
                        attempt { TvShellRunner.run(session, ShellRenderer.backToHomeLine()) }
                        send(SideloadUpdate(SideloadStatus.Installed(ready.fileName)))
                        effect(ManageEffect.HapticDouble)
                    } else {
                        val errCode = PmInstallErrors.extractCode(out) ?: out.trim().take(120)
                        send(SideloadUpdate(SideloadStatus.Failed(ready.fileName, errCode.ifBlank { null })))
                    }
                } finally {
                    withContext(NonCancellable) {
                        attempt { TvShellRunner.run(session, ShellRenderer.removeTmpLine(remoteApk)) }
                    }
                }
            }
        } finally {
            withContext(NonCancellable) {
                attempt { d.blobs.delete(ready.blob.sha256) }
            }
        }
    }
}
