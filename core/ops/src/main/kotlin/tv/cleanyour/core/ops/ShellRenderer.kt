package tv.cleanyour.core.ops

import tv.cleanyour.core.model.CLASS_RE
import tv.cleanyour.core.model.Component
import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.FILE_NAME_RE
import tv.cleanyour.core.model.InstallFlag
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PACKAGE_RE
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.Prior
import tv.cleanyour.core.model.ProbeKind
import tv.cleanyour.core.model.RUN_TOKEN_RE
import tv.cleanyour.core.model.RawShell
import tv.cleanyour.core.model.ReadArg
import tv.cleanyour.core.model.RemoteDir
import tv.cleanyour.core.model.RemotePath
import tv.cleanyour.core.model.RunToken
import tv.cleanyour.core.model.SHA256_RE
import tv.cleanyour.core.model.SettingKey
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.model.ShellLine
import tv.cleanyour.core.model.TvAnimationScale
import tv.cleanyour.core.model.TvKeyEvent
import java.security.MessageDigest

// The one renderer (SECURITY 3, PRODUCT-SPEC 5.2). An op is a verb with typed arguments; this
// turns it into exactly one argv list of constant words plus validated tokens, quotes every token,
// joins with single spaces and asserts the result (ShellTokens). The only line with more than one
// command is the watchdog template (Watchdog). Verb words are constants in this file, never data.
//
// Every write op carries its verify read and `check` decides from that read's output; an op with
// no verify read is checked against its own output (VerifyHome) or always passes.
@OptIn(RawShell::class)
class ShellRenderer(private val watchdogVariant: WatchdogVariant = WatchdogVariant.NOHUP_SETSID) : OpRenderer {

    override fun render(op: Op): Rendered = try {
        renderOrThrow(op)
    } catch (e: RenderRefused) {
        throw e
    } catch (e: IllegalArgumentException) {
        throw RenderRefused(op, e.message ?: "invalid argument")
    } catch (e: IllegalStateException) {
        throw RenderRefused(op, "renderer assertion failed: " + (e.message ?: "unknown"))
    }

    private fun renderOrThrow(op: Op): Rendered = when (op) {
        is Op.Disable -> Rendered(op, lines(line(PM, "disable-user", USER, "0", writePkg(op.pkg))), null, Privilege.PROFILE_STEP,
            Op.Read(ProbeKind.DISABLED), T_PM, CAP_DEFAULT)
        is Op.Enable -> Rendered(op, lines(line(PM, "enable", USER, "0", pkg(op.pkg))), null, Privilege.PROFILE_STEP,
            Op.Read(ProbeKind.DISABLED), T_PM, CAP_DEFAULT)
        is Op.DefaultState -> Rendered(op, lines(line(PM, "default-state", USER, "0", writePkg(op.pkg))), null, Privilege.PROFILE_STEP,
            Op.Read(ProbeKind.PACKAGE_DUMP, ReadArg.Pkg(op.pkg)), T_PM, CAP_DEFAULT)
        is Op.Install -> {
            writePkg(op.pkg)   // the framework package and the static denylist are never installed over
            require(op.apk.dir == RemoteDir.TMP) { "install source must be under ${RemoteDir.TMP.path}" }
            require(op.apk.segments.last().endsWith(".apk")) { "install source must be an .apk file" }
            require(op.versionCode >= 0) { "versionCode must not be negative" }
            sha(op.sha256); sha(op.signer)
            val argv = mutableListOf(PM, "install")
            if (InstallFlag.REPLACE in op.flags) argv += "-r"
            argv += listOf(USER, "0", op.apk.absolute)
            Rendered(op, lines(line(*argv.toTypedArray())), null, Privilege.COMMUNITY,
                Op.Read(ProbeKind.PACKAGE_DUMP, ReadArg.Pkg(pkgName(op.pkg))), T_INSTALL, CAP_DEFAULT)
        }
        is Op.InstallStream -> {
            writePkg(op.pkg)
            require(op.blob.sha256 == op.sha256) { "blob sha256 differs from the op's sha256" }
            require(op.blob.size in 1..MAX_APK_BYTES) { "apk size must be 1 to $MAX_APK_BYTES bytes" }
            require(op.versionCode >= 0) { "versionCode must not be negative" }
            sha(op.signer)
            Rendered(op, emptyList(), Transfer.StreamInstall(op.blob, op.blob.size), Privilege.COMMUNITY,
                Op.Read(ProbeKind.PACKAGE_DUMP, ReadArg.Pkg(pkgName(op.pkg))), T_INSTALL + op.blob.size / 50, CAP_DEFAULT)
        }
        is Op.Uninstall -> Rendered(op, lines(line(PM, "uninstall", USER, "0", writePkg(op.pkg))), null, Privilege.PROFILE_STEP,
            Op.Read(ProbeKind.PACKAGES), T_PM, CAP_DEFAULT)
        is Op.SettingsPut -> {
            val ns = op.key.ns.name.lowercase()
            val value: String? = op.value
            val argv: List<String> = if (value == null) {
                listOf(SETTINGS, "delete", ns, op.key.key)
            } else {
                require(op.key.valueShape.matches(value)) { "value does not match the shape of ${op.key.key}" }
                listOf(SETTINGS, "put", ns, op.key.key, value)
            }
            val privilege = if (op.key == SettingKey.ADB_ENABLED || op.key == SettingKey.ADB_WIFI_ENABLED) Privilege.SESSION_END else Privilege.PROFILE_STEP
            Rendered(op, lines(line(*argv.toTypedArray())), null, privilege, Op.Read(ProbeKind.SETTINGS, ReadArg.Ns(op.key.ns)), T_DEFAULT, CAP_DEFAULT)
        }
        is Op.SetHome -> Rendered(op, lines(line(CMD, "package", "set-home-activity", USER, "0", comp(op.component))), null,
            Privilege.TAKEOVER, Op.Read(ProbeKind.HOME), T_DEFAULT, CAP_DEFAULT)
        is Op.VerifyHome -> { comp(op.expected); Rendered(op, lines(line(*HOME_ARGV)), null, Privilege.READ, null, T_DEFAULT, CAP_DEFAULT) }
        is Op.ArmHomeWatchdog -> {
            // A token file left by an earlier run of the same plan would defuse this watchdog from
            // the start, so it is removed first (R1); then the template, the one multi-command line.
            val text = Watchdog.render(watchdogVariant, op.stock, op.seconds, op.token)
            Rendered(op, listOf(line("rm", "-f", tokenFile(op.token).absolute), ShellLine(text)), null, Privilege.TAKEOVER,
                Op.Read(ProbeKind.WATCHDOG_ALIVE, ReadArg.Token(op.token)), T_DEFAULT, CAP_DEFAULT)
        }
        is Op.ConfirmHome -> {
            val file = tokenFile(op.token)
            Rendered(op, lines(line("touch", file.absolute)), null, Privilege.TAKEOVER, Op.Read(ProbeKind.SHA256_OF_FILE, ReadArg.Path(file)), T_DEFAULT, CAP_DEFAULT)
        }
        is Op.KillWatchdog -> Rendered(op, lines(line("pkill", "-f", processPattern(op.token))), null, Privilege.TAKEOVER,
            Op.Read(ProbeKind.WATCHDOG_ALIVE, ReadArg.Token(op.token)), T_DEFAULT, CAP_DEFAULT)
        Op.PressHome -> Rendered(op, lines(line("input", "keyevent", "3")), null, Privilege.PROFILE_STEP, null, T_DEFAULT, CAP_DEFAULT)
        is Op.Mkdir -> Rendered(op, lines(line("mkdir", "-p", op.dir.path)), null, Privilege.COMMUNITY, null, T_DEFAULT, CAP_DEFAULT)
        is Op.MkdirPath -> Rendered(op, lines(line("mkdir", "-p", op.path.absolute)), null, Privilege.COMMUNITY, null, T_DEFAULT, CAP_DEFAULT)
        is Op.RemoveTree -> Rendered(op, lines(line("rm", "-rf", op.path.absolute)), null, Privilege.COMMUNITY, null, T_DEFAULT, CAP_DEFAULT)
        is Op.PushAsset -> {
            require(op.src.sha256 == op.sha256) { "blob sha256 differs from the op's sha256" }
            require(op.src.size in 1..MAX_APK_BYTES) { "push size must be 1 to $MAX_APK_BYTES bytes" }
            Rendered(op, emptyList(), Transfer.Push(op.src, op.dest, 0x1A4), Privilege.COMMUNITY,
                Op.Read(ProbeKind.SHA256_OF_FILE, ReadArg.Path(op.dest)), T_PUSH, CAP_DEFAULT)
        }
        is Op.RemoveFile -> Rendered(op, lines(line("rm", "-f", op.path.absolute)), null, Privilege.COMMUNITY,
            Op.Read(ProbeKind.SHA256_OF_FILE, ReadArg.Path(op.path)), T_DEFAULT, CAP_DEFAULT)
        is Op.RestartHome -> Rendered(op,
            listOf(line(AM, "force-stop", pkg(op.component.pkg)), line(AM, "start", "-n", comp(op.component))),
            null, Privilege.COMMUNITY, null, T_DEFAULT, CAP_DEFAULT)
        is Op.StartActivity -> if (op.wait) {
            Rendered(op, lines(line(AM, "start", "-W", "-n", comp(op.component))), null, Privilege.PROFILE_STEP, null, T_START_WAIT, CAP_DEFAULT)
        } else {
            Rendered(op, lines(line(AM, "start", "-n", comp(op.component))), null, Privilege.PROFILE_STEP, null, T_DEFAULT, CAP_DEFAULT)
        }
        is Op.Read -> read(op)
        is Op.Settle -> {
            require(op.seconds in 1..60) { "settle seconds must be 1 to 60" }
            Rendered(op, emptyList(), null, Privilege.READ, null, op.seconds * 1000L, CAP_DEFAULT)
        }
        Op.Reboot -> Rendered(op, lines(line("reboot")), null, Privilege.TAKEOVER, null, T_REBOOT, CAP_DEFAULT)
        Op.DebugOff -> Rendered(op, lines(line(SETTINGS, "put", "global", SettingKey.ADB_ENABLED.key, "0")), null, Privilege.SESSION_END, null, T_DEFAULT, CAP_DEFAULT)
        is Op.CurtainCue -> cue(op)
    }

    // RFC-CURTAIN-1: one am broadcast to the curtain's receiver. The action and every extra name are
    // constants here; the values are the run token, two enum names and four numbers, each checked
    // against its grammar again, so no free text can reach the TV. Only our curtain package is a
    // receiver: a cue can never be aimed at another app.
    private fun cue(op: Op.CurtainCue): Rendered {
        require(op.receiver.pkg.value == CURTAIN_PACKAGE) { "a cue goes to $CURTAIN_PACKAGE only" }
        val receiver = comp(op.receiver)
        val stage = op.stage.name
        val group = op.group.name
        require(CUE_WORD_RE.matches(stage) && CUE_WORD_RE.matches(group)) { "cue stage or group fails ${CUE_WORD_RE.pattern}" }
        val numbers = listOf(op.count, op.total, op.groupCount, op.groupTotal)
        require(numbers.all { it in 0..CUE_MAX }) { "cue counts must be 0 to $CUE_MAX" }
        val argv = listOf(AM, "broadcast", "-n", receiver, "-a", CUE_ACTION,
            ES, "token", token(op.token).value, ES, "stage", stage, ES, "group", group,
            EI, "count", op.count.toString(), EI, "total", op.total.toString(),
            EI, "gcount", op.groupCount.toString(), EI, "gtotal", op.groupTotal.toString(),
            // The receiver runs in the foreground queue, not behind the package broadcasts the
            // switch-offs just sent, so a cue returns quickly (RF-CURTAIN-1 F6).
            RECEIVER_FOREGROUND)
        return Rendered(op, lines(line(*argv.toTypedArray())), null, Privilege.PROFILE_STEP, null, T_DEFAULT, CAP_DEFAULT)
    }

    // R0: 3 the kind and the argument must pair; every command is fixed with at most one token.
    private fun read(op: Op.Read): Rendered {
        val arg = op.arg
        fun none() { require(arg == null) { "${op.kind} takes no argument" } }
        fun pkgArg(): PackageName { require(arg is ReadArg.Pkg) { "${op.kind} takes a package" }; return pkgName(arg.pkg) }
        fun pathArg(): RemotePath { require(arg is ReadArg.Path) { "${op.kind} takes a path" }; return arg.path }
        fun tokenArg(): RunToken { require(arg is ReadArg.Token) { "${op.kind} takes a run token" }; return token(arg.token) }
        fun nsArg(): String { require(arg is ReadArg.Ns) { "${op.kind} takes a settings namespace" }; return arg.ns.name.lowercase() }
        fun r(argv: List<String>, cap: Int = CAP_DEFAULT, timeout: Long = T_DEFAULT, transfer: Transfer? = null) =
            Rendered(op, lines(line(*argv.toTypedArray())), transfer, Privilege.READ, null, timeout, cap)
        return when (op.kind) {
            ProbeKind.PROPS -> { none(); r(listOf("getprop"), CAP_LIST) }
            ProbeKind.PACKAGES -> { none(); r(listOf(PM, "list", "packages", "-f"), CAP_BIG) }
            ProbeKind.DISABLED -> { none(); r(listOf(PM, "list", "packages", "-d"), CAP_LIST) }
            ProbeKind.HOME -> { none(); r(HOME_ARGV.toList()) }
            ProbeKind.HOME_FOCUS -> { none(); r(listOf(DUMPSYS, "activity", "activities"), CAP_DUMP, T_DUMPSYS) }
            ProbeKind.TIF_INPUTS -> { none(); r(listOf(DUMPSYS, "tv_input"), CAP_DUMP, T_DUMPSYS) }
            ProbeKind.CEC -> { none(); r(listOf(DUMPSYS, "hdmi_control"), CAP_DUMP, T_DUMPSYS) }
            ProbeKind.SETTINGS -> r(listOf(SETTINGS, "list", nsArg()), CAP_BIG)
            ProbeKind.IME -> { none(); r(listOf(SETTINGS, "get", "secure", "default_input_method")) }
            ProbeKind.SCREENSAVER -> { none(); r(listOf(SETTINGS, "get", "secure", "screensaver_components")) }
            ProbeKind.SCREENCAP -> { none(); r(listOf("screencap", "-p", SCREEN_PNG.absolute), CAP_DEFAULT, T_DEFAULT, Transfer.Pull(SCREEN_PNG, MAX_PNG_BYTES)) }
            ProbeKind.SHA256_OF_FILE -> r(listOf("sha256sum", pathArg().absolute))
            ProbeKind.SHA256_OF_INSTALLED -> r(listOf(PM, "path", pkgArg().value))   // the prober hashes the printed path (D40 script)
            ProbeKind.PACKAGE_DUMP -> r(listOf(DUMPSYS, "package", pkgArg().value), CAP_DUMP, T_DUMPSYS)
            ProbeKind.PERSISTENT -> { none(); r(listOf(DUMPSYS, "package", "packages"), CAP_BIG, T_DUMPSYS) }
            ProbeKind.DF_DATA -> { none(); r(listOf("df", "/data")) }
            ProbeKind.WATCHDOG_ALIVE -> r(listOf("pgrep", "-f", processPattern(tokenArg())))
            ProbeKind.BOOT_ID -> { none(); r(listOf("cat", "/proc/sys/kernel/random/boot_id")) }
            ProbeKind.BOOT_COMPLETED -> { none(); r(listOf("getprop", "sys.boot_completed")) }
            ProbeKind.LAUNCHER_DIR -> { none(); r(listOf("ls", "-l", RemoteDir.OVERLAY.path)) }
        }
    }

    override fun inverse(op: Op, prior: Prior): Op? = when (op) {
        is Op.Disable -> when (prior.packageState) {
            null, EnabledState.ENABLED -> Op.Enable(op.pkg)
            EnabledState.DEFAULT -> Op.DefaultState(op.pkg)
            EnabledState.DISABLED_USER, EnabledState.DISABLED -> null   // it was off before us
        }
        is Op.Enable -> when (prior.packageState) {
            EnabledState.DISABLED_USER, EnabledState.DISABLED -> Op.Disable(op.pkg)
            EnabledState.DEFAULT -> Op.DefaultState(op.pkg)
            null, EnabledState.ENABLED -> null   // it was on before us
        }
        is Op.DefaultState -> when (prior.packageState) {
            EnabledState.ENABLED -> Op.Enable(op.pkg)
            EnabledState.DISABLED_USER, EnabledState.DISABLED -> Op.Disable(op.pkg)
            null, EnabledState.DEFAULT -> null
        }
        is Op.Install -> if (prior.present == false) Op.Uninstall(op.pkg) else null   // reinstalling the previous APK needs a blob we do not keep in 0.1
        is Op.InstallStream -> if (prior.present == false) Op.Uninstall(op.pkg) else null
        is Op.SettingsPut -> if (op.key == SettingKey.ADB_ENABLED || op.key == SettingKey.ADB_WIFI_ENABLED) null   // never 1 from the app: the user turns debugging on from the TV
            else Op.SettingsPut(op.key, prior.settingValue)
        is Op.SetHome -> prior.home?.let { Op.SetHome(it) }
        is Op.ArmHomeWatchdog -> Op.KillWatchdog(op.token)
        is Op.PushAsset -> if (prior.present == false) Op.RemoveFile(op.dest) else null
        is Op.Uninstall, is Op.RemoveFile, is Op.RestartHome, is Op.StartActivity, is Op.Mkdir, is Op.MkdirPath, is Op.RemoveTree,
        is Op.ConfirmHome, is Op.KillWatchdog, is Op.VerifyHome, is Op.Read, is Op.Settle,
        Op.PressHome, Op.Reboot, Op.DebugOff, is Op.CurtainCue -> null
    }

    override fun check(op: Op, verifyOutput: String, prior: Prior?): VerifyResult {
        val lines = verifyOutput.lines().map { it.trim() }.filter { it.isNotEmpty() }
        fun mismatch(expected: String) = VerifyResult.Mismatch(expected, verifyOutput.take(200))
        return when (op) {
            is Op.Disable -> if (("package:" + op.pkg.value) in lines) VerifyResult.Ok else mismatch("package:${op.pkg.value} listed by pm list packages -d")
            is Op.Enable -> if (("package:" + op.pkg.value) !in lines) VerifyResult.Ok else mismatch("package:${op.pkg.value} not listed by pm list packages -d")
            is Op.DefaultState -> if (PackageDump.enabledSetting(verifyOutput) == 0) VerifyResult.Ok else mismatch("enabled=0 in dumpsys package ${op.pkg.value}")
            is Op.Install -> installed(op.pkg, op.versionCode, verifyOutput)
            is Op.InstallStream -> installed(op.pkg, op.versionCode, verifyOutput)
            is Op.Uninstall -> if (lines.none { it.startsWith("package:") && it.endsWith("=" + op.pkg.value) }) VerifyResult.Ok
                else mismatch("${op.pkg.value} absent from pm list packages -f")
            is Op.SettingsPut -> {
                val prefix = op.key.key + "="
                val found = lines.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
                when {
                    op.value == null && found == null -> VerifyResult.Ok
                    // The verify lines are trimmed, so a value with trailing spaces (a typed device
                    // name, R1 R-12) is compared without them; leading spaces survive the trim.
                    op.value != null && found == op.value?.trimEnd() -> VerifyResult.Ok
                    else -> VerifyResult.Mismatch(prefix + (op.value ?: "<unset>"), found?.let { prefix + it } ?: "<unset>")
                }
            }
            is Op.SetHome -> homeIs(op.component, lines)
            is Op.VerifyHome -> homeIs(op.expected, lines)
            is Op.ArmHomeWatchdog -> if (lines.any { PID_RE.matches(it) }) VerifyResult.Ok else mismatch("a pid from pgrep -f ${processPattern(op.token)}")
            is Op.KillWatchdog -> if (lines.none { PID_RE.matches(it) }) VerifyResult.Ok else mismatch("no pid from pgrep -f ${processPattern(op.token)}")
            is Op.ConfirmHome -> if (lines.any { it.startsWith(EMPTY_FILE_SHA256) }) VerifyResult.Ok else mismatch("$EMPTY_FILE_SHA256 (empty token file)")
            is Op.PushAsset -> if (lines.any { it.substringBefore(' ') == op.sha256.hex }) VerifyResult.Ok else mismatch(op.sha256.hex)
            is Op.RemoveFile -> if (lines.none { SHA256_RE.matches(it.substringBefore(' ')) }) VerifyResult.Ok else mismatch("no hash (file removed)")
            // `am start -W` (launcher v2.4.0's precondition, build-and-install.sh): the activity came
            // up only when it says "Status: ok" and no line starts with Error; some builds answer
            // "Status: ok" for a task merely brought to the front, so both halves count.
            is Op.StartActivity -> if (!op.wait || ("Status: ok" in lines && lines.none { it.startsWith("Error") })) VerifyResult.Ok
                else mismatch("Status: ok and no Error from am start -W")
            is Op.Mkdir, is Op.MkdirPath, is Op.RemoveTree, is Op.RestartHome, is Op.Read, is Op.Settle,
            Op.PressHome, Op.Reboot, Op.DebugOff, is Op.CurtainCue -> VerifyResult.Ok
        }
    }

    private fun installed(pkg: PackageName, versionCode: Long, dump: String): VerifyResult {
        val found = PackageDump.versionCode(dump)
        return if (PackageDump.exists(pkg, dump) && found == versionCode) VerifyResult.Ok
        else VerifyResult.Mismatch("Package [${pkg.value}] with versionCode=$versionCode", found?.let { "versionCode=$it" } ?: "not installed")
    }

    private fun homeIs(expected: Component, lines: List<String>): VerifyResult {
        val last = lines.lastOrNull()
        return if (last == expected.flat) VerifyResult.Ok else VerifyResult.Mismatch(expected.flat, last ?: "<no output>")
    }

    // R0: 5, PRODUCT-SPEC 5.2: every rendered line then "\n"; a transfer as one "sync:" line.
    override fun planHash(rendered: List<Rendered>): Sha256 {
        val sb = StringBuilder()
        for (r in rendered) {
            r.lines.forEach { sb.append(it.text).append('\n') }
            when (val t = r.transfer) {
                is Transfer.Push -> sb.append("sync:").append(t.dest.absolute).append(' ').append(t.src.sha256.hex).append('\n')
                is Transfer.Pull -> sb.append("sync:").append(t.src.absolute).append(' ').append(t.maxBytes).append('\n')
                is Transfer.StreamInstall -> sb.append("sync:").append(t.src.path).append(' ').append(t.size).append('\n')
                null -> {}
            }
        }
        return sha256Of(sb.toString().encodeToByteArray())
    }

    // Argument re-validation (belt and braces: the value classes already did it).
    private fun pkgName(p: PackageName): PackageName {
        require(p.value.length <= 255 && (PACKAGE_RE.matches(p.value) || p.value == Denylist.FRAMEWORK)) { "package name fails PACKAGE_RE" }
        return p
    }
    private fun pkg(p: PackageName): String {
        pkgName(p)
        require(p.value != Denylist.FRAMEWORK) { "the framework package is never a target" }
        return p.value
    }
    // Disable, DefaultState, Uninstall and the installs: the static denylist is refused here as well
    // as in the planner and the executor.
    private fun writePkg(p: PackageName): String {
        val v = pkg(p)
        val reason = Denylist.staticReason(v)
        require(reason == null) { "protected package $v: $reason" }
        return v
    }
    private fun comp(c: Component): String {
        pkg(c.pkg)
        require(CLASS_RE.matches(c.cls) && c.flat.length <= 300) { "component class fails CLASS_RE" }
        return c.flat
    }
    private fun sha(s: Sha256) { require(SHA256_RE.matches(s.hex)) { "sha256 fails SHA256_RE" } }
    private fun token(t: RunToken): RunToken { require(RUN_TOKEN_RE.matches(t.value)) { "run token fails RUN_TOKEN_RE" }; return t }
    private fun processPattern(t: RunToken): String = Watchdog.processPattern(token(t))
    private fun tokenFile(t: RunToken): RemotePath = RemotePath(RemoteDir.TMP, listOf(Watchdog.tokenFileName(token(t))))

    private fun line(vararg argv: String): ShellLine = ShellLine(ShellTokens.line(argv.toList()))
    private fun lines(vararg l: ShellLine): List<ShellLine> = l.toList()

    companion object {
        private const val PM = "pm"
        private const val CMD = "cmd"
        private const val AM = "am"
        private const val SETTINGS = "settings"
        private const val DUMPSYS = "dumpsys"
        private const val USER = "--user"
        private val HOME_ARGV = arrayOf(CMD, "package", "resolve-activity", "--brief", "-c", "android.intent.category.HOME", "-a", "android.intent.action.MAIN")
        private val SCREEN_PNG = RemotePath(RemoteDir.TMP, listOf("screen.png"))
        private val PID_RE = Regex("^[0-9]{1,10}$")
        // RFC-CURTAIN-1: the curtain's package, its cue action and the extra flags of am.
        const val CURTAIN_PACKAGE = "tv.cleanyour.curtain"
        const val CUE_ACTION = "tv.cleanyour.curtain.CUE"
        const val CUE_MAX = 999
        private const val ES = "--es"
        private const val EI = "--ei"
        private const val RECEIVER_FOREGROUND = "--receiver-foreground"
        private val CUE_WORD_RE = Regex("^[A-Z_]{1,16}$")
        const val EMPTY_FILE_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

        // Timeouts (SECURITY 3.5, ARCHITECTURE 3.3) and output caps (SECURITY 3.5, ARCHITECTURE 3.7).
        const val T_DEFAULT = 30_000L
        const val T_PM = 30_000L
        const val T_DUMPSYS = 45_000L   // 2.0.1: slow 1 GB SDK 28 boxes (GAORUI m7332)
        const val T_INSTALL = 120_000L
        const val T_START_WAIT = 180_000L
        const val T_PUSH = 600_000L
        const val T_REBOOT = 300_000L
        const val CAP_DEFAULT = 64 * 1024
        const val CAP_LIST = 256 * 1024
        const val CAP_DUMP = 1024 * 1024
        const val CAP_BIG = 4 * 1024 * 1024
        const val MAX_APK_BYTES = 200L * 1024 * 1024
        const val MAX_PNG_BYTES = 2L * 1024 * 1024

        const val MAX_INPUT_TEXT_LEN = 500

        fun sha256Of(bytes: ByteArray): Sha256 =
            Sha256(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })

        fun keyEventLine(key: TvKeyEvent): ShellLine =
            ShellLine(ShellTokens.line(listOf("input", "keyevent", key.keyCode.toString())))

        // Mouse mode on the phone trackpad: the same `input` tool with the mouse source, so the TV
        // shows/moves a pointer and browsers and other non-remote apps get real clicks and drags.
        // Coordinates are TV pixels, already clamped to the display by the caller; re-checked here
        // so no caller can render an out-of-range or negative token.
        private fun mouseLine(vararg argv: String): ShellLine =
            ShellLine(ShellTokens.line(listOf("input", "mouse") + argv.toList()))

        private fun mouseCoord(value: Int): String {
            require(value in 0..MAX_MOUSE_COORD) { "mouse coordinate out of range" }
            return value.toString()
        }

        fun mouseMoveLine(x: Int, y: Int): ShellLine =
            mouseLine("motionevent", "MOVE", mouseCoord(x), mouseCoord(y))

        fun mouseTapLine(x: Int, y: Int): ShellLine =
            mouseLine("tap", mouseCoord(x), mouseCoord(y))

        // One injection for the whole drag: separate DOWN/MOVE/UP shell calls would each be a new
        // `input` process and can lose the pressed-button state between them.
        fun mouseDragLine(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int): ShellLine {
            require(durationMs in 100..5_000) { "mouse drag duration out of range" }
            return mouseLine("draganddrop", mouseCoord(x1), mouseCoord(y1), mouseCoord(x2), mouseCoord(y2), durationMs.toString())
        }

        // A press-and-hold that never moved: a same-point swipe held long enough to be a long press.
        fun mouseLongPressLine(x: Int, y: Int): ShellLine =
            mouseLine("swipe", mouseCoord(x), mouseCoord(y), mouseCoord(x), mouseCoord(y), "600")

        fun displaySizeLine(): ShellLine = ShellLine(ShellTokens.line(listOf("wm", "size")))

        // `wm size` prints "Physical size: 1920x1080" and, when overridden, "Override size: WxH"
        // after it; the override is the size input coordinates actually use, so the last sane
        // match wins. Returns null on anything unparseable or implausible for a TV display.
        fun parseDisplaySize(output: String): Pair<Int, Int>? =
            Regex("""(\d{3,5})x(\d{3,5})""").findAll(output)
                .mapNotNull { m ->
                    val w = m.groupValues[1].toIntOrNull(); val h = m.groupValues[2].toIntOrNull()
                    if (w != null && h != null && w in 320..MAX_MOUSE_COORD && h in 240..MAX_MOUSE_COORD) w to h else null
                }.lastOrNull()

        const val MAX_MOUSE_COORD = 16_384

        fun openSettingsLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.settings.SETTINGS")))

        fun escapeInputText(raw: String): String {
            val trimmed = raw.trim('\r', '\n')
            require(trimmed.isNotBlank() && trimmed.length <= MAX_INPUT_TEXT_LEN) { "input text must be 1 to $MAX_INPUT_TEXT_LEN characters" }
            val sb = StringBuilder()
            for (c in trimmed) {
                when {
                    c == ' ' || c == '\t' -> sb.append("%s")
                    c == '\'' -> {}
                    c in '!'..'~' -> sb.append(c)
                    else -> {}
                }
            }
            val token = sb.toString()
            require(token.isNotEmpty() && ShellTokens.isSafeToken(token)) { "input text has no printable ASCII characters" }
            return token
        }

        fun inputTextLine(raw: String): ShellLine =
            ShellLine(ShellTokens.line(listOf("input", "text", escapeInputText(raw))))

        // `input text` types only the ASCII keymap, so Arabic (and any non-ASCII) typed on the
        // phone remote cannot ride it. Such text goes whole through the TV clipboard instead:
        // UTF-8 hex (shell lines stay printable ASCII) to the prayer module's DUMP-guarded
        // ClipReceiver, which sets the clipboard, then KEYCODE_PASTE into the focused field.
        // Mixed Arabic/English keeps its order, spaces and apostrophes this way.
        fun needsClipboardText(raw: String): Boolean = raw.trim('\r', '\n').any { it.code > 127 }

        fun clipboardTextLines(raw: String): List<ShellLine> {
            val trimmed = raw.trim('\r', '\n')
            require(trimmed.isNotBlank() && trimmed.length <= MAX_INPUT_TEXT_LEN) { "input text must be 1 to $MAX_INPUT_TEXT_LEN characters" }
            return listOf(
                ShellLine(ShellTokens.line(listOf(AM, "broadcast", "-a", "$MI5G_PRAYER.CLIP", "-p", MI5G_PRAYER, ES, "hex", utf8Hex(trimmed), RECEIVER_FOREGROUND))),
                ShellLine(ShellTokens.line(listOf("input", "keyevent", KEYCODE_PASTE.toString()))),
            )
        }

        const val KEYCODE_PASTE = 279

        // ClipReceiver arrived in prayer module 2.3.1; an older module would silently drop the
        // broadcast and the paste would insert whatever the clipboard already held.
        const val MIN_CLIP_PRAYER_VERSION_CODE = 9L
        fun prayerClipReady(dumpsysPackageOutput: String): Boolean =
            (PackageDump.versionCode(dumpsysPackageOutput) ?: 0L) >= MIN_CLIP_PRAYER_VERSION_CODE

        private fun utf8Hex(text: String): String =
            text.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it.toInt() and 0xff) }

        fun launchPackageLine(pkg: String): ShellLine {
            require(PACKAGE_RE.matches(pkg)) { "invalid package name" }
            return ShellLine(ShellTokens.line(listOf("monkey", "-p", pkg, "-c", "android.intent.category.LEANBACK_LAUNCHER", "1")))
        }

        fun parsePackageList(output: String): List<String> = output.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { PACKAGE_RE.matches(it) }
            .distinct().toList()

        fun mkdirTmpLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf("mkdir", "-p", RemoteDir.TMP.path)))

        fun pmInstallLine(apk: RemotePath): ShellLine {
            require(apk.dir == RemoteDir.TMP && apk.segments.last().endsWith(".apk")) { "apk must be in ${RemoteDir.TMP.path}" }
            return ShellLine(ShellTokens.line(listOf(PM, "install", "-r", USER, "0", apk.absolute)))
        }

        fun removeTmpLine(apk: RemotePath): ShellLine {
            require(apk.dir == RemoteDir.TMP) { "path must be in ${RemoteDir.TMP.path}" }
            return ShellLine(ShellTokens.line(listOf("rm", "-f", apk.absolute)))
        }

        fun applyAdGuardDnsLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(PM, "grant", "com.midroid.mi5gtv.dns", "android.permission.WRITE_SECURE_SETTINGS"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "private_dns_mode", "hostname"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "private_dns_specifier", "dns.adguard-dns.com"))),
        )

        // 1.6 item 7: family DNS chosen by the port 853 check. Encrypted = DoT to the family host;
        // safe = private DNS off, so a router that blocks 853 never cuts the TV's internet.
        fun familyDnsLines(encrypted: Boolean): List<ShellLine> = if (encrypted) listOf(
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "private_dns_mode", "hostname"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "private_dns_specifier", "family.adguard-dns.com"))),
        ) else listOf(
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "private_dns_mode", "off"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "delete", "global", "private_dns_specifier"))),
        )

        // 2.0 item 12: the DNS module keeps WRITE_SECURE_SETTINGS only while its feature is on.
        fun revokeDnsSecureSettingsLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(PM, "revoke", "com.midroid.mi5gtv.dns", "android.permission.WRITE_SECURE_SETTINGS")))

        fun resetPrivateDnsLines(): List<ShellLine> = listOf(
            revokeDnsSecureSettingsLine(),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "private_dns_mode", "opportunistic"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "delete", "global", "private_dns_specifier"))),
        )

        fun launchMainActivityLine(pkg: PackageName): ShellLine {
            val comp = Component(pkg, ".MainActivity")
            return ShellLine(ShellTokens.line(listOf(AM, "start", "-n", comp.flat)))
        }

        const val MAX_URL_LEN = 2048
        const val MAX_CAST_BYTES = 200L * 1024 * 1024
        private val CAST_EXT_RE = Regex("^[a-z0-9]{2,5}$")
        private val CAST_MIME_RE = Regex("^(image|video)/[a-z0-9.+_-]{1,32}$")
        private val REMOTE_APK_PATH_RE = Regex("^/[A-Za-z0-9._/+~=-]{4,512}\\.apk$")

        fun memInfoLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf("cat", "/proc/meminfo")))

        fun dfDataLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf("df", "-k", "/data")))

        fun trimCachesLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(PM, "trim-caches", "999999999G")))

        fun listThirdPartyPackagesLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(PM, "list", "packages", "-3")))

        fun listDisabledPackagesLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(PM, "list", "packages", "-d")))

        // Privacy audit (read-only): one package's dump, for its granted runtime permissions.
        fun packageDumpLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && pkg.value != Denylist.FRAMEWORK) { "invalid package ${pkg.value}" }
            return ShellLine(ShellTokens.line(listOf(DUMPSYS, "package", pkg.value)))
        }

        fun getWindowAnimationScaleLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(SETTINGS, "get", "global", "window_animation_scale")))

        fun setAnimationScaleLines(scale: TvAnimationScale): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "window_animation_scale", scale.scale))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "transition_animation_scale", scale.scale))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "global", "animator_duration_scale", scale.scale))),
        )

        fun isForceStopProtected(pkg: PackageName): Boolean {
            val v = pkg.value
            if (v == Denylist.FRAMEWORK || v == "com.gathin.tvhome" || v == CURTAIN_PACKAGE) return true
            if (v.startsWith("com.midroid.mi5gtv.")) return true
            if (Denylist.exact.containsKey(v) || v in Denylist.setupWizards) return true
            if (Denylist.prefixes.keys.any { v.startsWith(it) }) return true
            return false
        }

        fun forceStopLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && !isForceStopProtected(pkg)) { "cannot force-stop protected package ${pkg.value}" }
            return ShellLine(ShellTokens.line(listOf(AM, "force-stop", pkg.value)))
        }

        fun openUrlOnTvLine(rawUrl: String): ShellLine {
            val trimmed = rawUrl.trim()
            require(
                trimmed.isNotEmpty() &&
                    trimmed.length <= MAX_URL_LEN &&
                    (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) &&
                    ' ' !in trimmed &&
                    '\t' !in trimmed &&
                    ShellTokens.isSafeToken(trimmed),
            ) { "URL must be a valid http:// or https:// address" }
            return ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.intent.action.VIEW", "-d", trimmed)))
        }

        fun mkdirRestoreLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf("mkdir", "-p", RemoteDir.RESTORE.path)))

        fun mkdirDownloadLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf("mkdir", "-p", "/sdcard/Download")))

        fun copyCastMediaToDownloadLine(src: RemotePath, ext: String): ShellLine {
            val cleanExt = ext.lowercase()
            require(src.dir == RemoteDir.RESTORE && CAST_EXT_RE.matches(cleanExt)) { "invalid cast media source or extension" }
            return ShellLine(ShellTokens.line(listOf("cp", src.absolute, "/sdcard/Download/mi5g_cast.$cleanExt")))
        }

        fun removeRestoreLine(path: RemotePath): ShellLine {
            require(path.dir == RemoteDir.RESTORE) { "path must be in ${RemoteDir.RESTORE.path}" }
            return ShellLine(ShellTokens.line(listOf("rm", "-f", path.absolute)))
        }

        fun viewCastMediaLine(ext: String, mimeType: String): ShellLine {
            val cleanExt = ext.lowercase()
            val cleanMime = mimeType.lowercase()
            require(CAST_EXT_RE.matches(cleanExt) && CAST_MIME_RE.matches(cleanMime)) { "invalid cast media extension or mimeType" }
            return ShellLine(
                ShellTokens.line(
                    listOf(
                        AM,
                        "start",
                        "-a",
                        "android.intent.action.VIEW",
                        "-d",
                        "file:///sdcard/Download/mi5g_cast.$cleanExt",
                        "-t",
                        cleanMime,
                    ),
                ),
            )
        }

        fun launchPackageLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && pkg.value != Denylist.FRAMEWORK) { "invalid package ${pkg.value}" }
            return ShellLine(ShellTokens.line(listOf("monkey", "-p", pkg.value, "-c", "android.intent.category.LAUNCHER", "1")))
        }

        fun clearPackageDataLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && !isForceStopProtected(pkg) && Denylist.staticReason(pkg.value) == null) {
                "cannot clear data of protected package ${pkg.value}"
            }
            return ShellLine(ShellTokens.line(listOf(PM, "clear", USER, "0", pkg.value)))
        }

        fun uninstallUserPackageLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && !isForceStopProtected(pkg) && Denylist.staticReason(pkg.value) == null) {
                "cannot uninstall protected package ${pkg.value}"
            }
            return ShellLine(ShellTokens.line(listOf(PM, "uninstall", USER, "0", pkg.value)))
        }

        fun pmPathLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && pkg.value != Denylist.FRAMEWORK) { "invalid package ${pkg.value}" }
            return ShellLine(ShellTokens.line(listOf(PM, "path", pkg.value)))
        }

        fun parsePmPathOutput(stdout: String): String? {
            val candidates = stdout.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("package:") }
                .map { it.removePrefix("package:").trim() }
                .filter { REMOTE_APK_PATH_RE.matches(it) && !it.contains("..") && ShellTokens.isSafeToken(it) }
                .toList()
            return candidates.firstOrNull { it.endsWith("/base.apk") } ?: candidates.firstOrNull()
        }

        fun copyRemoteApkToTmpLine(remoteApkPath: String, dest: RemotePath): ShellLine {
            require(
                REMOTE_APK_PATH_RE.matches(remoteApkPath) &&
                    !remoteApkPath.contains("..") &&
                    dest.dir == RemoteDir.TMP &&
                    dest.segments.last().endsWith(".apk"),
            ) { "invalid remote APK path or destination" }
            return ShellLine(ShellTokens.line(listOf("cp", remoteApkPath, dest.absolute)))
        }

        fun catRemoteApkLine(remoteApkPath: String): ShellLine {
            require(REMOTE_APK_PATH_RE.matches(remoteApkPath) && !remoteApkPath.contains("..")) { "invalid remote APK path" }
            return ShellLine(ShellTokens.line(listOf("cat", remoteApkPath)))
        }

        fun listSystemPackagesLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(PM, "list", "packages", "-s")))

        fun launchLeanbackPackageLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && pkg.value != Denylist.FRAMEWORK) { "invalid package ${pkg.value}" }
            return ShellLine(ShellTokens.line(listOf("monkey", "-p", pkg.value, "-c", "android.intent.category.LEANBACK_LAUNCHER", "1")))
        }

        fun restrictBackgroundLines(pkg: PackageName): List<ShellLine> {
            require(PACKAGE_RE.matches(pkg.value) && !isForceStopProtected(pkg)) {
                "cannot restrict background of protected package ${pkg.value}"
            }
            return listOf(
                ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", pkg.value, "RUN_IN_BACKGROUND", "ignore"))),
                ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", pkg.value, "WAKE_LOCK", "ignore"))),
                ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", pkg.value, "RUN_ANY_IN_BACKGROUND", "ignore"))),
            )
        }

        fun disableUserPackageLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && !isForceStopProtected(pkg) && Denylist.staticReason(pkg.value) == null) {
                "cannot disable protected package ${pkg.value}"
            }
            return ShellLine(ShellTokens.line(listOf(PM, "disable-user", USER, "0", pkg.value)))
        }

        fun enableUserPackageLines(pkg: PackageName): List<ShellLine> {
            require(PACKAGE_RE.matches(pkg.value) && pkg.value != Denylist.FRAMEWORK) { "invalid package ${pkg.value}" }
            return listOf(
                ShellLine(ShellTokens.line(listOf(CMD, "package", "install-existing", pkg.value))),
                ShellLine(ShellTokens.line(listOf(PM, "enable", USER, "0", pkg.value))),
            )
        }

        fun uninstallKeepDataUserPackageLine(pkg: PackageName): ShellLine {
            require(PACKAGE_RE.matches(pkg.value) && !isForceStopProtected(pkg) && Denylist.staticReason(pkg.value) == null) {
                "cannot uninstall protected package ${pkg.value}"
            }
            return ShellLine(ShellTokens.line(listOf(PM, "uninstall", "-k", USER, "0", pkg.value)))
        }

        fun forceLandscapeLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "system", "accelerometer_rotation", "0"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "system", "user_rotation", "1"))),
            ShellLine(ShellTokens.line(listOf("wm", "set-fix-to-user-rotation", "enabled"))),
        )

        fun autoRotationLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf("wm", "set-fix-to-user-rotation", "default"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "system", "user_rotation", "0"))),
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "system", "accelerometer_rotation", "1"))),
        )

        fun startScreensaverLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "secure", "screensaver_enabled", "1"))),
            ShellLine(ShellTokens.line(listOf(CMD, "dreams", "start-dreaming"))),
        )

        // 2.0.2: back to the TV's Home after Mi5G installed or updated something. TCL sets reopen the
        // last app; the HOME intent resolves to the default Home (the Mi5G launcher once it is set).
        fun backToHomeLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(AM, "start", "-n", "com.gathin.tvhome/.MainActivity")))

        fun quietNightVolumeLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(CMD, "media_session", "volume", "--show", "--set", "7")))

        fun switchHdmiInputLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "com.android.tv.action.VIEW_INPUTS"))),
            ShellLine(ShellTokens.line(listOf("input", "keyevent", "178"))),
        )

        fun quickSettingsOverlayLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf("input", "keyevent", "176"))),
            ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.settings.SETTINGS"))),
        )

        // ---- Mi5G 2.0 home lock (item 25) and safe return (item 26) ----------------------------------
        const val MI5G_HOME = "com.gathin.tvhome"
        const val MI5G_HOME_ACTIVITY = "com.gathin.tvhome/.MainActivity"
        val MI5G_ACCESSIBILITY = listOf("com.gathin.tvhome/.HomeKeyService", "com.gathin.tvhome/.InputKeyService")
        const val MI5G_MEDIA_LISTENER = "com.gathin.tvhome/com.gathin.tvhome.MediaListener"
        // Stock homes the lock may switch off and the safe return switches back on (never uninstalled).
        val XIAOMI_HOMES = listOf("com.mitv.tvhome", "com.mitv.tvhome.atv")
        val STOCK_HOMES = listOf(
            "com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher", "com.mitv.tvhome", "com.mitv.tvhome.atv",
        )

        /** The `settings get` value with [add] present once and [remove] gone; order kept. */
        fun mergeAccessibility(current: String?, add: List<String>, remove: List<String> = emptyList()): String {
            val have = current.orEmpty().trim().takeUnless { it == "null" }.orEmpty()
                .split(':').map { it.trim() }.filter { it.isNotEmpty() }
            val kept = have.filter { it !in remove && it !in add }
            return (kept + add).joinToString(":")
        }

        fun getSecureLine(key: String): ShellLine {
            require(key.matches(Regex("[a-z_]{1,64}"))) { "invalid key" }
            return ShellLine(ShellTokens.line(listOf(SETTINGS, "get", "secure", key)))
        }

        fun putAccessibilityLines(value: String): List<ShellLine> {
            require(value.isEmpty() || value.split(':').all { it.matches(Regex("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")) }) { "invalid services" }
            val put = if (value.isEmpty()) listOf(SETTINGS, "delete", "secure", "enabled_accessibility_services")
            else listOf(SETTINGS, "put", "secure", "enabled_accessibility_services", value)
            return listOfNotNull(
                ShellLine(ShellTokens.line(put)),
                if (value.isEmpty()) null else ShellLine(ShellTokens.line(listOf(SETTINGS, "put", "secure", "accessibility_enabled", "1"))),
            )
        }

        fun packagePathLine(pkg: String): ShellLine {
            require(PACKAGE_RE.matches(pkg)) { "invalid package $pkg" }
            return ShellLine(ShellTokens.line(listOf(PM, "path", pkg)))
        }

        /** Lock Home to Mi5G; only run after the launcher is confirmed installed. */
        fun keepMi5gHomeLines(disableXiaomiHome: Boolean): List<ShellLine> = buildList {
            add(ShellLine(ShellTokens.line(listOf(CMD, "package", "set-home-activity", MI5G_HOME_ACTIVITY))))
            add(ShellLine(ShellTokens.line(listOf(CMD, "notification", "allow_listener", MI5G_MEDIA_LISTENER))))
            add(ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", MI5G_HOME, "RUN_IN_BACKGROUND", "allow"))))
            add(ShellLine(ShellTokens.line(listOf(CMD, "deviceidle", "whitelist", "+$MI5G_HOME"))))
            // PatchWall takes Home back at boot on Xiaomi TVs; pm enable (safe return) undoes this.
            if (disableXiaomiHome) for (p in XIAOMI_HOMES) add(ShellLine(ShellTokens.line(listOf(PM, "disable-user", USER, "0", p))))
            add(ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME", "-n", MI5G_HOME_ACTIVITY))))
        }

        /** Back to the TV's own launcher: re-enable it, make it Home, drop our services. Never uninstalls. */
        fun returnToStockLines(installedStock: List<String>): List<ShellLine> = buildList {
            for (p in installedStock) {
                require(p in STOCK_HOMES) { "not a stock home $p" }
                add(ShellLine(ShellTokens.line(listOf(PM, "enable", USER, "0", p))))
            }
            add(ShellLine(ShellTokens.line(listOf(CMD, "notification", "disallow_listener", MI5G_MEDIA_LISTENER))))
            add(ShellLine(ShellTokens.line(listOf(CMD, "deviceidle", "whitelist", "-$MI5G_HOME"))))
            // 2.4: revoke WRITE_SECURE_SETTINGS from launcher on return to stock (M1 item 7)
            add(revokeHomeSecureSettingsLine())
            installedStock.firstOrNull()?.let {
                add(ShellLine(ShellTokens.line(listOf(CMD, "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME", it))))
            }
        }

        fun setHomeActivityLine(component: String): ShellLine {
            require(component.matches(Regex("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+"))) { "invalid component" }
            return ShellLine(ShellTokens.line(listOf(CMD, "package", "set-home-activity", component)))
        }

        // ---- Mi5G 2.0 M3: مواقيتي on the TV (item 27) and Arabic banners -------------------------------
        const val MI5G_PRAYER = "com.midroid.mi5gtv.prayer"
        const val MI5G_PRAYER_FILES = "/sdcard/Android/data/$MI5G_PRAYER/files"
        val PRAYER_STAGE = RemotePath(RemoteDir.RESTORE, listOf("mi5g_prayer.json"))

        // Shell lines are ASCII only, so Arabic text travels as UTF-8 hex to the prayer module's
        // DUMP-guarded BannerReceiver, which shows it as a Mi5G pill over any app.
        fun arabicBannerLine(rawMessage: String): ShellLine {
            val clean = rawMessage.trim().filter { !it.isISOControl() }.take(160)
            require(clean.isNotEmpty()) { "empty banner" }
            val hex = utf8Hex(clean)
            return ShellLine(ShellTokens.line(listOf(AM, "broadcast", "-a", "$MI5G_PRAYER.BANNER", "-p", MI5G_PRAYER, "--es", "hex", hex)))
        }

        fun isAsciiBanner(raw: String): Boolean = raw.trim().all { it in ' '..'~' }

        // After the phone pushed settings.json to PRAYER_STAGE: copy it into the module's own files,
        // grant what the adhan and the widget need over other apps, keep it alive, then re-arm.
        fun prayerSettingsLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf("mkdir", "-p", MI5G_PRAYER_FILES))),
            ShellLine(ShellTokens.line(listOf("cp", PRAYER_STAGE.absolute, "$MI5G_PRAYER_FILES/settings.json"))),
        ) + prayerGrantLines() + listOf(
            ShellLine(ShellTokens.line(listOf(AM, "broadcast", "-a", "$MI5G_PRAYER.RELOAD", "-p", MI5G_PRAYER))),
            ShellLine(ShellTokens.line(listOf("rm", "-f", PRAYER_STAGE.absolute))),
        )

        // ---- 2.4 M5: adhan recordings chosen on the phone (the main adhan and a separate Fajr adhan) ----
        const val MAX_PRAYER_SOUND_BYTES = 12L * 1024 * 1024
        const val PRAYER_SOUND_MAIN = "adhan_custom.audio"
        const val PRAYER_SOUND_FAJR = "adhan_fajr.audio"
        fun prayerSoundStage(fajr: Boolean) = RemotePath(RemoteDir.RESTORE, listOf(if (fajr) "mi5g_adhan_fajr.audio" else "mi5g_adhan.audio"))

        /** After the phone pushed a recording to [prayerSoundStage]: move it into the module's files. */
        fun prayerSoundLines(fajr: Boolean): List<ShellLine> {
            val stage = prayerSoundStage(fajr).absolute
            return listOf(
                ShellLine(ShellTokens.line(listOf("mkdir", "-p", MI5G_PRAYER_FILES))),
                ShellLine(ShellTokens.line(listOf("cp", stage, "$MI5G_PRAYER_FILES/" + if (fajr) PRAYER_SOUND_FAJR else PRAYER_SOUND_MAIN))),
                ShellLine(ShellTokens.line(listOf("rm", "-f", stage))),
            )
        }

        // Best effort: an older Android simply has no such op or permission.
        fun prayerGrantLines(): List<ShellLine> = listOf(
            listOf("appops", "set", MI5G_PRAYER, "SYSTEM_ALERT_WINDOW", "allow"),
            listOf("appops", "set", MI5G_PRAYER, "SCHEDULE_EXACT_ALARM", "allow"),
            listOf(CMD, "deviceidle", "whitelist", "+$MI5G_PRAYER"),
            listOf(PM, "grant", MI5G_PRAYER, "android.permission.POST_NOTIFICATIONS"),
        ).map { ShellLine(ShellTokens.line(it)) }

        // ---- 2.4 M6: Mi5G Score's kick-off reminders and the live score pinned over any app ----
        const val MI5G_SCORE = "com.midroid.mi5gtv.matches"

        /** Best effort, like [prayerGrantLines]: overlay, exact alarms and notifications for Mi5G Score. */
        fun scoreGrantLines(): List<ShellLine> = listOf(
            listOf("appops", "set", MI5G_SCORE, "SYSTEM_ALERT_WINDOW", "allow"),
            listOf("appops", "set", MI5G_SCORE, "SCHEDULE_EXACT_ALARM", "allow"),
            listOf(PM, "grant", MI5G_SCORE, "android.permission.POST_NOTIFICATIONS"),
        ).map { ShellLine(ShellTokens.line(it)) }

        /**
         * Mi5G 2.0.1: lets the launcher put its key services back after a Xiaomi/TCL standby force stop
         * (WRITE_SECURE_SETTINGS, granted over adb only), then opens its arrange-from-phone QR screen.
         * The screen's local server is token protected and stops when the screen closes.
         */
        fun arrangeHomeLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(PM, "grant", MI5G_HOME, "android.permission.WRITE_SECURE_SETTINGS"))),
            ShellLine(ShellTokens.line(listOf(AM, "start", "-n", "$MI5G_HOME/.ArrangeActivity"))),
        )

        /**
         * 2.4: Revoke WRITE_SECURE_SETTINGS from com.gathin.tvhome (M1 item 7).
         * Granted for arrange-from-phone; revoked when arrange-from-phone is turned off and on return to stock home.
         */
        fun revokeHomeSecureSettingsLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(PM, "revoke", MI5G_HOME, "android.permission.WRITE_SECURE_SETTINGS")))

        const val PLAY_STORE = "com.android.vending"

        /**
         * 2.4 (Teevy idea 22, own code): open the Play Store on the TV from the phone remote. The store's own
         * category first (works where the store hides from the app list, as on Google TV), then its TV entry.
         */
        fun openPlayStoreLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.APP_MARKET"))),
            ShellLine(ShellTokens.line(listOf("monkey", "-p", PLAY_STORE, "-c", "android.intent.category.LEANBACK_LAUNCHER", "1"))),
        )

        /**
         * 2.4 (v1.7 item 5): keep the Play Store from running in the background. It still opens and updates apps
         * when opened; only its background runs and wake-ups stop. Not a switch-off: nothing is disabled, and
         * [stop] false puts the defaults back.
         */
        fun playStoreBackgroundLines(stop: Boolean): List<ShellLine> {
            val mode = if (stop) "ignore" else "default"
            return buildList {
                add(ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", PLAY_STORE, "RUN_IN_BACKGROUND", mode))))
                add(ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", PLAY_STORE, "RUN_ANY_IN_BACKGROUND", mode))))
                if (stop) add(ShellLine(ShellTokens.line(listOf(AM, "force-stop", PLAY_STORE))))
            }
        }

        // ---- 2.4 M3: phone companion ----------------------------------------------------------------------

        /** 2.4 M3 (backlog 4): the launcher's All apps grid with search, opened on the TV from the phone remote. */
        fun tvAllAppsLine(): ShellLine = ShellLine(ShellTokens.line(listOf(AM, "start", "-n", "$MI5G_HOME/.AllAppsActivity")))

        /** 2.4 M3 (backlog 17, mini store): an app's Play Store page on the TV; the person installs it there. */
        fun playStorePageLine(pkg: String): ShellLine {
            require(PACKAGE_RE.matches(pkg) && pkg.length <= 200) { "invalid package" }
            return ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.intent.action.VIEW", "-d", "market://details?id=$pkg", "-p", PLAY_STORE)))
        }

        /**
         * 2.4 M3 (backlog 32, UrTV idea, own code): a drawing and/or a short message from the phone, shown at once on
         * the TV by the launcher's LiveBoardActivity (shell-only: it needs DUMP). Strokes come from [LiveBoard.encode];
         * the text travels as UTF-8 hex, as the Arabic banner does, because shell lines are ASCII only.
         */
        fun liveBoardLine(strokes: String, text: String): ShellLine {
            require(strokes.isEmpty() || LiveBoard.valid(strokes)) { "invalid strokes" }
            val clean = text.trim().filter { !it.isISOControl() }.take(LiveBoard.MAX_TEXT)
            require(strokes.isNotEmpty() || clean.isNotEmpty()) { "nothing to show" }
            val argv = mutableListOf(AM, "start", "-n", "$MI5G_HOME/.LiveBoardActivity")
            if (strokes.isNotEmpty()) argv += listOf("--es", "strokes", strokes)
            if (clean.isNotEmpty()) argv += listOf("--es", "hex", clean.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it.toInt() and 0xff) })
            return ShellLine(ShellTokens.line(argv))
        }

        /** 2.4 M3: takes the live drawing or message off the TV. */
        fun liveBoardCloseLine(): ShellLine = ShellLine(ShellTokens.line(listOf(AM, "start", "-n", "$MI5G_HOME/.LiveBoardActivity", "--ez", "close", "true")))

        /**
         * 2.4 (Keep Alive, Xiaomi): "Re-apply home screen". Makes Mi5G the default Home again and gives the launcher
         * back WRITE_SECURE_SETTINGS, which its Keep Alive needs to put the Home-key helper back after standby. The
         * helper itself is merged in by putAccessibilityLines before these. Nothing is switched off here (the stock
         * home stays as it is), so the one-tap return to the stock home is unchanged.
         */
        fun reapplyHomeLines(): List<ShellLine> = listOf(
            ShellLine(ShellTokens.line(listOf(CMD, "package", "set-home-activity", MI5G_HOME_ACTIVITY))),
            ShellLine(ShellTokens.line(listOf(PM, "grant", MI5G_HOME, "android.permission.WRITE_SECURE_SETTINGS"))),
            ShellLine(ShellTokens.line(listOf(CMD, "appops", "set", MI5G_HOME, "RUN_IN_BACKGROUND", "allow"))),
            ShellLine(ShellTokens.line(listOf(CMD, "deviceidle", "whitelist", "+$MI5G_HOME"))),
            ShellLine(ShellTokens.line(listOf(AM, "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME", "-n", MI5G_HOME_ACTIVITY))),
        )

        fun startHomeLine(): ShellLine =
            ShellLine(ShellTokens.line(listOf(AM, "start", "-n", "com.gathin.tvhome/.MainActivity")))

        fun normalizeDownloaderUrl(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.all { it.isDigit() } && trimmed.length in 3..12) {
                return "https://aftv.news/$trimmed"
            }
            if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true) && '.' in trimmed) {
                return "https://$trimmed"
            }
            return trimmed
        }

        fun openInDownloaderLines(rawInput: String): List<ShellLine> {
            val url = normalizeDownloaderUrl(rawInput)
            val fallback = openUrlOnTvLine(url)
            val downloader = ShellLine(
                ShellTokens.line(
                    listOf(AM, "start", "-a", "android.intent.action.VIEW", "-d", url, "-p", "com.esaba.downloader"),
                ),
            )
            return listOf(downloader, fallback)
        }

        fun tvNotificationBannerLine(rawMessage: String): ShellLine {
            val clean = rawMessage.trim()
                .map { c -> if (c in ' '..'~' && c != '\'') c else ' ' }
                .joinToString("")
                .trim()
                .ifEmpty { "Mi5G TV Alert" }
                .take(160)
            return ShellLine(
                ShellTokens.line(
                    listOf(CMD, "notification", "post", "-S", "bigtext", "-t", "Mi5G TV", "mi5g_tv_alert", clean),
                ),
            )
        }

        // ---- Split APK sessions (pm install-create/write/commit/abandon) and TV file manager ----
        private val INSTALL_SESSION_RE = Regex("""Success:\s+created install session\s+\[([0-9]{1,19})]""")

        fun pmInstallCreateLine(totalBytes: Long): ShellLine {
            require(totalBytes > 0) { "install size must be positive" }
            return ShellLine(ShellTokens.line(listOf(CMD, "package", "install-create", "-r", "-S", totalBytes.toString())))
        }

        fun pmInstallWriteLine(sessionId: Long, sizeBytes: Long, splitName: String, stagedApk: RemotePath): ShellLine {
            require(sessionId >= 0) { "invalid install session id" }
            require(sizeBytes > 0) { "install write size must be positive" }
            require(FILE_NAME_RE.matches(splitName)) { "invalid split name" }
            return ShellLine(
                ShellTokens.line(
                    listOf(
                        CMD, "package", "install-write", "-S", sizeBytes.toString(),
                        sessionId.toString(), splitName, stagedApk.absolute,
                    ),
                ),
            )
        }

        fun pmInstallCommitLine(sessionId: Long): ShellLine {
            require(sessionId >= 0) { "invalid install session id" }
            return ShellLine(ShellTokens.line(listOf(CMD, "package", "install-commit", sessionId.toString())))
        }

        fun pmInstallAbandonLine(sessionId: Long): ShellLine {
            require(sessionId >= 0) { "invalid install session id" }
            return ShellLine(ShellTokens.line(listOf(CMD, "package", "install-abandon", sessionId.toString())))
        }

        fun parseInstallSessionId(output: String): Long? =
            INSTALL_SESSION_RE.find(output)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it >= 0 }

        fun listTvDirLine(dir: TvStoragePath): ShellLine =
            ShellLine(ShellTokens.line(listOf("ls", "-la", dir.value)))

        fun renameTvFileLine(from: TvStoragePath, to: TvStoragePath): ShellLine {
            require(!from.isRoot && !to.isRoot) { "cannot rename the storage root" }
            return ShellLine(ShellTokens.line(listOf("mv", from.value, to.value)))
        }

        fun deleteTvFileLine(target: TvStoragePath, recursive: Boolean): ShellLine {
            require(!target.isRoot) { "cannot delete the storage root" }
            return ShellLine(ShellTokens.line(listOf("rm", if (recursive) "-rf" else "-f", target.value)))
        }

        fun moveStageToTvPathLine(staged: RemotePath, dest: TvStoragePath): ShellLine {
            require(!dest.isRoot) { "cannot move to the storage root" }
            return ShellLine(ShellTokens.line(listOf("mv", staged.absolute, dest.value)))
        }

        fun copyTvPathToStageLine(src: TvStoragePath, staged: RemotePath): ShellLine {
            require(!src.isRoot) { "cannot copy the storage root" }
            return ShellLine(ShellTokens.line(listOf("cp", src.value, staged.absolute)))
        }

        fun mkdirTvDirLine(dir: TvStoragePath): ShellLine =
            ShellLine(ShellTokens.line(listOf("mkdir", "-p", dir.value)))
    }
}

// The few facts the executor and the verify checks read from `dumpsys package PKG` (SECURITY 3.5:
// the live denylist check consults the dump of the package at hand). Tolerant of layout changes:
// a missing field reads as unknown, never as a pass.
object PackageDump {
    private val VERSION_CODE_RE = Regex("\\bversionCode=([0-9]{1,19})\\b")
    private val ENABLED_RE = Regex("\\benabled=([0-9])\\b")
    private val FLAGS_RE = Regex("\\b(?:pkgFlags|flags)=\\[([^\\]]*)\\]")

    fun exists(pkg: PackageName, dump: String): Boolean = dump.contains("Package [${pkg.value}]")
    fun versionCode(dump: String): Long? = VERSION_CODE_RE.find(dump)?.groupValues?.get(1)?.toLongOrNull()
    // The per-user enabled setting (0 default, 1 enabled, 2 disabled, 3 disabled-user, 4 disabled-until-used).
    fun enabledSetting(dump: String): Int? = ENABLED_RE.find(dump)?.groupValues?.get(1)?.toIntOrNull()
    fun isPersistent(dump: String): Boolean = FLAGS_RE.findAll(dump).any { m -> m.groupValues[1].split(' ').any { it == "PERSISTENT" } }
    fun isSystem(dump: String): Boolean = FLAGS_RE.findAll(dump).any { m -> m.groupValues[1].split(' ').any { it == "SYSTEM" } }

    // Upstream #421 (tools/disable.sh, v2.5.0): the package itself asks for TV_INPUT_HARDWARE in a
    // "requested permissions:" block, which runs until "install permissions:", "runtime permissions:",
    // a "User N:" line or the next package. A shared user's permissions are printed elsewhere, so a
    // vendor app that only shares a UID with an input driver does not count.
    fun requestsTvInputHardware(dump: String): Boolean {
        var inRequested = false
        for (raw in dump.lineSequence()) {
            val line = raw.trim()
            when {
                line == "requested permissions:" -> inRequested = true
                line.endsWith("permissions:") || USER_RE.matches(line) || line.startsWith("Package [") -> inRequested = false
                inRequested && (line == TV_INPUT_HARDWARE || line.startsWith("$TV_INPUT_HARDWARE:")) -> return true
            }
        }
        return false
    }
    private const val TV_INPUT_HARDWARE = "android.permission.TV_INPUT_HARDWARE"
    private val USER_RE = Regex("^User [0-9]+:.*")

    fun enabledState(dump: String): EnabledState? = when (enabledSetting(dump)) {
        0 -> EnabledState.DEFAULT
        1 -> EnabledState.ENABLED
        2, 4 -> EnabledState.DISABLED
        3 -> EnabledState.DISABLED_USER
        else -> null
    }
}
