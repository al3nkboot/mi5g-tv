package tv.cleanyour.feature.manage

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tv.cleanyour.core.flows.InstallFailureReason
import tv.cleanyour.core.flows.InstallItemStatus
import tv.cleanyour.core.flows.InstallQueueItem
import tv.cleanyour.core.flows.TvInstallFilesState
import tv.cleanyour.core.ops.TvFileEntry
import tv.cleanyour.core.ops.TvStoragePath

private val queueShotState = TvInstallFilesState(
    tvName = "Mi TV 4A",
    queue = listOf(
        InstallQueueItem(
            id = "apk-1",
            fileName = "Netflix-9.12.0.apk",
            localPath = "/tmp/Netflix-9.12.0.apk",
            sizeBytes = 24_500_000L,
            status = InstallItemStatus.Installed,
        ),
        InstallQueueItem(
            id = "xapk-2",
            fileName = "YouTube-TV-4.10.xapk",
            localPath = "/tmp/YouTube-TV-4.10.xapk",
            sizeBytes = 61_200_000L,
            status = InstallItemStatus.Installing(60),
        ),
        InstallQueueItem(
            id = "apk-3",
            fileName = "broken-bundle.apk",
            localPath = "/tmp/broken-bundle.apk",
            sizeBytes = 12_000_000L,
            status = InstallItemStatus.Failed(InstallFailureReason.CORRUPT_ARCHIVE, "central directory not found"),
        ),
    ),
    queueRunning = true,
)

private val downloadDir = TvStoragePath.parse("/sdcard/Download")!!
private val downloadEntries = listOf(
    TvFileEntry("Backups", downloadDir.child("Backups")!!, isDirectory = true, sizeBytes = 4096L),
    TvFileEntry("Receipts", downloadDir.child("Receipts")!!, isDirectory = true, sizeBytes = 4096L),
    TvFileEntry("movie-trailer.mp4", downloadDir.child("movie-trailer.mp4")!!, isDirectory = false, sizeBytes = 24_000_000L),
    TvFileEntry("notes.txt", downloadDir.child("notes.txt")!!, isDirectory = false, sizeBytes = 2_048L),
    TvFileEntry("shortcut", downloadDir.child("shortcut")!!, isDirectory = false, sizeBytes = 32L, isSymlink = true),
)

private val browserShotState = TvInstallFilesState(
    tvName = "Mi TV 4A",
    currentDir = downloadDir,
    entries = downloadEntries,
)

private val deleteConfirmShotState = browserShotState.copy(pendingDelete = downloadEntries[2])

object TvInstallFilesShots {
    private val tall = 1200.dp
    val all: List<Shot> = listOf(
        Shot("installfiles_queue", tall) {
            TvInstallFilesScreen(
                state = queueShotState,
                onIntent = {},
                onBack = {},
                onPickInstallFiles = {},
                onPickUploadFile = {},
                onSaveDownloaded = {},
                initialTab = TvInstallFilesTab.INSTALL_QUEUE,
            )
        },
        Shot("installfiles_browser", tall) {
            TvInstallFilesScreen(
                state = browserShotState,
                onIntent = {},
                onBack = {},
                onPickInstallFiles = {},
                onPickUploadFile = {},
                onSaveDownloaded = {},
                initialTab = TvInstallFilesTab.FILE_MANAGER,
            )
        },
        Shot("installfiles_delete_confirm", tall) {
            TvInstallFilesScreen(
                state = deleteConfirmShotState,
                onIntent = {},
                onBack = {},
                onPickInstallFiles = {},
                onPickUploadFile = {},
                onSaveDownloaded = {},
                initialTab = TvInstallFilesTab.FILE_MANAGER,
            )
        },
    )
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h2400dp-xhdpi")
class TvInstallFilesScreenshotTest(private val shot: Shot, private val variant: Variant) {
    @get:Rule val compose = createComposeRule()

    @Before fun fixedTimeZone() { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }

    @Test fun shot() = compose.shoot(shot, variant)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun params(): List<Array<Any>> = TvInstallFilesShots.all.flatMap { s -> Variant.entries.map { v -> arrayOf<Any>(s, v) } }
    }
}
