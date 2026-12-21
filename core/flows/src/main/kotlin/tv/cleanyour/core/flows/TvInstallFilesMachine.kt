package tv.cleanyour.core.flows

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.RemoteDir
import tv.cleanyour.core.model.RemotePath
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.ops.ShellRenderer
import tv.cleanyour.core.ops.SplitApkEntry
import tv.cleanyour.core.ops.SplitBundleError
import tv.cleanyour.core.ops.SplitBundleFormat
import tv.cleanyour.core.ops.SplitBundleParseResult
import tv.cleanyour.core.ops.SplitBundleParser
import tv.cleanyour.core.ops.TvFileEntry
import tv.cleanyour.core.ops.TvStoragePath
import tv.cleanyour.core.probe.TvShellRunner
import tv.cleanyour.core.session.InstallOutcome
import tv.cleanyour.core.session.TvSession

enum class InstallFailureReason {
    UNSUPPORTED_FORMAT, CORRUPT_ARCHIVE, EMPTY_BUNDLE, ZIP_SLIP, MANIFEST_MISMATCH,
    SIZE_LIMIT_EXCEEDED, UNREACHABLE, PUSH_FAILED, SESSION_CREATE_FAILED, INSTALL_FAILED, IO_ERROR,
}

sealed interface InstallItemStatus {
    data object Queued : InstallItemStatus
    data object Extracting : InstallItemStatus
    data class Installing(val percent: Int = 0) : InstallItemStatus
    data object Installed : InstallItemStatus
    data class Failed(val reason: InstallFailureReason, val detail: String? = null) : InstallItemStatus
}

data class LocalInstallFile(val id: String, val fileName: String, val localPath: String, val sizeBytes: Long)

data class InstallQueueItem(
    val id: String,
    val fileName: String,
    val localPath: String,
    val sizeBytes: Long,
    val status: InstallItemStatus = InstallItemStatus.Queued,
)

enum class TvFileError {
    UNREACHABLE, INVALID_PATH, LIST_FAILED, UPLOAD_FAILED, DOWNLOAD_FAILED,
    RENAME_FAILED, DELETE_FAILED, FILE_TOO_LARGE, SYMLINK_UNSUPPORTED,
}

sealed interface FileTransferStatus {
    data object Idle : FileTransferStatus
    data class Uploading(val name: String) : FileTransferStatus
    data class Downloading(val name: String) : FileTransferStatus
    data class Done(val name: String) : FileTransferStatus
    data class Failed(val name: String, val error: TvFileError) : FileTransferStatus
}

data class DownloadedTvFile(val name: String, val bytes: ByteArray)

data class TvInstallFilesState(
    val tvName: String = "",
    val queue: List<InstallQueueItem> = emptyList(),
    val queueRunning: Boolean = false,
    val currentDir: TvStoragePath = TvStoragePath.parse(TvStoragePath.ROOT)!!,
    val entries: List<TvFileEntry> = emptyList(),
    val dirLoading: Boolean = false,
    val dirError: TvFileError? = null,
    val pendingDelete: TvFileEntry? = null,
    val pendingRename: TvFileEntry? = null,
    val transferStatus: FileTransferStatus = FileTransferStatus.Idle,
    val downloadedFile: DownloadedTvFile? = null,
)

sealed interface TvInstallFilesIntent {
    data class EnqueueFiles(val files: List<LocalInstallFile>) : TvInstallFilesIntent
    data object StartQueue : TvInstallFilesIntent
    data class RemoveQueueItem(val id: String) : TvInstallFilesIntent
    data object ClearFinishedQueue : TvInstallFilesIntent
    data object RefreshDir : TvInstallFilesIntent
    data class OpenDir(val rawPath: String) : TvInstallFilesIntent
    data object NavigateUp : TvInstallFilesIntent
    data class UploadFile(val fileName: String, val blob: BlobRef) : TvInstallFilesIntent
    data class DownloadFile(val entry: TvFileEntry) : TvInstallFilesIntent
    data object ClearDownloadedFile : TvInstallFilesIntent
    data class RequestRename(val entry: TvFileEntry) : TvInstallFilesIntent
    data class ConfirmRename(val newName: String) : TvInstallFilesIntent
    data object CancelRename : TvInstallFilesIntent
    data class RequestDelete(val entry: TvFileEntry) : TvInstallFilesIntent
    data object ConfirmDelete : TvInstallFilesIntent
    data object CancelDelete : TvInstallFilesIntent
}

class TvInstallFilesMachine(
    private val d: ManageDeps,
    scope: CoroutineScope,
    private val tvId: TvId,
    private val workDir: File = File(System.getProperty("java.io.tmpdir"), "mi5g-split-work"),
    private val maxPullBytes: Long = 64L * 1024 * 1024,
) : Machine<TvInstallFilesState, TvInstallFilesIntent, ManageEffect>(TvInstallFilesState(), scope) {

    private data class TvLoaded(val name: String)
    private data class QueueStatusUpdate(val id: String, val status: InstallItemStatus)
    private data object QueueFinished
    private data class DirLoaded(val dir: TvStoragePath, val entries: List<TvFileEntry>)
    private data class DirFailed(val dir: TvStoragePath, val error: TvFileError)
    private data class TransferUpdated(val status: FileTransferStatus)
    private data class DownloadedReady(val file: DownloadedTvFile)

    init {
        scope.launch {
            d.tvs.tvs.collect { list ->
                list.firstOrNull { it.id == tvId }?.let { send(TvLoaded(it.nickname)) }
            }
        }
    }

    override fun reduce(state: TvInstallFilesState, event: Any): TvInstallFilesState = when (event) {
        is TvLoaded -> state.copy(tvName = event.name)
        is TvInstallFilesIntent.EnqueueFiles -> {
            val ids = state.queue.mapTo(mutableSetOf()) { it.id }
            val added = event.files.mapNotNull { file ->
                if (!ids.add(file.id)) null
                else InstallQueueItem(file.id, file.fileName, file.localPath, file.sizeBytes)
            }
            if (added.isEmpty()) state else state.copy(queue = state.queue + added)
        }
        TvInstallFilesIntent.StartQueue ->
            if (state.queueRunning) state else state.copy(queueRunning = true)
        is TvInstallFilesIntent.RemoveQueueItem ->
            state.copy(queue = state.queue.filterNot { it.id == event.id && it.status.isRemovable() })
        TvInstallFilesIntent.ClearFinishedQueue ->
            state.copy(queue = state.queue.filterNot {
                it.status is InstallItemStatus.Installed || it.status is InstallItemStatus.Failed
            })
        TvInstallFilesIntent.RefreshDir -> state.copy(dirLoading = true, dirError = null)
        is TvInstallFilesIntent.OpenDir ->
            TvStoragePath.parse(event.rawPath)?.let { dir ->
                state.copy(
                    currentDir = dir,
                    entries = emptyList(),
                    dirLoading = true,
                    dirError = null,
                    pendingDelete = null,
                    pendingRename = null,
                )
            } ?: state.copy(dirError = TvFileError.INVALID_PATH)
        TvInstallFilesIntent.NavigateUp ->
            state.currentDir.parent()?.let { dir ->
                state.copy(
                    currentDir = dir,
                    entries = emptyList(),
                    dirLoading = true,
                    dirError = null,
                    pendingDelete = null,
                    pendingRename = null,
                )
            } ?: state
        is TvInstallFilesIntent.UploadFile ->
            state.copy(transferStatus = FileTransferStatus.Uploading(event.fileName))
        is TvInstallFilesIntent.DownloadFile ->
            state.copy(
                transferStatus = FileTransferStatus.Downloading(event.entry.name),
                downloadedFile = null,
            )
        TvInstallFilesIntent.ClearDownloadedFile ->
            state.copy(
                downloadedFile = null,
                transferStatus = if (state.transferStatus is FileTransferStatus.Done) FileTransferStatus.Idle else state.transferStatus,
            )
        is TvInstallFilesIntent.RequestRename -> state.copy(pendingRename = event.entry)
        is TvInstallFilesIntent.ConfirmRename ->
            if (state.pendingRename == null) state else state.copy(pendingRename = null, dirLoading = true)
        TvInstallFilesIntent.CancelRename -> state.copy(pendingRename = null)
        is TvInstallFilesIntent.RequestDelete -> state.copy(pendingDelete = event.entry)
        TvInstallFilesIntent.ConfirmDelete -> {
            val target = state.pendingDelete
            when {
                target == null -> state
                target.path.isRoot -> state.copy(pendingDelete = null)
                else -> state.copy(pendingDelete = null, dirLoading = true)
            }
        }
        TvInstallFilesIntent.CancelDelete -> state.copy(pendingDelete = null)
        is QueueStatusUpdate -> state.copy(
            queue = state.queue.map { if (it.id == event.id) it.copy(status = event.status) else it },
        )
        QueueFinished -> state.copy(queueRunning = false)
        is DirLoaded -> if (event.dir == state.currentDir) {
            state.copy(entries = event.entries, dirLoading = false, dirError = null)
        } else state
        is DirFailed -> if (event.dir == state.currentDir) {
            state.copy(dirLoading = false, dirError = event.error)
        } else state
        is TransferUpdated -> state.copy(transferStatus = event.status)
        is DownloadedReady -> state.copy(downloadedFile = event.file)
        else -> state
    }

    override fun handle(event: Any, before: TvInstallFilesState, after: TvInstallFilesState) {
        when (event) {
            TvInstallFilesIntent.StartQueue -> if (!before.queueRunning) {
                scope.launch(Dispatchers.IO) { runQueue() }
            }
            TvInstallFilesIntent.RefreshDir -> scope.launch { refreshDir(after.currentDir) }
            is TvInstallFilesIntent.OpenDir -> if (after.dirError == null) {
                scope.launch { refreshDir(after.currentDir) }
            }
            TvInstallFilesIntent.NavigateUp ->
                if (after.currentDir != before.currentDir) scope.launch { refreshDir(after.currentDir) }
            is TvInstallFilesIntent.UploadFile -> scope.launch {
                uploadFile(after.currentDir, event.fileName, event.blob)
            }
            is TvInstallFilesIntent.DownloadFile -> scope.launch { downloadFile(event.entry) }
            is TvInstallFilesIntent.ConfirmRename -> {
                val entry = before.pendingRename ?: return
                scope.launch { confirmRename(after.currentDir, entry, event.newName) }
            }
            TvInstallFilesIntent.ConfirmDelete -> {
                val entry = before.pendingDelete ?: return
                if (entry.path.isRoot) return
                scope.launch { confirmDelete(after.currentDir, entry) }
            }
        }
    }

    private fun InstallItemStatus.isRemovable(): Boolean =
        this is InstallItemStatus.Queued || this is InstallItemStatus.Installed || this is InstallItemStatus.Failed

    private suspend fun runQueue() {
        try {
            val queued = state.value.queue.filter { it.status is InstallItemStatus.Queued }
            for (item in queued) {
                val current = state.value.queue.firstOrNull { it.id == item.id }
                if (current == null || current.status !is InstallItemStatus.Queued) continue
                if (!processItem(item)) {
                    for (rest in queued) {
                        val pending = state.value.queue.firstOrNull { it.id == rest.id }
                        if (pending != null && pending.status is InstallItemStatus.Queued) {
                            send(QueueStatusUpdate(rest.id, InstallItemStatus.Failed(InstallFailureReason.UNREACHABLE)))
                        }
                    }
                    break
                }
            }
        } finally {
            send(QueueFinished)
        }
    }

    // True: move on to the next queue item; false: the TV is unreachable, stop the batch.
    private suspend fun processItem(item: InstallQueueItem): Boolean {
        send(QueueStatusUpdate(item.id, InstallItemStatus.Extracting))
        val tempDir = File(workDir, "split-" + ShellRenderer.sha256Of(item.id.encodeToByteArray()).hex.take(16))
        try {
            val parsed = SplitBundleParser.parse(File(item.localPath), tempDir)
            if (parsed is SplitBundleParseResult.Err) {
                send(QueueStatusUpdate(item.id, InstallItemStatus.Failed(mapBundleError(parsed.error), parsed.detail)))
                return true
            }
            val plan = (parsed as SplitBundleParseResult.Ok).plan
            val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
            if (session == null) {
                send(QueueStatusUpdate(item.id, InstallItemStatus.Failed(InstallFailureReason.UNREACHABLE)))
                return false
            }
            if (plan.format == SplitBundleFormat.APK && plan.entries.size == 1) {
                installSingleApk(session, item, plan.entries.single())
            } else {
                installSplitBundle(session, item, plan.entries)
            }
            return true
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun installSingleApk(session: TvSession, item: InstallQueueItem, entry: SplitApkEntry) {
        val blob = blobFor(entry)
        if (blob == null) {
            send(QueueStatusUpdate(item.id, InstallItemStatus.Failed(InstallFailureReason.IO_ERROR, "cannot store APK")))
            return
        }
        send(QueueStatusUpdate(item.id, InstallItemStatus.Installing(0)))
        if ("cmd" in session.identity.features) {
            val outcome = attempt { session.installStream(blob, blob.size) {} }.getOrNull()
            when (outcome) {
                is InstallOutcome.Installed -> send(QueueStatusUpdate(item.id, InstallItemStatus.Installed))
                is InstallOutcome.Failed -> send(
                    QueueStatusUpdate(
                        item.id,
                        InstallItemStatus.Failed(
                            InstallFailureReason.INSTALL_FAILED,
                            installDetail(outcome.detail.ifBlank { outcome.code }),
                        ),
                    ),
                )
                null -> send(
                    QueueStatusUpdate(
                        item.id,
                        InstallItemStatus.Failed(InstallFailureReason.INSTALL_FAILED),
                    ),
                )
            }
            return
        }
        val remoteApk = RemotePath(RemoteDir.TMP, listOf(tmpName("apk", blob.sha256.hex, ".apk")))
        try {
            attempt { TvShellRunner.run(session, ShellRenderer.mkdirTmpLine()) }
            val pushed = attempt { session.push(blob, remoteApk) {} }.getOrNull()
            if (pushed == null) {
                send(QueueStatusUpdate(item.id, InstallItemStatus.Failed(InstallFailureReason.PUSH_FAILED)))
                return
            }
            val res = attempt {
                TvShellRunner.run(session, ShellRenderer.pmInstallLine(remoteApk), timeoutMs = ShellRenderer.T_INSTALL)
            }.getOrNull()
            val out = (res?.stdout.orEmpty() + "\n" + res?.stderr.orEmpty())
            if (res != null && res.exit == 0 && "Success" in out) {
                send(QueueStatusUpdate(item.id, InstallItemStatus.Installed))
            } else {
                send(
                    QueueStatusUpdate(
                        item.id,
                        InstallItemStatus.Failed(InstallFailureReason.INSTALL_FAILED, installDetail(out)),
                    ),
                )
            }
        } finally {
            withContext(NonCancellable) {
                attempt { TvShellRunner.run(session, ShellRenderer.removeTmpLine(remoteApk)) }
            }
        }
    }

    private suspend fun installSplitBundle(session: TvSession, item: InstallQueueItem, entries: List<SplitApkEntry>) {
        val total = entries.sumOf { it.sizeBytes }
        if (total <= 0L) {
            send(
                QueueStatusUpdate(
                    item.id,
                    InstallItemStatus.Failed(InstallFailureReason.EMPTY_BUNDLE, "bundle has no APK bytes"),
                ),
            )
            return
        }
        attempt { TvShellRunner.run(session, ShellRenderer.mkdirTmpLine()) }
        send(QueueStatusUpdate(item.id, InstallItemStatus.Installing(0)))
        val create = attempt {
            TvShellRunner.run(session, ShellRenderer.pmInstallCreateLine(total), timeoutMs = ShellRenderer.T_INSTALL)
        }.getOrNull()
        val createOut = (create?.stdout.orEmpty() + "\n" + create?.stderr.orEmpty())
        val sessionId = create?.takeIf { it.exit == 0 }?.let { ShellRenderer.parseInstallSessionId(createOut) }
        if (sessionId == null) {
            send(
                QueueStatusUpdate(
                    item.id,
                    InstallItemStatus.Failed(InstallFailureReason.SESSION_CREATE_FAILED, installDetail(createOut)),
                ),
            )
            return
        }

        val staged = mutableListOf<RemotePath>()
        var success = false
        try {
            var done = 0L
            for ((index, entry) in entries.withIndex()) {
                val blob = blobFor(entry)
                if (blob == null) {
                    send(
                        QueueStatusUpdate(
                            item.id,
                            InstallItemStatus.Failed(InstallFailureReason.IO_ERROR, "cannot store split ${entry.splitName}"),
                        ),
                    )
                    return
                }
                val stage = RemotePath(RemoteDir.TMP, listOf(tmpName("split-$index", entry.sha256.hex, ".apk")))
                staged += stage
                val pushed = attempt { session.push(blob, stage) {} }.getOrNull()
                if (pushed == null) {
                    send(
                        QueueStatusUpdate(
                            item.id,
                            InstallItemStatus.Failed(InstallFailureReason.PUSH_FAILED, entry.splitName),
                        ),
                    )
                    return
                }
                val write = try {
                    attempt {
                        TvShellRunner.run(
                            session,
                            ShellRenderer.pmInstallWriteLine(sessionId, entry.sizeBytes, entry.splitName, stage),
                            timeoutMs = ShellRenderer.T_INSTALL,
                        )
                    }.getOrNull()
                } finally {
                    withContext(NonCancellable) { removeTmp(session, stage) }
                    staged.remove(stage)
                }
                val writeOut = (write?.stdout.orEmpty() + "\n" + write?.stderr.orEmpty())
                if (write == null || write.exit != 0 || "Success" !in writeOut) {
                    send(
                        QueueStatusUpdate(
                            item.id,
                            InstallItemStatus.Failed(
                                InstallFailureReason.INSTALL_FAILED,
                                installDetail(writeOut) ?: entry.splitName,
                            ),
                        ),
                    )
                    return
                }
                done += entry.sizeBytes
                val percent = ((done * 100L) / total).toInt().coerceIn(0, 100)
                send(QueueStatusUpdate(item.id, InstallItemStatus.Installing(percent)))
            }

            val commit = attempt {
                TvShellRunner.run(session, ShellRenderer.pmInstallCommitLine(sessionId), timeoutMs = ShellRenderer.T_INSTALL)
            }.getOrNull()
            val commitOut = (commit?.stdout.orEmpty() + "\n" + commit?.stderr.orEmpty())
            if (commit != null && commit.exit == 0 && "Success" in commitOut) {
                success = true
                send(QueueStatusUpdate(item.id, InstallItemStatus.Installed))
            } else {
                send(
                    QueueStatusUpdate(
                        item.id,
                        InstallItemStatus.Failed(InstallFailureReason.INSTALL_FAILED, installDetail(commitOut)),
                    ),
                )
            }
        } finally {
            if (!success) {
                withContext(NonCancellable) {
                    attempt { TvShellRunner.run(session, ShellRenderer.pmInstallAbandonLine(sessionId)) }
                    for (stage in staged) removeTmp(session, stage)
                }
            }
        }
    }

    private suspend fun blobFor(entry: SplitApkEntry): BlobRef? = attempt {
        entry.file.inputStream().use { input -> d.blobs.put(entry.sha256, input, entry.sizeBytes) }
    }.getOrNull()

    private fun mapBundleError(error: SplitBundleError): InstallFailureReason = when (error) {
        SplitBundleError.UNSUPPORTED_FORMAT -> InstallFailureReason.UNSUPPORTED_FORMAT
        SplitBundleError.CORRUPT_ARCHIVE -> InstallFailureReason.CORRUPT_ARCHIVE
        SplitBundleError.EMPTY_BUNDLE -> InstallFailureReason.EMPTY_BUNDLE
        SplitBundleError.ZIP_SLIP -> InstallFailureReason.ZIP_SLIP
        SplitBundleError.MANIFEST_MISMATCH -> InstallFailureReason.MANIFEST_MISMATCH
        SplitBundleError.SIZE_LIMIT_EXCEEDED -> InstallFailureReason.SIZE_LIMIT_EXCEEDED
        SplitBundleError.IO_ERROR -> InstallFailureReason.IO_ERROR
    }

    private fun installDetail(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return PmInstallErrors.format(trimmed, isArabic = false) ?: trimmed.take(240)
    }

    private fun tmpName(prefix: String, key: String, ext: String): String =
        "$prefix-${ShellRenderer.sha256Of(key.encodeToByteArray()).hex.take(24)}$ext"

    private suspend fun removeTmp(session: TvSession, path: RemotePath) {
        attempt { TvShellRunner.run(session, ShellRenderer.removeTmpLine(path)) }
    }

    private suspend fun refreshDir(dir: TvStoragePath) {
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(DirFailed(dir, TvFileError.UNREACHABLE))
            return
        }
        val res = attempt { TvShellRunner.run(session, ShellRenderer.listTvDirLine(dir)) }.getOrNull()
        if (res == null || res.exit != 0) {
            send(DirFailed(dir, TvFileError.LIST_FAILED))
            return
        }
        send(DirLoaded(dir, TvStoragePath.parseLsLa(dir, res.stdout)))
    }

    private suspend fun uploadFile(dir: TvStoragePath, fileName: String, blob: BlobRef) {
        val child = dir.child(fileName)
        if (child == null) {
            send(TransferUpdated(FileTransferStatus.Failed(fileName, TvFileError.INVALID_PATH)))
            return
        }
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(TransferUpdated(FileTransferStatus.Failed(fileName, TvFileError.UNREACHABLE)))
            return
        }
        val stage = RemotePath(RemoteDir.TMP, listOf(tmpName("upload", blob.sha256.hex, ".tmp")))
        attempt { TvShellRunner.run(session, ShellRenderer.mkdirTmpLine()) }
        val pushed = attempt { session.push(blob, stage) {} }.getOrNull()
        if (pushed == null) {
            withContext(NonCancellable) { removeTmp(session, stage) }
            send(TransferUpdated(FileTransferStatus.Failed(fileName, TvFileError.UPLOAD_FAILED)))
            return
        }
        val move = attempt { TvShellRunner.run(session, ShellRenderer.moveStageToTvPathLine(stage, child)) }.getOrNull()
        if (move == null || move.exit != 0) {
            withContext(NonCancellable) { removeTmp(session, stage) }
            send(TransferUpdated(FileTransferStatus.Failed(fileName, TvFileError.UPLOAD_FAILED)))
            return
        }
        refreshDir(dir)
        send(TransferUpdated(FileTransferStatus.Done(fileName)))
    }

    private suspend fun downloadFile(entry: TvFileEntry) {
        val error = when {
            entry.isDirectory -> TvFileError.INVALID_PATH
            entry.isSymlink -> TvFileError.SYMLINK_UNSUPPORTED
            entry.sizeBytes > maxPullBytes -> TvFileError.FILE_TOO_LARGE
            else -> null
        }
        if (error != null) {
            send(TransferUpdated(FileTransferStatus.Failed(entry.name, error)))
            return
        }
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(TransferUpdated(FileTransferStatus.Failed(entry.name, TvFileError.UNREACHABLE)))
            return
        }
        val stage = RemotePath(RemoteDir.TMP, listOf(tmpName("download", entry.path.value, ".tmp")))
        val bytes = try {
            attempt { TvShellRunner.run(session, ShellRenderer.mkdirTmpLine()) }
            val copied = attempt {
                TvShellRunner.run(session, ShellRenderer.copyTvPathToStageLine(entry.path, stage))
            }.getOrNull()
            if (copied == null || copied.exit != 0) null
            else attempt { session.pull(stage, maxPullBytes) }.getOrNull()
        } finally {
            withContext(NonCancellable) { removeTmp(session, stage) }
        }
        if (bytes == null) {
            send(TransferUpdated(FileTransferStatus.Failed(entry.name, TvFileError.DOWNLOAD_FAILED)))
            return
        }
        send(DownloadedReady(DownloadedTvFile(entry.name, bytes)))
        send(TransferUpdated(FileTransferStatus.Done(entry.name)))
    }

    private suspend fun confirmRename(dir: TvStoragePath, entry: TvFileEntry, newName: String) {
        val to = dir.child(newName)
        if (to == null) {
            send(DirFailed(dir, TvFileError.INVALID_PATH))
            return
        }
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(DirFailed(dir, TvFileError.UNREACHABLE))
            return
        }
        val res = attempt { TvShellRunner.run(session, ShellRenderer.renameTvFileLine(entry.path, to)) }.getOrNull()
        if (res == null || res.exit != 0) {
            send(DirFailed(dir, TvFileError.RENAME_FAILED))
            return
        }
        refreshDir(dir)
    }

    private suspend fun confirmDelete(dir: TvStoragePath, entry: TvFileEntry) {
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (session == null) {
            send(DirFailed(dir, TvFileError.UNREACHABLE))
            return
        }
        val res = attempt {
            TvShellRunner.run(session, ShellRenderer.deleteTvFileLine(entry.path, recursive = entry.isDirectory))
        }.getOrNull()
        if (res == null || res.exit != 0) {
            send(DirFailed(dir, TvFileError.DELETE_FAILED))
            return
        }
        refreshDir(dir)
    }
}
