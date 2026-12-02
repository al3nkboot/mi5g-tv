// FROZEN INTERFACE (PRODUCT-SPEC section 5.2, after gate R0). Names and signatures are binding;
// a change needs a one-paragraph RFC in the repo and Fable sign-off. Copied verbatim by W1; every
// edit to the copied text is listed in DECISIONS-W1.md. Owner: W1 (vocabulary; W3 renders it).

package tv.cleanyour.core.model

// R0: 1 the vocabulary moved here from :core:ops: :adb:session (RemotePath, BlobRef), :core:probe (ProbeKind),
// :core:planner and :core:backup (Op, Prior, ChangeRecord) and the module index (postInstall) all name these types

enum class RemoteDir(val path: String) { TMP("/data/local/tmp/cleanyourtv"), OVERLAY("/sdcard/Android/data/com.gathin.tvhome/files"), RESTORE("/sdcard/cleanyourtv") }
data class RemotePath(val dir: RemoteDir, val segments: List<String>) {
    init { require(segments.size in 1..3 && segments.all { FILE_NAME_RE.matches(it) && !it.contains("..") }) }   // R0: 3
    val absolute: String get() = dir.path + "/" + segments.joinToString("/") }
data class BlobRef(val sha256: Sha256, val size: Long, val path: String)   // a file in the BlobStore or a bundled asset on the phone, never a TV path
enum class ProbeKind { PROPS, PACKAGES, DISABLED, HOME, HOME_FOCUS, TIF_INPUTS, CEC, SETTINGS, IME, SCREENSAVER, SCREENCAP,
    SHA256_OF_FILE, SHA256_OF_INSTALLED, PACKAGE_DUMP, PERSISTENT, DF_DATA, WATCHDOG_ALIVE, BOOT_ID, BOOT_COMPLETED, LAUNCHER_DIR }
// R0: 3 the one argument a read takes is typed; the renderer refuses a kind and argument that do not pair
// (SETTINGS takes Ns; SHA256_OF_FILE takes Path; SHA256_OF_INSTALLED and PACKAGE_DUMP take Pkg; WATCHDOG_ALIVE takes Token; the rest take none)
sealed interface ReadArg { data class Pkg(val pkg: PackageName) : ReadArg; data class Path(val path: RemotePath) : ReadArg
    data class Token(val token: RunToken) : ReadArg; data class Ns(val ns: SettingsNs) : ReadArg }
enum class InstallFlag { REPLACE }      // renders -r; no other flag exists
// RFC-CURTAIN-1: the stages of the TV curtain and the fixed group vocabulary its words come from.
// No free text reaches the TV; the curtain app carries its own strings for every value here.
enum class CurtainStage { SCAN, RESTORE_SAVED, OFF, GROUP_DONE, INSTALL, INSTALLED, FINALE }
enum class CurtainGroup { NONE, ADVERTS, TRACKING, NOBODY_ASKED, BRAND_EXTRAS, SHOP_DEMO, OTHER }
data class Prior(val packageState: EnabledState? = null, val settingValue: String? = null, val home: Component? = null,
    val overlay: ByteArray? = null, val present: Boolean? = null)

sealed interface Op {
    data class Disable(val pkg: PackageName) : Op
    data class Enable(val pkg: PackageName) : Op
    data class DefaultState(val pkg: PackageName) : Op
    data class Install(val apk: RemotePath, val sha256: Sha256, val pkg: PackageName, val versionCode: Long, val signer: Sha256, val flags: Set<InstallFlag>) : Op   // apk.dir must be TMP
    data class InstallStream(val blob: BlobRef, val sha256: Sha256, val pkg: PackageName, val versionCode: Long, val signer: Sha256) : Op
    data class Uninstall(val pkg: PackageName) : Op
    data class SettingsPut(val key: SettingKey, val value: String?) : Op   // value matches key.valueShape; null renders settings delete
    data class SetHome(val component: Component) : Op
    data class VerifyHome(val expected: Component) : Op
    data class ArmHomeWatchdog(val stock: Component, val seconds: Int, val token: RunToken) : Op   // seconds 30 to 300
    data class ConfirmHome(val token: RunToken) : Op
    data class KillWatchdog(val token: RunToken) : Op
    data object PressHome : Op
    data class Mkdir(val dir: RemoteDir) : Op
    data class MkdirPath(val path: RemotePath) : Op            // RFC-THEMES-1: a theme's wallpapers/ folder
    data class RemoveTree(val path: RemotePath) : Op           // RFC-THEMES-1: rm -rf, the whole collection at once
    data class PushAsset(val src: BlobRef, val dest: RemotePath, val sha256: Sha256) : Op
    data class RemoveFile(val path: RemotePath) : Op
    data class RestartHome(val component: Component) : Op          // am force-stop + am start, two lines, two steps
    data class StartActivity(val component: Component, val wait: Boolean) : Op
    data class Read(val kind: ProbeKind, val arg: ReadArg? = null) : Op   // R0: 3
    data class Settle(val seconds: Int) : Op                        // phone-side sleep, renders no line; 1 to 60
    data object Reboot : Op
    data object DebugOff : Op
    // RFC-CURTAIN-1: one am broadcast to the curtain's receiver. count and total are the switch-offs
    // over the whole plan, groupCount and groupTotal those of `group`; every number is 0 to 999.
    data class CurtainCue(val receiver: Component, val token: RunToken, val stage: CurtainStage, val count: Int, val total: Int,
        val group: CurtainGroup = CurtainGroup.NONE, val groupCount: Int = 0, val groupTotal: Int = 0) : Op }

// RFC-THEMES-1: a theme's picture set as the transport needs it. collection is one file name (as the
// launcher's wallpapers/ expects: letters, digits, dash, dot) to its bytes, and captions is the
// captions.txt the launcher shows under the buttons, built from the theme's own lines.
data class ThemePictures(val collection: List<Pair<String, BlobRef>> = emptyList(), val captions: BlobRef? = null) {
    val isCollection: Boolean get() = collection.isNotEmpty()
}

data class ChangeRecord(val planId: PlanId, val step: Int, val op: Op, val prior: Prior?, val atMs: Long)   // R0: 1 derived from journals, for undo and restore files

enum class TvKeyEvent(val keyCode: Int) {
    DPAD_UP(19),
    DPAD_DOWN(20),
    DPAD_LEFT(21),
    DPAD_RIGHT(22),
    DPAD_CENTER(23),
    BACK(4),
    HOME(3),
    MENU(82),
    PLAY_PAUSE(85),
    VOLUME_UP(24),
    VOLUME_DOWN(25),
    VOLUME_MUTE(164),
    CHANNEL_UP(166), CHANNEL_DOWN(167), SETTINGS(176), POWER(26), SLEEP(223), TV_INPUT(178),
    MEDIA_REWIND(89), MEDIA_FAST_FORWARD(90), DEL(67),
    DIGIT_0(7), DIGIT_1(8), DIGIT_2(9), DIGIT_3(10), DIGIT_4(11), DIGIT_5(12),
    DIGIT_6(13), DIGIT_7(14), DIGIT_8(15), DIGIT_9(16),
}

enum class TvAnimationScale(val scale: String) {
    FAST_0_5X("0.5"),
    OFF_0X("0.0"),
    DEFAULT_1X("1.0");

    companion object {
        fun fromSetting(raw: String?): TvAnimationScale = when (raw?.trim()) {
            "0.5", "0.50", ".5" -> FAST_0_5X
            "0", "0.0", "0.00" -> OFF_0X
            else -> DEFAULT_1X
        }
    }
}
