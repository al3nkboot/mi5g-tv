@file:OptIn(ExperimentalLayoutApi::class)

package tv.cleanyour.feature.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import tv.cleanyour.core.flows.DownloadedTvFile
import tv.cleanyour.core.flows.FileTransferStatus
import tv.cleanyour.core.flows.InstallFailureReason
import tv.cleanyour.core.flows.InstallItemStatus
import tv.cleanyour.core.flows.InstallQueueItem
import tv.cleanyour.core.ops.TvFileEntry
import tv.cleanyour.core.flows.TvFileError
import tv.cleanyour.core.flows.TvInstallFilesIntent
import tv.cleanyour.core.flows.TvInstallFilesState
import tv.cleanyour.core.ops.TvStoragePath
import tv.cleanyour.ui.design.component.ActionColumn
import tv.cleanyour.ui.design.component.Banner
import tv.cleanyour.ui.design.component.BannerTone
import tv.cleanyour.ui.design.component.ChipMark
import tv.cleanyour.ui.design.component.CytTopBar
import tv.cleanyour.ui.design.component.Gap
import tv.cleanyour.ui.design.component.GlassChip
import tv.cleanyour.ui.design.component.ListDivider
import tv.cleanyour.ui.design.component.ListGroup
import tv.cleanyour.ui.design.component.PrimaryButton
import tv.cleanyour.ui.design.component.ProgressBar
import tv.cleanyour.ui.design.component.ScreenScaffold
import tv.cleanyour.ui.design.component.ScreenTitle
import tv.cleanyour.ui.design.component.SecondaryButton
import tv.cleanyour.ui.design.component.SmallGlassButton
import tv.cleanyour.ui.design.component.Spinner
import tv.cleanyour.ui.design.component.TertiaryButton
import tv.cleanyour.ui.design.theme.CytTheme
import tv.cleanyour.ui.design.theme.Glow

enum class TvInstallFilesTab { INSTALL_QUEUE, FILE_MANAGER }

@Composable
fun TvInstallFilesScreen(
    state: TvInstallFilesState,
    onIntent: (TvInstallFilesIntent) -> Unit,
    onBack: () -> Unit,
    onPickInstallFiles: () -> Unit,
    onPickUploadFile: () -> Unit,
    onSaveDownloaded: (DownloadedTvFile) -> Unit,
    modifier: Modifier = Modifier,
    initialTab: TvInstallFilesTab = TvInstallFilesTab.INSTALL_QUEUE,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(stringResource(R.string.installfiles_title), Modifier.padding(top = 20.dp))
        if (state.tvName.isNotBlank()) {
            Body(state.tvName, Modifier.padding(top = 4.dp, start = 4.dp))
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassChip(
                text = stringResource(R.string.installfiles_tab_queue),
                mark = if (tab == TvInstallFilesTab.INSTALL_QUEUE) ChipMark.DOT_SUCCESS else ChipMark.NONE,
                onClick = { tab = TvInstallFilesTab.INSTALL_QUEUE },
            )
            GlassChip(
                text = stringResource(R.string.installfiles_tab_files),
                mark = if (tab == TvInstallFilesTab.FILE_MANAGER) ChipMark.DOT_SUCCESS else ChipMark.NONE,
                onClick = { tab = TvInstallFilesTab.FILE_MANAGER },
            )
        }
        when (tab) {
            TvInstallFilesTab.INSTALL_QUEUE -> InstallQueueTab(state, onIntent, onPickInstallFiles)
            TvInstallFilesTab.FILE_MANAGER -> FileManagerTab(state, onIntent, onPickUploadFile, onSaveDownloaded)
        }
    }

    state.pendingRename?.let { pending ->
        var newName by remember(pending) { mutableStateOf(pending.name) }
        val c = CytTheme.colors
        AlertDialog(
            onDismissRequest = { onIntent(TvInstallFilesIntent.CancelRename) },
            title = {
                Text(stringResource(R.string.installfiles_rename_title), color = c.textPrimary, style = CytTheme.type.titleLarge)
            },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(120) },
                    label = { Text(stringResource(R.string.installfiles_rename_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CytTheme.shapes.small,
                    textStyle = CytTheme.type.bodyLarge,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary,
                        focusedContainerColor = c.surface1, unfocusedContainerColor = c.surface1,
                        focusedBorderColor = c.accent, unfocusedBorderColor = c.outlineStrong,
                        focusedLabelColor = c.accent, unfocusedLabelColor = c.textSecondary,
                        cursorColor = c.accent,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onIntent(TvInstallFilesIntent.ConfirmRename(newName)) },
                    enabled = newName.isNotBlank(),
                ) { Text(stringResource(R.string.installfiles_rename_confirm), color = if (newName.isNotBlank()) c.accent else c.textTertiary) }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(TvInstallFilesIntent.CancelRename) }) {
                    Text(stringResource(R.string.installfiles_cancel), color = c.textSecondary)
                }
            },
            shape = CytTheme.shapes.medium,
            containerColor = c.surface1,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
        )
    }

    state.pendingDelete?.let { pending ->
        val c = CytTheme.colors
        AlertDialog(
            onDismissRequest = { onIntent(TvInstallFilesIntent.CancelDelete) },
            title = {
                Text(stringResource(R.string.installfiles_delete_title), color = c.textPrimary, style = CytTheme.type.titleLarge)
            },
            text = {
                Text(
                    msg(R.string.installfiles_delete_body, "name" to pending.name),
                    color = c.textSecondary,
                    style = CytTheme.type.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { onIntent(TvInstallFilesIntent.ConfirmDelete) }) {
                    Text(stringResource(R.string.installfiles_delete_confirm), color = c.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(TvInstallFilesIntent.CancelDelete) }) {
                    Text(stringResource(R.string.installfiles_cancel), color = c.textSecondary)
                }
            },
            shape = CytTheme.shapes.medium,
            containerColor = c.surface1,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
        )
    }
}

@Composable
private fun InstallQueueTab(
    state: TvInstallFilesState,
    onIntent: (TvInstallFilesIntent) -> Unit,
    onPickInstallFiles: () -> Unit,
) {
    SectionLabel(stringResource(R.string.installfiles_queue_section))
    ActionColumn {
        SecondaryButton(
            stringResource(R.string.installfiles_pick_files),
            onPickInstallFiles,
            guardObscured = false,
        )
        PrimaryButton(
            stringResource(R.string.installfiles_start_queue),
            { onIntent(TvInstallFilesIntent.StartQueue) },
            enabled = !state.queueRunning && state.queue.any { it.status is InstallItemStatus.Queued },
            loading = state.queueRunning,
        )
        TertiaryButton(
            stringResource(R.string.installfiles_clear_finished),
            { onIntent(TvInstallFilesIntent.ClearFinishedQueue) },
            enabled = state.queue.any { it.status is InstallItemStatus.Installed || it.status is InstallItemStatus.Failed },
            quiet = true,
        )
    }
    if (state.queue.isEmpty()) {
        Body(stringResource(R.string.installfiles_queue_empty), Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp))
    } else {
        ListGroup(Modifier.padding(top = 12.dp)) {
            state.queue.forEachIndexed { index, item ->
                if (index > 0) ListDivider()
                QueueItemRow(item, onIntent)
            }
        }
    }
    Gap(48.dp)
}

@Composable
private fun QueueItemRow(item: InstallQueueItem, onIntent: (TvInstallFilesIntent) -> Unit) {
    val c = CytTheme.colors
    val status = item.status
    val statusColor = when (status) {
        is InstallItemStatus.Installed -> c.success
        is InstallItemStatus.Failed -> c.danger
        else -> c.primary
    }
    val statusText = when (status) {
        InstallItemStatus.Queued -> stringResource(R.string.installfiles_status_queued)
        InstallItemStatus.Extracting -> stringResource(R.string.installfiles_status_extracting)
        is InstallItemStatus.Installing -> msg(R.string.installfiles_status_installing, "percent" to status.percent)
        InstallItemStatus.Installed -> stringResource(R.string.installfiles_status_installed)
        is InstallItemStatus.Failed -> installFailureText(status.reason)
    }
    val removable = status is InstallItemStatus.Queued || status is InstallItemStatus.Installed || status is InstallItemStatus.Failed
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(item.fileName, color = c.textPrimary, style = CytTheme.type.titleMedium)
        Text(formatSize(item.sizeBytes), color = c.textSecondary, style = CytTheme.type.bodySmall)
        Text(statusText, color = statusColor, style = CytTheme.type.bodyMedium.copy(fontWeight = FontWeight.Medium))
        if (status is InstallItemStatus.Installing) {
            ProgressBar(status.percent / 100f, Modifier.padding(vertical = 2.dp))
        }
        if (status is InstallItemStatus.Failed) {
            status.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                Text(detail, color = c.textSecondary, style = CytTheme.type.bodySmall)
            }
        }
        if (removable) {
            SmallGlassButton(
                stringResource(R.string.installfiles_remove),
                { onIntent(TvInstallFilesIntent.RemoveQueueItem(item.id)) },
                guardObscured = false,
            )
        }
    }
}

@Composable
private fun FileManagerTab(
    state: TvInstallFilesState,
    onIntent: (TvInstallFilesIntent) -> Unit,
    onPickUploadFile: () -> Unit,
    onSaveDownloaded: (DownloadedTvFile) -> Unit,
) {
    val c = CytTheme.colors
    SectionLabel(stringResource(R.string.installfiles_quick_dirs))
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TvStoragePath.QUICK_DIRS.forEach { raw ->
            val label = if (raw == TvStoragePath.ROOT) raw else raw.substringAfterLast('/')
            GlassChip(
                text = label,
                mark = if (state.currentDir.value == raw) ChipMark.DOT_SUCCESS else ChipMark.NONE,
                onClick = { onIntent(TvInstallFilesIntent.OpenDir(raw)) },
            )
        }
    }

    SectionLabel(stringResource(R.string.installfiles_current_dir))
    Text(
        state.currentDir.value,
        Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        color = c.textPrimary,
        style = CytTheme.type.bodyMedium.copy(fontWeight = FontWeight.Medium),
    )
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SmallGlassButton(
            stringResource(R.string.installfiles_up),
            { onIntent(TvInstallFilesIntent.NavigateUp) },
            enabled = !state.currentDir.isRoot,
            guardObscured = false,
        )
        SmallGlassButton(
            stringResource(R.string.installfiles_refresh),
            { onIntent(TvInstallFilesIntent.RefreshDir) },
            guardObscured = false,
        )
        SmallGlassButton(
            stringResource(R.string.installfiles_upload),
            onPickUploadFile,
            guardObscured = false,
        )
    }

    when (val transfer = state.transferStatus) {
        FileTransferStatus.Idle -> {}
        is FileTransferStatus.Uploading -> Banner(
            msg(R.string.installfiles_transfer_uploading, "name" to transfer.name),
            BannerTone.INFO,
            Modifier.padding(top = 12.dp),
        )
        is FileTransferStatus.Downloading -> Banner(
            msg(R.string.installfiles_transfer_downloading, "name" to transfer.name),
            BannerTone.INFO,
            Modifier.padding(top = 12.dp),
        )
        is FileTransferStatus.Done -> Banner(
            msg(R.string.installfiles_transfer_saved, "name" to transfer.name),
            BannerTone.SUCCESS,
            Modifier.padding(top = 12.dp),
        )
        is FileTransferStatus.Failed -> Banner(
            msg(R.string.installfiles_transfer_failed, "name" to transfer.name, "error" to tvFileErrorText(transfer.error)),
            BannerTone.DANGER,
            Modifier.padding(top = 12.dp),
        )
    }

    state.downloadedFile?.let { file ->
        PrimaryButton(
            text = msg(R.string.installfiles_save_download, "name" to file.name),
            onClick = { onSaveDownloaded(file) },
            modifier = Modifier.padding(top = 12.dp),
            guardObscured = false,
        )
    }

    state.dirError?.let { error ->
        Banner(tvFileErrorText(error), BannerTone.DANGER, Modifier.padding(top = 12.dp))
    }

    when {
        state.dirLoading -> Box(Modifier.fillMaxWidth().padding(top = 20.dp), contentAlignment = Alignment.Center) {
            Spinner(size = 24.dp)
        }
        state.entries.isEmpty() -> Body(
            stringResource(R.string.installfiles_empty_folder),
            Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
        )
        else -> ListGroup(Modifier.padding(top = 12.dp)) {
            state.entries.forEachIndexed { index, entry ->
                if (index > 0) ListDivider()
                FileEntryRow(entry, onIntent)
            }
        }
    }
    Gap(48.dp)
}

@Composable
private fun FileEntryRow(entry: TvFileEntry, onIntent: (TvInstallFilesIntent) -> Unit) {
    val c = CytTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().then(
                if (entry.isDirectory) {
                    Modifier.clickable(role = Role.Button) { onIntent(TvInstallFilesIntent.OpenDir(entry.path.value)) }
                } else {
                    Modifier
                },
            ),
        ) {
            Text(entry.name, color = c.textPrimary, style = CytTheme.type.titleMedium)
            if (!entry.isDirectory) {
                Text(formatSize(entry.sizeBytes), color = c.textSecondary, style = CytTheme.type.bodySmall)
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!entry.isDirectory) {
                SmallGlassButton(
                    stringResource(R.string.installfiles_download),
                    { onIntent(TvInstallFilesIntent.DownloadFile(entry)) },
                    enabled = !entry.isSymlink,
                )
            }
            if (!entry.isDirectory || !entry.isSymlink) {
                SmallGlassButton(
                    stringResource(R.string.installfiles_rename),
                    { onIntent(TvInstallFilesIntent.RequestRename(entry)) },
                )
                SmallGlassButton(
                    stringResource(R.string.installfiles_delete),
                    { onIntent(TvInstallFilesIntent.RequestDelete(entry)) },
                )
            }
        }
    }
}

@Composable
private fun installFailureText(reason: InstallFailureReason): String = stringResource(
    when (reason) {
        InstallFailureReason.UNSUPPORTED_FORMAT -> R.string.installfiles_error_unsupported_format
        InstallFailureReason.CORRUPT_ARCHIVE -> R.string.installfiles_error_corrupt_archive
        InstallFailureReason.EMPTY_BUNDLE -> R.string.installfiles_error_empty_bundle
        InstallFailureReason.ZIP_SLIP -> R.string.installfiles_error_zip_slip
        InstallFailureReason.MANIFEST_MISMATCH -> R.string.installfiles_error_manifest_mismatch
        InstallFailureReason.SIZE_LIMIT_EXCEEDED -> R.string.installfiles_error_size_limit_exceeded
        InstallFailureReason.UNREACHABLE -> R.string.installfiles_error_unreachable
        InstallFailureReason.PUSH_FAILED -> R.string.installfiles_error_push_failed
        InstallFailureReason.SESSION_CREATE_FAILED -> R.string.installfiles_error_session_create_failed
        InstallFailureReason.INSTALL_FAILED -> R.string.installfiles_error_install_failed
        InstallFailureReason.IO_ERROR -> R.string.installfiles_error_io
    },
)

@Composable
private fun tvFileErrorText(error: TvFileError): String = stringResource(
    when (error) {
        TvFileError.UNREACHABLE -> R.string.installfiles_file_error_unreachable
        TvFileError.INVALID_PATH -> R.string.installfiles_file_error_invalid_path
        TvFileError.LIST_FAILED -> R.string.installfiles_file_error_list_failed
        TvFileError.UPLOAD_FAILED -> R.string.installfiles_file_error_upload_failed
        TvFileError.DOWNLOAD_FAILED -> R.string.installfiles_file_error_download_failed
        TvFileError.RENAME_FAILED -> R.string.installfiles_file_error_rename_failed
        TvFileError.DELETE_FAILED -> R.string.installfiles_file_error_delete_failed
        TvFileError.FILE_TOO_LARGE -> R.string.installfiles_file_error_file_too_large
        TvFileError.SYMLINK_UNSUPPORTED -> R.string.installfiles_file_error_symlink_unsupported
    },
)

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
