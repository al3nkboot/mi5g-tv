package tv.cleanyour.core.ops

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.cleanyour.core.model.RemoteDir
import tv.cleanyour.core.model.RemotePath

class TvStoragePathTest {
    private val root = TvStoragePath.parse("/sdcard")!!
    private val download = TvStoragePath.parse("/sdcard/Download")!!

    @Test fun normalizesSdcardAndEmulatedStoragePaths() {
        assertEquals("/sdcard", TvStoragePath.ROOT)
        assertEquals("/sdcard", root.value)
        assertTrue(root.isRoot)
        assertEquals(
            listOf(
                "/sdcard",
                "/sdcard/Download",
                "/sdcard/Documents",
                "/sdcard/Movies",
                "/sdcard/Music",
                "/sdcard/Pictures",
                "/sdcard/cleanyourtv",
            ),
            TvStoragePath.QUICK_DIRS,
        )
        assertEquals("/sdcard", TvStoragePath.parse("/storage/emulated/0")!!.value)
        assertEquals("/sdcard/Download", TvStoragePath.parse("/storage/emulated/0/Download")!!.value)
        val file = TvStoragePath.parse("/storage/emulated/0/Download/My File.txt")!!
        assertEquals("/sdcard/Download/My File.txt", file.value)
        assertEquals("My File.txt", file.value.substringAfterLast('/'))
        assertEquals(download, file.parent())
        assertEquals(root, download.parent())
        assertNull(root.parent())
        assertEquals("/sdcard/Download/Movie.mkv", download.child("Movie.mkv")!!.value)
        assertFalse(download.isRoot)
        assertNull(download.child(""))
        assertNull(download.child("."))
        assertNull(download.child(".."))
        assertNull(download.child("a/b"))
        assertEquals("/sdcard/A B-c_d.1", root.child("A B-c_d.1")!!.value)
    }

    @Test fun rejectsTraversalRelativeAndForbiddenRoots() {
        val bad = listOf(
            "",
            ".",
            "..",
            "sdcard",
            "sdcard/Download",
            "/",
            "/data",
            "/data/app",
            "/system",
            "/proc/self",
            "/etc/passwd",
            "/sdcard/..",
            "/sdcard/../data",
            "/sdcard/./Download",
            "/sdcard//Download",
            "/sdcard/a/../b",
            "/sdcardx",
            "/storage/emulated/1/Download",
            "/storage/emulated/0foo",
        )
        for (raw in bad) assertNull("expected rejection for $raw", TvStoragePath.parse(raw))
    }

    @Test fun rejectsControlCharsAndShellMetacharacters() {
        val forbidden = listOf(
            "`", "$", ";", "|", "&", ">", "<", "(", ")", "'", "\"", "\\",
            "\u0000", "\n", "\r", "\t", "\u0007", "\u001b",
        )
        for (c in forbidden) {
            assertNull("expected rejection for char ${c.first().code}", TvStoragePath.parse("/sdcard/a${c}b"))
            assertNull("expected rejection in child for char ${c.first().code}", download.child("a${c}b"))
        }
        assertNull(TvStoragePath.parse("/sdcard/foo' OR 1=1"))
    }

    @Test fun shellLinesRefuseStorageRootForDestructiveOps() {
        val file = download.child("clip.mp4")!!
        val staged = RemotePath(RemoteDir.TMP, listOf("stage.apk"))

        assertEquals(
            listOf("ls", "-la", "/sdcard"),
            ShellTokens.tokenize(ShellRenderer.listTvDirLine(root).text),
        )
        assertEquals(
            listOf("rm", "-rf", "/sdcard/Download/clip.mp4"),
            ShellTokens.tokenize(ShellRenderer.deleteTvFileLine(file, true).text),
        )
        assertEquals(
            listOf("rm", "-f", "/sdcard/Download/clip.mp4"),
            ShellTokens.tokenize(ShellRenderer.deleteTvFileLine(file, false).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.deleteTvFileLine(root, true) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.deleteTvFileLine(root, false) }

        assertEquals(
            listOf("mv", "/sdcard/Download/clip.mp4", "/sdcard/Download/renamed.mp4"),
            ShellTokens.tokenize(ShellRenderer.renameTvFileLine(file, download.child("renamed.mp4")!!).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.renameTvFileLine(root, file) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.renameTvFileLine(file, root) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.renameTvFileLine(root, root) }

        assertEquals(
            listOf("mv", "/data/local/tmp/cleanyourtv/stage.apk", "/sdcard/Download/clip.mp4"),
            ShellTokens.tokenize(ShellRenderer.moveStageToTvPathLine(staged, file).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.moveStageToTvPathLine(staged, root) }

        assertEquals(
            listOf("cp", "/sdcard/Download/clip.mp4", "/data/local/tmp/cleanyourtv/stage.apk"),
            ShellTokens.tokenize(ShellRenderer.copyTvPathToStageLine(file, staged).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.copyTvPathToStageLine(root, staged) }

        assertEquals(
            listOf("mkdir", "-p", "/sdcard"),
            ShellTokens.tokenize(ShellRenderer.mkdirTvDirLine(root).text),
        )
        assertEquals(
            listOf("mkdir", "-p", "/sdcard/Download/New Folder"),
            ShellTokens.tokenize(ShellRenderer.mkdirTvDirLine(download.child("New Folder")!!).text),
        )
    }

    @Test fun parsesLsLaIncludingSymlinksSpacesAndDots() {
        val stdout = """
            total 24
            drwxrwx--x 2 root root 4096 2024-01-01 12:00 .
            drwxrwx--x 3 root root 4096 2024-01-01 12:00 ..
            -rw-rw---- 1 root root 1234 2024-01-01 12:00 My File.txt
            drwxrwx--x 2 root root 4096 2024-01-01 12:00 My Folder
            lrwxrwxrwx 1 root root 10 2024-01-01 12:00 shortcut -> My Folder/inside
            -rw-r--r-- 1 root root 5 2024-01-01 12:00 report.v2.pdf
            -rw-r--r-- 1 root root 5 2024-01-01 12:00 arrow -> file.txt
            -rw-r--r-- 1 root root 0 2024-01-01 12:00 bad;name
        """.trimIndent() + "\n"
        val entries = parseLsLa(download, stdout)
        assertEquals(listOf("My File.txt", "My Folder", "shortcut", "report.v2.pdf"), entries.map { it.name })
        assertEquals(entries, TvStoragePath.parseLsLa(download, stdout))

        val file = entries[0]
        assertFalse(file.isDirectory)
        assertFalse(file.isSymlink)
        assertEquals(1234L, file.sizeBytes)
        assertEquals("/sdcard/Download/My File.txt", file.path.value)

        val folder = entries[1]
        assertTrue(folder.isDirectory)
        assertFalse(folder.isSymlink)
        assertEquals(4096L, folder.sizeBytes)
        assertEquals("/sdcard/Download/My Folder", folder.path.value)

        val symlink = entries[2]
        assertFalse(symlink.isDirectory)
        assertTrue(symlink.isSymlink)
        assertEquals(10L, symlink.sizeBytes)
        assertEquals("shortcut", symlink.name)
        assertEquals("/sdcard/Download/shortcut", symlink.path.value)

        val regularFile = entries[3]
        assertFalse(regularFile.isDirectory)
        assertFalse(regularFile.isSymlink)
        assertEquals(5L, regularFile.sizeBytes)
        assertEquals("report.v2.pdf", regularFile.name)
        assertEquals("/sdcard/Download/report.v2.pdf", regularFile.path.value)
        assertTrue(entries.none { it.name == "arrow -> file.txt" })
        assertTrue(entries.none { it.name == "bad;name" })
    }

    @Test fun installSessionLinesAndParsing() {
        val staged = RemotePath(RemoteDir.TMP, listOf("base.apk"))
        assertEquals(
            listOf("cmd", "package", "install-create", "-r", "-S", "1234"),
            ShellTokens.tokenize(ShellRenderer.pmInstallCreateLine(1234).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallCreateLine(0) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallCreateLine(-1) }

        assertEquals(
            listOf(
                "cmd", "package", "install-write", "-S", "678", "12345", "base.apk",
                "/data/local/tmp/cleanyourtv/base.apk",
            ),
            ShellTokens.tokenize(ShellRenderer.pmInstallWriteLine(12345, 678, "base.apk", staged).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallWriteLine(-1, 1, "base.apk", staged) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallWriteLine(1, 0, "base.apk", staged) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallWriteLine(1, 1, "bad name.apk", staged) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallWriteLine(1, 1, "../base.apk", staged) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallWriteLine(1, 1, "a/b.apk", staged) }

        assertEquals(
            listOf("cmd", "package", "install-commit", "12345"),
            ShellTokens.tokenize(ShellRenderer.pmInstallCommitLine(12345).text),
        )
        assertEquals(
            listOf("cmd", "package", "install-abandon", "12345"),
            ShellTokens.tokenize(ShellRenderer.pmInstallAbandonLine(12345).text),
        )
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallCommitLine(-1) }
        assertThrows(IllegalArgumentException::class.java) { ShellRenderer.pmInstallAbandonLine(-1) }

        assertEquals(12345L, ShellRenderer.parseInstallSessionId("Success: created install session [12345]\n"))
        assertEquals(1L, ShellRenderer.parseInstallSessionId("note\nSuccess: created install session [1]\n"))
        assertNull(ShellRenderer.parseInstallSessionId("Failure [INSTALL_FAILED_INVALID_APK]"))
        assertNull(ShellRenderer.parseInstallSessionId("Success: created install session []"))
        assertNull(ShellRenderer.parseInstallSessionId("Success: created install session [-5]"))
    }
}
