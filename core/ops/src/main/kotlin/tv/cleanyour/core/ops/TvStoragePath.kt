package tv.cleanyour.core.ops

// Safe path model for the TV file manager: every path is absolute, stays under /sdcard and
// contains only characters that ShellTokens can quote literally. Anything else is refused.
data class TvStoragePath private constructor(val value: String) {
    val isRoot: Boolean get() = value == ROOT

    fun child(name: String): TvStoragePath? {
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.any { it == '/' || it == '\u0000' || it.isISOControl() || it in FORBIDDEN_CHARS }) return null
        return parse(if (isRoot) "$ROOT/$name" else "$value/$name")
    }

    fun parent(): TvStoragePath? = if (isRoot) null else parse(value.substringBeforeLast('/'))

    companion object {
        const val ROOT = "/sdcard"
        const val EMULATED_ROOT = "/storage/emulated/0"
        val QUICK_DIRS = listOf(
            "/sdcard",
            "/sdcard/Download",
            "/sdcard/Documents",
            "/sdcard/Movies",
            "/sdcard/Music",
            "/sdcard/Pictures",
            "/sdcard/cleanyourtv",
        )

        private const val FORBIDDEN_CHARS = "`\$;|&><()'\"\\"

        fun parse(raw: String): TvStoragePath? {
            if (raw.isEmpty() || !raw.startsWith("/")) return null
            if (raw.any { it == '\u0000' || it.isISOControl() || it in FORBIDDEN_CHARS }) return null
            val normalized = when {
                raw == EMULATED_ROOT -> ROOT
                raw.startsWith("$EMULATED_ROOT/") -> ROOT + raw.substring(EMULATED_ROOT.length)
                else -> raw
            }
            val trimmed = if (normalized.length > 1) normalized.trimEnd('/') else normalized
            if (trimmed != ROOT && !trimmed.startsWith("$ROOT/")) return null
            if (trimmed == ROOT) return TvStoragePath(ROOT)
            val rest = trimmed.substring(ROOT.length + 1)
            if (rest.isEmpty()) return TvStoragePath(ROOT)
            val segments = rest.split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
            return TvStoragePath("$ROOT/${segments.joinToString("/")}")
        }

        fun parseLsLa(dir: TvStoragePath, stdout: String): List<TvFileEntry> {
            val out = mutableListOf<TvFileEntry>()
            for (rawLine in stdout.lineSequence()) {
                val line = rawLine.trimStart()
                if (line.isEmpty() || line.startsWith("total ")) continue
                val match = LS_LINE_RE.matchEntire(line) ?: continue
                val type = match.groupValues[1][0]
                if (type != 'd' && type != 'l' && type != '-') continue
                val size = match.groupValues[2].toLongOrNull() ?: continue
                val rawName = match.groupValues[3]
                val name = if (type == 'l') rawName.substringBefore(" -> ") else rawName
                if (name.isEmpty() || name == "." || name == "..") continue
                val path = dir.child(name) ?: continue
                out += TvFileEntry(
                    name = name,
                    path = path,
                    isDirectory = type == 'd',
                    sizeBytes = size,
                    isSymlink = type == 'l',
                )
            }
            return out
        }

        private val LS_LINE_RE = Regex(
            """^([dlbcps-])[rwxstST-]{9}[.+@]?\s+\d+\s+\S+\s+\S+\s+(\d+)\s+(?:\d{4}-\d{2}-\d{2}|[A-Za-z]{3}\s+\d{1,2})\s+(?:\d{2}:\d{2}|\d{4})\s+(.*)$""",
        )
    }
}

data class TvFileEntry(
    val name: String,
    val path: TvStoragePath,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val isSymlink: Boolean = false,
)

fun parseLsLa(dir: TvStoragePath, stdout: String): List<TvFileEntry> = TvStoragePath.parseLsLa(dir, stdout)
