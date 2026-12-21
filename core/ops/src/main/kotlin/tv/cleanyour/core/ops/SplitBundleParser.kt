package tv.cleanyour.core.ops

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import tv.cleanyour.core.model.FILE_NAME_RE
import tv.cleanyour.core.model.PACKAGE_RE
import tv.cleanyour.core.model.Sha256
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

enum class SplitBundleFormat { APK, XAPK, APKS, APKM }

enum class SplitBundleError {
    UNSUPPORTED_FORMAT, CORRUPT_ARCHIVE, EMPTY_BUNDLE, ZIP_SLIP,
    MANIFEST_MISMATCH, SIZE_LIMIT_EXCEEDED, IO_ERROR,
}

sealed interface SplitBundleParseResult {
    data class Ok(val plan: SplitBundlePlan) : SplitBundleParseResult
    data class Err(val error: SplitBundleError, val detail: String) : SplitBundleParseResult
}

data class SplitApkEntry(
    val splitName: String,
    val file: File,
    val sizeBytes: Long,
    val sha256: Sha256,
)

data class SplitBundlePlan(
    val sourceName: String,
    val format: SplitBundleFormat,
    val packageName: String?,
    val entries: List<SplitApkEntry>,
)

// Validates and unpacks local APK bundles (.apk, .xapk, .apks, .apkm). Every archive entry name
// is checked before anything is read or written, so zip-slip cannot escape extractDir.
object SplitBundleParser {
    const val MAX_BUNDLE_BYTES = 512L * 1024 * 1024
    const val MAX_ENTRIES = 64
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024
    private const val MAX_SPLIT_NAME = 64

    fun parse(
        source: File,
        extractDir: File,
        maxBytes: Long = MAX_BUNDLE_BYTES,
        maxEntries: Int = MAX_ENTRIES,
    ): SplitBundleParseResult {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(maxEntries > 0) { "maxEntries must be positive" }
        val format = when (source.extension.lowercase()) {
            "apk" -> SplitBundleFormat.APK
            "xapk" -> SplitBundleFormat.XAPK
            "apks" -> SplitBundleFormat.APKS
            "apkm" -> SplitBundleFormat.APKM
            else -> return SplitBundleParseResult.Err(
                SplitBundleError.UNSUPPORTED_FORMAT,
                "unsupported bundle extension: ${source.extension}",
            )
        }
        if (!source.isFile || !source.canRead()) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, "cannot read ${source.name}")
        }
        return if (format == SplitBundleFormat.APK) {
            parseApk(source, maxBytes)
        } else {
            parseArchive(source, extractDir, format, maxBytes, maxEntries)
        }
    }

    private fun parseApk(source: File, maxBytes: Long): SplitBundleParseResult {
        val size = source.length()
        if (size <= 0L) return SplitBundleParseResult.Err(SplitBundleError.EMPTY_BUNDLE, "empty APK file")
        if (size > maxBytes) {
            return SplitBundleParseResult.Err(SplitBundleError.SIZE_LIMIT_EXCEEDED, "APK is $size bytes, limit $maxBytes")
        }
        try {
            ZipFile(source).use { zip ->
                if (Collections.list(zip.entries()).isEmpty()) {
                    return SplitBundleParseResult.Err(SplitBundleError.EMPTY_BUNDLE, "APK archive has no entries")
                }
            }
        } catch (e: ZipException) {
            return SplitBundleParseResult.Err(SplitBundleError.CORRUPT_ARCHIVE, e.message ?: "corrupt APK archive")
        } catch (e: IOException) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, e.message ?: "cannot read APK archive")
        }
        val hash = try {
            sha256Of(source)
        } catch (e: IOException) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, e.message ?: "cannot hash APK")
        }
        val entry = SplitApkEntry("base.apk", source, size, hash)
        return SplitBundleParseResult.Ok(SplitBundlePlan(source.name, SplitBundleFormat.APK, null, listOf(entry)))
    }

    private fun parseArchive(
        source: File,
        extractDir: File,
        format: SplitBundleFormat,
        maxBytes: Long,
        maxEntries: Int,
    ): SplitBundleParseResult {
        if (source.length() <= 0L) {
            return SplitBundleParseResult.Err(SplitBundleError.EMPTY_BUNDLE, "empty archive")
        }
        if (extractDir.exists() && !extractDir.isDirectory) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, "extract path is not a directory")
        }
        val root = try {
            extractDir.canonicalFile
        } catch (e: IOException) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, e.message ?: "cannot resolve extract directory")
        }
        try {
            ZipFile(source).use { zip ->
                val entries = Collections.list(zip.entries())
                if (entries.isEmpty()) {
                    return SplitBundleParseResult.Err(SplitBundleError.EMPTY_BUNDLE, "archive has no entries")
                }
                if (entries.size > maxEntries) {
                    return SplitBundleParseResult.Err(
                        SplitBundleError.SIZE_LIMIT_EXCEEDED,
                        "archive has ${entries.size} entries, limit $maxEntries",
                    )
                }
                for (entry in entries) {
                    val name = entry.name
                    if (isUnsafeEntryName(name)) {
                        return SplitBundleParseResult.Err(SplitBundleError.ZIP_SLIP, "unsafe entry name: $name")
                    }
                    val target = try {
                        File(root, name).canonicalFile
                    } catch (e: IOException) {
                        return SplitBundleParseResult.Err(SplitBundleError.ZIP_SLIP, "cannot resolve entry: $name")
                    }
                    if (target != root && !target.path.startsWith(root.path + File.separator)) {
                        return SplitBundleParseResult.Err(SplitBundleError.ZIP_SLIP, "entry escapes extract dir: $name")
                    }
                }

                val names = entries.map { it.name }.toSet()
                var packageName: String? = null

                val manifest = entries.firstOrNull { !it.isDirectory && it.name == "manifest.json" }
                if (manifest != null) {
                    val text = readEntryText(zip, manifest, MAX_MANIFEST_BYTES)
                        ?: return SplitBundleParseResult.Err(SplitBundleError.SIZE_LIMIT_EXCEEDED, "manifest.json is too large")
                    val parsed = try {
                        Json.parseToJsonElement(text)
                    } catch (e: Exception) {
                        return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "manifest.json is not valid JSON")
                    }
                    val obj = parsed as? JsonObject
                        ?: return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "manifest.json is not an object")
                    if (obj.containsKey("package_name")) {
                        val pkg = (obj["package_name"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                        if (pkg == null || !PACKAGE_RE.matches(pkg)) {
                            return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "invalid package_name in manifest.json")
                        }
                        packageName = pkg
                    }
                    if (obj.containsKey("split_apks")) {
                        val arr = obj["split_apks"] as? JsonArray
                            ?: return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "split_apks is not an array")
                        for (item in arr) {
                            val file = when (item) {
                                is JsonPrimitive -> item.takeIf { it.isString }?.content
                                is JsonObject -> (item["file"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                                else -> null
                            } ?: return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "split_apks entry has no file")
                            if (!file.endsWith(".apk", ignoreCase = true) || file !in names) {
                                return SplitBundleParseResult.Err(
                                    SplitBundleError.MANIFEST_MISMATCH,
                                    "manifest lists missing APK: $file",
                                )
                            }
                        }
                    }
                }

                val info = entries.firstOrNull { !it.isDirectory && it.name == "info.json" }
                if (info != null) {
                    val text = readEntryText(zip, info, MAX_MANIFEST_BYTES)
                        ?: return SplitBundleParseResult.Err(SplitBundleError.SIZE_LIMIT_EXCEEDED, "info.json is too large")
                    val parsed = try {
                        Json.parseToJsonElement(text)
                    } catch (e: Exception) {
                        return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "info.json is not valid JSON")
                    }
                    val obj = parsed as? JsonObject
                        ?: return SplitBundleParseResult.Err(SplitBundleError.MANIFEST_MISMATCH, "info.json is not an object")
                    for (key in listOf("package_name", "pname")) {
                        if (!obj.containsKey(key)) continue
                        val value = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
                        if (value.isNullOrBlank()) {
                            return SplitBundleParseResult.Err(
                                SplitBundleError.MANIFEST_MISMATCH,
                                "invalid $key in info.json",
                            )
                        }
                        packageName = value
                        break
                    }
                }

                val apkEntries = entries.filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                if (apkEntries.isEmpty()) {
                    return SplitBundleParseResult.Err(SplitBundleError.EMPTY_BUNDLE, "archive contains no .apk entries")
                }
                val ordered = apkEntries.sortedBy {
                    if (it.name.substringAfterLast('/').equals("base.apk", ignoreCase = true)) 0 else 1
                }
                var declaredTotal = 0L
                for (entry in ordered) {
                    if (entry.size > 0) {
                        if (entry.size > maxBytes - declaredTotal) {
                            return SplitBundleParseResult.Err(
                                SplitBundleError.SIZE_LIMIT_EXCEEDED,
                                "total extracted size exceeds $maxBytes bytes",
                            )
                        }
                        declaredTotal += entry.size
                    }
                }
                if (!extractDir.exists() && !extractDir.mkdirs()) {
                    return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, "cannot create extract directory")
                }

                val used = mutableSetOf<String>()
                val result = mutableListOf<SplitApkEntry>()
                var totalExtracted = 0L
                for (entry in ordered) {
                    val splitName = uniqueSplitName(entry.name, used)
                    val dest = File(root, splitName).canonicalFile
                    if (dest.parentFile != root) {
                        return SplitBundleParseResult.Err(SplitBundleError.ZIP_SLIP, "extract path escapes extract dir")
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var written = 0L
                    var overflow = false
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(dest).use { output ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                if (n.toLong() > maxBytes - totalExtracted - written) {
                                    overflow = true
                                    break
                                }
                                output.write(buf, 0, n)
                                digest.update(buf, 0, n)
                                written += n
                            }
                        }
                    }
                    if (overflow) {
                        dest.delete()
                        return SplitBundleParseResult.Err(
                            SplitBundleError.SIZE_LIMIT_EXCEEDED,
                            "total extracted size exceeds $maxBytes bytes",
                        )
                    }
                    if (entry.size >= 0 && written != entry.size) {
                        dest.delete()
                        return SplitBundleParseResult.Err(SplitBundleError.CORRUPT_ARCHIVE, "entry size mismatch: ${entry.name}")
                    }
                    totalExtracted += written
                    val hex = digest.digest().joinToString("") { "%02x".format(it) }
                    result += SplitApkEntry(splitName, dest, written, Sha256(hex))
                }
                return SplitBundleParseResult.Ok(SplitBundlePlan(source.name, format, packageName, result))
            }
        } catch (e: ZipException) {
            return SplitBundleParseResult.Err(SplitBundleError.CORRUPT_ARCHIVE, e.message ?: "corrupt archive")
        } catch (e: IOException) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, e.message ?: "archive I/O failed")
        } catch (e: SecurityException) {
            return SplitBundleParseResult.Err(SplitBundleError.IO_ERROR, e.message ?: "archive access denied")
        }
    }

    private fun isUnsafeEntryName(name: String): Boolean =
        name.isEmpty() ||
            name.contains("..") ||
            name.startsWith("/") ||
            name.contains('\\') ||
            name.any { it == '\u0000' || it.isISOControl() }

    private fun readEntryText(zip: ZipFile, entry: ZipEntry, limit: Int): String? {
        zip.getInputStream(entry).use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) return null
                out.write(buf, 0, n)
            }
            return out.toByteArray().decodeToString()
        }
    }

    private fun sanitizeSplitName(entryName: String): String {
        val raw = entryName.substringAfterLast('/').lowercase()
        val sb = StringBuilder()
        for (c in raw) {
            sb.append(if (c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '_' || c == '-') c else '_')
        }
        var stem = sb.toString()
        if (stem.endsWith(".apk")) stem = stem.dropLast(4)
        stem = stem.replace("..", "_").trim('.')
        if (stem.isEmpty()) stem = "split"
        if (stem[0] !in 'a'..'z' && stem[0] !in '0'..'9') stem = "split_$stem"
        stem = stem.take(MAX_SPLIT_NAME - 4)
        val name = "$stem.apk"
        return if (FILE_NAME_RE.matches(name)) name else "split.apk"
    }

    private fun uniqueSplitName(entryName: String, used: MutableSet<String>): String {
        val base = sanitizeSplitName(entryName)
        if (used.add(base)) return base
        val stem = base.removeSuffix(".apk")
        var n = 2
        while (true) {
            val suffix = "_$n.apk"
            val candidate = stem.take(MAX_SPLIT_NAME - suffix.length) + suffix
            if (used.add(candidate)) return candidate
            n++
        }
    }

    private fun sha256Of(file: File): Sha256 {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return Sha256(digest.digest().joinToString("") { "%02x".format(it) })
    }
}
