package tv.cleanyour.core.flows

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import tv.cleanyour.core.model.RemoteDir
import tv.cleanyour.core.model.Tv
import tv.cleanyour.core.ops.ShellTokens
import tv.cleanyour.core.ops.TvFileEntry
import tv.cleanyour.core.ops.TvStoragePath
import tv.cleanyour.core.session.ExecResult
import tv.cleanyour.testing.fixtures.FakeTvSession

class TvInstallFilesMachineTest {

    private fun withMachine(block: suspend (Harness, Tv, TvInstallFilesMachine, File) -> Unit) = runBlocking {
        val h = Harness()
        val tv = h.knownTv()
        val root = File(System.getProperty("java.io.tmpdir"), "mi5g-install-files-test-" + System.nanoTime())
        root.mkdirs()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val machine = TvInstallFilesMachine(h.manageDeps(), scope, tv.id, workDir = File(root, "work"))
            withTimeout(5_000) { machine.state.first { it.tvName.isNotEmpty() } }
            block(h, tv, machine, root)
        } finally {
            scope.cancel()
            root.deleteRecursively()
        }
    }

    private fun writeApk(file: File) {
        file.parentFile?.mkdirs()
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write("manifest".encodeToByteArray())
            zip.closeEntry()
        }
    }

    private fun writeBundle(file: File, sizes: List<Int>) {
        file.parentFile?.mkdirs()
        val names = listOf("base.apk", "split_config.arm64_v8a.apk")
        ZipOutputStream(file.outputStream()).use { zip ->
            names.zip(sizes).forEach { (name, size) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(ByteArray(size) { (size % 251).toByte() })
                zip.closeEntry()
            }
        }
    }

    private fun Harness.recordSplitSuccess(sessionId: Long) {
        session.recording.on("mkdir -p /data/local/tmp/cleanyourtv", "")
        session.recording.on(Regex("cmd package install-create -r -S \\d+")) {
            ExecResult(0, "Success: created install session [$sessionId]\n", "", false, 1)
        }
        session.recording.on(Regex("cmd package install-write -S \\d+ $sessionId \\S+ /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(0, "Success: streamed bytes\n", "", false, 1)
        }
        session.recording.on(Regex("rm -f /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(0, "", "", false, 1)
        }
        session.recording.on("cmd package install-commit $sessionId", "Success\n")
        session.recording.on("cmd package install-abandon $sessionId", "Success\n")
    }

    private suspend fun TvInstallFilesMachine.awaitQueueDone() {
        withTimeout(10_000) { state.first { !it.queueRunning } }
    }

    private suspend fun TvInstallFilesMachine.awaitDirLoaded() {
        withTimeout(10_000) { state.first { !it.dirLoading } }
    }

    private suspend fun TvInstallFilesMachine.awaitTransfer() {
        withTimeout(10_000) {
            state.first {
                it.transferStatus is FileTransferStatus.Done || it.transferStatus is FileTransferStatus.Failed
            }
        }
    }

    @Test
    fun singleApkInstallSucceeds() = withMachine { h, _, machine, root ->
        val apk = File(root, "app.apk")
        writeApk(apk)
        machine.dispatch(
            TvInstallFilesIntent.EnqueueFiles(
                listOf(LocalInstallFile("apk-1", "app.apk", apk.absolutePath, apk.length())),
            ),
        )
        machine.dispatch(TvInstallFilesIntent.StartQueue)
        machine.awaitQueueDone()
        val item = machine.state.value.queue.single()
        assertEquals(InstallItemStatus.Installed, item.status)
        assertTrue(h.session.calls.any { it is FakeTvSession.Call.InstallStream })
    }

    @Test
    fun validXapkRunsPmInstallSessionForEachSplit() = withMachine { h, _, machine, root ->
        val sessionId = 12345L
        h.recordSplitSuccess(sessionId)
        val xapk = File(root, "bundle.xapk")
        writeBundle(xapk, listOf(128, 64))
        machine.dispatch(
            TvInstallFilesIntent.EnqueueFiles(
                listOf(LocalInstallFile("xapk-1", "bundle.xapk", xapk.absolutePath, xapk.length())),
            ),
        )
        machine.dispatch(TvInstallFilesIntent.StartQueue)
        machine.awaitQueueDone()
        assertEquals(InstallItemStatus.Installed, machine.state.value.queue.single().status)

        val pushes = h.session.calls.filterIsInstance<FakeTvSession.Call.Push>()
        assertEquals(2, pushes.size)
        assertTrue(pushes.all { it.dest.dir == RemoteDir.TMP })
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it.take(4) == listOf("cmd", "package", "install-create", "-r") })
        assertEquals(2, commands.count { it.take(3) == listOf("cmd", "package", "install-write") })
        assertEquals(1, commands.count { it == listOf("cmd", "package", "install-commit", sessionId.toString()) })
        assertTrue(commands.none { it.take(3) == listOf("cmd", "package", "install-abandon") })
    }

    @Test
    fun failedSplitWriteAbandonsInstallSession() = withMachine { h, _, machine, root ->
        val sessionId = 777L
        h.session.recording.on("mkdir -p /data/local/tmp/cleanyourtv", "")
        h.session.recording.on(Regex("cmd package install-create -r -S \\d+")) {
            ExecResult(0, "Success: created install session [$sessionId]\n", "", false, 1)
        }
        h.session.recording.on(Regex("cmd package install-write -S \\d+ $sessionId \\S+ /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(1, "Failure [INSTALL_FAILED_INVALID_APK]\n", "", false, 1)
        }
        h.session.recording.on(Regex("rm -f /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(0, "", "", false, 1)
        }
        h.session.recording.on("cmd package install-abandon $sessionId", "Success\n")

        val xapk = File(root, "bundle.xapk")
        writeBundle(xapk, listOf(128, 64))
        machine.dispatch(
            TvInstallFilesIntent.EnqueueFiles(
                listOf(LocalInstallFile("xapk-fail-write", "bundle.xapk", xapk.absolutePath, xapk.length())),
            ),
        )
        machine.dispatch(TvInstallFilesIntent.StartQueue)
        machine.awaitQueueDone()

        val failed = assertIs<InstallItemStatus.Failed>(machine.state.value.queue.single().status)
        assertEquals(InstallFailureReason.INSTALL_FAILED, failed.reason)
        assertNotNull(failed.detail)
        assertTrue(failed.detail!!.contains("INSTALL_FAILED_INVALID_APK"))
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it == listOf("cmd", "package", "install-abandon", sessionId.toString()) })
        assertTrue(commands.none { it.take(3) == listOf("cmd", "package", "install-commit") })
        assertEquals(1, commands.count { it.take(3) == listOf("cmd", "package", "install-write") })
    }

    @Test
    fun failedSplitCommitAbandonsInstallSession() = withMachine { h, _, machine, root ->
        val sessionId = 778L
        h.session.recording.on("mkdir -p /data/local/tmp/cleanyourtv", "")
        h.session.recording.on(Regex("cmd package install-create -r -S \\d+")) {
            ExecResult(0, "Success: created install session [$sessionId]\n", "", false, 1)
        }
        h.session.recording.on(Regex("cmd package install-write -S \\d+ $sessionId \\S+ /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(0, "Success: streamed bytes\n", "", false, 1)
        }
        h.session.recording.on(Regex("rm -f /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(0, "", "", false, 1)
        }
        h.session.recording.on(
            "cmd package install-commit $sessionId",
            "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]\n",
            exit = 1,
        )
        h.session.recording.on("cmd package install-abandon $sessionId", "Success\n")

        val xapk = File(root, "bundle.xapk")
        writeBundle(xapk, listOf(128, 64))
        machine.dispatch(
            TvInstallFilesIntent.EnqueueFiles(
                listOf(LocalInstallFile("xapk-fail-commit", "bundle.xapk", xapk.absolutePath, xapk.length())),
            ),
        )
        machine.dispatch(TvInstallFilesIntent.StartQueue)
        machine.awaitQueueDone()

        val failed = assertIs<InstallItemStatus.Failed>(machine.state.value.queue.single().status)
        assertEquals(InstallFailureReason.INSTALL_FAILED, failed.reason)
        assertTrue(failed.detail!!.contains("INSTALL_FAILED_INSUFFICIENT_STORAGE"))
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it == listOf("cmd", "package", "install-abandon", sessionId.toString()) })
        assertEquals(1, commands.count { it.take(3) == listOf("cmd", "package", "install-commit") })
        assertEquals(2, commands.count { it.take(2) == listOf("rm", "-f") })
    }

    @Test
    fun batchQueueContinuesAfterCorruptBundle() = withMachine { h, _, machine, root ->
        h.recordSplitSuccess(555L)
        val validApk = File(root, "valid.apk")
        writeApk(validApk)
        val corrupt = File(root, "corrupt.xapk")
        corrupt.writeText("this is not a zip archive")
        val validApks = File(root, "valid.apks")
        writeBundle(validApks, listOf(128, 64))

        machine.dispatch(
            TvInstallFilesIntent.EnqueueFiles(
                listOf(
                    LocalInstallFile("valid-apk", "valid.apk", validApk.absolutePath, validApk.length()),
                    LocalInstallFile("corrupt-xapk", "corrupt.xapk", corrupt.absolutePath, corrupt.length()),
                    LocalInstallFile("valid-apks", "valid.apks", validApks.absolutePath, validApks.length()),
                ),
            ),
        )
        machine.dispatch(TvInstallFilesIntent.StartQueue)
        machine.awaitQueueDone()

        val queue = machine.state.value.queue
        assertEquals(3, queue.size)
        assertEquals(InstallItemStatus.Installed, queue[0].status)
        val failed = assertIs<InstallItemStatus.Failed>(queue[1].status)
        assertEquals(InstallFailureReason.CORRUPT_ARCHIVE, failed.reason)
        assertNotNull(failed.detail)
        assertEquals(InstallItemStatus.Installed, queue[2].status)
        assertEquals(
            1,
            h.session.calls.count { it is FakeTvSession.Call.InstallStream },
        )
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertEquals(1, commands.count { it.take(3) == listOf("cmd", "package", "install-commit") })
    }

    @Test
    fun refreshDirParsesLsLaEntries() = withMachine { h, _, machine, _ ->
        h.session.recording.on(
            "ls -la /sdcard",
            """
            total 24
            -rw-r--r-- 1 root root 123 2026-01-01 12:00 movie.mp4
            drwxr-xr-x 4 root root 4096 2026-01-01 12:00 Movies
            lrwxrwxrwx 1 root root 10 2026-01-01 12:00 link -> /sdcard/foo
            """.trimIndent(),
        )
        machine.dispatch(TvInstallFilesIntent.RefreshDir)
        machine.awaitDirLoaded()
        val state = machine.state.value
        assertNull(state.dirError)
        assertEquals(3, state.entries.size)
        assertTrue(state.entries.any { it.name == "movie.mp4" && !it.isDirectory && it.sizeBytes == 123L })
        assertTrue(state.entries.any { it.name == "Movies" && it.isDirectory })
        assertTrue(state.entries.any { it.name == "link" && it.isSymlink })
    }

    @Test
    fun openDirRejectsTraversalAndOutsideRoot() = withMachine { h, _, machine, _ ->
        for (bad in listOf("/sdcard/../data", "/system")) {
            machine.dispatch(TvInstallFilesIntent.OpenDir(bad))
            val state = machine.state.value
            assertEquals(TvFileError.INVALID_PATH, state.dirError)
            assertEquals(TvStoragePath.ROOT, state.currentDir.value)
        }
        assertTrue(h.session.execLines.isEmpty())
    }

    @Test
    fun uploadFileStagesBlobMovesToTvAndRefreshes() = withMachine { h, _, machine, _ ->
        h.session.recording.on("ls -la /sdcard/Download", "")
        machine.dispatch(TvInstallFilesIntent.OpenDir("/sdcard/Download"))
        machine.awaitDirLoaded()

        val bytes = "photo-bytes".encodeToByteArray()
        val blob = h.blobs.add(bytes)
        h.session.recording.on("mkdir -p /data/local/tmp/cleanyourtv", "")
        h.session.recording.on(Regex("mv /data/local/tmp/cleanyourtv/\\S+ /sdcard/Download/photo\\.jpg")) {
            ExecResult(0, "", "", false, 1)
        }
        h.session.recording.on(
            "ls -la /sdcard/Download",
            "-rw-r--r-- 1 root root ${bytes.size} 2026-01-01 12:00 photo.jpg\n",
        )

        machine.dispatch(TvInstallFilesIntent.UploadFile("photo.jpg", blob))
        machine.awaitTransfer()
        assertEquals(FileTransferStatus.Done("photo.jpg"), machine.state.value.transferStatus)
        val pushes = h.session.calls.filterIsInstance<FakeTvSession.Call.Push>()
        assertEquals(1, pushes.size)
        assertEquals(RemoteDir.TMP, pushes.single().dest.dir)
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it.size == 3 && it[0] == "mv" && it[2] == "/sdcard/Download/photo.jpg" })
        assertTrue(machine.state.value.entries.any { it.name == "photo.jpg" })
    }

    @Test
    fun downloadFileCopiesToStagePullsBytesAndCleansUp() = withMachine { h, _, machine, _ ->
        val bytes = "video-bytes".encodeToByteArray()
        val entry = TvFileEntry(
            name = "video.mp4",
            path = TvStoragePath.parse("/sdcard/Download/video.mp4")!!,
            isDirectory = false,
            sizeBytes = bytes.size.toLong(),
        )
        h.session.recording.on("mkdir -p /data/local/tmp/cleanyourtv", "")
        h.session.recording.on(
            Regex("cp /sdcard/Download/video\\.mp4 (/data/local/tmp/cleanyourtv/\\S+)"),
        ) { match ->
            h.session.files[match.groupValues[1]] = bytes
            ExecResult(0, "", "", false, 1)
        }
        h.session.recording.on(Regex("rm -f /data/local/tmp/cleanyourtv/\\S+")) {
            ExecResult(0, "", "", false, 1)
        }

        machine.dispatch(TvInstallFilesIntent.DownloadFile(entry))
        machine.awaitTransfer()
        assertEquals(FileTransferStatus.Done("video.mp4"), machine.state.value.transferStatus)
        val downloaded = assertNotNull(machine.state.value.downloadedFile)
        assertEquals("video.mp4", downloaded.name)
        assertTrue(bytes.contentEquals(downloaded.bytes))
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it.size == 3 && it[0] == "cp" && it[1] == "/sdcard/Download/video.mp4" })
        assertTrue(commands.any { it.size == 3 && it[0] == "rm" && it[1] == "-f" && it[2].startsWith("/data/local/tmp/cleanyourtv/") })
        assertTrue(h.session.calls.any { it is FakeTvSession.Call.Pull })
    }

    @Test
    fun requestRenameAndConfirmRenameRunsMvAndRefreshes() = withMachine { h, _, machine, _ ->
        h.session.recording.on(
            "ls -la /sdcard/Download",
            "-rw-r--r-- 1 root root 5 2026-01-01 12:00 old.txt\n",
        )
        machine.dispatch(TvInstallFilesIntent.OpenDir("/sdcard/Download"))
        machine.awaitDirLoaded()
        val entry = machine.state.value.entries.single()

        machine.dispatch(TvInstallFilesIntent.RequestRename(entry))
        assertEquals(entry, machine.state.value.pendingRename)
        assertTrue(h.session.execLines.map { ShellTokens.tokenize(it) }.none { it.firstOrNull() == "mv" })

        machine.dispatch(TvInstallFilesIntent.CancelRename)
        assertNull(machine.state.value.pendingRename)
        assertTrue(h.session.execLines.map { ShellTokens.tokenize(it) }.none { it.firstOrNull() == "mv" })

        machine.dispatch(TvInstallFilesIntent.RequestRename(entry))
        h.session.recording.on(Regex("mv /sdcard/Download/old\\.txt /sdcard/Download/new\\.txt")) {
            ExecResult(0, "", "", false, 1)
        }
        h.session.recording.on(
            "ls -la /sdcard/Download",
            "-rw-r--r-- 1 root root 5 2026-01-01 12:00 new.txt\n",
        )
        machine.dispatch(TvInstallFilesIntent.ConfirmRename("new.txt"))
        machine.awaitDirLoaded()
        assertNull(machine.state.value.pendingRename)
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it == listOf("mv", "/sdcard/Download/old.txt", "/sdcard/Download/new.txt") })
        assertTrue(machine.state.value.entries.any { it.name == "new.txt" })
    }

    @Test
    fun deleteOnlyRunsOnConfirmAndRefreshDir() = withMachine { h, _, machine, _ ->
        h.session.recording.on(
            "ls -la /sdcard/Download",
            "-rw-r--r-- 1 root root 5 2026-01-01 12:00 old.txt\n",
        )
        machine.dispatch(TvInstallFilesIntent.OpenDir("/sdcard/Download"))
        machine.awaitDirLoaded()
        val entry = machine.state.value.entries.single()

        machine.dispatch(TvInstallFilesIntent.RequestDelete(entry))
        assertEquals(entry, machine.state.value.pendingDelete)
        assertTrue(h.session.execLines.map { ShellTokens.tokenize(it) }.none { it.firstOrNull() == "rm" })

        machine.dispatch(TvInstallFilesIntent.CancelDelete)
        assertNull(machine.state.value.pendingDelete)
        assertTrue(h.session.execLines.map { ShellTokens.tokenize(it) }.none { it.firstOrNull() == "rm" })

        machine.dispatch(TvInstallFilesIntent.RequestDelete(entry))
        h.session.recording.on(Regex("rm -f /sdcard/Download/old\\.txt")) {
            ExecResult(0, "", "", false, 1)
        }
        h.session.recording.on("ls -la /sdcard/Download", "")
        machine.dispatch(TvInstallFilesIntent.ConfirmDelete)
        machine.awaitDirLoaded()
        assertNull(machine.state.value.pendingDelete)
        val commands = h.session.execLines.map { ShellTokens.tokenize(it) }
        assertTrue(commands.any { it == listOf("rm", "-f", "/sdcard/Download/old.txt") })
        assertEquals(2, commands.count { it == listOf("ls", "-la", "/sdcard/Download") })
        assertTrue(machine.state.value.entries.isEmpty())
    }
}
