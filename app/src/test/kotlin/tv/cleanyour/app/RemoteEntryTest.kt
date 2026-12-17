package tv.cleanyour.app

import androidx.navigation3.runtime.NavKey
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The home-screen shortcut and widget: one explicit action, the most recently seen saved TV,
// Manage under its remote so Back lands where the full setup is.
class RemoteEntryTest {
    @Test fun onlyTheRemoteActionIsTaken() {
        assertTrue(RemoteEntry.isOpenRemote("tv.cleanyour.app.action.OPEN_REMOTE"))
        assertFalse(RemoteEntry.isOpenRemote(null))
        assertFalse(RemoteEntry.isOpenRemote("android.intent.action.MAIN"))
        assertFalse(RemoteEntry.isOpenRemote("android.intent.action.VIEW"))
        assertFalse(RemoteEntry.isOpenRemote("tv.cleanyour.app.action.OPEN_REMOTE.evil"))
    }

    @Test fun pendingRemoteOffersOncePerTap() {
        PendingRemote.requested.value = false
        assertFalse(PendingRemote.offer("android.intent.action.MAIN"))
        assertFalse(PendingRemote.requested.value)
        assertTrue(PendingRemote.offer(RemoteEntry.ACTION_OPEN_REMOTE))
        assertTrue(PendingRemote.requested.value)
        PendingRemote.requested.value = false
    }

    @Test fun theMostRecentlySeenTvIsTheTarget() {
        assertNull(RemoteEntry.targetTvId(emptyList()))
        assertEquals("b", RemoteEntry.targetTvId(listOf("a" to 10L, "b" to 30L, "c" to 20L)))
        assertEquals("only", RemoteEntry.targetTvId(listOf("only" to 0L)))
    }

    @Test fun applyRemotePutsManageUnderTheRemote() {
        val id = "0123456789abcdef"
        val stack = mutableListOf<NavKey>(Dest.Setup(), Dest.TvTools(id))
        assertTrue(applyRemote(stack, id))
        assertEquals(listOf<NavKey>(Dest.Manage(id), Dest.Remote(id)), stack)
        // Already on that remote (a second widget tap): no duplicate entry.
        assertTrue(applyRemote(stack, id))
        assertEquals(listOf<NavKey>(Dest.Manage(id), Dest.Remote(id)), stack)
    }

    @Test fun applyRemoteWithNoSavedTvLeavesTheStartScreen() {
        val stack = mutableListOf<NavKey>(Dest.Setup())
        assertFalse(applyRemote(stack, null))
        assertEquals(listOf<NavKey>(Dest.Setup()), stack)
    }

    @Test fun applyRemoteSwitchesTvFromAnotherRemote() {
        val a = "0123456789abcdef"; val b = "fedcba9876543210"
        val stack = mutableListOf<NavKey>(Dest.Manage(a), Dest.Remote(a))
        assertTrue(applyRemote(stack, b))
        assertEquals(listOf<NavKey>(Dest.Manage(b), Dest.Remote(b)), stack)
    }

    // The shortcut, widget and strings are wired to the same action, in Arabic and English.
    @Test fun shortcutWidgetAndStringsAgree() {
        val root = File(System.getProperty("cleanyourtv.repoRoot") ?: error("no repo root"))
        val shortcuts = File(root, "app/src/main/res/xml/shortcuts.xml").readText()
        assertTrue(RemoteEntry.ACTION_OPEN_REMOTE in shortcuts)
        assertTrue("tv.cleanyour.app.MainActivity" in shortcuts)
        assertTrue("@string/app_remote_shortcut_short" in shortcuts)
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue("android.app.shortcuts" in manifest)
        assertTrue(".RemoteWidgetProvider" in manifest)
        assertTrue("android.appwidget.action.APPWIDGET_UPDATE" in manifest)
        // No new permission for the shortcut or widget.
        assertFalse("INSTALL_SHORTCUT" in manifest)
        for (dir in listOf("values", "values-ar")) {
            val strings = File(root, "app/src/main/res/$dir/strings.xml").readText()
            for (name in listOf("app_remote_shortcut_short", "app_remote_shortcut_long",
                "app_remote_widget_title", "app_remote_widget_sub", "app_remote_widget_description")) {
                assertTrue("name=\"$name\"" in strings, "$dir is missing $name")
            }
        }
        val ar = File(root, "app/src/main/res/values-ar/strings.xml").readText()
        assertTrue("ريموت التلفاز" in ar)
    }
}
