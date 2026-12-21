package tv.cleanyour.core.ops

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SplitBundleParserTest {
    private val temps = mutableListOf<File>()

    @After fun cleanup() {
        temps.forEach { it.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("split-bundle-test").toFile().also { temps += it }

    private fun zip(name: String, entries: List<Pair<String, ByteArray>> = emptyList()): File {
        val dir = tempDir()
        val file = File(dir, name)
        ZipOutputStream(file.outputStream()).use { out ->
            for ((entryName, bytes) in entries) {
                out.putNextEntry(ZipEntry(entryName))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return file
    }

    private fun raw(name: String, bytes: ByteArray): File =
        File(tempDir(), name).also { it.writeBytes(bytes) }

    private fun ok(result: SplitBundleParseResult): SplitBundlePlan = when (result) {
        is SplitBundleParseResult.Ok -> result.plan
        is SplitBundleParseResult.Err -> throw AssertionError("expected Ok, got ${result.error}: ${result.detail}")
    }

    private fun error(result: SplitBundleParseResult): SplitBundleError = when (result) {
        is SplitBundleParseResult.Err -> result.error
        is SplitBundleParseResult.Ok -> throw AssertionError("expected Err, got ${result.plan}")
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun validApkYieldsSingleBaseEntry() {
        val apk = zip("app.apk", listOf("AndroidManifest.xml" to "manifest".toByteArray()))
        val out = File(tempDir(), "out")
        val plan = ok(SplitBundleParser.parse(apk, out))
        assertEquals("app.apk", plan.sourceName)
        assertEquals(SplitBundleFormat.APK, plan.format)
        assertNull(plan.packageName)
        val entry = plan.entries.single()
        assertEquals("base.apk", entry.splitName)
        assertEquals(apk.absolutePath, entry.file.absolutePath)
        assertEquals(apk.length(), entry.sizeBytes)
        assertEquals(sha256(apk.readBytes()), entry.sha256.hex)
    }

    @Test fun xapkWithManifestExtractsApksBaseFirst() {
        val baseBytes = "base-content".toByteArray()
        val configBytes = "config-content".toByteArray()
        val manifest = (
            """{"package_name":"com.example.tv","split_apks":[""" +
                """{"file":"config.arm64_v8a.apk","id":"config.arm64_v8a"},""" +
                """{"file":"base.apk","id":"base"}]}"""
            ).toByteArray()
        val archive = zip(
            "bundle.xapk",
            listOf(
                "manifest.json" to manifest,
                "config.arm64_v8a.apk" to configBytes,
                "base.apk" to baseBytes,
            ),
        )
        val out = File(tempDir(), "extracted")
        val plan = ok(SplitBundleParser.parse(archive, out))
        assertEquals(SplitBundleFormat.XAPK, plan.format)
        assertEquals("com.example.tv", plan.packageName)
        assertEquals(listOf("base.apk", "config.arm64_v8a.apk"), plan.entries.map { it.splitName })
        assertEquals(2, plan.entries.size)
        val base = plan.entries[0]
        val config = plan.entries[1]
        assertTrue(base.file.isFile && base.file.canonicalFile.parentFile == out.canonicalFile)
        assertArrayEquals(baseBytes, base.file.readBytes())
        assertArrayEquals(configBytes, config.file.readBytes())
        assertEquals(sha256(baseBytes), base.sha256.hex)
        assertEquals(sha256(configBytes), config.sha256.hex)
        assertEquals(baseBytes.size.toLong(), base.sizeBytes)
        assertEquals(configBytes.size.toLong(), config.sizeBytes)
    }

    @Test fun apksArchiveWithoutManifestWorks() {
        val archive = zip(
            "bundle.apks",
            listOf(
                "splits/config.arm64.apk" to "arm".toByteArray(),
                "base.apk" to "base".toByteArray(),
            ),
        )
        val out = File(tempDir(), "out")
        val plan = ok(SplitBundleParser.parse(archive, out))
        assertEquals(SplitBundleFormat.APKS, plan.format)
        assertNull(plan.packageName)
        assertEquals(2, plan.entries.size)
        assertEquals("base.apk", plan.entries[0].splitName)
        assertEquals("config.arm64.apk", plan.entries[1].splitName)
        assertTrue(plan.entries.all { it.file.isFile })
    }

    @Test fun apkmWithInfoJsonParsesPackageAndSplits() {
        val info = """{"pname":"com.example.km","versionCode":12}""".toByteArray()
        val archive = zip(
            "bundle.apkm",
            listOf(
                "info.json" to info,
                "split_feature.apk" to "feature".toByteArray(),
                "base.apk" to "base".toByteArray(),
            ),
        )
        val plan = ok(SplitBundleParser.parse(archive, File(tempDir(), "out")))
        assertEquals(SplitBundleFormat.APKM, plan.format)
        assertEquals("com.example.km", plan.packageName)
        assertEquals(listOf("base.apk", "split_feature.apk"), plan.entries.map { it.splitName })
    }

    @Test fun corruptZipIsRejected() {
        val bad = raw("broken.xapk", "not a zip at all".toByteArray())
        assertEquals(SplitBundleError.CORRUPT_ARCHIVE, error(SplitBundleParser.parse(bad, File(tempDir(), "out"))))
        val badApk = raw("broken.apk", "still not a zip".toByteArray())
        assertEquals(SplitBundleError.CORRUPT_ARCHIVE, error(SplitBundleParser.parse(badApk, File(tempDir(), "out"))))
    }

    @Test fun emptyZipAndArchiveWithoutApksAreRejected() {
        val empty = zip("empty.apks")
        assertEquals(SplitBundleError.EMPTY_BUNDLE, error(SplitBundleParser.parse(empty, File(tempDir(), "out"))))
        val noApks = zip("none.xapk", listOf("readme.txt" to "hello".toByteArray()))
        assertEquals(SplitBundleError.EMPTY_BUNDLE, error(SplitBundleParser.parse(noApks, File(tempDir(), "out"))))
    }

    @Test fun zipSlipNamesAreRejected() {
        val unsafeNames = listOf(
            "../evil.apk",
            "nested/../../evil.apk",
            "/etc/evil.apk",
            "folder\\evil.apk",
            "evil\u0000.apk",
            "evil\n.apk",
        )
        for (unsafe in unsafeNames) {
            val archive = zip(
                "slip.xapk",
                listOf(
                    unsafe to "evil".toByteArray(),
                    "base.apk" to "base".toByteArray(),
                ),
            )
            val result = SplitBundleParser.parse(archive, File(tempDir(), "out"))
            assertEquals("expected ZIP_SLIP for $unsafe", SplitBundleError.ZIP_SLIP, error(result))
        }
    }

    @Test fun manifestMismatchesAreRejected() {
        val missing = """{"package_name":"com.example.tv","split_apks":[{"file":"missing.apk"}]}""".toByteArray()
        val missingArchive = zip(
            "missing.xapk",
            listOf("manifest.json" to missing, "base.apk" to "base".toByteArray()),
        )
        assertEquals(SplitBundleError.MANIFEST_MISMATCH, error(SplitBundleParser.parse(missingArchive, File(tempDir(), "out"))))

        val badPackage = """{"package_name":"not a package!"}""".toByteArray()
        val badPackageArchive = zip(
            "badpkg.xapk",
            listOf("manifest.json" to badPackage, "base.apk" to "base".toByteArray()),
        )
        assertEquals(SplitBundleError.MANIFEST_MISMATCH, error(SplitBundleParser.parse(badPackageArchive, File(tempDir(), "out"))))

        val badJson = "{not json".toByteArray()
        val badJsonArchive = zip(
            "badjson.xapk",
            listOf("manifest.json" to badJson, "base.apk" to "base".toByteArray()),
        )
        assertEquals(SplitBundleError.MANIFEST_MISMATCH, error(SplitBundleParser.parse(badJsonArchive, File(tempDir(), "out"))))

        val badInfo = zip(
            "badinfo.apkm",
            listOf("info.json" to "oops".toByteArray(), "base.apk" to "base".toByteArray()),
        )
        assertEquals(SplitBundleError.MANIFEST_MISMATCH, error(SplitBundleParser.parse(badInfo, File(tempDir(), "out"))))
    }

    @Test fun sizeAndEntryLimitsAreEnforced() {
        val bigApk = zip("big.apk", listOf("AndroidManifest.xml" to "hello".toByteArray()))
        assertEquals(SplitBundleError.SIZE_LIMIT_EXCEEDED, error(SplitBundleParser.parse(bigApk, File(tempDir(), "out"), maxBytes = 4)))

        val archive = zip("big.xapk", listOf("base.apk" to ByteArray(200) { 1 }))
        assertEquals(SplitBundleError.SIZE_LIMIT_EXCEEDED, error(SplitBundleParser.parse(archive, File(tempDir(), "out"), maxBytes = 50)))

        val many = zip(
            "many.apks",
            listOf(
                "base.apk" to "a".toByteArray(),
                "split1.apk" to "b".toByteArray(),
                "split2.apk" to "c".toByteArray(),
            ),
        )
        assertEquals(SplitBundleError.SIZE_LIMIT_EXCEEDED, error(SplitBundleParser.parse(many, File(tempDir(), "out"), maxEntries = 2)))
    }

    @Test fun unsupportedFormatAndMissingFileAreReported() {
        val unsupported = raw("bundle.zip", "x".toByteArray())
        assertEquals(SplitBundleError.UNSUPPORTED_FORMAT, error(SplitBundleParser.parse(unsupported, File(tempDir(), "out"))))
        val missing = File(tempDir(), "missing.xapk")
        assertEquals(SplitBundleError.IO_ERROR, error(SplitBundleParser.parse(missing, File(tempDir(), "out"))))
    }

    @Test fun duplicateSanitizedSplitNamesStayUnique() {
        val archive = zip(
            "dupes.apks",
            listOf(
                "a/base.apk" to "first".toByteArray(),
                "b/base.apk" to "second".toByteArray(),
            ),
        )
        val out = File(tempDir(), "out")
        val plan = ok(SplitBundleParser.parse(archive, out))
        assertEquals(listOf("base.apk", "base_2.apk"), plan.entries.map { it.splitName })
        assertNotNull(plan.entries[0].sha256)
        assertEquals(plan.entries.map { it.file.absolutePath }.toSet().size, 2)
    }
}
